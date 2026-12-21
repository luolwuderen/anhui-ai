package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.RoleAuthorizationRequest;
import cn.com.css.system.dto.RoleAuthorizationVO;
import cn.com.css.system.dto.RoleDetailVO;
import cn.com.css.system.dto.RoleImportResultVO;
import cn.com.css.system.dto.RoleRequest;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysRole;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface RoleService {

    /**
     * @param all true 返回全部角色（用户授权下拉），false 仅返回启用角色
     */
    List<SysRole> list(boolean all);

    PageResult<SysRole> page(PageQuery query, String keyword, Integer status);

    PageResult<UserVO> pageMembers(Long roleId, PageQuery query, String keyword);

    void removeMember(Long roleId, Long userId);

    PageResult<UserVO> pageCandidates(Long roleId, PageQuery query, String keyword);

    /**
     * 当前为单角色模型：加入新角色会替换用户原有角色，并写入授权台账。
     */
    void addMember(Long roleId, Long userId);

    void batchStatus(List<Long> ids, Integer status);

    RoleDetailVO detail(Long roleId);

    String exportJson();

    RoleImportResultVO importJson(MultipartFile file);

    Long create(RoleRequest request);

    void update(Long id, RoleRequest request);

    void delete(Long id);

    List<Long> menuIds(Long roleId);

    /**
     * 角色授权管理视图：菜单授权、数据范围与敏感字段标记一次返回。
     */
    RoleAuthorizationVO authorization(Long roleId);

    /**
     * 保存角色授权：菜单授权与数据范围一并落库；三员角色只读。
     */
    void saveAuthorization(Long roleId, RoleAuthorizationRequest request);

    void saveMenus(Long roleId, List<Long> menuIds);
}
