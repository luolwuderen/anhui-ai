package cn.com.css.biz.service;

import cn.com.css.biz.dto.DocClassifyRequest;
import cn.com.css.biz.dto.DocClassifyVO;

/**
 * 文档类型自动分类（T04-20）：ERNIE 3.0 Tiny 优先，未部署或低置信时按标题/关键词规则判定并转人工。
 */
public interface DocClassifyService {

    DocClassifyVO classify(DocClassifyRequest request);

    DocClassifyVO classify(String fileName, String text);
}
