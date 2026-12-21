# Architecture

이 프로젝트의 기본 구조를 설명한다. 새 기능이나 새 도메인을 추가할 때는 이 문서의 규칙을 따른다.

- **기술 스택** — Spring Boot 3.5.16 / Java 21 (toolchain) / Gradle 9.2.1 (래퍼 포함)
- **저장소** — H2. 개발용은 파일 기반(`./data/backend`)이라 재시작해도 데이터가 남고, 테스트는 인메모리를 쓴다.
- **API 문서** — springdoc-openapi. 실행 후 `http://localhost:8081/swagger-ui.html` (gateway 로는 `http://localhost:8080/swagger-ui.html`, 스펙 원본은 `/v3/api-docs`)
- **원장** — 원장 도메인은 [ledger-api](../ledger-api/architecture.md)(:8082)로 떼어 냈다. backend 는 회원·주문을 가지고, 원장은 HTTP 로 부른다(6장). 바깥 요청은 gateway(:8080)가 경로로 나눈다.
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
│   └── demo/                              (원장 API /api/v1/ledger/** 는 ledger-api 에 있다)
│       ├── DemoDataController.java        데모 데이터 생성·전체 초기화 (app.demo-data.enabled 일 때만)
│       └── dto/                           DemoDataWebResponse
│
├── usecase/                               ← 유스케이스 계층 (도메인별 하위 패키지)
│   ├── member/
│   │   ├── JoinMemberUseCase.java         MemberAppResponse join(JoinMemberAppRequest)
│   │   ├── ReadMemberUseCase.java         readAll(PageQuery) / readById(Long)
│   │   ├── dto/                           JoinMemberAppRequest, MemberAppResponse
│   │   └── impl/                          ★ 트랜잭션 경계가 이 계층에 있다
│   ├── order/
│   │   ├── CreateOrderUseCase.java        판매자 확인(Member) + 주문 생성(Order) + 예치금 예약(ledger-api) 조율
│   │   ├── ChangeOrderStatusUseCase.java  상태 변경(Order) + 원장 기록(ledger-api) 조율
│   │   ├── ReadOrderUseCase.java          readAll / readAllHistories (관리자용)
│   │   ├── dto/                           CreateOrderAppRequest, ChangeOrderStatusAppRequest,
│   │   │                                  OrderAppResponse, OrderHistoryAppResponse
│   │   ├── ledger/OrderLedgerPostings.java 주문 이벤트 → 원장 이벤트 (어느 상태에 어떤 이벤트·금액)
│   │   └── impl/
│   └── demo/
│       ├── DemoDataUseCase.java           데모 데이터 생성 / 전체 초기화
│       ├── dto/                           DemoDataAppResponse
│       ├── scenario/DemoDataScenario.java 지난달 1일 ~ 지금의 사건을 시각 순으로 다른 유스케이스·ledger-api 에 실행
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
├── ledger/                                ← 원장 연동 (원장 자체는 ledger-api)
│   ├── domain/
│   │   ├── LedgerEvent.java / LedgerEventType.java  보낼 원장 이벤트 (종류 18개, 마감 분개·역분개 제외)
│   │   ├── RecordedLedgerEvent.java       ledger-api 가 돌려준 거래 id 와 created
│   │   ├── PendingCompensation.java       실패한 보상 역분개 (재시도 횟수, 마지막 오류)
│   │   └── LedgerApiException.java        ledger-api 의 오류(400/403/404/409)와 연결 실패(503)
│   ├── application/
│   │   ├── LedgerService.java             기록·회원 계정 (MANDATORY), 기록 뒤 보상 등록
│   │   ├── LedgerCompensator.java         롤백되면 보상 역분개, 실패하면 보관·재시도
│   │   └── port/out/                      LedgerApiPort, LedgerCompensationRepositoryPort
│   └── adapter/
│       ├── out/remote/LedgerApiClient.java  RestClient (JDK HttpClient), 타임아웃, 오류 번역, X-Clock-Override
│       ├── out/persistence/               ledger_compensation JPA 구현
│       └── in/scheduler/                  LedgerCompensationScheduler (보상 재시도)
│
├── common/                                ← 도메인에 종속되지 않는 공통 기반
│   ├── exception/
│   │   ├── BusinessException.java         모든 업무 예외의 최상위 (abstract)
│   │   ├── ErrorCode.java                 NOT_FOUND / INVALID_INPUT / FORBIDDEN / CONFLICT / UNAVAILABLE(503) / INTERNAL_ERROR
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
    ├── AppConfig.java                     Clock 빈 (OverridableClock), @EnableScheduling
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

### ledger/ — 원장 연동

원장의 계정·분개 규칙·잔액·월 마감은 ledger-api 에 있다([ledger-api/architecture.md](../ledger-api/architecture.md)). 여기에는 원장을 부르는 쪽만 있다.

- `domain/LedgerEvent` — 보낼 이벤트 하나 (종류, eventId, referenceId, effectiveAt, 금액, 수수료, 판매자, 구매자). 분개는 모른다.
- `application/LedgerService.record` — `MANDATORY`. 이벤트들을 ledger-api 에 한 번에 보내고(`LedgerApiPort.record`), 돌려받은 거래를 `LedgerCompensator`에 등록한다.
- `application/LedgerCompensator` — 현재 트랜잭션에 `TransactionSynchronization`을 건다. 롤백되면(`afterCompletion(STATUS_ROLLED_BACK)`) 그 요청이 새로 만든 거래만 나중 것부터 보상 역분개한다. 실패하면 `REQUIRES_NEW`로 `ledger_compensation`에 남기고 `retryPending()`이 다시 시도한다(최대 10번). 커밋 결과를 모르면(`STATUS_UNKNOWN`) 오류 로그만 남긴다.
- `adapter/out/remote/LedgerApiClient` — ledger-api 의 오류 응답(`{status, message}`)을 같은 `ErrorCode`와 메시지의 `LedgerApiException`으로 바꾸므로, `GlobalExceptionHandler`가 원래 상태·메시지로 응답한다. 연결 실패·타임아웃은 `503`이다. `OverridableClock`이 바뀐 스레드(데모 데이터)에서는 `X-Clock-Override` 헤더를 붙인다.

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

실제 예: 가입(`JoinMemberUseCaseImpl`)은 회원과 회원 예치금 계정을, 주문 생성(`CreateOrderUseCaseImpl`)은 주문과 예치금 예약을, 상태 변경(`ChangeOrderStatusUseCaseImpl`)은 주문·이력과 원장 기록을 한 경계에서 만든다. 어느 주문 이벤트에 어떤 원장 이벤트를 보낼지는 `usecase/order/ledger/OrderLedgerPostings`에 모여 있다. Order 도메인도 원장 연동(ledger/)도 서로를 모른다.

### 원장은 다른 서비스다 — 동기 REST + 보상

원장은 ledger-api 의 DB 에 있으므로 backend 트랜잭션에 들어오지 않는다. 그래서 "함께 바뀌거나 함께 안 바뀐다"를 이렇게 지킨다.

```
유스케이스 @Transactional ─┬─ 주문·이력 저장 (backend DB, 아직 커밋 전)
                          ├─ LedgerService.record ──HTTP──► ledger-api: 기록 (원장 DB 커밋)
                          │      ├─ 거절(400/404/409) → 같은 예외 → backend 롤백 → 원장에는 아무것도 없음
                          │      └─ 연결 실패·타임아웃 → 503 → backend 롤백 (원장에 남았을 수도 있다 ↓)
                          └─ 커밋
                                 └─ 실패해 롤백되면 → LedgerCompensator 가 created 거래를 보상 역분개
                                                       └─ 보상도 실패 → ledger_compensation → 스케줄러 재시도
```

- 원장 호출은 쓰기 맨 뒤(커밋 직전)에 둔다. 주문 저장이 먼저 flush 되므로 버전 충돌 같은 backend 쪽 실패는 대부분 원장을 부르기 전에 난다.
- 원장 기록은 (eventType, eventId) 멱등이고 eventId 는 backend 가 만든 주문 번호·이력 id 다. 타임아웃 뒤 원장에 기록이 남았어도 backend 는 롤백되어 그 id 를 다시 쓰지 않으므로, 남은 거래는 다음 요청과 섞이지 않는다. 다만 이 경우(응답을 못 받은 기록)는 `created`를 몰라 자동 보상하지 못한다 — 12장의 트레이드오프.
- 가입도 같다. 회원 예치금 계정 생성(`PUT /internal/ledger/member-accounts/{id}`)이 실패하면 가입이 롤백되고, 계정 생성은 멱등이라 다시 가입해도 문제없다.

order-api·ledger-api가 HTTP로 나뉘어 있던 때는 상태 변경을 커밋한 **뒤** 원장에 기록하고 실패하면 로그만 남겼다(주문은 바뀌었는데 원장에 없는 상태가 생길 수 있었다). 지금은 커밋 **전에** 기록하므로 원장이 거절하면(예치금 부족 등) 주문 변경도 롤백된다.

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
create table ledger_compensation (                  -- 실패한 보상 역분개 (원장 테이블은 ledger-api 에 있다)
    id bigint generated by default as identity,
    transaction_id bigint not null,                 -- ledger-api 거래 id
    memo varchar(300),
    attempts integer not null,
    last_error varchar(500),
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null,
    done_at timestamp(6) with time zone,            -- 끝나면 채운다 (행은 남긴다)
    primary key (id)
)
```

원장 테이블(`ledger_accounts`, `ledger_transactions`, `ledger_entries`, `ledger_balances`, `accounting_periods`, `period_balances`)은 ledger-api 로 옮겼다([ledger-api/architecture.md 4장](../ledger-api/architecture.md#4-영속성)).

order-api에 있던 CHECK 제약(금액 양수, 구매자≠판매자, 예치금 범위)과 외래 키는 `ddl-auto`로 만들 수 없어 도메인 불변식이 대신 지킨다. 구매자·판매자·상태별 조회 API를 옮기지 않았으므로 그 인덱스도 없다.

`http://localhost:8081/h2-console`에서 `jdbc:h2:file:./data/backend`로 접속해 데이터를 직접 볼 수 있다(원장은 ledger-api 의 `:8082/h2-console`, `./data/ledger`).

### 데모 데이터

`POST /api/v1/admin/demo-data`가 지난달 1일 00:00(한국 시간)부터 지금까지의 데이터를 만들고, `DELETE`가 전체를 초기화한다. `app.demo-data.enabled: true`일 때만 컨트롤러가 등록된다(개발·테스트 기본값 true).

- **구조** — `DemoDataUseCaseImpl`(usecase/demo/impl)이 경계다. 생성은 `DemoDataScenario`(usecase/demo/scenario)가 회원가입·주문 유스케이스와 ledger-api 공개 API(예치금 충전, 역분개)를 차례로 호출한다. 저장소에 직접 넣지 않으므로 주문 규칙, 이력, 분개가 실제 API와 같다.
- **시각** — 사건마다 `OverridableClock.at(사건 시각)` 안에서 실행해 주문 시각, 주문 이력, 원장 `effective_at`·`recorded_at`이 그 과거 시각으로 남는다. 바뀐 시각은 생성 중인 스레드에만 보이므로 그동안 들어온 API 요청은 실제 시각을 쓴다. 원장 호출에는 그 시각을 `X-Clock-Override` 헤더로 실어 ledger-api 도 같은 시각으로 기록한다. 사건은 시각 순으로 실행되고, 지금보다 뒤의 사건은 만들지 않는다(최근 주문은 결제·배송 중간에 멈춰 있다).
- **트랜잭션** — 생성은 `NOT_SUPPORTED`로 묶지 않아, 사건마다 해당 유스케이스가 트랜잭션을 연다(실제 API 호출과 같은 단위). 삭제는 한 트랜잭션에서 주문 → 회원을 지우고 마지막에 ledger-api 를 초기화한다(`DELETE /internal/ledger/data`). 원장 초기화가 실패하면 backend 삭제도 롤백된다. 원장 쪽 초기화 방법은 ledger-api 문서를 본다.
- **충돌 방지** — 회원·주문·원장 거래·마감 기간 중 하나라도 있으면(원장은 ledger-api 에 물어본다) 생성은 `409`다(다른 데이터와 섞이지 않게). 생성과 삭제는 한 인스턴스 안에서 한 번에 하나만 돌고, 겹치면 `409`다.
- **만드는 것** — 회원 10명(구매자 6, 판매자 4), 예치금 충전과 추가 충전, 중복 충전과 역분개, 하루 1~3건의 주문(카드·계좌이체·휴대폰 × 예치금 미사용·일부·전액, 미결제, 결제 전·후 취소, 준비 중 취소, 배송, 구매확정, 반품), PG 정산 입금·회수는 결제완료·취소 때 주문 유스케이스가 함께 기록한다. 결산 정리 분개는 만들지 않는다.
- **하지 않는 것** — 기간 마감. 지난달은 바로 마감해 볼 수 있고, 이번 달은 이어서 기록할 수 있다.

---

## 10. 테스트 전략

계층이 분리된 만큼 테스트도 필요한 만큼만 띄운다. **총 139건.** 원장 자체의 테스트는 ledger-api 에 있다.

| 테스트 | 건수 | 띄우는 것 | 보는 것 |
|---|---|---|---|
| `ArchitectureTest` | 14 | 없음 (클래스 파일 분석) | 이 문서의 구조 규칙 |
| `member/domain/MemberTest` | 9 | 없음 (순수 자바) | 이메일 불변식 |
| `order/domain/OrderTest` | 12 | 없음 (순수 자바) | 금액 불변식, 상태 변경 주체 |
| `order/domain/OrderStatusTest` | 21 | 없음 (순수 자바) | 전이표, 이름 해석 |
| `order/domain/FeePolicyTest` | 9 | 없음 (순수 자바) | 10% 버림, 넘침 |
| `usecase/member/MemberUseCaseTest` | 2 | 없음 (Mockito) | 회원 가입과 예치금 계정 요청, AppResponse 변환 |
| `usecase/order/OrderUseCaseTest` | 4 | 없음 (Mockito) | 판매자 확인·예치금 예약·원장 이벤트(결제완료 + 정산 입금을 한 번에) 조율, 이름 해석 |
| `member/application/MemberServiceTest` | 4 | 없음 (포트 가짜 구현) | 가입·중복·조회·페이징 |
| `order/application/OrderServiceTest` | 4 | 없음 (포트 가짜 구현) | 주문·이력 함께 기록, 정렬 |
| `usecase/member/TransactionBoundaryTest` | 4 | 스프링 + H2 | 트랜잭션 경계와 롤백 |
| `usecase/order/OrderTransactionBoundaryTest` | 6 | 스프링 + H2 | 주문·이력 함께 롤백, 동시 변경 충돌 |
| `controller/member/MemberControllerTest` | 7 | 스프링 + H2 | 전 구간 통합 (201/409/400/404, 페이징) |
| `controller/order/OrderControllerTest` | 17 | 스프링 + H2 | 전 구간 통합 (201/400/403/404/409, 예치금 부족 롤백, dashboard 응답 모양) |
| `controller/order/OrderLedgerTest` | 5 | 스프링 + H2 | 주문 흐름별로 보내는 원장 이벤트(id·금액·수수료), 원장 거절 409·연결 실패 503 이면 주문·가입 롤백 |
| `ledger/application/LedgerCompensationTest` | 4 | 스프링 + H2 | 롤백되면 새로 만든 거래만 나중 것부터 보상, 커밋이면 보상 없음, 보상 실패 → 보관 → 재시도 |
| `ledger/adapter/out/remote/LedgerApiClientTest` | 5 | JDK HTTP 서버 | 요청 모양(ISO 시각), 오류 번역(409·404), 연결 실패 503, `X-Clock-Override`, 데모용 조회·초기화 |
| `controller/demo/DemoDataControllerTest` | 3 | 스프링 + H2 | 데모 데이터 생성(결제수단·상태·이벤트 종류, 회원 계정, 데이터가 있으면 409), 전체 초기화와 다시 생성, 원장 초기화 실패면 롤백 |
| `common/time/OverridableClockTest` | 3 | 없음 (순수 자바) | at 안에서만 시각이 바뀜, 다른 스레드는 실제 시각, 예외 뒤 복구 |
| `common/web/GlobalExceptionHandlerTest` | 5 | 스프링 + H2 | 에러 응답 형식 |
| `LedgerApiApplicationTests` | 1 | 스프링 | 컨텍스트 로딩 |

스프링을 띄우는 테스트는 ledger-api 대신 `support/FakeLedgerApi`(`@Primary`)를 쓴다. 멱등, 일괄 기록의 원자성, 회원 예치금 잔액(모자라면 ledger-api 와 같은 `409` 메시지), `failNext`·`failCompensations`로 거절·장애를 흉내 낸다. 분개가 맞는지는 ledger-api 테스트의 몫이다.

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

**원장을 다른 서비스로 떼고, 동기 REST + 보상으로 묶었다.** (order-api는 커밋 뒤 HTTP로 기록했고, 한때는 같은 트랜잭션이었다)
→ 얻은 것: 주문 API 가 원장 결과(예치금 부족, 마감된 기간)를 그 자리에서 돌려주고, board 가 보는 동작이 한 프로세스였을 때와 같다. 원장은 따로 배포·확장할 수 있다.
→ 내준 것: ledger-api 가 멈추면 가입·주문이 `503`으로 실패한다. 원장 기록 뒤 backend 가 롤백되면 보상 역분개가 원장에 남는다. 응답을 못 받은 기록(타임아웃)은 자동으로 보상하지 못한다. 아웃박스 + 이벤트로 바꾸면 가용성은 오르지만 예치금 부족을 주문 응답으로 바로 알려 줄 수 없다.

**`size` 범위 초과를 잘라내지 않고 400으로 돌려준다.** (member-api는 잘라냈다)
→ 얻은 것: 호출자가 요청한 것과 다른 결과를 조용히 받지 않는다. 템플릿 전체 규칙과 일관된다.
→ 내준 것: member-api의 동작에 기대던 클라이언트는 `size`를 100 이하로 보내야 한다.

---

## 13. 아직 하지 않은 것

- 인증/인가 (요구사항상 제외)
- DB 마이그레이션 도구 (`ddl-auto: update`에 의존 중)
- 원장 쪽 남은 일(출금, 정산 대사, 메트릭 등) — [ledger-api/architecture.md 7장](../ledger-api/architecture.md#7-아직-하지-않은-것)
- 타임아웃으로 결과를 모르는 원장 기록의 대사 — eventId 로 ledger-api 를 조회해 backend 에 없는 주문·이력의 거래를 보상하는 배치
- 서킷 브레이커 — ledger-api 가 멈추면 요청마다 연결 타임아웃(1초)을 기다린다
- 주문 조회 중 dashboard가 쓰지 않는 것 — 내 주문 목록(`?as=BUYER|SELLER`), 주문 상세, 주문별 이력, 관리자 목록의 `status` 필터
- `X-Member-Id` 헤더를 그대로 믿는다. 인증이 생기면 인증 정보에서 회원 id를 꺼내야 한다
- 정렬 옵션 — 목록 조회는 최근 가입 순 고정이다
- 커서 기반 페이징 — 지금은 오프셋 방식이라 뒤쪽 페이지에서 느려진다
