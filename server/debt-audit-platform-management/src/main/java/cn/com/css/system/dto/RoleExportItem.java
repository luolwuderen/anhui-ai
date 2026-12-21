package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RoleExportItem {

    private String code;
    private String name;
    private String dataScope;
    private Integer status;
    private String remark;
    private List<Long> menuIds = new ArrayList<>();
}
