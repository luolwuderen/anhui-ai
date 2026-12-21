package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class RagEvalRunRequest {

    /** 检索范围，为空表示全库 */
    private Long libId;

    /** 召回条数，未指定时按问题集配置，缺省 5 */
    private Integer topK;
}
