package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.biz.entity.BizAuditReportPdf;
import org.apache.ibatis.annotations.Param;

public interface BizAuditReportPdfMapper extends BaseMapper<BizAuditReportPdf> {

    /**
     * 下载留痕：累加导出次数并记录最近导出时间（不触碰 PDF 正文，避免重复写入大字段）。
     */
    int markExported(@Param("reportId") Long reportId);

    /**
     * 只取签章与摘要元数据，避免详情接口加载 PDF 大字段。
     */
    BizAuditReportPdf selectMeta(@Param("reportId") Long reportId);
}
