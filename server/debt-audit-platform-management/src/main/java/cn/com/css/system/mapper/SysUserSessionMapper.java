package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.system.dto.UserSessionVO;
import cn.com.css.system.entity.SysUserSession;
import org.apache.ibatis.annotations.Param;

public interface SysUserSessionMapper extends BaseMapper<SysUserSession> {

    /**
     * 会话分页：会话表只存 userId，需关联账号表支持按账号筛选与展示。
     */
    IPage<UserSessionVO> selectSessionPage(IPage<UserSessionVO> page,
                                           @Param("keyword") String keyword,
                                           @Param("userId") Long userId,
                                           @Param("ip") String ip,
                                           @Param("status") Integer status);
}
