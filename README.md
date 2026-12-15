# api.ledger.com

Ledger 회원(Member)·주문(Order)·원장(Ledger) API입니다. [springboot-hexagonal-template](../springboot-hexagonal-template)을 바탕으로 만들었습니다. 회원 기능은 `ledger-system/member-api`의 회원가입·목록·상세 조회를, 주문 기능은 `ledger-system/order-api` 중 dashboard가 쓰는 주문 생성·상태 변경·관리자 조회를, 원장 기능은 `ledger-system/ledger-api` 중 dashboard가 쓰는 조회·예치금 충전·결산 정리 분개를 옮겨 왔습니다. 인증/인가는 없습니다.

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

### 데모 데이터

API로 데모 데이터를 만들고 지울 수 있습니다. 앱이 뜰 때 자동으로 만들지는 않습니다.

| 메서드 | 경로 | 설명 |
|---|---|---|
| `POST` | `/api/v1/admin/demo-data` | **지난달 1일부터 지금까지**의 데모 데이터 생성 (`201`). 데이터가 하나라도 있으면 `409` |
| `DELETE` | `/api/v1/admin/demo-data` | **전체 초기화** (`204`). 회원, 주문·이력, 원장 거래·분개, 회원 예치금 계정, 마감 기간을 지우고 시스템 계정 잔액을 0으로 되돌림. API로 직접 넣은 데이터도 함께 지워짐 |

만드는 데이터:

- 회원 10명(구매자 `buyer1~6@seed.example.com`, 판매자 `seller1~4@seed.example.com`)과 예치금 충전, 중복 충전의 역분개
- 하루 1~3건의 주문: 카드·계좌이체·휴대폰, 예치금 미사용·일부·전액, 미결제·결제 전 취소·결제 후 취소·준비 중 취소·배송 중·구매확정·반품
- 결제완료 직후 PG 정산 입금(수수료 차감), 카드·휴대폰 결제 취소면 정산 회수
- 모두 실제 API와 같은 유스케이스로, 그 사건이 일어난 과거 시각에 기록합니다. 지금보다 뒤의 사건은 만들지 않습니다.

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
- 예치금을 쓰면 주문할 때 구매자 예치금에서 예약합니다. 잔액이 모자라면 `409`이고 주문도 만들어지지 않습니다.
- 결제완료·취소·구매확정은 주문 변경과 같은 트랜잭션으로 원장에 기록합니다 (아래 원장 API 참고).
- 자기 자신에게 주문하거나, 판매자가 회원이 아니거나, 금액 합이 1원 미만이면 `400`입니다.
- 상태 전이와 주체는 아래와 같습니다. 주문 당사자가 아니거나 그 입장에서 할 수 없는 전이면 `403`, 현재 상태에서 갈 수 없는 상태거나 다른 요청이 먼저 바꿨으면 `409`입니다.

```
CREATED ─→ PAID ─→ PREPARING ─→ SHIPPING ─→ DELIVERED ─→ CONFIRMED
   │         │         │                        │
   └─────────┴─────────┴──→ CANCELLED           └─→ RETURN_REQUESTED ─→ RETURNED

구매자: PAID, CANCELLED, CONFIRMED, RETURN_REQUESTED
판매자: PREPARING, SHIPPING, DELIVERED, RETURNED
```

| 메서드 | 경로 | 설명 | 성공 응답 |
|---|---|---|---|
| `GET` | `/api/v1/ledger/transactions` | 원장 거래 목록, 분개 포함 (`referenceId`, `eventType`, `page`, `size`, 최신 순) | `200` |
| `POST` | `/api/v1/ledger/transactions` | 예치금 충전(`DEPOSIT_CHARGED`), 결산 정리 분개(`ADJUSTING_ENTRY`) 기록 | `201`, 이미 있으면 `200` |
| `POST` | `/api/v1/ledger/transactions/{transactionId}/reverse` | 역분개 (`effectiveAt`, `memo` 선택, 본문 생략 가능) | `201`, 이미 역분개했으면 `200` |
| `GET` | `/api/v1/ledger/trial-balance` | 시산표: 모든 계정의 지금 잔액 (수정 전·후는 기간 시산표로) | `200` |
| `GET` | `/api/v1/ledger/accounts/members/{memberId}` | 회원 예치금 계정과 잔액 (계정이 없으면 `404`) | `200` |
| `GET` | `/api/v1/ledger/accounts/{accountId}` | 계정과 잔액 | `200` |
| `GET` | `/api/v1/ledger/accounts/{accountId}/entries` | 계정별 원장 (`page`, `size`, 최신 순) | `200` |
| `GET` | `/api/v1/ledger/periods` | 마감한 회계 기간 목록 (최신 순) | `200` |
| `GET` | `/api/v1/ledger/periods/{period}/trial-balance` | 기간 시산표 (`period` 예: `2026-11`). 당기순이익, 계정별 기초 잔액, 기간 차변·대변, 정리·마감 분개 몫, 수정 전·후·마감 후 기말 잔액 | `200` |
| `POST` | `/api/v1/ledger/periods/{period}/close` | 기간 마감 (마감 분개 기록 포함). 그 기간 시산표를 돌려줌 | `200` |
| `POST` | `/api/v1/ledger/periods/{period}/reopen` | 기간 마감 취소 (가장 최근에 마감한 기간만). 다시 열린 그 기간 시산표를 돌려줌 | `200` |

- 같은 (`eventType`, `eventId`)는 한 번만 기록됩니다. 다시 보내면 기록하지 않고 기존 거래를 `200`으로 돌려줍니다.
- API로 기록할 수 있는 이벤트는 예치금 충전, 결산 정리 분개뿐입니다. 주문 이벤트(결제완료·취소·구매확정·예치금 예약 등)와 PG 정산 입금·회수를 보내면 `400`입니다.
- PG 정산 입금(`CREDIT_CARD_SETTLEMENT_RECEIVED`, `BANK_TRANSFER_SETTLEMENT_RECEIVED`, `MOBILE_SETTLEMENT_RECEIVED`)은 주문이 결제완료되면 결제완료 분개 바로 뒤에 같은 트랜잭션에서 함께 기록됩니다. 결제 금액 전체가 정산 대상이고, 수수료는 카드 2.2%, 계좌이체 1.0%, 휴대폰 3.5%(원 미만 버림)입니다. 결제수단 채권(1111/1120/1130)이 결제 금액만큼 줄고, 보통예금(1100)이 결제 금액 - 수수료, 지급수수료(5100)가 수수료만큼 늡니다.
- 카드·휴대폰 결제를 결제 후 취소하면 결제취소 분개와 함께 정산 회수(`CREDIT_CARD_SETTLEMENT_CANCELLED`, `MOBILE_SETTLEMENT_CANCELLED`)를 기록합니다. PG가 입금액과 수수료를 돌려받아 채권은 0, 보통예금과 지급수수료는 결제 전으로 돌아갑니다. 계좌이체 취소는 구매자 예치금으로 돌려주므로 정산 입금은 그대로입니다.
- 예치금 충전은 `memberId`가 필요하고, 없는 회원이면 `400`입니다. 결산 정리 분개는 `adjustmentType`(`ACCRUED_REVENUE`, `ACCRUED_EXPENSE`, `PREPAID_EXPENSE`, `UNEARNED_REVENUE`, `BAD_DEBT_ALLOWANCE`)이 필요합니다.
- 회원 예치금 계정은 가입할 때 만들어지고(코드 `10000 + 회원 id`), 그 전에 가입한 회원은 처음 쓸 때 만들어집니다.
- 회원 예치금은 0원 아래로 내려가지 않습니다. 같은 회원 예치금으로 동시에 주문해도 잔액 잠금으로 줄을 세웁니다.
- 회계 기간은 한국 시간 기준 한 달이고, 거래는 `effectiveAt`이 속한 달에 들어갑니다. 끝난 달만, 오래된 달부터 차례로 마감할 수 있습니다(거래가 없는 달은 건너뛸 수 있음). 끝나지 않은 달, 이미 마감한 달, 앞 달에 마감 안 된 거래가 있으면 `409`입니다.
- 마감할 때 마감 분개(`CLOSING_ENTRY`)를 기록합니다. 수익·비용 계정 잔액을 0으로 만들고 당기순이익을 이익잉여금(3100)으로 넘깁니다. 그 달 마지막 순간(끝 1µs 전)으로 기록되고, 손익이 없으면 기록하지 않습니다. API로는 보낼 수 없습니다.
- 역분개는 거래의 분개를 차변·대변만 바꿔 같은 금액으로 기록(`REVERSAL`)합니다. API로 기록한 거래(충전, 결산 정리 분개)만 되돌릴 수 있고(주문 거래·마감 분개·역분개는 `400`), 한 거래는 한 번만 역분개됩니다. `effectiveAt`(없으면 지금)이 마감된 달이거나 회원 예치금이 0 아래로 내려가면 `409`입니다. 원 거래가 마감된 달이어도 역분개는 열린 달에 기록할 수 있습니다.
- 결산 정리 분개에 `"autoReverse": true`를 주면 다음 달 1일 00:00(한국 시간)자 역분개도 함께 기록합니다(자동 역분개). 다음 달 실제 입금·지급을 평소 계정으로 기록해도 이중으로 잡히지 않게 할 때 씁니다(주로 `ACCRUED_REVENUE`, `ACCRUED_EXPENSE`). 다른 이벤트에 주면 `400`입니다.
- 마감 취소는 가장 최근에 마감한 달부터 차례로 합니다(아니면 `409`). 저장한 기간 잔액을 지우고 마감 분개를 역분개하므로, 그 달로 다시 기록하고 다시 마감할 수 있습니다.
- 마감한 기간으로는 기록할 수 없습니다. `effectiveAt`이 마감된 달이면 원장 기록 API와, 그 기록을 부르는 주문 API 모두 `409`입니다.

주문과 원장 기록은 아래처럼 이어집니다 (`order:{주문 번호}`가 `referenceId`).

| 주문 이벤트 | 원장 이벤트 | 분개 |
|---|---|---|
| 주문 생성 (예치금 사용) | `DEPOSIT_RESERVED` | 구매자 예치금 → 예치금 결제 예약금(2110) |
| 결제완료 `PAID` | 결제수단별 `*_PAYMENT_COMPLETED` + `*_SETTLEMENT_RECEIVED` + `DEPOSIT_PAYMENT_COMPLETED` | 미수금(1111/1120/1130) → 주문결제보관금(2100), 바로 PG 정산 입금(미수금 → 보통예금 + 지급수수료), 2110 → 2100 |
| 결제 전 취소 `CREATED → CANCELLED` | `DEPOSIT_RESERVATION_RELEASED` | 2110 → 구매자 예치금 |
| 결제 후 취소 `PAID·PREPARING → CANCELLED` | 결제수단별 `*_PAYMENT_CANCELLED` (+ 카드·휴대폰 `*_SETTLEMENT_CANCELLED`) + `DEPOSIT_PAYMENT_CANCELLED` | 카드·휴대폰은 역분개하고 PG 가 입금액·수수료를 회수, 계좌이체와 예치금은 구매자 예치금으로 환불 |
| 구매확정 `CONFIRMED` | `PURCHASE_CONFIRMED` | 2100 → 판매자 예치금(금액 - 수수료) + 판매수수료 수익(4100) |

금액이 0원인 줄은 기록하지 않습니다. 원장 기록이 실패하면(예치금 부족 등) 주문 변경도 함께 롤백됩니다.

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
│   ├── order/                   주문 컨트롤러와 웹 DTO
│   └── ledger/                  원장 컨트롤러와 웹 DTO
├── usecase/                     유스케이스 (도메인별 하위 패키지)
│   ├── member/                  인터페이스, dto/, impl/
│   ├── order/                   impl/ 이 트랜잭션 경계이자 도메인 간 조율 지점
│   │   └── ledger/              주문 이벤트 → 원장 기록 요청 (OrderLedgerPostings)
│   └── ledger/                  원장 조회, 예치금 충전·결산 정리 분개
├── member/                      Member 도메인
├── order/                       Order 도메인
├── ledger/                      Ledger 도메인 (계정, 분개 규칙, 잔액 전기)
│   ├── domain/                  순수 자바 모델
│   ├── application/             도메인 서비스
│   │   └── port/out/            아웃바운드 포트
│   └── adapter/out/persistence/ JPA 구현
├── common/                      예외, 페이지, 웹 공통 기반 (도메인 참조 금지)
└── config/                      Clock 빈, OpenAPI 설정
```

```
controller ──► usecase ──► {member,order,ledger}/application ──► {member,order,ledger}/domain
                                 ▲
                                 │ (포트 구현, 의존성 역전)
                     {member,order,ledger}/adapter/out/persistence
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
| 가입 후 ledger 계정 생성 | Feign으로 ledger-api 호출 | 같은 트랜잭션에서 `LedgerService.ensureMemberAccount` |
| `GET /me` (`X-Member-Id`) | 있음 | 없음 |
| Consul/Config/Kafka/OpenTelemetry | 있음 | 없음 |

## order-api와 다른 점

| 항목 | order-api | api.ledger.com |
|---|---|---|
| 언어/스택 | Kotlin, Boot 4, JPA(쓰기) + MyBatis(읽기) | Java 21, Boot 3.5, JPA |
| DB | PostgreSQL + Flyway (CHECK 제약, FK) | H2 + `ddl-auto: update` (불변식은 도메인이 검사) |
| 판매자 확인 | Feign으로 member-api 호출 (서킷브레이커, 재시도, 503) | 같은 프로세스의 `MemberService.exists` |
| 원장 연동 | 예치금 예약(동기), 결제완료·취소·구매확정 기록(커밋 뒤, 실패해도 주문은 성공) | 같은 트랜잭션에서 기록 (원장이 실패하면 주문 변경도 롤백) |
| 조회 API | 내 주문 목록, 주문 상세, 주문별 이력, 관리자 목록(`status` 필터), 전체 이력 | 관리자 목록, 전체 이력 (dashboard가 쓰는 것만) |
| `size` 범위 초과 | 1~100으로 잘라서 처리 | `400` |
| 없는 enum 이름 | `400` "요청 형식이 올바르지 않습니다." | `400` 허용 값 목록을 담은 메시지 |
| 시각 타입 | `LocalDateTime` | `Instant` (UTC) |
| 페이지 응답 | `content`, `page`, `size`, `totalElements` | 같은 필드 + `totalPages`, `first`, `last` |
| 메트릭/트레이싱 | Micrometer, OpenTelemetry | 없음 |

## ledger-api와 다른 점

| 항목 | ledger-api | api.ledger.com |
|---|---|---|
| 언어/스택 | Kotlin, Boot 4, JPA(쓰기) + MyBatis(읽기) | Java 21, Boot 3.5, JPA |
| DB | PostgreSQL + Flyway V1~V7 | H2 + `ddl-auto: update`, 시스템 계정 16개는 기동할 때 없는 것만 채움 |
| 잔액 전기 | `UPDATE … FROM` 한 문장으로 검사·갱신 | 잔액 행을 account id 순서로 쓰기 잠금한 뒤 도메인(`LedgerBalance.post`)이 검사·갱신 |
| 회원 계정 코드 | 시퀀스로 10000부터 순번 | `10000 + 회원 id` |
| `POST /transactions` 이벤트 | 13종 모두 (마감 분개 `CLOSING_ENTRY`는 없었음) | `DEPOSIT_CHARGED`, `ADJUSTING_ENTRY`만 (나머지는 주문 유스케이스가 기록) |
| 충전 회원 확인 | 하지 않음 | 없는 회원이면 `400` |
| 없앤 API | — | `GET /transactions/{id}`, `GET /accounts`, `PUT /accounts/members/{id}` (dashboard가 쓰지 않거나 내부 호출용) |
| 동시 기록 충돌 | 먼저 기록된 거래를 돌려줌 | `409` (다시 보내면 기존 거래를 `200`으로 돌려줌) |
| 시각 타입 | `OffsetDateTime` | `Instant` (UTC) |
| 메트릭/트레이싱 | Micrometer, OpenTelemetry | 없음 |

## 운영 전에 채워야 할 것

- 인증/인가 (H2 콘솔과 Swagger UI도 열려 있습니다)
- DB 마이그레이션 도구 (지금은 `ddl-auto: update`에 의존합니다)
- 예치금 출금, 충전 취소 (지금은 예치금이 쌓이기만 합니다)
- 정렬 옵션과 커서 기반 페이징

자세한 내용은 [architecture.md의 13장](architecture.md#13-아직-하지-않은-것)을 참고하세요.
