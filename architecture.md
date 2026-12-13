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
│   ├── MemberController.java              유스케이스 인터페이스에만 의존
│   └── dto/
│       ├── JoinMemberWebRequest.java      @RequestBody + Bean Validation
│       ├── JoinMemberWebResponse.java     가입 응답 { id }
│       ├── MemberWebResponse.java         회원 응답 본문
│       └── PageWebResponse.java           페이지 응답 (제네릭)
│
├── usecase/                               ← 유스케이스 계층
│   ├── JoinMemberUseCase.java             MemberAppResponse join(JoinMemberAppRequest)
│   ├── ReadMemberUseCase.java             readAll(PageQuery) / readById(Long)
│   ├── dto/
│   │   ├── JoinMemberAppRequest.java
│   │   └── MemberAppResponse.java         from(Member) — 도메인이 여기서 멈춘다
│   └── impl/
│       ├── JoinMemberUseCaseImpl.java     ★ 트랜잭션 경계가 이 계층에 있다
│       └── ReadMemberUseCaseImpl.java     readOnly 트랜잭션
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
├── common/                                ← 도메인에 종속되지 않는 공통 기반
│   ├── exception/
│   │   ├── BusinessException.java         모든 업무 예외의 최상위 (abstract)
│   │   ├── ErrorCode.java                 NOT_FOUND / INVALID_INPUT / CONFLICT / INTERNAL_ERROR
│   │   ├── NotFoundException.java
│   │   └── InvalidInputException.java
│   ├── page/
│   │   ├── PageQuery.java                 페이지 요청 (프레임워크 중립)
│   │   └── PageResult.java                페이지 결과 (프레임워크 중립)
│   └── web/
│       ├── GlobalExceptionHandler.java    예외 → HTTP 번역이 일어나는 유일한 지점
│       └── ErrorResponse.java
│
└── config/
    ├── AppConfig.java                     Clock 빈 (테스트에서 시각 고정용)
    └── OpenApiConfig.java                 OpenAPI 문서 메타데이터
```

---

## 3. 각 계층의 책임

### controller/ — 웹 계층

HTTP를 유스케이스 호출로 번역하는 일만 한다.

- **한다** — 요청 본문 바인딩, Bean Validation(`@Valid`), 상태 코드와 `Location` 헤더 결정, WebRequest ↔ AppRequest/AppResponse 변환
- **하지 않는다** — 업무 규칙 판단, 트랜잭션 관리, 도메인 모델 직접 사용

`MemberController`는 유스케이스 인터페이스 두 개(`JoinMemberUseCase`, `ReadMemberUseCase`)만 주입받는다. 구현체도 `MemberService`도 알지 못한다.

### usecase/ — 유스케이스 계층

"무엇을 할 수 있는가"를 인터페이스로 드러내고, 구현체가 그 흐름을 조율한다.

- **인터페이스** — 유스케이스 단위로 하나씩. 호출자(컨트롤러, 배치, 메시지 컨슈머)는 이것만 본다.
- **구현체** — 도메인 서비스를 호출하고, 돌아온 도메인 모델을 `~AppResponse`로 변환해 내보낸다. **트랜잭션 경계와 도메인 간 조율이 여기 있다.**

지금은 Member 하나뿐이라 구현체가 얇지만, 이 계층은 **여러 도메인에 걸친 흐름을 조율할 자리**다. 예를 들어 member-api처럼 "가입하면 원장 계정을 만든다"가 필요해지면 `JoinMemberUseCaseImpl`이 `MemberService`와 `AccountService`를 함께 부른다. 자세한 규칙은 6장을 참고한다.

### member/ — 도메인

헥사고날(포트/어댑터) 구조를 따른다.

- `domain/Member` — 프레임워크 의존이 전혀 없다. `email` 필수, 255자 이하, 최소 형식 같은 불변식을 생성 시 스스로 검증하고, 위반 시 `InvalidInputException`을 던진다.
- `application/MemberService` — 가입(중복 확인 후 저장), 목록, 상세 조회를 수행한다. 아웃바운드 포트에만 의존하므로 JPA를 모른다. **트랜잭션을 스스로 열지 않고**(`Propagation.MANDATORY`) 호출자의 것에 참여만 한다.
- `application/port/out/MemberRepositoryPort` — **애플리케이션이 정의하고 어댑터가 구현한다**(의존성 역전). 시그니처에 JPA 타입이 없어서 구현을 JDBC나 인메모리 가짜 객체로 바꿔도 위 계층은 그대로다.
- `adapter/out/persistence` — 포트의 JPA 구현. 도메인 `Member`와 `MemberJpaEntity`를 분리하고 `MemberMapper`로 변환한다.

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

`http://localhost:8080/h2-console`에서 `jdbc:h2:file:./data/ledger`로 접속해 데이터를 직접 볼 수 있다.

---

## 10. 테스트 전략

계층이 분리된 만큼 테스트도 필요한 만큼만 띄운다. **총 46건.**

| 테스트 | 건수 | 띄우는 것 | 보는 것 |
|---|---|---|---|
| `ArchitectureTest` | 14 | 없음 (클래스 파일 분석) | 이 문서의 구조 규칙 |
| `member/domain/MemberTest` | 9 | 없음 (순수 자바) | 이메일 불변식 |
| `usecase/MemberUseCaseTest` | 2 | 없음 (Mockito) | 구현체 → 서비스 위임, AppResponse 변환 |
| `member/application/MemberServiceTest` | 4 | 없음 (포트 가짜 구현) | 가입·중복·조회·페이징 |
| `usecase/TransactionBoundaryTest` | 4 | 스프링 + H2 | 트랜잭션 경계와 롤백 |
| `controller/MemberControllerTest` | 7 | 스프링 + H2 | 전 구간 통합 (201/409/400/404, 페이징) |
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
5. **유스케이스 DTO** — `usecase/dto/`에 `~AppRequest`, `AccountAppResponse` (+ `from(Account)`)
6. **유스케이스** — `usecase/`에 인터페이스, `usecase/impl/`에 구현체. 구현체에 `@Transactional`을 붙인다 — **경계는 여기다.**
7. **웹 DTO** — `controller/dto/`에 `~WebRequest`(+`toAppRequest()`), `~WebResponse`(+`from(~AppResponse)`)
8. **컨트롤러** — `controller/AccountController.java` (유스케이스 인터페이스만 주입)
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
→ 내준 것: 도메인이 하나뿐인 지금은 구현체가 위임만 하는 얇은 층이다.

**경계마다 DTO를 따로 두었다.**
→ 얻은 것: 도메인 필드가 바뀌어도 API 응답이 함께 흔들리지 않는다.
→ 내준 것: 필드 하나를 추가하려면 다섯 타입을 모두 고쳐야 한다.

**페이징 타입을 Spring Data 대신 직접 만들었다.**
→ 얻은 것: 도메인/유스케이스 계층이 영속성 기술에서 자유롭다.
→ 내준 것: `PageQuery`/`PageResult` 를 유지해야 하고, 어댑터에 변환 코드가 는다.

**트랜잭션 경계를 유스케이스로 올리고, 도메인 서비스는 `MANDATORY`로 묶었다.**
→ 얻은 것: 여러 도메인 서비스를 호출해도 한 트랜잭션으로 묶이고, 경계 누락이 예외로 드러난다.
→ 내준 것: 도메인 서비스를 트랜잭션 없이 단독 호출할 수 없다.

**`size` 범위 초과를 잘라내지 않고 400으로 돌려준다.** (member-api는 잘라냈다)
→ 얻은 것: 호출자가 요청한 것과 다른 결과를 조용히 받지 않는다. 템플릿 전체 규칙과 일관된다.
→ 내준 것: member-api의 동작에 기대던 클라이언트는 `size`를 100 이하로 보내야 한다.

---

## 13. 아직 하지 않은 것

- 인증/인가 (요구사항상 제외)
- DB 마이그레이션 도구 (`ddl-auto: update`에 의존 중)
- 가입 후 원장(ledger) 계정 생성 연동 — member-api에는 있었으나 옮기지 않았다
- 정렬 옵션 — 목록 조회는 최근 가입 순 고정이다
- 커서 기반 페이징 — 지금은 오프셋 방식이라 뒤쪽 페이지에서 느려진다
- 도메인별 패키지 분리 — `usecase/`와 `controller/dto/`는 아직 평평하다. 도메인이 둘이 되는 시점에 `usecase/member/`, `usecase/account/`로 나눈다.
