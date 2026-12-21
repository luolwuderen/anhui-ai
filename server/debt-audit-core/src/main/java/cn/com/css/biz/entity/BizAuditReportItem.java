package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_audit_report_item")
public class BizAuditReportItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reportId;
    private Integer sort;
    private String dim;
    private String ruleCode;
    private String ruleDesc;
    private String aiConclusion;
    private String aiBasis;
    private String aiSummary;
    private String confirmConclusion;
    private String confirmOpinion;
    private Integer confirmed;
    private String riskLevel;
    private String traceJson;
    private String locationFile;
    private String locationField;
    private LocalDateTime createTime;
}
