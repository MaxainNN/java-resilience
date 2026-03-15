package io.mkalugin.resilience.core;

import io.mkalugin.resilience.annotation.Retry;
import io.mkalugin.resilience.exception.RetryExhaustedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Выполняет логику повторных попыток согласно конфигурации @Retry.
 */
public class RetryExecutor {
    
    private static final Logger log = LoggerFactory.getLogger(RetryExecutor.class);
    
    private final Retry config;
    private final String methodName;
    
    public RetryExecutor(Retry config, String methodName) {
        this.config = config;
        this.methodName = methodName;
    }
    
    /**
     * Выполняет операцию с повторными попытками.
     * 
     * @param operation операция для выполнения
     * @param fallbackInvoker функция для вызова fallback (может быть null)
     * @param <T> тип возвращаемого значения
     * @return результат операции или fallback
     */
    public <T> T execute(
            ThrowingSupplier<T> operation,
            FallbackInvoker<T> fallbackInvoker
    ) throws Throwable {
        
        Throwable lastException = null;
        
        for (int attempt = 1; attempt <= config.maxAttempts(); attempt++) {
            try {
                log.debug("Executing {} - attempt {}/{}", methodName, attempt, config.maxAttempts());
                return operation.get();
                
            } catch (Throwable ex) {
                lastException = ex;
                
                if (!shouldRetry(ex)) {
                    log.debug("Exception {} is not retryable, throwing immediately", 
                             ex.getClass().getSimpleName());
                    throw ex;
                }
                
                if (attempt < config.maxAttempts()) {
                    long delay = calculateDelay(attempt);
                    log.warn("Attempt {}/{} failed for {}: {}. Retrying in {} ms...",
                            attempt, config.maxAttempts(), methodName, 
                            ex.getMessage(), delay);
                    
                    sleep(delay);
                } else {
                    log.error("All {} attempts exhausted for {}", config.maxAttempts(), methodName);
                }
            }
        }
        
        // Все попытки исчерпаны
        if (fallbackInvoker != null) {
            log.info("Invoking fallback method for {}", methodName);
            return fallbackInvoker.invoke(lastException);
        }
        
        throw new RetryExhaustedException(config.maxAttempts(), lastException);
    }
    
    /**
     * Проверяет, следует ли повторить попытку для данного исключения.
     */
    private boolean shouldRetry(Throwable ex) {
        Class<? extends Throwable> exClass = ex.getClass();
        
        // Проверяем noRetryOn (приоритет)
        for (Class<? extends Throwable> noRetry : config.noRetryOn()) {
            if (noRetry.isAssignableFrom(exClass)) {
                return false;
            }
        }
        
        // Проверяем retryOn
        for (Class<? extends Throwable> retryOn : config.retryOn()) {
            if (retryOn.isAssignableFrom(exClass)) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Вычисляет задержку перед следующей попыткой.
     */
    private long calculateDelay(int attempt) {
        long baseDelay = config.delayMs();
        long delay;
        
        switch (config.backoff()) {
            case FIXED:
                delay = baseDelay;
                break;
                
            case LINEAR:
                delay = baseDelay * attempt;
                break;
                
            case EXPONENTIAL:
                delay = (long) (baseDelay * Math.pow(config.multiplier(), attempt - 1));
                break;
                
            case EXPONENTIAL_WITH_JITTER:
                long exponentialDelay = (long) (baseDelay * Math.pow(config.multiplier(), attempt - 1));
                // Добавляем джиттер: от 0 до 50% от задержки
                long jitter = ThreadLocalRandom.current().nextLong(0, exponentialDelay / 2 + 1);
                delay = exponentialDelay + jitter;
                break;
                
            default:
                delay = baseDelay;
        }
        
        // Ограничиваем максимальной задержкой
        return Math.min(delay, config.maxDelayMs());
    }
    
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Retry interrupted", e);
        }
    }
    
    /**
     * Функциональный интерфейс для операции, которая может выбросить исключение.
     */
    @FunctionalInterface
    public interface ThrowingSupplier<T> {
        T get() throws Throwable;
    }
    
    /**
     * Функциональный интерфейс для вызова fallback метода.
     */
    @FunctionalInterface
    public interface FallbackInvoker<T> {
        T invoke(Throwable lastException) throws Throwable;
    }
}
