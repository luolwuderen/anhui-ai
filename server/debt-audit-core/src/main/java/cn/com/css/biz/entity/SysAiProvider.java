package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 供应商接入配置（DeepSeek / Qwen）：平台级配置，不参与租户行级隔离。
 * API Key 以 SM4 密文保存，读取时由 {@code AiKeyCipher} 解密。
 */
@Data
@TableName("sys_ai_provider")
public class SysAiProvider {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private String providerName;
    private String baseUrl;
    private String apiKeyCipher;
    private String fastModel;
    private String mainModel;
    private String reviewModel;
    private Integer enabled;
    private String remark;
    private LocalDateTime updateTime;
}
