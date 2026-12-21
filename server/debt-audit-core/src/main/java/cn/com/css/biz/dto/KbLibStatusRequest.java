package cn.com.css.biz.dto;

import lombok.Data;

/** 知识库启停请求：ENABLED 启用 / DISABLED 停用 */
@Data
public class KbLibStatusRequest {

    private String status;
}
