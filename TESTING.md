# Testing Guide

## Automated Tests

We use **JUnit 5** and **Spring Boot Test**.

### Run All Tests
```bash
./gradlew test
```

### Coverage Report
Generated via JaCoCo:
```bash
./gradlew jacocoTestReport
# Open build/reports/jacoco/test/html/index.html
```

## Manual Testing (curl)

### 1. Generate Signature
You need to calculate the HMAC-SHA256 signature of your payload.
Example (Python):
```python
import hmac, hashlib
secret = b'test-secret'
payload = b'{"eventType":"EMAIL_FORWARDING_CHANGED",...}'
sig = hmac.new(secret, payload, hashlib.sha256).hexdigest()
print(f"sha256={sig}")
```

### 2. Send Request
```bash
curl -X POST http://localhost:8080/webhooks/account-changes \
  -H "Content-Type: application/json" \
  -H "X-Event-Id: evt-100" \
  -H "X-Signature: sha256=YOUR_CALCULATED_SIGNATURE" \
  -d '{"eventType":"EMAIL_FORWARDING_CHANGED", "accountKey":"acc-1", "data":{"newEmail":"foo@bar.com"}, "timestamp":"2023-01-01"}'
```

### 3. Verification
Check the account status:
```bash
curl http://localhost:8080/accounts/acc-1
```
Check event status:
```bash
curl http://localhost:8080/inbox/events/evt-100
```
