package cn.com.css.open.service;

import cn.com.css.open.dto.OpenAppRequest;
import cn.com.css.open.dto.OpenAppSecretVO;
import cn.com.css.open.dto.OpenAppVO;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.system.entity.SysTenant;

import java.util.List;

/**
 * 开放应用管理（T11-13）：创建、维护、启停与重置密钥。
 *
 * <p>AppSecret 只保存 SHA-256(appKey:appSecret) 哈希，明文仅在创建与重置时一次性返回；
 * 列表与详情不返回任何密钥信息。
 */
public interface OpenAppService {

    List<OpenAppVO> list(String keyword, Integer status);

    /** 可绑定租户：仅启用租户。 */
    List<SysTenant> tenantOptions();

    OpenAppSecretVO create(OpenAppRequest request, Long operatorId);

    void update(Long id, OpenAppRequest request);

    void changeStatus(Long id, Integer status);

    /** 重置密钥：旧密钥立即失效，新密钥仅本次返回。 */
    OpenAppSecretVO resetSecret(Long id);

    SysOpenApp requireApp(Long id);

    /** 按 appKey 查询应用（表为平台级，不做行级租户过滤）。 */
    SysOpenApp findByKey(String appKey);

    /** 校验密钥：按哈希常量时间比较，避免时序侧信道。 */
    boolean matchesSecret(SysOpenApp app, String appSecret);

    /** 记录最近访问时间（节流写，避免每次调用都更新）。 */
    void touchAccess(SysOpenApp app);
}
