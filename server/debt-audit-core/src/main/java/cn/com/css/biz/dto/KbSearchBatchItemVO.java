package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量检索单条结果（T11-05）。
 * source：L1/L2 表示两级缓存命中，COMPUTED 表示本次计算，REUSED 表示同批次重复查询复用。
 */
@Data
public class KbSearchBatchItemVO {

    private String query;
    private String source;
    private Boolean cacheHit;
    private Boolean reused;
    private List<KbSearchResultVO> results;
}
