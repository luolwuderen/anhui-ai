package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 操作人行为基线画像列表：区间整体基线 + 按偏离分倒序的 TOP 账号。
 */
@Data
public class AuditOperatorBaselineListVO {

    private String rangeLabel;
    private AuditBaselineVO baseline;
    private long candidateCount;
    private long highCount;
    private long mediumCount;
    private List<AuditOperatorBaselineVO> operators;
    private String note;
}
