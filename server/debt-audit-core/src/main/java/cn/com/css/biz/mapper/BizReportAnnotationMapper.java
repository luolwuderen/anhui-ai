package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizReportAnnotation;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizReportAnnotationMapper extends BaseMapper<BizReportAnnotation> {

    List<BizReportAnnotation> selectMine(@Param("reportId") Long reportId, @Param("userId") Long userId);
}
