package cn.com.css.biz.service;

import cn.com.css.biz.dto.IntegrationConfigSaveRequest;
import cn.com.css.biz.dto.IntegrationConfigVO;
import cn.com.css.biz.dto.IntegrationTestVO;

/**
 * 一体化债务系统对接配置：读取（密钥掩码）、保存（SM4 加密）、连通性测试。
 */
public interface IntegrationConfigService {

    IntegrationConfigVO overview();

    IntegrationConfigVO save(IntegrationConfigSaveRequest request);

    IntegrationTestVO test();
}
