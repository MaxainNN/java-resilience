package io.mkalugin.resilience.service;

/**
 * Тестовый интерфейс сервиса для проверки CircuitBreaker функциональности.
 */
public interface CircuitBreakerTestService {

    String protectedMethod(String param);

    String methodWithFallback(String param);

    String fastTimeoutMethod(String param);

    String methodIgnoringIllegalArg(String param);
}