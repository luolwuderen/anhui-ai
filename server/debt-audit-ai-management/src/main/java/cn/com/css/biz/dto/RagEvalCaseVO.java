package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RagEvalCaseVO {

    private Long id;
    private Long libId;
    private String libName;
    private String question;
    private String expectedKeywords;
    private Long expectedDocId;
    private String expectedDocName;
    private Integer topK;
    private String status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
