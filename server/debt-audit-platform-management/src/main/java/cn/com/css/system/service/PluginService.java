package cn.com.css.system.service;

import cn.com.css.system.entity.SysPlugin;

import java.util.List;

/**
 * 客户端插件：安装包落盘、SM3 摘要与签名维护，下载前强制验签。
 */
public interface PluginService {

    public record PluginPackage(SysPlugin plugin, byte[] bytes) {
    }

    List<SysPlugin> list();

    PluginPackage download(String code);
}
