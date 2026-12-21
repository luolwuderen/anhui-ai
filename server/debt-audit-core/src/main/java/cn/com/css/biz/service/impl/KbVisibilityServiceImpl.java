package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectMemberMapper;
import cn.com.css.biz.service.KbVisibilityService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysUserRoleMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link KbVisibilityService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class KbVisibilityServiceImpl implements KbVisibilityService {


    /** 可见全部知识库的管理角色 */
    private static final Set<String> ADMIN_ROLE_CODES = Set.of("SYS_ADMIN", "SEC_ADMIN", "AUDIT_ADMIN");

    private final BizKbLibMapper libMapper;
    private final BizProjectMemberMapper projectMemberMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public Long currentUserId() {
        // 定时任务、解析回填等无登录态场景返回 null，按「仅全局库」处理，不抛未认证异常
        LoginUser user = CurrentUserHolder.getOrNull();
        return user == null ? null : user.getUserId();
    }

    @Override
    public boolean isAdmin() {
        Long userId = currentUserId();
        if (userId == null) {
            return false;
        }
        List<String> codes = userRoleMapper.selectRoleCodes(userId);
        return codes != null && codes.stream().anyMatch(ADMIN_ROLE_CODES::contains);
    }

    @Override
    public Set<Long> visibleProjectIds() {
        Long userId = currentUserId();
        if (userId == null) {
            return Set.of();
        }
        List<Long> projectIds = projectMemberMapper.selectProjectIdsByUserId(userId);
        return projectIds == null ? Set.of() : new HashSet<>(projectIds);
    }

    @Override
    public boolean canSee(BizKbLib lib) {
        if (lib == null) {
            return false;
        }
        if (!SCOPE_PROJECT.equalsIgnoreCase(lib.getScope())) {
            return true;
        }
        if (isAdmin()) {
            return true;
        }
        return lib.getProjectId() != null && visibleProjectIds().contains(lib.getProjectId());
    }

    @Override
    public void requireVisible(BizKbLib lib) {
        if (!canSee(lib)) {
            throw new BizException("无权访问该知识库");
        }
    }

    @Override
    public List<Long> visibleLibIdsOrNull() {
        if (isAdmin()) {
            return null;
        }
        List<BizKbLib> libs = libMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                .orderByAsc(BizKbLib::getId));
        Set<Long> projectIds = visibleProjectIds();
        List<Long> ids = new ArrayList<>();
        for (BizKbLib lib : libs) {
            if (!SCOPE_PROJECT.equalsIgnoreCase(lib.getScope())
                    || (lib.getProjectId() != null && projectIds.contains(lib.getProjectId()))) {
                ids.add(lib.getId());
            }
        }
        return ids;
    }

    @Override
    public String cacheScopeKey() {
        List<Long> ids = visibleLibIdsOrNull();
        if (ids == null) {
            return "ALL";
        }
        List<Long> sorted = new ArrayList<>(ids);
        Collections.sort(sorted);
        return sorted.toString();
    }
}
