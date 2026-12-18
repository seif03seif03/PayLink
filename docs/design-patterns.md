# PayLink design patterns

This document describes six patterns and design approaches present in PayLink. Strategy and Adapter are classic design patterns; the notification listener uses an Observer-style event mechanism. The factory-style registry, Repository, and transition-map state machine are described accurately below without claiming that they are GoF Factory Method or GoF State implementations.

| Pattern or approach | Main module | Purpose |
| --- | --- | --- |
| Strategy | Fees and Commissions | Select a fee calculation algorithm. |
| Adapter | Biller Integration | Translate provider protocols to shared contracts. |
| Observer-style events | Payment and Notifications | React to committed payment outcomes. |
| Factory-style registry | Biller Integration | Select a registered provider adapter. |
| Repository | Accounts and other modules | Access stored data through a persistence boundary. |
| State machine | Payment Processing | Enforce allowed lifecycle transitions. |

The project brief asks for five patterns with before-and-after code, AI prompts and answers, and critiques. These implementation descriptions do not establish that all of that historical evidence exists; recover it from actual project records before making that claim.

## Strategy — Fees and Commissions

### Pattern information

- **Pattern name:** Strategy
- **Category:** Behavioral
- **Module:** Fees and Commissions
- **Implementation status:** Verified; focused strategy and fee integration tests passed, and the full Maven verification passed.

### Problem

PayLink calculates fees using fixed, percentage-with-minimum, tiered, or promotional rules. Keeping every algorithm in one service conditional makes each new algorithm change the service and makes the calculation logic harder to test independently.

### Solution

`FeeCalculationService` retrieves the effective fee rule and promotion, then selects exactly one injected `FeeCalculationStrategy`. Each strategy calculates one kind of fee and returns the existing `Money` result. The service remains responsible for rule lookup, promotion lookup, quote assembly, and the separate agent commission calculation.

### Implementation evidence

- **Strategy interface:** `FeeCalculationStrategy` — `src/main/java/com/paylink/fees/application/strategy/FeeCalculationStrategy.java`
- **Concrete strategies:**
  - `FixedFeeStrategy` — `src/main/java/com/paylink/fees/application/strategy/FixedFeeStrategy.java`
  - `PercentageFeeStrategy` — `src/main/java/com/paylink/fees/application/strategy/PercentageFeeStrategy.java`
  - `TieredFeeStrategy` — `src/main/java/com/paylink/fees/application/strategy/TieredFeeStrategy.java`
  - `PromotionalFeeStrategy` — `src/main/java/com/paylink/fees/application/strategy/PromotionalFeeStrategy.java`
- **Context/orchestration:** `FeeCalculationService` — `src/main/java/com/paylink/fees/application/FeeCalculationService.java`
- **Fee rule and promotion lookups:** `FeeRuleRepository` and `PromotionRepository` — `src/main/java/com/paylink/fees/infrastructure/`
- **Unit tests:** `FeeCalculationStrategyTests` — `src/test/java/com/paylink/fees/application/FeeCalculationStrategyTests.java`
- **Integration tests:** `FeePricingIntegrationTests` — `src/test/java/com/paylink/fees/application/FeePricingIntegrationTests.java`

### UML

```mermaid
classDiagram
    class FeeCalculationService {
        -List~FeeCalculationStrategy~ strategies
        +quote(UUID serviceId, Money billAmount) FeeQuote
        +agentCommission(Money actualFee) Money
        -selectStrategy(FeeRule rule, boolean promotionApplied) FeeCalculationStrategy
    }
    class FeeCalculationStrategy {
        <<interface>>
        +supports(FeeRule rule, boolean promotionApplied) boolean
        +calculate(FeeRule rule, Money billAmount) Money
    }
    class FixedFeeStrategy
    class PercentageFeeStrategy
    class TieredFeeStrategy
    class PromotionalFeeStrategy

    FeeCalculationService o--> FeeCalculationStrategy : injected strategies
    FeeCalculationStrategy <|.. FixedFeeStrategy
    FeeCalculationStrategy <|.. PercentageFeeStrategy
    FeeCalculationStrategy <|.. TieredFeeStrategy
    FeeCalculationStrategy <|.. PromotionalFeeStrategy
```

### Execution flow

1. `FeeCalculationService.quote` reads one active fee rule and looks up an active promotion in the same repeatable-read transaction.
2. The service asks its Spring-injected strategies which one supports the rule and promotion state. It requires exactly one match.
3. The selected strategy calculates the fee using `Money` and `BigDecimal`; percentage fees apply the minimum and round once using the existing `Money.rounded` rule.
4. The service adds the fee to the bill amount and returns the existing `FeeQuote`, including the fee-rule reference and promotion flag.
5. Agent commission remains a separate service operation and is calculated as 40% of the actual fee. A zero fee produces zero commission.

### Why this pattern was selected

- **Extensibility:** A new algorithm can be added as another Spring strategy without adding another calculation branch to `FeeCalculationService`.
- **Separation of concerns:** Each strategy owns one fee algorithm; the service owns effective configuration lookup and quote orchestration.
- **Testability:** Fee algorithms are unit-tested directly, while repository-backed tests verify selection together with effective dates and promotions.
- **Reduced conditional complexity:** The service no longer calculates each fee type in a `switch`; selection is centralized through strategy support predicates.

### Trade-offs

- The pattern adds an interface and several small classes for a limited current set of algorithms.
- Each new fee type must define its selection predicate and be registered as a Spring component; overlapping predicates are rejected at runtime because selection must have exactly one match.
- Strategy tests and the integration tests must be updated when fee-rule data or selection behavior changes. The service must continue to own shared behavior such as rule lookup and quote assembly rather than duplicating it inside strategies.

### Verification

- RED: `docker run --rm -v "F:\PayLink:/workspace" -v paylink-m2:/root/.m2 -w /workspace eclipse-temurin:25-jdk ./mvnw -B '-Dtest=FeeCalculationStrategyTests' test` failed at test compilation because the strategy package and classes did not exist.
- GREEN: `docker run --rm -v "F:\PayLink:/workspace" -v paylink-m2:/root/.m2 -w /workspace eclipse-temurin:25-jdk ./mvnw -B '-Dtest=FeeCalculationStrategyTests,FeePricingIntegrationTests' test` passed: 11 tests, zero failures/errors, and Checkstyle passed.
- REFACTOR: Reviewed the small strategy implementations and orchestration; no further production-code simplification improved clarity without adding abstraction. Re-ran the focused command above: 11 tests passed and Checkstyle passed.
- Final full verification: `docker run --rm -v "F:\PayLink:/workspace" -v paylink-m2:/root/.m2 -w /workspace eclipse-temurin:25-jdk ./mvnw -B clean verify` passed: 61 tests, zero failures/errors, and zero Checkstyle violations. This build includes the uncommitted T3.2 work on the current branch.


## Adapter — Biller Integration

### Pattern information

- **Pattern name:** Adapter
- **Category:** Structural
- **Module:** Biller Integration and cross-module contracts
- **Implementation status:** Implemented for ElectroCo, AquaCo, and TopUpNet; payment uses a separate bridge to their shared gateway interface.

### Problem

Billers expose different request formats, response formats, and protocols. Payment Processing needs common inquiry, submission, and status operations without handling each provider's wire format itself.

### Solution

Each provider implements `BillerGatewayAdapter` and translates the shared biller operations into provider-specific calls. `PaymentBillerGatewayAdapter` bridges the Payment-facing `BillerGatewayPort` to the registered biller gateways and converts their results to Payment's contract.

### Implementation evidence

- **Payment-facing port:** [`BillerGatewayPort`](../src/main/java/com/paylink/contracts/biller/BillerGatewayPort.java)
- **Payment bridge:** [`PaymentBillerGatewayAdapter`](../src/main/java/com/paylink/biller/integration/PaymentBillerGatewayAdapter.java)
- **Provider interface:** [`BillerGatewayAdapter`](../src/main/java/com/paylink/biller/integration/BillerGatewayAdapter.java)
- **Concrete adapters:** [`ElectroCoAdapter`](../src/main/java/com/paylink/biller/integration/ElectroCoAdapter.java), [`AquaCoAdapter`](../src/main/java/com/paylink/biller/integration/AquaCoAdapter.java), and [`TopUpNetAdapter`](../src/main/java/com/paylink/biller/integration/TopUpNetAdapter.java)
- **Tests:** [`BillerAdaptersHttpTest`](../src/test/java/com/paylink/biller/integration/BillerAdaptersHttpTest.java) and [`PaymentBillerBridgeTests`](../src/test/java/com/paylink/biller/integration/PaymentBillerBridgeTests.java)

### UML

```mermaid
classDiagram
    class BillerGatewayPort { <<interface>> }
    class BillerGatewayAdapter { <<interface>> }
    BillerGatewayPort <|.. PaymentBillerGatewayAdapter
    PaymentBillerGatewayAdapter --> BillerGatewayFactory
    BillerGatewayFactory --> BillerGatewayAdapter
    BillerGatewayAdapter <|.. ElectroCoAdapter
    BillerGatewayAdapter <|.. AquaCoAdapter
    BillerGatewayAdapter <|.. TopUpNetAdapter
```

### Execution flow

1. Payment sends an inquiry or submission through `BillerGatewayPort`.
2. The bridge obtains a provider gateway from `BillerGatewayFactory`.
3. The selected adapter formats the provider request and translates its response.
4. The bridge converts the result to the Payment-facing contract.

### Why this pattern was selected

- **Isolation:** Provider-specific formats stay in provider adapters.
- **Extensibility:** A new provider can implement the common gateway interface.
- **Testability:** HTTP tests exercise provider translation with local mock servers.

### Trade-offs

- Translation code and multiple interfaces add maintenance work.
- Each adapter must independently handle authentication, precision, and uncertain responses correctly.

### Verification

- `BillerAdaptersHttpTest` exercises provider HTTP translation and ElectroCo v2 signing and amount conversion.
- `PaymentBillerBridgeTests` exercises conversion and the Payment-to-provider handoff with test doubles.
- Exact test-first history and any AI prompt, answer, and critique for these adapters are not established here.

## Observer-style events — Payment Notifications

### Pattern information

- **Pattern name:** Observer-style event listener
- **Category:** Behavioral
- **Module:** Payment Processing and Notifications
- **Implementation status:** Implemented with Spring application events and transactional event listeners.

### Problem

Payment Processing needs to trigger customer notifications after a final outcome without making the wallet transaction depend on an SMS or push provider being available.

### Solution

`PaymentExecutionService` publishes a `PaymentOutcomeEvent`. `NotificationListener` listens after transaction commit, queues applicable notification work, and delivers it asynchronously. Notification records and recovery work are persisted separately.

### Implementation evidence

- **Publisher:** [`PaymentExecutionService`](../src/main/java/com/paylink/payment/application/PaymentExecutionService.java)
- **Event:** [`PaymentOutcomeEvent`](../src/main/java/com/paylink/contracts/payment/PaymentOutcomeEvent.java)
- **Listener:** [`NotificationListener`](../src/main/java/com/paylink/notification/application/NotificationListener.java)
- **Persistence boundary:** [`NotificationStore`](../src/main/java/com/paylink/notification/application/NotificationStore.java)
- **Tests:** [`NotificationListenerIntegrationTests`](../src/test/java/com/paylink/notification/application/NotificationListenerIntegrationTests.java) and [`PostgresFinancialHardCasesTests`](../src/test/java/com/paylink/payment/application/PostgresFinancialHardCasesTests.java)

### UML

```mermaid
classDiagram
    PaymentExecutionService --> ApplicationEventPublisher : publishes
    ApplicationEventPublisher --> PaymentOutcomeEvent
    ApplicationEventPublisher --> NotificationListener : dispatches after commit
    NotificationListener --> NotificationStore : creates and delivers work
```

### Execution flow

1. Payment settlement publishes an outcome event within its transaction.
2. After commit, the listener schedules notification work for Completed or Failed outcomes.
3. Notification records are created and channel delivery is attempted separately.
4. Failed delivery is retried according to the notification policy.

### Why this pattern was selected

- **Loose coupling:** Payment publishes an event instead of calling each notification provider.
- **Isolation:** A delivery failure does not roll back an already committed payment.
- **Extensibility:** Listeners can react to events without being called directly by the publisher.

### Trade-offs

- Event timing, duplicate handling, and recovery require explicit design and tests.
- Spring application events are in-process; this implementation is not a message broker.

### Verification

- `NotificationListenerIntegrationTests` covers committed outcomes, rollback behavior, retry, and duplicate delivery handling.
- `PostgresFinancialHardCasesTests` exercises payment completion with an SMS outage and persisted retries.
- The original test-first sequence and AI refactoring evidence are not established here.

## Factory-style Registry — Biller Selection

### Pattern information

- **Pattern name:** Factory-style registry
- **Category:** Creational selection approach
- **Module:** Biller Integration
- **Implementation status:** Implemented as a Spring-injected registry of already-created adapter instances.

### Problem

The payment bridge needs the correct provider gateway for a biller code without hard-coding every provider in its execution logic.

### Solution

`BillerGatewayFactory` builds a map of biller codes to injected `BillerGatewayAdapter` instances and returns the matching gateway. It selects existing objects rather than creating a new object for each request; it is not the classic GoF Factory Method pattern.

### Implementation evidence

- **Registry:** [`BillerGatewayFactory`](../src/main/java/com/paylink/biller/integration/BillerGatewayFactory.java)
- **Gateway interface:** [`BillerGatewayAdapter`](../src/main/java/com/paylink/biller/integration/BillerGatewayAdapter.java)
- **Consumer:** [`PaymentBillerGatewayAdapter`](../src/main/java/com/paylink/biller/integration/PaymentBillerGatewayAdapter.java)
- **Extension test:** [`PostgresFinancialHardCasesTests`](../src/test/java/com/paylink/payment/application/PostgresFinancialHardCasesTests.java)

### UML

```mermaid
classDiagram
    PaymentBillerGatewayAdapter --> BillerGatewayFactory : requests gateway
    BillerGatewayFactory --> BillerGatewayAdapter : selects by code
    BillerGatewayAdapter <|.. ElectroCoAdapter
    BillerGatewayAdapter <|.. AquaCoAdapter
    BillerGatewayAdapter <|.. TopUpNetAdapter
```

### Execution flow

1. Spring supplies the available gateway adapters to the registry.
2. The registry maps each declared biller code to its adapter.
3. The bridge asks the registry for the gateway corresponding to a payment's biller.
4. An unknown code is rejected rather than sent to the wrong provider.

### Why this pattern was selected

- **Centralized selection:** Provider lookup lives in one place.
- **Extensibility:** A registered adapter can supply its own biller codes.
- **Separation:** Payment orchestration does not contain a provider-selection switch.

### Trade-offs

- Duplicate provider codes cause registry construction to fail.
- Adding an adapter still requires configuration and provider-specific validation.

### Verification

- `PostgresFinancialHardCasesTests` registers a test-only additional adapter and completes a payment through the existing payment and wallet flow.
- `PaymentBillerBridgeTests` covers bridge behavior using a mocked factory; it is not a direct test of registry selection.
- The original test-first sequence and AI refactoring evidence are not established here.

## Repository — Account Persistence

### Pattern information

- **Pattern name:** Repository
- **Category:** Persistence and architectural pattern
- **Module:** Accounts; similar boundaries exist in Ledger, Fees, and Notifications
- **Implementation status:** Implemented through an Accounts store interface and a Spring Data repository.

### Problem

Account application services need to retrieve and save accounts without owning SQL, JPA entities, or database query details.

### Solution

`AccountRegistrationService` depends on `UserAccountStore`. `JpaUserAccountStore` implements that boundary by using `UserAccountRepository` and translating between persisted entities and domain accounts.

### Implementation evidence

- **Application service:** [`AccountRegistrationService`](../src/main/java/com/paylink/account/application/AccountRegistrationService.java)
- **Application boundary:** [`UserAccountStore`](../src/main/java/com/paylink/account/application/UserAccountStore.java)
- **Persistence adapter:** [`JpaUserAccountStore`](../src/main/java/com/paylink/account/infrastructure/JpaUserAccountStore.java)
- **Spring Data repository:** [`UserAccountRepository`](../src/main/java/com/paylink/account/infrastructure/UserAccountRepository.java)
- **Tests:** [`UserAccountPersistenceTests`](../src/test/java/com/paylink/account/infrastructure/UserAccountPersistenceTests.java) and [`AccountRegistrationTransactionIntegrationTests`](../src/test/java/com/paylink/account/application/AccountRegistrationTransactionIntegrationTests.java)

### UML

```mermaid
classDiagram
    class UserAccountStore { <<interface>> }
    AccountRegistrationService --> UserAccountStore
    UserAccountStore <|.. JpaUserAccountStore
    JpaUserAccountStore --> UserAccountRepository
    UserAccountRepository --> UserAccountEntity
    JpaUserAccountStore --> UserAccount : maps domain data
```

### Execution flow

1. An account service requests an account lookup or save through `UserAccountStore`.
2. The JPA store delegates persistence operations to `UserAccountRepository`.
3. The store converts between `UserAccountEntity` and the domain `UserAccount`.
4. Transaction and locking rules are applied by the surrounding application and persistence code.

### Why this pattern was selected

- **Separation:** Account application code does not manipulate JPA entities directly.
- **Testability:** Application logic can be tested against the store boundary.
- **Encapsulation:** Queries and locking details live in the persistence layer.

### Trade-offs

- The boundary and entity mapping add code and need coordinated maintenance.
- A repository interface alone does not guarantee transaction isolation or concurrency safety.

### Verification

- `UserAccountPersistenceTests` covers account storage and retrieval.
- `AccountRegistrationTransactionIntegrationTests` exercises registration and transactional behavior.
- The original test-first sequence and AI refactoring evidence are not established here.

## State Machine — Payment Lifecycle

### Pattern information

- **Pattern name:** Payment lifecycle state machine
- **Category:** Behavioral modeling approach
- **Module:** Payment Processing
- **Implementation status:** Implemented as an explicit transition map, not separate GoF State objects.

### Problem

Payments must follow approved transitions. In particular, an Unknown payment must retain its hold until definitive evidence arrives, while a failed payment must be released before it becomes Refunded.

### Solution

`PaymentStateMachine` defines allowed next statuses in a map and rejects invalid transitions. `Payment` applies the check when recording its status history, and the execution store validates transitions during processing.

### Implementation evidence

- **Transition rules:** [`PaymentStateMachine`](../src/main/java/com/paylink/payment/domain/PaymentStateMachine.java)
- **Domain aggregate:** [`Payment`](../src/main/java/com/paylink/payment/domain/Payment.java)
- **Execution persistence:** [`PaymentExecutionStore`](../src/main/java/com/paylink/payment/infrastructure/PaymentExecutionStore.java)
- **Tests:** [`PaymentStateMachineTests`](../src/test/java/com/paylink/payment/domain/PaymentStateMachineTests.java) and [`PaymentExecutionTests`](../src/test/java/com/paylink/payment/application/PaymentExecutionTests.java)

### UML

```mermaid
stateDiagram-v2
    INITIATED --> FUNDS_HELD
    INITIATED --> REJECTED
    FUNDS_HELD --> SENT_TO_BILLER
    SENT_TO_BILLER --> COMPLETED
    SENT_TO_BILLER --> FAILED
    SENT_TO_BILLER --> UNKNOWN
    UNKNOWN --> COMPLETED
    UNKNOWN --> FAILED
    FAILED --> REFUNDED
```

### Execution flow

1. A new payment starts in `INITIATED`.
2. The requested transition is checked against the transition map.
3. A valid transition updates the state and records history; an invalid transition is rejected.
4. Execution coordinates wallet and provider effects around the checked transitions.

### Why this pattern was selected

- **Correctness:** Lifecycle rules are explicit and invalid changes are rejected.
- **Auditability:** State changes can be recorded and inspected in order.
- **Clarity:** Terminal and uncertain outcomes are represented distinctly.

### Trade-offs

- The transition map must be updated and tested when the lifecycle changes.
- The map validates state changes; transactions and wallet rules must still enforce financial safety.

### Verification

- `PaymentStateMachineTests` checks valid and invalid transitions.
- `PaymentExecutionTests` exercises uncertain outcomes and recovery behavior.
- The original test-first sequence and AI refactoring evidence are not established here.
