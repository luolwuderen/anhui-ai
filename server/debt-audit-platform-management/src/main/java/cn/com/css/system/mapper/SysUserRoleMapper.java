package cn.com.css.system.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysUserRoleMapper {

    int deleteByUserId(@Param("userId") Long userId);

    int countByRoleId(@Param("roleId") Long roleId);

    int countByRoleAndUser(@Param("roleId") Long roleId, @Param("userId") Long userId);

    int countByUserId(@Param("userId") Long userId);

    int deleteByRoleAndUser(@Param("roleId") Long roleId, @Param("userId") Long userId);

    int insertOne(@Param("userId") Long userId, @Param("roleId") Long roleId);

    java.util.List<String> selectRoleNames(@Param("userId") Long userId);

    /** 用户角色编码，用于知识库等数据权限的管理员判定 */
    java.util.List<String> selectRoleCodes(@Param("userId") Long userId);

    /**
     * 统计这些角色下的去重账号数，用于评估菜单变更的影响面。
     */
    long countUsersByRoleIds(@Param("roleIds") java.util.List<Long> roleIds);
}
