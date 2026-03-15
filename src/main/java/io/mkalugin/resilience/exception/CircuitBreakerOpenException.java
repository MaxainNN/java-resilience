package io.mkalugin.resilience.exception;

/**
 * Исключение, выбрасываемое когда Circuit Breaker находится в состоянии OPEN
 * и не может пропустить запрос.
 */
public class CircuitBreakerOpenException extends RuntimeException {

    public CircuitBreakerOpenException(String circuitBreakerName) {
        super("Circuit breaker '" + circuitBreakerName + "' is OPEN");
    }
}
