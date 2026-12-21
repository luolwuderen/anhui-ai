package cn.com.css.biz.service;

import cn.com.css.biz.entity.BizKbLib;

import java.util.List;
import java.util.Set;

/**
 * 知识库数据权限：全局库对所有登录用户开放，项目库仅项目成员可见；
 * 系统 / 安全 / 审计管理员可见全部，便于统一维护与审计。
 */
public interface KbVisibilityService {

    public static final String SCOPE_GLOBAL = "GLOBAL";

    public static final String SCOPE_PROJECT = "PROJECT";

    Long currentUserId();

    boolean isAdmin();

    Set<Long> visibleProjectIds();

    boolean canSee(BizKbLib lib);

    void requireVisible(BizKbLib lib);

    /**
     * 当前用户可见的库 ID；返回 null 表示不限（管理员），调用方不要对 null 做 in 过滤。
     */
    List<Long> visibleLibIdsOrNull();

    /**
     * 检索缓存作用域标识：可见库集合不同则缓存键不同，避免跨用户复用他人的检索结果。
     */
    String cacheScopeKey();
}
