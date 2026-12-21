package cn.com.css.biz.service;

import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotProjectVO;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 试点运行报告渲染：输出 Word 兼容的 HTML 文档。
 */
public final class PilotReportRenderer {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private PilotReportRenderer() {
    }

    public static String render(PilotBatchVO batch, List<PilotProjectVO> projects,
                                QualitySampleStatsVO sampleStats, List<QualitySampleVO> samples,
                                String generatedBy) {
        StringBuilder html = new StringBuilder(8192);
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"><title>")
                .append(esc(batch.getBatchNo())).append(" 试点运行报告</title><style>")
                .append(css()).append("</style></head><body>");
        html.append("<div class=\"doc\">");
        html.append("<h1>专项债券项目 AI 智能审核试点运行报告</h1>");
        html.append("<p class=\"sub\">全链路贯通与试点运行（W8）</p>");
        html.append("<p class=\"meta\">批次编号：").append(esc(batch.getBatchNo()))
                .append("　　生成时间：").append(DATE_TIME.format(LocalDateTime.now()))
                .append("　　生成人：").append(esc(generatedBy)).append("</p>");

        html.append("<h2>一、批次概况</h2>");
        html.append("<table class=\"kv\">");
        kv(html, "试点批次", batch.getName());
        kv(html, "申报批次", batch.getBatchName());
        kv(html, "关联任务", batch.getTaskName());
        kv(html, "批次状态", statusText(batch.getStatus()));
        kv(html, "执行轮次", batch.getRoundNo() == null ? "—" : "第 " + batch.getRoundNo() + " 轮");
        kv(html, "试点项目数", String.valueOf(value(batch.getProjectCount())));
        kv(html, "启动时间", timeText(batch.getStartTime()));
        kv(html, "完成时间", timeText(batch.getEndTime()));
        kv(html, "试点负责人", batch.getOperator());
        html.append("</table>");

        html.append("<h2>二、性能指标</h2>");
        html.append("<table class=\"data\"><tr><th>指标</th><th>实测值</th><th>目标</th><th>结论</th></tr>");
        html.append("<tr><td>单项目平均耗时</td><td>").append(duration(batch.getAvgDuration()))
                .append("</td><td>≤ 5 分钟</td><td>").append(target(notExceed(batch.getAvgDuration(), 300)))
                .append("</td></tr>");
        html.append("<tr><td>P95 单项目耗时</td><td>").append(seconds(batch.getP95Duration()))
                .append("</td><td>≤ 5 分钟</td><td>").append(target(batch.getP95Duration() == null || batch.getP95Duration() <= 300))
                .append("</td></tr>");
        html.append("<tr><td>最大单项目耗时</td><td>").append(seconds(batch.getMaxDuration()))
                .append("</td><td>≤ 5 分钟</td><td>").append(target(batch.getMaxDuration() == null || batch.getMaxDuration() <= 300))
                .append("</td></tr>");
        html.append("<tr><td>处理吞吐</td><td>").append(throughput(batch.getThroughput()))
                .append("</td><td>—</td><td>—</td></tr>");
        html.append("</table>");

        html.append("<h2>三、项目审核结果</h2>");
        long pass = projects.stream().filter(p -> "PASS".equals(p.getStatus())).count();
        long fail = projects.stream().filter(p -> "FAIL".equals(p.getStatus())).count();
        long insufficient = projects.stream().filter(p -> "INSUFFICIENT".equals(p.getStatus())).count();
        html.append("<p class=\"tip\">合计 ").append(projects.size()).append(" 个项目：通过 ").append(pass)
                .append(" 个，不通过 ").append(fail).append(" 个，依据不足 ").append(insufficient).append(" 个。</p>");
        html.append("<table class=\"data\"><tr><th>序号</th><th>项目名称</th><th>项目编码</th><th>申报单位</th>")
                .append("<th>审核结论</th><th>风险等级</th><th>耗时</th></tr>");
        int index = 1;
        for (PilotProjectVO project : projects) {
            html.append("<tr><td>").append(index++).append("</td><td>").append(esc(project.getProjectName()))
                    .append("</td><td>").append(esc(project.getProjectCode()))
                    .append("</td><td>").append(esc(project.getUnit()))
                    .append("</td><td>").append(conclusionText(project.getStatus()))
                    .append("</td><td>").append(riskText(project.getRiskLevel()))
                    .append("</td><td>").append(seconds(project.getDuration())).append("</td></tr>");
        }
        if (projects.isEmpty()) {
            html.append("<tr><td colspan=\"7\" class=\"empty\">本批次暂无试点项目结果</td></tr>");
        }
        html.append("</table>");

        html.append("<h2>四、结论质量抽检</h2>");
        html.append("<table class=\"kv\">");
        kv(html, "抽检样本数", String.valueOf(value(sampleStats.getTotal())));
        kv(html, "一致 / 不一致", value(sampleStats.getConsistent()) + " / " + value(sampleStats.getInconsistent()));
        kv(html, "抽检一致率", rateText(sampleStats.getRate()));
        kv(html, "一致率目标", "≥ 90%（" + target(batch.getConsistencyRate() != null
                && batch.getConsistencyRate().compareTo(BigDecimal.valueOf(90)) >= 0) + "）");
        html.append("</table>");
        if (samples != null && !samples.isEmpty()) {
            html.append("<table class=\"data\"><tr><th>抽检编号</th><th>项目</th><th>审核项</th>")
                    .append("<th>AI 结论</th><th>人工结论</th><th>一致性</th><th>差异说明</th></tr>");
            for (QualitySampleVO sample : samples) {
                html.append("<tr><td>").append(esc(sample.getSampleNo()))
                        .append("</td><td>").append(esc(sample.getProjectName()))
                        .append("</td><td>").append(esc(sample.getDim()))
                        .append("</td><td>").append(conclusionText(sample.getAiConclusion()))
                        .append("</td><td>").append(conclusionText(sample.getHumanConclusion()))
                        .append("</td><td>").append(sample.getConsistent() != null && sample.getConsistent() == 1 ? "一致" : "不一致")
                        .append("</td><td>").append(esc(sample.getDiffReason())).append("</td></tr>");
            }
            html.append("</table>");
        }

        html.append("<h2>五、结论与建议</h2>");
        boolean perfOk = notExceed(batch.getAvgDuration(), 300)
                && (batch.getP95Duration() == null || batch.getP95Duration() <= 300);
        boolean qualityOk = sampleStats.getRate() != null
                && sampleStats.getRate().compareTo(BigDecimal.valueOf(90)) >= 0;
        html.append("<p>1. 性能方面：").append(perfOk
                        ? "单项目平均耗时与 P95 均满足不超过 5 分钟的要求，可支撑正式批次批量运行。"
                        : "存在单项目耗时超出 5 分钟的情况，建议核查慢环节并优化后再扩大试点范围。")
                .append("</p>");
        html.append("<p>2. 质量方面：").append(qualityOk
                        ? "抽检一致率达到 90% 以上，AI 审核结论具备可用性；不一致样本已记录并纳入规则优化。"
                        : "抽检一致率低于 90%，建议针对不一致样本补充规则、指标与提示词，并组织专项回归。")
                .append("</p>");
        html.append("<p>3. 运行建议：").append("试点批次执行期间保留人工复核与报告归档环节，")
                .append("按批次沉淀配置资产（任务配置、规则、指标、报告模板），形成可复用的上线基线。")
                .append("</p>");

        html.append("<div class=\"sign\"><span>编制：").append(esc(generatedBy))
                .append("</span><span>复核：").append(esc(batch.getOperator()))
                .append("</span><span>日期：").append(DATE_TIME.format(LocalDateTime.now()).substring(0, 10))
                .append("</span></div>");
        html.append("</div></body></html>");
        return html.toString();
    }

    private static void kv(StringBuilder html, String key, String value) {
        html.append("<tr><th>").append(esc(key)).append("</th><td>")
                .append(esc(value == null || value.isBlank() ? "—" : value)).append("</td></tr>");
    }

    private static String target(boolean ok) {
        return ok ? "达标" : "未达标";
    }

    private static boolean notExceed(BigDecimal value, int limit) {
        return value == null || value.compareTo(BigDecimal.valueOf(limit)) <= 0;
    }

    private static int value(Integer value) {
        return value == null ? 0 : value;
    }

    private static String timeText(LocalDateTime time) {
        return time == null ? "—" : DATE_TIME.format(time);
    }

    private static String seconds(Integer seconds) {
        return seconds == null ? "—" : seconds + " 秒";
    }

    private static String duration(BigDecimal seconds) {
        return seconds == null ? "—" : seconds.stripTrailingZeros().toPlainString() + " 秒";
    }

    private static String throughput(BigDecimal value) {
        return value == null ? "—" : value.stripTrailingZeros().toPlainString() + " 项目/小时";
    }

    private static String rateText(BigDecimal rate) {
        return rate == null ? "—" : rate.stripTrailingZeros().toPlainString() + "%";
    }

    private static String statusText(String status) {
        if (status == null) {
            return "—";
        }
        return switch (status) {
            case "DRAFT" -> "待启动";
            case "RUNNING" -> "运行中";
            case "COMPLETED" -> "已完成";
            case "STOPPED" -> "已终止";
            default -> status;
        };
    }

    private static String conclusionText(String code) {
        if (code == null) {
            return "—";
        }
        return switch (code) {
            case "PASS" -> "通过";
            case "FAIL" -> "不通过";
            case "INSUFFICIENT" -> "依据不足";
            case "PENDING" -> "待执行";
            default -> code;
        };
    }

    private static String riskText(String code) {
        if (code == null) {
            return "—";
        }
        return switch (code) {
            case "LOW" -> "低";
            case "MID" -> "中";
            case "HIGH" -> "高";
            default -> code;
        };
    }

    private static String css() {
        return "body{background:#fff;margin:0;font-family:\"FangSong\",\"STFangsong\",serif;color:#1f2937;}"
                + ".doc{max-width:760px;margin:0 auto;padding:36px 44px 48px;}"
                + "h1{font-size:22px;text-align:center;font-family:\"SimHei\",sans-serif;margin:0 0 6px;}"
                + ".sub{text-align:center;color:#4b5563;font-size:12.5px;margin:0 0 6px;}"
                + ".meta{text-align:center;color:#6b7280;font-size:11.5px;margin:0 0 22px;}"
                + "h2{font-size:14px;font-family:\"SimHei\",sans-serif;margin:22px 0 8px;}"
                + "p{font-size:12.5px;line-height:2;margin:6px 0;text-align:justify;}"
                + ".tip{color:#4b5563;}"
                + "table{border-collapse:collapse;width:100%;margin:6px 0 12px;}"
                + "table.kv th{width:110px;text-align:left;}"
                + "table.kv th,table.kv td,table.data th,table.data td{border:1px solid #d1d5db;padding:6px 8px;font-size:11.5px;}"
                + "table.data th{background:#f3f4f6;font-weight:600;}"
                + "table.data td{text-align:center;}"
                + ".empty{color:#9ca3af;}"
                + ".sign{display:flex;gap:40px;justify-content:flex-end;margin-top:36px;font-size:12px;color:#374151;}";
    }

    public static String esc(String value) {
        if (value == null) {
            return "—";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
