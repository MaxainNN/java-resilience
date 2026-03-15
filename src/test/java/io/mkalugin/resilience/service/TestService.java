package io.mkalugin.resilience.service;

/**
 * Тестовый интерфейс сервиса для проверки Retry функциональности.
 */
public interface TestService {

    String reliableMethod(String param);

    String methodWithFallback(String param);
}
