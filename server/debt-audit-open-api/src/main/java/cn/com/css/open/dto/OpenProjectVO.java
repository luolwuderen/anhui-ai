package cn.com.css.open.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 开放接口项目视图（T11-13）：只暴露项目基本信息，不含内部审批与文件明细。
 */
@Data
public class OpenProjectVO {

    private Long id;
    private String projectCode;
    private String projectName;
    private String region;
    private String batch;
    private String unit;
    private String projectType;
    private String fundField;
    private BigDecimal applyAmount;
    private Integer materialCompleteness;
    private String bondTerm;
    private Integer status;
    private LocalDateTime createTime;
}
