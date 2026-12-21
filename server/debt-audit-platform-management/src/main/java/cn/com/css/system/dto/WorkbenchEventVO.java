package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作台事件流：来自操作日志，timeLabel 为服务端格式化后的展示时间。
 */
@Data
public class WorkbenchEventVO {

    private String timeLabel;

    /** 原始发生时间，由服务层格式化为 timeLabel（避免依赖数据库方言的日期格式化函数）。 */
    private LocalDateTime createTime;
    private String operator;
    private String module;
    private String content;
    private String result;
    private String level;
}
