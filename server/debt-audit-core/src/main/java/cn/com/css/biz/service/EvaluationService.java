package cn.com.css.biz.service;

import cn.com.css.biz.dto.EvaluationReportVO;

/**
 * 指标评测：按指标统计取到率与漏取率，生成评测报告 V1。
 * 演示环境以确定性模拟数据生成评测结果。
 */
public interface EvaluationService {

    EvaluationReportVO report(String batchNo);

    EvaluationReportVO run();
}
