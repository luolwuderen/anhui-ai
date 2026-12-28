package cn.com.css.biz.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizTaskProjectMapper {

    void insertBatch(@Param("taskId") Long taskId, @Param("projectIds") List<Long> projectIds);

    /** 动态归集使用主键幂等写入，避免同一项目在并发事件中重复加入。 */
    void insertIgnoreBatch(@Param("taskId") Long taskId, @Param("projectIds") List<Long> projectIds);

    void deleteByTaskId(@Param("taskId") Long taskId);

    List<Long> selectProjectIds(@Param("taskId") Long taskId);

    List<Long> selectBoundProjectIds(@Param("ids") List<Long> ids);
}
