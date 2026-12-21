package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectIndicatorVO;
import cn.com.css.biz.dto.ProjectKnowledgeVO;
import cn.com.css.biz.dto.ProjectRuleHitVO;

import java.util.List;

/**
 * 执行工作台项目级洞察：规则命中、指标提取值、项目知识库检索。
 * 数据均取自真实执行产物，不做兜底造数。
 */
public interface ProjectInsightService {

    /**
     * 规则命中：取该项目在该任务最近一轮（runId 最大）的审核项。
     */
    List<ProjectRuleHitVO> ruleHits(Long taskId, Long projectId);

    /**
     * 指标提取值：取该项目最新轮次，同一指标编码保留最新一条。
     */
    List<ProjectIndicatorVO> indicators(Long projectId);

    /**
     * 项目知识库：优先按 project_id 绑定项目级知识库检索；该项目没有可见的项目级知识库时，
     * 回落为以项目名称在全库检索，并在结果中标注检索口径。
     */
    ProjectKnowledgeVO knowledge(Long projectId, Integer topK);
}
