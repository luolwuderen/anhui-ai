package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectOptionsVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizProjectApprovalMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectCandidateMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectIncomeMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRecordMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.impl.ProjectServiceImpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ProjectServiceOptionsTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizProjectCandidateMapper candidateMapper;
    @Mock
    private BizProjectArchiveMapper archiveMapper;
    @Mock
    private BizProjectApprovalMapper approvalMapper;
    @Mock
    private BizProjectIncomeMapper incomeMapper;
    @Mock
    private BizProjectDeclareMapper declareMapper;
    @Mock
    private BizProjectRecordMapper recordMapper;
    @Mock
    private BizProjectFileMapper fileMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private ProjectExcelParser excelParser;
    @Mock
    private RegionService regionService;

    @Test
    @DisplayName("项目筛选项按字段去重并过滤空值，保持库中顺序")
    void shouldDeduplicateAndSkipBlankValues() {
        when(projectMapper.selectDistinctOptions()).thenReturn(List.of(
                project("城东区", "城东开发区管委会", "发行申报·2026年第3批次", "园区基础设施", "产业园区基础设施领域"),
                project("市本级", "市住建局", "需求申报·2026年第3批次", "保障性安居工程", "保障性安居领域"),
                project("城东区", "城东开发区管委会", "发行申报·2026年第3批次", "园区基础设施", "产业园区基础设施领域"),
                project(null, " ", "", null, "  ")
        ));

        ProjectOptionsVO options = service().options();

        assertThat(options.getRegions()).containsExactly("城东区", "市本级");
        assertThat(options.getUnits()).containsExactly("城东开发区管委会", "市住建局");
        assertThat(options.getBatches()).containsExactly("发行申报·2026年第3批次", "需求申报·2026年第3批次");
        assertThat(options.getProjectTypes()).containsExactly("园区基础设施", "保障性安居工程");
        assertThat(options.getFundFields()).containsExactly("产业园区基础设施领域", "保障性安居领域");
    }

    @Test
    @DisplayName("没有项目数据时各筛选项返回空列表")
    void shouldReturnEmptyOptionsWhenNoProjects() {
        when(projectMapper.selectDistinctOptions()).thenReturn(List.of());

        ProjectOptionsVO options = service().options();

        assertThat(options.getRegions()).isEmpty();
        assertThat(options.getUnits()).isEmpty();
        assertThat(options.getBatches()).isEmpty();
        assertThat(options.getProjectTypes()).isEmpty();
        assertThat(options.getFundFields()).isEmpty();
    }

    private ProjectService service() {
        return new ProjectServiceImpl(projectMapper, candidateMapper, archiveMapper, approvalMapper, incomeMapper,
                declareMapper, recordMapper, fileMapper, taskProjectMapper, excelParser, regionService, null);
    }

    private BizProject project(String region, String unit, String batch, String projectType, String fundField) {
        BizProject project = new BizProject();
        project.setRegion(region);
        project.setUnit(unit);
        project.setBatch(batch);
        project.setProjectType(projectType);
        project.setFundField(fundField);
        return project;
    }
}
