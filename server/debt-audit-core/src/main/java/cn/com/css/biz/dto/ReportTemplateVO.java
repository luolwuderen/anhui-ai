package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportTemplateVO {

    private Long id;
    private String name;
    private String version;
    private Integer status;
    private String updatedBy;
    private LocalDateTime updateTime;
    private String contentHtml;
    private String configJson;
}
