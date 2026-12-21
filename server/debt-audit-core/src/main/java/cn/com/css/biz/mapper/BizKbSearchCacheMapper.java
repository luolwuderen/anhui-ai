package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizKbSearchCache;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface BizKbSearchCacheMapper extends BaseMapper<BizKbSearchCache> {

    /** L2 命中后累加命中次数，供缓存看板展示 */
    int touch(@Param("cacheKey") String cacheKey, @Param("now") LocalDateTime now);

    /** 清理过期缓存，避免表持续膨胀 */
    int deleteExpired(@Param("now") LocalDateTime now);
}
