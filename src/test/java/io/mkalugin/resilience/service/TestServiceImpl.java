package io.mkalugin.resilience.service;

import io.mkalugin.resilience.annotation.Retry;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Реализация тестового сервиса для проверки логики Retry.
 */
public class TestServiceImpl implements TestService {

    private final int failUntil;
    private final AtomicInteger callCount;

    public TestServiceImpl(int failUntil, AtomicInteger callCount) {
        this.failUntil = failUntil;
        this.callCount = callCount;
    }

    @Override
    @Retry(
        maxAttempts = 3,
        delayMs = 10,
        retryOn = {IOException.class, RuntimeException.class},
        noRetryOn = {IllegalArgumentException.class}
    )
    public String reliableMethod(String param) {
        int call = callCount.incrementAndGet();
        if (call <= failUntil) {
            throw new RuntimeException("Simulated failure #" + call);
        }
        return param + "-result";
    }

    @Override
    @Retry(
        maxAttempts = 2,
        delayMs = 10,
        fallbackMethod = "fallback"
    )
    public String methodWithFallback(String param) {
        callCount.incrementAndGet();
        throw new RuntimeException("Always fails");
    }

    public String fallback(String param, Throwable ex) {
        return "fallback-result";
    }
}
