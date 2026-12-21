package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 规则批量操作请求：批量启用 / 停用传 status，批量删除忽略 status。
 */
@Data
public class RuleBatchRequest {

    private List<Long> ids;
    private String status;
}
