package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiServiceSaveRequest;
import cn.com.css.biz.dto.AiServiceTestVO;
import cn.com.css.biz.dto.AiServiceVO;

import java.util.List;

/**
 * AI 服务配置（文档解析 / 解析小模型 / 文本向量 / 向量检索库）：
 * 数据库配置优先于 yml，保存后立即回写到运行参数并即时生效；密钥只在保存时加密写入，读取一律返回掩码。
 * 未配置地址时对应能力继续本地降级，不伪造真实服务结果。
 */
public interface AiServiceConfigService {

    /** 启动完成后加载数据库配置，覆盖 yml 注入值。 */
    void applyOnStartup();

    List<AiServiceVO> overview();

    AiServiceVO save(String code, AiServiceSaveRequest request);

    AiServiceTestVO test(String code);

    /** 将数据库配置回写到运行参数，使各客户端下一次调用即使用新地址与密钥。 */
    void applyOverrides();
}
