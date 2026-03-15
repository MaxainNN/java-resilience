package io.mkalugin.resilience.core;

import io.mkalugin.resilience.annotation.CircuitBreaker;
import io.mkalugin.resilience.annotation.Retry;
import io.mkalugin.resilience.exception.CircuitBreakerOpenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * InvocationHandler для обработки аннотаций @Retry и @CircuitBreaker.
 * Применяет паттерны отказоустойчивости к вызовам методов через Proxy.
 */
public class ResilienceInvocationHandler implements InvocationHandler {

    private static final Logger log = LoggerFactory.getLogger(ResilienceInvocationHandler.class);

    private final Object target;
    private final CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.getInstance();

    public ResilienceInvocationHandler(Object target) {
        this.target = target;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // Получаем метод из целевого класса (для доступа к аннотациям)
        Method targetMethod = findTargetMethod(method);

        Retry retryAnnotation = targetMethod.getAnnotation(Retry.class);
        CircuitBreaker cbAnnotation = targetMethod.getAnnotation(CircuitBreaker.class);

        // Если нет аннотаций resilience - просто вызываем метод
        if (retryAnnotation == null && cbAnnotation == null) {
            return invokeMethod(targetMethod, args);
        }

        // Определяем порядок: CircuitBreaker оборачивает Retry
        // CB -> Retry -> Method

        RetryExecutor.ThrowingSupplier<Object> operation = () -> invokeMethod(targetMethod, args);

        // Оборачиваем в Retry если есть
        if (retryAnnotation != null) {
            RetryExecutor retryExecutor = new RetryExecutor(retryAnnotation, targetMethod.getName());
            RetryExecutor.FallbackInvoker<Object> retryFallback =
                createFallbackInvoker(retryAnnotation.fallbackMethod(), targetMethod, args);

            RetryExecutor.ThrowingSupplier<Object> retryOperation = operation;
            operation = () -> retryExecutor.execute(retryOperation, retryFallback);
        }

        // Оборачиваем в CircuitBreaker если есть
        if (cbAnnotation != null) {
            String cbName = resolveCBName(cbAnnotation, targetMethod);
            CircuitBreakerState cbState = cbRegistry.getOrCreate(cbName, cbAnnotation);
            RetryExecutor.FallbackInvoker<Object> cbFallback =
                createFallbackInvoker(cbAnnotation.fallbackMethod(), targetMethod, args);

            return executeWithCircuitBreaker(cbState, operation, cbFallback);
        }

        // Только Retry без CircuitBreaker
        return operation.get();
    }

    /**
     * Выполняет операцию с защитой Circuit Breaker.
     */
    private Object executeWithCircuitBreaker(
            CircuitBreakerState cbState,
            RetryExecutor.ThrowingSupplier<Object> operation,
            RetryExecutor.FallbackInvoker<Object> fallback
    ) throws Throwable {

        // Проверяем, можно ли выполнить запрос
        if (!cbState.allowRequest()) {
            log.debug("Circuit breaker '{}' rejected request (state: {})",
                     cbState.getName(), cbState.getState());

            if (fallback != null) {
                return fallback.invoke(new CircuitBreakerOpenException(cbState.getName()));
            }
            throw new CircuitBreakerOpenException(cbState.getName());
        }

        try {
            Object result = operation.get();
            cbState.recordSuccess();
            return result;

        } catch (Throwable ex) {
            // Определяем, считается ли это сбоем
            if (cbState.isFailure(ex)) {
                cbState.recordFailure();
            } else {
                cbState.recordSuccess(); // Игнорируемое исключение = успех для CB
            }

            // Пробуем fallback
            if (fallback != null) {
                return fallback.invoke(ex);
            }
            throw ex;
        }
    }

    /**
     * Вызывает метод на целевом объекте.
     */
    private Object invokeMethod(Method method, Object[] args) throws Throwable {
        try {
            method.setAccessible(true); // Обеспечиваем доступ к методу
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause(); // Разворачиваем исходное исключение
        }
    }

    /**
     * Находит метод в целевом классе (метод из интерфейса не имеет аннотаций).
     */
    private Method findTargetMethod(Method interfaceMethod) {
        try {
            return target.getClass().getMethod(
                interfaceMethod.getName(),
                interfaceMethod.getParameterTypes()
            );
        } catch (NoSuchMethodException e) {
            return interfaceMethod;
        }
    }

    /**
     * Определяет имя CircuitBreaker.
     */
    private String resolveCBName(CircuitBreaker annotation, Method method) {
        if (annotation.name() != null && !annotation.name().isEmpty()) {
            return annotation.name();
        }
        return target.getClass().getSimpleName() + "." + method.getName();
    }

    /**
     * Создаёт invoker для fallback метода.
     */
    private RetryExecutor.FallbackInvoker<Object> createFallbackInvoker(
            String fallbackMethodName,
            Method originalMethod,
            Object[] args
    ) {
        if (fallbackMethodName == null || fallbackMethodName.isEmpty()) {
            return null;
        }

        // Ищем fallback метод с дополнительным параметром Throwable
        Method fallbackMethod = findFallbackMethod(fallbackMethodName, originalMethod);

        if (fallbackMethod == null) {
            log.warn("Fallback method '{}' not found for {}",
                    fallbackMethodName, originalMethod.getName());
            return null;
        }

        return (lastException) -> {
            Object[] fallbackArgs = appendThrowable(args, lastException);
            try {
                return fallbackMethod.invoke(target, fallbackArgs);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
    }

    /**
     * Ищет fallback метод в целевом классе.
     * Fallback должен иметь такие же параметры + Throwable в конце.
     */
    private Method findFallbackMethod(String name, Method originalMethod) {
        Class<?>[] originalParams = originalMethod.getParameterTypes();

        // Пробуем найти метод с параметрами + Throwable
        Class<?>[] fallbackParams = new Class<?>[originalParams.length + 1];
        System.arraycopy(originalParams, 0, fallbackParams, 0, originalParams.length);
        fallbackParams[originalParams.length] = Throwable.class;

        try {
            Method method = target.getClass().getDeclaredMethod(name, fallbackParams);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException e) {
            // Пробуем найти метод только с Throwable
            try {
                Method method = target.getClass().getDeclaredMethod(name, Throwable.class);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException e2) {
                return null;
            }
        }
    }

    /**
     * Добавляет Throwable к массиву аргументов.
     */
    private Object[] appendThrowable(Object[] args, Throwable throwable) {
        if (args == null) {
            return new Object[]{throwable};
        }

        Object[] newArgs = new Object[args.length + 1];
        System.arraycopy(args, 0, newArgs, 0, args.length);
        newArgs[args.length] = throwable;
        return newArgs;
    }
}
