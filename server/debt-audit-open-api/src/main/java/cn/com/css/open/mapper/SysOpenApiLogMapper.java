package cn.com.css.open.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.open.entity.SysOpenApiLog;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface SysOpenApiLogMapper extends BaseMapper<SysOpenApiLog> {

    /** 超期调用日志清理，保留近 N 天。 */
    int deleteBefore(@Param("before") LocalDateTime before);
}
