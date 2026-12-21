package cn.com.css.biz.queue;

import cn.com.css.biz.dto.ResourceQueueVO;
import cn.com.css.biz.queue.impl.ResourceQueueServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@ExtendWith(MockitoExtension.class)
class ResourceQueueServiceTest {

    @Mock
    private SysParamMapper paramMapper;

    private ResourceQueueService service;

    @BeforeEach
    void setUp() {
        service = new ResourceQueueServiceImpl(paramMapper);
    }

    @Test
    @DisplayName("关闭隔离后直接放行且统计标记未启用")
    void shouldBypassWhenDisabled() {
        stubParams("resource.queue.enabled", "false");

        String result = service.execute(ResourceQueueService.TYPE_PARSE, () -> "done");

        assertThat(result).isEqualTo("done");
        assertThat(service.stats()).hasSize(3).allMatch(vo -> !vo.isEnabled());
    }

    @Test
    @DisplayName("参数缺失或非法时回落默认并夹取越界值")
    void shouldFallbackAndClampIllegalParams() {
        stubParams("resource.queue.parse.concurrency", "abc",
                "resource.queue.parse.capacity", "0",
                "resource.queue.wait_ms", "999999");

        service.execute(ResourceQueueService.TYPE_PARSE, () -> "ok");

        ResourceQueueVO parse = find(ResourceQueueService.TYPE_PARSE);
        assertThat(parse.getConcurrency()).isEqualTo(2);
        assertThat(parse.getCapacity()).isEqualTo(1);
        assertThat(parse.getWaitMs()).isEqualTo(30_000);
        assertThat(parse.getCompleted()).isEqualTo(1);
        assertThat(parse.getActive()).isZero();
    }

    @Test
    @DisplayName("并发占满且等待超时返回 429 并累计拒绝")
    void shouldRejectWhenWaitingTimeout() throws Exception {
        stubParams("resource.queue.parse.concurrency", "1",
                "resource.queue.parse.capacity", "1",
                "resource.queue.wait_ms", "0");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> holder = pool.submit(() -> service.execute(ResourceQueueService.TYPE_PARSE, () -> {
                started.countDown();
                await(release);
                return "holder";
            }));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> service.execute(ResourceQueueService.TYPE_PARSE, () -> "overflow"))
                    .isInstanceOf(BizException.class)
                    .hasMessageContaining("解析资源队列繁忙")
                    .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(429));

            release.countDown();
            assertThat(holder.get(2, TimeUnit.SECONDS)).isEqualTo("holder");
            ResourceQueueVO parse = find(ResourceQueueService.TYPE_PARSE);
            assertThat(parse.getRejected()).isEqualTo(1);
            assertThat(parse.getCompleted()).isEqualTo(1);
            assertThat(parse.getActive()).isZero();
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("排队人数超过上限立即拒绝，不占用等待窗口")
    void shouldRejectWhenWaitingBeyondCapacity() throws Exception {
        stubParams("resource.queue.parse.concurrency", "1",
                "resource.queue.parse.capacity", "1",
                "resource.queue.wait_ms", "5000");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> holder = pool.submit(() -> service.execute(ResourceQueueService.TYPE_PARSE, () -> {
                started.countDown();
                await(release);
                return "holder";
            }));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();

            Future<String> queued = pool.submit(() ->
                    service.execute(ResourceQueueService.TYPE_PARSE, () -> "queued"));
            waitUntil(() -> find(ResourceQueueService.TYPE_PARSE).getWaiting() == 1);

            assertThatThrownBy(() -> service.execute(ResourceQueueService.TYPE_PARSE, () -> "overflow"))
                    .isInstanceOf(BizException.class)
                    .hasMessageContaining("解析资源队列已满")
                    .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(429));

            release.countDown();
            assertThat(queued.get(5, TimeUnit.SECONDS)).isEqualTo("queued");
            assertThat(find(ResourceQueueService.TYPE_PARSE).getCompleted()).isEqualTo(2);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    private ResourceQueueVO find(String type) {
        return service.stats().stream()
                .filter(vo -> type.equals(vo.getType()))
                .findFirst()
                .orElseThrow();
    }

    private void stubParams(String... pairs) {
        List<SysParam> params = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            SysParam param = new SysParam();
            param.setParamKey(pairs[i]);
            param.setParamValue(pairs[i + 1]);
            params.add(param);
        }
        when(paramMapper.selectParams(anyList())).thenReturn(params);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("等待队列状态超时");
            }
            Thread.sleep(20);
        }
    }

    private interface BooleanSupplier {
        boolean getAsBoolean();
    }
}
