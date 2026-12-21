package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportAnnotationVO {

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
