package cn.com.css.config;

import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T11-08：分页方言映射，保证达梦 / 金仓可按配置生成对应分页 SQL，默认仍自动识别。
 */
class MybatisPlusConfigTest {

    @Test
    @DisplayName("数据库类型映射：auto 走自动识别，mysql / kingbase / dm 显式指定")
    void shouldResolveVendorToDbType() {
        assertThat(MybatisPlusConfig.resolve(null)).isNull();
        assertThat(MybatisPlusConfig.resolve("")).isNull();
        assertThat(MybatisPlusConfig.resolve("auto")).isNull();
        assertThat(MybatisPlusConfig.resolve("MYSQL")).isEqualTo(DbType.MYSQL);
        assertThat(MybatisPlusConfig.resolve("kingbase")).isEqualTo(DbType.KINGBASE_ES);
        assertThat(MybatisPlusConfig.resolve("kingbase8")).isEqualTo(DbType.KINGBASE_ES);
        assertThat(MybatisPlusConfig.resolve("dm")).isEqualTo(DbType.DM);
        assertThat(MybatisPlusConfig.resolve("dameng")).isEqualTo(DbType.DM);
        assertThat(MybatisPlusConfig.resolve("oracle")).isNull();
    }
}
