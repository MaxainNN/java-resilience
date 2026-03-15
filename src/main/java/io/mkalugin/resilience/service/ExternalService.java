package io.mkalugin.resilience.service;

import java.io.IOException;

/**
 * Пример интерфейса внешнего сервиса.
 */
public interface ExternalService {

    /**
     * Получает данные от внешнего API.
     */
    String fetchData(String endpoint) throws IOException;

    /**
     * Отправляет данные во внешний сервис.
     */
    boolean sendData(String endpoint, String payload);

    /**
     * Выполняет критическую операцию с высокой надёжностью.
     */
    String criticalOperation(String param) throws IOException;
}
