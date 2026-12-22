package cn.com.css.biz.mapper;

import cn.com.css.biz.entity.BizReviewerRegion;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface BizReviewerRegionMapper extends BaseMapper<BizReviewerRegion> {

    int countAssignableUser(@Param("userId") Long userId, @Param("tenantId") Long tenantId);
}
