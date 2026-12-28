package cn.com.css.biz.service;

import cn.com.css.biz.dto.RevenueBenchmarkSaveRequest;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

public interface RevenueBenchmarkService {

    PageResult<BizRevenueBenchmark> page(PageQuery query, String incomeType, String status, String keyword);

    BizRevenueBenchmark save(RevenueBenchmarkSaveRequest request);

    void delete(Long id);
}
