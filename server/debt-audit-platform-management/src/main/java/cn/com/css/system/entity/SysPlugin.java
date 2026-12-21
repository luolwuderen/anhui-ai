package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_plugin")
public class SysPlugin {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String purpose;
    private String version;
    private String fileName;
    private Long fileSize;
    private String sm3;
    private String signature;
    private String storagePath;
    private Integer downloadCount;
    private Integer status;
    private String installTip;
    private LocalDateTime updateTime;
    private LocalDateTime createTime;
}
