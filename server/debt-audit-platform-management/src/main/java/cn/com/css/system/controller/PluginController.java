package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.entity.SysPlugin;
import cn.com.css.system.service.PluginService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/auth/plugins")
@RequiredArgsConstructor
public class PluginController {

    private final PluginService pluginService;

    @GetMapping
    public Result<List<SysPlugin>> list() {
        return Result.ok(pluginService.list());
    }

    @GetMapping("/{code}/download")
    public ResponseEntity<byte[]> download(@PathVariable String code) {
        PluginService.PluginPackage pluginPackage = pluginService.download(code);
        SysPlugin plugin = pluginPackage.plugin();
        String encodedName = URLEncoder.encode(plugin.getFileName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + encodedName)
                .header("X-Plugin-Sm3", plugin.getSm3())
                .header("X-Plugin-Signature", plugin.getSignature())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(pluginPackage.bytes().length)
                .body(pluginPackage.bytes());
    }
}
