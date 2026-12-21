package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReportTemplateCreateRequest {

    private String name;
    private String contentHtml;
    private String configJson;
}
