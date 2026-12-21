package cn.com.css.open.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 开放接口创建审核任务结果（T11-13）：duplicated=true 表示命中幂等，返回首次创建的任务。
 */
@Data
@AllArgsConstructor
public class OpenTaskCreateVO {

    private Long taskId;
    private String taskName;
    private String requestId;
    private boolean duplicated;
}
