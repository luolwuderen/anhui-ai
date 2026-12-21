package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 阈值命中关注清单：按当前区间与系统阈值统一判定，命中项优先展示并可直接下钻明细。
 */
@Data
public class AuditAttentionVO {

    private String rangeLabel;
    private long hitCount;
    private List<AuditAttentionItemVO> items;
    private String note;
}
