package learn.build.threadpool.work;

public record WorkResult(
        String requestId,
        String threadName,
        long elapsedMillis
) {
}
