# Troubleshooting Guide

This guide covers common issues you may encounter while developing, testing, or running the Account Change Webhook Server.

---

## Table of Contents

1. [Security & Authentication Issues](#1-security--authentication-issues)
2. [Database Issues](#2-database-issues)
3. [Event Processing Issues](#3-event-processing-issues)
4. [Build & Environment Issues](#4-build--environment-issues)
5. [Testing Issues](#5-testing-issues)
6. [Performance Issues](#6-performance-issues)
7. [Deployment Issues](#7-deployment-issues)

---

## 1. Security & Authentication Issues

### 1.1 "Invalid signature" Error

**Symptom:**
```json
HTTP 401 Unauthorized
{"error": "Unauthorized", "message": "Invalid signature", "timestamp": "..."}
```

**Possible Causes:**

1. **WEBHOOK_SECRET mismatch**
2. **Incorrect signature format**
3. **Payload modification**
4. **Character encoding issues**

**Solutions:**

**Check 1: Verify WEBHOOK_SECRET**
```bash
# Print current secret
echo $WEBHOOK_SECRET

# Expected: Should match what the sender uses
# If empty, set it:
export WEBHOOK_SECRET="your-secret-key"

# Restart the server
./gradlew bootRun
```

**Check 2: Verify signature format**
```bash
# Signature must be in format: sha256=<hex>
# Example: sha256=a3b5c7d9e1f2...

# Test signature generation
SECRET="test-secret"
PAYLOAD='{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"user-123","data":{"newEmail":"test@example.com"},"timestamp":"2024-12-22T10:00:00Z"}'
SIGNATURE=$(echo -n "$PAYLOAD" | openssl dgst -sha256 -hmac "$SECRET" | sed 's/^.* //')

echo "X-Signature: sha256=$SIGNATURE"
```

**Check 3: Verify payload is unchanged**
```bash
# The EXACT payload sent must match what's used for signature
# No extra spaces, different JSON formatting, or encoding changes

# Test with curl
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-test-001" \
  -H "X-Signature: sha256=$SIGNATURE" \
  -d "$PAYLOAD" \
  -v
```

**Check 4: Character encoding**
```kotlin
// Ensure server uses UTF-8
// In HmacSignatureValidator.kt:
val payloadBytes = payload.toByteArray(StandardCharsets.UTF_8)
```

**Prevention:**
```kotlin
// Add detailed logging in HmacSignatureValidator
logger.debug("Expected signature: $expectedSignature")
logger.debug("Received signature: $signature")
logger.debug("Payload length: ${payload.length}")
```

---

### 1.2 "Missing required header: X-Event-Id"

**Symptom:**
```json
HTTP 400 Bad Request
{"error": "Bad Request", "message": "Missing required header: X-Event-Id"}
```

**Solution:**
```bash
# Always include X-Event-Id header
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "X-Event-Id: evt-unique-123" \
  -H "X-Signature: sha256=..." \
  ...
```

---

### 1.3 "WEBHOOK_SECRET not set"

**Symptom:**
```
Application failed to start
IllegalStateException: WEBHOOK_SECRET must be set
```

**Solution:**
```bash
# Option 1: Environment variable (recommended)
export WEBHOOK_SECRET="your-secret-key-here"
./gradlew bootRun

# Option 2: IntelliJ Run Configuration
# Edit Configurations → Environment Variables → Add:
# WEBHOOK_SECRET=your-secret-key-here

# Option 3: Command line
WEBHOOK_SECRET="your-secret-key" ./gradlew bootRun

# Verify it's set
env | grep WEBHOOK_SECRET
```

---

## 2. Database Issues

### 2.1 "Database is locked" (SQLite)

**Symptom:**
```
org.sqlite.SQLiteException: [SQLITE_BUSY] The database file is locked
SQLiteDatabaseLockedException
```

**Cause:** SQLite allows only one writer at a time. Multiple concurrent requests cause lock contention.

**Solutions:**

**Solution 1: Enable WAL Mode (Write-Ahead Logging)**
```yaml
# application.yml
spring:
  datasource:
    url: jdbc:sqlite:webhook.db?journal_mode=WAL
```

Or programmatically:
```kotlin
@Configuration
class DatabaseConfig {
    @PostConstruct
    fun enableWAL() {
        val connection = dataSource.connection
        connection.createStatement().execute("PRAGMA journal_mode=WAL")
        connection.close()
    }
}
```

**Solution 2: Increase timeout**
```yaml
spring:
  datasource:
    url: jdbc:sqlite:webhook.db?busy_timeout=10000
```

**Solution 3: Use connection pool properly**
```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 1  # SQLite works best with single connection
```

**Solution 4: Switch to PostgreSQL (Production)**
```yaml
# For high concurrency, use PostgreSQL
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/webhook_db
    username: postgres
    password: password
```

---

### 2.2 "Table 'events' doesn't exist"

**Symptom:**
```
org.hibernate.exception.SQLGrammarException: could not prepare statement
SQLSyntaxErrorException: no such table: events
```

**Cause:** Database schema not created.

**Solutions:**

**Check 1: Verify ddl-auto setting**
```yaml
# application.yml
spring:
  jpa:
    hibernate:
      ddl-auto: update  # Should be 'update' or 'create'
```

**Check 2: Run schema manually**
```bash
sqlite3 webhook.db < schema.sql
```

**Check 3: Check if database file exists**
```bash
ls -lh webhook.db
# If missing, Hibernate will create it on first run
```

**Check 4: Verify entity scanning**
```kotlin
@SpringBootApplication
@EntityScan("com.example.webhook.domain.entity")  // Explicit package
class WebhookApplication
```

---

### 2.3 "Unique constraint violation"

**Symptom:**
```
org.springframework.dao.DataIntegrityViolationException
SQLIntegrityConstraintViolationException: UNIQUE constraint failed: events.event_id
```

**Cause:** Duplicate `event_id` insertion.

**Solution:**
```kotlin
// This is EXPECTED behavior for idempotency
// Handle gracefully in IdempotencyService:

try {
    eventRepository.save(event)
} catch (e: DataIntegrityViolationException) {
    // Concurrent request created event first
    logger.info("Event $eventId already exists (race condition)")
    return eventRepository.findByEventId(eventId)?.let {
        IdempotencyResult.AlreadyProcessed(it)
    } ?: IdempotencyResult.New
}
```

**Prevention:**
- Always check `existsByEventId()` before inserting
- Use `@Transactional(propagation = Propagation.REQUIRES_NEW)` for idempotency checks

---

### 2.4 "Cannot read request body more than once"

**Symptom:**
```
HttpMessageNotReadableException: I/O error while reading input message
Required request body is missing
```

**Cause:** Request body consumed by signature interceptor, not available for controller.

**Solution:**
```kotlin
// Add RequestCachingFilter (MUST be highest priority)
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestCachingFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        if (request.requestURI.startsWith("/webhooks")) {
            val cachedRequest = ContentCachingRequestWrapper(request)
            filterChain.doFilter(cachedRequest, response)
        } else {
            filterChain.doFilter(request, response)
        }
    }
}
```

---

## 3. Event Processing Issues

### 3.1 Event stuck in PROCESSING status

**Symptom:**
```sql
SELECT * FROM events WHERE status = 'PROCESSING';
-- Returns events from hours ago
```

**Cause:** Application crashed/restarted during processing.

**Solutions:**

**Solution 1: Add recovery job**
```kotlin
@Component
class EventRecoveryJob(
    private val eventRepository: EventRepository
) {
    @Scheduled(fixedDelay = 300000)  // Every 5 minutes
    fun recoverStaleEvents() {
        val staleThreshold = LocalDateTime.now().minusMinutes(5)
        val staleEvents = eventRepository.findAll()
            .filter { it.status == EventStatus.PROCESSING }
            .filter { it.updatedAt.isBefore(staleThreshold) }
        
        staleEvents.forEach { event ->
            event.status = EventStatus.FAILED
            event.errorMessage = "Processing timeout - recovered by job"
            event.processedAt = LocalDateTime.now()
            eventRepository.save(event)
            logger.warn("Recovered stale event: ${event.eventId}")
        }
    }
}
```

**Solution 2: Manual recovery**
```sql
-- Mark stale events as FAILED
UPDATE events 
SET status = 'FAILED', 
    error_message = 'Manual recovery',
    processed_at = CURRENT_TIMESTAMP
WHERE status = 'PROCESSING'
  AND updated_at < datetime('now', '-10 minutes');
```

---

### 3.2 "Account not found" during processing

**Symptom:**
```
NoSuchElementException: Account not found: user-123
Event marked as FAILED
```

**Cause:** Account doesn't exist when EMAIL_FORWARDING_CHANGED is processed.

**Solution:**
```kotlin
// Create account if it doesn't exist
fun processEmailForwardingChanged(event: Event) {
    val payload = parsePayload(event.payload)
    val newEmail = payload["data"]["newEmail"] as String
    
    // Get or create account
    val account = accountService.getOrCreateAccount(
        accountKey = event.accountKey,
        email = newEmail
    )
    
    account.updateEmail(newEmail)
    accountRepository.save(account)
}
```

---

### 3.3 "Invalid email format"

**Symptom:**
```json
{
  "eventId": "evt-123",
  "status": "FAILED",
  "errorMessage": "Invalid email format: not-an-email"
}
```

**Solution:**
```kotlin
// Add email validation
fun validateEmail(email: String): Boolean {
    val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
    return email.matches(emailRegex)
}

// In processEmailForwardingChanged
if (!validateEmail(newEmail)) {
    throw IllegalArgumentException("Invalid email format: $newEmail")
}
```

**Prevention:**
```kotlin
// Add @Email annotation to DTO
data class WebhookRequest(
    val eventType: String,
    val accountKey: String,
    val data: Map<String, @Email String>  // Validation
)
```

---

## 4. Build & Environment Issues

### 4.1 Gradle "Command not found"

**Symptom:**
```bash
./gradlew build
-bash: ./gradlew: No such file or directory
```

**Solutions:**

**Solution 1: Use Gradle wrapper (recommended)**
```bash
# Generate wrapper
gradle wrapper

# Then use it
./gradlew build
```

**Solution 2: Install Gradle**
```bash
# macOS
brew install gradle

# Linux
sdk install gradle

# Windows
choco install gradle

# Then run
gradle build
```

**Solution 3: Use IDE**
```
IntelliJ IDEA → Right-click build.gradle.kts → Run 'build'
```

---

### 4.2 "Kotlin compiler version mismatch"

**Symptom:**
```
This version (1.2) of the Compose Compiler requires Kotlin version 1.9.0
```

**Solution:**
```kotlin
// build.gradle.kts
plugins {
    kotlin("jvm") version "1.9.20"  // Use consistent version
    kotlin("plugin.spring") version "1.9.20"
}
```

---

### 4.3 "Cannot resolve Spring Boot dependencies"

**Symptom:**
```
Could not find org.springframework.boot:spring-boot-starter-web:3.2.0
```

**Solution:**
```kotlin
// build.gradle.kts
repositories {
    mavenCentral()  // Ensure this is present
}
```

```bash
# Clear Gradle cache
rm -rf ~/.gradle/caches
./gradlew clean build --refresh-dependencies
```

---

### 4.4 "Port 8080 already in use"

**Symptom:**
```
Web server failed to start. Port 8080 was already in use.
```

**Solutions:**

**Solution 1: Kill existing process**
```bash
# macOS/Linux
lsof -ti:8080 | xargs kill -9

# Windows
netstat -ano | findstr :8080
taskkill /PID <PID> /F
```

**Solution 2: Use different port**
```yaml
# application.yml
server:
  port: 8081
```

```bash
# Or via command line
./gradlew bootRun --args='--server.port=8081'
```

---

## 5. Testing Issues

### 5.1 Tests failing with "WEBHOOK_SECRET not set"

**Symptom:**
```
java.lang.IllegalStateException: WEBHOOK_SECRET must be set
  at HmacSignatureValidatorTest
```

**Solution:**
```kotlin
// Test configuration
@TestPropertySource(properties = [
    "WEBHOOK_SECRET=test-secret-key"
])
class HmacSignatureValidatorTest {
    // ...
}
```

Or use `application-test.yml`:
```yaml
# src/test/resources/application-test.yml
WEBHOOK_SECRET: test-secret-key
```

---

### 5.2 "Test coverage below 80%"

**Symptom:**
```
Test coverage: 75.3% (target: 80%)
BUILD FAILED
```

**Solution:**

**Check 1: Identify uncovered code**
```bash
./gradlew jacocoTestReport
open build/reports/jacoco/test/html/index.html
```

**Check 2: Add missing tests**
```kotlin
// Common missing tests:
// 1. Error cases
@Test
fun `should handle invalid email format`() { ... }

// 2. Edge cases
@Test
fun `should handle empty payload`() { ... }

// 3. Concurrent scenarios
@Test
fun `should handle duplicate requests concurrently`() { ... }
```

**Check 3: Exclude non-testable code**
```kotlin
// build.gradle.kts
jacocoTestCoverageVerification {
    violationRules {
        rule {
            element = "CLASS"
            excludes = listOf(
                "*.Application",
                "*.Config",
                "*.dto.*"
            )
        }
    }
}
```

---

### 5.3 "MockMvc returns 404"

**Symptom:**
```kotlin
mockMvc.perform(post("/webhooks/account-changes"))
    .andExpect(status().isOk())  // FAILS: Expected 200, got 404
```

**Solution:**
```kotlin
@SpringBootTest
@AutoConfigureMockMvc  // Don't forget this!
class WebhookControllerTest {
    @Autowired
    lateinit var mockMvc: MockMvc
    
    // ...
}
```

**Check controller mapping:**
```kotlin
@RestController
@RequestMapping("/webhooks")  // Ensure path is correct
class WebhookController {
    @PostMapping("/account-changes")  // Full path: /webhooks/account-changes
    fun receiveWebhook(...) { ... }
}
```

---

## 6. Performance Issues

### 6.1 Slow webhook responses (> 1 second)

**Symptom:**
```
Webhook response time: 1200ms (target: < 100ms)
```

**Diagnosis:**
```kotlin
// Add timing logs
val startTime = System.currentTimeMillis()
val result = processEvent(eventId)
val duration = System.currentTimeMillis() - startTime
logger.info("Event $eventId processed in ${duration}ms")
```

**Solutions:**

**Check 1: Database queries**
```kotlin
// Enable query logging
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true

// Look for N+1 queries
```

**Check 2: Add indexes**
```sql
-- Already in schema.sql, verify they exist
CREATE INDEX IF NOT EXISTS idx_events_event_id ON events(event_id);
CREATE INDEX IF NOT EXISTS idx_events_status ON events(status);
```

**Check 3: Use async processing**
```kotlin
@Async
fun processEventAsync(eventId: String): CompletableFuture<ProcessingResult> {
    return CompletableFuture.supplyAsync {
        processEvent(eventId)
    }
}
```

---

### 6.2 High memory usage

**Symptom:**
```
OutOfMemoryError: Java heap space
```

**Solutions:**

**Increase heap size:**
```bash
export JAVA_OPTS="-Xmx512m -Xms256m"
./gradlew bootRun
```

**Check for memory leaks:**
```kotlin
// Don't store events in memory
// ❌ Bad:
val eventCache = mutableListOf<Event>()

// ✅ Good:
// Always query from database
```

---

## 7. Deployment Issues

### 7.1 "JAR file not found"

**Symptom:**
```bash
java -jar build/libs/webhook-processor.jar
Error: Unable to access jarfile
```

**Solution:**
```bash
# Build JAR first
./gradlew clean build

# Find JAR
ls -l build/libs/

# Run with correct name
java -jar build/libs/webhook-processor-1.0.0.jar
```

---

### 7.2 Database file not found in production

**Symptom:**
```
Cannot open database file: webhook.db
```

**Solution:**
```bash
# Option 1: Use absolute path
export DATABASE_URL="jdbc:sqlite:/var/app/data/webhook.db"

# Option 2: Create directory first
mkdir -p /var/app/data
touch /var/app/data/webhook.db

# Option 3: Use in-memory for testing
spring.datasource.url=jdbc:sqlite::memory:
```

---

### 7.3 Environment variables not set in Docker

**Symptom:**
```
IllegalStateException: WEBHOOK_SECRET must be set
Container exits immediately
```

**Solution:**
```bash
# Pass environment variable to container
docker run -e WEBHOOK_SECRET="your-secret" webhook-processor

# Or use docker-compose
# docker-compose.yml:
environment:
  - WEBHOOK_SECRET=${WEBHOOK_SECRET}
```

---

## Quick Diagnosis Checklist

When something goes wrong, check these in order:

```
□ Is WEBHOOK_SECRET set?
  → echo $WEBHOOK_SECRET

□ Is the server running?
  → curl http://localhost:8080/actuator/health

□ Is the database initialized?
  → sqlite3 webhook.db ".tables"

□ Are there any errors in logs?
  → Check console output

□ Is the port available?
  → lsof -i :8080

□ Are dependencies installed?
  → ./gradlew dependencies

□ Is the signature correct?
  → Test with known-good signature

□ Are tests passing?
  → ./gradlew test

□ Is coverage sufficient?
  → ./gradlew jacocoTestReport
```

---

## Getting Help

If issues persist:

1. **Check logs**: Look for stack traces in console
2. **Enable debug logging**: `logging.level.com.example.webhook=DEBUG`
3. **Reproduce with curl**: Test endpoints directly
4. **Check database state**: Query tables directly with `sqlite3`
5. **Verify environment**: Print all environment variables

**Common debugging commands:**
```bash
# Check application status
curl http://localhost:8080/actuator/health

# Check database
sqlite3 webhook.db "SELECT * FROM events ORDER BY created_at DESC LIMIT 10;"

# Test webhook manually
SECRET="test-secret"
PAYLOAD='{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"user-123","data":{"newEmail":"test@example.com"},"timestamp":"2024-12-22T10:00:00Z"}'
SIGNATURE=$(echo -n "$PAYLOAD" | openssl dgst -sha256 -hmac "$SECRET" | sed 's/^.* //')

curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-debug-$(date +%s)" \
  -H "X-Signature: sha256=$SIGNATURE" \
  -d "$PAYLOAD" \
  -v

# View recent events
curl http://localhost:8080/inbox/events/evt-debug-1234567890
```

---

## Appendix: Error Code Reference

| Error Code | Meaning | Common Cause | Solution Section |
|------------|---------|--------------|------------------|
| 400 | Bad Request | Missing headers, invalid JSON | [1.2](#12-missing-required-header-x-event-id) |
| 401 | Unauthorized | Invalid HMAC signature | [1.1](#11-invalid-signature-error) |
| 404 | Not Found | Event/Account doesn't exist | [5.3](#53-mockmvc-returns-404) |
| 500 | Internal Error | Uncaught exception | Check logs |
| SQLITE_BUSY | Database Locked | Concurrent writes | [2.1](#21-database-is-locked-sqlite) |
