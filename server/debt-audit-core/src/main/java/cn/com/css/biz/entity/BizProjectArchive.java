package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("biz_project_archive")
public class BizProjectArchive {

    @TableId
    private Long projectId;
    private String dept;
    private BigDecimal investAmount;
    private String bondTerm;
    private String buildStatus;
    private String startDate;
    private String planFinishDate;
    private String annualCost;
    private String coverage;
    private Integer capitalFlag;
    private BigDecimal capitalAmount;
    private BigDecimal capitalRatio;
    private BigDecimal issuedAmount;
    private BigDecimal fundUsageRatio;
}
