# PayLink design patterns

## Deliverable 3: pattern review and folder map

The review below was performed by Codex (GPT-6) on 2026-12-18 against the code
on `codex/deliverables`. The prompts and proposed answers below were drafted by
the same assistant during this review; they are illustrative review exercises,
not recorded prior prompt exchanges or evidence of historical refactoring. The “before” snippets
are the actual code examined during that review. Each proposed change was rejected
for the stated reason; later work can evolve the linked implementations. The
short snippets are excerpts; follow the links for complete final code.

| Pattern | Production folders | Relevant tests |
| --- | --- | --- |
| Strategy | `src/main/java/com/paylink/fees/application/strategy/`, `fees/application/` | `src/test/java/com/paylink/fees/application/` |
| Adapter | `src/main/java/com/paylink/biller/integration/`, `contracts/biller/` | `src/test/java/com/paylink/biller/integration/` |
| Factory-style registry | `src/main/java/com/paylink/biller/integration/` | `src/test/java/com/paylink/biller/integration/` |
| Observer-style events | `src/main/java/com/paylink/notification/application/`, `payment/application/`, `contracts/payment/` | `src/test/java/com/paylink/notification/application/` |
| Repository | `src/main/java/com/paylink/account/application/`, `account/infrastructure/` | `src/test/java/com/paylink/account/infrastructure/` |
| State | `src/main/java/com/paylink/payment/domain/`, `contracts/payment/` | `src/test/java/com/paylink/payment/domain/` |

### 1. Strategy: selecting a fee algorithm

**Problem.** Different effective fee rules require different calculations; the
quote service needs to select exactly one applicable algorithm.

**Before.** From [`FeeCalculationService`](../src/main/java/com/paylink/fees/application/FeeCalculationService.java):

```java
List<FeeCalculationStrategy> matches = strategies.stream()
        .filter(strategy -> strategy.supports(rule, promotionApplied))
        .toList();
if (matches.size() != 1) {
    throw new IllegalStateException("Expected exactly one fee calculation strategy, found "
            + matches.size());
}
return matches.get(0);
```

**AI refactoring prompt.** “Simplify selection of a matching fee strategy; show a
small code change and explain its impact.”

**AI answer.** Use `strategies.stream().filter(s -> s.supports(rule,
promotionApplied)).findFirst().orElseThrow()` to avoid creating a list.

**Critique and decision.** Rejected: `findFirst()` silently accepts overlapping
strategies, removing the existing exactly-one invariant. A small allocation is
preferable to an ambiguous pricing decision. Final code is the unchanged excerpt
above and the complete linked service; concrete implementations are in
[`strategy/`](../src/main/java/com/paylink/fees/application/strategy/).

### 2. Adapter: translating the biller contract

**Problem.** Payment uses shared contracts and money values while biller gateways
use provider-facing request and response types.

**Before.** From [`PaymentBillerGatewayAdapter`](../src/main/java/com/paylink/biller/integration/PaymentBillerGatewayAdapter.java):

```java
var result = gateways.forBiller(request.billerCode()).inquire(
        new com.paylink.biller.integration.InquiryRequest(request.billerCode(),
                request.serviceCode(), request.customerInputs()));
if (result.billerReference() == null || result.billerReference().isBlank()) {
    throw new IllegalStateException("Biller inquiry returned no reference");
}
return new InquiryResult(Money.of(result.billAmount()), result.billerReference());
```

**AI refactoring prompt.** “Reduce mapping code between the payment and biller
types; suggest a concrete refactoring.”

**AI answer.** Return the provider gateway's `InquiryResult` directly from the
payment port and remove the explicit `Money.of` conversion.

**Critique and decision.** Rejected: the return types belong to different
contracts; exposing provider types couples payment to integration details and
would remove the money conversion and reference validation. Final code remains
the excerpt and complete linked adapter. The adapter's JDBC dependency is a
separate coupling concern and is not solved by the proposed change.

### 3. Factory-style registry: selecting billers

**Problem.** A new biller should be registered without changing payment
orchestration, while invalid or duplicate biller codes must fail visibly.

**Before.** From [`BillerGatewayFactory`](../src/main/java/com/paylink/biller/integration/BillerGatewayFactory.java):

```java
this.adapters = adapters.stream()
        .flatMap(adapter -> adapter.billerCodes().stream()
                .map(code -> Map.entry(normalize(code), adapter)))
        .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
```

**AI refactoring prompt.** “Make duplicate biller registration tolerant so the
application can start even when two adapters claim the same code.”

**AI answer.** Add a merge function `(first, second) -> first` to the map
collector and keep the first registered adapter.

**Critique and decision.** Rejected: registration order would decide which
provider receives payments, hiding configuration mistakes. The current collector
fails on duplicate normalized codes. Final code remains the linked factory. It
selects existing injected instances, so it is a registry rather than a classic
object-creation factory.

### 4. Observer-style events: notification after payment

**Problem.** Payment completion should trigger notifications without tying the
settlement transaction to external message delivery.

**Before.** From [`NotificationListener`](../src/main/java/com/paylink/notification/application/NotificationListener.java):

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
public void onOutcome(PaymentOutcomeEvent event) {
    if (event.status() == PaymentStatus.COMPLETED || event.status() == PaymentStatus.FAILED) {
        executor.execute(() -> dispatch(event));
    }
}
```

**AI refactoring prompt.** “Reduce event-handling complexity by notifying as
soon as a payment outcome event is published.”

**AI answer.** Replace `@TransactionalEventListener(phase = AFTER_COMMIT, ...)`
with `@EventListener` and call `dispatch(event)` synchronously.

**Critique and decision.** Rejected: this could send a notification for a
transaction that subsequently rolls back and would put delivery work on the
publisher's path. The existing fallback deliberately assumes events published
outside a transaction already describe committed outcomes; callers must honor
that contract. The linked listener now guards this path when the durable event bus
added in deliverable 4 is enabled. Generic notification events still use this
in-process listener.

### 5. Repository: account persistence boundary

**Problem.** Account services need domain accounts without managing JPA entities
or losing the explicit locked-read operation.

**Before.** From [`JpaUserAccountStore`](../src/main/java/com/paylink/account/infrastructure/JpaUserAccountStore.java):

```java
@Override
public Optional<UserAccount> findForUpdate(java.util.UUID accountId) {
    return repository.findForUpdate(accountId).map(UserAccountEntity::toDomain);
}
```

**AI refactoring prompt.** “Eliminate the apparent duplication between
`findById` and `findForUpdate` in the account repository adapter.”

**AI answer.** Implement `findForUpdate` by calling `findById(accountId)` and
remove the separate repository query.

**Critique and decision.** Rejected: the operations have different locking
semantics. Reusing the ordinary read could allow concurrent changes that the
locked query is intended to serialize. Final code remains the linked adapter and
[`UserAccountRepository`](../src/main/java/com/paylink/account/infrastructure/UserAccountRepository.java).

### 6. State: payment lifecycle

**Problem.** The legal next action depends on a payment's current state. Invalid
transitions must fail before the payment or its history is changed.

**Before.** The earlier [`PaymentStateMachine`](../src/main/java/com/paylink/payment/domain/PaymentStateMachine.java)
used a central transition table (the original is preserved in Git before this
State-pattern change):

```java
private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS = allowedTransitions();

public static void requireAllowed(PaymentStatus from, PaymentStatus to) {
    if (!ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
        throw new InvalidPaymentTransitionException(from, to);
    }
}
```

**AI refactoring prompt.** “Encapsulate payment transition behavior using State
objects, preserving all legal and illegal transitions and the existing public
`PaymentStateMachine` API.”

**AI answer.** Introduce immutable state implementations with `transitionTo`
and `isTerminal`; resolve each existing `PaymentStatus` to a shared state object,
and make `Payment` delegate its transition to the current state.

**Critique and decision.** The proposed design adds classes and indirection for
a small, stable lifecycle, and a careless rewrite can change terminal states or
allow a refund directly from UNKNOWN. Preserve the original transition tests and
public API, use immutable shared instances, and run the state and payment tests.
The implementation was already recorded in local commit `c5d2bd1` and was brought
onto this branch; the prompt and answer above are a new illustrative review,
not a claim that the original commit was generated from that prompt.

**Final code.** [`PaymentLifecycleState`](../src/main/java/com/paylink/payment/domain/PaymentLifecycleState.java),
[`PaymentLifecycleStates`](../src/main/java/com/paylink/payment/domain/PaymentLifecycleStates.java),
[`PaymentStateMachine`](../src/main/java/com/paylink/payment/domain/PaymentStateMachine.java)
and [`Payment`](../src/main/java/com/paylink/payment/domain/Payment.java). For example,
the UNKNOWN state explicitly permits only completed or failed outcomes:

```java
if (next == PaymentStatus.COMPLETED || next == PaymentStatus.FAILED) {
    return PaymentStateMachine.stateFor(next);
}
return reject(next);
```

The sections below retain the earlier implementation catalogue and verification
notes; the review above records the newly requested prompt, answer and critique.

This document records design patterns verified in the repository. Each section is limited to implementations that exist and have been tested.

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
