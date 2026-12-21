package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiProviderOverviewVO;
import cn.com.css.biz.dto.AiProviderSaveRequest;
import cn.com.css.biz.dto.AiProviderTestVO;
import cn.com.css.biz.dto.AiProviderVO;
import cn.com.css.biz.dto.AiSceneRouteVO;

import java.util.List;

/**
 * 模型接入管理：供应商配置、全局切换、场景覆盖与连通性测试。
 * 密钥只在保存时加密写入，读取一律返回掩码；配置变更后主动失效解析缓存，即时生效。
 */
public interface AiProviderService {

    AiProviderOverviewVO overview();

    AiProviderVO save(String code, AiProviderSaveRequest request);

    void switchActive(String code);

    void saveScenes(List<AiSceneRouteVO> routes);

    AiProviderTestVO test(String code);
}
