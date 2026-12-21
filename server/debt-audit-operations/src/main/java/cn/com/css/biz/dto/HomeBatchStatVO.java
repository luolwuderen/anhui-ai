package cn.com.css.biz.dto;

import lombok.Data;

/**
 * 首页项目总数按发行批次分布。
 */
@Data
public class HomeBatchStatVO {

    private String batch;
    private long totalCount;
    private long reviewedCount;
    private long pendingCount;
}
