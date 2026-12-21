package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReportTemplateSaveRequest {

    private String contentHtml;
    private String configJson;
    private String changeNote;
}
