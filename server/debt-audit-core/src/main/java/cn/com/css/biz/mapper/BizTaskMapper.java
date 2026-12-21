package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

public interface BizTaskMapper extends BaseMapper<BizTask> {

    @DataScope(table = "biz_task")
    IPage<TaskVO> selectTaskPage(IPage<TaskVO> page,
                                 @Param("keyword") String keyword,
                                 @Param("publishStatus") String publishStatus);

    /**
     * 执行监控列表：仅已发布 / 已停用任务，附带最近一轮执行结果与人工复核数量。
     */
    @DataScope(table = "biz_task")
    IPage<ExecTaskVO> selectExecPage(IPage<ExecTaskVO> page,
                                     @Param("keyword") String keyword,
                                     @Param("publishStatus") String publishStatus,
                                     @Param("execStatus") String execStatus);
}
