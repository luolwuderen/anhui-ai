package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_compliance_item")
public class SysComplianceItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String category;
    private String clauseNo;
    private String requirement;
    private String checkMethod;
    private String result;
    private String level;
    private String evidence;
    private String rectifyStatus;
    private String owner;
    private String operator;
    private LocalDateTime updateTime;
}
