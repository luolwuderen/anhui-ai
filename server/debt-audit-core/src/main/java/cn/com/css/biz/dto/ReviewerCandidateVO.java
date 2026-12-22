package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ReviewerCandidateVO {

    private Long userId;
    private String username;
    private String realName;
    private String deptName;
    private String regionCodes;
    private String regionNames;
    private Long activeCount;
}
