package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_report_template")
public class BizReportTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String version;
    private String contentHtml;
    private String configJson;
    private Integer status;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
