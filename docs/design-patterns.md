# PayLink design patterns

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
