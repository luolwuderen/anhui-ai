package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

@Data
public class MenuBatchRequest {

    private List<Long> ids;
    private Integer status;
}
