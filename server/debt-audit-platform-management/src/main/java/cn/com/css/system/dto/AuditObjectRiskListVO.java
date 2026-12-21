package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 操作对象风险画像列表：按风险分倒序的 TOP 对象，附高低风险数量与评分口径说明。
 */
@Data
public class AuditObjectRiskListVO {

    private String rangeLabel;
    private int candidateCount;
    private long highCount;
    private long mediumCount;
    private List<AuditObjectRiskVO> objects;
    private String note;
}
