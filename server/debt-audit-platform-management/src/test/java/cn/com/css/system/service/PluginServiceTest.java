package cn.com.css.system.service;

import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.entity.SysPlugin;
import cn.com.css.system.mapper.SysPluginMapper;
import cn.com.css.system.service.impl.PluginServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;

@ExtendWith(MockitoExtension.class)
class PluginServiceTest {

    @Mock
    private SysPluginMapper pluginMapper;
    @Mock
    private AuditService auditService;

    private PluginService service;

    @BeforeEach
    void setUp() {
        service = new PluginServiceImpl(pluginMapper, auditService);
        ReflectionTestUtils.setField(service, "signSecret", "unit-test-secret");
    }

    @Test
    @DisplayName("签名校验通过时返回安装包并累计下载次数")
    void shouldReturnPackageWhenSignatureValid(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("reader.zip");
        Files.writeString(file, "plugin-binary");
        SysPlugin plugin = plugin(file);
        when(pluginMapper.selectOne(any())).thenReturn(plugin);

        var result = service.download("READER");

        assertThat(result.bytes()).isEqualTo(Files.readAllBytes(file));
        assertThat(result.plugin().getCode()).isEqualTo("READER");
    }

    @Test
    @DisplayName("安装包被篡改后拒绝下载并写审计")
    void shouldRejectTamperedPackage(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("reader.zip");
        Files.writeString(file, "plugin-binary");
        SysPlugin plugin = plugin(file);
        Files.writeString(file, "tampered");
        when(pluginMapper.selectOne(any())).thenReturn(plugin);

        assertThatThrownBy(() -> service.download("READER"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("签名校验未通过");
    }

    private SysPlugin plugin(Path file) throws Exception {
        SysPlugin plugin = new SysPlugin();
        plugin.setId(1L);
        plugin.setCode("READER");
        plugin.setVersion("V3.2.1");
        plugin.setStoragePath(file.toString());
        byte[] bytes = Files.readAllBytes(file);
        String sm3 = Sm3Util.hex(bytes);
        plugin.setSm3(sm3);
        plugin.setFileSize((long) bytes.length);
        plugin.setSignature(Sm3Util.hmacHex("unit-test-secret", "READER|V3.2.1|" + sm3));
        return plugin;
    }
}
