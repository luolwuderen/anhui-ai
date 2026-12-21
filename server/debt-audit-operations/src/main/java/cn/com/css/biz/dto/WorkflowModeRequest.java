package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 编排模式切换请求：DAG（图形编排）/ STEP（有序步骤编排）。
 */
@Data
public class WorkflowModeRequest {

    private String mode;
}
