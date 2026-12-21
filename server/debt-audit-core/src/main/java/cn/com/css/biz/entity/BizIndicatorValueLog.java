package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_indicator_value_log")
public class BizIndicatorValueLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long valueId;
    private Integer roundNo;
    private String beforeValue;
    private String afterValue;
    private String reason;
    private String operator;
    private LocalDateTime createTime;
}
