package cn.com.css.config;

import cn.com.css.common.tenant.TenantContext;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TenantLineHandlerTest {

    private final TenantLineHandler handler = new TenantLineHandler();

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("业务表参与租户过滤")
    void shouldFilterBusinessTables() {
        assertThat(handler.ignoreTable("biz_project")).isFalse();
        assertThat(handler.ignoreTable("biz_rule_category")).isFalse();
        assertThat(handler.ignoreTable("`biz_task_run`")).isFalse();
        assertThat(handler.ignoreTable("sys_param")).isFalse();
    }

    @Test
    @DisplayName("用户角色菜单等平台表不做行级过滤")
    void shouldIgnorePlatformTables() {
        assertThat(handler.ignoreTable("sys_user")).isTrue();
        assertThat(handler.ignoreTable("sys_tenant")).isTrue();
        assertThat(handler.ignoreTable("sys_audit_log")).isTrue();
    }

    @Test
    @DisplayName("平台模式下即使白名单表也不过过滤")
    void shouldIgnoreWhitelistTableInPlatformMode() {
        TenantContext.platform(() ->
                assertThat(handler.ignoreTable("biz_project")).isTrue());
    }

    @Test
    @DisplayName("租户列固定为 tenant_id，取值来自当前租户上下文")
    void shouldResolveTenantColumnAndValue() {
        TenantContext.set(7L);

        assertThat(handler.getTenantIdColumn()).isEqualTo(TenantLineHandler.TENANT_COLUMN);
        assertThat(((LongValue) handler.getTenantId()).getValue()).isEqualTo(7L);
    }
}
