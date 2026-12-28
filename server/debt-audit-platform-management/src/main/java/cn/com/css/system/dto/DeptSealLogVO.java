package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DeptSealLogVO {

    private Long id;
    private Long deptId;
    private String action;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createTime;
}
