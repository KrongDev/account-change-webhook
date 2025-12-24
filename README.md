# Account Change Webhook Processor

A robust, secure, and idempotent webhook processing server implemented in Kotlin and Spring Boot.
This server handles account change events like email forwarding updates, account deletions, and Apple ID revocations.

## 🚀 Features

- **Security**: HMAC-SHA256 signature validation for all incoming webhooks using `X-Signature`.
- **Idempotency**: Prevents duplicate processing of events using `X-Event-Id` and transactional state management.
- **Reliability**: SQLite database for persistence with robust error handling and status tracking.
- **Observability**: Detailed event status tracking (RECEIVED -> PROCESSING -> DONE/FAILED).

## 🛠️ Tech Stack

- **Language**: Kotlin 1.9
- **Framework**: Spring Boot 3.2
- **Database**: SQLite
- **ORM**: Spring Data JPA / Hibernate
- **Testing**: JUnit 5, MockK, Spring Boot Test

## 🏁 Getting Started

### Prerequisites

- Java 17 or higher
- Gradle (optional, wrapper provided)

### Configuration

Set the `WEBHOOK_SECRET` environment variable (required for signature validation).

```bash
export WEBHOOK_SECRET="your-secret-key"
```

### Running the Application

```bash
# Using Gradle Wrapper
./gradlew bootRun

# Or build generic JAR
./gradlew build
java -jar build/libs/webhook-processor-0.0.1-SNAPSHOT.jar
```

The server will start on port `8080`.

## 📚 API Overview

### Webhook Receiver
**POST** `/webhooks/account-changes`

Headers:
- `X-Event-Id`: Unique event ID
- `X-Signature`: HMAC-SHA256 signature (`sha256=...`)

Payload:
```json
{
  "eventType": "EMAIL_FORWARDING_CHANGED",
  "accountKey": "user-123",
  "data": { "newEmail": "new@example.com" },
  "timestamp": "2023-12-23T10:00:00Z"
}
```

### Check Event Status
**GET** `/inbox/events/{eventId}`

### Get Account Info
**GET** `/accounts/{accountKey}`

## 🧪 Testing

Run typical unit and integration tests:

```bash
./gradlew test
```

## 📂 Documentation

- [Setup Guide](SETUP.md)
- [API Specification](API_SPECIFICATION.md)
- [Database Schema](DATABASE_SCHEMA.md)
- [Architecture](ARCHITECTURE.md)
- [Troubleshooting](TROUBLESHOOTING.md)
- [Used Prompts](prompts/used_prompts.md)
