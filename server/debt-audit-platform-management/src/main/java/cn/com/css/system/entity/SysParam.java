package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_param")
public class SysParam {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String paramKey;
    private String paramName;
    private String paramValue;
    private String defaultValue;
    private String paramType;
    private String category;
    private String remark;
    private LocalDateTime updateTime;
}
