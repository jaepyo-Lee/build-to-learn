package learn.build.threadpool.config;

import java.util.concurrent.ThreadPoolExecutor;

import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.binder.jvm.ExecutorServiceMetrics;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class ThreadPoolConfig {

    @Bean(name = "sharedTaskExecutor")
    public ThreadPoolTaskExecutor sharedTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(2);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("shared-worker-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        return executor;
    }

    @Bean
    public MeterBinder sharedExecutorMetrics(
            @Qualifier("sharedTaskExecutor") ThreadPoolTaskExecutor executor
    ) {
        return registry -> new ExecutorServiceMetrics(
                executor.getThreadPoolExecutor(),
                "shared_task_executor",
                java.util.List.of()
        ).bindTo(registry);
    }
}
