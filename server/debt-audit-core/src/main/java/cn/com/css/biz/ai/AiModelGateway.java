package cn.com.css.biz.ai;

import cn.com.css.biz.ai.enums.AiChatScene;

/**
 * 平台模型网关（T05-16）：
 * 场景→模型路由、思考开关（chat_template_kwargs.enable_thinking / thinking）、
 * reasoning 三种形态剥离、流式末帧 choices 判空、用量记账、429/5xx 自动降级。
 */
public interface AiModelGateway {

    boolean isConfigured();

    AiChatResult chat(AiChatScene scene, String system, String user);

    AiChatResult chat(AiChatScene scene, String system, String user, boolean thinking);

    /** 执行链路可透传项目 ID，用量按项目核算（看板“按项目分布”与配额预算使用） */
    AiChatResult chat(AiChatScene scene, String system, String user, boolean thinking, Long projectId);

    AiChatResult chatStream(AiChatScene scene, String system, String user);

    /** 连通性探测：单次调用、不写用量、不占配额，供「模型接入」页测试按钮使用。 */
    AiChatResult probe(AiModelCandidate candidate, String system, String user);
}
