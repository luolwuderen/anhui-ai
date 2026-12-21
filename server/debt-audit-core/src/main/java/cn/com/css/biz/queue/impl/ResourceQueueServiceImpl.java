package cn.com.css.biz.queue.impl;

import cn.com.css.biz.dto.ResourceQueueVO;
import cn.com.css.biz.queue.ResourceQueueService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * {@link ResourceQueueService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ResourceQueueServiceImpl implements ResourceQueueService {

    private static final Logger log = LoggerFactory.getLogger(ResourceQueueService.class);


    private static final List<String> TYPES = List.of(TYPE_PARSE, TYPE_MODEL, TYPE_RULE);
    private static final Map<String, String> TYPE_NAMES = Map.of(
            TYPE_PARSE, "解析", TYPE_MODEL, "模型", TYPE_RULE, "规则");
    private static final Map<String, String> CONCURRENCY_KEYS = Map.of(
            TYPE_PARSE, "resource.queue.parse.concurrency",
            TYPE_MODEL, "resource.queue.model.concurrency",
            TYPE_RULE, "resource.queue.rule.concurrency");
    private static final Map<String, String> CAPACITY_KEYS = Map.of(
            TYPE_PARSE, "resource.queue.parse.capacity",
            TYPE_MODEL, "resource.queue.model.capacity",
            TYPE_RULE, "resource.queue.rule.capacity");
    private static final Map<String, Integer> DEFAULT_CONCURRENCY = Map.of(
            TYPE_PARSE, 2, TYPE_MODEL, 10, TYPE_RULE, 4);
    private static final Map<String, Integer> DEFAULT_CAPACITY = Map.of(
            TYPE_PARSE, 20, TYPE_MODEL, 50, TYPE_RULE, 30);
    private static final int CONCURRENCY_MIN = 1;
    private static final int CONCURRENCY_MAX = 50;
    private static final int CAPACITY_MIN = 1;
    private static final int CAPACITY_MAX = 500;
    private static final int WAIT_MIN = 0;
    private static final int WAIT_MAX = 30_000;
    private static final int DEFAULT_WAIT_MS = 3_000;
    private static final String KEY_ENABLED = "resource.queue.enabled";
    private static final String KEY_WAIT_MS = "resource.queue.wait_ms";

    private static final List<String> PARAM_KEYS = List.of(
            KEY_ENABLED, KEY_WAIT_MS,
            CONCURRENCY_KEYS.get(TYPE_PARSE), CAPACITY_KEYS.get(TYPE_PARSE),
            CONCURRENCY_KEYS.get(TYPE_MODEL), CAPACITY_KEYS.get(TYPE_MODEL),
            CONCURRENCY_KEYS.get(TYPE_RULE), CAPACITY_KEYS.get(TYPE_RULE));

    private final SysParamMapper paramMapper;
    private final Map<String, Slot> slots = new ConcurrentHashMap<>();

    @Override
    public <T> T execute(String type, Supplier<T> action) {
        Config config = config();
        if (!config.enabled()) {
            return action.get();
        }
        Slot slot = slot(type);
        slot.ensureConcurrency(config.concurrency(type));
        acquire(type, slot, config);
        try {
            T result = action.get();
            slot.completed.incrementAndGet();
            return result;
        } finally {
            slot.release();
        }
    }

    @Override
    public List<ResourceQueueVO> stats() {
        Config config = config();
        List<ResourceQueueVO> list = new ArrayList<>();
        for (String type : TYPES) {
            Slot slot = slot(type);
            ResourceQueueVO vo = new ResourceQueueVO();
            vo.setType(type);
            vo.setTypeName(TYPE_NAMES.get(type));
            vo.setEnabled(config.enabled());
            vo.setConcurrency(config.concurrency(type));
            vo.setCapacity(config.capacity(type));
            vo.setActive(slot.active());
            vo.setWaiting(slot.waiting.get());
            vo.setRejected(slot.rejected.get());
            vo.setCompleted(slot.completed.get());
            vo.setWaitMs(config.waitMs());
            list.add(vo);
        }
        return list;
    }

    private void acquire(String type, Slot slot, Config config) {
        if (slot.tryAcquire()) {
            return;
        }
        int capacity = config.capacity(type);
        String name = TYPE_NAMES.get(type);
        int queued = slot.waiting.incrementAndGet();
        try {
            if (queued > capacity) {
                slot.rejected.incrementAndGet();
                throw new BizException(429, name + "资源队列已满（排队上限 " + capacity + "），请稍后重试");
            }
            if (!slot.tryAcquire(config.waitMs())) {
                slot.rejected.incrementAndGet();
                throw new BizException(429, name + "资源队列繁忙（已等待 " + config.waitMs() + " 毫秒），请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            slot.rejected.incrementAndGet();
            throw new BizException(429, name + "资源队列等待被中断，请稍后重试");
        } finally {
            slot.waiting.decrementAndGet();
        }
    }

    private Slot slot(String type) {
        return slots.computeIfAbsent(type, key -> new Slot());
    }

    private Config config() {
        Map<String, String> values = readParams();
        boolean enabled = boolValue(values.get(KEY_ENABLED), true);
        int waitMs = clamp(intValue(values.get(KEY_WAIT_MS), DEFAULT_WAIT_MS), WAIT_MIN, WAIT_MAX);
        Map<String, Integer> concurrency = new HashMap<>();
        Map<String, Integer> capacity = new HashMap<>();
        for (String type : TYPES) {
            concurrency.put(type, clamp(intValue(values.get(CONCURRENCY_KEYS.get(type)),
                    DEFAULT_CONCURRENCY.get(type)), CONCURRENCY_MIN, CONCURRENCY_MAX));
            capacity.put(type, clamp(intValue(values.get(CAPACITY_KEYS.get(type)),
                    DEFAULT_CAPACITY.get(type)), CAPACITY_MIN, CAPACITY_MAX));
        }
        return new Config(enabled, waitMs, concurrency, capacity);
    }

    private Map<String, String> readParams() {
        Map<String, String> values = new HashMap<>();
        try {
            List<SysParam> params = paramMapper.selectParams(PARAM_KEYS);
            if (params != null) {
                for (SysParam param : params) {
                    if (param.getParamKey() != null && param.getParamValue() != null) {
                        values.put(param.getParamKey(), param.getParamValue().trim());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("资源队列参数读取失败，回落默认值：{}", e.getMessage());
        }
        return values;
    }

    private int intValue(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            log.warn("资源队列参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
            return fallback;
        }
    }

    private boolean boolValue(String raw, boolean fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        if ("true".equalsIgnoreCase(raw) || "1".equals(raw.trim())) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw) || "0".equals(raw.trim())) {
            return false;
        }
        log.warn("资源队列开关参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
        return fallback;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private record Config(boolean enabled, int waitMs,
                          Map<String, Integer> concurrency, Map<String, Integer> capacity) {

        int concurrency(String type) {
            return concurrency.getOrDefault(type, 1);
        }

        int capacity(String type) {
            return capacity.getOrDefault(type, 1);
        }
    }

    /** 单类资源队列的并发额度与运行统计。 */
    private static final class Slot {

        private final AtomicInteger waiting = new AtomicInteger(0);
        private final AtomicLong rejected = new AtomicLong(0);
        private final AtomicLong completed = new AtomicLong(0);
        private int concurrency;
        private int permits;

        /** 调整并发额度：已运行任务不受影响，减少额度时新任务等待已有任务释放。 */
        synchronized void ensureConcurrency(int target) {
            if (target == concurrency) {
                return;
            }
            permits += target - concurrency;
            concurrency = target;
            notifyAll();
        }

        synchronized boolean tryAcquire() {
            if (permits > 0) {
                permits--;
                return true;
            }
            return false;
        }

        synchronized boolean tryAcquire(long waitMs) throws InterruptedException {
            long deadline = System.currentTimeMillis() + waitMs;
            while (permits <= 0) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    return false;
                }
                wait(remaining);
            }
            permits--;
            return true;
        }

        synchronized void release() {
            permits++;
            notifyAll();
        }

        synchronized int active() {
            return Math.max(0, concurrency - permits);
        }
    }
}
