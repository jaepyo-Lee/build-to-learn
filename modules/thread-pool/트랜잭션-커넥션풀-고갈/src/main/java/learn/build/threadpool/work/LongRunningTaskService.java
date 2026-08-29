package learn.build.threadpool.work;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class LongRunningTaskService {

    private static final Logger log = LoggerFactory.getLogger(
            LongRunningTaskService.class
    );

    @Async("sharedTaskExecutor")
    public CompletableFuture<WorkResult> execute(
            String requestId,
            long workMillis
    ) {
        long startedAt = System.nanoTime();
        log.info("작업 시작 requestId={}, thread={}", requestId, threadName());

        try {
            Thread.sleep(workMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 중단되었습니다.", exception);
        }

        WorkResult result = new WorkResult(
                requestId,
                threadName(),
                elapsedMillisSince(startedAt)
        );
        log.info("작업 종료 requestId={}, thread={}", requestId, threadName());
        return CompletableFuture.completedFuture(result);
    }

    private String threadName() {
        return Thread.currentThread().getName();
    }

    private long elapsedMillisSince(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
