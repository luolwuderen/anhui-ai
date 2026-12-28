package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.service.impl.ProjectServiceImpl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceRegionFilterTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private RegionService regionService;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectService = new ProjectServiceImpl(projectMapper, null, null, null, null,
                null, null, null, null, null, regionService, null);
    }

    @Test
    @DisplayName("传入区划编码时展开下级编码与历史名称，不再使用单条区划精确匹配")
    @SuppressWarnings("unchecked")
    void shouldExpandRegionScope() {
        when(regionService.scopeCodes("340100")).thenReturn(List.of("340100", "340102"));
        when(regionService.scopeNames("340100")).thenReturn(List.of("合肥市", "瑶海区"));
        when(projectMapper.selectProjectPage(any(IPage.class), any(), any(), any(), any(),
                any(), any(), any(), any())).thenAnswer(invocation -> {
            Page<ProjectVO> page = invocation.getArgument(0);
            page.setRecords(List.of());
            page.setTotal(0);
            return page;
        });

        projectService.page(new cn.com.css.common.api.PageQuery(), null, "合肥市", "340100",
                null, null, null, null);

        ArgumentCaptor<List<String>> codesCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> namesCaptor = ArgumentCaptor.forClass(List.class);
        verify(projectMapper).selectProjectPage(any(IPage.class), isNull(), eq("合肥市"),
                codesCaptor.capture(), namesCaptor.capture(), isNull(), isNull(), isNull(), isNull());
        assertThat(codesCaptor.getValue()).containsExactly("340100", "340102");
        assertThat(namesCaptor.getValue()).containsExactly("合肥市", "瑶海区");
    }
}
