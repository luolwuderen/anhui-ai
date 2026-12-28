package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_dept_seal_log")
public class SysDeptSealLog {

    public static final String ACTION_UPLOAD = "UPLOAD";
    public static final String ACTION_REPLACE = "REPLACE";
    public static final String ACTION_REMOVE = "REMOVE";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deptId;
    private String action;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
