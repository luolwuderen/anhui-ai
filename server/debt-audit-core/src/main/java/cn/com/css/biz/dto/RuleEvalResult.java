package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RuleEvalResult {

    public static final String PASS = "PASS";
    public static final String FAIL = "FAIL";
    public static final String INSUFFICIENT = "INSUFFICIENT";

    private boolean passed;
    private String conclusion;
    private String message;
    private List<String> missingVariables = new ArrayList<>();

    public static RuleEvalResult pass(String message) {
        RuleEvalResult result = new RuleEvalResult();
        result.setPassed(true);
        result.setConclusion(PASS);
        result.setMessage(message);
        return result;
    }

    public static RuleEvalResult fail(String message) {
        RuleEvalResult result = new RuleEvalResult();
        result.setPassed(false);
        result.setConclusion(FAIL);
        result.setMessage(message);
        return result;
    }

    public static RuleEvalResult insufficient(List<String> missing, String message) {
        RuleEvalResult result = new RuleEvalResult();
        result.setPassed(false);
        result.setConclusion(INSUFFICIENT);
        result.setMissingVariables(missing);
        result.setMessage(message);
        return result;
    }
}
