package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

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

    public static final String ANA_COMPLETENESS = "COMPLETENESS";
    public static final String ANA_NECESSITY = "NECESSITY";
    public static final String ANA_FEASIBILITY = "FEASIBILITY";
    public static final String ANA_MATURITY = "MATURITY";
    public static final String ANA_ECONOMY = "ECONOMY";
    public static final String ANA_RATIONALITY = "RATIONALITY";
    public static final String ANA_COMPLIANCE = "COMPLIANCE";

    /** 分析类型展示与校验顺序，严格对应当前规则模型的七类分析维度。 */
    public static final List<String> ANALYSIS_TYPES = List.of(
            ANA_COMPLETENESS, ANA_NECESSITY, ANA_FEASIBILITY, ANA_MATURITY,
            ANA_ECONOMY, ANA_RATIONALITY, ANA_COMPLIANCE);

    @TableId(type = IdType.AUTO)
    private Long id;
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
