package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 执行工作台项目知识库检索结果：带检索口径，区分「项目级知识库」与「全库回落」。
 */
@Data
public class ProjectKnowledgeVO {

    /** 检索口径：PROJECT 项目级知识库 / GLOBAL 全库回落 */
    private String scope;
    /** 命中的项目级知识库 ID，scope=GLOBAL 时为空 */
    private Long libId;
    /** 命中的项目级知识库名称，scope=GLOBAL 时为空 */
    private String libName;
    /** 检索片段，按融合得分倒序 */
    private List<KbSearchResultVO> results;
}
