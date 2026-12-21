package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RuleTestResultVO {

    private boolean passed;
    private String conclusion;
    private String message;
    private List<String> missingVariables = new ArrayList<>();
    private long durationMs;
    private boolean syntaxOk = true;
}
