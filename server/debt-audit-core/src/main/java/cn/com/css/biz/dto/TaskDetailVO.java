package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class TaskDetailVO {

    private Long id;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private Integer projectCount;
    private String remark;
    private String configJson;
    private Long workflowId;
    private List<Long> projectIds = new ArrayList<>();
}
