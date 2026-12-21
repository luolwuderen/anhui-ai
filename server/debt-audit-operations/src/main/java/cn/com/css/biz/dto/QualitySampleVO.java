package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class QualitySampleVO {

    private Long id;
    private String sampleNo;
    private Long batchId;
    private String batchNo;
    private String batchName;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String dim;
    private Integer itemSort;
    private String aiConclusion;
    private String humanConclusion;
    private Integer consistent;
    private String sampleType;
    private String status;
    private String diffReason;
    private String sampleBy;
    private LocalDateTime sampleTime;
    private String reviewer;
    private LocalDateTime reviewTime;
    private String remark;
    private LocalDateTime createTime;
}
