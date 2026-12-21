package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据备份记录：RUNNING 进行中 / SUCCESS 成功 / FAILED 失败。
 */
@Data
@TableName("sys_backup_record")
public class SysBackupRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private LocalDateTime backupTime;
    private String type;
    private String size;
    private String duration;
    private String status;
    private String location;
    private String operator;
    private String remark;
    private LocalDateTime createTime;
}
