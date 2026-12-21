package cn.com.css.system.dto;

import lombok.Data;

/**
 * 区间对比：当前区间与上一等长区间按模块、操作人对比，用于定位新出现的异常来源。
 */
@Data
public class AuditCompareVO {

    private String rangeLabel;
    private String previousRangeLabel;
    private AuditCompareSectionVO modules;
    private AuditCompareSectionVO operators;
    private String note;
}
