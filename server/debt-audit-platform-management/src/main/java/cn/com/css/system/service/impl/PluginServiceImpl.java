package cn.com.css.system.service.impl;

import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.audit.AuditService;
import cn.com.css.system.entity.SysPlugin;
import cn.com.css.system.mapper.SysPluginMapper;
import cn.com.css.system.service.PluginService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * {@link PluginService} 的默认实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PluginServiceImpl implements PluginService {

    private final SysPluginMapper pluginMapper;
    private final AuditService auditService;

    @Value("${app.security.sign-secret:debt-audit-ai-sign-2026}")
    private String signSecret;

    @Override
    public List<SysPlugin> list() {
        List<SysPlugin> plugins = pluginMapper.selectList(new LambdaQueryWrapper<SysPlugin>()
                .eq(SysPlugin::getStatus, 1)
                .orderByAsc(SysPlugin::getId));
        plugins.forEach(this::ensurePackage);
        return plugins;
    }

    @Override
    public PluginPackage download(String code) {
        SysPlugin plugin = pluginMapper.selectOne(new LambdaQueryWrapper<SysPlugin>()
                .eq(SysPlugin::getCode, code)
                .eq(SysPlugin::getStatus, 1)
                .last("limit 1"));
        if (plugin == null) {
            throw new BizException("插件不存在或已下架");
        }
        ensurePackage(plugin);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(Path.of(plugin.getStoragePath()));
        } catch (IOException e) {
            auditService.record("插件下载", "读取安装包", code, "FAIL", "安装包读取失败");
            throw new BizException("安装包不存在，请联系管理员");
        }
        String actualSm3 = Sm3Util.hex(bytes);
        String expectedSignature = Sm3Util.hmacHex(signSecret,
                plugin.getCode() + "|" + plugin.getVersion() + "|" + actualSm3);
        if (!actualSm3.equals(plugin.getSm3()) || !expectedSignature.equals(plugin.getSignature())) {
            auditService.record("插件下载", "国密签名校验", code, "FAIL",
                    "安装包摘要或签名不匹配，已阻断下载");
            throw new BizException("插件签名校验未通过，已阻断下载");
        }
        pluginMapper.update(null, new LambdaUpdateWrapper<SysPlugin>()
                .eq(SysPlugin::getId, plugin.getId())
                .setSql("download_count = download_count + 1"));
        auditService.record("插件下载", "下载安装包", code, "SUCCESS",
                "签名校验通过：" + actualSm3);
        return new PluginPackage(plugin, bytes);
    }

    private void ensurePackage(SysPlugin plugin) {
        if (plugin.getStoragePath() == null || plugin.getStoragePath().isBlank()) {
            return;
        }
        Path path = Path.of(plugin.getStoragePath());
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                generatePackage(plugin, path);
                // 安装包缺失时按新包重新登记摘要与签名
                plugin.setSm3(null);
            }
            byte[] bytes = Files.readAllBytes(path);
            String sm3 = Sm3Util.hex(bytes);
            String signature = Sm3Util.hmacHex(signSecret,
                    plugin.getCode() + "|" + plugin.getVersion() + "|" + sm3);
            // 仅在首次启用时登记摘要与签名；已登记后安装包被替换则下载环节验签失败
            if (plugin.getSm3() == null || plugin.getSm3().isBlank()) {
                SysPlugin update = new SysPlugin();
                update.setId(plugin.getId());
                update.setSm3(sm3);
                update.setSignature(signature);
                update.setFileSize((long) bytes.length);
                pluginMapper.updateById(update);
                plugin.setSm3(sm3);
                plugin.setSignature(signature);
                plugin.setFileSize((long) bytes.length);
            }
        } catch (IOException e) {
            log.warn("插件安装包准备失败 {}: {}", plugin.getCode(), e.getMessage());
        }
    }

    private void generatePackage(SysPlugin plugin, Path path) throws IOException {
        try (OutputStream out = Files.newOutputStream(path);
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            putEntry(zip, "README.txt", "插件名称：" + plugin.getName() + "\n"
                    + "用途：" + plugin.getPurpose() + "\n"
                    + "版本：" + plugin.getVersion() + "\n"
                    + "说明：本安装包为演示环境占位包，正式交付时替换为经国密签名的正式安装包。\n");
            putEntry(zip, "manifest.json", "{\"code\":\"" + plugin.getCode() + "\",\"version\":\""
                    + plugin.getVersion() + "\",\"algorithm\":\"SM3-HMAC\"}\n");
        }
    }

    private void putEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

}
