package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ParseStatsVO {

    private long total;
    private long success;
    private long failed;
    private long running;
    private double successRate;
    private long avgElapsedMs;
    private long stampTotal;
}
