# build-to-learn

궁금증을 모듈로 만들고, 코드로 직접 확인하며, 답을 찾아가는 기록 공간입니다.

## 구조

```text
build-to-learn/
├── modules/             # 주제별 탐구 모듈
├── templates/module/    # 새 모듈을 만들 때 사용하는 기본 템플릿
├── shared/              # 여러 모듈에서 반복되는 공통 코드
└── tools/               # 모듈 관리를 위한 도구
```

## 모듈

각 모듈은 하나의 궁금증을 다룹니다.

```text
modules/<topic>/
├── README.md
├── src/                 # 확인을 위한 코드
├── tests/               # 실험 검증 코드
├── notes/               # 중간 생각과 조사 기록
└── artifacts/           # 출력 결과, 이미지, 벤치마크
```

모든 디렉터리가 항상 필요한 것은 아닙니다. 주제에 필요한 것만 생성합니다.

기본 흐름은 다음과 같습니다.

```text
궁금증 → 가설 → 코드 실험 → 관찰 → 결론 → 새로운 질문
```

## 현재 공부한 상황

| 상황명 | 모듈 |
|---|---|
| 입출력 대기 작업에서 순차·스레드풀·비동기 처리 속도 비교 | [스레드풀 속도 비교](modules/thread-pool/README.md) |
| Spring에서 스레드풀을 이용한 병렬·비동기 처리 구현 | [Spring 병렬·비동기 처리](modules/thread-pool/spring-concurrency/README.md) |
| 트랜잭션이 스레드풀 작업을 기다리며 DB 커넥션풀이 고갈되는 장애 | [트랜잭션과 커넥션풀 고갈](modules/thread-pool/트랜잭션-커넥션풀-고갈/README.md) |
