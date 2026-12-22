package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_project")
public class BizProject {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String projectCode;
    private String projectName;
    private String region;
    private String regionCode;
    private String batch;
    private String unit;
    private String projectType;
    private String fundField;
    private BigDecimal applyAmount;
    private Integer maturity;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
