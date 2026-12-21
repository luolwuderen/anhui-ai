package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizReportTemplateVersion;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizReportTemplateVersionMapper extends BaseMapper<BizReportTemplateVersion> {

    List<BizReportTemplateVersion> selectByTemplate(@Param("templateId") Long templateId);

    BizReportTemplateVersion selectVersion(@Param("templateId") Long templateId,
                                           @Param("versionNo") String versionNo);
}
