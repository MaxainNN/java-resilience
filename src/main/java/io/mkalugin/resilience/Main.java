package io.mkalugin.resilience;

import io.mkalugin.resilience.core.CircuitBreakerRegistry;
import io.mkalugin.resilience.core.CircuitBreakerState;
import io.mkalugin.resilience.core.ResilienceProxy;
import io.mkalugin.resilience.service.ExternalService;
import io.mkalugin.resilience.service.ExternalServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class Main {
    
    private static final Logger log = LoggerFactory.getLogger(Main.class);
    
    public static void main(String[] args) throws InterruptedException {
        log.info("=== Java Resilience Library Demo ===\n");
        
        // Создаём сервис и оборачиваем в resilience proxy
        ExternalServiceImpl serviceImpl = new ExternalServiceImpl(2);
        ExternalService service = ResilienceProxy.create(serviceImpl, ExternalService.class);
        
        // @Retry
        demoRetry(service, serviceImpl);
        
        // @CircuitBreaker
        demoCircuitBreaker(service, serviceImpl);
        
        // Комбинация @Retry + @CircuitBreaker
        demoCombination(service, serviceImpl);
        
        // Мметрики
        showMetrics();
    }
    
    private static void demoRetry(ExternalService service, ExternalServiceImpl impl) {
        log.info("\n========== DEMO 1: @Retry ==========");
        log.info("Первые 2 вызова будут неудачными, затем успех\n");
        
        impl.resetCallCounter();
        impl.setFailUntil(2);
        
        try {
            String result = service.fetchData("/api/users");
            log.info("Result: {}\n", result);
        } catch (Exception e) {
            log.error("Final error: {}", e.getMessage());
        }
        
        log.info("Total calls made: {}", impl.getCallCount());
    }
    
    private static void demoCircuitBreaker(ExternalService service, ExternalServiceImpl impl) 
            throws InterruptedException {
        
        log.info("\n========== DEMO 2: @CircuitBreaker ==========");
        log.info("Симуляция множества сбоев для открытия circuit breaker\n");
        
        impl.resetCallCounter();
        impl.setFailUntil(10); // Все вызовы будут неудачными
        
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.getInstance();
        
        // Делаем несколько вызовов для открытия CB
        for (int i = 1; i <= 5; i++) {
            try {
                log.info("--- Call #{} ---", i);
                service.sendData("/api/data", "payload" + i);
                log.info("Success!");
            } catch (Exception e) {
                log.warn("Failed: {}", e.getMessage());
            }

            CircuitBreakerState cbState = registry.get("external-send-service");
            if (cbState != null) {
                log.info("CB State: {}", cbState);
            }
            
            Thread.sleep(100);
        }
        
        log.info("\n--- Circuit Breaker should be OPEN now ---");
        log.info("Trying calls while CB is open (should be rejected immediately)...\n");
        
        for (int i = 1; i <= 3; i++) {
            try {
                log.info("Call during OPEN #{}...", i);
                service.sendData("/api/data", "payload");
                log.info("Success!");
            } catch (Exception e) {
                log.warn("Rejected: {}", e.getMessage());
            }
        }
        
        // Сбрасываем для следующего демо
        registry.reset("external-send-service");
    }
    
    private static void demoCombination(ExternalService service, ExternalServiceImpl impl) {
        log.info("\n========== DEMO 3: @Retry + @CircuitBreaker ==========");
        log.info("Комбинация: Retry внутри CircuitBreaker\n");
        
        impl.resetCallCounter();
        impl.setFailUntil(2); // Первые 2 попытки неудачны, затем успех
        
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.getInstance();
        registry.reset("critical-operation");
        
        try {
            log.info("Executing critical operation (should succeed after retries)...");
            String result = service.criticalOperation("important-data");
            log.info("Result: {}", result);
        } catch (Exception e) {
            log.error("Operation failed: {}", e.getMessage());
        }
        
        CircuitBreakerState cbState = registry.get("critical-operation");
        if (cbState != null) {
            log.info("Final CB State: {}", cbState);
        }
        
        log.info("Total calls made: {}", impl.getCallCount());
    }
    
    private static void showMetrics() {
        log.info("\n========== METRICS ==========");
        
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.getInstance();
        
        for (CircuitBreakerState state : registry.getAll()) {
            log.info("{}", state);
        }
    }
}
