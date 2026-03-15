package io.mkalugin.resilience.enums;

/**
 * Стратегии увеличения задержки между повторными попытками.
 */
public enum BackoffStrategy {

    /**
     * Фиксированная задержка между попытками.
     * Каждая попытка ждёт одинаковое время.
     */
    FIXED,

    /**
     * Экспоненциальное увеличение задержки.
     * delay = baseDelay * (multiplier ^ attemptNumber)
     */
    EXPONENTIAL,

    /**
     * Экспоненциальное увеличение с добавлением случайного джиттера.
     * Помогает избежать "thundering herd" при массовых повторах.
     */
    EXPONENTIAL_WITH_JITTER,

    /**
     * Линейное увеличение задержки.
     * delay = baseDelay * attemptNumber
     */
    LINEAR
}
