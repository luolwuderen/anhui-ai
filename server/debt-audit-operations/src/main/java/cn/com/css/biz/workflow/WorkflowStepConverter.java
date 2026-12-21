package cn.com.css.biz.workflow;

import cn.com.css.biz.dto.WorkflowStepVO;
import cn.com.css.biz.entity.BizWorkflowStep;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 步骤编排模型转换：实体（config_json）⇄ 执行域对象 ⇄ 接口 VO。
 */
public final class WorkflowStepConverter {

    private WorkflowStepConverter() {
    }

    public static WorkflowStep toDomain(BizWorkflowStep entity, ObjectMapper objectMapper) {
        WorkflowStep step = new WorkflowStep();
        step.setId(entity.getId());
        step.setNodeCode(entity.getNodeCode());
        step.setNodeName(entity.getNodeName());
        step.setOrder(entity.getStepOrder() == null ? 0 : entity.getStepOrder());
        step.setEnabledWhen(entity.getEnabledWhen());
        step.setPolicy(entity.getPolicy());
        step.setLayoutX(entity.getLayoutX());
        step.setLayoutY(entity.getLayoutY());
        step.setConfig(readConfig(entity.getConfigJson(), objectMapper));
        return step;
    }

    public static BizWorkflowStep toEntity(WorkflowStep step, Long workflowId, ObjectMapper objectMapper) {
        BizWorkflowStep entity = new BizWorkflowStep();
        entity.setWorkflowId(workflowId);
        entity.setNodeCode(step.getNodeCode());
        entity.setNodeName(step.getNodeName());
        entity.setStepOrder(step.getOrder());
        entity.setEnabledWhen(blankToNull(step.getEnabledWhen()));
        entity.setPolicy(blankToNull(step.getPolicy()));
        entity.setLayoutX(step.getLayoutX());
        entity.setLayoutY(step.getLayoutY());
        entity.setConfigJson(writeConfig(step.getConfig(), objectMapper));
        return entity;
    }

    public static WorkflowStepVO toVO(WorkflowStep step) {
        WorkflowStepVO vo = new WorkflowStepVO();
        vo.setId(step.getId());
        vo.setNodeCode(step.getNodeCode());
        vo.setNodeName(step.getNodeName());
        vo.setStepOrder(step.getOrder());
        vo.setEnabledWhen(step.getEnabledWhen());
        vo.setPolicy(step.getPolicy());
        vo.setConfig(step.getConfig() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(step.getConfig()));
        vo.setLayoutX(step.getLayoutX());
        vo.setLayoutY(step.getLayoutY());
        return vo;
    }

    public static WorkflowStep fromVO(WorkflowStepVO vo, int index) {
        WorkflowStep step = new WorkflowStep();
        step.setId(vo.getId());
        step.setNodeCode(vo.getNodeCode() == null ? null : vo.getNodeCode().trim());
        step.setNodeName(vo.getNodeName());
        step.setOrder((index + 1) * 10);
        step.setEnabledWhen(vo.getEnabledWhen());
        step.setPolicy(vo.getPolicy());
        step.setConfig(vo.getConfig() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(vo.getConfig()));
        step.setLayoutX(vo.getLayoutX() == null ? 160 + index * 260 : vo.getLayoutX());
        step.setLayoutY(vo.getLayoutY() == null ? 160 : vo.getLayoutY());
        return step;
    }

    private static Map<String, Object> readConfig(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            throw new BizException("步骤配置解析失败：" + e.getMessage());
        }
    }

    private static String writeConfig(Map<String, Object> config, ObjectMapper objectMapper) {
        if (config == null || config.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new BizException("步骤配置序列化失败：" + e.getMessage());
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
