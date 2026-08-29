package learn.build.threadpool.work;

public record WorkResult(
        String taskName,
        String threadName,
        long elapsedMillis
) {
}
