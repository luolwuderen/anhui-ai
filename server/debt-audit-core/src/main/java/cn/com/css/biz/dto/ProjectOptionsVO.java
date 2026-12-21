package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 项目范围筛选的可选值，均来自项目库现有数据。
 */
@Data
public class ProjectOptionsVO {

    private List<String> regions = new ArrayList<>();
    private List<String> units = new ArrayList<>();
    private List<String> batches = new ArrayList<>();
    private List<String> projectTypes = new ArrayList<>();
    private List<String> fundFields = new ArrayList<>();
}
