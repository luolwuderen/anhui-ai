package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_project_declare")
public class BizProjectDeclare {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String itemLabel;
    private String itemValue;
    private Integer sort;
}
