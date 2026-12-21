package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_acceptance_case")
public class SysAcceptanceCase {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String caseNo;
    private String module;
    private String name;
    private String steps;
    private String expected;
    private String result;
    private String executor;
    private LocalDateTime executeTime;
    private String defectLevel;
    private String remark;
    private LocalDateTime updateTime;
    private LocalDateTime createTime;
}
