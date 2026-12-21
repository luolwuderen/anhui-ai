package cn.com.css.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.com.css.system.datascope.service.DataScopeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 插件配置（T11-08）：
 * 分页方言由 app.db.vendor 指定（auto / mysql / kingbase / dm），默认 auto 按 JDBC URL 自动识别，
 * 避免信创数据库下分页 SQL 固定按 MySQL 生成。
 */
@Configuration
public class MybatisPlusConfig {

    private static final Logger log = LoggerFactory.getLogger(MybatisPlusConfig.class);

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(ObjectProvider<DataScopeService> dataScopeServiceProvider,
                                                          @Value("${app.db.vendor:auto}") String vendor) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 租户隔离先于数据权限与分页，保证 count 语句同样带租户条件
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler()));
        // 数据权限需在分页之前，保证 count 语句同样带过滤条件
        interceptor.addInnerInterceptor(new DataPermissionInterceptor(new DataScopeHandler(dataScopeServiceProvider)));
        interceptor.addInnerInterceptor(pagination(vendor));
        return interceptor;
    }

    static PaginationInnerInterceptor pagination(String vendor) {
        DbType dbType = resolve(vendor);
        return dbType == null ? new PaginationInnerInterceptor() : new PaginationInnerInterceptor(dbType);
    }

    static DbType resolve(String vendor) {
        if (vendor == null || vendor.isBlank() || "auto".equalsIgnoreCase(vendor.trim())) {
            return null;
        }
        return switch (vendor.trim().toLowerCase()) {
            case "mysql" -> DbType.MYSQL;
            case "kingbase", "kingbase8" -> DbType.KINGBASE_ES;
            case "dm", "dameng" -> DbType.DM;
            default -> {
                log.warn("未知数据库类型 app.db.vendor={}，回落自动识别", vendor);
                yield null;
            }
        };
    }
}
