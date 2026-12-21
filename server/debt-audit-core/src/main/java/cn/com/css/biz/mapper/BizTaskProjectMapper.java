package cn.com.css.biz.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizTaskProjectMapper {

    void insertBatch(@Param("taskId") Long taskId, @Param("projectIds") List<Long> projectIds);

    void deleteByTaskId(@Param("taskId") Long taskId);

    List<Long> selectProjectIds(@Param("taskId") Long taskId);

    List<Long> selectBoundProjectIds(@Param("ids") List<Long> ids);
}
