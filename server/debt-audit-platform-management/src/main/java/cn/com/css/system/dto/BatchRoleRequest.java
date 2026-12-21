package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

@Data
public class BatchRoleRequest {

    private List<Long> ids;
    private Long roleId;
}
