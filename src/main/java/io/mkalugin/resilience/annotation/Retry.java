package io.mkalugin.resilience.annotation;

import io.mkalugin.resilience.enums.BackoffStrategy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Аннотация для автоматического повтора выполнения метода при возникновении исключений.
 * 
 * <p>Пример использования:</p>
 * <pre>{@code
 * @Retry(maxAttempts = 3, delayMs = 1000, backoff = BackoffStrategy.EXPONENTIAL)
 * public String fetchData(String url) {
 *     // код, который может выбросить исключение
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Retry {
    
    /**
     * Максимальное количество попыток выполнения (включая первую).
     * По умолчанию: 3
     */
    int maxAttempts() default 3;
    
    /**
     * Базовая задержка между попытками в миллисекундах.
     * По умолчанию: 1000 мс
     */
    long delayMs() default 1000;
    
    /**
     * Типы исключений, при которых следует повторить попытку.
     * По умолчанию: все Exception
     */
    Class<? extends Throwable>[] retryOn() default {Exception.class};
    
    /**
     * Типы исключений, при которых НЕ следует повторять попытку.
     * Имеет приоритет над retryOn.
     */
    Class<? extends Throwable>[] noRetryOn() default {};
    
    /**
     * Стратегия увеличения задержки между попытками.
     * По умолчанию: FIXED (фиксированная задержка)
     */
    BackoffStrategy backoff() default BackoffStrategy.FIXED;
    
    /**
     * Множитель для экспоненциальной стратегии.
     * По умолчанию: 2.0
     */
    double multiplier() default 2.0;
    
    /**
     * Максимальная задержка в миллисекундах (для экспоненциальной стратегии).
     * По умолчанию: 30000 мс (30 секунд)
     */
    long maxDelayMs() default 30000;
    
    /**
     * Имя fallback метода, который будет вызван после исчерпания попыток.
     * Метод должен иметь такую же сигнатуру + Throwable как последний параметр.
     */
    String fallbackMethod() default "";
}
