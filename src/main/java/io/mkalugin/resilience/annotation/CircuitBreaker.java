package io.mkalugin.resilience.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Аннотация для реализации паттерна Circuit Breaker.
 * 
 * <p>Circuit Breaker имеет три состояния:</p>
 * <ul>
 *   <li><b>CLOSED</b> - нормальная работа, запросы проходят</li>
 *   <li><b>OPEN</b> - цепь разомкнута, запросы отклоняются немедленно</li>
 *   <li><b>HALF_OPEN</b> - тестовый режим, пропускается ограниченное число запросов</li>
 * </ul>
 * 
 * <p>Пример использования:</p>
 * <pre>{@code
 * @CircuitBreaker(
 *     name = "externalService",
 *     failureThreshold = 5,
 *     successThreshold = 3,
 *     openDurationMs = 30000,
 *     fallbackMethod = "getDefaultValue"
 * )
 * public String callExternalService() {
 *     // вызов внешнего сервиса
 * }
 * 
 * public String getDefaultValue(Throwable ex) {
 *     return "default";
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface CircuitBreaker {
    
    /**
     * Уникальное имя circuit breaker'а.
     * Методы с одинаковым именем разделяют состояние.
     */
    String name() default "";
    
    /**
     * Количество последовательных неудач для размыкания цепи (переход в OPEN).
     * По умолчанию: 5
     */
    int failureThreshold() default 5;
    
    /**
     * Количество успешных вызовов в HALF_OPEN для замыкания цепи (переход в CLOSED).
     * По умолчанию: 3
     */
    int successThreshold() default 3;
    
    /**
     * Время в миллисекундах, которое цепь остаётся разомкнутой (OPEN).
     * После этого времени происходит переход в HALF_OPEN.
     * По умолчанию: 30000 мс (30 секунд)
     */
    long openDurationMs() default 30000;
    
    /**
     * Количество пробных запросов в состоянии HALF_OPEN.
     * По умолчанию: 3
     */
    int halfOpenRequests() default 3;
    
    /**
     * Типы исключений, которые считаются сбоями.
     * По умолчанию: все Exception
     */
    Class<? extends Throwable>[] failOn() default {Exception.class};
    
    /**
     * Типы исключений, которые НЕ считаются сбоями.
     * Имеет приоритет над failOn.
     */
    Class<? extends Throwable>[] ignoreExceptions() default {};
    
    /**
     * Имя fallback метода, который вызывается при OPEN состоянии или при ошибке.
     * Метод должен иметь такую же сигнатуру + Throwable как последний параметр.
     */
    String fallbackMethod() default "";
    
    /**
     * Использовать скользящее окно вместо счётчика последовательных ошибок.
     * По умолчанию: false
     */
    boolean useSlidingWindow() default false;
    
    /**
     * Размер скользящего окна (количество последних вызовов для анализа).
     * По умолчанию: 10
     */
    int slidingWindowSize() default 10;
    
    /**
     * Процент ошибок в скользящем окне для размыкания цепи.
     * По умолчанию: 50%
     */
    int failureRateThreshold() default 50;
}
