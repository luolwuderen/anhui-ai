package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizKbLib;
import org.apache.ibatis.annotations.Param;

public interface BizKbLibMapper extends BaseMapper<BizKbLib> {

    /** 更新库级切片策略，参数允许为空以恢复「沿用全局」 */
    int updateSliceStrategy(@Param("id") Long id,
                            @Param("sliceStrategy") String sliceStrategy,
                            @Param("sliceConfig") String sliceConfig);
}
