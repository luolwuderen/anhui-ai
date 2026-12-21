package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReportStatsVO {

    private long total;
    private long draft;
    private long finalized;
    private long archived;
    private long caseCount;
}
