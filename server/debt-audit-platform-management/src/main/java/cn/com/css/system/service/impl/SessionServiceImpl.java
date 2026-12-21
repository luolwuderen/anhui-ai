package cn.com.css.system.service.impl;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.UserSessionVO;
import cn.com.css.system.entity.SysUserSession;
import cn.com.css.system.mapper.SysUserSessionMapper;
import cn.com.css.system.service.SessionService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@link SessionService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

    private final SysUserSessionMapper sessionMapper;

    @Override
    public void open(Long userId, String jti, String loginType, String ip, int limit) {
        LocalDateTime now = LocalDateTime.now();
        SysUserSession session = new SysUserSession();
        session.setUserId(userId);
        session.setJti(jti);
        session.setLoginType(loginType);
        session.setIp(ip);
        session.setLoginTime(now);
        session.setLastActiveTime(now);
        session.setStatus(1);
        sessionMapper.insert(session);
        if (limit > 0) {
            List<SysUserSession> active = sessionMapper.selectList(new LambdaQueryWrapper<SysUserSession>()
                    .eq(SysUserSession::getUserId, userId)
                    .eq(SysUserSession::getStatus, 1)
                    .orderByDesc(SysUserSession::getId));
            for (int i = limit; i < active.size(); i++) {
                revoke(active.get(i).getJti());
            }
        }
    }

    @Override
    public SysUserSession findByJti(String jti) {
        if (jti == null) {
            return null;
        }
        return sessionMapper.selectOne(new LambdaQueryWrapper<SysUserSession>()
                .eq(SysUserSession::getJti, jti)
                .last("limit 1"));
    }

    @Override
    public PageResult<UserSessionVO> page(PageQuery query, String keyword, Long userId,
                                          String ip, Integer status) {
        IPage<UserSessionVO> page = sessionMapper.selectSessionPage(
                new Page<>(query.safePageNum(), query.safePageSize()), keyword, userId, ip, status);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public void revokeById(Long id) {
        SysUserSession session = id == null ? null : sessionMapper.selectById(id);
        if (session == null) {
            throw new BizException("会话不存在或已清理");
        }
        if (Integer.valueOf(0).equals(session.getStatus())) {
            throw new BizException("该会话已下线");
        }
        SysUserSession update = new SysUserSession();
        update.setId(id);
        update.setStatus(0);
        update.setLogoutTime(LocalDateTime.now());
        sessionMapper.updateById(update);
    }

    @Override
    public void touch(SysUserSession session) {
        LocalDateTime now = LocalDateTime.now();
        if (session.getLastActiveTime() != null
                && Duration.between(session.getLastActiveTime(), now).toSeconds() < 30) {
            return;
        }
        SysUserSession update = new SysUserSession();
        update.setId(session.getId());
        update.setLastActiveTime(now);
        sessionMapper.updateById(update);
    }

    @Override
    public void revoke(String jti) {
        SysUserSession session = findByJti(jti);
        if (session == null || Integer.valueOf(0).equals(session.getStatus())) {
            return;
        }
        SysUserSession update = new SysUserSession();
        update.setId(session.getId());
        update.setStatus(0);
        update.setLogoutTime(LocalDateTime.now());
        sessionMapper.updateById(update);
    }

    @Override
    public void revokeAllByUser(Long userId) {
        if (userId == null) {
            return;
        }
        sessionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SysUserSession>()
                .eq(SysUserSession::getUserId, userId)
                .eq(SysUserSession::getStatus, 1)
                .set(SysUserSession::getStatus, 0)
                .set(SysUserSession::getLogoutTime, LocalDateTime.now()));
    }
}
