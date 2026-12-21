package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_report_annotation")
public class BizReportAnnotation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reportId;
    private Long userId;
    private String userName;
    private String quote;
    private String note;
    private String type;
    private String chapter;
    private LocalDateTime createTime;
}
