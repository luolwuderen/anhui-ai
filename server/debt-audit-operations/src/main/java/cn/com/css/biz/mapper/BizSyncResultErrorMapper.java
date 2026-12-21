package cn.com.css.biz.mapper;

import cn.com.css.biz.entity.BizSyncResultError;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizSyncResultErrorMapper extends BaseMapper<BizSyncResultError> {

    /** 失败且尚未成功回传的轮次项目ID，用于「仅重推失败明细」。 */
    List<Long> selectRetryableRunProjectIds(@Param("limit") int limit);

    long countRetryable();
}
