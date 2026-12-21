package cn.com.css.system.datascope.service;

import cn.com.css.system.datascope.DataScopeFilter;

/**
 * 解析当前登录用户的数据范围：多个角色取并集，含 ALL 则不过滤；
 * 无角色时按 SELF 兜底；无认证上下文（如登录流程内部查询）不追加条件。
 */
public interface DataScopeService {

    DataScopeFilter resolveCurrent();
}
