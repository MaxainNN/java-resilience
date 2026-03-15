package io.mkalugin.resilience.core;

import java.lang.reflect.Proxy;

/**
 * Фабрика для создания resilience-enhanced прокси объектов.
 *
 * <p>Пример использования:</p>
 * <pre>{@code
 * // Создание сервиса с resilience
 * MyService service = new MyServiceImpl();
 * MyService resilientService = ResilienceProxy.create(service, MyService.class);
 *
 * // Теперь все методы с @Retry и @CircuitBreaker будут обработаны
 * resilientService.callExternalApi();
 * }</pre>
 */
public class ResilienceProxy {

    /**
     * Создаёт прокси для объекта с поддержкой @Retry и @CircuitBreaker.
     *
     * @param target целевой объект
     * @param interfaceClass интерфейс, который реализует объект
     * @param <T> тип интерфейса
     * @return прокси с поддержкой resilience-аннотаций
     */
    @SuppressWarnings("unchecked")
    public static <T> T create(T target, Class<T> interfaceClass) {
        return (T) Proxy.newProxyInstance(
            interfaceClass.getClassLoader(),
            new Class<?>[]{interfaceClass},
            new ResilienceInvocationHandler(target)
        );
    }

    /**
     * Создаёт прокси для объекта, автоматически определяя интерфейсы.
     *
     * @param target целевой объект (должен реализовывать хотя бы один интерфейс)
     * @param <T> тип объекта
     * @return прокси с поддержкой resilience-аннотаций
     */
    @SuppressWarnings("unchecked")
    public static <T> T create(T target) {
        Class<?>[] interfaces = target.getClass().getInterfaces();

        if (interfaces.length == 0) {
            throw new IllegalArgumentException(
                "Target class must implement at least one interface. " +
                "Use create(target, interfaceClass) for explicit interface specification."
            );
        }

        return (T) Proxy.newProxyInstance(
            target.getClass().getClassLoader(),
            interfaces,
            new ResilienceInvocationHandler(target)
        );
    }
}
