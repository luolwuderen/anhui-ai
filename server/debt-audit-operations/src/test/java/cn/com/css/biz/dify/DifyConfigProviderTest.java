package cn.com.css.biz.dify;

import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DifyConfigProviderTest {

    @Test
    @DisplayName("环境变量/配置中心属性优先于数据库参数，支持密钥注入")
    void shouldPreferEnvironmentPropertyForSecrets() {
        SysParamMapper mapper = mock(SysParamMapper.class);
        SysParam dbToken = new SysParam();
        dbToken.setParamKey(DifyConfigProvider.KEY_TOOL_TOKEN);
        dbToken.setParamValue("db-token");
        when(mapper.selectParams(anyList())).thenReturn(List.of(dbToken));

        MockEnvironment environment = new MockEnvironment()
                .withProperty(DifyConfigProvider.KEY_TOOL_TOKEN, "env-token")
                .withProperty(DifyConfigProvider.KEY_TOOL_TOKEN_PREVIOUS, "old-token");

        DifyConfig config = new DifyConfigProvider(mapper, environment).current();

        assertThat(config.toolToken()).isEqualTo("env-token");
        assertThat(config.toolTokenPrevious()).isEqualTo("old-token");
        assertThat(config.acceptedToolTokens()).containsExactly("env-token", "old-token");
    }

    @Test
    @DisplayName("未设置环境属性时回落 sys_param，并兼容单令牌构造")
    void shouldFallbackToDatabaseParams() {
        SysParamMapper mapper = mock(SysParamMapper.class);
        SysParam dbToken = new SysParam();
        dbToken.setParamKey(DifyConfigProvider.KEY_TOOL_TOKEN);
        dbToken.setParamValue("db-token");
        when(mapper.selectParams(anyList())).thenReturn(List.of(dbToken));

        DifyConfig config = new DifyConfigProvider(mapper, new MockEnvironment()).current();

        assertThat(config.toolToken()).isEqualTo("db-token");
        assertThat(config.toolTokenPrevious()).isBlank();
        assertThat(config.acceptedToolTokens()).containsExactly("db-token");
    }
}
