package cn.com.css.open.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放应用展示（T11-13）：密钥只回显哈希状态，不返回明文。
 */
@Data
public class OpenAppVO {

    private Long id;
    private String appKey;
    private String appName;
    private Long tenantId;
    private String tenantName;
    private Integer status;
    /** 应用单独设置的额度，空表示回落参数默认值 */
    private Integer rateLimitQps;
    /** 当前生效额度（应用额度为空取参数默认值） */
    private Integer effectiveRateLimit;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime lastAccessTime;
}
