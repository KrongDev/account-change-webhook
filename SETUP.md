# Setup Guide

## Prerequisites
- **Java 17** Development Kit (JDK)
- **Gradle** 8.x (optional if using provided wrapper)

## Environment Configuration
You must set the `WEBHOOK_SECRET` environment variable. This secret is used to validate HMAC signatures on incoming webhooks.

### Windows (PowerShell)
```powershell
$env:WEBHOOK_SECRET="your-safe-secret"
```

### Linux / macOS
```bash
export WEBHOOK_SECRET="your-safe-secret"
```

## Running the Application

### 1. Build
If you have Gradle installed:
```bash
gradle build
```
Or use the wrapper if included (note: wrapper generation requires gradle):
```bash
./gradlew build
```

### 2. Run
```bash
./gradlew bootRun
```
Or run the JAR directly:
```bash
java -jar build/libs/webhook-processor-0.0.1-SNAPSHOT.jar
```

## Database Initialization
The application uses SQLite (`webhook.db`).
- Tables are automatically created from `schema.sql` or JPA `ddl-auto` on startup.
- `webhook.db` file will be created in the project root.

## Troubleshooting
If `gradlew` is missing, you can install Gradle via your package manager (e.g. `brew install gradle` or `choco install gradle`) and run:
```bash
gradle wrapper
```
to generate the wrapper scripts.
