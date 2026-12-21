package cn.com.css.open.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放接口调用日志（T11-13）：记录应用、租户、路径、状态与耗时，超期按参数保留天数清理。
 */
@Data
@TableName("sys_open_api_log")
public class SysOpenApiLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String appKey;
    private Long tenantId;
    private String method;
    private String path;
    private Integer status;
    private Integer durationMs;
    private String ip;
    private LocalDateTime createTime;
}
