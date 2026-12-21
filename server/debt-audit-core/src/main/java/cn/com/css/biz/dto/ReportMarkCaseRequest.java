package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReportMarkCaseRequest {

    private String caseTitle;
    private Long kbId;
    private List<String> maskCodes;
}
