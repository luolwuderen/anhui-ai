package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_project_approval")
public class BizProjectApproval {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String itemName;
    private String docNo;
    private String itemDate;
    private String status;
    private Integer sort;
}
