package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportDetailVO {

    private ReportVO report;
    private String contentHtml;
    private java.util.List<ReportItemVO> items;
    private java.util.List<ReportAnnotationVO> annotations;
    private LocalDateTime generatedTime;
}
