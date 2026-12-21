package cn.com.css.system.provider;

import cn.com.css.auth.provider.AuthorityProvider;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 基于数据库的权限提供者：每次鉴权都读取最新的角色与权限点，
 * 角色授权、菜单权限调整后无需重新登录即可生效。
 */
@Component
@RequiredArgsConstructor
public class DbAuthorityProvider implements AuthorityProvider {

    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;

    @Override
    public Snapshot load(Long userId) {
        List<String> roles = roleMapper.selectCodesByUserId(userId);
        List<String> perms = menuMapper.selectPermsByUserId(userId);
        return new Snapshot(roles, perms);
    }
}
