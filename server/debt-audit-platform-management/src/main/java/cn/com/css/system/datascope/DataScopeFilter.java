package cn.com.css.system.datascope;

import java.util.Set;

/**
 * 当前请求解析后的数据范围。
 *
 * @param unrestricted true 表示不受限（ALL），不追加任何条件
 * @param deptIds      允许访问的部门集合（已展开 DEPT_AND_CHILD 子树）
 * @param selfUserId   非空时按 userColumn = 当前用户 兜底
 */
public record DataScopeFilter(boolean unrestricted, Set<Long> deptIds, Long selfUserId) {

    public static DataScopeFilter all() {
        return new DataScopeFilter(true, Set.of(), null);
    }
}
