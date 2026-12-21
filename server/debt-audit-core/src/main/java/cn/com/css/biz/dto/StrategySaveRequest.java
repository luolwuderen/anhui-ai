package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class StrategySaveRequest {

    private String name;
    private List<String> analysisTypes = new ArrayList<>();
    private String fundField;
    private List<String> projectTypes = new ArrayList<>();
    private String status;
    private String remark;
    private List<Long> ruleIds = new ArrayList<>();
}
