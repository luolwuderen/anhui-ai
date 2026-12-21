package cn.com.css.biz.queue;

import cn.com.css.biz.dto.ResourceQueueVO;

import java.util.List;
import java.util.function.Supplier;

/**
 * 资源队列（T11-06）：按解析 / 模型 / 规则三类负载拆分并发额度，互不挤占。
 * 并发与排队上限在 sys_param 运行时读取，缺失或非法回落默认并告警，越界夹取；
 * 并发变化在下一次提交时自动调整 permit，排队人数超限或等待超时按 429 拒绝形成背压。
 */
public interface ResourceQueueService {

    public static final String TYPE_PARSE = "PARSE";

    public static final String TYPE_MODEL = "MODEL";

    public static final String TYPE_RULE = "RULE";

    /** 在指定资源队列内执行：未启用直接放行；排队超限或等待超时抛 429。 */
    <T> T execute(String type, Supplier<T> action);

    /** 当前三类队列的实时状态。 */
    List<ResourceQueueVO> stats();
}
