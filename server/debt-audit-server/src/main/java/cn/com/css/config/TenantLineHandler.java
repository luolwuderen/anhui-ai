package cn.com.css.config;

import cn.com.css.common.tenant.TenantContext;
import cn.com.css.common.tenant.TenantTables;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;

/**
 * 租户行级隔离处理器（T11-12）：
 * 白名单内的业务表自动追加 tenant_id 条件，平台表与平台模式（跨租户扫描）不过滤。
 */
public class TenantLineHandler
        implements com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler {

    public static final String TENANT_COLUMN = "tenant_id";

    @Override
    public Expression getTenantId() {
        return new LongValue(TenantContext.currentTenantId());
    }

    @Override
    public String getTenantIdColumn() {
        return TENANT_COLUMN;
    }

    @Override
    public boolean ignoreTable(String tableName) {
        return TenantContext.isPlatform() || !TenantTables.contains(tableName);
    }
}
