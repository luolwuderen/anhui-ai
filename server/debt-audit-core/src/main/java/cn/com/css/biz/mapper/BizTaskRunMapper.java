package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizTaskRun;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizTaskRunMapper extends BaseMapper<BizTaskRun> {

    BizTaskRun selectLatest(@Param("taskId") Long taskId);

    int selectMaxRound(@Param("taskId") Long taskId);

    List<BizTaskRun> selectByTask(@Param("taskId") Long taskId);
}
