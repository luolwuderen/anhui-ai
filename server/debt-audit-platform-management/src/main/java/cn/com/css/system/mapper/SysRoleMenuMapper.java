package cn.com.css.system.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysRoleMenuMapper {

    List<Long> selectMenuIdsByRoleId(@Param("roleId") Long roleId);

    List<Long> selectRoleIdsByMenuId(@Param("menuId") Long menuId);

    int deleteByRoleId(@Param("roleId") Long roleId);

    int deleteByMenuId(@Param("menuId") Long menuId);

    int insertOne(@Param("roleId") Long roleId, @Param("menuId") Long menuId);
}
