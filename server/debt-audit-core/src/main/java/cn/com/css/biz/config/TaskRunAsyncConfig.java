package cn.com.css.biz.config;

import cn.com.css.common.tenant.TenantContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 任务执行线程池：单任务串行执行逐项目审核，避免占用请求线程。
 */
@Configuration
@EnableAsync
public class TaskRunAsyncConfig {

    @Bean(name = "taskRunExecutor")
    public Executor taskRunExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("task-run-");
        // 异步任务按提交时的租户上下文执行，避免线程池复用导致跨租户读写
        executor.setTaskDecorator(runnable -> {
            Long tenantId = TenantContext.get();
            return () -> TenantContext.runAsNullable(tenantId, runnable);
        });
        executor.initialize();
        return executor;
    }
}
