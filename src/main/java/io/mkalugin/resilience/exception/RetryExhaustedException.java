package io.mkalugin.resilience.exception;

/**
 * Исключение, выбрасываемое когда все попытки retry исчерпаны.
 */
public class RetryExhaustedException extends RuntimeException {

    public RetryExhaustedException(int attempts, Throwable lastException) {
        super("All " + attempts + " retry attempts exhausted", lastException);
    }
}
