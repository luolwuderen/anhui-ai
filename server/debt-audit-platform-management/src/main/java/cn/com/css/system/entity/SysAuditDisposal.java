package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计对象核查处置：按模块 + 操作对象唯一，记录处置状态、说明与处置人，供风险画像回显。
 */
@Data
@TableName("sys_audit_disposal")
public class SysAuditDisposal {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String module;
    private String target;
    private String status;
    private String remark;
    private String handler;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
}
