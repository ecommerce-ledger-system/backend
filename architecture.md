# Architecture

이 프로젝트의 기본 구조를 설명한다. 새 기능이나 새 도메인을 추가할 때는 이 문서의 규칙을 따른다.

- **기술 스택** — Spring Boot 3.5.16 / Java 21 (toolchain) / Gradle 9.2.1 (래퍼 포함)
- **저장소** — H2. 개발용은 파일 기반(`./data/ledger`)이라 재시작해도 데이터가 남고, 테스트는 인메모리를 쓴다.
- **API 문서** — springdoc-openapi. 실행 후 `http://localhost:8080/swagger-ui.html` (스펙 원본은 `/v3/api-docs`)
- **빌드** — `./gradlew build`, **실행** — `./gradlew bootRun`

---

## 1. 한눈에 보기

요청은 네 겹의 경계를 지난다. **경계마다 전용 타입이 있고, 한 계층의 타입이 다음 경계를 그대로 넘지 않는다.**

```
HTTP 요청
   │
   ▼
┌─────────────────────────────────────────────────────────┐
│ controller/            JoinMemberWebRequest ──┐         │  웹 계층
│                        MemberWebResponse ◄────┼──┐      │  HTTP만 안다
└───────────────────────────────────────────────┼──┼──────┘
                                                ▼  │
┌──────────────────────────────────────────────────┼──────┐
│ usecase/               JoinMemberAppRequest ──┐  │      │  유스케이스 계층
│   ├── (interface)      MemberAppResponse ─────┼──┘      │  흐름을 조율한다
│   └── impl/                                   │         │
└───────────────────────────────────────────────┼─────────┘
                                                ▼
┌─────────────────────────────────────────────────────────┐
│ member/application/    MemberService                    │  도메인 서비스
│ member/domain/         Member (순수 자바)                │  규칙을 지킨다
└──────────────────────┬──────────────────────────────────┘
                       │ MemberRepositoryPort (인터페이스)
                       ▼
┌─────────────────────────────────────────────────────────┐
│ member/adapter/out/persistence/   JPA, H2               │  영속성 어댑터
└─────────────────────────────────────────────────────────┘
```

데이터 변환 순서:

```
JoinMemberWebRequest → JoinMemberAppRequest → Member → MemberAppResponse → MemberWebResponse
     (웹 입력)             (유스케이스 입력)     (도메인)   (유스케이스 출력)       (웹 출력)
```

---

## 2. 패키지 구조

```
com.ledger.api
├── LedgerApiApplication.java
│
├── controller/                            ← 웹 계층 (인바운드 어댑터)
│   ├── dto/                               도메인 공통 웹 DTO
│   │   ├── PageWebResponse.java           페이지 응답 (제네릭)
│   │   └── ErrorWebResponse.java          에러 응답 스키마 (OpenAPI 문서용)
│   ├── member/
│   │   ├── MemberController.java          유스케이스 인터페이스에만 의존
│   │   └── dto/                           JoinMemberWebRequest, JoinMemberWebResponse, MemberWebResponse
│   ├── order/
│   │   ├── OrderController.java           주문 생성·상태 변경 (X-Member-Id 헤더)
│   │   ├── AdminOrderController.java      전체 주문·전체 이력 조회
│   │   └── dto/                           CreateOrder~, ChangeOrderStatus~, OrderStatus~, Order~, OrderHistory~
│   ├── demo/
│   │   ├── DemoDataController.java        데모 데이터 생성·전체 초기화 (app.demo-data.enabled 일 때만)
│   │   └── dto/                           DemoDataWebResponse
│   └── ledger/
│       ├── LedgerController.java          거래 목록·기록, 시산표, 계정, 계정별 원장, 기간 목록·시산표·마감
│       └── dto/                           PostLedgerTransaction~, LedgerTransaction~, LedgerEntry~, LedgerAccount~, AccountEntry~,
│                                          AccountingPeriod~, PeriodTrialBalance~, PeriodAccountBalance~
│
├── usecase/                               ← 유스케이스 계층 (도메인별 하위 패키지)
│   ├── member/
│   │   ├── JoinMemberUseCase.java         MemberAppResponse join(JoinMemberAppRequest)
│   │   ├── ReadMemberUseCase.java         readAll(PageQuery) / readById(Long)
│   │   ├── dto/                           JoinMemberAppRequest, MemberAppResponse
│   │   └── impl/                          ★ 트랜잭션 경계가 이 계층에 있다
│   ├── order/
│   │   ├── CreateOrderUseCase.java        판매자 확인(Member) + 주문 생성(Order) + 예치금 예약(Ledger) 조율
│   │   ├── ChangeOrderStatusUseCase.java  상태 변경(Order) + 원장 기록(Ledger) 조율
│   │   ├── ReadOrderUseCase.java          readAll / readAllHistories (관리자용)
│   │   ├── dto/                           CreateOrderAppRequest, ChangeOrderStatusAppRequest,
│   │   │                                  OrderAppResponse, OrderHistoryAppResponse
│   │   ├── ledger/OrderLedgerPostings.java 주문 이벤트 → 원장 기록 요청 (어느 상태에 어떤 분개)
│   │   └── impl/
│   ├── demo/
│   │   ├── DemoDataUseCase.java           데모 데이터 생성 / 전체 초기화
│   │   ├── dto/                           DemoDataAppResponse
│   │   ├── scenario/DemoDataScenario.java 지난달 1일 ~ 지금의 사건을 시각 순으로 다른 유스케이스에 실행
│   │   └── impl/
│   └── ledger/
│       ├── PostLedgerTransactionUseCase.java  예치금 충전·결산 정리 분개 (충전은 회원 확인)
│       ├── ReadLedgerUseCase.java         거래 목록, 시산표, 계정, 계정별 원장, 마감 기간 목록, 기간 시산표
│       ├── CloseAccountingPeriodUseCase.java  월 마감
│       ├── ReopenAccountingPeriodUseCase.java 월 마감 취소
│       ├── ReverseLedgerTransactionUseCase.java 역분개 (API 로 기록한 거래만)
│       ├── dto/
│       └── impl/
│
├── member/                                ← Member 도메인 (헥사고날)
│   ├── domain/
│   │   ├── Member.java                    프레임워크 import 0건, 이메일 불변식 자체 검증
│   │   ├── MemberNotFoundException.java   common의 NotFoundException 상속 (404)
│   │   └── DuplicateEmailException.java   ErrorCode.CONFLICT (409)
│   ├── application/
│   │   ├── MemberService.java             도메인 서비스 (MANDATORY — 경계를 열지 않는다)
│   │   └── port/out/
│   │       └── MemberRepositoryPort.java  아웃바운드 포트 (애플리케이션이 정의)
│   └── adapter/out/persistence/           아웃바운드 어댑터 (JPA 구현)
│       ├── MemberPersistenceAdapter.java  포트 구현, 유일 제약 위반 → DuplicateEmailException
│       ├── MemberJpaEntity.java           영속성 전용 모델 (uk_member_email)
│       ├── MemberJpaRepository.java       Spring Data (package-private)
│       └── MemberMapper.java              도메인 ↔ 엔티티 변환
│
├── order/                                 ← Order 도메인 (헥사고날)
│   ├── domain/
│   │   ├── Order.java                     금액 불변식, 상태 변경(주체 확인 포함)
│   │   ├── OrderHistory.java              변경 이력 (INSERT 전용)
│   │   ├── OrderStatus.java               상태와 전이표, 전이별 허용 주체
│   │   ├── OrderActor.java / PayMethod.java
│   │   ├── FeePolicy.java                 수수료 10%, 원 미만 버림
│   │   └── *Exception.java                400 / 403 / 404 / 409 로 번역되는 업무 예외
│   ├── application/
│   │   ├── OrderService.java              주문 + 이력을 함께 기록 (MANDATORY)
│   │   └── port/out/                      OrderRepositoryPort, OrderHistoryRepositoryPort
│   └── adapter/out/persistence/           orders(@Version), order_histories JPA 구현
│
├── ledger/                                ← Ledger 도메인 (헥사고날)
│   ├── domain/
│   │   ├── LedgerEventType.java           이벤트 20종(PG 정산 입금·회수, 마감 분개, 역분개 포함)과 분개 규칙 (차변 합 = 대변 합), API 로 받는 이벤트 표시
│   │   ├── SystemAccount.java / AdjustmentType.java  시스템 계정과목 16개, 결산 정리 분개 종류
│   │   ├── LedgerTransaction.java / LedgerEntry.java  거래와 분개 (INSERT 전용), 계정별 전기 금액, 역분개 생성
│   │   ├── LedgerAccount.java / LedgerBalance.java    계정, 잔액 (회원 예치금은 0 아래로 못 내려감)
│   │   ├── AccountingPeriod.java          회계 기간 (한국 시간 기준 한 달), 마감 가능 시점
│   │   ├── ClosingLine.java               마감 분개로 0 으로 만들 손익 계정과 잔액
│   │   ├── PeriodBalance.java / AccountMovement.java / PeriodTrialBalance.java  기간 잔액, 기간 분개 합계, 기간 시산표
│   │   └── *Exception.java                400 / 404 / 409 / 500 으로 번역되는 업무 예외
│   ├── application/
│   │   ├── LedgerService.java             기록·전기·조회 (MANDATORY), 회원 계정 확보, 마감된 기간 기록 거부
│   │   ├── LedgerPeriodService.java       월 마감, 기간 시산표 (MANDATORY)
│   │   └── port/out/                      LedgerAccountRepositoryPort, LedgerTransactionRepositoryPort,
│   │                                      AccountingPeriodRepositoryPort
│   └── adapter/out/persistence/           6개 테이블 JPA 구현, 잔액 쓰기 잠금, SystemAccountInitializer
│
├── common/                                ← 도메인에 종속되지 않는 공통 기반
│   ├── exception/
│   │   ├── BusinessException.java         모든 업무 예외의 최상위 (abstract)
│   │   ├── ErrorCode.java                 NOT_FOUND / INVALID_INPUT / FORBIDDEN / CONFLICT / INTERNAL_ERROR
│   │   ├── NotFoundException.java
│   │   ├── InvalidInputException.java
│   │   └── ConflictException.java         지금 상태에서 처리할 수 없음 (409)
│   ├── page/
│   │   ├── PageQuery.java                 페이지 요청 (프레임워크 중립)
│   │   └── PageResult.java                페이지 결과 (프레임워크 중립)
│   ├── time/
│   │   └── OverridableClock.java          평소엔 실제 시각, at() 안에서만 그 스레드의 시각을 바꾸는 Clock
│   └── web/
│       ├── GlobalExceptionHandler.java    예외 → HTTP 번역이 일어나는 유일한 지점
│       └── ErrorResponse.java
│
└── config/
    ├── AppConfig.java                     Clock 빈 (OverridableClock)
    └── OpenApiConfig.java                 OpenAPI 문서 메타데이터
```

도메인이 여럿이 되면서 `usecase/`와 `controller/`를 도메인별 하위 패키지로 나눴다. 여러 도메인이 함께 쓰는 웹 DTO(`PageWebResponse`, `ErrorWebResponse`)만 `controller/dto/`에 남는다.

---

## 3. 각 계층의 책임

### controller/ — 웹 계층

HTTP를 유스케이스 호출로 번역하는 일만 한다.

- **한다** — 요청 본문 바인딩, Bean Validation(`@Valid`), 상태 코드와 `Location` 헤더 결정, WebRequest ↔ AppRequest/AppResponse 변환
- **하지 않는다** — 업무 규칙 판단, 트랜잭션 관리, 도메인 모델 직접 사용

`MemberController`는 유스케이스 인터페이스 두 개(`JoinMemberUseCase`, `ReadMemberUseCase`)만 주입받는다. 구현체도 `MemberService`도 알지 못한다.

웹 계층은 도메인 enum(`PayMethod`, `OrderStatus`)도 모른다. 요청의 결제수단·상태는 문자열로 받아 유스케이스까지 넘기고, 도메인의 `from(String)`이 해석한다. 없는 이름이면 `InvalidInputException`(400)이다.

### usecase/ — 유스케이스 계층

"무엇을 할 수 있는가"를 인터페이스로 드러내고, 구현체가 그 흐름을 조율한다.

- **인터페이스** — 유스케이스 단위로 하나씩. 호출자(컨트롤러, 배치, 메시지 컨슈머)는 이것만 본다.
- **구현체** — 도메인 서비스를 호출하고, 돌아온 도메인 모델을 `~AppResponse`로 변환해 내보낸다. **트랜잭션 경계와 도메인 간 조율이 여기 있다.**

이 계층은 **여러 도메인에 걸친 흐름을 조율할 자리**다. `CreateOrderUseCaseImpl`이 그 예다. 판매자가 회원인지(`MemberService.exists`) 확인한 뒤 주문을 만든다(`OrderService.create`). 두 도메인 서비스는 서로를 모른다. 자세한 규칙은 6장을 참고한다.

### member/ — 도메인

헥사고날(포트/어댑터) 구조를 따른다.

- `domain/Member` — 프레임워크 의존이 전혀 없다. `email` 필수, 255자 이하, 최소 형식 같은 불변식을 생성 시 스스로 검증하고, 위반 시 `InvalidInputException`을 던진다.
- `application/MemberService` — 가입(중복 확인 후 저장), 목록, 상세 조회를 수행한다. 아웃바운드 포트에만 의존하므로 JPA를 모른다. **트랜잭션을 스스로 열지 않고**(`Propagation.MANDATORY`) 호출자의 것에 참여만 한다.
- `application/port/out/MemberRepositoryPort` — **애플리케이션이 정의하고 어댑터가 구현한다**(의존성 역전). 시그니처에 JPA 타입이 없어서 구현을 JDBC나 인메모리 가짜 객체로 바꿔도 위 계층은 그대로다.
- `adapter/out/persistence` — 포트의 JPA 구현. 도메인 `Member`와 `MemberJpaEntity`를 분리하고 `MemberMapper`로 변환한다.

### order/ — 도메인

- `domain/Order` — 금액 불변식(결제 금액·예치금 0 이상, 합 1원 이상, 자기 주문 금지)을 생성 시 검사하고, 수수료는 `FeePolicy`로 계산한다. `changeStatus(to, memberId, now)`가 요청한 회원이 구매자인지 판매자인지 가리고, `OrderStatus`의 전이표에 따라 그 입장에서 할 수 있는 전이인지 확인한다.
- `application/OrderService` — 주문과 변경 이력을 **항상 함께** 기록한다. `MANDATORY`라 둘이 한 트랜잭션에 묶인다.
- `adapter/out/persistence` — `orders`는 `@Version`으로 낙관적 락을 건다. 상태 변경을 저장할 때 즉시 flush해서 버전 충돌을 그 자리에서 `OrderConcurrentModificationException`(409)으로 바꾼다.

### ledger/ — 도메인

- `domain/LedgerEventType` — 업무 이벤트마다 분개 규칙을 갖는다. 계정과 차변·대변은 원장이 정하고, 부르는 쪽은 금액·회원 같은 값(`PostingInput`)만 넘긴다. `LedgerTransaction.postingsOf`가 입력을 검사하고 차변 합 = 대변 합을 확인한다.
- `domain/LedgerBalance.post` — 정상 잔액 방향 기준으로 잔액을 더한다. 회원 계정(회원 예치금)이 0 아래로 내려가면 `InsufficientDepositException`(409)을 던지고 바꾸지 않는다.
- `application/LedgerService` — 같은 (eventType, eventId)가 있으면 기존 거래를 돌려준다(멱등). 없으면 거래·분개를 INSERT하고, 계정별로 합친 금액을 **account id 오름차순으로 잔액을 쓰기 잠금하며** 전기한다. 같은 순서로 잠그므로 동시 전기끼리 교착하지 않는다.
- `adapter/out/persistence` — `ledger_balances`를 `PESSIMISTIC_WRITE`로 읽는다. 유일 제약 위반(같은 이벤트·같은 회원 계정의 동시 기록)과 잠금 대기 실패는 `LedgerConcurrentModificationException`(409)으로 바꾼다. `SystemAccountInitializer`가 기동할 때 시스템 계정과 잔액 행을 없는 것만 채운다.
- `application/LedgerPeriodService` — 월 마감과 기간 시산표. 아래 "회계 기간"을 본다.

#### 회계 기간 (월 마감)

- **기간** — 한국 시간(Asia/Seoul) 기준 한 달, [1일 00:00, 다음 달 1일 00:00). 거래는 `effective_at`이 속한 달에 들어간다. `accounting_periods`에는 **마감한 기간만** 남는다. 가장 늦게 끝나는 마감 기간의 끝이 마감선(closedThrough)이다.
- **마감** — 끝난 기간만, 오래된 것부터 차례로 마감한다. 마감선과 이 기간 사이에 거래가 있으면 그 달부터 마감해야 한다. 거래가 없는 달은 건너뛸 수 있다. 마감하면 직전 마감 기간의 기말 잔액을 기초 잔액으로, 이 기간 분개를 `ledger_entries`에서 집계해 계정별 `period_balances`를 저장한다. 기초 잔액도 분개도 없는 계정은 행을 만들지 않는다(행이 없으면 0). `ledger_balances`를 복사하지 않으므로, 결산 정리 분개를 다음 달에 그 달 날짜로 넣어도 맞는 기간에 들어간다.
- **마감된 기간 기록 거부** — `LedgerService.post`는 `effective_at`이 마감선 이전이면 `LedgerPeriodClosedException`(409)을 던진다. 같은 (eventType, eventId) 재요청은 그보다 먼저 기존 거래를 돌려준다.
- **마감과 기록이 겹칠 때** — 모든 분개 규칙은 시스템 계정을 하나 이상 쓴다(`LedgerEventTypeTest`가 확인). 마감은 먼저 **시스템 계정 잔액 16행을 account id 오름차순으로 쓰기 잠금**하고, 기록은 잔액을 잠근 **뒤에** 마감선을 확인한다. 그래서 기록이 먼저 잠갔으면 마감이 그 커밋을 기다렸다가 집계에 넣고, 마감이 먼저 잠갔으면 기록이 마감 커밋 뒤 마감선을 보고 거부된다. 잠그는 순서가 전기와 같아 교착하지 않는다. 대신 마감하는 동안 모든 기록이 잠깐 멈춘다.
- **마감 분개** — 마감은 잔액을 잠근 뒤, 기간 잔액을 저장하기 전에 `CLOSING_ENTRY`를 `LedgerService.post`로 기록한다. 마감 직전 수익·비용 계정 잔액을 반대쪽에 같은 금액으로 기록해 0으로 만들고(음수 잔액이면 같은 쪽), 차액(당기순이익)을 이익잉여금(3100)에 넘긴다(순이익이면 대변, 순손실이면 차변). effectiveAt은 기간 끝 1µs 전이라 그 기간에 들어가고, eventId는 `period:2026-11:1`처럼 차수를 붙인다(마감 취소 뒤 다시 마감하면 `:2`). 손익 잔액이 모두 0이면 기록하지 않는다. 진짜 거래라 `ledger_balances`도 함께 바뀌므로, 지금 잔액 시산표(`/trial-balance`)에서도 마감한 기간의 손익은 3100에 들어가 있다.
- **마감 취소** — 가장 최근에 마감한 기간만, 시스템 계정 잔액을 모두 잠근 뒤 취소한다(뒤 기간의 기초 잔액이 앞 기간의 기말 잔액이라 앞 기간은 먼저 취소할 수 없다). `period_balances`와 `accounting_periods` 행을 지워 마감선을 직전 마감 기간으로 되돌린 다음, 그 기간의 마감 분개를 같은 시각으로 역분개해 손익 계정 잔액을 되살린다. 원장은 지우지 않으므로 마감·취소 이력은 `referenceId=period:2026-11` 거래로 남는다.
- **역분개** — `REVERSAL` 거래는 원 거래의 분개를 차변·대변만 바꿔 같은 금액으로 기록한다. eventId는 원 거래 id라 (REVERSAL, 원 거래 id) 유일 제약으로 한 거래는 한 번만 역분개되고, referenceId는 원 거래와 같다. `ledger_transactions.reversal_of`에 원 거래 id를 남긴다. 기간 집계(기간 시산표의 수정 전 잔액 포함)에서는 원 거래 종류로 센다(결산 정리 분개의 역분개는 정리 분개 몫, 마감 분개의 역분개는 마감 분개 몫). API는 `isManual` 이벤트(충전, 결산 정리 분개)의 거래만 받는다. 주문 거래는 주문 상태와 함께 움직여야 해서 주문 상태 변경으로, 마감 분개는 마감 취소로 되돌린다.
- **PG 정산 입금** — 결제완료 직후 PG 가 대금을 바로 입금한다고 본다. `OrderLedgerPostings`가 결제완료 분개 바로 뒤에 `*_SETTLEMENT_RECEIVED`(보통예금 amount - fee, 지급수수료 fee / 채권 amount)를 같은 주문 이력 event_id 로 함께 기록하므로, 결제수단 채권(1111/1120/1130)은 결제가 끝나면 0 이다. 수수료율은 카드 2.2%, 계좌이체 1.0%, 휴대폰 3.5%(천분율 정수, 원 미만 버림)다. 카드·휴대폰 결제 후 취소는 결제취소(채권 대변)와 함께 `*_SETTLEMENT_CANCELLED`(채권 amount / 보통예금 amount - fee, 지급수수료 fee)로 PG 가 입금액과 수수료를 돌려받는다. 계좌이체 취소는 구매자 예치금으로 돌려주므로 정산 입금을 되돌리지 않는다. 정산 입금·회수는 주문 이벤트처럼 API 로 기록하거나 역분개할 수 없다.
- **자동 역분개** — 결산 정리 분개 요청에 `autoReverse`를 주면 `PostLedgerTransactionUseCaseImpl`이 같은 트랜잭션에서 다음 달 1일 00:00(한국 시간)자 역분개를 기록한다. 새로 기록했을 때만 역분개하므로 재요청이 역분개를 더 만들지 않는다. 역분개는 미래 날짜지만 지금 기록하므로 `ledger_balances`(지금 잔액)에서는 바로 상쇄되고, 기간 시산표에서는 다음 달 거래로 들어간다. 어느 정리 분개에 쓸지는 부르는 쪽이 정한다(대손충당금처럼 남아야 하는 것에는 쓰지 않는다).
- **손익 계정** — 마감 분개로 기말 잔액이 0이 되므로 다음 기간 기초 잔액도 0이다. 다른 계정은 직전 기말 잔액이 기초 잔액이다. 기간 시산표의 `preClosingBalance`(마감 분개 전, 수정 후)가 그 기간 손익이고, `netIncome`은 수익 합 - 비용 합이다. 마감 전인 기간은 마감 분개가 없으니 `preClosingBalance` = `closingBalance`다.
- **기간 시산표** — 마감된 기간은 저장된 값을, 마감 전 기간은 "직전 마감 잔액 + 그 뒤 분개"로 계산한다. 수정 전 기말 잔액은 **그 기간의** 결산 정리 분개만 뺀다.

### common/ — 공통 기반

**개별 도메인을 참조하지 않는다.** `common`에서 `com.ledger.api.member`를 import하면 규칙 위반이다.

---

## 4. 네이밍 규칙

| 경계 | 접미사 | 위치 | 예시 |
|---|---|---|---|
| 웹 입력 | `~WebRequest` | `controller/dto` | `JoinMemberWebRequest` |
| 웹 출력 | `~WebResponse` | `controller/dto` | `MemberWebResponse`, `JoinMemberWebResponse` |
| 유스케이스 입력 | `~AppRequest` | `usecase/dto` | `JoinMemberAppRequest` |
| 유스케이스 출력 | `~AppResponse` | `usecase/dto` | `MemberAppResponse` |
| 유스케이스 | `~UseCase` / `~UseCaseImpl` | `usecase`, `usecase/impl` | `JoinMemberUseCase` |
| 아웃바운드 포트 | `~Port` | `*/application/port/out` | `MemberRepositoryPort` |
| 아웃바운드 어댑터 | `~Adapter` | `*/adapter/out/*` | `MemberPersistenceAdapter` |

DTO는 모두 `record`로 만든다.

**예외.**

식별자 하나만 받는 `readById(Long)`는 `~AppRequest`로 감싸지 않는다. 본문이 없는 요청까지 래퍼를 만들면 이름만 늘어난다.

---

## 5. 의존 규칙

화살표 방향으로만 의존한다. 반대 방향 import가 생기면 설계가 깨진 것이다.

```
controller ──► usecase ──► member/application ──► member/domain
                                 ▲
                                 │ (포트 구현, 의존성 역전)
                     member/adapter/out/persistence

common ◄── 누구나 참조 가능 / common은 아무 도메인도 참조하지 않음
```

### 규칙은 테스트가 강제한다

이 장의 규칙은 **실행되는 테스트**다. `ArchitectureTest`가 컴파일된 클래스의 의존 그래프를 읽어 검사하고, 어기면 빌드가 실패한다.

```bash
./gradlew test --tests 'com.ledger.api.ArchitectureTest'
```

| # | 규칙 | 뜻 |
|---|---|---|
| 1 | `계층_의존_방향` | 컨트롤러→유스케이스→도메인서비스 방향으로만 접근 |
| 2 | `도메인은_프레임워크를_모른다` | `..domain..`에 jakarta/spring/hibernate 의존 없음 |
| 3 | `도메인서비스는_JPA를_모른다` | `..application..`에 영속성 기술 의존 없음 |
| 4 | `컨트롤러는_도메인모델을_모른다` | 웹 계층은 `~AppResponse`까지만 본다 |
| 5 | `common은_도메인을_모른다` | 공통 기반이 개별 도메인에 종속되지 않음 |
| 6 | `컨트롤러는_유스케이스_구현체를_모른다` | 인터페이스에만 의존 |
| 7 | `도메인서비스는_다른_도메인을_모른다` | 6장 규칙 1 |
| 8–12 | `*_네이밍` | 4장 네이밍 규칙 (웹/앱 DTO, 유스케이스, 포트) |
| 13 | `도메인서비스는_트랜잭션을_열지_않는다` | `MANDATORY` 확인 |
| 14 | `유스케이스_구현체는_트랜잭션_경계다` | `@Transactional` 확인 |

**7번 규칙은 도메인이 늘어도 고치지 않는다.** 클래스의 패키지에서 도메인 이름을 뽑아 비교하는 방식이라, `account`를 추가하면 자동으로 검사 대상에 들어온다. 다만 도메인이 아닌 기반 패키지를 새로 만들면 `ArchitectureTest.NON_DOMAIN_PACKAGES`에 등록해야 한다.

---

## 6. 도메인 간 협력과 트랜잭션

### 규칙 1 — 도메인 서비스끼리 직접 호출하지 않는다

```java
// ❌ MemberService 가 AccountService 를 주입받는다
public class MemberService {
    private final AccountService accountService;   // 도메인 간 의존이 그래프로 엉킨다
}

// ✅ 유스케이스 구현체가 둘 다 호출한다
@Service
public class JoinMemberUseCaseImpl implements JoinMemberUseCase {
    private final MemberService memberService;
    private final AccountService accountService;

    @Override
    @Transactional
    public MemberAppResponse join(JoinMemberAppRequest request) {
        Member member = memberService.join(request.email());
        accountService.openFor(member.getId());
        return MemberAppResponse.from(member);
    }
}
```

도메인 간 흐름은 전부 `usecase/impl/` 한 곳에 모이므로, "무엇이 무엇을 부르는지"를 그 디렉터리만 읽으면 파악할 수 있다.

실제 예: 가입(`JoinMemberUseCaseImpl`)은 회원과 회원 예치금 계정을, 주문 생성(`CreateOrderUseCaseImpl`)은 주문과 예치금 예약을, 상태 변경(`ChangeOrderStatusUseCaseImpl`)은 주문·이력과 원장 기록을 한 트랜잭션에서 만든다. 어느 주문 이벤트에 어떤 원장 이벤트를 기록할지는 `usecase/order/ledger/OrderLedgerPostings`에 모여 있다. Order 도메인도 Ledger 도메인도 서로를 모른다.

order-api·ledger-api가 HTTP로 나뉘어 있던 때는 상태 변경을 커밋한 **뒤** 원장에 기록하고 실패하면 로그만 남겼다(주문은 바뀌었는데 원장에 없는 상태가 생길 수 있었다). 한 프로세스가 된 지금은 원장 기록이 실패하면(예치금 부족 등) 주문 변경도 롤백된다.

### 규칙 2 — 트랜잭션 경계는 유스케이스 구현체에 있다

| 계층 | 선언 | 역할 |
|---|---|---|
| `*UseCaseImpl` | `@Transactional` (조회는 `readOnly = true`) | **경계를 연다** |
| `*Service` (도메인) | `@Transactional(propagation = MANDATORY)` | 호출자의 트랜잭션에 **참여만 한다** |

`MANDATORY`면 트랜잭션 없이 도메인 서비스를 부르는 순간 `IllegalTransactionStateException`이 난다. 경계를 빠뜨린 호출이 조용히 개별 커밋되지 않는다.

`usecase/TransactionBoundaryTest`가 검증하는 것:

- 트랜잭션 없이 `memberService.join(...)` → 예외
- 유스케이스를 통한 호출 → 정상
- 한 경계 안의 두 쓰기 중간에 실패 → **둘 다 롤백**
- 중복 이메일로 실패한 가입 → 행이 늘지 않음

---

## 7. 예외 처리

도메인은 HTTP를 모르고, HTTP 번역은 한 곳에서만 일어난다.

```
MemberNotFoundException  extends  NotFoundException  extends  BusinessException (NOT_FOUND)
DuplicateEmailException  extends                              BusinessException (CONFLICT)
                                                                 │ ErrorCode
                                                                 ▼
                                                GlobalExceptionHandler
                                                     ErrorCode → HttpStatus
```

| 상황 | 응답 |
|---|---|
| 없는 회원 조회 | 404 |
| 이미 가입된 이메일 | 409 |
| 자기 자신에게 주문, 없는 판매자, 금액 규칙 위반, 없는 결제수단·상태 이름 | 400 |
| `X-Member-Id` 헤더 누락 | 400 |
| 주문 당사자가 아님, 그 전이를 할 수 없는 입장(예: 판매자가 결제) | 403 |
| 없는 주문 | 404 |
| 현재 상태에서 갈 수 없는 상태, 동시 상태 변경(버전 충돌) | 409 |
| `@Valid` 실패 (이메일 형식 등) | 400 + `fieldErrors` |
| `page`/`size` 범위 초과 | 400 |
| 깨진 JSON 본문, 경로 변수 타입 불일치 | 400 |
| 그 외 모든 예외 | 500 (내부 메시지 숨기고 서버에만 로깅) |

응답 본문 형식:

```json
{
  "timestamp": "2026-12-13T05:51:09.986249Z",
  "status": 404,
  "error": "Not Found",
  "message": "회원을 찾을 수 없습니다. id=99999"
}
```

`fieldErrors`는 검증 실패 시에만 직렬화된다.

**중복 가입은 두 겹으로 막는다.** `MemberService`가 먼저 `existsByEmail`로 확인하고, 동시 가입으로 둘 다 확인을 통과한 경우에는 DB의 `uk_member_email` 유일 제약이 막는다. 어댑터가 즉시 flush해서 위반을 그 자리에서 `DuplicateEmailException`으로 바꾼다.

**입력 검증도 두 겹이다.** `JoinMemberWebRequest`의 Bean Validation(`@NotBlank @Email @Size(max=255)`)이 HTTP 입구에서 거르고, `Member`가 불변식을 다시 검사한다. 후자는 웹을 거치지 않는 호출자를 위한 2차 방어선이다.

---

## 8. 페이지네이션과 API 문서

### 페이지네이션

`GET /api/v1/members?page=0&size=20`

```json
{
  "content": [ { "id": 3, "email": "c@example.com", "createdAt": "...", "updatedAt": "..." } ],
  "page": 0, "size": 2, "totalElements": 3, "totalPages": 2,
  "first": true, "last": false
}
```

기본값은 `page=0`, `size=20`이고 `size`는 1~100이다. 범위를 벗어나면 `400`이 난다. 정렬은 최근 가입 순(`id` 내림차순) 고정이다.

**Spring Data 의 `Pageable`/`Page` 를 쓰지 않는다.** 도메인 서비스가 참조하면 `도메인서비스는_JPA를_모른다`에 걸리므로, 프레임워크 중립 타입을 `common/page/`에 두고 변환은 영속성 어댑터에서만 한다.

```
PageQuery                  (common/page)   page, size — 생성자에서 범위 검증
    ↓ 포트 → 도메인 서비스 → 유스케이스까지 그대로 전달
PageRequest (id DESC)      (adapter)       ← 어댑터에서만 변환
    ↓
Page<MemberJpaEntity>      (adapter)
    ↓
PageResult<Member>         (common/page)   map(MemberAppResponse::from)
PageResult<MemberAppResponse>
    ↓ PageWebResponse.from(result, MemberWebResponse::from)
PageWebResponse<MemberWebResponse>         (controller/dto)
```

### API 문서

springdoc-openapi 가 컨트롤러와 DTO를 읽어 OpenAPI 스펙을 생성한다.

| 경로 | 내용 |
|---|---|
| `/swagger-ui.html` | 브라우저에서 보고 직접 호출 |
| `/v3/api-docs` | OpenAPI 3 스펙 (JSON) |

**애너테이션은 웹 계층에만 붙인다.** `@Tag`, `@Operation`, `@ApiResponse` 는 컨트롤러에, `@Schema` 는 `controller/dto` 에만 둔다.

---

## 9. 영속성

- 도메인 `Member`와 `MemberJpaEntity`는 **별도 클래스**다. 테이블 구조가 바뀌어도 매퍼만 고치면 된다.
- 회원 정보 수정 기능이 없으므로 어댑터의 `save()`는 새 회원만 받는다. 이미 id가 있는 회원을 넘기면 `IllegalStateException`이 난다.
- 시각은 `Clock`(UTC)으로 도메인 서비스가 채운다. 테스트에서 고정 시각을 쓸 수 있다.
- 스키마는 `ddl-auto: update`로 생성된다. 운영에 쓸 거라면 Flyway/Liquibase로 옮겨야 한다.

```sql
create table member (
    id bigint generated by default as identity,
    created_at timestamp(6) with time zone not null,
    email varchar(255) not null,
    updated_at timestamp(6) with time zone not null,
    primary key (id)
)

alter table if exists member
   add constraint uk_member_email unique (email)
```

```sql
create table orders (
    no bigint generated by default as identity,   -- 주문 번호
    buyer_id bigint not null,
    seller_id bigint not null,
    pay_method varchar(30) not null,
    amount bigint not null,                         -- 수수료를 뺀 금액
    fee bigint not null,
    deposit_amount bigint not null,                 -- 예치금 사용 금액 (주문할 때 원장에 예약)
    status varchar(30) not null,
    version bigint not null,                        -- 낙관적 락
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null,
    primary key (no)
)

create table order_histories (
    id bigint generated by default as identity,
    order_no bigint not null,
    from_status varchar(30),                        -- 생성 이력은 null
    to_status varchar(30) not null,
    changed_by bigint not null,                     -- 변경한 회원 id
    reason varchar(255),
    created_at timestamp(6) with time zone not null,
    primary key (id)
)
create index ix_order_histories_order on order_histories (order_no, id)
```

```sql
create table ledger_accounts (                      -- 계정과목. 시스템 계정 16개 + 회원 계정(회원당 하나)
    account_id bigint generated by default as identity,
    account_code varchar(100) not null,             -- 시스템 1100…5200, 회원 10000 + 회원 id
    account_name varchar(100) not null,
    account_type varchar(20) not null,              -- ASSET / LIABILITY / EQUITY / REVENUE / EXPENSE
    normal_balance varchar(6) not null,             -- DEBIT / CREDIT
    currency varchar(3) not null,
    owner_type varchar(20), owner_id bigint,        -- 회원 계정이면 MEMBER, 회원 id
    created_at timestamp(6) with time zone not null,
    primary key (account_id),
    constraint uk_ledger_accounts_code unique (account_code),
    constraint uk_ledger_accounts_owner unique (owner_type, owner_id)
)

create table ledger_transactions (                  -- 원장 거래 (INSERT 전용)
    transaction_id bigint generated by default as identity,
    event_type varchar(50) not null, event_id varchar(100) not null,
    reference_id varchar(100) not null,             -- order:1, member:3, adjustment:ACCRUED_EXPENSE
    effective_at timestamp(6) with time zone not null,
    recorded_at timestamp(6) with time zone not null,
    memo varchar(200),
    reversal_of bigint,                             -- 역분개(REVERSAL)면 원 거래 id
    primary key (transaction_id),
    constraint uk_ledger_transactions_event unique (event_type, event_id)   -- 멱등
)
create index idx_ledger_transactions_effective on ledger_transactions (effective_at)   -- 기간 집계·마감선 확인

create table ledger_entries (                       -- 분개 (INSERT 전용)
    entry_id bigint generated by default as identity,
    transaction_id bigint not null, account_id bigint not null,
    direction varchar(6) not null, amount bigint not null,
    created_at timestamp(6) with time zone not null,
    primary key (entry_id)
)

create table ledger_balances (                      -- 계정별 잔액 (전기 때 쓰기 잠금 후 갱신)
    account_id bigint not null,
    debit_total bigint not null, credit_total bigint not null,
    balance bigint not null,                        -- 정상 잔액 방향 기준
    version bigint not null,                        -- 잔액이 바뀐 횟수
    updated_at timestamp(6) with time zone not null,
    primary key (account_id)
)

create table accounting_periods (                   -- 마감한 회계 기간 (한국 시간 기준 한 달). 마감 취소 때 지운다
    period_id bigint generated by default as identity,
    period_code varchar(7) not null,                -- 2026-11
    start_at timestamp(6) with time zone not null,  -- 포함
    end_at timestamp(6) with time zone not null,    -- 미포함. max(end_at) 이 마감선
    closed_at timestamp(6) with time zone not null,
    primary key (period_id),
    constraint uk_accounting_periods_code unique (period_code),
    constraint uk_accounting_periods_start unique (start_at)
)

create table period_balances (                      -- 기간별 계정 잔액 (마감 때 INSERT, 빈 계정은 행 없음)
    period_id bigint not null, account_id bigint not null,
    opening_balance bigint not null,                -- 직전 기간 기말 잔액
    period_debit bigint not null, period_credit bigint not null,        -- 결산 정리 분개 포함
    adjusting_debit bigint not null, adjusting_credit bigint not null,  -- 그중 결산 정리 분개 몫
    closing_debit bigint default 0 not null, closing_credit bigint default 0 not null,  -- 그중 마감 분개 몫
    closing_balance bigint not null,                -- 기말 잔액 (마감 분개 후)
    primary key (period_id, account_id)
)
```

ledger-api의 Flyway 마이그레이션(V1~V7)은 옮기지 않았다. 스키마는 `ddl-auto`가, 시스템 계정 기준 데이터는 `SystemAccountInitializer`가 만든다. 기존 회원은 계정이 없다가 처음 쓸 때(충전, 예치금 주문, 판매 대금 적립) 만들어진다.

order-api에 있던 CHECK 제약(금액 양수, 구매자≠판매자, 예치금 범위)과 외래 키는 `ddl-auto`로 만들 수 없어 도메인 불변식이 대신 지킨다. 구매자·판매자·상태별 조회 API를 옮기지 않았으므로 그 인덱스도 없다.

`http://localhost:8080/h2-console`에서 `jdbc:h2:file:./data/ledger`로 접속해 데이터를 직접 볼 수 있다.

### 데모 데이터

`POST /api/v1/admin/demo-data`가 지난달 1일 00:00(한국 시간)부터 지금까지의 데이터를 만들고, `DELETE`가 전체를 초기화한다. `app.demo-data.enabled: true`일 때만 컨트롤러가 등록된다(개발·테스트 기본값 true).

- **구조** — `DemoDataUseCaseImpl`(usecase/demo/impl)이 경계다. 생성은 `DemoDataScenario`(usecase/demo/scenario)가 회원가입·주문·원장 기록 유스케이스를 차례로 호출한다. 저장소에 직접 넣지 않으므로 주문 규칙, 이력, 분개가 실제 API와 같다.
- **시각** — 사건마다 `OverridableClock.at(사건 시각)` 안에서 실행해 주문 시각, 주문 이력, 원장 `effective_at`·`recorded_at`이 그 과거 시각으로 남는다. 바뀐 시각은 생성 중인 스레드에만 보이므로 그동안 들어온 API 요청은 실제 시각을 쓴다. 사건은 시각 순으로 실행되고, 지금보다 뒤의 사건은 만들지 않는다(최근 주문은 결제·배송 중간에 멈춰 있다).
- **트랜잭션** — 생성은 `NOT_SUPPORTED`로 묶지 않아, 사건마다 해당 유스케이스가 트랜잭션을 연다(실제 API 호출과 같은 단위). 삭제는 한 트랜잭션에서 주문 → 회원 → 원장 순으로 지운다. 원장은 `LedgerPeriodService.deleteAll`이 마감처럼 시스템 계정 잔액을 먼저 잠근 뒤 마감 기간, 거래·분개, 회원 예치금 계정과 잔액을 지우고 시스템 계정 잔액을 0으로 만든다. 시스템 계정은 남는다.
- **충돌 방지** — 회원·주문·원장 거래·마감 기간 중 하나라도 있으면 생성은 `409`다(다른 데이터와 섞이지 않게). 생성과 삭제는 한 인스턴스 안에서 한 번에 하나만 돌고, 겹치면 `409`다.
- **만드는 것** — 회원 10명(구매자 6, 판매자 4), 예치금 충전과 추가 충전, 중복 충전과 역분개, 하루 1~3건의 주문(카드·계좌이체·휴대폰 × 예치금 미사용·일부·전액, 미결제, 결제 전·후 취소, 준비 중 취소, 배송, 구매확정, 반품), PG 정산 입금·회수는 결제완료·취소 때 주문 유스케이스가 함께 기록한다. 결산 정리 분개는 만들지 않는다.
- **하지 않는 것** — 기간 마감. 지난달은 바로 마감해 볼 수 있고, 이번 달은 이어서 기록할 수 있다.

---

## 10. 테스트 전략

계층이 분리된 만큼 테스트도 필요한 만큼만 띄운다. **총 220건.**

| 테스트 | 건수 | 띄우는 것 | 보는 것 |
|---|---|---|---|
| `ArchitectureTest` | 14 | 없음 (클래스 파일 분석) | 이 문서의 구조 규칙 |
| `member/domain/MemberTest` | 9 | 없음 (순수 자바) | 이메일 불변식 |
| `order/domain/OrderTest` | 12 | 없음 (순수 자바) | 금액 불변식, 상태 변경 주체 |
| `order/domain/OrderStatusTest` | 21 | 없음 (순수 자바) | 전이표, 이름 해석 |
| `order/domain/FeePolicyTest` | 9 | 없음 (순수 자바) | 10% 버림, 넘침 |
| `ledger/domain/LedgerEventTypeTest` | 53 | 없음 (순수 자바) | 분개 균형, 이벤트별 입력·계정, 전기 순서, 모든 이벤트가 시스템 계정을 씀, PG 정산 입금·회수, 마감 분개(순이익·순손실·음수 잔액·입력 검사), 역분개 생성 |
| `ledger/adapter/out/persistence/LedgerSchemaTest` | 1 | 스프링 + H2 | `event_type` 이 varchar 인지 (DB ENUM 이면 새 이벤트를 기존 DB 에 저장하지 못함) |
| `ledger/domain/LedgerBalanceTest` | 4 | 없음 (순수 자바) | 정상 잔액 방향, 회원 예치금 음수 금지 |
| `ledger/domain/AccountingPeriodTest` | 9 | 없음 (순수 자바) | 한국 시간 기준 기간 경계, 마감 가능 시점, 기간 형식 |
| `ledger/domain/PeriodBalanceTest` | 8 | 없음 (순수 자바) | 기초 + 기간 분개 = 기말, 수정 전·마감 전 잔액, 빈 계정, 역분개를 원 거래 종류로 셈 |
| `usecase/member/MemberUseCaseTest` | 2 | 없음 (Mockito) | 회원·예치금 계정 함께 생성, AppResponse 변환 |
| `usecase/order/OrderUseCaseTest` | 4 | 없음 (Mockito) | 판매자 확인·예치금 예약·원장 기록(결제완료 + 정산 입금) 조율, 이름 해석 |
| `member/application/MemberServiceTest` | 4 | 없음 (포트 가짜 구현) | 가입·중복·조회·페이징 |
| `order/application/OrderServiceTest` | 4 | 없음 (포트 가짜 구현) | 주문·이력 함께 기록, 정렬 |
| `usecase/member/TransactionBoundaryTest` | 4 | 스프링 + H2 | 트랜잭션 경계와 롤백 |
| `usecase/order/OrderTransactionBoundaryTest` | 6 | 스프링 + H2 | 주문·이력 함께 롤백, 동시 변경 충돌 |
| `controller/member/MemberControllerTest` | 7 | 스프링 + H2 | 전 구간 통합 (201/409/400/404, 페이징) |
| `controller/order/OrderControllerTest` | 17 | 스프링 + H2 | 전 구간 통합 (201/400/403/404/409, 예치금 부족 롤백, dashboard 응답 모양) |
| `controller/order/OrderLedgerIntegrationTest` | 5 | 스프링 + H2 | 주문 흐름별 원장 이벤트와 잔액 (결제완료 직후 정산 입금, 구매확정, 결제 전·후 취소와 정산 회수) |
| `controller/ledger/LedgerControllerTest` | 6 | 스프링 + H2 | 충전, 멱등, 거절되는 이벤트, 시산표, 계정별 원장 |
| `controller/ledger/LedgerPeriodTest` | 4 | 스프링 + H2 | 월 마감 흐름(기간 잔액, 마감 분개와 순이익 이월, 마감 기간 기록 거부, 차례로 마감, 빈 달 건너뛰기), 마감 취소와 다시 마감, 기록과 마감의 동시 실행 |
| `controller/ledger/LedgerReversalTest` | 5 | 스프링 + H2 | 역분개(차변·대변 바꿈, 한 번만, 정리 분개 역분개), 자동 역분개(다음 달 1일자, 재요청), PG 정산 입금은 API 로 기록할 수 없음, 예치금 부족 409, 되돌릴 수 없는 거래 400, 없는 거래 404 |
| `usecase/ledger/LedgerConcurrencyTest` | 1 | 스프링 + H2 | 같은 예치금으로 동시 주문해도 잔액보다 많이 빠지지 않음 |
| `controller/demo/DemoDataControllerTest` | 2 | 스프링 + H2 | 데모 데이터 생성(결제수단·상태·이벤트 종류, 미수금 0, 지난달 마감 가능, 데이터가 있으면 409), 전체 초기화 뒤 빈 상태와 다시 생성 |
| `common/time/OverridableClockTest` | 3 | 없음 (순수 자바) | at 안에서만 시각이 바뀜, 다른 스레드는 실제 시각, 예외 뒤 복구 |
| `common/web/GlobalExceptionHandlerTest` | 5 | 스프링 + H2 | 에러 응답 형식 |
| `LedgerApiApplicationTests` | 1 | 스프링 | 컨텍스트 로딩 |

테스트는 `src/test/resources/application.yml`의 인메모리 H2를 쓰므로 개발용 `./data`를 건드리지 않는다.

---

## 11. 새 도메인을 추가하는 순서

`account` 도메인을 예로 들면:

1. **도메인** — `account/domain/Account.java` (프레임워크 import 없이, 불변식은 스스로 검증). 필요하면 `AccountNotFoundException extends NotFoundException`.
2. **아웃바운드 포트** — `account/application/port/out/AccountRepositoryPort.java`
3. **도메인 서비스** — `account/application/AccountService.java` (`@Service`, `@Transactional(propagation = MANDATORY)`, 포트에만 의존). **다른 도메인 서비스를 주입받지 않는다.**
4. **영속성 어댑터** — `account/adapter/out/persistence/`에 `AccountJpaEntity`, `AccountJpaRepository`, `AccountMapper`, `AccountPersistenceAdapter`
5. **유스케이스 DTO** — `usecase/account/dto/`에 `~AppRequest`, `AccountAppResponse` (+ `from(Account)`)
6. **유스케이스** — `usecase/account/`에 인터페이스, `usecase/account/impl/`에 구현체. 구현체에 `@Transactional`을 붙인다 — **경계는 여기다.**
7. **웹 DTO** — `controller/account/dto/`에 `~WebRequest`(+`toAppRequest()`), `~WebResponse`(+`from(~AppResponse)`)
8. **컨트롤러** — `controller/account/AccountController.java` (유스케이스 인터페이스만 주입)
9. **테스트** — 도메인 / 유스케이스 / 서비스 / 통합 네 갈래
10. **점검** — `./gradlew test`

`GlobalExceptionHandler`는 건드리지 않는다. `BusinessException`을 상속했다면 이미 처리된다.

---

## 12. 설계 결정과 트레이드오프

**도메인 모델과 JPA 엔티티를 분리했다.**
→ 얻은 것: 도메인이 ORM에서 자유롭다. 테이블 구조가 바뀌어도 매퍼만 고친다.
→ 내준 것: 변경 감지를 못 쓰고 매핑 코드가 늘어난다.

**유스케이스 계층을 따로 두었다.**
→ 얻은 것: 여러 도메인에 걸친 흐름(예: 가입 시 원장 계정 생성)을 조율할 자리가 생겼다.
→ 내준 것: 조회처럼 도메인이 하나뿐인 흐름에서는 구현체가 위임만 하는 얇은 층이다.

**경계마다 DTO를 따로 두었다.**
→ 얻은 것: 도메인 필드가 바뀌어도 API 응답이 함께 흔들리지 않는다.
→ 내준 것: 필드 하나를 추가하려면 다섯 타입을 모두 고쳐야 한다.

**페이징 타입을 Spring Data 대신 직접 만들었다.**
→ 얻은 것: 도메인/유스케이스 계층이 영속성 기술에서 자유롭다.
→ 내준 것: `PageQuery`/`PageResult` 를 유지해야 하고, 어댑터에 변환 코드가 는다.

**트랜잭션 경계를 유스케이스로 올리고, 도메인 서비스는 `MANDATORY`로 묶었다.**
→ 얻은 것: 여러 도메인 서비스를 호출해도 한 트랜잭션으로 묶이고, 경계 누락이 예외로 드러난다.
→ 내준 것: 도메인 서비스를 트랜잭션 없이 단독 호출할 수 없다.

**주문과 원장을 같은 트랜잭션으로 묶었다.** (order-api는 커밋 뒤 HTTP로 기록했다)
→ 얻은 것: 주문은 바뀌었는데 원장에는 없는 상태가 생기지 않는다. 예치금 부족이 주문 생성 실패로 바로 이어진다.
→ 내준 것: 원장이 느려지거나 실패하면 주문도 함께 실패한다. 원장을 다시 다른 서비스로 떼어 내려면 아웃박스 같은 장치가 필요하다.

**잔액은 행 잠금으로 줄을 세운다.** (ledger-api는 조건부 `UPDATE … FROM` 한 문장이었다)
→ 얻은 것: H2와 JPA만으로 같은 보장을 하고, 예치금 부족 판단이 도메인(`LedgerBalance.post`)에 있다.
→ 내준 것: 같은 계정(특히 주문결제보관금 2100)을 쓰는 기록이 직렬화된다. H2 잠금 대기가 길어지면 409가 난다.

**기간 잔액은 분개를 `effective_at`으로 집계해 만든다.** (`ledger_balances` 스냅샷을 복사하지 않는다)
→ 얻은 것: 다음 달에 지난달 날짜로 넣은 결산 정리 분개가 맞는 기간에 들어가고, 계정 사이에 시점이 섞이지 않는다.
→ 내준 것: 마감 때 그 기간 분개 전체를 한 번 훑는다. 마감 중에는 시스템 계정 잔액을 잠가 모든 기록이 잠깐 멈춘다.

**`size` 범위 초과를 잘라내지 않고 400으로 돌려준다.** (member-api는 잘라냈다)
→ 얻은 것: 호출자가 요청한 것과 다른 결과를 조용히 받지 않는다. 템플릿 전체 규칙과 일관된다.
→ 내준 것: member-api의 동작에 기대던 클라이언트는 `size`를 100 이하로 보내야 한다.

---

## 13. 아직 하지 않은 것

- 인증/인가 (요구사항상 제외)
- DB 마이그레이션 도구 (`ddl-auto: update`에 의존 중)
- 비용 지급·미수수익 입금 이벤트 — PG 수수료는 정산 입금에 포함되지만, 그 밖의 비용 지급과 미수수익 입금을 기록할 이벤트는 아직 없다
- PG 정산 대사 — 정산 입금은 결제완료 직후 정한 수수료율로 기록한다. 실제 PG 정산 내역(입금일·수수료·보류)과 맞춰 보는 기능은 없다
- 예치금 출금(회원 예치금 → 은행 계좌)과 충전 취소 — ledger-api에도 없었다. 지금은 예치금이 쌓이기만 한다
- 원장 조회 중 dashboard가 쓰지 않는 것 — 거래 단건(`GET /ledger/transactions/{id}`), 전체 계정 목록(`GET /ledger/accounts`)
- 원장 메트릭 — ledger-api의 기록 수·금액·중복 수 카운터
- 주문 조회 중 dashboard가 쓰지 않는 것 — 내 주문 목록(`?as=BUYER|SELLER`), 주문 상세, 주문별 이력, 관리자 목록의 `status` 필터
- `X-Member-Id` 헤더를 그대로 믿는다. 인증이 생기면 인증 정보에서 회원 id를 꺼내야 한다
- 정렬 옵션 — 목록 조회는 최근 가입 순 고정이다
- 커서 기반 페이징 — 지금은 오프셋 방식이라 뒤쪽 페이지에서 느려진다
