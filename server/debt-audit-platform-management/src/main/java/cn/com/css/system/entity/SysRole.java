package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_role")
public class SysRole {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String dataScope;
    private Integer status;
    private Integer protectedFlag;
    private String remark;
    /** 项目金额脱敏标记：1 启用 */
    private Integer maskProjectAmount;
    /** 联系人手机号脱敏标记：1 启用 */
    private Integer maskPhone;
}
