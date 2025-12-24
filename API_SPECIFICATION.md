# API Specification - Account Change Webhook Server

## Overview

This API handles account change events from external providers (Apple, partners, etc.) with secure HMAC validation and idempotent processing.

**Base URL:** `http://localhost:8080`

**Authentication:** HMAC-SHA256 signature validation using shared secret

---

## Event Types

The system supports the following event types:

| Event Type | Description | Required Data Fields |
|------------|-------------|---------------------|
| `EMAIL_FORWARDING_CHANGED` | User's email address has been changed | `newEmail` |
| `ACCOUNT_DELETED` | User deleted their account in the app | none |
| `APPLE_ACCOUNT_DELETED` | User permanently deleted their Apple account | none |

---

## 1. Webhook Receiver

### **POST** `/webhooks/account-changes`

Accepts account change events from external providers. Validates HMAC signature, checks for duplicate events, and processes the event.

#### Headers

| Name | Required | Description | Example |
|------|----------|-------------|---------|
| `Content-Type` | ✅ Yes | Must be `application/json` | `application/json` |
| `X-Event-Id` | ✅ Yes | Unique identifier for idempotency | `evt-123e4567-e89b` |
| `X-Signature` | ✅ Yes | HMAC-SHA256 signature (format: `sha256=<hex>`) | `sha256=a3b5c7d9...` |

#### Request Body

```json
{
  "eventType": "EMAIL_FORWARDING_CHANGED | ACCOUNT_DELETED | APPLE_ACCOUNT_DELETED",
  "accountKey": "string",
  "data": {
    // Event-specific data (see examples below)
  },
  "timestamp": "ISO-8601 datetime string"
}
```

#### Event-Specific Examples

**1. EMAIL_FORWARDING_CHANGED**
```json
{
  "eventType": "EMAIL_FORWARDING_CHANGED",
  "accountKey": "user-123",
  "data": {
    "newEmail": "newemail@example.com"
  },
  "timestamp": "2024-12-22T10:00:00Z"
}
```

**2. ACCOUNT_DELETED**
```json
{
  "eventType": "ACCOUNT_DELETED",
  "accountKey": "user-456",
  "data": {},
  "timestamp": "2024-12-22T11:30:00Z"
}
```

**3. APPLE_ACCOUNT_DELETED**
```json
{
  "eventType": "APPLE_ACCOUNT_DELETED",
  "accountKey": "user-789",
  "data": {},
  "timestamp": "2024-12-22T12:00:00Z"
}
```

#### Responses

**Success (200 OK)**
```json
{
  "success": true,
  "message": "Event processed successfully",
  "eventId": "evt-123e4567-e89b",
  "status": "DONE"
}
```

**Already Processed (200 OK)**
```json
{
  "success": true,
  "message": "Event already processed",
  "eventId": "evt-123e4567-e89b",
  "status": "DONE"
}
```

**Processing In Progress (200 OK)**
```json
{
  "success": true,
  "message": "Event is currently being processed",
  "eventId": "evt-123e4567-e89b",
  "status": "PROCESSING"
}
```

**Previously Failed (200 OK)**
```json
{
  "success": false,
  "message": "Event previously failed: Invalid email format",
  "eventId": "evt-123e4567-e89b",
  "status": "FAILED"
}
```

**Bad Request (400)**
```json
{
  "error": "Bad Request",
  "message": "Missing required header: X-Event-Id",
  "timestamp": "2024-12-22T10:00:00Z"
}
```

**Unauthorized (401)**
```json
{
  "error": "Unauthorized",
  "message": "Invalid signature",
  "timestamp": "2024-12-22T10:00:00Z"
}
```

#### HMAC Signature Generation

The signature is computed using HMAC-SHA256:

```python
import hmac
import hashlib
import json

secret = "your-webhook-secret"
payload = json.dumps(request_body, separators=(',', ':'))
signature = hmac.new(
    secret.encode('utf-8'),
    payload.encode('utf-8'),
    hashlib.sha256
).hexdigest()

# Header value: f"sha256={signature}"
```

#### Example cURL Request

```bash
# 1. Generate signature
SECRET="your-webhook-secret"
PAYLOAD='{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"user-123","data":{"newEmail":"new@example.com"},"timestamp":"2024-12-22T10:00:00Z"}'
SIGNATURE=$(echo -n "$PAYLOAD" | openssl dgst -sha256 -hmac "$SECRET" | sed 's/^.* //')

# 2. Send request
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-$(uuidgen)" \
  -H "X-Signature: sha256=$SIGNATURE" \
  -d "$PAYLOAD"
```

---

## 2. Event Status Lookup

### **GET** `/inbox/events/{eventId}`

Retrieves the processing status and details of a specific event.

#### Path Parameters

| Name | Type | Description |
|------|------|-------------|
| `eventId` | string | Unique event identifier from `X-Event-Id` header |

#### Responses

**Success (200 OK)**
```json
{
  "eventId": "evt-123e4567-e89b",
  "eventType": "EMAIL_FORWARDING_CHANGED",
  "accountKey": "user-123",
  "status": "DONE",
  "errorMessage": null,
  "createdAt": "2024-12-22T10:00:00Z",
  "processedAt": "2024-12-22T10:00:05Z"
}
```

**Event with Failure (200 OK)**
```json
{
  "eventId": "evt-987f6543-e21a",
  "eventType": "EMAIL_FORWARDING_CHANGED",
  "accountKey": "user-456",
  "status": "FAILED",
  "errorMessage": "Invalid email format: not-an-email",
  "createdAt": "2024-12-22T11:00:00Z",
  "processedAt": "2024-12-22T11:00:02Z"
}
```

**Event Still Processing (200 OK)**
```json
{
  "eventId": "evt-abc123def456",
  "eventType": "ACCOUNT_DELETED",
  "accountKey": "user-789",
  "status": "PROCESSING",
  "errorMessage": null,
  "createdAt": "2024-12-22T12:00:00Z",
  "processedAt": null
}
```

**Not Found (404)**
```json
{
  "error": "Not Found",
  "message": "Event not found: evt-nonexistent",
  "timestamp": "2024-12-22T10:00:00Z"
}
```

#### Event Status Values

| Status | Description |
|--------|-------------|
| `RECEIVED` | Event received and saved, not yet processed |
| `PROCESSING` | Event is currently being processed |
| `DONE` | Event successfully processed |
| `FAILED` | Event processing failed (see `errorMessage`) |

#### Example cURL Request

```bash
curl -X GET http://localhost:8080/inbox/events/evt-123e4567-e89b
```

---

## 3. Account Information

### **GET** `/accounts/{accountKey}`

Retrieves the current state of an account.

#### Path Parameters

| Name | Type | Description |
|------|------|-------------|
| `accountKey` | string | Unique account identifier |

#### Responses

**Active Account (200 OK)**
```json
{
  "accountKey": "user-123",
  "email": "current@example.com",
  "status": "ACTIVE",
  "createdAt": "2024-12-01T09:00:00Z",
  "updatedAt": "2024-12-22T10:00:05Z"
}
```

**Deleted Account (200 OK)**
```json
{
  "accountKey": "user-456",
  "email": "deleted@example.com",
  "status": "DELETED",
  "createdAt": "2024-11-15T08:00:00Z",
  "updatedAt": "2024-12-22T11:30:00Z"
}
```

**Apple Deleted Account (200 OK)**
```json
{
  "accountKey": "user-789",
  "email": "apple-deleted@example.com",
  "status": "APPLE_DELETED",
  "createdAt": "2024-10-01T07:00:00Z",
  "updatedAt": "2024-12-22T12:00:00Z"
}
```

**Not Found (404)**
```json
{
  "error": "Not Found",
  "message": "Account not found: user-nonexistent",
  "timestamp": "2024-12-22T10:00:00Z"
}
```

#### Account Status Values

| Status | Description |
|--------|-------------|
| `ACTIVE` | Account is active and operational |
| `DELETED` | User deleted their account via the app |
| `APPLE_DELETED` | User deleted their Apple account (cascading deletion) |

#### Example cURL Request

```bash
curl -X GET http://localhost:8080/accounts/user-123
```

---

## 4. Manual Processing Trigger (Optional)

### **POST** `/inbox/process`

Manually triggers processing of all events in `RECEIVED` status. Useful for testing or recovering from processing failures.

**Note:** This endpoint is optional and may be replaced by a scheduled job.

#### Request Body

None required.

#### Responses

**Success (200 OK)**
```json
{
  "message": "Processing started",
  "eventCount": 5,
  "startedAt": "2024-12-22T10:00:00Z"
}
```

**No Events to Process (200 OK)**
```json
{
  "message": "No events to process",
  "eventCount": 0,
  "startedAt": "2024-12-22T10:00:00Z"
}
```

#### Example cURL Request

```bash
curl -X POST http://localhost:8080/inbox/process
```

---

## Error Response Format

All error responses follow this standard format:

```json
{
  "error": "Error Type",
  "message": "Detailed error message",
  "timestamp": "ISO-8601 datetime"
}
```

### Common Error Codes

| HTTP Code | Error Type | Common Causes |
|-----------|------------|---------------|
| 400 | Bad Request | Missing headers, invalid JSON, malformed request |
| 401 | Unauthorized | Invalid or missing HMAC signature |
| 403 | Forbidden | Valid signature but insufficient permissions |
| 404 | Not Found | Resource (event/account) does not exist |
| 500 | Internal Server Error | Unexpected server error |

---

## Idempotency Behavior

The system guarantees idempotent processing based on `X-Event-Id`:

| Scenario | Response | HTTP Code |
|----------|----------|-----------|
| First request with new `eventId` | Event processed | 200 |
| Duplicate request (status: DONE) | "Already processed" | 200 |
| Duplicate request (status: PROCESSING) | "Currently processing" | 200 |
| Duplicate request (status: FAILED) | Previous failure details | 200 |

**Important:** Even duplicate requests return `200 OK` to prevent unnecessary retries.

---

## Testing Guide

### 1. Start the Server

```bash
export WEBHOOK_SECRET="test-secret-key"
./gradlew bootRun
```

### 2. Create a Test Account

The server automatically creates accounts when processing events, but you can verify with:

```bash
curl http://localhost:8080/accounts/test-user-001
# Expected: 404 (if not exists yet)
```

### 3. Send a Test Webhook

```bash
# Generate signature
SECRET="test-secret-key"
PAYLOAD='{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"test-user-001","data":{"newEmail":"test@example.com"},"timestamp":"2024-12-22T10:00:00Z"}'
SIGNATURE=$(echo -n "$PAYLOAD" | openssl dgst -sha256 -hmac "$SECRET" | sed 's/^.* //')

# Send webhook
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-test-001" \
  -H "X-Signature: sha256=$SIGNATURE" \
  -d "$PAYLOAD"

# Expected: {"success":true,"message":"Event processed successfully",...}
```

### 4. Verify Account Updated

```bash
curl http://localhost:8080/accounts/test-user-001
# Expected: {"accountKey":"test-user-001","email":"test@example.com","status":"ACTIVE",...}
```

### 5. Check Event Status

```bash
curl http://localhost:8080/inbox/events/evt-test-001
# Expected: {"eventId":"evt-test-001","status":"DONE",...}
```

### 6. Test Idempotency

```bash
# Send the same webhook again
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-test-001" \
  -H "X-Signature: sha256=$SIGNATURE" \
  -d "$PAYLOAD"

# Expected: {"success":true,"message":"Event already processed",...}
```

### 7. Test Invalid Signature

```bash
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-test-002" \
  -H "X-Signature: sha256=invalid" \
  -d "$PAYLOAD"

# Expected: 401 Unauthorized
```

---

## Rate Limiting (Optional)

If implemented, rate limiting applies:

| Limit | Scope | Response Header |
|-------|-------|-----------------|
| 100 requests/minute | Per IP | `X-RateLimit-Remaining` |

When exceeded:
```json
{
  "error": "Too Many Requests",
  "message": "Rate limit exceeded. Try again in 30 seconds.",
  "timestamp": "2024-12-22T10:00:00Z"
}
```
**HTTP Code:** 429

---

## Security Considerations

1. **HMAC Secret Management**
   - Store `WEBHOOK_SECRET` in environment variables
   - Never commit secrets to version control
   - Rotate secrets periodically

2. **Request Validation**
   - Always validate `X-Event-Id` format (prevent injection)
   - Validate `accountKey` format
   - Sanitize all user input

3. **Signature Verification**
   - Use constant-time comparison to prevent timing attacks
   - Verify signature before any processing
   - Log failed signature attempts

4. **Database Security**
   - Use prepared statements (JPA/Hibernate default)
   - Implement unique constraints on `eventId`
   - Regular backups

---

## Performance Notes

- **Average Response Time:** < 100ms (local processing)
- **Async Processing:** < 50ms webhook response, background processing
- **Database:** SQLite suitable for development/testing; consider PostgreSQL for production
- **Concurrent Requests:** Supported via Spring Boot thread pool

---

## Changelog

### Version 1.0.0 (2024-12-22)
- Initial API specification
- Support for 3 event types: EMAIL_FORWARDING_CHANGED, ACCOUNT_DELETED, APPLE_ACCOUNT_DELETED
- HMAC-SHA256 signature validation
- Idempotency based on X-Event-Id
- Event status tracking: RECEIVED → PROCESSING → DONE/FAILED
