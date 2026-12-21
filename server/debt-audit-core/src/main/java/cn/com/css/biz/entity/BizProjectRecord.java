package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_project_record")
public class BizProjectRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String occurredAt;
    private String content;
    private String tagColor;
    private String tagText;
    private Integer sort;
}
