package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 版本发布与备份概览：当前生效版本与发布/备份统计。
 */
@Data
public class ReleaseOverviewVO {

    private String currentVersion;
    private String currentEnv;
    private String publisher;
    private LocalDateTime publishTime;
    private long releaseCount;
    private long rollbackableCount;
    private long backupCount;
    /** 发布成功率（成功 / 已发布记录），无记录时为 0 */
    private double successRate;
}
