package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 资源队列实时状态（T11-06）：按解析 / 模型 / 规则拆分后的并发、排队与拒绝情况。
 */
@Data
public class ResourceQueueVO {

    /** 队列类型：PARSE / MODEL / RULE */
    private String type;

    /** 队列名称 */
    private String typeName;

    /** 是否启用隔离 */
    private boolean enabled;

    /** 并发上限 */
    private int concurrency;

    /** 排队上限 */
    private int capacity;

    /** 运行中任务数 */
    private int active;

    /** 排队中任务数 */
    private int waiting;

    /** 累计拒绝数 */
    private long rejected;

    /** 累计完成数 */
    private long completed;

    /** 最长等待时间（毫秒） */
    private long waitMs;
}
