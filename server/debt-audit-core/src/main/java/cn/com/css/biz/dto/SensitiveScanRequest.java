package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class SensitiveScanRequest {

    private String text;

    /** 可选：关联解析任务，命中结果落库留痕 */
    private Long parseTaskId;
}
