package cn.com.css.biz.service;

import cn.com.css.biz.dto.SensitiveScanRequest;
import cn.com.css.biz.dto.SensitiveScanVO;

/**
 * 敏感词与一票否决前置扫描（T04-21）：词库命中先于规则引擎执行，红线命中即拦截并留痕；
 * 配置 910B 小模型后追加语义命中（ERNIE 3.0 Tiny），模型不可用时自动回落词库。
 */
public interface SensitiveWordScanService {

    SensitiveScanVO scan(SensitiveScanRequest request);
}
