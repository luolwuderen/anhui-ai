package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectDeleteResultVO;
import cn.com.css.biz.dto.ProjectImportRequest;
import cn.com.css.biz.dto.ProjectImportResultVO;
import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.biz.dto.ProjectOptionsVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectApproval;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.entity.BizProjectCandidate;
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.entity.BizProjectIncome;
import cn.com.css.biz.entity.BizProjectRecord;
import cn.com.css.biz.mapper.BizProjectApprovalMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectCandidateMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectIncomeMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRecordMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.ProjectExcelParser;
import cn.com.css.biz.service.ProjectService;
import cn.com.css.biz.service.RegionService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {

    private final BizProjectMapper projectMapper;
    private final BizProjectCandidateMapper candidateMapper;
    private final BizProjectArchiveMapper archiveMapper;
    private final BizProjectApprovalMapper approvalMapper;
    private final BizProjectIncomeMapper incomeMapper;
    private final BizProjectDeclareMapper declareMapper;
    private final BizProjectRecordMapper recordMapper;
    private final BizProjectFileMapper fileMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final ProjectExcelParser excelParser;
    private final RegionService regionService;

    @Override
    public PageResult<ProjectVO> page(PageQuery query, String keyword, String region, String regionCode,
                                      String batch, String unit, String projectType, String fundField) {
        Page<ProjectVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        RegionScope scope = resolveRegionScope(region, regionCode);
        IPage<ProjectVO> result = projectMapper.selectProjectPage(page, keyword, region,
                scope.codes(), scope.names(), batch, unit, projectType, fundField);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    private RegionScope resolveRegionScope(String region, String regionCode) {
        String code = StringUtils.hasText(regionCode) ? regionCode.trim() : null;
        if (code == null && StringUtils.hasText(region)) {
            code = regionService.resolveCode(region, null);
        }
        if (code == null) {
            return new RegionScope(null, null);
        }
        List<String> codes = regionService.scopeCodes(code);
        List<String> names = regionService.scopeNames(code);
        if (names.isEmpty()) {
            return new RegionScope(null, null);
        }
        return new RegionScope(codes, names);
    }

    private record RegionScope(List<String> codes, List<String> names) {
    }

    @Override
    public ProjectOptionsVO options() {
        List<BizProject> rows = projectMapper.selectDistinctOptions();
        ProjectOptionsVO vo = new ProjectOptionsVO();
        vo.setRegions(distinct(rows.stream().map(BizProject::getRegion).toList()));
        vo.setUnits(distinct(rows.stream().map(BizProject::getUnit).toList()));
        vo.setBatches(distinct(rows.stream().map(BizProject::getBatch).toList()));
        vo.setProjectTypes(distinct(rows.stream().map(BizProject::getProjectType).toList()));
        vo.setFundFields(distinct(rows.stream().map(BizProject::getFundField).toList()));
        return vo;
    }

    @Override
    public List<BizProjectCandidate> candidates() {
        LambdaQueryWrapper<BizProjectCandidate> wrapper = new LambdaQueryWrapper<BizProjectCandidate>()
                .eq(BizProjectCandidate::getImported, 0)
                .orderByAsc(BizProjectCandidate::getId);
        return candidateMapper.selectList(wrapper);
    }

    @Override
    public ProjectArchiveVO archive(Long projectId) {
        BizProject project = projectMapper.selectById(projectId);
        if (project == null || Objects.equals(project.getStatus(), 0)) {
            throw new BizException("项目不存在或已删除");
        }
        ProjectArchiveVO vo = new ProjectArchiveVO();
        vo.setId(project.getId());
        vo.setProjectName(project.getProjectName());
        vo.setProjectCode(project.getProjectCode());
        vo.setRegion(project.getRegion());
        vo.setUnit(project.getUnit());
        vo.setProjectType(project.getProjectType());
        vo.setFundField(project.getFundField());
        vo.setApplyAmount(project.getApplyAmount());

        BizProjectArchive archive = archiveMapper.selectById(projectId);
        if (archive != null) {
            vo.setDept(archive.getDept());
            vo.setInvestAmount(archive.getInvestAmount());
            vo.setBondTerm(archive.getBondTerm());
            vo.setBuildStatus(archive.getBuildStatus());
            vo.setStartDate(archive.getStartDate());
            vo.setAnnualCost(archive.getAnnualCost());
            vo.setCoverage(archive.getCoverage());
        }
        vo.setApprovals(approvalMapper.selectList(new LambdaQueryWrapper<BizProjectApproval>()
                .eq(BizProjectApproval::getProjectId, projectId)
                .orderByAsc(BizProjectApproval::getSort)));
        vo.setIncomes(incomeMapper.selectList(new LambdaQueryWrapper<BizProjectIncome>()
                .eq(BizProjectIncome::getProjectId, projectId)
                .orderByAsc(BizProjectIncome::getSort)));
        vo.setDeclares(declareMapper.selectList(new LambdaQueryWrapper<BizProjectDeclare>()
                .eq(BizProjectDeclare::getProjectId, projectId)
                .orderByAsc(BizProjectDeclare::getSort)));
        vo.setRecords(recordMapper.selectList(new LambdaQueryWrapper<BizProjectRecord>()
                .eq(BizProjectRecord::getProjectId, projectId)
                .orderByAsc(BizProjectRecord::getSort)));
        vo.setFiles(fileMapper.selectList(new LambdaQueryWrapper<BizProjectFile>()
                .eq(BizProjectFile::getProjectId, projectId)
                .orderByAsc(BizProjectFile::getSort)));
        return vo;
    }

    @Transactional
    @Override
    public ProjectImportResultVO importProjects(ProjectImportRequest request) {
        if (request.getProjects() == null || request.getProjects().isEmpty()) {
            throw new BizException("请至少选择 1 个待导入项目");
        }
        ProjectImportResultVO result = new ProjectImportResultVO();
        for (ProjectImportRow row : request.getProjects()) {
            if (Boolean.FALSE.equals(row.getValid())) {
                result.setSkipped(result.getSkipped() + 1);
                result.getSkippedNames().add(row.getProjectName() + "（" + row.getReason() + "）");
                continue;
            }
            String code = row.getProjectCode() == null ? "" : row.getProjectCode().trim();
            if (code.isEmpty() || projectCodeExists(code)) {
                result.setSkipped(result.getSkipped() + 1);
                result.getSkippedNames().add(row.getProjectName());
                continue;
            }
            BizProject project = new BizProject();
            project.setProjectCode(code);
            project.setProjectName(row.getProjectName());
            project.setRegion(row.getRegion());
            String regionCode = null;
            if (StringUtils.hasText(row.getRegionCode())) {
                regionCode = regionService.resolveCode(row.getRegionCode(), code);
            }
            if (regionCode == null) {
                regionCode = regionService.resolveCode(row.getRegion(), code);
            }
            project.setRegionCode(regionCode);
            project.setBatch(row.getBatch());
            project.setUnit(row.getUnit());
            project.setProjectType(row.getProjectType());
            project.setFundField(row.getFundField());
            project.setApplyAmount(row.getApplyAmount());
            project.setMaturity(33);
            project.setStatus(1);
            projectMapper.insert(project);
            markCandidateImported(code);
            result.setImported(result.getImported() + 1);
        }
        return result;
    }

    @Override
    public List<ProjectImportRow> parseExcel(MultipartFile file) {
        return excelParser.parse(file);
    }

    @Transactional
    @Override
    public ProjectDeleteResultVO deleteBatch(List<Long> ids) {
        List<Long> targets = ids == null ? List.of()
                : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (targets.isEmpty()) {
            throw new BizException("请先勾选要删除的项目");
        }
        Set<Long> bound = new LinkedHashSet<>(taskProjectMapper.selectBoundProjectIds(targets));
        ProjectDeleteResultVO result = new ProjectDeleteResultVO();
        for (Long id : targets) {
            if (bound.contains(id)) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            BizProject project = projectMapper.selectById(id);
            if (project == null) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            deleteArchive(id);
            projectMapper.deleteById(id);
            resetCandidateImported(project.getProjectCode());
            result.setDeleted(result.getDeleted() + 1);
        }
        return result;
    }

    private boolean projectCodeExists(String projectCode) {
        return projectMapper.selectCount(new LambdaQueryWrapper<BizProject>()
                .eq(BizProject::getProjectCode, projectCode)) > 0;
    }

    private void markCandidateImported(String projectCode) {
        BizProjectCandidate candidate = candidateMapper.selectOne(new LambdaQueryWrapper<BizProjectCandidate>()
                .eq(BizProjectCandidate::getProjectCode, projectCode)
                .last("limit 1"));
        if (candidate != null) {
            candidate.setImported(1);
            candidateMapper.updateById(candidate);
        }
    }

    private void resetCandidateImported(String projectCode) {
        BizProjectCandidate candidate = candidateMapper.selectOne(new LambdaQueryWrapper<BizProjectCandidate>()
                .eq(BizProjectCandidate::getProjectCode, projectCode)
                .last("limit 1"));
        if (candidate != null) {
            candidate.setImported(0);
            candidateMapper.updateById(candidate);
        }
    }

    private void deleteArchive(Long projectId) {
        archiveMapper.deleteById(projectId);
        approvalMapper.delete(new LambdaQueryWrapper<BizProjectApproval>().eq(BizProjectApproval::getProjectId, projectId));
        incomeMapper.delete(new LambdaQueryWrapper<BizProjectIncome>().eq(BizProjectIncome::getProjectId, projectId));
        declareMapper.delete(new LambdaQueryWrapper<BizProjectDeclare>().eq(BizProjectDeclare::getProjectId, projectId));
        recordMapper.delete(new LambdaQueryWrapper<BizProjectRecord>().eq(BizProjectRecord::getProjectId, projectId));
        fileMapper.delete(new LambdaQueryWrapper<BizProjectFile>().eq(BizProjectFile::getProjectId, projectId));
    }

    private List<String> distinct(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        values.stream().filter(value -> value != null && !value.isBlank()).forEach(result::add);
        return new ArrayList<>(result);
    }
}
