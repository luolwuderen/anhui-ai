package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_rule")
public class BizRule {

    public static final String TYPE_CODE = "CODE";
    public static final String TYPE_AI = "AI";
    public static final String TYPE_SEAL = "SEAL";

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_EFFECTIVE = "EFFECTIVE";
    public static final String STATUS_DISABLED = "DISABLED";
    public static final String STATUS_ARCHIVED = "ARCHIVED";

    public static final String ANA_CONSISTENCY = "CONSISTENCY";
    public static final String ANA_COMPLIANCE = "COMPLIANCE";
    public static final String ANA_RATIONALITY = "RATIONALITY";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String analysisType;
    private String ruleType;
    private String l1;
    private String l2;
    private String content;
    private String description;
    private String projectType;
    private String fundField;
    private String batchVer;
    private String versionNo;
    private String owner;
    private Integer isKey;
    private String status;
    private String expression;
    private Integer exprTested;
    private LocalDateTime exprTestTime;
    private String exprTestResult;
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
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
