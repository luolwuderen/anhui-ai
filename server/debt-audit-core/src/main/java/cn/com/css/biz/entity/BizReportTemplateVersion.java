package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_report_template_version")
public class BizReportTemplateVersion {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long templateId;
    private String versionNo;
    private String contentHtml;
    private String configJson;
    private String changeNote;
    private String createdBy;
    private String createdName;
    private LocalDateTime createTime;
}
