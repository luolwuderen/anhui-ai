package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 服务接入配置（文档解析 / 解析小模型 / 文本向量 / 向量检索库）：平台级配置，不参与租户行级隔离。
 * API Key 以 SM4 密文保存，读取时由 {@code AiKeyCipher} 解密；留空表示服务无需鉴权。
 */
@Data
@TableName("sys_ai_service")
public class SysAiService {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String serviceCode;
    private String serviceName;
    private String baseUrl;
    private String apiKeyCipher;
    private String configJson;
    private Integer enabled;
    private String remark;
    private LocalDateTime updateTime;
}
