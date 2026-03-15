package io.mkalugin.resilience.core;

import io.mkalugin.resilience.annotation.CircuitBreaker;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Глобальный реестр всех Circuit Breaker'ов.
 * Позволяет получать состояние, метрики и управлять всеми circuit breaker'ами.
 */
public class CircuitBreakerRegistry {
    
    private static final CircuitBreakerRegistry INSTANCE = new CircuitBreakerRegistry();
    
    private final ConcurrentMap<String, CircuitBreakerState> registry = new ConcurrentHashMap<>();
    
    private CircuitBreakerRegistry() {}
    
    public static CircuitBreakerRegistry getInstance() {
        return INSTANCE;
    }
    
    /**
     * Получает или создаёт CircuitBreakerState для данной конфигурации.
     */
    public CircuitBreakerState getOrCreate(String name, CircuitBreaker config) {
        return registry.computeIfAbsent(name, key -> new CircuitBreakerState(name, config));
    }
    
    /**
     * Получает существующий CircuitBreakerState по имени.
     */
    public CircuitBreakerState get(String name) {
        return registry.get(name);
    }
    
    /**
     * Возвращает все зарегистрированные circuit breaker'ы.
     */
    public Collection<CircuitBreakerState> getAll() {
        return registry.values();
    }
    
    /**
     * Сбрасывает состояние конкретного circuit breaker'а.
     */
    public void reset(String name) {
        CircuitBreakerState state = registry.get(name);
        if (state != null) {
            state.reset();
        }
    }
    
    /**
     * Сбрасывает все circuit breaker'ы в состояние CLOSED (счётчики обнуляются, записи остаются).
     */
    public void resetAll() {
        registry.values().forEach(CircuitBreakerState::reset);
    }

    /**
     * Очищает весь реестр.
     */
    public void clear() {
        registry.clear();
    }
    
}
