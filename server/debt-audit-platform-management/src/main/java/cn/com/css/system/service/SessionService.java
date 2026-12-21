package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.UserSessionVO;
import cn.com.css.system.entity.SysUserSession;

/**
 * 在线会话：登记登录令牌，按并发会话数挤出最早会话，并按活跃时间判断空闲超时。
 */
public interface SessionService {

    void open(Long userId, String jti, String loginType, String ip, int limit);

    SysUserSession findByJti(String jti);

    PageResult<UserSessionVO> page(PageQuery query, String keyword, Long userId,
        String ip, Integer status);

    /**
     * 按会话主键强制下线：令牌在校验时发现 status 非 1 即被拒绝。
     */
    void revokeById(Long id);

    /**
     * 刷新活跃时间，30 秒内不重复写库，降低鉴权链路开销。
     */
    void touch(SysUserSession session);

    void revoke(String jti);

    /**
     * 回收授权后强制下线该账号的全部在线会话：令牌校验发现 status 非 1 即拒绝。
     */
    void revokeAllByUser(Long userId);
}
