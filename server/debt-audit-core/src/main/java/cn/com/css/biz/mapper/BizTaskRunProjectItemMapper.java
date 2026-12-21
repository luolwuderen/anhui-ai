package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizTaskRunProjectItemMapper extends BaseMapper<BizTaskRunProjectItem> {

    List<BizTaskRunProjectItem> selectByRunProject(@Param("runProjectId") Long runProjectId);

    List<BizTaskRunProjectItem> selectByRunId(@Param("runId") Long runId);
}
