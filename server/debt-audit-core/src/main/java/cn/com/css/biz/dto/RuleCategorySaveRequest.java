package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class RuleCategorySaveRequest {

    private Long parentId;
    private String name;
}
