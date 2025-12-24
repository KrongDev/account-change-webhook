# Database Schema

## Overview

This document describes the database schema for the Account Change Webhook Server. The system uses **SQLite** for development and testing, with a design that's easily portable to PostgreSQL for production.

**Schema Version:** 1.0.0  
**Last Updated:** 2024-12-22

---

## Entity Relationship Diagram

```mermaid
erDiagram
    EVENTS ||--o{ ACCOUNTS : references
    
    EVENTS {
        BIGINT id PK "Auto-increment primary key"
        VARCHAR event_id UK "Unique event identifier"
        VARCHAR event_type "EMAIL_FORWARDING_CHANGED, etc"
        VARCHAR account_key FK "References accounts"
        TEXT payload "Raw JSON request body"
        VARCHAR status "RECEIVED, PROCESSING, DONE, FAILED"
        TEXT error_message "Failure reason (nullable)"
        TIMESTAMP created_at "Event received timestamp"
        TIMESTAMP updated_at "Last status update timestamp"
        TIMESTAMP processed_at "Processing completion timestamp"
    }
    
    ACCOUNTS {
        BIGINT id PK "Auto-increment primary key"
        VARCHAR account_key UK "Business key"
        VARCHAR email "Current email address"
        VARCHAR status "ACTIVE, DELETED, APPLE_DELETED"
        TIMESTAMP created_at "Account creation timestamp"
        TIMESTAMP updated_at "Last modification timestamp"
    }
```

---

## Tables

### 1. `events`

Stores all incoming webhook events with their processing status and metadata.

| Column | Type | Constraints | Default | Description |
|--------|------|-------------|---------|-------------|
| `id` | BIGINT | PK, AUTO_INCREMENT | - | Internal surrogate key |
| `event_id` | VARCHAR(255) | UNIQUE, NOT NULL | - | External event identifier (from `X-Event-Id` header) |
| `event_type` | VARCHAR(50) | NOT NULL | - | Type of event (Enum: EMAIL_FORWARDING_CHANGED, ACCOUNT_DELETED, APPLE_ACCOUNT_DELETED) |
| `account_key` | VARCHAR(255) | NOT NULL | - | Target account identifier |
| `payload` | TEXT | NOT NULL | - | Raw JSON request body for audit and replay |
| `status` | VARCHAR(20) | NOT NULL | 'RECEIVED' | Current processing status (Enum: RECEIVED, PROCESSING, DONE, FAILED) |
| `error_message` | TEXT | NULL | NULL | Detailed error message if status is FAILED |
| `created_at` | TIMESTAMP | NOT NULL | CURRENT_TIMESTAMP | When the event was first received |
| `updated_at` | TIMESTAMP | NOT NULL | CURRENT_TIMESTAMP | Last status update time |
| `processed_at` | TIMESTAMP | NULL | NULL | When processing completed (DONE or FAILED) |

**Constraints:**
- `UNIQUE INDEX` on `event_id` (enforces idempotency at DB level)
- `CHECK` constraint: `status IN ('RECEIVED', 'PROCESSING', 'DONE', 'FAILED')`
- `CHECK` constraint: `event_type IN ('EMAIL_FORWARDING_CHANGED', 'ACCOUNT_DELETED', 'APPLE_ACCOUNT_DELETED')`

**Sample Data:**
```sql
INSERT INTO events (event_id, event_type, account_key, payload, status) VALUES
('evt-001', 'EMAIL_FORWARDING_CHANGED', 'user-123', '{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"user-123","data":{"newEmail":"new@example.com"},"timestamp":"2024-12-22T10:00:00Z"}', 'DONE');
```

---

### 2. `accounts`

Stores the current state of user accounts managed by the system.

| Column | Type | Constraints | Default | Description |
|--------|------|-------------|---------|-------------|
| `id` | BIGINT | PK, AUTO_INCREMENT | - | Internal surrogate key |
| `account_key` | VARCHAR(255) | UNIQUE, NOT NULL | - | Business key (external identifier) |
| `email` | VARCHAR(320) | NOT NULL | - | Current email address (max 320 chars per RFC 5321) |
| `status` | VARCHAR(20) | NOT NULL | 'ACTIVE' | Account status (Enum: ACTIVE, DELETED, APPLE_DELETED) |
| `created_at` | TIMESTAMP | NOT NULL | CURRENT_TIMESTAMP | Account creation timestamp |
| `updated_at` | TIMESTAMP | NOT NULL | CURRENT_TIMESTAMP | Last modification timestamp |

**Constraints:**
- `UNIQUE INDEX` on `account_key` (business key constraint)
- `CHECK` constraint: `status IN ('ACTIVE', 'DELETED', 'APPLE_DELETED')`
- `CHECK` constraint: `email LIKE '%@%'` (basic email validation)

**Sample Data:**
```sql
INSERT INTO accounts (account_key, email, status) VALUES
('user-123', 'user@example.com', 'ACTIVE'),
('user-456', 'deleted@example.com', 'DELETED'),
('user-789', 'apple@example.com', 'APPLE_DELETED');
```

---

## Indexes

Indexes are crucial for query performance and constraint enforcement.

| Index Name | Table | Columns | Type | Purpose |
|------------|-------|---------|------|---------|
| `pk_events` | events | id | PRIMARY KEY | Unique row identifier |
| `uk_events_event_id` | events | event_id | UNIQUE | Idempotency enforcement |
| `idx_events_status` | events | status | INDEX | Fast filtering by processing status |
| `idx_events_account_key` | events | account_key | INDEX | Fast lookup of events by account |
| `idx_events_created_at` | events | created_at | INDEX | Time-based queries and cleanup |
| `pk_accounts` | accounts | id | PRIMARY KEY | Unique row identifier |
| `uk_accounts_account_key` | accounts | account_key | UNIQUE | Business key constraint |
| `idx_accounts_email` | accounts | email | INDEX | Email lookup (optional) |
| `idx_accounts_status` | accounts | status | INDEX | Status filtering (optional) |

**Index Cardinality Estimates:**
- `event_id`: Very high (1:1 with rows)
- `status`: Low (4 possible values)
- `account_key`: High (unique per account)

---

## State Transition Diagrams

### Event Status Lifecycle

```mermaid
stateDiagram-v2
    [*] --> RECEIVED: Webhook received
    RECEIVED --> PROCESSING: Start processing
    PROCESSING --> DONE: Success
    PROCESSING --> FAILED: Error occurred
    DONE --> [*]
    FAILED --> [*]
    
    note right of RECEIVED
        Initial state
        Event saved to DB
    end note
    
    note right of PROCESSING
        Business logic executing
        Account being updated
    end note
    
    note right of DONE
        Successfully processed
        Account updated
        processed_at set
    end note
    
    note right of FAILED
        Processing failed
        error_message recorded
        processed_at set
    end note
```

**State Descriptions:**

| Status | Description | Transitions | Terminal? |
|--------|-------------|-------------|-----------|
| `RECEIVED` | Event received and saved | → PROCESSING | No |
| `PROCESSING` | Currently being processed | → DONE, FAILED | No |
| `DONE` | Successfully completed | None | Yes |
| `FAILED` | Processing failed | None | Yes |

---

### Account Status Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: Account created
    ACTIVE --> DELETED: User deletes account
    ACTIVE --> APPLE_DELETED: Apple account deleted
    DELETED --> [*]
    APPLE_DELETED --> [*]
    
    note right of ACTIVE
        Normal operational state
        User can use the service
    end note
    
    note right of DELETED
        User-initiated deletion
        Data retention may apply
    end note
    
    note right of APPLE_DELETED
        Provider-level deletion
        Cascading deletion required
    end note
```

**State Descriptions:**

| Status | Description | Triggered By | Reversible? |
|--------|-------------|--------------|-------------|
| `ACTIVE` | Account is operational | Account creation | - |
| `DELETED` | User deleted account | ACCOUNT_DELETED event | No |
| `APPLE_DELETED` | Provider deleted account | APPLE_ACCOUNT_DELETED event | No |

---

## Schema Creation SQL

### SQLite Schema

```sql
-- ============================================================
-- Events Table
-- ============================================================
CREATE TABLE IF NOT EXISTS events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    event_id VARCHAR(255) NOT NULL UNIQUE,
    event_type VARCHAR(50) NOT NULL,
    account_key VARCHAR(255) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
    error_message TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMP,
    
    -- Constraints
    CHECK (status IN ('RECEIVED', 'PROCESSING', 'DONE', 'FAILED')),
    CHECK (event_type IN ('EMAIL_FORWARDING_CHANGED', 'ACCOUNT_DELETED', 'APPLE_ACCOUNT_DELETED'))
);

-- Indexes for events table
CREATE UNIQUE INDEX IF NOT EXISTS uk_events_event_id ON events(event_id);
CREATE INDEX IF NOT EXISTS idx_events_status ON events(status);
CREATE INDEX IF NOT EXISTS idx_events_account_key ON events(account_key);
CREATE INDEX IF NOT EXISTS idx_events_created_at ON events(created_at);

-- ============================================================
-- Accounts Table
-- ============================================================
CREATE TABLE IF NOT EXISTS accounts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_key VARCHAR(255) NOT NULL UNIQUE,
    email VARCHAR(320) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    -- Constraints
    CHECK (status IN ('ACTIVE', 'DELETED', 'APPLE_DELETED')),
    CHECK (email LIKE '%@%')
);

-- Indexes for accounts table
CREATE UNIQUE INDEX IF NOT EXISTS uk_accounts_account_key ON accounts(account_key);
CREATE INDEX IF NOT EXISTS idx_accounts_email ON accounts(email);
CREATE INDEX IF NOT EXISTS idx_accounts_status ON accounts(status);
```

---

## PostgreSQL Schema (Production)

For production environments, use PostgreSQL with these enhancements:

```sql
-- Enable UUID extension
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Events table with additional features
CREATE TABLE events (
    id BIGSERIAL PRIMARY KEY,
    event_id VARCHAR(255) NOT NULL UNIQUE,
    event_type VARCHAR(50) NOT NULL,
    account_key VARCHAR(255) NOT NULL,
    payload JSONB NOT NULL,  -- Use JSONB for better querying
    status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
    error_message TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMP WITH TIME ZONE,
    
    CONSTRAINT chk_events_status CHECK (status IN ('RECEIVED', 'PROCESSING', 'DONE', 'FAILED')),
    CONSTRAINT chk_events_type CHECK (event_type IN ('EMAIL_FORWARDING_CHANGED', 'ACCOUNT_DELETED', 'APPLE_ACCOUNT_DELETED'))
);

-- Accounts table
CREATE TABLE accounts (
    id BIGSERIAL PRIMARY KEY,
    account_key VARCHAR(255) NOT NULL UNIQUE,
    email VARCHAR(320) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    
    CONSTRAINT chk_accounts_status CHECK (status IN ('ACTIVE', 'DELETED', 'APPLE_DELETED')),
    CONSTRAINT chk_accounts_email CHECK (email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$')
);

-- Indexes
CREATE INDEX idx_events_status ON events(status) WHERE status IN ('RECEIVED', 'PROCESSING');
CREATE INDEX idx_events_account_key ON events(account_key);
CREATE INDEX idx_events_created_at ON events(created_at DESC);
CREATE INDEX idx_accounts_email ON accounts(email);

-- Trigger for auto-updating updated_at
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER update_events_updated_at BEFORE UPDATE ON events
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_accounts_updated_at BEFORE UPDATE ON accounts
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
```

---

## Data Migration

### Initial Seed Data

```sql
-- Test account for development
INSERT INTO accounts (account_key, email, status) VALUES
('test-account-001', 'test@example.com', 'ACTIVE')
ON CONFLICT (account_key) DO NOTHING;

-- Sample events for testing
INSERT INTO events (event_id, event_type, account_key, payload, status, processed_at) VALUES
('evt-sample-001', 'EMAIL_FORWARDING_CHANGED', 'test-account-001', 
 '{"eventType":"EMAIL_FORWARDING_CHANGED","accountKey":"test-account-001","data":{"newEmail":"test@example.com"},"timestamp":"2024-12-22T10:00:00Z"}',
 'DONE', CURRENT_TIMESTAMP)
ON CONFLICT (event_id) DO NOTHING;
```

---

## Query Examples

### Common Queries

**1. Check if event exists (Idempotency)**
```sql
SELECT id, status, error_message 
FROM events 
WHERE event_id = 'evt-123';
```

**2. Get all pending events**
```sql
SELECT event_id, event_type, account_key, created_at
FROM events
WHERE status IN ('RECEIVED', 'PROCESSING')
ORDER BY created_at ASC;
```

**3. Get account current state**
```sql
SELECT account_key, email, status, updated_at
FROM accounts
WHERE account_key = 'user-123';
```

**4. Get all events for an account**
```sql
SELECT event_id, event_type, status, created_at, processed_at
FROM events
WHERE account_key = 'user-123'
ORDER BY created_at DESC;
```

**5. Event processing statistics**
```sql
SELECT 
    status,
    COUNT(*) as count,
    ROUND(COUNT(*) * 100.0 / SUM(COUNT(*)) OVER(), 2) as percentage
FROM events
GROUP BY status;
```

**6. Failed events in last 24 hours**
```sql
SELECT event_id, event_type, account_key, error_message, created_at
FROM events
WHERE status = 'FAILED'
  AND created_at >= datetime('now', '-1 day')
ORDER BY created_at DESC;
```

---

## Database Maintenance

### Cleanup Old Events (Optional)

For production systems with high event volume, consider archiving old events:

```sql
-- Archive events older than 90 days (PostgreSQL)
CREATE TABLE events_archive AS
SELECT * FROM events
WHERE created_at < NOW() - INTERVAL '90 days'
  AND status IN ('DONE', 'FAILED');

-- Delete archived events
DELETE FROM events
WHERE created_at < NOW() - INTERVAL '90 days'
  AND status IN ('DONE', 'FAILED');
```

### Vacuum (SQLite)

```sql
-- Reclaim space and optimize
VACUUM;
ANALYZE;
```

---

## Performance Tuning

### Index Usage Analysis (PostgreSQL)

```sql
-- Check index usage
SELECT 
    schemaname,
    tablename,
    indexname,
    idx_scan as index_scans,
    idx_tup_read as tuples_read,
    idx_tup_fetch as tuples_fetched
FROM pg_stat_user_indexes
WHERE schemaname = 'public'
ORDER BY idx_scan DESC;
```

### Query Performance

| Query Type | Expected Time | Index Used |
|------------|---------------|------------|
| Idempotency check | < 1ms | uk_events_event_id |
| Get pending events | < 10ms | idx_events_status |
| Account lookup | < 1ms | uk_accounts_account_key |
| Event history | < 5ms | idx_events_account_key |

---

## Data Retention Policy

| Table | Retention Period | Strategy |
|-------|------------------|----------|
| `events` | 90 days (configurable) | Archive and delete |
| `accounts` | Indefinite | Keep all (GDPR: delete on request) |

**Implementation:**
```kotlin
@Scheduled(cron = "0 0 2 * * ?")  // Daily at 2 AM
fun archiveOldEvents() {
    val cutoffDate = LocalDateTime.now().minusDays(90)
    val oldEvents = eventRepository.findByCreatedAtBefore(cutoffDate)
    // Archive to external storage
    // Then delete
}
```

---

## Backup Strategy

### SQLite Backup

```bash
# Daily backup
sqlite3 webhook.db ".backup webhook_backup_$(date +%Y%m%d).db"

# Restore
cp webhook_backup_20241222.db webhook.db
```

### PostgreSQL Backup

```bash
# Daily backup
pg_dump -U postgres -d webhook_db > webhook_backup_$(date +%Y%m%d).sql

# Restore
psql -U postgres -d webhook_db < webhook_backup_20241222.sql
```

---

## Schema Versioning

Use Flyway or Liquibase for production:

**V1__initial_schema.sql**
```sql
-- Initial schema creation
-- (Same as SQLite schema above)
```

**V2__add_retry_count.sql** (Future enhancement)
```sql
ALTER TABLE events ADD COLUMN retry_count INTEGER DEFAULT 0;
CREATE INDEX idx_events_retry ON events(retry_count) WHERE status = 'FAILED';
```

---

## Security Considerations

1. **Access Control**
   - Use separate DB users for app vs admin
   - Grant minimum required privileges

2. **Sensitive Data**
   - Consider encrypting `payload` column
   - Email addresses should be handled per privacy regulations

3. **SQL Injection**
   - Always use parameterized queries (JPA handles this)
   - Never concatenate SQL strings

4. **Audit Trail**
   - All events are immutable (no DELETE, only INSERT/UPDATE)
   - `created_at` and `updated_at` provide audit timestamps

---

## Troubleshooting

### Common Issues

**1. Unique Constraint Violation**
```
Error: UNIQUE constraint failed: events.event_id
Solution: Idempotency check should catch this at app level
Action: Return existing event status
```

**2. Database Locked (SQLite)**
```
Error: database is locked
Solution: SQLite has limited concurrency
Action: Retry with exponential backoff or switch to PostgreSQL
```

**3. Missing Index Performance**
```
Error: Slow queries
Solution: Check index usage with EXPLAIN QUERY PLAN
Action: Add missing indexes
```

---

## Appendix: JPA Entity Mappings

### Event Entity

```kotlin
@Entity
@Table(
    name = "events",
    uniqueConstraints = [UniqueConstraint(columnNames = ["event_id"])],
    indexes = [
        Index(name = "idx_events_status", columnList = "status"),
        Index(name = "idx_events_account_key", columnList = "account_key")
    ]
)
class Event(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    
    @Column(name = "event_id", nullable = false, unique = true, length = 255)
    val eventId: String,
    
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    val eventType: EventType,
    
    // ... other fields
)
```

### Account Entity

```kotlin
@Entity
@Table(
    name = "accounts",
    uniqueConstraints = [UniqueConstraint(columnNames = ["account_key"])],
    indexes = [Index(name = "idx_accounts_email", columnList = "email")]
)
class Account(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    
    @Column(name = "account_key", nullable = false, unique = true, length = 255)
    val accountKey: String,
    
    // ... other fields
)
```
