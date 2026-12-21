package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_dept")
public class SysDept {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private String name;
    private String code;
    /** ORG 机关 / DEPT 部门 */
    private String deptType;
    private String leader;
    private String sealUrl;
    private String dataScope;
    private Integer status;
    private Integer sort;
}
