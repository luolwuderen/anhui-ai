package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizRuleOcrItem;
import cn.com.css.biz.entity.BizRuleSealItem;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
public class RuleSaveRequest {

    private String code;
    private String name;
    private String analysisType;
    private Long categoryId;
    private String ruleType;
    private String l1;
    private String l2;
    private String content;
    private String description;
    private String projectType;
    private String fundField;
    private String batchVer;
    private String owner;
    private Integer isKey;
    private String status;
    private String expression;
    private String aiSystemPrompt;
    private String aiUserPrompt;
    private Integer aiRetry;
    private BigDecimal aiMinConfidence;
    private String sealDocScope;
    private BigDecimal sealMinConfidence;
    private Integer sealTiltMax;
    private Integer sealCoverMax;
    private Integer sealOcr;
    private Integer sealPos;
    private Integer sealAbn;
    private Integer sealOrder;
    private String remark;
    private String changeNote;
    private List<BizRuleSealItem> sealItems = new ArrayList<>();
    private List<BizRuleOcrItem> ocrItems = new ArrayList<>();
    private Map<String, Object> sampleData = new LinkedHashMap<>();
}
