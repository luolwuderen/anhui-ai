package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.ExecProjectVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.entity.BizProject;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizProjectMapper extends BaseMapper<BizProject> {

    IPage<ProjectVO> selectProjectPage(IPage<ProjectVO> page,
                                       @Param("keyword") String keyword,
                                       @Param("region") String region,
                                       @Param("regionCodes") List<String> regionCodes,
                                       @Param("regionNames") List<String> regionNames,
                                       @Param("batch") String batch,
                                       @Param("unit") String unit,
                                       @Param("projectType") String projectType,
                                       @Param("fundField") String fundField);

    List<BizProject> selectDistinctOptions();

    /**
     * 执行工作台项目清单：任务项目 + 最近一轮的执行状态与进度。
     */
    List<ExecProjectVO> selectRunProjects(@Param("taskId") Long taskId);
}
