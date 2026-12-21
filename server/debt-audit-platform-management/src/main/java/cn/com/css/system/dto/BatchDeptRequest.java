package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

@Data
public class BatchDeptRequest {

    private List<Long> ids;
    private Long deptId;
}
