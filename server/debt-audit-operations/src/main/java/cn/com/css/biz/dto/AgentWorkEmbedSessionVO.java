package cn.com.css.biz.dto;

/**
 * AgentWork 工作流应用页嵌入会话。
 *
 * @param ready     是否具备启用、地址和密钥等必要配置
 * @param embedUrl  带短期票据的完整嵌入地址；未就绪时为空
 * @param baseUrl   AgentWork 门户地址
 * @param expiresIn 票据有效期（秒）
 * @param message   未就绪原因或补充说明
 */
public record AgentWorkEmbedSessionVO(
        boolean ready,
        String embedUrl,
        String baseUrl,
        Integer expiresIn,
        String message
) {
}
