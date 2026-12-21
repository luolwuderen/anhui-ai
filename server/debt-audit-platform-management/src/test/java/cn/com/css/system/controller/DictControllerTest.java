package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.service.DictService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DictControllerTest {

    @Mock
    private SysDictItemMapper dictItemMapper;

    @Mock
    private DictService dictService;

    private DictController dictController;

    @BeforeEach
    void setUp() {
        dictController = new DictController(dictItemMapper, dictService);
    }

    @Test
    @DisplayName("批量查询按分类分组，并保留无字典项的分类为空列表")
    void shouldGroupBatchResultByTypeCode() {
        when(dictItemMapper.selectListWithTenantFallback(any())).thenReturn(List.of(
                item("task_exec_mode", "AUTO", "自动执行"),
                item("task_exec_mode", "TIMER", "定时执行"),
                item("task_publish_status", "DRAFT", "草稿")
        ));

        Result<Map<String, List<SysDictItem>>> result = dictController.batch(
                "task_exec_mode,task_publish_status,review_flow");

        assertThat(result.getCode()).isZero();
        assertThat(result.getData()).containsOnlyKeys("task_exec_mode", "task_publish_status", "review_flow");
        assertThat(result.getData().get("task_exec_mode"))
                .extracting(SysDictItem::getCode)
                .containsExactly("AUTO", "TIMER");
        assertThat(result.getData().get("task_publish_status"))
                .extracting(SysDictItem::getName)
                .containsExactly("草稿");
        assertThat(result.getData().get("review_flow")).isEmpty();
    }

    @Test
    @DisplayName("分类参数去重并忽略空白项")
    void shouldTrimAndDistinctTypeCodes() {
        when(dictItemMapper.selectListWithTenantFallback(any())).thenReturn(List.of(
                item("task_exec_mode", "AUTO", "自动执行")
        ));

        Result<Map<String, List<SysDictItem>>> result = dictController.batch(" task_exec_mode ,, task_exec_mode ");

        assertThat(result.getData()).containsOnlyKeys("task_exec_mode");
        assertThat(result.getData().get("task_exec_mode")).hasSize(1);
    }

    @Test
    @DisplayName("分类参数为空时直接返回空结果，不查库")
    void shouldSkipQueryWhenNoTypeCodes() {
        Result<Map<String, List<SysDictItem>>> result = dictController.batch(" , ");

        assertThat(result.getData()).isEmpty();
        verify(dictItemMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("单分类查询返回该分类下的字典项")
    void shouldListItemsByTypeCode() {
        when(dictItemMapper.selectListWithTenantFallback(any())).thenReturn(List.of(
                item("review_flow", "STANDARD", "标准评审流程（默认）"),
                item("review_flow", "SIMPLE", "简化流程")
        ));

        Result<List<SysDictItem>> result = dictController.list("review_flow");

        assertThat(result.getData()).extracting(SysDictItem::getCode)
                .containsExactly("STANDARD", "SIMPLE");
        verify(dictItemMapper).selectListWithTenantFallback(any());
    }

    private SysDictItem item(String typeCode, String code, String name) {
        SysDictItem item = new SysDictItem();
        item.setTypeCode(typeCode);
        item.setCode(code);
        item.setName(name);
        item.setSort(1);
        item.setStatus(1);
        return item;
    }
}
