# api.ledger.com

Ledger 회원(Member)·주문(Order) API입니다. [springboot-hexagonal-template](../springboot-hexagonal-template)을 바탕으로 만들었습니다. 회원 기능은 `ledger-system/member-api`의 회원가입·목록·상세 조회를, 주문 기능은 `ledger-system/order-api` 중 dashboard가 쓰는 주문 생성·상태 변경·관리자 조회를 옮겨 왔습니다. 인증/인가는 없습니다.

원장(Ledger)은 [ledger-api](../ledger-api)로 떼어 냈습니다. 바깥 요청은 [gateway](../gateway)(:8080)가 경로로 나눠 보내고, backend 는 주문·가입을 처리하면서 ledger-api 를 **동기 REST + 보상**으로 부릅니다([원장 연동](#원장-연동-ledger-api)).

```
board ──► gateway :8080 ─┬─ /api/v1/ledger/** ──► ledger-api :8082
                         └─ /api/v1/**        ──► backend    :8081   ← 이 저장소
                                                     │ /internal/ledger/** (트랜잭션 안에서, 커밋 전)
                                                     └──────────────────► ledger-api :8082
```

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

JDK 21 이상이 필요합니다. 별도의 데이터베이스 설치는 필요 없습니다. 원장을 쓰는 API(가입, 주문)는 ledger-api 가 떠 있어야 합니다.

```bash
cd ../infra && make up   # ledger-api :8082, backend :8081, gateway :8080 (board·Swagger 는 :8080 으로). 끄기: make down
```

backend 만 따로 띄우려면 `./gradlew bootRun`입니다. 이미 떠 있는 서비스는 `make up`이 건너뛰므로, IDE 에서 backend 를 디버깅하면서 나머지만 `make up`으로 띄울 수도 있습니다.

| 주소 | 내용 |
|---|---|
| http://localhost:8080/swagger-ui.html | Swagger UI (gateway, 위쪽에서 backend·ledger-api 선택) |
| http://localhost:8081/swagger-ui.html | Swagger UI (backend 직접) |
| http://localhost:8081/v3/api-docs | OpenAPI 스펙 (JSON) |
| http://localhost:8081/h2-console | H2 콘솔 (JDBC URL `jdbc:h2:file:./data/backend;AUTO_SERVER=TRUE`, 사용자 `sa`, 비밀번호 없음) |

데이터는 `./data/backend.mv.db`에 저장되어 재시작해도 남습니다(원장은 ledger-api 의 `./data/ledger.mv.db`). 매번 초기화하려면 `application.yml`의 URL을 `jdbc:h2:mem:backend`로 바꿉니다.

| 설정 | 기본값 | 내용 |
|---|---|---|
| `PORT` | `8081` | backend 포트 |
| `LEDGER_API_URL` (`app.ledger-api.base-url`) | `http://localhost:8082` | ledger-api 주소 (gateway 를 거치지 않음) |
| `app.ledger-api.connect-timeout` / `read-timeout` | `PT1S` / `PT5S` | 넘으면 `503` |
| `app.ledger-api.compensation-retry.delay` | `PT30S` | 실패한 보상 역분개를 다시 시도하는 간격 |

### 데모 데이터

API로 데모 데이터를 만들고 지울 수 있습니다. 앱이 뜰 때 자동으로 만들지는 않습니다.

| 메서드 | 경로 | 설명 |
|---|---|---|
| `POST` | `/api/v1/admin/demo-data` | **지난달 1일부터 지금까지**의 데모 데이터 생성 (`201`). 데이터가 하나라도 있으면 `409` |
| `DELETE` | `/api/v1/admin/demo-data` | **전체 초기화** (`204`). 회원, 주문·이력을 지우고, 마지막에 ledger-api 도 초기화(원장 거래·분개, 회원 예치금 계정, 마감 기간, 시스템 계정 잔액 0). API로 직접 넣은 데이터도 함께 지워짐. ledger-api 초기화가 실패하면 backend 데이터도 그대로(`503` 등) |

만드는 데이터:

- 회원 10명(구매자 `buyer1~6@seed.example.com`, 판매자 `seller1~4@seed.example.com`)과 예치금 충전, 중복 충전의 역분개
- 하루 1~3건의 주문: 카드·계좌이체·휴대폰, 예치금 미사용·일부·전액, 미결제·결제 전 취소·결제 후 취소·준비 중 취소·배송 중·구매확정·반품
- 결제완료 직후 PG 정산 입금(수수료 차감), 카드·휴대폰 결제 취소면 정산 회수
- 모두 실제 API와 같은 유스케이스로, 그 사건이 일어난 과거 시각에 기록합니다. 지금보다 뒤의 사건은 만들지 않습니다. 원장 기록에는 `X-Clock-Override` 헤더로 그 시각을 함께 보냅니다(ledger-api 도 `app.demo-data.enabled: true`여야 함).
- 예치금 충전과 중복 충전 역분개는 ledger-api 의 공개 API(`POST /api/v1/ledger/transactions`, `…/reverse`)로 합니다.

**기간 마감은 하지 않습니다.** 지난달은 `POST /api/v1/ledger/periods/{지난달}/close`로 바로 마감해 볼 수 있고, 이번 달에는 이어서 주문·기록을 넣을 수 있습니다.

인증이 없으므로 `app.demo-data.enabled: false`이면 이 API가 등록되지 않습니다(운영에서는 끄세요). `app.demo-data.random-seed`가 같으면 같은 시각에 만들었을 때 같은 데이터가 나옵니다.

## API

| 메서드 | 경로 | 설명 | 성공 응답 |
|---|---|---|---|
| `POST` | `/api/v1/members/join` | 회원가입 (`Location` 헤더 포함) | `201` `{ "id": 1 }` |
| `GET` | `/api/v1/members` | 회원 목록 (`page`, `size`) | `200` |
| `GET` | `/api/v1/members/{memberId}` | 회원 상세 | `200` |

- 가입 요청의 `email`은 필수이고 이메일 형식, 255자 이하입니다. 이미 가입된 이메일이면 `409`입니다.
- 목록의 `page` 기본값은 `0`, `size` 기본값은 `20`(범위 1~100, 벗어나면 `400`)이며 최근 가입 순(`id` 내림차순)입니다.
- 없는 회원을 조회하면 `404`입니다.

| 메서드 | 경로 | 설명 | 성공 응답 |
|---|---|---|---|
| `POST` | `/api/v1/orders` | 주문 생성 (`X-Member-Id` = 구매자) | `201` |
| `POST` | `/api/v1/orders/{orderNo}/status` | 주문 상태 변경 (`X-Member-Id` = 구매자 또는 판매자) | `200` |
| `GET` | `/api/v1/admin/orders` | 전체 주문 목록 (`page`, `size`, 최근 주문 순) | `200` |
| `GET` | `/api/v1/admin/orders/histories` | 전체 주문 변경 이력 (`page`, `size`, 최신 순) | `200` |
| `POST` | `/api/v1/admin/demo-data` | 데모 데이터 생성 (지난달 1일 ~ 지금, 데이터가 있으면 `409`) | `201` |
| `DELETE` | `/api/v1/admin/demo-data` | 전체 데이터 초기화 | `204` |

- 인증이 없으므로 요청한 회원은 `X-Member-Id` 헤더로 보냅니다. 없으면 `400`입니다.
- 저장 금액 = 예치금(`depositAmount`, 기본 0) + 결제 총액(`totalAmount`)이고, 수수료는 저장 금액의 10%(원 미만 버림)입니다.
- 예치금을 쓰면 주문할 때 구매자 예치금에서 예약합니다(ledger-api). 잔액이 모자라면 `409`이고 주문도 만들어지지 않습니다.
- 결제완료·취소·구매확정은 주문 변경 트랜잭션 안에서 ledger-api 에 기록합니다 ([원장 연동](#원장-연동-ledger-api)).
- 자기 자신에게 주문하거나, 판매자가 회원이 아니거나, 금액 합이 1원 미만이면 `400`입니다.
- 상태 전이와 주체는 아래와 같습니다. 주문 당사자가 아니거나 그 입장에서 할 수 없는 전이면 `403`, 현재 상태에서 갈 수 없는 상태거나 다른 요청이 먼저 바꿨으면 `409`입니다.

```
CREATED ─→ PAID ─→ PREPARING ─→ SHIPPING ─→ DELIVERED ─→ CONFIRMED
   │         │         │                        │
   └─────────┴─────────┴──→ CANCELLED           └─→ RETURN_REQUESTED ─→ RETURNED

구매자: PAID, CANCELLED, CONFIRMED, RETURN_REQUESTED
판매자: PREPARING, SHIPPING, DELIVERED, RETURNED
```

원장 조회·예치금 충전·결산 정리 분개·기간 마감 API(`/api/v1/ledger/**`)는 ledger-api 로 옮겼습니다. 경로·응답은 그대로이고 gateway(:8080)를 거쳐 씁니다. 목록은 [ledger-api README](../ledger-api/README.md#공개-api-apiv1ledger-gateway-경유)에 있습니다.

### 원장 연동 (ledger-api)

**동기 REST + 보상** 방식입니다. 한 요청 안에서 backend DB 와 원장이 함께 바뀌거나, 함께 안 바뀝니다.

1. 유스케이스가 트랜잭션 안에서 주문(또는 회원)을 바꾸고, **커밋 전에** ledger-api 를 부릅니다 (`LedgerService.record` → `LedgerApiClient`).
   - 주문 이벤트: `POST /internal/ledger/events` (한 상태 변경의 이벤트들을 한 번에, 원장 쪽에서 한 트랜잭션)
   - 가입: `PUT /internal/ledger/member-accounts/{id}`
2. ledger-api 가 거절하면(`400`·`404`·`409`) 같은 상태·메시지로 응답하고 backend 트랜잭션을 롤백합니다. 연결이 안 되거나 시간이 넘으면 `503` "원장 서비스(ledger-api)에 연결할 수 없습니다."입니다.
3. 원장에 기록한 **뒤** backend 트랜잭션이 롤백되면(예: 커밋 직전 낙관적 락 충돌) `LedgerCompensator`가 그 요청이 새로 만든 거래(`created: true`)만 나중 것부터 `POST /internal/ledger/transactions/{id}/compensate`로 역분개합니다.
4. 보상 호출마저 실패하면 `ledger_compensation` 테이블에 남기고, 스케줄러(`LedgerCompensationScheduler`, 30초마다, 최대 10번)가 다시 시도합니다.

- 원장 기록은 (`eventType`, `eventId`) 멱등이라 같은 요청을 다시 보내도 두 번 기록되지 않습니다. 롤백된 주문·이력의 id 는 다시 쓰이지 않으므로 보상한 이벤트와 겹치지 않습니다.
- 커밋 결과를 알 수 없는 경우(`STATUS_UNKNOWN`)는 자동으로 보상하지 않고 오류 로그만 남깁니다.

주문 이벤트는 아래 원장 이벤트로 보냅니다 (`OrderLedgerPostings`). `referenceId`는 `order:{주문 번호}`, `eventId`는 주문 생성이면 `order:{주문 번호}`, 상태 변경이면 `order_history:{이력 id}`입니다. 분개(계정·금액 규칙)는 ledger-api 가 정합니다.

| 주문 이벤트 | 원장 이벤트 | 분개 |
|---|---|---|
| 주문 생성 (예치금 사용) | `DEPOSIT_RESERVED` | 구매자 예치금 → 예치금 결제 예약금(2110) |
| 결제완료 `PAID` | 결제수단별 `*_PAYMENT_COMPLETED` + `*_SETTLEMENT_RECEIVED` + `DEPOSIT_PAYMENT_COMPLETED` | 미수금(1111/1120/1130) → 주문결제보관금(2100), 바로 PG 정산 입금(미수금 → 보통예금 + 지급수수료), 2110 → 2100 |
| 결제 전 취소 `CREATED → CANCELLED` | `DEPOSIT_RESERVATION_RELEASED` | 2110 → 구매자 예치금 |
| 결제 후 취소 `PAID·PREPARING → CANCELLED` | 결제수단별 `*_PAYMENT_CANCELLED` (+ 카드·휴대폰 `*_SETTLEMENT_CANCELLED`) + `DEPOSIT_PAYMENT_CANCELLED` | 카드·휴대폰은 역분개하고 PG 가 입금액·수수료를 회수, 계좌이체와 예치금은 구매자 예치금으로 환불 |
| 구매확정 `CONFIRMED` | `PURCHASE_CONFIRMED` | 2100 → 판매자 예치금(금액 - 수수료) + 판매수수료 수익(4100) |

금액이 0원인 줄은 보내지 않습니다.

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

```bash
curl -i -X POST http://localhost:8080/api/v1/orders \
  -H 'Content-Type: application/json' -H 'X-Member-Id: 1' \
  -d '{"sellerId": 2, "payMethod": "CARD", "totalAmount": 10000, "depositAmount": 0}'
```

```bash
curl -i -X POST http://localhost:8080/api/v1/orders/1/status \
  -H 'Content-Type: application/json' -H 'X-Member-Id: 1' \
  -d '{"status": "PAID", "reason": null}'
```

원장 API 도 gateway(:8080)로 부릅니다.

```bash
curl -i -X POST http://localhost:8080/api/v1/ledger/transactions \
  -H 'Content-Type: application/json' \
  -d '{"eventType": "DEPOSIT_CHARGED", "eventId": "deposit_charge:1", "referenceId": "member:1", "effectiveAt": "2026-12-13T10:00:00+09:00", "amount": 10000, "memberId": 1}'
```

```bash
curl 'http://localhost:8080/api/v1/ledger/periods/2026-11/trial-balance'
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
│   ├── dto/                     도메인 공통 웹 DTO (페이지, 에러 스키마)
│   ├── member/                  회원 컨트롤러와 웹 DTO
│   └── order/                   주문 컨트롤러와 웹 DTO
├── usecase/                     유스케이스 (도메인별 하위 패키지)
│   ├── member/                  인터페이스, dto/, impl/
│   ├── order/                   impl/ 이 트랜잭션 경계이자 도메인 간 조율 지점
│   │   └── ledger/              주문 이벤트 → 원장 이벤트 (OrderLedgerPostings)
│   └── demo/                    데모 데이터 생성·초기화
├── member/                      Member 도메인
├── order/                       Order 도메인
├── ledger/                      원장 연동 (원장 자체는 ledger-api)
│   ├── domain/                  LedgerEvent, 보상 대기(PendingCompensation)
│   ├── application/             LedgerService(기록), LedgerCompensator(보상)
│   │   └── port/out/            LedgerApiPort, LedgerCompensationRepositoryPort
│   └── adapter/
│       ├── out/remote/          ledger-api HTTP 클라이언트 (LedgerApiClient)
│       ├── out/persistence/     보상 대기 테이블 (ledger_compensation)
│       └── in/scheduler/        보상 재시도
├── common/                      예외, 페이지, 웹 공통 기반 (도메인 참조 금지)
└── config/                      Clock 빈, 스케줄링, OpenAPI 설정
```

```
controller ──► usecase ──► {member,order,ledger}/application ──► {member,order,ledger}/domain
                                 ▲
                                 │ (포트 구현, 의존성 역전)
                     {member,order,ledger}/adapter/out/{persistence,remote}
```

## 테스트

```bash
./gradlew test
```

구조 규칙만 따로 검사할 수도 있습니다.

```bash
./gradlew test --tests 'com.ledger.api.ArchitectureTest'
```

테스트는 인메모리 H2를 쓰므로 개발용 `./data`를 건드리지 않습니다. ledger-api 대신 메모리에서 같은 약속(멱등, 일괄 기록, 예치금 부족 `409`, 장애 흉내)을 지키는 `FakeLedgerApi`(`@Primary`)를 씁니다. HTTP 클라이언트(`LedgerApiClientTest`)는 JDK 내장 HTTP 서버로 따로 확인합니다. 계층별 테스트 구성은 [architecture.md의 10장](architecture.md#10-테스트-전략)을 참고하세요.

## member-api와 다른 점

| 항목 | member-api | api.ledger.com |
|---|---|---|
| 언어/스택 | Kotlin, Boot 4, JPA + MyBatis | Java 21, Boot 3.5, JPA |
| DB | PostgreSQL + Flyway | H2 + `ddl-auto: update` |
| 회원 목록 경로 | `GET /api/v1/admin/members` | `GET /api/v1/members` |
| `size` 범위 초과 | 1~100으로 잘라서 처리 | `400` |
| 시각 타입 | `LocalDateTime` | `Instant` (UTC) |
| 가입 후 ledger 계정 생성 | Feign으로 ledger-api 호출 | 가입 트랜잭션 안에서 ledger-api 동기 호출 (실패하면 가입도 롤백) |
| `GET /me` (`X-Member-Id`) | 있음 | 없음 |
| Consul/Config/Kafka/OpenTelemetry | 있음 | 없음 |

## order-api와 다른 점

| 항목 | order-api | api.ledger.com |
|---|---|---|
| 언어/스택 | Kotlin, Boot 4, JPA(쓰기) + MyBatis(읽기) | Java 21, Boot 3.5, JPA |
| DB | PostgreSQL + Flyway (CHECK 제약, FK) | H2 + `ddl-auto: update` (불변식은 도메인이 검사) |
| 판매자 확인 | Feign으로 member-api 호출 (서킷브레이커, 재시도, 503) | 같은 프로세스의 `MemberService.exists` |
| 원장 연동 | 예치금 예약(동기), 결제완료·취소·구매확정 기록(커밋 뒤, 실패해도 주문은 성공) | 모두 주문 트랜잭션 안에서 동기 호출 (원장이 거절하면 주문 변경도 롤백, 주문이 롤백되면 원장은 보상 역분개) |
| 조회 API | 내 주문 목록, 주문 상세, 주문별 이력, 관리자 목록(`status` 필터), 전체 이력 | 관리자 목록, 전체 이력 (dashboard가 쓰는 것만) |
| `size` 범위 초과 | 1~100으로 잘라서 처리 | `400` |
| 없는 enum 이름 | `400` "요청 형식이 올바르지 않습니다." | `400` 허용 값 목록을 담은 메시지 |
| 시각 타입 | `LocalDateTime` | `Instant` (UTC) |
| 페이지 응답 | `content`, `page`, `size`, `totalElements` | 같은 필드 + `totalPages`, `first`, `last` |
| 메트릭/트레이싱 | Micrometer, OpenTelemetry | 없음 |

원장 쪽 차이(옛 `ledger-system/ledger-api`와 비교)는 [ledger-api README](../ledger-api/README.md)에 있습니다.
