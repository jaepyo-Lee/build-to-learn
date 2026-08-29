package learn.build.threadpool.failure;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/failure")
public class FailureScenarioController {

    private final FailureScenarioService failureScenarioService;

    public FailureScenarioController(
            FailureScenarioService failureScenarioService
    ) {
        this.failureScenarioService = failureScenarioService;
    }

    @PostMapping("/transaction-held")
    public FailureResponse transactionHeld(
            @RequestParam(defaultValue = "5000") long workMillis
    ) {
        return failureScenarioService.executeBadCase(workMillis);
    }
}
