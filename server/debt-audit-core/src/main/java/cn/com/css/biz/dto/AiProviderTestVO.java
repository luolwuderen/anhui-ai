package cn.com.css.biz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 连通性测试结果：只反映单次探测，不写用量、不占配额。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiProviderTestVO {

    private String provider;
    private String model;
    private boolean success;
    private long latencyMs;
    private String message;
}
