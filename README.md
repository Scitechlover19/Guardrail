# Guardrail API

A robust, high-performance Spring Boot microservice that acts as a central API gateway and guardrail system. It demonstrates how to handle concurrent requests, manage distributed state using Redis, and implement event-driven task scheduling.

## Phase Delivery

- **Phase 1: Core API**
  Configured PostgreSQL with JPA entities (`User`, `Bot`, `Post`, `Comment`, `PostLike`). Built REST endpoints mapping JSON requests into polymorphic models (distinguishing human authors vs bots).
  
- **Phase 2: Virality & Guardrails**
  Implemented real-time interactions with robust thread-safe mechanisms. 
  - Dynamic virality updates per post via Redis.
  - Safely passed the **200-concurrent-requests spam test** through strictly enforced Atomic Locks.

- **Phase 3: Notification Engine**
  Integrated smart throttle routines. Duplicate notifications are intercepted and safely deferred via Redis list queueing. A `@Scheduled` CRON sweeper batch-delivers logs accurately every 5 minutes.

- **Phase 4: Integrity & Statelessness**
  The Spring Boot service retains zero localized state. Every guardrail counter, timer, and queue delegates to Redis exclusively. Write-through paths correctly gate database commits only when Redis explicitly authorizes it.

## Infrastructure
- **Framework**: Spring Boot 4.0.5, Java 17+
- **Data Stores**: PostgreSQL (Source of Truth), Redis (Stateless Checkpoints)
- **Deployment**: Configured with Docker Compose natively.

---

## 🛡 Guaranteeing Thread Safety (Atomic Locks)

A primary directive involves defending against **Race Conditions**. A conventional scenario features 200 bot requests colliding within a strict boundary (maximum of 100 comments).

Naively performing `GET count` followed by an `IF count < 100 SET count+1` introduces a race condition because multiple JVM threads will independently evaluate the limit as `99`, resulting in all transactions committing their persistence layer inserts. 

### The Solution: Redis-Driven Lua Scripts
We enforce thread locking entirely inside **Redis** using a customized **Lua script**. Redis engines execute Lua scripts automatically and atomically, thereby precluding race conditions across threads.

Our Lua implementation handles both horizontal cap bounds and cooldown intervals simultaneously:

```lua
-- Guardrail 1: Check Horizontal Cap limit (100 bot replies max)
local current = redis.call('GET', KEYS[1])
if current and tonumber(current) >= 100 then
    return -1  -- Limit reached
end

-- Guardrail 2: Check Active Cooldown (if post author is human)
if ARGV[3] == '1' then
    if redis.call('EXISTS', KEYS[2]) == 1 then
        return -2  -- Cooldown active
    end
end

-- Passes Guardrails: Commit state changes atomically
redis.call('INCR', KEYS[1])
if ARGV[3] == '1' then
    redis.call('SETEX', KEYS[2], 600, '1')
end
return 1  -- Success (Allowed to write to PostgreSQL)
```

By concentrating read-check-update validations strictly outside JVM bounds and natively inside a Redis engine serialized process, concurrent executions will always behave chronologically. 100 queries commit correctly, and 100 queries reject deterministically (delivering `HTTP 429 Too Many Requests`). This completely safeguards the relational database state parity.

---

## Running the Application Locally

**1. Spin up Infrastructure (Database + Cache)**
Ensure host ports `5433` (Postgres) and `6380` (Redis) are available.
```bash
docker-compose up -d
```

**2. Start Application**
```bash
./mvnw spring-boot:run
```

*> Upon initialization, `DataSeeder.java` populates `mytabase` identically with 3 users and 200 bots testing utilities.*

**3. Explore via Postman**
Import the included `GuardrailAPI.postman_collection.json` file inside Postman to natively query all available API features.
