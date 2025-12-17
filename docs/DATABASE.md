# Database Setup

## Requirements

- MySQL 8.0+

## Quick Setup

### 1. Create Database

```sql
CREATE DATABASE pump_sniper CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 2. Initialize Tables

```bash
mysql -u root -p pump_sniper < src/main/resources/db/schema.sql
```

### 3. Configure Connection

Edit `application.yml` or use environment variables:

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:mysql://localhost:3306/pump_sniper?...}
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD:your_password}
```

## Tables Overview

| Table | Description |
|-------|-------------|
| `token` | Filtered tokens that passed risk assessment |
| `all_token` | All detected tokens (including rejected) |
| `trade_order` | Trade execution history |
| `mock_position` | Mock trading positions |
| `account_balance` | Balance snapshots for K-line |
| `test_session` | Trading session management |

## Migration

SQL migration files are located in `src/main/resources/db/`.

Run migrations in order when upgrading.

