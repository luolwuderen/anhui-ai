package cn.com.css.open.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开放接口幂等记录（T11-13）：写接口按「应用 + requestId」唯一，重复提交返回首次结果。
 */
@Data
@TableName("sys_open_idempotent")
public class SysOpenIdempotent {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String appKey;
    private String requestId;
    private String api;
    private Long resultId;
    private LocalDateTime createTime;
}
