package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.dto.AuditViewSaveRequest;
import cn.com.css.system.dto.AuditViewVO;
import cn.com.css.system.entity.SysAuditView;
import cn.com.css.system.mapper.AuditViewMapper;
import cn.com.css.system.service.impl.AuditViewServiceImpl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

@ExtendWith(MockitoExtension.class)
class AuditViewServiceTest {

    @Mock
    private AuditViewMapper auditViewMapper;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AuditViewServiceImpl auditViewService;

    @Test
    @DisplayName("保存默认视图时取消其他默认并生成条件摘要")
    void shouldCreateDefaultView() {
        when(auditViewMapper.selectCount(any())).thenReturn(0L);
        when(auditViewMapper.insert(any(SysAuditView.class))).thenAnswer(invocation -> {
            SysAuditView entity = invocation.getArgument(0);
            entity.setId(7L);
            return 1;
        });

        AuditViewSaveRequest request = new AuditViewSaveRequest();
        request.setName(" 失败核查 ");
        request.setKeyword("登录");
        request.setModule("用户管理");
        request.setResult("FAIL");
        request.setStartDate("2026-12-01");
        request.setEndDate("2026-12-13");
        request.setDefaultView(true);

        AuditViewVO vo = auditViewService.create(request);

        assertThat(vo.getId()).isEqualTo(7L);
        assertThat(vo.getName()).isEqualTo("失败核查");
        assertThat(vo.getDefaultView()).isTrue();
        assertThat(vo.getStartDate()).isEqualTo("2026-12-01");
        assertThat(vo.getConditionText()).contains("关键字「登录」").contains("结果 失败")
                .contains("2026-12-01 至 2026-12-13");

        ArgumentCaptor<SysAuditView> captor = ArgumentCaptor.forClass(SysAuditView.class);
        verify(auditViewMapper).insert(captor.capture());
        assertThat(captor.getValue().getStartDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(captor.getValue().getCreateBy()).isNotBlank();
        verify(auditViewMapper).update(any(SysAuditView.class), any(Wrapper.class));
        verify(auditService).record(eq("审计工作台"), eq("保存检索视图"), eq("失败核查"), eq("SUCCESS"),
                contains("关键字「登录」"));
    }

    @Test
    @DisplayName("名称重复与日期倒置均拒绝保存")
    void shouldRejectInvalidView() {
        when(auditViewMapper.selectCount(any())).thenReturn(1L);

        AuditViewSaveRequest duplicated = new AuditViewSaveRequest();
        duplicated.setName("失败核查");
        assertThatThrownBy(() -> auditViewService.create(duplicated))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在");

        AuditViewSaveRequest reversed = new AuditViewSaveRequest();
        reversed.setName("区间视图");
        reversed.setStartDate("2026-12-13");
        reversed.setEndDate("2026-12-01");
        assertThatThrownBy(() -> auditViewService.create(reversed))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");

        verify(auditViewMapper, never()).insert(any(SysAuditView.class));
    }

    @Test
    @DisplayName("视图不存在时删除与设默认均报错")
    void shouldRejectMissingView() {
        when(auditViewMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> auditViewService.remove(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不存在");
        assertThatThrownBy(() -> auditViewService.markDefault(99L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不存在");

        verify(auditViewMapper, never()).deleteById(any(java.io.Serializable.class));
    }

    @Test
    @DisplayName("设为默认时清除其他默认并刷新更新时间")
    void shouldMarkDefaultView() {
        SysAuditView view = new SysAuditView();
        view.setId(3L);
        view.setViewName("日常巡检");
        view.setModule("用户管理");
        view.setIsDefault(0);
        when(auditViewMapper.selectById(3L)).thenReturn(view);

        AuditViewVO vo = auditViewService.markDefault(3L);

        assertThat(vo.getDefaultView()).isTrue();
        assertThat(vo.getConditionText()).contains("模块 用户管理");
        verify(auditViewMapper).update(any(SysAuditView.class), any(Wrapper.class));
        ArgumentCaptor<SysAuditView> captor = ArgumentCaptor.forClass(SysAuditView.class);
        verify(auditViewMapper).updateById(captor.capture());
        assertThat(captor.getValue().getIsDefault()).isEqualTo(1);
        assertThat(captor.getValue().getUpdateTime()).isNotNull();
        verify(auditService).record(eq("审计工作台"), eq("设为默认检索视图"), eq("日常巡检"), eq("SUCCESS"),
                contains("模块 用户管理"));
    }
}
