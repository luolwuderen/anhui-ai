package cn.com.css.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 审计对象追踪列表：按操作次数排序的 TOP 对象，供审计工作台选择下钻。
 */
@Data
public class AuditObjectListVO {

    private String rangeLabel;
    private String note;
    private List<AuditObjectRowVO> objects;
}
