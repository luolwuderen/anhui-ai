package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模型调用用量：按场景/模型记账，支撑配额预算与 T09-16 用量看板。
 */
@Data
@TableName("biz_ai_usage")
public class BizAiUsage {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scene;
    private Long projectId;
    private String model;
    private Integer degradeLevel;
    private Integer success;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer reasoningTokens;
    private Integer totalTokens;
    private Long latencyMs;
    private String errorCode;
    private LocalDateTime createTime;
}
