package cn.com.css.auth.provider;

import java.util.List;

/**
 * 权限实时刷新 SPI：每次请求解析 JWT 后，从数据源读取最新的角色与权限点，
 * 使角色、菜单授权的变更无需重新登录即可生效。
 */
public interface AuthorityProvider {

    Snapshot load(Long userId);

    record Snapshot(List<String> roles, List<String> perms) {
    }
}
