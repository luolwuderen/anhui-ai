package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizAuditReportItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizAuditReportItemMapper extends BaseMapper<BizAuditReportItem> {

    List<BizAuditReportItem> selectByReport(@Param("reportId") Long reportId);
}
