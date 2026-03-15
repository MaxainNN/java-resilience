package io.mkalugin.resilience;

import io.mkalugin.resilience.exception.RetryExhaustedException;
import io.mkalugin.resilience.core.ResilienceProxy;
import io.mkalugin.resilience.service.TestService;
import io.mkalugin.resilience.service.TestServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RetryTest {
    
    private AtomicInteger callCount;
    
    @BeforeEach
    void setUp() {
        callCount = new AtomicInteger(0);
    }
    
    @Test
    @Order(1)
    @DisplayName("Успешный вызов без retry")
    void successfulCallNoRetry() {
        TestService service = createService(new TestServiceImpl(0, callCount));

        String result = service.reliableMethod("test");

        assertThat(result).isEqualTo("test-result");
        assertThat(callCount.get()).isEqualTo(1);
    }

    @Test
    @Order(2)
    @DisplayName("Retry после N неудачных попыток")
    void retryAfterFailures() {
        TestService service = createService(new TestServiceImpl(2, callCount)); // 2 неудачи, потом успех

        String result = service.reliableMethod("test");

        assertThat(result).isEqualTo("test-result");
        assertThat(callCount.get()).isEqualTo(3); // 2 неудачи + 1 успех
    }

    @Test
    @Order(3)
    @DisplayName("Все попытки исчерпаны - RetryExhaustedException")
    void allRetriesExhausted() {
        TestService service = createService(new TestServiceImpl(10, callCount)); // Всегда неудача

        assertThatThrownBy(() -> service.reliableMethod("test"))
            .isInstanceOf(RetryExhaustedException.class)
            .hasMessageContaining("3 retry attempts exhausted");

        assertThat(callCount.get()).isEqualTo(3);
    }

    @Test
    @Order(4)
    @DisplayName("noRetryOn исключения не повторяются")
    void noRetryOnExceptionNotRetried() {
        TestService service = createService(new TestServiceImpl(10, callCount) {
            @Override
            public String reliableMethod(String param) {
                callCount.incrementAndGet();
                throw new IllegalArgumentException("Invalid param");
            }
        });

        assertThatThrownBy(() -> service.reliableMethod("test"))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(callCount.get()).isEqualTo(1); // Только 1 попытка
    }

    @Test
    @Order(5)
    @DisplayName("Fallback вызывается после исчерпания попыток")
    void fallbackCalledAfterExhaustion() {
        TestService service = createService(new TestServiceImpl(10, callCount)); // Всегда неудача

        String result = service.methodWithFallback("test");

        assertThat(result).isEqualTo("fallback-result");
    }

    private TestService createService(TestServiceImpl impl) {
        return ResilienceProxy.create(impl, TestService.class);
    }
}
