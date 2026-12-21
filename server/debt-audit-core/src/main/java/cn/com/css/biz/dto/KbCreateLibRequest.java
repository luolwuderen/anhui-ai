package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class KbCreateLibRequest {

    @NotBlank(message = "请输入知识库名称")
    private String name;

    @NotBlank(message = "请选择知识库类型")
    private String type;

    private String description;

    /** 归属范围：GLOBAL 全局（默认）/ PROJECT 项目（仅项目成员可见） */
    private String scope;

    /** 所属项目，scope=PROJECT 时必填 */
    private Long projectId;

    /** 上级知识库，0 或空表示顶级知识库 */
    private Long parentId;

    /** 所属区划，多个用逗号分隔 */
    private String regionCodes;

    /** 切片策略：PARAGRAPH / HEADING / CLAUSE / QA / TABLE / FIXED / CUSTOM，空表示沿用全局 */
    private String sliceStrategy;

    /** 自定义切片参数 JSON，sliceStrategy=CUSTOM 时必填 */
    private String sliceConfig;
}
