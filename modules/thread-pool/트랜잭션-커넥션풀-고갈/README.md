# 트랜잭션과 커넥션풀 고갈

## 탐구 목적

여러 API가 하나의 스레드풀을 공유할 때, 오래 걸리는 작업으로 스레드풀이 포화되면 트랜잭션과 데이터베이스 커넥션풀에 어떤 현상이 발생하는지 Spring으로 재현했다.

## 가정한 장애 상황

실제 서비스에서 한 API가 트랜잭션을 시작하고 DB 작업을 수행한 뒤, 오래 걸리는 작업을 공유 스레드풀에 제출한다고 가정했다. 요청은 작업이 끝날 때까지 `join()`으로 기다린다.

스레드풀의 작업 스레드가 모두 사용 중이면 새 작업은 큐에서 기다린다. 이때 요청 스레드는 트랜잭션을 닫지 못하고 DB 커넥션을 계속 점유한다. 요청이 누적되면 다른 요청이 DB 커넥션을 얻지 못할 수 있다.

```text
트랜잭션 시작
  ↓
DB 커넥션 획득
  ↓
공유 스레드풀에 장시간 작업 제출
  ↓
future.join()으로 작업 완료 대기
  ↓
트랜잭션과 DB 커넥션 점유 지속
  ↓
DB 커넥션풀 고갈
  ↓
커넥션 획득 타임아웃 및 HTTP 500
```

## 구현한 코드

- `ThreadPoolConfig`: 최대 스레드 2개, 대기 큐 2개의 공유 스레드풀
- `FailureScenarioService`: 트랜잭션 안에서 비동기 작업을 기다리는 코드
- `LongRunningTaskService`: 5초 동안 실행되는 스레드풀 작업
- `FailureScenarioController`: 장애 재현 API
- `application.yml`: HikariCP 최대 커넥션 3개, 커넥션 획득 타임아웃 2초
- `docker-compose.yml`: PostgreSQL 16 실행 환경

장애를 만드는 핵심 코드는 다음과 같다.

```java
@Transactional
public FailureResponse executeBadCase(long workMillis) {
    jdbcTemplate.update(
            "insert into experiment_log(request_id, phase) values (?, ?)",
            requestId,
            "transaction-open"
    );

    CompletableFuture<WorkResult> future =
            longRunningTaskService.execute(requestId, workMillis);

    WorkResult result = future.join();

    jdbcTemplate.update(
            "insert into experiment_log(request_id, phase) values (?, ?)",
            requestId,
            "transaction-close"
    );
}
```

## 테스트 방법

다음 조건으로 테스트했다.

```text
공유 스레드풀: 최대 스레드 2개, 대기 큐 2개
DB 커넥션풀: 최대 커넥션 3개
장시간 작업: 5초
동시 요청: 8개
커넥션 획득 타임아웃: 2초
```

PostgreSQL을 실행하고 Maven·JDK가 포함된 Docker 컨테이너에서 Spring 애플리케이션을 실행했다.

```bash
docker compose -p thread-pool-lab up -d
```

애플리케이션 실행 후 다음 요청 8개를 동시에 보냈다.

```bash
for i in $(seq 1 8); do
  curl -s -X POST \
    "http://localhost:8080/api/failure/transaction-held?workMillis=5000" &
done
wait
```

Actuator와 애플리케이션 로그에서 다음 항목을 확인했다.

```text
/actuator/metrics/executor.active
/actuator/metrics/executor.queued
/actuator/metrics/hikaricp.connections.active
/actuator/metrics/hikaricp.connections.pending
/actuator/metrics/hikaricp.connections.timeout
```

## 실제 결과

동시 요청 8개 중 5개가 약 2초 후 HTTP 500을 반환했다. 나머지 3개는 약 5초, 5초, 10초가 걸렸다.

HikariCP 로그에서 다음 내용을 확인했다.

```text
Connection is not available, request timed out after 2003ms
(total=3, active=3, idle=0)
```

또한 트랜잭션 유지 시간이 약 5초와 10초로 측정됐다. 큐에서 대기한 작업은 앞선 작업이 종료된 뒤 실행됐다.

상세 결과는 [장애재현결과.md](notes/장애재현결과.md)에 기록했다.

## 이번 실험에서 확인한 것

이번 실험에서는 다음 장애 흐름이 실제로 발생했다.

```text
장시간 스레드풀 작업
→ 스레드풀 실행·큐 대기
→ 요청 스레드의 future.join() 대기
→ 트랜잭션 유지 시간 증가
→ DB 커넥션 반환 지연
→ HikariCP 커넥션풀 고갈
→ 커넥션 획득 타임아웃 및 HTTP 500
```
