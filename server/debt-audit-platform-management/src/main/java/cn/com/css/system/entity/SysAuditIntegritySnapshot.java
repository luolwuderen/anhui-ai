package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 哈希链完整性校验快照：保存每次留存时的校验口径、状态与断点，用于完整性趋势回看。
 */
@Data
@TableName("sys_audit_integrity_snapshot")
public class SysAuditIntegritySnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long total;
    private Long checked;
    private Long linkedCount;
    private Long brokenCount;
    private Long firstBrokenId;
    private String breakIds;
    private Boolean genesisOk;
    private Boolean limited;
    private String status;
    private LocalDateTime checkedAt;
    private String operator;
}
