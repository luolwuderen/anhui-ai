package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.common.annotation.DataScope;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysUser;
import org.apache.ibatis.annotations.Param;

public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * 用户列表分页：排序字段由服务层白名单转换，SQL 内只做固定列分支，不拼接外部入参。
     */
    @DataScope(table = "sys_user")
    IPage<UserVO> selectUserPage(IPage<UserVO> page,
                                 @Param("keyword") String keyword,
                                 @Param("deptId") Long deptId,
                                 @Param("status") Integer status,
                                 @Param("roleId") Long roleId,
                                 @Param("sortField") String sortField,
                                 @Param("sortAsc") boolean sortAsc);

    /**
     * 角色成员分页：不受数据范围限制，角色管理需看到该角色下全部成员。
     */
    IPage<UserVO> selectUserPageByRole(IPage<UserVO> page,
                                       @Param("roleId") Long roleId,
                                       @Param("keyword") String keyword);

    UserVO selectUserVoById(@Param("id") Long id);

    /**
     * 账号安全体检数据源：一次取回账号、登录、锁定与角色数量，避免逐账号查询。
     */
    java.util.List<cn.com.css.system.dto.UserHealthVO> selectUserHealth();

    /**
     * 用户权限点：按已授权且启用的菜单权限标识去重。
     */
    java.util.List<cn.com.css.system.dto.UserPermItemVO> selectUserPerms(@Param("userId") Long userId);

    /**
     * 用户数据范围：多角色时取最宽的一档（ALL > DEPT > SELF）。
     */
    String selectDataScopeByUserId(@Param("userId") Long userId);

    /**
     * 可加入指定角色的候选用户：排除已在该角色下的用户。
     */
    IPage<UserVO> selectCandidatePage(IPage<UserVO> page,
                                      @Param("roleId") Long roleId,
                                      @Param("keyword") String keyword);

    /**
     * 用户授权管理分页：待授权（status=9）与已授权（onlyGranted=true）共用，
     * 同时带出角色名称、角色数据范围与最近一次授权留痕。
     */
    IPage<cn.com.css.system.dto.UserAuthVO> selectAuthorizationPage(IPage<cn.com.css.system.dto.UserAuthVO> page,
                                                                    @Param("keyword") String keyword,
                                                                    @Param("status") Integer status,
                                                                    @Param("roleId") Long roleId,
                                                                    @Param("onlyGranted") boolean onlyGranted);

    /**
     * 组织机构子树：按机关/部门节点取全部下级节点主键，供用户管理按机关查看账号。
     */
    java.util.List<Long> selectDeptSubtreeIds(@Param("deptId") Long deptId);

    /**
     * 按部门集合分页：与 selectUserPage 一致，仅把部门条件换成集合。
     */
    @DataScope(table = "sys_user")
    IPage<UserVO> selectUserPageByDeptIds(IPage<UserVO> page,
                                          @Param("keyword") String keyword,
                                          @Param("status") Integer status,
                                          @Param("roleId") Long roleId,
                                          @Param("deptIds") java.util.List<Long> deptIds,
                                          @Param("sortField") String sortField,
                                          @Param("sortAsc") boolean sortAsc);
}
