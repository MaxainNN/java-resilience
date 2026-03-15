package io.mkalugin.resilience;

import io.mkalugin.resilience.core.CircuitBreakerRegistry;
import io.mkalugin.resilience.core.CircuitBreakerState;
import io.mkalugin.resilience.core.ResilienceProxy;
import io.mkalugin.resilience.enums.CircuitState;
import io.mkalugin.resilience.exception.CircuitBreakerOpenException;
import io.mkalugin.resilience.service.CircuitBreakerTestService;
import io.mkalugin.resilience.service.CircuitBreakerTestServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CircuitBreakerTest {

    private CircuitBreakerRegistry registry;
    private AtomicInteger callCount;
    private AtomicBoolean shouldFail;

    @BeforeEach
    void setUp() {
        registry = CircuitBreakerRegistry.getInstance();
        registry.clear();
        callCount = new AtomicInteger(0);
        shouldFail = new AtomicBoolean(false);
    }

    @Test
    @Order(1)
    @DisplayName("CB в CLOSED состоянии пропускает запросы")
    void closedStateAllowsRequests() {
        CircuitBreakerTestService service = createService();

        String result = service.protectedMethod("test");

        assertThat(result).isEqualTo("test-result");
        assertThat(callCount.get()).isEqualTo(1);
        assertThat(getState().getState()).isEqualTo(CircuitState.CLOSED);
    }

    @Test
    @Order(2)
    @DisplayName("CB переходит в OPEN после failureThreshold сбоев")
    void transitionsToOpenAfterThreshold() {
        CircuitBreakerTestService service = createService();
        shouldFail.set(true);

        // Делаем 3 неудачных вызова (failureThreshold = 3)
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> service.protectedMethod("test"))
                .isInstanceOf(RuntimeException.class);
        }

        assertThat(getState().getState()).isEqualTo(CircuitState.OPEN);

        // Следующий вызов должен быть отклонён
        assertThatThrownBy(() -> service.protectedMethod("test"))
            .isInstanceOf(CircuitBreakerOpenException.class);
    }

    @Test
    @Order(3)
    @DisplayName("CB вызывает fallback когда OPEN")
    void fallbackCalledWhenOpen() {
        CircuitBreakerTestService service = createService();
        shouldFail.set(true);

        // Открываем CB
        for (int i = 0; i < 3; i++) {
            try { service.methodWithFallback("test"); } catch (Exception ignored) {}
        }

        assertThat(getState("test-fallback-cb").getState()).isEqualTo(CircuitState.OPEN);

        // Следующий вызов должен вернуть fallback
        String result = service.methodWithFallback("test");
        assertThat(result).isEqualTo("fallback-value");
    }

    @Test
    @Order(4)
    @DisplayName("CB переходит в HALF_OPEN после openDuration")
    void transitionsToHalfOpenAfterTimeout() throws InterruptedException {
        CircuitBreakerTestService service = createService();
        shouldFail.set(true);

        // Открываем CB
        for (int i = 0; i < 3; i++) {
            try { service.fastTimeoutMethod("test"); } catch (Exception ignored) {}
        }

        assertThat(getState("fast-timeout-cb").getState()).isEqualTo(CircuitState.OPEN);

        // Ждём openDurationMs (100ms)
        Thread.sleep(150);

        // Должен перейти в HALF_OPEN
        assertThat(getState("fast-timeout-cb").getState()).isEqualTo(CircuitState.HALF_OPEN);
    }

    @Test
    @Order(5)
    @DisplayName("CB закрывается после successThreshold успехов в HALF_OPEN")
    void closesAfterSuccessInHalfOpen() throws InterruptedException {
        CircuitBreakerTestService service = createService();
        shouldFail.set(true);

        // Открываем CB
        for (int i = 0; i < 3; i++) {
            try { service.fastTimeoutMethod("test"); } catch (Exception ignored) {}
        }

        // Ждём перехода в HALF_OPEN
        Thread.sleep(150);
        assertThat(getState("fast-timeout-cb").getState()).isEqualTo(CircuitState.HALF_OPEN);

        // Теперь вызовы успешны
        shouldFail.set(false);

        // Делаем 2 успешных вызова (successThreshold = 2)
        service.fastTimeoutMethod("test");
        service.fastTimeoutMethod("test");

        assertThat(getState("fast-timeout-cb").getState()).isEqualTo(CircuitState.CLOSED);
    }

    @Test
    @Order(6)
    @DisplayName("ignoreExceptions не влияют на счётчик сбоев")
    void ignoreExceptionsNotCountedAsFailures() {
        CircuitBreakerTestService service = createService();

        // IllegalArgumentException должен игнорироваться
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.methodIgnoringIllegalArg(null))
                .isInstanceOf(IllegalArgumentException.class);
        }

        // CB должен остаться CLOSED
        assertThat(getState("ignore-test-cb").getState()).isEqualTo(CircuitState.CLOSED);
    }

    private CircuitBreakerTestService createService() {
        return ResilienceProxy.create(
            new CircuitBreakerTestServiceImpl(callCount, shouldFail),
            CircuitBreakerTestService.class
        );
    }

    private CircuitBreakerState getState() {
        return registry.get("test-cb");
    }

    private CircuitBreakerState getState(String name) {
        return registry.get(name);
    }
}