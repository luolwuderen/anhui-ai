package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对接调度锁：多副本部署时按业务类型抢占，持锁超过租期后允许其他实例接管。
 */
@Data
@TableName("biz_sync_lock")
public class BizSyncLock {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizType;
    private LocalDateTime lockedAt;
    private String lockedBy;
}
