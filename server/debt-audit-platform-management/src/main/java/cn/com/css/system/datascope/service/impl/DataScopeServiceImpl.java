package cn.com.css.system.datascope.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysRoleMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link DataScopeService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class DataScopeServiceImpl implements DataScopeService {

    private static final String ALL = "ALL";
    private static final String DEPT = "DEPT";
    private static final String DEPT_AND_CHILD = "DEPT_AND_CHILD";
    private static final String SELF = "SELF";

    private final SysRoleMapper roleMapper;
    private final SysDeptMapper deptMapper;

    @Override
    public DataScopeFilter resolveCurrent() {
        LoginUser user = CurrentUserHolder.getOrNull();
        if (user == null) {
            return DataScopeFilter.all();
        }
        List<String> scopes = roleMapper.selectDataScopesByUserId(user.getUserId());
        if (scopes.contains(ALL)) {
            return DataScopeFilter.all();
        }
        Set<Long> deptIds = new HashSet<>();
        boolean self = scopes.contains(SELF);
        for (String scope : scopes) {
            if (DEPT.equals(scope) && user.getDeptId() != null) {
                deptIds.add(user.getDeptId());
            } else if (DEPT_AND_CHILD.equals(scope) && user.getDeptId() != null) {
                deptIds.addAll(loadDeptSubtree(user.getDeptId()));
            }
        }
        boolean needSelf = self || deptIds.isEmpty();
        return new DataScopeFilter(false, deptIds, needSelf ? user.getUserId() : null);
    }

    private Set<Long> loadDeptSubtree(Long rootId) {
        List<SysDept> depts = deptMapper.selectList(null);
        Set<Long> result = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootId);
        result.add(rootId);
        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            for (SysDept dept : depts) {
                if (parentId.equals(dept.getParentId()) && result.add(dept.getId())) {
                    queue.add(dept.getId());
                }
            }
        }
        return result;
    }
}
