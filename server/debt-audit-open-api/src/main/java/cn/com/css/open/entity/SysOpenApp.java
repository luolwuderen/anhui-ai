package cn.com.css.open.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放应用（T11-13）：第三方接入凭据，绑定租户与限流额度。
 *
 * <p>密钥只保存 SHA-256 哈希，明文仅在创建与重置时一次性返回。
 */
@Data
@TableName("sys_open_app")
public class SysOpenApp {

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String appKey;
    private String appSecretHash;
    private String appName;
    /** 绑定租户：调用时按该租户取数 */
    private Long tenantId;
    /** 0 停用 1 启用 */
    private Integer status;
    /** 每个限流窗口允许的请求数，空则回落参数默认值 */
    private Integer rateLimitQps;
    private String remark;
    private Long createBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private LocalDateTime lastAccessTime;
}
