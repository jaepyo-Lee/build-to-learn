package learn.build.threadpool.failure;

public record FailureResponse(
        String requestId,
        String requestThread,
        String workerThread,
        long transactionMillis,
        long workMillis
) {
}
