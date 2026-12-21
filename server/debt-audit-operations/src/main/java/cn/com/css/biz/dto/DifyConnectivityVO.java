package cn.com.css.biz.dto;

import lombok.Data;

/**
 * Dify 连通性探测结果：探测参数接口，失败时回传具体原因。
 */
@Data
public class DifyConnectivityVO {

    private boolean ok;
    private String message;
    private long elapsedMs;
}
