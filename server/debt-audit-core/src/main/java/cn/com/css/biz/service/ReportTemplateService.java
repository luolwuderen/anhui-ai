package cn.com.css.biz.service;

import cn.com.css.biz.dto.ReportTemplateCreateRequest;
import cn.com.css.biz.dto.ReportTemplateRenameRequest;
import cn.com.css.biz.dto.ReportTemplateSaveRequest;
import cn.com.css.biz.dto.ReportTemplateVO;
import cn.com.css.biz.dto.ReportTemplateVersionVO;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ReportTemplateService {

    List<ReportTemplateVO> list();

    ReportTemplateVO detail(Long id);

    ReportTemplateVO create(ReportTemplateCreateRequest request);

    ReportTemplateVO rename(Long id, ReportTemplateRenameRequest request);

    /**
     * 保存模板：版本号自动 +0.1，并写入版本快照；已生成报告使用自身快照，不受本次修改影响。
     */
    ReportTemplateVO save(Long id, ReportTemplateSaveRequest request);

    List<ReportTemplateVersionVO> versions(Long id);

    /**
     * 版本回溯：以历史版本内容生成新版本，保留原有版本链，不覆盖历史。
     */
    ReportTemplateVO rollback(Long id, Long versionId);

    String importContent(MultipartFile file);
}
