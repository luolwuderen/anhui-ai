package cn.com.css.biz.service.impl;

import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.service.RegionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskProjectAutoCollectorTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private RegionService regionService;

    @Test
    void shouldAppendOnlyScopeMatchedAndMissingProjects() {
        TaskProjectAutoCollector service = new ServiceBuilder().build();
        BizTask task = task(3L, "{\"scope\":{\"batch\":\"三十五期\"}}", 1);

        when(projectMapper.selectBatchIds(any())).thenReturn(List.of(
                project(21L, "三十五期", "340100"),
                project(22L, "其他批次", "340200"),
                project(23L, "三十五期", "340100")));
        when(taskProjectMapper.selectProjectIds(3L))
                .thenReturn(List.of(21L))
                .thenReturn(List.of(21L, 23L));

        TaskProjectAutoCollector.CollectResult result =
                service.collectDetailed(task, List.of(21L, 22L, 23L));

        assertThat(result.matchedIds()).containsExactly(21L, 23L);
        assertThat(result.addedIds()).containsExactly(23L);
        verify(taskProjectMapper).insertIgnoreBatch(3L, List.of(23L));
        verify(taskMapper).updateById(any(BizTask.class));
    }

    @Test
    void shouldKeepFixedListWhenScopeMissing() {
        TaskProjectAutoCollector service = new ServiceBuilder().build();
        BizTask task = task(5L, "{\"projMode\":\"import\"}", 11);
        when(taskProjectMapper.selectProjectIds(5L)).thenReturn(List.of(99L));

        List<Long> matched = service.collectForProjectEvent(task, List.of(99L, 100L));

        assertThat(matched).containsExactly(99L);
        verify(projectMapper, never()).selectBatchIds(any());
        verify(taskProjectMapper, never()).insertIgnoreBatch(any(), any());
    }

    @Test
    void shouldNotAppendWhenCustomSqlActive() {
        TaskProjectAutoCollector service = new ServiceBuilder().build();
        String config = "{\"scope\":{\"batch\":\"三十五期\",\"sqlOn\":true,\"sql\":\"SELECT * FROM proj\"}}";
        BizTask task = task(3L, config, 5);
        when(taskProjectMapper.selectProjectIds(3L)).thenReturn(List.of(21L));

        List<Long> matched = service.collectForProjectEvent(task, List.of(21L, 23L));

        assertThat(matched).containsExactly(21L);
        verify(projectMapper, never()).selectBatchIds(any());
        verify(taskProjectMapper, never()).insertIgnoreBatch(any(), any());
    }

    @Test
    void shouldMatchRegionByExpandedCodes() {
        TaskProjectAutoCollector service = new ServiceBuilder().build();
        BizTask task = task(16L, "{\"scope\":{\"regionCode\":\"340000\",\"batch\":\"三十五期\"}}", 1);
        when(regionService.scopeCodes("340000")).thenReturn(List.of("340000", "340100"));
        when(projectMapper.selectBatchIds(any())).thenReturn(List.of(
                project(21L, "三十五期", "340100")));
        when(taskProjectMapper.selectProjectIds(16L)).thenReturn(List.of());

        List<Long> matched = service.collectForProjectEvent(task, List.of(21L));

        assertThat(matched).containsExactly(21L);
        verify(taskProjectMapper).insertIgnoreBatch(eq(16L), eq(List.of(21L)));
    }

    private BizProject project(Long id, String batch, String regionCode) {
        BizProject project = new BizProject();
        project.setId(id);
        project.setBatch(batch);
        project.setRegionCode(regionCode);
        project.setRegion("合肥市");
        project.setStatus(1);
        return project;
    }

    private BizTask task(Long id, String configJson, Integer count) {
        BizTask task = new BizTask();
        task.setId(id);
        task.setConfigJson(configJson);
        task.setProjectCount(count);
        return task;
    }

    private final class ServiceBuilder {
        TaskProjectAutoCollector build() {
            return new TaskProjectAutoCollector(projectMapper, taskProjectMapper, taskMapper,
                    regionService, new ObjectMapper());
        }
    }
}
