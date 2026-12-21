package cn.com.css.biz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 对接连通性测试结果：只读探测一次待评审项目分页。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class IntegrationTestVO {

    private boolean success;
    private long latencyMs;
    private String message;
    private String requestId;
}
