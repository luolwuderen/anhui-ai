package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 审计自定义异常规则：指标 + 比较符 + 阈值，评估时对区间指标逐条判定。
 */
@Data
@TableName("sys_audit_rule")
public class SysAuditRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String metric;
    private String comparator;
    private BigDecimal threshold;
    private Boolean enabled;
    private String createdBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
