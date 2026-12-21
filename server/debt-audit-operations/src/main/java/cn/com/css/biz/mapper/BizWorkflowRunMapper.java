package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.dto.WorkflowLastRunVO;
import cn.com.css.biz.entity.BizWorkflowRun;

import java.util.List;

public interface BizWorkflowRunMapper extends BaseMapper<BizWorkflowRun> {

    /** 每个工作流的最近运行时间与运行次数。 */
    List<WorkflowLastRunVO> selectLastRuns();
}
