package io.mkalugin.resilience.service;

import io.mkalugin.resilience.annotation.CircuitBreaker;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Реализация тестового сервиса для проверки логики CircuitBreaker.
 */
public class CircuitBreakerTestServiceImpl implements CircuitBreakerTestService {

    private final AtomicInteger callCount;
    private final AtomicBoolean shouldFail;

    public CircuitBreakerTestServiceImpl(AtomicInteger callCount, AtomicBoolean shouldFail) {
        this.callCount = callCount;
        this.shouldFail = shouldFail;
    }

    @Override
    @CircuitBreaker(
        name = "test-cb",
        failureThreshold = 3,
        successThreshold = 2,
        openDurationMs = 30000
    )
    public String protectedMethod(String param) {
        callCount.incrementAndGet();
        if (shouldFail.get()) {
            throw new RuntimeException("Simulated failure");
        }
        return param + "-result";
    }

    @Override
    @CircuitBreaker(
        name = "test-fallback-cb",
        failureThreshold = 3,
        fallbackMethod = "fallback"
    )
    public String methodWithFallback(String param) {
        callCount.incrementAndGet();
        if (shouldFail.get()) {
            throw new RuntimeException("Simulated failure");
        }
        return param + "-result";
    }

    public String fallback(String param, Throwable ex) {
        return "fallback-value";
    }

    @Override
    @CircuitBreaker(
        name = "fast-timeout-cb",
        failureThreshold = 3,
        successThreshold = 2,
        openDurationMs = 100
    )
    public String fastTimeoutMethod(String param) {
        callCount.incrementAndGet();
        if (shouldFail.get()) {
            throw new RuntimeException("Simulated failure");
        }
        return param + "-result";
    }

    @Override
    @CircuitBreaker(
        name = "ignore-test-cb",
        failureThreshold = 3,
        ignoreExceptions = {IllegalArgumentException.class}
    )
    public String methodIgnoringIllegalArg(String param) {
        callCount.incrementAndGet();
        if (param == null) {
            throw new IllegalArgumentException("Param cannot be null");
        }
        return param + "-result";
    }
}