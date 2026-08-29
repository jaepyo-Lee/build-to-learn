package learn.build.threadpool.work;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/work")
public class WorkController {

    private final WorkService workService;
    private final ParallelWorkService parallelWorkService;

    public WorkController(
            WorkService workService,
            ParallelWorkService parallelWorkService
    ) {
        this.workService = workService;
        this.parallelWorkService = parallelWorkService;
    }

    @GetMapping("/sync")
    public WorkResult sync(
            @RequestParam(defaultValue = "1000") long delayMillis
    ) {
        return workService.executeSynchronously("sync-task", delayMillis);
    }

    @GetMapping("/parallel")
    public CompletableFuture<List<WorkResult>> parallel(
            @RequestParam(defaultValue = "8") int count,
            @RequestParam(defaultValue = "1000") long delayMillis
    ) {
        return parallelWorkService.executeInParallel(count, delayMillis);
    }

    @PostMapping("/async")
    public ResponseEntity<String> async(
            @RequestParam(defaultValue = "1000") long delayMillis
    ) {
        String taskId = UUID.randomUUID().toString();
        workService.executeAsync("async-" + taskId, delayMillis)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        System.err.println("비동기 작업 실패: " + taskId);
                        return;
                    }
                    System.out.println("비동기 작업 완료: " + result);
                });

        return ResponseEntity.accepted()
                .body("작업이 등록되었습니다. taskId=" + taskId);
    }
}
