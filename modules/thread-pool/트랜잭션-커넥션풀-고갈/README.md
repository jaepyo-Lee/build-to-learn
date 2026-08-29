# 트랜잭션과 커넥션풀 고갈

## 탐구 목적

여러 API가 하나의 스레드풀을 공유할 때, 오래 걸리는 작업으로 스레드풀이 포화되면 트랜잭션과 데이터베이스 커넥션풀이 어떻게 연쇄적으로 밀리는지 Spring으로 재현하고 해결 방법을 비교한다.

이 모듈의 목표는 단순히 장애를 재현하는 것이 아니라 다음 과정을 코드와 측정 결과로 남기는 것이다.

```text
문제 상황 정의
    ↓
장애 재현
    ↓
모니터링으로 원인 확인
    ↓
해결 방법 설계
    ↓
해결 방법별 재실험
    ↓
결과와 적용 조건 기록
```

## 문제 상황 가설

```text
API 요청
  ↓
트랜잭션 시작
  ↓
DB 커넥션 획득
  ↓
공유 스레드풀에 오래 걸리는 작업 제출
  ↓
스레드풀 작업 실행 또는 큐 대기
  ↓
트랜잭션이 닫히지 않고 DB 커넥션 계속 점유
  ↓
DB 커넥션풀 고갈
  ↓
다음 요청의 커넥션 획득 대기
  ↓
응답 지연 및 장애
```

핵심적으로 확인할 것은 다음 두 가지다.

1. 트랜잭션이 열린 상태에서 `Future.join()` 또는 작업 완료 대기를 수행하면 DB 커넥션이 오래 점유되는가?
2. 공유 스레드풀의 큐 대기가 트랜잭션 보유 시간과 DB 커넥션풀 대기 시간으로 전파되는가?

## 기술 구성

- Java 21 이상
- Spring Boot
- Spring MVC
- Spring Transaction
- `ThreadPoolTaskExecutor`
- `CompletableFuture`
- HikariCP
- PostgreSQL
- Spring Boot Actuator와 Micrometer
- Docker Compose

## 실험 단계

### 1. 문제 상황 정의

다음 자원을 의도적으로 작게 설정한다.

```text
공유 스레드풀: 기본 2개, 최대 2개, 큐 2개
DB 커넥션풀: 최대 3개
작업 시간: 5초
동시 요청 수: 8개
```

장애를 재현하는 나쁜 코드의 형태는 다음과 같다.

```java
@Transactional
public void badCase() {
    repository.saveSomething();

    CompletableFuture<?> future = worker.executeAsync();
    future.join();
}
```

이 코드에서는 요청 스레드의 트랜잭션이 비동기 작업이 끝날 때까지 유지된다. 실제로 커넥션이 언제 획득되고 반환되는지는 DB 접근 시점과 트랜잭션 설정을 함께 관찰한다.

### 2. 모니터링으로 확인

다음 지표를 같은 시간축으로 수집한다.

#### 스레드풀

- 현재 스레드 수
- 활성 스레드 수
- 큐에 대기 중인 작업 수
- 완료된 작업 수
- 거부된 작업 수
- 작업 제출부터 실행 시작까지의 대기 시간
- 작업 실행 시간

#### DB 커넥션풀

- 활성 커넥션 수
- 유휴 커넥션 수
- 최대 커넥션 수
- 커넥션 획득 대기 수
- 커넥션 획득 대기 시간
- 커넥션 획득 타임아웃 수

#### 애플리케이션

- API 요청 수와 응답 시간
- 5xx 응답 수
- 트랜잭션 시작·종료 로그
- 트랜잭션 유지 시간
- 작업별 제출·시작·종료 시각
- 작업을 실행한 스레드 이름

### 3. 해결 방법 설계

#### 방법 A: 트랜잭션 범위 줄이기

DB 변경을 먼저 커밋하고, 트랜잭션이 끝난 뒤 비동기 작업을 실행한다.

```text
트랜잭션 작업 → 커밋 → 비동기 작업 제출
```

#### 방법 B: 커밋 이후 이벤트로 작업 제출

`@TransactionalEventListener(phase = AFTER_COMMIT)`를 사용해 커밋 전에는 작업이 실행되지 않게 한다.

#### 방법 C: API별 스레드풀 분리

모든 API가 같은 스레드풀을 사용하지 않도록 업무 성격별로 실행기를 분리한다.

```text
빠른 작업용 실행기
오래 걸리는 작업용 실행기
외부 API 호출용 실행기
```

#### 방법 D: 큐 크기와 거부 정책 조정

무제한 대기 대신 큐 크기를 제한하고, 수용할 수 없는 작업은 즉시 실패시키거나 재시도 시스템으로 보낸다.

#### 방법 E: 비동기 작업 등록 후 즉시 응답

작업 완료를 요청 안에서 기다리지 않고 `202 Accepted`와 작업 식별자를 반환한다. 이후 상태 조회 또는 이벤트로 결과를 확인한다.

#### 방법 F: 동시성 제한과 타임아웃

세마포어, 작업별 동시성 제한, 트랜잭션 타임아웃, 작업 실행 타임아웃을 조합한다.

## 비교 기준

각 해결 방법은 동일한 부하 조건에서 다음을 비교한다.

- 평균·최대 API 응답 시간
- 트랜잭션 유지 시간
- DB 커넥션 최대 점유 수
- 커넥션 획득 대기 수와 타임아웃 수
- 스레드풀 큐 최대 길이
- 작업 성공·실패·거부 수
- 장애가 다른 API로 전파되는지 여부

## 수용 기준

- 문제가 되는 코드에서 스레드풀 큐 대기, 트랜잭션 유지, DB 커넥션 점유가 같은 시간대에 증가한다.
- DB 커넥션풀이 작을 때 신규 요청이 커넥션 획득에서 대기하거나 타임아웃된다.
- 트랜잭션 밖에서 작업을 제출하는 방법으로 트랜잭션 유지 시간이 작업 시간에 비례하지 않게 된다.
- 공유 실행기를 분리했을 때 오래 걸리는 API의 포화가 빠른 API로 전파되지 않는다.
- 모든 해결 방법의 장점, 단점, 적용 조건, 관찰 결과가 기록된다.

## 주의할 점

- `@Async`는 기본적으로 호출한 스레드의 트랜잭션을 작업 스레드로 전달하지 않는다.
- JPA 엔티티나 영속성 컨텍스트를 작업 스레드로 직접 넘기지 않고 식별자나 불변 데이터만 전달한다.
- `REQUIRES_NEW`는 커넥션을 추가로 사용할 수 있으므로 커넥션풀 고갈의 해결책으로 먼저 사용하지 않는다.
- 커넥션풀 크기만 늘리는 것은 병목을 해결하지 않고 장애 시점을 늦출 수 있다.

## 현재 구현

현재는 장애 재현에 필요한 최소 코드를 구성했다.

```text
요청 스레드
  └─ 트랜잭션 시작 및 DB 커넥션 획득
      └─ 공유 스레드풀에 5초 작업 제출
          └─ future.join()으로 작업 완료까지 대기
              └─ 트랜잭션과 DB 커넥션을 계속 보유
```

주요 파일:

- `ThreadPoolConfig`: 최대 2개의 공유 작업 스레드와 2개의 대기 큐 설정
- `FailureScenarioService`: 트랜잭션 안에서 비동기 작업을 기다리는 장애 코드
- `LongRunningTaskService`: 5초 동안 실행되는 스레드풀 작업
- `FailureScenarioController`: 장애 재현 API
- `application.yml`: HikariCP 최대 커넥션 3개와 Actuator 설정

## 가정한 장애 상황

실제 서비스에서 여러 API가 하나의 공유 스레드풀을 사용하는 상황을 가정한다. 한 API가 트랜잭션을 시작하고 DB 작업을 수행한 뒤, 오래 걸리는 외부 작업을 공유 스레드풀에 제출한다. 요청은 작업이 끝날 때까지 `join()`으로 기다린다.

이때 작업 스레드가 모두 사용 중이면 새 작업은 큐에서 기다린다. 하지만 요청 스레드는 트랜잭션을 닫지 못하고 DB 커넥션을 계속 점유한다. 요청이 누적되면 HikariCP의 모든 커넥션이 사용 중이 되고, 다른 API의 요청도 커넥션을 얻지 못해 장애가 발생할 수 있다.

이번 실험에서는 이 상황을 재현하기 위해 다음처럼 자원을 제한했다.

```text
공유 스레드풀: 최대 스레드 2개, 대기 큐 2개
DB 커넥션풀: 최대 커넥션 3개
장시간 작업: 5초 대기
동시 요청: 8개
커넥션 획득 제한 시간: 2초
```

## 테스트 방법

PostgreSQL을 실행한 뒤 Spring 애플리케이션을 Maven·JDK Docker 컨테이너에서 실행했다.

```bash
docker compose -p thread-pool-lab up -d

docker run --rm --name thread-pool-lab-app \
  --network thread-pool-lab_default \
  -p 8080:8080 \
  -v <모듈의 절대경로>:/workspace \
  -w /workspace \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/thread_pool_lab \
  -e SPRING_DATASOURCE_USERNAME=lab \
  -e SPRING_DATASOURCE_PASSWORD=lab \
  maven:3.9-eclipse-temurin-21 \
  mvn spring-boot:run
```

애플리케이션이 실행된 후 `POST` 요청 8개를 동시에 보냈다.

```bash
for i in $(seq 1 8); do
  curl -s -X POST \
    "http://localhost:8080/api/failure/transaction-held?workMillis=5000" &
done
wait
```

다음 Actuator 지표와 애플리케이션 로그를 확인했다.

```text
/actuator/metrics/executor.active
/actuator/metrics/executor.queued
/actuator/metrics/hikaricp.connections.active
/actuator/metrics/hikaricp.connections.pending
/actuator/metrics/hikaricp.connections.timeout
```

## 테스트 결과 요약

동시 요청 8개 중 5개가 약 2초 후 HTTP 500을 반환했다. 성공한 요청 3개는 약 5초, 5초, 10초가 걸렸다.

HikariCP 로그에서는 다음 내용을 확인했다.

```text
Connection is not available, request timed out after 2003ms
(total=3, active=3, idle=0)
```

또한 트랜잭션 유지 시간이 약 5초와 10초로 측정됐다. 따라서 스레드풀 작업 대기가 요청 스레드의 트랜잭션과 DB 커넥션 점유를 늘리고, 결국 커넥션 획득 타임아웃으로 이어지는 현상을 확인했다.

## 실행 방법

먼저 PostgreSQL을 실행한다.

```bash
docker compose -p thread-pool-lab up -d
```

그 다음 애플리케이션을 실행한다.

```bash
mvn spring-boot:run
```

동시 요청 8개를 보낸다.

```bash
for i in $(seq 1 8); do
  curl -s -X POST "http://localhost:8080/api/failure/transaction-held?workMillis=5000" &
done
wait
```

모니터링 지표는 다음 주소에서 확인한다.

```text
http://localhost:8080/actuator/metrics/executor.active
http://localhost:8080/actuator/metrics/hikaricp.connections.active
http://localhost:8080/actuator/metrics/hikaricp.connections.pending
http://localhost:8080/actuator/metrics/hikaricp.connections.acquire
```

## 예상되는 현상

- 공유 스레드풀의 활성 스레드가 2개까지 사용된다.
- 2개의 작업은 큐에서 대기한다.
- 먼저 실행된 요청은 작업이 끝날 때까지 트랜잭션과 커넥션을 유지한다.
- 네 번째 요청부터는 DB 커넥션을 얻지 못하고 대기한다.
- 2초 안에 커넥션을 얻지 못하면 HikariCP 타임아웃이 발생한다.
- 애플리케이션 로그에서 트랜잭션 종료 시각이 작업 종료 시각 이후로 밀리는지 확인한다.

## 실행 검증

Maven과 JDK가 포함된 Docker 컨테이너로 애플리케이션을 실행하고 동시 요청 8개를 보냈다. 실제로 HikariCP 커넥션 획득 타임아웃과 HTTP 500 응답이 발생했다.

상세 결과는 [notes/장애재현결과.md](notes/장애재현결과.md)에 기록했다.
