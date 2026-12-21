package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import cn.com.css.system.entity.SysRole;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysRoleMapper extends BaseMapper<SysRole> {

    List<String> selectCodesByUserId(@Param("userId") Long userId);

    List<String> selectNamesByUserId(@Param("userId") Long userId);

    /** 批量查询用户角色名称，供操作日志按操作人补齐角色列。 */
    List<cn.com.css.system.dto.UserRoleNameVO> selectRoleNamesByUserIds(@Param("userIds") List<Long> userIds);

    List<String> selectDataScopesByUserId(@Param("userId") Long userId);
}
