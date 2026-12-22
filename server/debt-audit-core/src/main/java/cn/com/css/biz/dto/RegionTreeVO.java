package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RegionTreeVO {

    private String code;
    private String name;
    private String parentCode;
    private Integer level;
    private List<RegionTreeVO> children = new ArrayList<>();
}
