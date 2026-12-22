package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_project_candidate")
public class BizProjectCandidate {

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
    private String source;
    private Integer imported;
    private LocalDateTime createTime;
}
