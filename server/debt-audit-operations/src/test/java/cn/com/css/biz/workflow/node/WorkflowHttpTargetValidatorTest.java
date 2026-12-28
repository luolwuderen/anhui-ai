package cn.com.css.biz.workflow.node;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkflowHttpTargetValidatorTest {

    @Mock
    private SysParamMapper paramMapper;

    private WorkflowHttpTargetValidator validatorWith(String allowedHosts) {
        SysParam param = new SysParam();
        param.setParamKey(WorkflowHttpTargetValidator.ALLOWED_HOSTS_KEY);
        param.setParamValue(allowedHosts);
        lenient().when(paramMapper.selectParams(anyList())).thenReturn(List.of(param));
        return new WorkflowHttpTargetValidator(paramMapper);
    }

    @Test
    @DisplayName("白名单为空时拒绝请求")
    void emptyAllowListDenies() {
        WorkflowHttpTargetValidator validator = validatorWith("");

        assertThatThrownBy(() -> validator.validate("https://api.example.com/v1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("白名单为空");
    }

    @Test
    @DisplayName("非 http(s) 协议和缺少主机名被拒绝")
    void invalidSchemeDenied() {
        WorkflowHttpTargetValidator validator = validatorWith("example.com");

        assertThatThrownBy(() -> validator.validate("file:///etc/passwd"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅支持 http/https");
    }

    @Test
    @DisplayName("主机不在白名单时在 DNS 解析前拒绝")
    void hostNotAllowedDenied() {
        WorkflowHttpTargetValidator validator = validatorWith("example.com");

        assertThatThrownBy(() -> validator.validate("https://internal.test/api"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不在白名单内");
    }

    @Test
    @DisplayName("显式白名单允许本机地址，域名规则同时匹配子域")
    void loopbackAllowedWhenExplicitlyListed() {
        WorkflowHttpTargetValidator validator = validatorWith("127.0.0.1,.example.com");

        URI uri = validator.validate("http://127.0.0.1:18080/echo");
        assertThat(uri.getHost()).isEqualTo("127.0.0.1");
        assertThat(WorkflowHttpTargetValidator.matchesAllowedHost(
                "api.example.com", List.of("example.com"))).isTrue();
        assertThat(WorkflowHttpTargetValidator.matchesAllowedHost(
                "evil-example.com", List.of("example.com"))).isFalse();
    }

    @Test
    @DisplayName("云元数据地址即使写入白名单也始终拦截")
    void metadataAddressAlwaysBlocked() {
        WorkflowHttpTargetValidator validator = validatorWith("169.254.169.254");

        assertThatThrownBy(() ->
                validator.validate("http://169.254.169.254/latest/meta-data/iam"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("云元数据");
    }
}
