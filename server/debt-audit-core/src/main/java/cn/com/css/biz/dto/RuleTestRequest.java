package cn.com.css.biz.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class RuleTestRequest {

    private String expression;
    private Map<String, Object> sampleData = new LinkedHashMap<>();
}
