package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_project_file")
public class BizProjectFile {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String fileName;
    private String fileSize;
    private Integer requiredFlag;
    private Integer uploadedFlag;
    private Integer sort;
}
