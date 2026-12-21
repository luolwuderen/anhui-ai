package cn.com.css.system.service;

import java.util.List;

/**
 * 用户批量调整：统一变更部门、批量分配角色。
 */
public interface UserBatchService {

    void batchDept(List<Long> ids, Long deptId);

    void batchRole(List<Long> ids, Long roleId);
}
