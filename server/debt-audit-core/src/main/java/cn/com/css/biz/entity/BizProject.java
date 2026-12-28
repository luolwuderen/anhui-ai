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
    /** 材料完整度百分比；未登记必传材料时为空。 */
    private Integer materialCompleteness;
    /** 债券期限文本，例如“20 年（含建设期 2 年）”。 */
    private String bondTerm;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
