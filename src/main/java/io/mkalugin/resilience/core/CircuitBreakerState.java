package io.mkalugin.resilience.core;

import io.mkalugin.resilience.annotation.CircuitBreaker;
import io.mkalugin.resilience.enums.CircuitState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Хранит и управляет состоянием отдельного Circuit Breaker.
 * Thread-safe реализация с использованием атомарных операций.
 */
public class CircuitBreakerState {
    
    private static final Logger log = LoggerFactory.getLogger(CircuitBreakerState.class);
    
    private final String name;
    private final CircuitBreaker config;
    
    // Текущее состояние
    private final AtomicReference<CircuitState> state = new AtomicReference<>(CircuitState.CLOSED);
    
    // Счётчик последовательных ошибок
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    
    // Счётчики для HALF_OPEN состояния
    private final AtomicInteger halfOpenRequests = new AtomicInteger(0);
    private final AtomicInteger halfOpenSuccesses = new AtomicInteger(0);
    
    // Время перехода в OPEN состояние
    private final AtomicLong openedAt = new AtomicLong(0);
    
    // Скользящее окно результатов (true = успех, false = неудача)
    private final ConcurrentLinkedDeque<Boolean> slidingWindow = new ConcurrentLinkedDeque<>();
    
    // Метрики
    private final AtomicLong totalCalls = new AtomicLong(0);
    private final AtomicLong totalFailures = new AtomicLong(0);
    private final AtomicLong totalRejections = new AtomicLong(0);
    
    public CircuitBreakerState(String name, CircuitBreaker config) {
        this.name = name;
        this.config = config;
    }
    
    /**
     * Проверяет, можно ли выполнить запрос.
     * @return true если запрос разрешён
     */
    public boolean allowRequest() {
        CircuitState currentState = state.get();
        
        switch (currentState) {
            case CLOSED:
                return true;
                
            case OPEN:
                // Проверяем, не пора ли перейти в HALF_OPEN
                if (shouldTransitionToHalfOpen()) {
                    if (state.compareAndSet(CircuitState.OPEN, CircuitState.HALF_OPEN)) {
                        log.info("Circuit breaker '{}' transitioned from OPEN to HALF_OPEN", name);
                        resetHalfOpenCounters();
                    }
                    return allowHalfOpenRequest();
                }
                totalRejections.incrementAndGet();
                return false;
                
            case HALF_OPEN:
                return allowHalfOpenRequest();
                
            default:
                return false;
        }
    }
    
    /**
     * Регистрирует успешный вызов.
     */
    public void recordSuccess() {
        totalCalls.incrementAndGet();
        CircuitState currentState = state.get();
        
        switch (currentState) {
            case CLOSED:
                consecutiveFailures.set(0);
                if (config.useSlidingWindow()) {
                    addToSlidingWindow(true);
                }
                break;
                
            case HALF_OPEN:
                int successes = halfOpenSuccesses.incrementAndGet();
                log.debug("Circuit breaker '{}' HALF_OPEN success: {}/{}", 
                         name, successes, config.successThreshold());
                
                if (successes >= config.successThreshold()) {
                    if (state.compareAndSet(CircuitState.HALF_OPEN, CircuitState.CLOSED)) {
                        log.info("Circuit breaker '{}' transitioned from HALF_OPEN to CLOSED", name);
                        resetCounters();
                    }
                }
                break;
                
            case OPEN:
                // Не должно происходить, но на всякий случай
                break;
        }
    }
    
    /**
     * Регистрирует неудачный вызов.
     */
    public void recordFailure() {
        totalCalls.incrementAndGet();
        totalFailures.incrementAndGet();
        CircuitState currentState = state.get();
        
        switch (currentState) {
            case CLOSED:
                if (config.useSlidingWindow()) {
                    addToSlidingWindow(false);
                    checkSlidingWindowThreshold();
                } else {
                    int failures = consecutiveFailures.incrementAndGet();
                    log.debug("Circuit breaker '{}' consecutive failures: {}/{}", 
                             name, failures, config.failureThreshold());
                    
                    if (failures >= config.failureThreshold()) {
                        tripCircuit();
                    }
                }
                break;
                
            case HALF_OPEN:
                // Одна неудача в HALF_OPEN возвращает в OPEN
                if (state.compareAndSet(CircuitState.HALF_OPEN, CircuitState.OPEN)) {
                    log.info("Circuit breaker '{}' transitioned from HALF_OPEN back to OPEN", name);
                    openedAt.set(System.currentTimeMillis());
                }
                break;
                
            case OPEN:
                // Не должно происходить
                break;
        }
    }
    
    /**
     * Проверяет, является ли исключение "сбоем" согласно конфигурации.
     */
    public boolean isFailure(Throwable throwable) {
        Class<? extends Throwable> throwableClass = throwable.getClass();
        
        // Проверяем игнорируемые исключения (приоритет)
        for (Class<? extends Throwable> ignored : config.ignoreExceptions()) {
            if (ignored.isAssignableFrom(throwableClass)) {
                return false;
            }
        }
        
        // Проверяем исключения, считающиеся сбоями
        for (Class<? extends Throwable> failOn : config.failOn()) {
            if (failOn.isAssignableFrom(throwableClass)) {
                return true;
            }
        }
        
        return false;
    }
    
    private boolean shouldTransitionToHalfOpen() {
        long openTime = openedAt.get();
        return openTime > 0 && 
               System.currentTimeMillis() - openTime >= config.openDurationMs();
    }
    
    private boolean allowHalfOpenRequest() {
        int requests = halfOpenRequests.incrementAndGet();
        if (requests <= config.halfOpenRequests()) {
            return true;
        }
        totalRejections.incrementAndGet();
        return false;
    }
    
    private void tripCircuit() {
        if (state.compareAndSet(CircuitState.CLOSED, CircuitState.OPEN)) {
            openedAt.set(System.currentTimeMillis());
            log.warn("Circuit breaker '{}' OPENED after {} consecutive failures", 
                    name, config.failureThreshold());
        }
    }
    
    private void addToSlidingWindow(boolean success) {
        slidingWindow.addLast(success);
        while (slidingWindow.size() > config.slidingWindowSize()) {
            slidingWindow.removeFirst();
        }
    }
    
    private void checkSlidingWindowThreshold() {
        if (slidingWindow.size() < config.slidingWindowSize()) {
            return; // Окно ещё не заполнено
        }
        
        long failures = slidingWindow.stream().filter(b -> !b).count();
        int failureRate = (int) (failures * 100 / slidingWindow.size());
        
        if (failureRate >= config.failureRateThreshold()) {
            tripCircuit();
        }
    }
    
    private void resetCounters() {
        consecutiveFailures.set(0);
        slidingWindow.clear();
    }
    
    private void resetHalfOpenCounters() {
        halfOpenRequests.set(0);
        halfOpenSuccesses.set(0);
    }
    
    // Геттеры для метрик и состояния
    
    public String getName() {
        return name;
    }
    
    public CircuitState getState() {
        // Проверяем переход из OPEN в HALF_OPEN при запросе состояния
        if (state.get() == CircuitState.OPEN && shouldTransitionToHalfOpen()) {
            state.compareAndSet(CircuitState.OPEN, CircuitState.HALF_OPEN);
            resetHalfOpenCounters();
        }
        return state.get();
    }
    
    public double getFailureRate() {
        long calls = totalCalls.get();
        return calls > 0 ? (double) totalFailures.get() / calls * 100 : 0.0;
    }
    
    /**
     * Принудительно сбрасывает состояние в CLOSED.
     */
    public void reset() {
        state.set(CircuitState.CLOSED);
        resetCounters();
        resetHalfOpenCounters();
        openedAt.set(0);
        log.info("Circuit breaker '{}' manually reset to CLOSED", name);
    }
    
    @Override
    public String toString() {
        return String.format(
            "CircuitBreaker[name=%s, state=%s, calls=%d, failures=%d, rejections=%d, failureRate=%.2f%%]",
            name, getState(), totalCalls.get(), totalFailures.get(), totalRejections.get(), getFailureRate()
        );
    }
}
