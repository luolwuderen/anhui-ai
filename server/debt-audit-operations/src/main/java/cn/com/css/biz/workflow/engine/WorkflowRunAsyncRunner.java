package cn.com.css.biz.workflow.engine;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 工作流异步执行调度器：试运行提交即返回，执行在后台线程完成。
 *
 * <p>约束：
 * <ul>
 *   <li>执行线程池有界，队列满时拒绝提交（由调用方标记失败），避免无界排队拖垮进程；</li>
 *   <li>同一运行记录只允许一个执行任务，重复提交直接拒绝；</li>
 *   <li>每次执行登记整体超时看门狗，超时中断执行线程并回调调用方落库；</li>
 *   <li>支持按运行记录取消，取消后回调不再触发。</li>
 * </ul>
 */
@Slf4j
@Component
public class WorkflowRunAsyncRunner {

    private static final int CORE_POOL_SIZE = 2;
    private static final int MAX_POOL_SIZE = 4;
    private static final int QUEUE_CAPACITY = 64;
    private static final long DEFAULT_RUN_TIMEOUT_MS = 1_800_000L;

    private final ThreadPoolExecutor pool;
    private final ScheduledExecutorService watchdog;
    private final long runTimeoutMs;
    private final Map<Long, Job> running = new ConcurrentHashMap<>();

    public WorkflowRunAsyncRunner(@Value("${app.workflow.run-timeout-ms:1800000}") long runTimeoutMs) {
        this.runTimeoutMs = runTimeoutMs > 0 ? runTimeoutMs : DEFAULT_RUN_TIMEOUT_MS;
        AtomicInteger seq = new AtomicInteger();
        this.pool = new ThreadPoolExecutor(
                CORE_POOL_SIZE, MAX_POOL_SIZE, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(QUEUE_CAPACITY),
                runnable -> {
                    Thread thread = new Thread(runnable, "workflow-run-" + seq.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
        this.watchdog = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "workflow-run-watchdog");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * 提交一次后台执行。
     *
     * @param runId     运行记录 ID，用于去重、取消与超时定位
     * @param task      执行体，异常需由执行体自行处理
     * @param onTimeout 整体超时回调（在超时看门狗线程执行）
     * @return 是否受理；队列满或同一记录已在执行时返回 false
     */
    public boolean submit(Long runId, Runnable task, Runnable onTimeout) {
        if (runId == null || task == null) {
            return false;
        }
        Job job = new Job();
        if (running.putIfAbsent(runId, job) != null) {
            return false;
        }
        Future<?> future;
        try {
            future = pool.submit(() -> {
                // 线程复用前清掉上一次取消/超时留下的中断标记，避免影响本次执行
                Thread.interrupted();
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log.error("工作流异步执行异常：runId={}", runId, e);
                } finally {
                    Thread.interrupted();
                    finish(runId, job);
                }
            });
        } catch (RejectedExecutionException e) {
            running.remove(runId, job);
            return false;
        }
        synchronized (job) {
            job.future = future;
            job.timeout = watchdog.schedule(() -> timeout(runId, job, onTimeout),
                    runTimeoutMs, TimeUnit.MILLISECONDS);
            // 任务可能在登记超时前已结束，此时立即撤销看门狗
            if (job.done) {
                job.timeout.cancel(false);
            }
        }
        return true;
    }

    /** 取消执行：中断执行线程并撤销超时看门狗，返回该运行是否处于执行中。 */
    public boolean cancel(Long runId) {
        Job job = runId == null ? null : running.get(runId);
        if (job == null || !running.remove(runId, job)) {
            return false;
        }
        synchronized (job) {
            job.done = true;
            if (job.timeout != null) {
                job.timeout.cancel(false);
            }
            if (job.future != null) {
                job.future.cancel(true);
            }
        }
        return true;
    }

    public boolean isRunning(Long runId) {
        return runId != null && running.containsKey(runId);
    }

    public int runningCount() {
        return running.size();
    }

    public long getRunTimeoutMs() {
        return runTimeoutMs;
    }

    @PreDestroy
    public void shutdown() {
        pool.shutdownNow();
        watchdog.shutdownNow();
    }

    private void finish(Long runId, Job job) {
        synchronized (job) {
            job.done = true;
            if (job.timeout != null) {
                job.timeout.cancel(false);
            }
        }
        running.remove(runId, job);
    }

    private void timeout(Long runId, Job job, Runnable onTimeout) {
        if (!running.remove(runId, job)) {
            return;
        }
        synchronized (job) {
            job.done = true;
            if (job.future != null) {
                job.future.cancel(true);
            }
        }
        log.warn("工作流执行超时，已中断：runId={}，超时阈值={}ms", runId, runTimeoutMs);
        if (onTimeout == null) {
            return;
        }
        try {
            onTimeout.run();
        } catch (RuntimeException e) {
            log.error("工作流超时回写失败：runId={}", runId, e);
        }
    }

    private static final class Job {
        private Future<?> future;
        private ScheduledFuture<?> timeout;
        private boolean done;
    }
}
