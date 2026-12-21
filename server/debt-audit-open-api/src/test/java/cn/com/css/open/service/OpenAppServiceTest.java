package cn.com.css.open.service;

import cn.com.css.open.dto.OpenAppRequest;
import cn.com.css.open.dto.OpenAppSecretVO;
import cn.com.css.open.dto.OpenAppVO;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.mapper.SysOpenAppMapper;
import cn.com.css.open.service.impl.OpenAppServiceImpl;
import cn.com.css.system.entity.SysTenant;
import cn.com.css.system.mapper.SysTenantMapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class OpenAppServiceTest {

    @Mock
    private SysOpenAppMapper appMapper;
    @Mock
    private SysTenantMapper tenantMapper;
    @Mock
    private OpenApiSettingService settingService;

    private OpenAppService service() {
        return new OpenAppServiceImpl(appMapper, tenantMapper, settingService);
    }

    private SysTenant tenant(long id, String name) {
        SysTenant tenant = new SysTenant();
        tenant.setId(id);
        tenant.setTenantName(name);
        tenant.setStatus(1);
        return tenant;
    }

    @Test
    @DisplayName("创建应用：明文密钥只返回一次，库中仅存哈希")
    void shouldStoreHashAndReturnSecretOnce() {
        when(tenantMapper.selectById(1L)).thenReturn(tenant(1L, "默认租户"));
        when(appMapper.selectOne(any())).thenReturn(null);

        OpenAppRequest request = new OpenAppRequest();
        request.setAppName("财政数据平台");
        request.setTenantId(1L);

        OpenAppSecretVO created = service().create(request, 9L);

        assertThat(created.getAppKey()).startsWith("ak");
        assertThat(created.getAppSecret()).hasSize(48);

        ArgumentCaptor<SysOpenApp> captor = ArgumentCaptor.forClass(SysOpenApp.class);
        verify(appMapper).insert(captor.capture());
        SysOpenApp saved = captor.getValue();
        assertThat(saved.getAppSecretHash()).hasSize(64).isNotEqualTo(created.getAppSecret());
        assertThat(saved.getTenantId()).isEqualTo(1L);
        assertThat(saved.getStatus()).isEqualTo(SysOpenApp.STATUS_ENABLED);
        assertThat(saved.getCreateBy()).isEqualTo(9L);
        // 哈希可用同一密钥复算校验
        assertThat(OpenAppServiceImpl.hash(saved.getAppKey(), created.getAppSecret()))
                .isEqualTo(saved.getAppSecretHash());
    }

    @Test
    @DisplayName("密钥校验：正确密钥通过，错误密钥与空密钥拒绝")
    void shouldMatchSecret() {
        SysOpenApp app = new SysOpenApp();
        app.setAppKey("ak123456");
        app.setAppSecretHash(OpenAppServiceImpl.hash("ak123456", "s3cret"));
        OpenAppService service = service();

        assertThat(service.matchesSecret(app, "s3cret")).isTrue();
        assertThat(service.matchesSecret(app, "s3cret2")).isFalse();
        assertThat(service.matchesSecret(app, "")).isFalse();
        assertThat(service.matchesSecret(null, "s3cret")).isFalse();
    }

    @Test
    @DisplayName("列表：未单独设置额度时展示参数默认额度，并带出租户名称")
    void shouldFillTenantNameAndEffectiveLimit() {
        SysOpenApp app = new SysOpenApp();
        app.setId(3L);
        app.setAppKey("akabc");
        app.setAppName("区县平台");
        app.setTenantId(2L);
        app.setStatus(SysOpenApp.STATUS_ENABLED);
        when(appMapper.selectList(any())).thenReturn(List.of(app));
        when(tenantMapper.selectList(any())).thenReturn(List.of(tenant(1L, "默认租户"), tenant(2L, "B 市")));
        when(settingService.current())
                .thenReturn(new OpenApiSettingService.OpenApiSettings(30, 88, 60, 30));

        List<OpenAppVO> rows = service().list(null, null);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getTenantName()).isEqualTo("B 市");
        assertThat(rows.get(0).getEffectiveRateLimit()).isEqualTo(88);
        assertThat(rows.get(0).getRateLimitQps()).isNull();
    }

    @Test
    @DisplayName("重置密钥：写入新哈希并返回新明文，不影响 appKey")
    void shouldResetSecret() {
        SysOpenApp app = new SysOpenApp();
        app.setId(5L);
        app.setAppKey("akreset");
        when(appMapper.selectById(5L)).thenReturn(app);

        OpenAppSecretVO result = service().resetSecret(5L);

        assertThat(result.getAppKey()).isEqualTo("akreset");
        assertThat(result.getAppSecret()).hasSize(48);
        ArgumentCaptor<SysOpenApp> captor = ArgumentCaptor.forClass(SysOpenApp.class);
        verify(appMapper).updateById(captor.capture());
        assertThat(captor.getValue().getAppSecretHash())
                .isEqualTo(OpenAppServiceImpl.hash("akreset", result.getAppSecret()));
    }

    @Test
    @DisplayName("启停：非法状态直接拒绝，不落库")
    void shouldRejectInvalidStatus() {
        assertThatThrownBy(() -> service().changeStatus(1L, 2))
                .hasMessageContaining("状态取值不合法");
        verify(appMapper, never()).updateById(any(SysOpenApp.class));
    }
}
