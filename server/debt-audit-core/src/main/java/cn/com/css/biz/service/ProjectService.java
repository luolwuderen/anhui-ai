package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectDeleteResultVO;
import cn.com.css.biz.dto.ProjectImportRequest;
import cn.com.css.biz.dto.ProjectImportResultVO;
import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.biz.dto.ProjectOptionsVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.entity.BizProjectCandidate;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProjectService {

    PageResult<ProjectVO> page(PageQuery query, String keyword, String region, String regionCode,
        String batch, String unit, String projectType, String fundField);

    /**
     * 项目范围筛选项：区划、申报单位、批次、项目类型、资金投向领域均取自项目库。
     */
    ProjectOptionsVO options();

    /**
     * 一体化债务模块推送的待评审项目（尚未导入项目库）。
     */
    List<BizProjectCandidate> candidates();

    /**
     * 项目一户式：基本信息 + 前期准备 + 收支预算 + 本次申报 + 附件。
     */
    ProjectArchiveVO archive(Long projectId);

    /**
     * 导入项目：按项目编码去重，已存在的项目跳过。
     */
    ProjectImportResultVO importProjects(ProjectImportRequest request);

    /**
     * 解析 Excel / CSV 项目清单，仅返回预览与校验结果，不落库。
     */
    List<ProjectImportRow> parseExcel(MultipartFile file);

    /**
     * 批量删除项目：已被任务引用的项目跳过，删除后候选池可重新导入。
     */
    ProjectDeleteResultVO deleteBatch(List<Long> ids);
}
