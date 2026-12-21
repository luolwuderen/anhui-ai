package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.DictItemRequest;
import cn.com.css.system.dto.DictTypeRequest;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.entity.SysDictType;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.mapper.SysDictTypeMapper;
import cn.com.css.system.service.impl.DictServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DictServiceTest {

    @Mock
    private SysDictTypeMapper typeMapper;

    @Mock
    private SysDictItemMapper itemMapper;

    private DictService dictService;

    @BeforeEach
    void setUp() {
        dictService = new DictServiceImpl(typeMapper, itemMapper);
    }

    @Test
    @DisplayName("字典编码重复时不允许新建分类")
    void shouldRejectDuplicateTypeCode() {
        when(typeMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> dictService.createType(typeRequest("role_status", "角色状态")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("字典编码已存在");
        verify(typeMapper, never()).insert(any(SysDictType.class));
    }

    @Test
    @DisplayName("分类下已有字典项时不允许修改编码")
    void shouldRejectChangingTypeCodeWithItems() {
        when(typeMapper.selectById(1L)).thenReturn(type(1L, "role_status"));
        when(typeMapper.selectCount(any())).thenReturn(0L);
        when(itemMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> dictService.updateType(1L, typeRequest("role_state", "角色状态")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可修改编码");
    }

    @Test
    @DisplayName("分类下已有字典项时不允许删除分类")
    void shouldRejectDeletingTypeWithItems() {
        when(typeMapper.selectById(1L)).thenReturn(type(1L, "role_status"));
        when(itemMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> dictService.deleteType(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先删除该分类下的字典项");
        verify(typeMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("所属分类不存在时不允许新建字典项")
    void shouldRejectCreatingItemWithoutType() {
        when(typeMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> dictService.createItem(itemRequest("role_status", "1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("字典分类不存在");
        verify(itemMapper, never()).insert(any(SysDictItem.class));
    }

    @Test
    @DisplayName("同分类下字典项编码唯一")
    void shouldRejectDuplicateItemCode() {
        when(typeMapper.selectCount(any())).thenReturn(1L);
        when(itemMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> dictService.createItem(itemRequest("role_status", "1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("字典项编码已存在");
    }

    @Test
    @DisplayName("新建字典项补齐排序与启用状态")
    void shouldCreateItemWithDefaults() {
        when(typeMapper.selectCount(any())).thenReturn(1L);
        when(itemMapper.selectCount(any())).thenReturn(0L);

        DictItemRequest request = itemRequest("role_status", "1");
        request.setSort(null);
        request.setStatus(null);
        dictService.createItem(request);

        verify(itemMapper).insert(org.mockito.ArgumentMatchers.<SysDictItem>argThat(item ->
                Integer.valueOf(0).equals(item.getSort())
                        && Integer.valueOf(1).equals(item.getStatus())
                        && "role_status".equals(item.getTypeCode())));
    }

    @Test
    @DisplayName("字典项不存在时删除给出明确提示")
    void shouldRejectDeletingMissingItem() {
        when(itemMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> dictService.deleteItem(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("字典项不存在");
    }

    private DictTypeRequest typeRequest(String code, String name) {
        DictTypeRequest request = new DictTypeRequest();
        request.setCode(code);
        request.setName(name);
        return request;
    }

    private DictItemRequest itemRequest(String typeCode, String code) {
        DictItemRequest request = new DictItemRequest();
        request.setTypeCode(typeCode);
        request.setCode(code);
        request.setName("启用");
        return request;
    }

    private SysDictType type(Long id, String code) {
        SysDictType type = new SysDictType();
        type.setId(id);
        type.setCode(code);
        type.setName(code);
        type.setStatus(1);
        return type;
    }
}
