package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_region")
public class BizRegion {

    @TableId
    private String code;
    private String name;
    private String parentCode;
    private Integer level;
    private Integer sortNo;
    private Integer status;
}
