package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 版本发布记录：PENDING 待复核 / SUCCESS 成功 / FAILED 失败。
 */
@Data
@TableName("sys_release_record")
public class SysReleaseRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String version;
    private String env;
    private String publisher;
    private String content;
    private String status;
    private String rollbackFrom;
    private LocalDateTime publishTime;
    private LocalDateTime createTime;
}
