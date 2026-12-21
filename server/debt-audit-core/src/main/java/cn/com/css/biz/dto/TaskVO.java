package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskVO {

    private Long id;
    private String name;
    private String batch;
    private String execMode;
    private String publishStatus;
    private String execStatus;
    private Integer projectCount;
    private String execRound;
    private Long workflowId;
    private LocalDateTime createTime;
}
