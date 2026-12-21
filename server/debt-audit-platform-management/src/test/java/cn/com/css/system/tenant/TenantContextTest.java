package cn.com.css.system.tenant;

import cn.com.css.common.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextTest {

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("未绑定租户时回落默认租户")
    void shouldFallbackToDefaultTenant() {
        assertThat(TenantContext.get()).isNull();
        assertThat(TenantContext.currentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        assertThat(TenantContext.isPlatform()).isFalse();
    }

    @Test
    @DisplayName("runAs 在作用域内生效并在结束后还原")
    void shouldRestoreTenantAfterRunAs() {
        TenantContext.set(1L);
        AtomicLong inside = new AtomicLong();

        TenantContext.runAs(9L, () -> inside.set(TenantContext.currentTenantId()));

        assertThat(inside.get()).isEqualTo(9L);
        assertThat(TenantContext.get()).isEqualTo(1L);
    }

    @Test
    @DisplayName("嵌套 runAs 逐层还原各自租户")
    void shouldRestoreNestedTenant() {
        AtomicReference<Long> inner = new AtomicReference<>();
        AtomicReference<Long> outer = new AtomicReference<>();

        TenantContext.runAs(2L, () -> {
            TenantContext.runAs(3L, () -> inner.set(TenantContext.currentTenantId()));
            outer.set(TenantContext.currentTenantId());
        });

        assertThat(inner.get()).isEqualTo(3L);
        assertThat(outer.get()).isEqualTo(2L);
        assertThat(TenantContext.get()).isNull();
    }

    @Test
    @DisplayName("平台模式跳过租户过滤并在结束后还原")
    void shouldTogglePlatformMode() {
        TenantContext.set(5L);

        boolean ignored = TenantContext.platform(() -> {
            assertThat(TenantContext.isPlatform()).isTrue();
            return true;
        });

        assertThat(ignored).isTrue();
        assertThat(TenantContext.isPlatform()).isFalse();
        assertThat(TenantContext.get()).isEqualTo(5L);
    }

    @Test
    @DisplayName("异步任务提交时租户为空则使用默认租户")
    void shouldUseDefaultTenantForNullTenant() {
        AtomicLong inside = new AtomicLong();
        TenantContext.runAsNullable(null, () -> inside.set(TenantContext.currentTenantId()));
        assertThat(inside.get()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    @DisplayName("清理后不再残留租户与平台标记")
    void shouldClearContext() {
        TenantContext.set(8L);
        TenantContext.platform(() -> null);
        TenantContext.clear();

        assertThat(TenantContext.get()).isNull();
        assertThat(TenantContext.isPlatform()).isFalse();
    }
}
