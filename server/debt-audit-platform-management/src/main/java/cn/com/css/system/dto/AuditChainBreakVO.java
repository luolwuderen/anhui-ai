package cn.com.css.system.dto;

import lombok.Data;

/**
 * 哈希链断点：定位到具体日志，给出断点类型与本条记录实际/应然的上一条哈希，供人工核查与下钻。
 */
@Data
public class AuditChainBreakVO {

    private Long id;
    private String createTime;
    private String username;
    private String module;
    private String action;
    private String target;
    private String result;
    private String ip;
    /** 断点类型：CHAIN 链式断开 / GENESIS 首条缺少创世哈希。 */
    private String breakType;
    private String breakTypeLabel;
    /** 日志中记录的上一条哈希。 */
    private String prevHash;
    /** 依据链式关系应然的上一条哈希（首条为 GENESIS）。 */
    private String expectedHash;
    /** 本条日志的哈希。 */
    private String hash;
}
