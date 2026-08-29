package learn.build.threadpool.work;

import java.util.concurrent.CompletableFuture;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class WorkService {

    @Async("sharedTaskExecutor")
    public CompletableFuture<WorkResult> executeAsync(String taskName, long delayMillis) {
        long startedAt = System.nanoTime();
        sleep(delayMillis);

        WorkResult result = new WorkResult(
                taskName,
                Thread.currentThread().getName(),
                elapsedMillisSince(startedAt)
        );
        return CompletableFuture.completedFuture(result);
    }

    public WorkResult executeSynchronously(String taskName, long delayMillis) {
        long startedAt = System.nanoTime();
        sleep(delayMillis);

        return new WorkResult(
                taskName,
                Thread.currentThread().getName(),
                elapsedMillisSince(startedAt)
        );
    }

    private void sleep(long delayMillis) {
        try {
            Thread.sleep(delayMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 중단되었습니다.", exception);
        }
    }

    private long elapsedMillisSince(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
