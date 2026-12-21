package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志详情：字段快照 + 与前后记录的哈希链式关系，仅做关系比对，不复算内容哈希。
 */
@Data
public class AuditLogDetailVO {

    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String target;
    private String result;
    private String detail;
    private String ip;
    private String prevHash;
    private String hash;
    private LocalDateTime createTime;
    private Long prevId;
    private Long nextId;
    private boolean genesis;
    private boolean prevMatches;
    private Boolean nextMatches;
    private String status;
    private String note;
}
