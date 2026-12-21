package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 外部系统对接配置（平台级）：一体化债务系统的地址、鉴权、超时与开关。
 * 密钥以 SM4 密文保存，读取时由 {@code IntegrationSecretCipher} 解密。
 */
@Data
@TableName("sys_integration")
public class SysIntegration {

    /** 一体化债务系统对接编码 */
    public static final String CODE_DEBT = "integrated_debt";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String baseUrl;
    private String authType;
    private String appKey;
    private String appSecretCipher;
    private Integer timeoutMs;
    private Integer batchSize;
    private Integer enabled;
    private String remark;
    private LocalDateTime updateTime;
}
