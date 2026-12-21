package cn.com.css.system.dto;

import lombok.Data;

/**
 * 操作人分模块聚合：用于归纳账号主要操作模块与集中度。
 */
@Data
public class AuditOperatorModuleRowVO {

    private String username;
    private String module;
    private long num;
}
