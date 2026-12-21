package cn.com.css.biz.mapper;

import cn.com.css.biz.entity.BizProjectMember;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface BizProjectMemberMapper extends BaseMapper<BizProjectMember> {

    @Select("select project_id from biz_project_member where user_id = #{userId}")
    List<Long> selectProjectIdsByUserId(@Param("userId") Long userId);
}
