package learn.build.threadpool.failure;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import learn.build.threadpool.work.LongRunningTaskService;
import learn.build.threadpool.work.WorkResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FailureScenarioService {

    private static final Logger log = LoggerFactory.getLogger(
            FailureScenarioService.class
    );

    private final JdbcTemplate jdbcTemplate;
    private final LongRunningTaskService longRunningTaskService;

    public FailureScenarioService(
            JdbcTemplate jdbcTemplate,
            LongRunningTaskService longRunningTaskService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.longRunningTaskService = longRunningTaskService;
    }

    @Transactional
    public FailureResponse executeBadCase(long workMillis) {
        String requestId = UUID.randomUUID().toString();
        long transactionStartedAt = System.nanoTime();
        String requestThread = Thread.currentThread().getName();

        // 이 쿼리가 실행되는 순간 현재 트랜잭션이 DB 커넥션을 획득한다.
        jdbcTemplate.update(
                "insert into experiment_log(request_id, phase) values (?, ?)",
                requestId,
                "transaction-open"
        );
        log.info(
                "트랜잭션 시작 requestId={}, thread={}",
                requestId,
                requestThread
        );

        CompletableFuture<WorkResult> future =
                longRunningTaskService.execute(requestId, workMillis);

        // 문제의 핵심: 트랜잭션을 가진 요청 스레드가 작업 완료를 기다린다.
        WorkResult result = future.join();

        jdbcTemplate.update(
                "insert into experiment_log(request_id, phase) values (?, ?)",
                requestId,
                "transaction-close"
        );

        long transactionMillis = elapsedMillisSince(transactionStartedAt);
        log.info(
                "트랜잭션 종료 requestId={}, durationMs={}, thread={}",
                requestId,
                transactionMillis,
                requestThread
        );

        return new FailureResponse(
                requestId,
                requestThread,
                result.threadName(),
                transactionMillis,
                result.elapsedMillis()
        );
    }

    private long elapsedMillisSince(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
