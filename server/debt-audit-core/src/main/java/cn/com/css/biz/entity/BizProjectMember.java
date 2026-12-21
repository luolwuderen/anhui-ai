package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 项目成员：业务人员与项目的归属关系，决定其可见的项目与项目知识库。
 */
@Data
@TableName("biz_project_member")
public class BizProjectMember {

    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_HANDLER = "HANDLER";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private Long userId;
    private String memberRole;
    private LocalDateTime createTime;
}
