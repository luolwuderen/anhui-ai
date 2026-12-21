package cn.com.css.system.service;

import cn.com.css.system.dto.CreateParamRequest;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysParam;

import java.util.List;

/**
 * 系统参数（T11-12）：参数按租户配置，租户未覆盖时回落默认租户。
 * 默认租户维护出厂值与说明，其他租户仅保存被覆盖的参数行。
 */
public interface ParamService {

    /**
     * 参数配置页列表：以默认租户参数为骨架，用当前租户的覆盖行替换值。
     */
    List<SysParam> list();

    void update(Long id, String paramValue);

    /**
     * 恢复默认：默认租户回到出厂值；其他租户覆盖行回到出厂值。
     */
    void reset(Long id);

    /**
     * 新增参数：参数键在默认租户与当前租户内均不允许重复，值与默认值按类型校验。
     */
    SysParam create(CreateParamRequest request);

    /**
     * 参数变更记录：取审计日志中模块为「参数配置」的记录，含新增、修改与恢复默认。
     */
    List<SysAuditLog> changes(int limit);
}
