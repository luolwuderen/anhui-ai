package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.dto.PilotProjectVO;
import cn.com.css.biz.entity.BizPilotProject;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizPilotProjectMapper extends BaseMapper<BizPilotProject> {

    List<PilotProjectVO> selectByBatch(@Param("batchId") Long batchId);

    List<BizPilotProject> selectRowsByBatch(@Param("batchId") Long batchId);
}
