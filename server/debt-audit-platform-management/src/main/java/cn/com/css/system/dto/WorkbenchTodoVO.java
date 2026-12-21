package cn.com.css.system.dto;

import lombok.Data;

/**
 * 工作台待办：count 为 0 时前端不展示，path 为处理入口。
 */
@Data
public class WorkbenchTodoVO {

    private String title;
    private String hint;
    private String path;
    private String tone;
    private long count;
}
