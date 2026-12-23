# Payment SDET Resilience Lab

[![CI](https://github.com/cristianopcortez/payment-sdet-resilience-lab/actions/workflows/ci.yml/badge.svg)](https://github.com/cristianopcortez/payment-sdet-resilience-lab/actions/workflows/ci.yml)

Versão em português, com explicações para quem vem de Appium e Selenium: [README.pt.md](README.pt.md). Roteiro de estudo: [ROTEIRO.pt.md](ROTEIRO.pt.md).

A lightweight **Payment Authorization & Settlement** REST API (Java 21, Spring Boot 3, Gradle Kotlin DSL) built as a laboratory for **resilient, production-grade test automation**: idempotency, network faults, flaky/volatile features, contract checks and parallel execution.

This laboratory is described in a [LinkedIn post by Cristiano Cortez](https://www.linkedin.com/posts/cristianocortez_java-springboot-sdet-activity-7540732880507789312-uw8C). The English translation of that post is below.

## From the LinkedIn post

Automated tests that break on every contract change, or that take minutes to run, do not protect the deploy. They only slow the pipeline down.

To solve in practice the six most common quality-engineering (SDET) bottlenecks in financial microservices, this open-source laboratory was built in Java 21 + Spring Boot 3 + Gradle (Kotlin DSL), simulating a Payment Authorization and Settlement API:

1. **Automatic failure triage:** a custom JUnit 5 extension (`FailureTriageExtension`) classifies errors as a business-rule failure, a contract break, a timeout/infrastructure fault (WireMock 5xx), or invalid test data.
2. **Contract maintainability:** an API Client / Endpoint Objects pattern over REST Assured isolates routes and payloads from the test cases.
3. **Suite performance and concurrency:** a shared Spring + WireMock context, thread-safe Test Data Builders, and a 12-thread test that validates idempotency (`201` vs `409`).
4. **Latency guard on smoke tests:** `SmokeSlaExtension` requires each smoke call to finish in under 500 ms after warm-up. That check also revealed a real bottleneck in `HttpURLConnection` and motivated the migration to the JDK `HttpClient`.
5. **Shielding of dynamic payloads:** Approval / Golden Master tests with JsonUnit ignore variable fields (IDs and timestamps).
6. **ROI on volatile rules:** fast in-process tests use an injectable `Clock` and feature flags for unstable promotional rules, without depending on heavy end-to-end flows.

The whole project was versioned with strict Gitflow (isolated feature branches, `--no-ff` merges, and release `v1.0.0`), with automatic validation and JUnit reports on GitHub Actions.

How do you structure failure triage and smoke-test SLA control in your Java services?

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

## Continuous integration

`.github/workflows/ci.yml` runs `./gradlew check` on pushes and pull requests to `main` and `develop`. The job uses Temurin 21. JUnit HTML reports (`build/reports/tests`) and XML results (`build/test-results`) are uploaded as a workflow artifact.

## Where human exploratory testing remains essential

Golden-master tests lock amount, currency, and status. They ignore `transactionId` and the timestamps `createdAt` / `refundedAt`. A person is still needed where the oracle is not a file:

- Campaign wording, timezone boundaries around midnight, and marketing exceptions the fixed clock does not model
- Whether a ProblemDetail message is clear enough for a support agent to act on
- Issuer and card-network behavior that a WireMock stub cannot represent
- Operational judgment during an incident: which failure bucket to chase first, and whether the customer-visible outcome is acceptable

## SDET Engineering Scenarios

| # | Scenario | Branch | Package | What it proves | Tag |
|---|---|---|---|---|---|
| 1 | Failure triage | `feature/scenario-1-failure-triage` | `triage` | Classify failures. Fraud timeout and 5xx return 503 and persist nothing | `regression` |
| 2 | API client abstraction | `feature/scenario-2-api-client-abstraction` | `client` | Endpoint objects. Tests do not hardcode paths or raw JSON | `regression` |
| 3 | Framework optimization | `feature/scenario-3-framework-optimization` | `support` | Request builder, one shared Spring Boot + WireMock context, atomic idempotency under concurrency | `smoke`, `regression` |
| 4 | Smoke performance | `feature/scenario-4-smoke-performance` | `performance` | 500ms budget after warm-up. `./gradlew test -PincludeTags=smoke` | `smoke` |
| 5 | Approval testing | `feature/scenario-5-approval-testing` | `approval` | JsonUnit golden masters ignoring `transactionId` and timestamps | `contract` |
| 6 | Volatile module ROI | `feature/scenario-6-volatile-module-roi` | `roi` | Fixed `Clock` and the campaign flag instead of an end-to-end flow | `regression` |

## Why cashback is tested in-process

`POST /api/v1/promotions/cashback` changes with the day of the week and with `promotions.cashback.enabled`. Driving that through a full API stack would tie the result to the CI calendar and would spend seconds booting Spring and WireMock for a rule that is a few lines of arithmetic.

`CashbackRoiTest` builds `CashbackService` with `Clock.fixed` (Friday versus Saturday) and a `CashbackProperties` flag. The disabled campaign is asserted as HTTP 503 on a standalone `MockMvc`, still without a server. The suite stays parallel-safe and free of sleeps. The cost of an end-to-end campaign test is not paid back by extra confidence, which is the ROI of keeping this module small and in-process.
