package learn.build.threadpool.work;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.springframework.stereotype.Service;

@Service
public class ParallelWorkService {

    private final WorkService workService;

    public ParallelWorkService(WorkService workService) {
        this.workService = workService;
    }

    public CompletableFuture<List<WorkResult>> executeInParallel(
            int count,
            long delayMillis
    ) {
        List<CompletableFuture<WorkResult>> futures = java.util.stream.IntStream
                .range(0, count)
                .mapToObj(index -> workService.executeAsync(
                        "task-" + index,
                        delayMillis
                ))
                .toList();

        CompletableFuture<Void> allCompleted = CompletableFuture.allOf(
                futures.toArray(CompletableFuture[]::new)
        );

        return allCompleted.thenApply(ignored -> futures.stream()
                .map(CompletableFuture::join)
                .toList());
    }
}
