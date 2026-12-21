package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 文档解析服务返回的结构化结果（T04-03/04/05/06/07）。
 * 字段均可为空，由调用方按需兜底；blocks / tables / seals 保留原始结构供后续向量化与评审引用。
 */
@Data
public class DocumentParseResult {

    private Integer pageCount;
    private Integer tableCount;
    private Integer stampCount;
    private Integer textLength;
    private BigDecimal confidence;
    private String text;
    private List<Map<String, Object>> blocks;
    private List<Map<String, Object>> tables;
    private List<Map<String, Object>> seals;
    /** 印章检测状态：CONFIGURED / DISABLED / FAILED，旧解析结果可能为空 */
    private String sealStatus;
    /** 服务端返回的原始 JSON，落库留痕 */
    private String rawJson;
}
