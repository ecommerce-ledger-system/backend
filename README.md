# api.ledger.com

Ledger 회원(Member) API입니다. [springboot-hexagonal-template](../springboot-hexagonal-template)을 바탕으로 만들었고, 회원 기능은 `ledger-system/member-api`의 회원가입·목록·상세 조회를 옮겨 왔습니다. 인증/인가는 없습니다.

계층 의존 방향·네이밍·트랜잭션 경계 같은 구조 규칙을 [ArchUnit](https://www.archunit.org/) 테스트로 강제하므로, 규칙을 어기면 빌드가 실패합니다. 구조와 설계 근거는 [architecture.md](architecture.md)에 있습니다.

## 특징

- **경계마다 전용 타입** — `~WebRequest → ~AppRequest → 도메인 → ~AppResponse → ~WebResponse` 순서로 변환합니다.
- **프레임워크를 모르는 도메인** — 도메인 모델 `Member`는 순수 자바이고, JPA 엔티티는 어댑터에 따로 둡니다.
- **유스케이스가 트랜잭션 경계** — 도메인 서비스는 `Propagation.MANDATORY`로 호출자의 트랜잭션에 참여만 합니다.
- **예외 번역은 한 곳에서** — `BusinessException`을 상속하면 `GlobalExceptionHandler`가 HTTP 응답으로 변환합니다.
- **프레임워크 중립 페이지네이션** — `PageQuery`/`PageResult`를 쓰고, Spring Data 변환은 어댑터에서만 합니다.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 21 (Gradle toolchain) |
| 프레임워크 | Spring Boot 3.5.16 (Web, Validation, Data JPA) |
| 빌드 | Gradle 9.2.1 (래퍼 포함) |
| 데이터베이스 | H2 (개발: 파일 기반, 테스트: 인메모리) |
| API 문서 | springdoc-openapi 2.8.17 |
| 테스트 | JUnit 5, Mockito, ArchUnit 1.5.1 |

## 시작하기

JDK 21 이상이 필요합니다. 별도의 데이터베이스 설치는 필요 없습니다.

```bash
./gradlew bootRun
```

| 주소 | 내용 |
|---|---|
| http://localhost:8080/swagger-ui.html | Swagger UI |
| http://localhost:8080/v3/api-docs | OpenAPI 스펙 (JSON) |
| http://localhost:8080/h2-console | H2 콘솔 (JDBC URL `jdbc:h2:file:./data/ledger;AUTO_SERVER=TRUE`, 사용자 `sa`, 비밀번호 없음) |

데이터는 `./data/ledger.mv.db`에 저장되어 재시작해도 남습니다. 매번 초기화하려면 `application.yml`의 URL을 `jdbc:h2:mem:ledger`로 바꿉니다.

## API

| 메서드 | 경로 | 설명 | 성공 응답 |
|---|---|---|---|
| `POST` | `/api/v1/members/join` | 회원가입 (`Location` 헤더 포함) | `201` `{ "id": 1 }` |
| `GET` | `/api/v1/members` | 회원 목록 (`page`, `size`) | `200` |
| `GET` | `/api/v1/members/{memberId}` | 회원 상세 | `200` |

- 가입 요청의 `email`은 필수이고 이메일 형식, 255자 이하입니다. 이미 가입된 이메일이면 `409`입니다.
- 목록의 `page` 기본값은 `0`, `size` 기본값은 `20`(범위 1~100, 벗어나면 `400`)이며 최근 가입 순(`id` 내림차순)입니다.
- 없는 회원을 조회하면 `404`입니다.

```bash
curl -i -X POST http://localhost:8080/api/v1/members/join \
  -H 'Content-Type: application/json' \
  -d '{"email": "user@example.com"}'
```

```bash
curl 'http://localhost:8080/api/v1/members?page=0&size=20'
```

```bash
curl http://localhost:8080/api/v1/members/1
```

오류 응답은 모두 같은 형식이고, `fieldErrors`는 검증에 실패했을 때만 포함됩니다.

```json
{
  "timestamp": "2026-12-13T05:51:09.986249Z",
  "status": 400,
  "error": "Bad Request",
  "message": "요청 값이 올바르지 않습니다.",
  "fieldErrors": { "email": "email 형식이 올바르지 않습니다." }
}
```

## 프로젝트 구조

```
src/main/java/com/ledger/api
├── controller/                  웹 계층 (인바운드 어댑터)
├── usecase/                     유스케이스 인터페이스, 앱 DTO
│   └── impl/                    구현체 — 트랜잭션 경계, 도메인 간 조율
├── member/                      Member 도메인
│   ├── domain/                  순수 자바 모델
│   ├── application/             도메인 서비스
│   │   └── port/out/            아웃바운드 포트
│   └── adapter/out/persistence/ JPA 구현
├── common/                      예외, 페이지, 웹 공통 기반 (도메인 참조 금지)
└── config/                      Clock 빈, OpenAPI 설정
```

```
controller ──► usecase ──► member/application ──► member/domain
                                 ▲
                                 │ (포트 구현, 의존성 역전)
                     member/adapter/out/persistence
```

## 테스트

```bash
./gradlew test
```

구조 규칙만 따로 검사할 수도 있습니다.

```bash
./gradlew test --tests 'com.ledger.api.ArchitectureTest'
```

테스트는 인메모리 H2를 쓰므로 개발용 `./data`를 건드리지 않습니다. 계층별 테스트 구성은 [architecture.md의 10장](architecture.md#10-테스트-전략)을 참고하세요.

## member-api와 다른 점

| 항목 | member-api | api.ledger.com |
|---|---|---|
| 언어/스택 | Kotlin, Boot 4, JPA + MyBatis | Java 21, Boot 3.5, JPA |
| DB | PostgreSQL + Flyway | H2 + `ddl-auto: update` |
| 회원 목록 경로 | `GET /api/v1/admin/members` | `GET /api/v1/members` |
| `size` 범위 초과 | 1~100으로 잘라서 처리 | `400` |
| 시각 타입 | `LocalDateTime` | `Instant` (UTC) |
| 가입 후 ledger 계정 생성 | Feign으로 ledger-api 호출 | 없음 |
| `GET /me` (`X-Member-Id`) | 있음 | 없음 |
| Consul/Config/Kafka/OpenTelemetry | 있음 | 없음 |

## 운영 전에 채워야 할 것

- 인증/인가 (H2 콘솔과 Swagger UI도 열려 있습니다)
- DB 마이그레이션 도구 (지금은 `ddl-auto: update`에 의존합니다)
- 정렬 옵션과 커서 기반 페이징

자세한 내용은 [architecture.md의 13장](architecture.md#13-아직-하지-않은-것)을 참고하세요.
