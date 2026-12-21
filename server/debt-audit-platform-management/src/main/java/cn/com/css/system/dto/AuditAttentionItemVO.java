package cn.com.css.system.dto;

import lombok.Data;

/**
 * 阈值命中项：命中状态、当前值与阈值条件，以及前端可直接执行的明细动作。
 */
@Data
public class AuditAttentionItemVO {

    /** 命中项标识：failRate / denied / night / frequent / failedLogin / export */
    private String key;
    /** 关注级别：high / medium / info */
    private String level;
    private boolean hit;
    private String title;
    private long value;
    /** 当前值与阈值口径说明 */
    private String condition;
    private String hint;
    /** 明细动作：FILTER_RESULT / FILTER_DENIED / FILTER_OPERATOR / FILTER_KEYWORD / LOGIN_CHECK / NONE */
    private String action;
    private String actionParam;
    private String actionLabel;
}
