package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.UserBatchService;
import cn.com.css.system.service.UserService;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

/**
 * {@link UserBatchService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class UserBatchServiceImpl implements UserBatchService {

    private static final int PROTECTED = 1;

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysRoleMapper roleMapper;
    private final UserService userService;

    @Transactional
    @Override
    public void batchDept(List<Long> ids, Long deptId) {
        List<SysUser> users = loadUsers(ids);
        if (deptId == null || deptMapper.selectById(deptId) == null) {
            throw new BizException("目标部门不存在");
        }
        if (users.stream().anyMatch(this::isProtected)) {
            throw new BizException("所选账号包含受保护账号，请取消勾选后重试");
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .in(SysUser::getId, ids)
                .set(SysUser::getDeptId, deptId)
                .set(SysUser::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional
    @Override
    public void batchRole(List<Long> ids, Long roleId) {
        List<SysUser> users = loadUsers(ids);
        SysRole role = roleMapper.selectById(roleId);
        if (role == null || role.getStatus() == null || role.getStatus() != 1) {
            throw new BizException("角色不存在或已停用");
        }
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色为受保护角色，不可授予");
        }
        if (users.stream().anyMatch(this::isProtected)) {
            throw new BizException("所选账号包含受保护账号，请取消勾选后重试");
        }
        users.forEach(user -> userService.grantRole(user.getId(), roleId));
    }

    private List<SysUser> loadUsers(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先选择账号");
        }
        List<SysUser> users = userMapper.selectBatchIds(ids);
        if (users.size() != new HashSet<>(ids).size()) {
            throw new BizException("部分账号不存在，请刷新后重试");
        }
        return users;
    }

    private boolean isProtected(SysUser user) {
        return Integer.valueOf(PROTECTED).equals(user.getProtectedFlag());
    }
}
