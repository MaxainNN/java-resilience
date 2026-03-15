package io.mkalugin.resilience.service;

import io.mkalugin.resilience.enums.BackoffStrategy;
import io.mkalugin.resilience.annotation.CircuitBreaker;
import io.mkalugin.resilience.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Пример реализации сервиса с использованием @Retry и @CircuitBreaker.
 */
public class ExternalServiceImpl implements ExternalService {
    
    private static final Logger log = LoggerFactory.getLogger(ExternalServiceImpl.class);
    
    // Счётчик для демонстрации сбоев
    private final AtomicInteger callCounter = new AtomicInteger(0);
    private final AtomicInteger failUntil;
    
    public ExternalServiceImpl(int failUntilCall) {
        this.failUntil = new AtomicInteger(failUntilCall);
    }
    
    /**
     * Метод с @Retry - автоматический повтор при сетевых ошибках.
     * 
     * Конфигурация:
     * - До 4 попыток
     * - Экспоненциальная задержка с джиттером (500ms -> 1s -> 2s...)
     * - Повтор только при IOException и наследниках
     * - Fallback при исчерпании попыток
     */
    @Override
    @Retry(
        maxAttempts = 4,
        delayMs = 500,
        backoff = BackoffStrategy.EXPONENTIAL_WITH_JITTER,
        multiplier = 2.0,
        maxDelayMs = 5000,
        retryOn = {IOException.class},
        noRetryOn = {IllegalArgumentException.class},
        fallbackMethod = "fetchDataFallback"
    )
    public String fetchData(String endpoint) throws IOException {
        log.info("Attempting to fetch data from: {}", endpoint);
        
        int callNum = callCounter.incrementAndGet();
        
        // Симуляция сбоев для первых N вызовов
        if (callNum <= failUntil.get()) {
            log.warn("Simulating network failure (call #{})", callNum);
            throw new ConnectException("Connection refused");
        }
        
        return "Data from " + endpoint + " (call #" + callNum + ")";
    }
    
    /**
     * Метод с @CircuitBreaker - защита от каскадных сбоев.
     * 
     * Конфигурация:
     * - Открывается после 3 последовательных сбоев
     * - Закрывается после 2 успешных вызовов в HALF_OPEN
     * - Остаётся открытым 10 секунд
     */
    @Override
    @CircuitBreaker(
        name = "external-send-service",
        failureThreshold = 3,
        successThreshold = 2,
        openDurationMs = 10000,
        halfOpenRequests = 3,
        failOn = {RuntimeException.class},
        ignoreExceptions = {IllegalArgumentException.class},
        fallbackMethod = "sendDataFallback"
    )
    public boolean sendData(String endpoint, String payload) {
        log.info("Sending data to: {} with payload length: {}", endpoint, payload.length());
        
        // Валидация (не считается сбоем благодаря ignoreExceptions)
        if (payload == null || payload.isEmpty()) {
            throw new IllegalArgumentException("Payload cannot be empty");
        }
        
        int callNum = callCounter.incrementAndGet();
        
        // Симуляция сбоев
        if (callNum <= failUntil.get()) {
            log.warn("Simulating service failure (call #{})", callNum);
            throw new RuntimeException("Service unavailable");
        }
        
        return true;
    }
    
    /**
     * Комбинация @Retry + @CircuitBreaker.
     * 
     * Порядок выполнения:
     * 1. CircuitBreaker проверяет состояние
     * 2. Если CLOSED/HALF_OPEN - выполняется Retry
     * 3. Retry делает несколько попыток
     * 4. Результат (успех/неудача) регистрируется в CircuitBreaker
     */
    @Override
    @Retry(
        maxAttempts = 3,
        delayMs = 200,
        backoff = BackoffStrategy.EXPONENTIAL,
        retryOn = {IOException.class}
    )
    @CircuitBreaker(
        name = "critical-operation",
        failureThreshold = 2,
        openDurationMs = 5000,
        useSlidingWindow = true,
        slidingWindowSize = 10,
        failureRateThreshold = 50
    )
    public String criticalOperation(String param) throws IOException {
        log.info("Executing critical operation with param: {}", param);

        int callNum = callCounter.incrementAndGet();

        if (callNum <= failUntil.get()) {
            throw new SocketTimeoutException("Read timed out");
        }

        return "Critical result for: " + param;
    }
    
    // Fallback методы

    public String fetchDataFallback(String endpoint, Throwable ex) {
        log.warn("fetchData fallback triggered for {}: {}", endpoint, ex.getMessage());
        return "cached-data-for-" + endpoint;
    }

    public boolean sendDataFallback(String endpoint, String payload, Throwable ex) {
        log.warn("sendData fallback triggered for {}: {}", endpoint, ex.getMessage());
        return false;
    }

    // Методы для управления демонстрацией
    
    public void setFailUntil(int failUntil) {
        this.failUntil.set(failUntil);
    }
    
    public void resetCallCounter() {
        callCounter.set(0);
    }
    
    public int getCallCount() {
        return callCounter.get();
    }
}
