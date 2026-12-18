# Payment SDET Resilience Lab

A lightweight **Payment Authorization & Settlement** REST API (Java 21, Spring Boot 3, Gradle Kotlin DSL) built as a laboratory for **resilient, production-grade test automation**: idempotency, network faults, flaky/volatile features, contract checks and parallel execution.

## Gitflow Branching Strategy

| Branch | Purpose | Created from | Merges into |
|---|---|---|---|
| `main` | Production-ready, tagged releases only | - | - |
| `develop` | Integration branch for completed features | `main` | `main` (via `release/*`) |
| `feature/*` | One branch per capability / test scenario | `develop` | `develop` (`--no-ff`) |
| `release/*` | Release stabilization | `develop` | `main` and `develop` |
| `hotfix/*` | Urgent production fixes | `main` | `main` and `develop` |

Rules: Conventional Commits in English (`feat:`, `fix:`, `test:`, `build:`, `docs:`, `chore:`), small logical commits, and every feature merged with `git merge --no-ff` to keep the history explicit.

## Architecture

```
web / promotions (controllers, DTOs, ProblemDetail error mapping)
        |
service (PaymentService: idempotency, fraud gate, refund rules)
        |                         \
repository (PaymentRepository)     gateway (FraudCheckClient port)
  InMemoryPaymentRepository          HttpFraudCheckClient -> POST {fraud-check.base-url}/fraud/check
  (ConcurrentHashMap, atomic ops)    (connect/read timeouts, 5xx -> FraudCheckUnavailableException)
```

### Endpoints

| Method & path | Success | Errors |
|---|---|---|
| `POST /api/v1/payments/authorize` | `201 Created` | `400` validation, `409` duplicate `idempotencyKey`, `503` fraud service down/timeout |
| `GET /api/v1/payments/{transactionId}` | `200 OK` | `404` |
| `POST /api/v1/payments/{transactionId}/refund` | `200 OK` | `404`, `422` already refunded |
| `POST /api/v1/promotions/cashback` | `200 OK` | `400`, `503` campaign disabled |

Authorize body: `{"amount": 100.00, "currency": "USD", "cardToken": "tok_123", "idempotencyKey": "abc-1"}`.

The **cashback** endpoint is deliberately volatile: its rate depends on day of week (weekday vs. weekend boost, via an injectable `Clock`) and on configuration (`promotions.cashback.*`, including an on/off switch).

The **fraud check** is an outbound HTTP dependency (`fraud-check.base-url`, default `http://localhost:9099`) with short timeouts, so WireMock can simulate delays, connection resets and 5xx responses.

## Running

Requires JDK 21 (Gradle toolchain resolves it automatically).

```bash
./gradlew test                                   # all tests, JUnit 5 parallel execution enabled
./gradlew test -PincludeTags=smoke               # only smoke
./gradlew test -PincludeTags=smoke,contract      # smoke OR contract
./gradlew test -PexcludeTags=regression          # everything except regression
./gradlew bootRun                                # start the API on :8080
```

Tags: `smoke`, `regression`, `contract`. Parallelism is configured in `build.gradle.kts` and `src/test/resources/junit-platform.properties` (concurrent classes and methods, dynamic strategy) - tests must therefore be isolated and share no mutable state.

Stack: Spring Boot Starter Web/Validation/Test, JUnit 5, Mockito, AssertJ, REST Assured, WireMock (standalone), JsonUnit (`json-unit-assertj`); versions live in `gradle/libs.versions.toml`.

## Where human exploratory testing remains essential

Golden-master tests lock amount, currency, and status. They ignore `transactionId` and the timestamps `createdAt` / `refundedAt`. A person is still needed where the oracle is not a file:

- Campaign wording, timezone boundaries around midnight, and marketing exceptions the fixed clock does not model
- Whether a ProblemDetail message is clear enough for a support agent to act on
- Issuer and card-network behavior that a WireMock stub cannot represent
- Operational judgment during an incident: which failure bucket to chase first, and whether the customer-visible outcome is acceptable

## SDET Engineering Scenarios (next step)

| # | Scenario | Target under test | Techniques / tools | Tag |
|---|---|---|---|---|
| 1 | Idempotent authorization under concurrency (same key from N threads -> exactly one `201`, rest `409`) | `POST /payments/authorize`, `InMemoryPaymentRepository` | REST Assured, `ExecutorService`, AssertJ | `regression` |
| 2 | Fraud service timeout / 5xx resilience (`503`, no payment persisted) | `FraudCheckClient` | WireMock fixed delay, fault and 5xx stubs | `regression` |
| 3 | Refund state machine (`200` first, `422` second, `404` unknown) | `POST /payments/{id}/refund` | REST Assured, AssertJ | `smoke` |
| 4 | API contract verification of response payloads | all payment endpoints | JsonUnit (`json-unit-assertj`) with placeholders/ignored fields | `contract` |
| 5 | Volatile feature isolation (weekday vs. weekend cashback, campaign off) | `POST /promotions/cashback` | Fixed `Clock`, config overrides, Mockito | `regression` |
| 6 | Parallel-safe, tag-driven suite (isolated data, random WireMock ports, tag filtering in CI) | whole suite | JUnit 5 parallel execution, `-PincludeTags` | `smoke` / `contract` |
