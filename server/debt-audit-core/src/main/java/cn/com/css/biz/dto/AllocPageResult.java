package cn.com.css.biz.dto;

import cn.com.css.common.api.PageResult;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AllocPageResult extends PageResult<AllocProjectVO> {

    private long pendingTotal;
    private long assignedTotal;

    public static AllocPageResult of(long total, java.util.List<AllocProjectVO> records,
                                     long pendingTotal, long assignedTotal) {
        AllocPageResult result = new AllocPageResult();
        result.setTotal(total);
        result.setRecords(records);
        result.setPendingTotal(pendingTotal);
        result.setAssignedTotal(assignedTotal);
        return result;
    }
}
