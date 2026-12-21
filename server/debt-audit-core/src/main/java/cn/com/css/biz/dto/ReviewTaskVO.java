package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReviewTaskVO {

    private Long taskId;
    private String taskName;
    private Long runId;
    private Integer roundNo;
    private Integer totalCount;
    private Integer pendingCount;
    private Integer doingCount;
    private Integer doneCount;
}
