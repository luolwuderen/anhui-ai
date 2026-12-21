package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotStatsVO;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

public interface BizPilotBatchMapper extends BaseMapper<BizPilotBatch> {

    @DataScope(table = "biz_task")
    IPage<PilotBatchVO> selectPilotPage(IPage<PilotBatchVO> page,
                                        @Param("keyword") String keyword,
                                        @Param("status") String status);

    @DataScope(table = "biz_task")
    PilotStatsVO selectPilotStats();

    int countByNo(@Param("batchNo") String batchNo);

    int countByNoPrefix(@Param("prefix") String prefix);
}
