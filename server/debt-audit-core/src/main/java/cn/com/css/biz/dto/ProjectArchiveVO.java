package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizProjectApproval;
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.entity.BizProjectIncome;
import cn.com.css.biz.entity.BizProjectRecord;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 项目一户式：基本信息 + 前期准备 + 收支预算 + 本次申报 + 附件
 */
@Data
public class ProjectArchiveVO {

    private Long id;
    private String projectName;
    private String projectCode;
    private String region;
    private String unit;
    private String dept;
    private String projectType;
    private String fundField;
    private BigDecimal investAmount;
    private BigDecimal applyAmount;
    private String bondTerm;
    private String buildStatus;
    private String startDate;
    private String annualCost;
    private String coverage;

    private List<BizProjectApproval> approvals;
    private List<BizProjectIncome> incomes;
    private List<BizProjectDeclare> declares;
    private List<BizProjectRecord> records;
    private List<BizProjectFile> files;
}
