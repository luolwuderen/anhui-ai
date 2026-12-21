package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.CreateUserRequest;
import cn.com.css.system.dto.UpdateUserRequest;
import cn.com.css.system.dto.UserAuthVO;
import cn.com.css.system.dto.UserAuthorizeRequest;
import cn.com.css.system.dto.UserDetailVO;
import cn.com.css.system.dto.UserHealthSummaryVO;
import cn.com.css.system.dto.UserPermissionDiffVO;
import cn.com.css.system.dto.UserPermissionVO;
import cn.com.css.system.dto.UserTimelineVO;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysLoginLog;

import java.util.List;
import java.util.regex.Pattern;

public interface UserService {

    public static final String DEFAULT_PASSWORD = "Admin@123";

    PageResult<UserVO> page(PageQuery query, String keyword, Long deptId, Integer status, Long roleId,
        String sortField, String sortOrder);

    void create(CreateUserRequest request);

    void changeStatus(Long id, Integer status);

    void resetPassword(Long id);

    void grantRole(Long id, Long roleId);

    /**
     * 用户授权管理列表：待授权（status=9）与已授权（onlyGranted=true）共用。
     */
    PageResult<UserAuthVO> authorizations(PageQuery query, String keyword, Integer status,
        Long roleId, boolean onlyGranted);

    /**
     * 用户授权（账号 → 角色）：授权事由必填并留痕，账号同步置为启用。
     */
    void authorize(Long id, UserAuthorizeRequest request);

    /**
     * 回收授权：清空角色、回到待授权状态，并强制下线该账号全部在线会话。
     */
    void revokeGrant(Long id);

    UserDetailVO detail(Long id);

    PageResult<SysGrantLog> grantsPage(Long id, PageQuery query);

    PageResult<SysLoginLog> loginsPage(Long id, PageQuery query);

    /**
     * 该账号发起的操作日志：按操作账号查询，覆盖历史未落 user_id 的旧记录。
     */
    PageResult<SysAuditLog> auditLogsPage(Long id, PageQuery query);

    /**
     * 账号安全体检：锁定、待授权、未分配角色、长期未登录四类异常一次汇总。
     */
    UserHealthSummaryVO health(int inactiveDays);

    /**
     * 用户生命周期：建号、授权、登录、口令更新与锁定状态合并按时间倒序。
     */
    List<UserTimelineVO> timeline(Long id);

    /**
     * 用户权限全景：角色、数据范围与按模块归集的权限点。
     */
    UserPermissionVO permissions(Long id);

    /**
     * 双账号权限差异：按权限标识比对，输出仅左侧、仅右侧与共有三组。
     */
    UserPermissionDiffVO permissionDiff(Long leftId, Long rightId);

    void forcePasswordChange(Long id);

    void updateProfile(Long id, UpdateUserRequest request);

    void delete(Long id);

    void batchStatus(List<Long> ids, Integer status);

    void batchResetPassword(List<Long> ids);

    /**
     * 排序字段白名单：仅允许账号、最近登录、创建时间，其余一律回退默认顺序。
     */
    static String resolveSortField(String sortField) {
        if (sortField == null) {
            return null;
        }
        return switch (sortField) {
            case "username", "lastLoginTime", "createTime" -> sortField;
            default -> null;
        };
    }

    /** 账号格式：字母开头，3-20 位字母、数字或下划线。 */
    Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{2,19}$");
    /** 手机号格式：11 位大陆手机号。 */
    Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    static boolean isAsc(String sortField, String sortOrder) {
        return resolveSortField(sortField) == null || !"desc".equalsIgnoreCase(sortOrder);
    }

    /** 账号格式：字母开头，3-20 位字母、数字或下划线。 */
    static boolean isUsernameValid(String username) {
        return username != null && USERNAME_PATTERN.matcher(username.trim()).matches();
    }

    /** 手机号格式：空值放行，非空须为 11 位大陆手机号。 */
    static boolean isPhoneValid(String phone) {
        return phone == null || phone.isBlank() || PHONE_PATTERN.matcher(phone.trim()).matches();
    }
}
