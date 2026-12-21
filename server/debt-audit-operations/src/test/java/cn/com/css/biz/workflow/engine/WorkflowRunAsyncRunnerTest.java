package cn.com.css.biz.workflow.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowRunAsyncRunnerTest {

    @Test
    @DisplayName("提交执行：任务在后台线程完成并自动注销")
    void submitRunsTaskInBackgroundAndDeregisters() throws Exception {
        WorkflowRunAsyncRunner runner = new WorkflowRunAsyncRunner(60_000L);
        try {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> threadName = new AtomicReference<>();
            boolean accepted = runner.submit(1L, () -> {
                threadName.set(Thread.currentThread().getName());
                done.countDown();
            }, () -> {
            });

            assertThat(accepted).isTrue();
            assertThat(done.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(threadName.get()).startsWith("workflow-run-");
            awaitDeregistered(runner, 1L);
            assertThat(runner.isRunning(1L)).isFalse();
        } finally {
            runner.shutdown();
        }
    }

    @Test
    @DisplayName("重复提交：同一运行记录只允许一个执行任务")
    void submitRejectsDuplicateRunId() throws Exception {
        WorkflowRunAsyncRunner runner = new WorkflowRunAsyncRunner(60_000L);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        try {
            assertThat(runner.submit(2L, () -> {
                started.countDown();
                await(release);
            }, () -> {
            })).isTrue();
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

            assertThat(runner.submit(2L, () -> {
            }, () -> {
            })).isFalse();
            assertThat(runner.runningCount()).isEqualTo(1);
        } finally {
            release.countDown();
            runner.shutdown();
        }
    }

    @Test
    @DisplayName("取消执行：中断后台线程并撤销超时回调")
    void cancelInterruptsTaskAndSkipsTimeout() throws Exception {
        WorkflowRunAsyncRunner runner = new WorkflowRunAsyncRunner(120L);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        AtomicBoolean timeoutFired = new AtomicBoolean(false);
        try {
            runner.submit(3L, () -> {
                started.countDown();
                try {
                    Thread.sleep(5_000L);
                } catch (InterruptedException e) {
                    interrupted.countDown();
                }
            }, () -> timeoutFired.set(true));
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

            assertThat(runner.cancel(3L)).isTrue();
            assertThat(runner.isRunning(3L)).isFalse();
            assertThat(interrupted.await(3, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(200L);
            assertThat(timeoutFired).isFalse();
        } finally {
            runner.shutdown();
        }
    }

    @Test
    @DisplayName("整体超时：回调触发并中断执行线程")
    void timeoutInterruptsTaskAndFiresCallback() throws Exception {
        WorkflowRunAsyncRunner runner = new WorkflowRunAsyncRunner(80L);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        CountDownLatch timeout = new CountDownLatch(1);
        try {
            runner.submit(4L, () -> {
                started.countDown();
                try {
                    Thread.sleep(5_000L);
                } catch (InterruptedException e) {
                    interrupted.countDown();
                }
            }, timeout::countDown);
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

            assertThat(timeout.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(interrupted.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(runner.isRunning(4L)).isFalse();
        } finally {
            runner.shutdown();
        }
    }

    private void awaitDeregistered(WorkflowRunAsyncRunner runner, Long runId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3_000L;
        while (runner.isRunning(runId) && System.currentTimeMillis() < deadline) {
            Thread.sleep(10L);
        }
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
