# Used Prompts

이 문서는 Account Change Webhook 처리 서버 구현에 사용된 모든 AI 프롬프트를 상세히 기록합니다.

---

## 목차
1. [프로젝트 초기 설정](#1-프로젝트-초기-설정)
2. [데이터베이스 설계 및 구현](#2-데이터베이스-설계-및-구현)
3. [보안 및 검증 구현](#3-보안-및-검증-구현)
4. [핵심 비즈니스 로직](#4-핵심-비즈니스-로직)
5. [API 엔드포인트 구현](#5-api-엔드포인트-구현)
6. [테스트 코드 작성](#6-테스트-코드-작성)
7. [문서화 및 마무리](#7-문서화-및-마무리)

---

## 1. 프로젝트 초기 설정

### 프롬프트 1-1: Gradle 프로젝트 생성
```
Kotlin과 Spring Boot 3.2를 사용하여 Webhook 처리 서버의 build.gradle.kts 파일을 작성해줘.

필수 의존성:
- Spring Boot Starter Web
- Spring Boot Starter Data JPA
- SQLite JDBC Driver (org.xerial:sqlite-jdbc)
- Hibernate Community Dialects (SQLite 지원)
- Kotlin Reflection
- Kotlin Coroutines (비동기 처리용)
- Jackson Module Kotlin (JSON 처리)

테스트 의존성:
- Spring Boot Starter Test
- MockK (Kotlin mocking library)
- Kotest (Kotlin testing framework)
- H2 Database (테스트용)

추가 설정:
- Java 17
- Kotlin 1.9+
- JUnit 5
```

### 프롬프트 1-2: 프로젝트 패키지 구조 설계
```
레이어드 아키텍처 기반의 프로젝트 패키지 구조를 설계해줘.

요구사항:
- HTTP, DB, 비즈니스 로직의 명확한 분리
- 도메인 중심 설계 (Domain-Driven Design 원칙)

패키지 구조:
/controller - HTTP 요청/응답 처리
/service - 비즈니스 로직
/repository - 데이터 접근 계층
/domain/entity - JPA 엔티티
/domain/model - 도메인 모델 (DTO, VO)
/security - 보안 관련 (HMAC 검증)
/config - 설정 클래스
/exception - 커스텀 예외
/util - 유틸리티 클래스

각 패키지의 역할과 책임을 명시한 README도 작성해줘.
```

### 프롬프트 1-3: Application 설정 파일
```
application.yml 파일을 작성해줘.

설정 항목:
- Spring 애플리케이션 이름: webhook-processor
- 서버 포트: 8080
- SQLite 데이터베이스 설정:
  - URL: jdbc:sqlite:webhook.db
  - Driver: org.sqlite.JDBC
  - Hibernate Dialect: org.hibernate.community.dialect.SQLiteDialect
- JPA 설정:
  - ddl-auto: update
  - show-sql: true (개발 환경)
  - format_sql: true
- 로깅 레벨:
  - root: INFO
  - application: DEBUG
- 환경변수:
  - WEBHOOK_SECRET (기본값 제공하지 않음, 필수)

추가로 application-test.yml (테스트 프로파일)도 작성해줘.
```

---

## 2. 데이터베이스 설계 및 구현

### 프롬프트 2-1: Event 엔티티 설계
```
Webhook 이벤트를 저장하는 Event 엔티티를 Kotlin으로 작성해줘.

요구사항:
- 테이블명: events
- 필드:
  - id: Long (자동 증가 PK)
  - eventId: String (Unique, NotNull) - X-Event-Id 헤더 값
  - eventType: Enum (EMAIL_FORWARDING_CHANGED, ACCOUNT_DELETED, APPLE_ACCOUNT_DELETED)
  - accountKey: String (NotNull)
  - payload: String (JSON, NotNull) - 원본 요청 본문
  - status: Enum (RECEIVED, PROCESSING, DONE, FAILED)
  - errorMessage: String? (Nullable)
  - createdAt: LocalDateTime (자동 설정)
  - updatedAt: LocalDateTime (자동 갱신)
  - processedAt: LocalDateTime? (처리 완료 시각)

- @Entity, @Table, @Column 어노테이션 사용
- Unique Index on eventId
- Enum은 별도 파일로 분리
- data class 대신 일반 class 사용 (JPA 요구사항)
- 기본 생성자와 모든 필드를 포함한 생성자 제공
```

### 프롬프트 2-2: Account 엔티티 설계
```
계정 정보를 저장하는 Account 엔티티를 Kotlin으로 작성해줘.

요구사항:
- 테이블명: accounts
- 필드:
  - id: Long (자동 증가 PK)
  - accountKey: String (Unique, NotNull) - 비즈니스 키
  - email: String (NotNull)
  - status: Enum (ACTIVE, DELETED, APPLE_DELETED)
  - createdAt: LocalDateTime
  - updatedAt: LocalDateTime

- @Entity, @Table 어노테이션
- Unique Index on accountKey
- 상태 변경 메서드:
  - updateEmail(newEmail: String)
  - markAsDeleted()
  - markAsAppleDeleted()
- 이메일 유효성 검증 (간단한 정규식)
```

### 프롬프트 2-3: Enum 클래스 정의
```
EventType, EventStatus, AccountStatus Enum을 정의해줘.

EventType:
- EMAIL_FORWARDING_CHANGED
- ACCOUNT_DELETED
- APPLE_ACCOUNT_DELETED
- (확장 가능하도록 설계)

EventStatus:
- RECEIVED (초기 상태)
- PROCESSING (처리 중)
- DONE (성공)
- FAILED (실패)

AccountStatus:
- ACTIVE (활성)
- DELETED (일반 삭제)
- APPLE_DELETED (Apple 계정 삭제)

각 Enum은:
- description 프로퍼티 포함
- companion object로 fromString() 메서드 제공
```

### 프롬프트 2-4: Repository 인터페이스
```
EventRepository와 AccountRepository를 작성해줘.

EventRepository:
- JpaRepository<Event, Long> 상속
- 커스텀 메서드:
  - findByEventId(eventId: String): Event?
  - existsByEventId(eventId: String): Boolean
  - findAllByStatus(status: EventStatus): List<Event>
  - findAllByAccountKeyOrderByCreatedAtDesc(accountKey: String): List<Event>

AccountRepository:
- JpaRepository<Account, Long> 상속
- 커스텀 메서드:
  - findByAccountKey(accountKey: String): Account?
  - existsByAccountKey(accountKey: String): Boolean

@Repository 어노테이션 사용
```

### 프롬프트 2-5: 데이터베이스 초기화 스크립트
```
SQLite 데이터베이스 초기화를 위한 schema.sql을 작성해줘.

요구사항:
- events 테이블 생성 (IF NOT EXISTS)
- accounts 테이블 생성 (IF NOT EXISTS)
- 인덱스 생성:
  - idx_events_event_id ON events(event_id)
  - idx_events_status ON events(status)
  - idx_accounts_account_key ON accounts(account_key)
- 기본 계정 데이터 INSERT (테스트용)
  - accountKey: "test-account-001"
  - email: "test@example.com"
  - status: "ACTIVE"

Hibernate가 자동 생성하더라도 명시적 스크립트 제공
```

---

## 3. 보안 및 검증 구현

### 프롬프트 3-1: HMAC 서명 검증 유틸리티
```
HMAC-SHA256 서명을 검증하는 HmacSignatureValidator 클래스를 작성해줘.

요구사항:
- 환경변수 WEBHOOK_SECRET을 사용
- 메서드: validate(signature: String, payload: String): Boolean
- HMAC-SHA256 알고리즘 사용
- payload를 UTF-8로 인코딩
- 생성된 HMAC을 Hex String으로 변환
- 타이밍 공격 방지를 위한 constant-time 비교
- signature는 "sha256=" 접두사 처리 (있으면 제거)

에러 처리:
- WEBHOOK_SECRET이 없으면 IllegalStateException
- 서명 형식이 잘못되면 false 반환
- 로깅 추가 (서명 검증 실패 시)
```

### 프롬프트 3-2: 서명 검증 인터셉터
```
Spring의 HandlerInterceptor를 구현하여 모든 webhook 요청의 서명을 검증해줘.

클래스명: WebhookSignatureInterceptor

요구사항:
- /webhooks/** 경로에만 적용
- preHandle에서 검증 수행
- 헤더 추출:
  - X-Signature (필수)
  - X-Event-Id (필수, 검증만 존재 여부 확인)
- Request Body 읽기:
  - ContentCachingRequestWrapper 사용 (Body를 여러 번 읽기 위해)
- 검증 실패 시:
  - 401 Unauthorized 응답
  - JSON 에러 메시지: {"error": "Invalid signature"}
- 검증 성공 시 request.setAttribute로 eventId 저장

WebMvcConfigurer에 인터셉터 등록하는 설정 클래스도 작성해줘.
```

### 프롬프트 3-3: Request Body 캐싱 필터
```
HTTP Request Body를 여러 번 읽을 수 있도록 하는 Filter를 작성해줘.

요구사항:
- ContentCachingRequestWrapper 사용
- /webhooks/** 경로에만 적용
- @Order(Ordered.HIGHEST_PRECEDENCE) 설정
- POST 요청만 캐싱
- Content-Type: application/json만 처리

이유: 
- 서명 검증에서 Body를 읽고
- Controller에서 다시 Body를 파싱해야 함
```

---

## 4. 핵심 비즈니스 로직

### 프롬프트 4-1: DTO 클래스 정의
```
Webhook 요청/응답을 위한 DTO 클래스들을 작성해줘.

WebhookRequest (요청):
- eventType: String
- accountKey: String
- data: Map<String, Any> (동적 데이터)
- timestamp: String (ISO-8601)

WebhookResponse (응답):
- success: Boolean
- message: String
- eventId: String?
- status: String?

AccountResponse:
- accountKey: String
- email: String
- status: String
- createdAt: String
- updatedAt: String

EventResponse:
- eventId: String
- eventType: String
- accountKey: String
- status: String
- errorMessage: String?
- createdAt: String
- processedAt: String?

모든 DTO는 data class로 작성
Jackson 어노테이션 사용 (@JsonProperty)
```

### 프롬프트 4-2: Idempotency 체크 서비스
```
중복 이벤트 처리를 방지하는 IdempotencyService를 작성해줘.

메서드:
1. checkAndRegister(eventId: String): IdempotencyResult
   - DB에서 eventId 조회
   - 없으면: IdempotencyResult.NEW 반환 후 RECEIVED 상태로 저장
   - 있으면:
     - DONE 상태: IdempotencyResult.ALREADY_PROCESSED
     - PROCESSING/RECEIVED: IdempotencyResult.IN_PROGRESS
     - FAILED: IdempotencyResult.PREVIOUSLY_FAILED

IdempotencyResult는 sealed class로:
- NEW
- ALREADY_PROCESSED(event: Event)
- IN_PROGRESS(event: Event)
- PREVIOUSLY_FAILED(event: Event)

트랜잭션 처리:
- @Transactional(propagation = Propagation.REQUIRES_NEW)
- DB 유니크 제약 조건 위반 시 ALREADY_PROCESSED 처리
```

### 프롬프트 4-3: 이벤트 처리 서비스
```
실제 이벤트를 처리하는 EventProcessingService를 작성해줘.

메서드:
1. processEvent(eventId: String): ProcessingResult
   - 이벤트 조회 및 상태 검증
   - PROCESSING 상태로 변경
   - 이벤트 타입별 처리 위임
   - 성공 시 DONE, 실패 시 FAILED 상태로 변경
   - 에러 메시지 저장

2. processEmailForwardingChanged(event: Event)
   - payload에서 newEmail 추출
   - Account 조회 (없으면 생성)
   - Account.updateEmail() 호출
   - 트랜잭션 보장

3. processAccountDeleted(event: Event)
   - Account 조회
   - Account.markAsDeleted() 호출

4. processAppleAccountDeleted(event: Event)
   - Account 조회
   - Account.markAsAppleDeleted() 호출

에러 처리:
- 각 메서드는 try-catch로 예외 처리
- 실패 시 상세한 에러 메시지 반환
- 로깅 추가

@Transactional 사용
```

### 프롬프트 4-4: 계정 관리 서비스
```
Account를 관리하는 AccountService를 작성해줘.

메서드:
1. getAccount(accountKey: String): Account?
   - accountKey로 조회

2. getOrCreateAccount(accountKey: String, email: String): Account
   - 존재하면 반환
   - 없으면 새로 생성 (ACTIVE 상태)

3. updateEmail(accountKey: String, newEmail: String)
   - Account 조회
   - 이메일 유효성 검증
   - updateEmail() 호출

4. deleteAccount(accountKey: String)
   - markAsDeleted() 호출

5. markAppleDeleted(accountKey: String)
   - markAsAppleDeleted() 호출

모든 메서드는 @Transactional
존재하지 않는 계정 처리: Custom Exception
```

### 프롬프트 4-5: 비동기 처리 옵션 (선택)
```
이벤트를 비동기로 처리하는 AsyncEventProcessor를 작성해줘.

요구사항:
- @Async 어노테이션 사용
- @EnableAsync 설정 클래스
- ThreadPoolTaskExecutor 설정:
  - corePoolSize: 5
  - maxPoolSize: 10
  - queueCapacity: 100
  - threadNamePrefix: "event-processor-"

메서드:
- processAsync(eventId: String): CompletableFuture<ProcessingResult>
  - EventProcessingService.processEvent() 호출
  - 결과 반환

에러 처리:
- AsyncUncaughtExceptionHandler 구현
- 실패 시 이벤트 상태를 FAILED로 업데이트
```

---

## 5. API 엔드포인트 구현

### 프롬프트 5-1: Webhook 수신 컨트롤러
```
POST /webhooks/account-changes 엔드포인트를 구현해줘.

WebhookController 클래스:

@PostMapping("/webhooks/account-changes")
fun receiveWebhook(
    @RequestHeader("X-Event-Id") eventId: String,
    @RequestBody request: WebhookRequest
): ResponseEntity<WebhookResponse>

로직:
1. Idempotency 체크
   - ALREADY_PROCESSED: 200 + "이미 처리됨"
   - IN_PROGRESS: 200 + "처리 중"
   - PREVIOUSLY_FAILED: 200 + 이전 에러 메시지
   - NEW: 계속 진행

2. 이벤트 저장 (RECEIVED 상태)
   - payload는 request를 JSON으로 직렬화

3. 처리 방식 선택:
   - 즉시 처리: processEvent() 호출
   - 비동기 처리: processAsync() 호출 후 즉시 응답

4. 응답 반환:
   - 성공: 200 + WebhookResponse
   - 실패: 적절한 상태 코드 + 에러 메시지

에러 처리:
- @ExceptionHandler로 전역 예외 처리
- 모든 예외를 catch하여 500 응답
```

### 프롬프트 5-2: 계정 조회 컨트롤러
```
GET /accounts/{accountKey} 엔드포인트를 구현해줘.

AccountController 클래스:

@GetMapping("/accounts/{accountKey}")
fun getAccount(@PathVariable accountKey: String): ResponseEntity<AccountResponse>

로직:
1. AccountService.getAccount() 호출
2. 없으면: 404 Not Found
3. 있으면: 200 + AccountResponse로 변환

응답 예시:
{
  "accountKey": "test-account-001",
  "email": "updated@example.com",
  "status": "ACTIVE",
  "createdAt": "2024-12-19T10:00:00",
  "updatedAt": "2024-12-19T11:30:00"
}
```

### 프롬프트 5-3: 이벤트 조회 컨트롤러
```
GET /inbox/events/{eventId} 엔드포인트를 구현해줘.

InboxController 클래스:

@GetMapping("/inbox/events/{eventId}")
fun getEvent(@PathVariable eventId: String): ResponseEntity<EventResponse>

로직:
1. EventRepository.findByEventId() 호출
2. 없으면: 404 Not Found
3. 있으면: 200 + EventResponse로 변환

응답 예시:
{
  "eventId": "evt-123",
  "eventType": "EMAIL_FORWARDING_CHANGED",
  "accountKey": "test-account-001",
  "status": "DONE",
  "errorMessage": null,
  "createdAt": "2024-12-19T10:00:00",
  "processedAt": "2024-12-19T10:00:05"
}
```

### 프롬프트 5-4: 수동 처리 트리거 (선택)
```
POST /inbox/process 엔드포인트를 구현해줘 (비동기 처리 모드인 경우).

@PostMapping("/inbox/process")
fun triggerProcessing(): ResponseEntity<Map<String, Any>>

로직:
1. RECEIVED 상태의 모든 이벤트 조회
2. 각 이벤트를 비동기로 처리
3. 처리 시작된 이벤트 수 반환

응답:
{
  "message": "Processing started",
  "eventCount": 5
}

대안: @Scheduled로 주기적 처리
- fixedDelay = 10000 (10초)
- RECEIVED 상태 이벤트 자동 처리
```

### 프롬프트 5-5: 전역 예외 핸들러
```
@RestControllerAdvice를 사용한 GlobalExceptionHandler를 작성해줘.

처리할 예외:
1. MethodArgumentNotValidException
   - 400 Bad Request
   - 검증 에러 메시지 포함

2. IllegalArgumentException
   - 400 Bad Request

3. NoSuchElementException
   - 404 Not Found

4. Exception (catch-all)
   - 500 Internal Server Error
   - 에러 로깅

응답 형식:
{
  "error": "에러 타입",
  "message": "에러 메시지",
  "timestamp": "2024-12-19T10:00:00"
}
```

---

## 6. 테스트 코드 작성

### 프롬프트 6-1: HmacSignatureValidator 단위 테스트
```
HmacSignatureValidatorTest를 작성해줘.

테스트 케이스:
1. testValidSignature()
   - 올바른 서명으로 검증 성공

2. testInvalidSignature()
   - 잘못된 서명으로 검증 실패

3. testSignatureWithPrefix()
   - "sha256=" 접두사가 있는 서명 처리

4. testEmptyPayload()
   - 빈 payload 처리

5. testMissingSecret()
   - WEBHOOK_SECRET이 없을 때 예외 발생

도구: JUnit 5, MockK
@TestInstance(TestInstance.Lifecycle.PER_CLASS) 사용
```

### 프롬프트 6-2: IdempotencyService 단위 테스트
```
IdempotencyServiceTest를 작성해줘.

테스트 케이스:
1. testNewEvent()
   - 새 이벤트 등록 시 NEW 반환

2. testAlreadyProcessed()
   - DONE 상태 이벤트 재전송 시 ALREADY_PROCESSED

3. testInProgress()
   - PROCESSING 상태 이벤트 재전송 시 IN_PROGRESS

4. testPreviouslyFailed()
   - FAILED 상태 이벤트 재전송

5. testConcurrentRegistration()
   - 동시에 같은 eventId 등록 시도 (유니크 제약)

MockK로 EventRepository 모킹
```

### 프롬프트 6-3: EventProcessingService 단위 테스트
```
EventProcessingServiceTest를 작성해줘.

테스트 케이스:
1. testProcessEmailForwardingChanged()
   - 이메일 변경 이벤트 처리
   - Account 이메일이 갱신되는지 확인
   - 상태가 DONE으로 변경되는지 확인

2. testProcessAccountDeleted()
   - 계정 삭제 이벤트 처리
   - Account 상태가 DELETED로 변경

3. testProcessAppleAccountDeleted()
   - Apple 계정 삭제 처리
   - Account 상태가 APPLE_DELETED로 변경

4. testProcessingFailure()
   - 처리 중 예외 발생
   - 상태가 FAILED로 변경
   - errorMessage 저장 확인

5. testInvalidPayload()
   - 잘못된 payload 형식 처리

Repository와 AccountService 모킹
```

### 프롬프트 6-4: WebhookController 통합 테스트
```
WebhookControllerTest (통합 테스트)를 작성해줘.

@SpringBootTest
@AutoConfigureMockMvc 사용

테스트 케이스:
1. testValidWebhookRequest()
   - 유효한 서명과 요청으로 200 응답

2. testInvalidSignature()
   - 잘못된 서명으로 401 응답

3. testMissingEventId()
   - X-Event-Id 헤더 누락 시 400 응답

4. testDuplicateEvent()
   - 같은 eventId 재전송 시 "이미 처리됨" 응답

5. testEmailForwardingChanged()
   - EMAIL_FORWARDING_CHANGED 처리 후
   - GET /accounts/{accountKey}로 이메일 변경 확인

6. testAccountDeleted()
   - ACCOUNT_DELETED 처리 후
   - 계정 상태가 DELETED인지 확인

MockMvc 사용
실제 DB 사용 (H2 or SQLite)
@Transactional로 테스트 격리
```

### 프롬프트 6-5: AccountController 통합 테스트
```
AccountControllerTest를 작성해줘.

테스트 케이스:
1. testGetExistingAccount()
   - 존재하는 계정 조회 200 응답

2. testGetNonExistingAccount()
   - 존재하지 않는 계정 404 응답

3. testAccountAfterEmailUpdate()
   - 이메일 변경 후 조회 시 새 이메일 확인

@SpringBootTest, MockMvc 사용
```

### 프롬프트 6-6: InboxController 통합 테스트
```
InboxControllerTest를 작성해줘.

테스트 케이스:
1. testGetExistingEvent()
   - 존재하는 이벤트 조회

2. testGetNonExistingEvent()
   - 404 응답

3. testEventStatusProgression()
   - 이벤트 상태 변화 추적
   - RECEIVED → PROCESSING → DONE

4. testFailedEventDetails()
   - FAILED 이벤트의 errorMessage 확인
```

### 프롬프트 6-7: End-to-End 시나리오 테스트
```
전체 플로우를 테스트하는 E2ETest를 작성해줘.

시나리오 1: 성공적인 이메일 변경
1. POST /webhooks/account-changes (EMAIL_FORWARDING_CHANGED)
2. GET /inbox/events/{eventId} → status: DONE
3. GET /accounts/{accountKey} → 새 이메일 확인

시나리오 2: 계정 삭제 플로우
1. POST /webhooks/account-changes (ACCOUNT_DELETED)
2. GET /accounts/{accountKey} → status: DELETED

시나리오 3: 중복 이벤트 처리
1. POST /webhooks/account-changes (동일 eventId)
2. 다시 POST → "이미 처리됨" 응답
3. GET /inbox/events/{eventId} → 한 번만 처리됨 확인

시나리오 4: 서명 검증 실패
1. 잘못된 서명으로 POST
2. 401 응답
3. DB에 이벤트 저장 안 됨 확인

@TestMethodOrder(MethodOrderer.OrderAnnotation::class)로 순서 보장
```

### 프롬프트 6-8: 테스트 커버리지 확인
```
Gradle에 JaCoCo 플러그인을 추가하고 커버리지 80% 이상을 확인하는 설정을 작성해줘.

build.gradle.kts:
- jacoco 플러그인 추가
- jacocoTestReport 태스크 설정
- jacocoTestCoverageVerification 설정:
  - LINE 커버리지 80% 이상
  - BRANCH 커버리지 75% 이상
  - CLASS 커버리지 80% 이상

제외할 클래스:
- Application.kt (main 함수)
- Config 클래스들
- DTO 클래스들

커버리지 리포트 생성 명령어와 확인 방법도 설명해줘.
```

---

## 7. 문서화 및 마무리

### 프롬프트 7-1: README.md 작성
```
프로젝트 README.md를 작성해줘.

포함 내용:
1. 프로젝트 개요
   - Account Change Webhook 처리 서버
   - 주요 기능 나열

2. 기술 스택
   - Kotlin, Spring Boot, SQLite, JPA

3. 실행 방법
   - 사전 요구사항 (Java 17)
   - 환경변수 설정 (WEBHOOK_SECRET)
   - 빌드 명령어: ./gradlew build
   - 실행 명령어: ./gradlew bootRun
   - 또는: java -jar build/libs/webhook-processor.jar

4. API 명세 요약
   - POST /webhooks/account-changes
     - 헤더: X-Signature, X-Event-Id
     - 요청 본문 예시
     - 응답 예시
   - GET /accounts/{accountKey}
     - 응답 형식
   - GET /inbox/events/{eventId}
     - 응답 형식
   - POST /inbox/process (선택)

5. 데이터베이스 스키마
   - events 테이블 구조
   - accounts 테이블 구조

6. 테스트 실행
   - ./gradlew test
   - ./gradlew jacocoTestReport
   - 커버리지 확인: build/reports/jacoco/test/html/index.html

7. 프로젝트 구조
   - 주요 패키지 설명
   - 아키텍처 다이어그램 (선택)

마크다운 형식으로 깔끔하게 작성
```

### 프롬프트 7-2: API 상세 명세 문서
```
API_SPECIFICATION.md 파일을 작성해줘.

각 엔드포인트마다:
1. 엔드포인트 경로 및 메서드
2. 설명
3. 요청 헤더
4. 요청 본문 (JSON 스키마)
5. 응답 (성공/실패 케이스별)
6. 예제 요청 (curl 명령어)
7. 예제 응답

추가:
- 에러 코드 목록
- HMAC 서명 생성 방법 예시
- Idempotency 동작 설명

OpenAPI 3.0 형식으로도 제공 가능하면 좋음
```

### 프롬프트 7-3: 데이터베이스 스키마 문서
```
DATABASE_SCHEMA.md를 작성해줘.

내용:
1. ERD (텍스트 기반 또는 Mermaid)
2. events 테이블
   - 컬럼 목록 (이름, 타입, 제약조건, 설명)
   - 인덱스
   - 관계
3. accounts 테이블
   - 컬럼 목록
   - 인덱스
   - 관계
4. 상태 전이 다이어그램
   - EventStatus: RECEIVED → PROCESSING → DONE/FAILED
   - AccountStatus: ACTIVE → DELETED/APPLE_DELETED
5. 샘플 데이터

Mermaid 다이어그램 사용하면 더 좋음
```

### 프롬프트 7-4: 아키텍처 문서
```
ARCHITECTURE.md를 작성해줘.

내용:
1. 시스템 아키텍처 개요
   - 레이어드 아키텍처 설명
   - 각 레이어의 책임

2. 컴포넌트 다이어그램
   - Controller → Service → Repository 플로우

3. 시퀀스 다이어그램
   - Webhook 수신부터 처리까지의 흐름
   - Idempotency 체크 로직
   - 이벤트 처리 플로우

4. 설계 결정 사항
   - 왜 레이어드 아키텍처를 선택했는지
   - 즉시 처리 vs 비동기 처리 선택 기준
   - SQLite 선택 이유

5. 확장 가능성
   - 새로운 이벤트 타입 추가 방법
   - 성능 개선 방안 (캐싱, 인덱싱)

Mermaid 다이어그램 적극 활용
```

### 프롬프트 7-5: 트러블슈팅 가이드
```
TROUBLESHOOTING.md를 작성해줘.

일반적인 문제와 해결 방법:
1. "Invalid signature" 에러
   - WEBHOOK_SECRET 확인
   - 서명 생성 방법 재확인

2. "Database is locked" 에러
   - SQLite 동시성 제한
   - WAL 모드 활성화 방법

3. 이벤트가 PROCESSING 상태에서 멈춤
   - 로그 확인 방법
   - 수동으로 재처리하는 방법

4. 테스트 실패
   - 환경변수 설정 확인
   - DB 초기화 확인

5. 커버리지가 80% 미만
   - 어떤 부분을 테스트해야 하는지

각 문제마다:
- 증상
- 원인
- 해결 방법
- 예방 방법
```

### 프롬프트 7-6: 환경 설정 가이드
```
SETUP.md를 작성해줘.

개발 환경 설정:
1. 필수 소프트웨어
   - Java 17 설치
   - Gradle 설치 (또는 wrapper 사용)
   - IDE 추천 (IntelliJ IDEA)

2. 프로젝트 클론 및 빌드
   - git clone 명령어
   - 의존성 다운로드
   - 빌드 실행

3. 환경변수 설정
   - WEBHOOK_SECRET 설정 방법
   - OS별 설정 방법 (Windows, Linux, Mac)

4. 데이터베이스 초기화
   - 자동 초기화 설정
   - 수동 초기화 방법

5. 개발 서버 실행
   - ./gradlew bootRun
   - 핫 리로드 설정 (선택)

6. 테스트 실행
   - 전체 테스트: ./gradlew test
   - 특정 테스트: ./gradlew test --tests ClassName

7. 프로덕션 배포
   - JAR 빌드
   - 환경변수 설정
   - 실행 명령어
   - 로그 확인
```

### 프롬프트 7-7: 테스트 가이드
```
TESTING.md를 작성해줘.

내용:
1. 테스트 전략
   - 단위 테스트: 각 컴포넌트 독립 테스트
   - 통합 테스트: API 엔드포인트 테스트
   - E2E 테스트: 전체 시나리오

2. 테스트 실행
   - 전체 테스트 실행
   - 개별 테스트 클래스 실행
   - 테스트 결과 확인

3. 커버리지 측정
   - JaCoCo 리포트 생성
   - 커버리지 요구사항 (80%)
   - HTML 리포트 확인 방법

4. Mock 전략
   - MockK 사용법
   - Repository 모킹
   - Service 모킹

5. 테스트 데이터 관리
   - 테스트용 계정 데이터
   - 테스트용 이벤트 데이터
   - @Transactional로 데이터 격리

6. 수동 테스트
   - Postman/curl 예제
   - HMAC 서명 생성 스크립트
   - 시나리오별 테스트 가이드
```

### 프롬프트 7-8: HMAC 서명 생성 스크립트
```
테스트를 위한 HMAC 서명 생성 스크립트를 작성해줘.

언어: Python, Bash, Kotlin 중 선택

Python 예시:
- 입력: WEBHOOK_SECRET, 요청 본문 (JSON)
- 출력: X-Signature 헤더 값
- HMAC-SHA256 사용
- "sha256=" 접두사 포함

사용법:
```bash
python generate_signature.py '{"eventType":"EMAIL_FORWARDING_CHANGED",...}'
```

출력:
```
X-Signature: sha256=abc123...
```

curl 명령어 예시도 함께 제공
```

### 프롬프트 7-9: Docker 설정 (선택)
```
프로젝트를 Docker 컨테이너로 실행하기 위한 Dockerfile을 작성해줘.

요구사항:
- Base Image: openjdk:17-slim
- 멀티 스테이지 빌드:
  - Stage 1: Gradle로 빌드
  - Stage 2: JAR만 복사하여 실행
- 환경변수 WEBHOOK_SECRET 주입
- 포트 8080 노출
- SQLite 데이터 볼륨 마운트

docker-compose.yml도 작성:
- 서비스: webhook-processor
- 환경변수 설정
- 볼륨 마운트
- 포트 매핑

실행 명령어:
```bash
docker-compose up --build
```
```

### 프롬프트 7-10: 최종 체크리스트
```
제출 전 최종 체크리스트를 작성해줘.

확인 항목:
□ 코드
  □ 모든 필수 기능 구현 완료
  □ 컴파일 에러 없음
  □ 코드 컨벤션 준수
  □ 주석 및 문서화 적절

□ 테스트
  □ 모든 테스트 통과
  □ 커버리지 80% 이상
  □ 필수 시나리오 테스트 포함
  □ 서명 검증 성공/실패
  □ 중복 이벤트 처리
  □ EMAIL_FORWARDING_CHANGED 처리
  □ ACCOUNT_DELETED 처리
  □ 실패 케이스 처리

□ 문서
  □ README.md 작성 완료
  □ API 명세 포함
  □ 실행 방법 명시
  □ used_prompts.md 작성
  □ 모든 프롬프트 기록

□ 제출물
  □ 전체 소스코드
  □ SQLite 초기화 코드
  □ 테스트 코드
  □ prompts/used_prompts.md
  □ .gitignore 설정 (build/, .gradle/ 제외)

□ 실행 테스트
  □ ./gradlew clean build 성공
  □ ./gradlew test 성공
  □ ./gradlew bootRun으로 서버 시작 확인
  □ curl로 API 테스트

□ GitHub
  □ 저장소 생성
  □ .gitignore 설정
  □ 모든 파일 커밋
  □ README 확인
  □ ZIP 파일 생성
```
