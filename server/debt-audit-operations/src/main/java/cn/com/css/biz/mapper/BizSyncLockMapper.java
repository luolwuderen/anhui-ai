package cn.com.css.biz.mapper;

import cn.com.css.biz.entity.BizSyncLock;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface BizSyncLockMapper extends BaseMapper<BizSyncLock> {

    /** 抢占调度锁：无锁行或已过租期时写入当前实例标识。 */
    int acquire(@Param("bizType") String bizType, @Param("owner") String owner,
                @Param("now") LocalDateTime now, @Param("expireBefore") LocalDateTime expireBefore);

    /** 释放自己持有的锁，未持有时不影响其他实例。 */
    int release(@Param("bizType") String bizType, @Param("owner") String owner);
}
