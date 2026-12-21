package cn.com.css.system.dto;

import lombok.Data;

/**
 * 组织机构列表行：带直接账号数与含下级账号数，供用户管理页树与部门表展示。
 */
@Data
public class DeptOverviewVO {

    private Long id;
    private Long parentId;
    private String name;
    private String code;
    private String deptType;
    private String leader;
    private String sealUrl;
    private Integer status;
    private Integer sort;
    private long userCount;
    private long totalUserCount;
}
