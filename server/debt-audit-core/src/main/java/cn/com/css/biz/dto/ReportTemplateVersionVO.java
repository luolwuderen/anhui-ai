package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportTemplateVersionVO {

    private Long id;
    private Long templateId;
    private String versionNo;
    private String changeNote;
    private String createdBy;
    private String createdName;
    private LocalDateTime createTime;
    private String contentHtml;
}
