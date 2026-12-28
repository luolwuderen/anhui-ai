package cn.com.css.biz.service;

import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizAuditReportItem;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 项目审核报告渲染：把项目、审核项、复核结论按模板占位渲染为公文版式 HTML。
 * 模板正文中的占位标签（data-field）与 {{FIELD}} 文本占位均在此替换；
 * 缺少模板时退回内置五章制式正文。
 */
public final class ReportHtmlRenderer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");
    private static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Pattern CHIP = Pattern.compile(
            "<span[^>]*data-field=\"([A-Z_]+)\"[^>]*>.*?</span>", Pattern.DOTALL);
    private static final Pattern BRACE = Pattern.compile("\\{\\{([A-Z_]+)}}");

    private ReportHtmlRenderer() {
    }

    public static String render(BizAuditReport report, BizProject project, BizTask task,
                                List<BizAuditReportItem> items, String templateHtml) {
        return render(report, project, task, items, templateHtml, null);
    }

    public static String render(BizAuditReport report, BizProject project, BizTask task,
                                List<BizAuditReportItem> items, String templateHtml, SignInfo sign) {
        boolean locked = !BizAuditReport.STATUS_DRAFT.equals(report.getStatus());
        Map<String, String> values = new HashMap<>();
        values.put("REPORT_NO", esc(report.getReportNo()));
        values.put("GEN_DATE", esc(formatDate(locked ? report.getFinalizedTime() : report.getGeneratedTime())));
        values.put("PROJECT_NAME", esc(report.getProjectName()));
        values.put("PROJECT_CODE", esc(report.getProjectCode()));
        values.put("UNIT", esc(project == null ? "—" : project.getUnit()));
        values.put("BATCH", esc(report.getBatchName()));
        values.put("REGION", esc(project == null ? "—" : project.getRegion()));
        values.put("PROJECT_TYPE", esc(project == null ? "—" : projectTypeText(project)));
        values.put("APPLY_AMOUNT", esc(amountText(project == null ? null : project.getApplyAmount())));
        // MATURITY 是报告模板历史占位编码，业务含义为“债券期限”；新增 BOND_TERM 作为语义明确的别名。
        String bondTerm = bondTermText(project);
        values.put("MATURITY", esc(blankToDash(bondTerm)));
        values.put("BOND_TERM", esc(blankToDash(bondTerm)));
        values.put("CONCLUSION", esc(conclusionText(report.getConclusion())));
        values.put("RISK_LEVEL", esc(riskText(report.getRiskLevel())));
        values.put("REVIEW_OPINION", esc(blankToDash(report.getRemark() != null
                ? report.getRemark() : reviewOpinion(items))));

        values.put("PROJECT_TABLE", projectTable(report, project));
        values.put("CONCLUSION_BLOCK", conclusionBlock(report, items, locked));
        values.put("ITEMS_TABLE", itemsTable(items, locked));
        values.put("SUGGESTION_BLOCK", suggestionBlock(report));
        values.put("TRACE_BLOCK", traceBlock(report, task, items));
        values.put("SIGN_BLOCK", signBlock(report, locked, sign));

        String body = templateHtml == null || templateHtml.isBlank() ? defaultTemplate() : templateHtml;
        body = replaceChips(body, values);
        if (!body.contains("一、项目基本情况")) {
            body = defaultTemplate();
            body = replaceChips(body, values);
        }
        String watermark = BizAuditReport.STATUS_DRAFT.equals(report.getStatus())
                ? BizAuditReport.WATERMARK_DRAFT : BizAuditReport.WATERMARK_FINAL;
        StringBuilder html = new StringBuilder("<div class=\"paper\">");
        html.append("<div class=\"paper-watermark\"><span>").append(esc(watermark)).append("</span></div>");
        html.append(body);
        if (locked && sign != null && "CA".equals(sign.mode())) {
            html.append("<div class=\"stamp\">电子签章<br/>已加盖</div>");
        }
        html.append("</div>");
        return html.toString();
    }

    private static String defaultTemplate() {
        return "<h1>专项债券项目发行审核报告</h1>"
                + "<p class=\"doc-sub\">（AI 辅助审核 + 人工复核确认）</p>"
                + "<p class=\"doc-no\">报告编号：<span class=\"te-ph\" data-field=\"REPORT_NO\"></span>"
                + "　　生成日期：<span class=\"te-ph\" data-field=\"GEN_DATE\"></span></p>"
                + "<h2>一、项目基本情况</h2><span data-field=\"PROJECT_TABLE\"></span>"
                + "<h2>二、审核结论</h2><span data-field=\"CONCLUSION_BLOCK\"></span>"
                + "<h2>三、审核明细</h2><span data-field=\"ITEMS_TABLE\"></span>"
                + "<h2>四、处理建议</h2><span data-field=\"SUGGESTION_BLOCK\"></span>"
                + "<h2>五、追溯与留痕</h2><span data-field=\"TRACE_BLOCK\"></span>"
                + "<span data-field=\"SIGN_BLOCK\"></span>";
    }

    private static String replaceChips(String html, Map<String, String> values) {
        String next = replace(html, CHIP, values);
        return replace(next, BRACE, values);
    }

    private static String replace(String html, Pattern pattern, Map<String, String> values) {
        Matcher matcher = pattern.matcher(html);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = values.get(key);
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? matcher.group() : value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String projectTable(BizAuditReport report, BizProject project) {
        StringBuilder sb = new StringBuilder("<table class=\"rpt-info\"><tbody>");
        row(sb, "项目名称", report.getProjectName(), "项目编码", report.getProjectCode());
        row(sb, "申报单位", project == null ? "—" : project.getUnit(), "申报批次", report.getBatchName());
        row(sb, "项目类型", projectTypeText(project), "所属地区", project == null ? "—" : project.getRegion());
        row(sb, "本次申请金额", amountText(project == null ? null : project.getApplyAmount()),
                "债券期限", bondTermText(project));
        row(sb, "审核方式", "AI 辅助审核 + 人工复核", "风险等级", riskText(report.getRiskLevel()));
        sb.append("</tbody></table>");
        return sb.toString();
    }

    private static void row(StringBuilder sb, String k1, String v1, String k2, String v2) {
        sb.append("<tr><th>").append(esc(k1)).append("</th><td>").append(esc(blankToDash(v1)))
                .append("</td><th>").append(esc(k2)).append("</th><td>").append(esc(blankToDash(v2)))
                .append("</td></tr>");
    }

    private static String conclusionBlock(BizAuditReport report, List<BizAuditReportItem> items, boolean locked) {
        long pass = items.stream().filter(i -> "PASS".equals(i.getAiConclusion())).count();
        long fail = items.stream().filter(i -> "FAIL".equals(i.getAiConclusion())).count();
        long lack = items.stream().filter(i -> "INSUFFICIENT".equals(i.getAiConclusion())).count();
        String overall = conclusionText(report.getConclusion());
        String color = "PASS".equals(report.getConclusion()) ? "#1a8a5c"
                : "FAIL".equals(report.getConclusion()) ? "#bf3a2b" : "#b87810";
        String conclusionLead = locked
                ? "经人工逐项复核确认，本项目审核结论为："
                : "AI 初审建议结论（尚未经人工逐项复核确认）为：";
        StringBuilder sb = new StringBuilder("<p>依据本次任务适用的评审规则，系统对项目申报材料开展了材料完整性、"
                + "数据一致性、收益平衡与合规性审核，共形成 ").append(items.size()).append(" 条审核意见，其中 AI 建议通过 ")
                .append(pass).append(" 项、建议不通过 ").append(fail).append(" 项、依据不足 ").append(lack)
                .append(" 项。</p><p>").append(conclusionLead).append("<b style=\"color:")
                .append(color).append("\">").append(esc(overall)).append("</b>，风险等级 <b>")
                .append(esc(riskText(report.getRiskLevel()))).append("</b>")
                .append(locked ? "，报告已锁定并生成 PDF 留痕。" : "（当前为初稿，待人工复核确认）。").append("</p>");
        String opinion = report.getRemark() != null && !report.getRemark().isBlank()
                ? report.getRemark() : reviewOpinion(items);
        if (opinion != null) {
            sb.append("<p>复核意见：").append(esc(opinion)).append("</p>");
        }
        return sb.toString();
    }

    private static String itemsTable(List<BizAuditReportItem> items, boolean locked) {
        StringBuilder sb = new StringBuilder("<table class=\"rpt-items\"><thead><tr><th style=\"width:34px\">序号</th>"
                + "<th style=\"width:16%\">审核项</th><th style=\"width:17%\">审核规则</th><th>AI 分析摘要</th>"
                + "<th style=\"width:70px\">AI 评审结论</th>");
        if (locked) {
            sb.append("<th style=\"width:16%\">确认意见</th><th style=\"width:70px\">确认结论</th>");
        }
        sb.append("</tr></thead><tbody>");
        if (items.isEmpty()) {
            sb.append("<tr><td colspan=\"").append(locked ? 7 : 5)
                    .append("\" style=\"color:#9ca3af\">—</td></tr>");
        }
        for (BizAuditReportItem item : items) {
            sb.append("<tr><td style=\"text-align:center\">").append(item.getSort() == null ? "" : item.getSort())
                    .append("</td><td>").append(esc(blankToDash(item.getDim())))
                    .append("</td><td style=\"font-size:11px\">").append(esc(blankToDash(item.getRuleCode())))
                    .append(" ").append(esc(blankToDash(item.getRuleDesc())))
                    .append("</td><td style=\"font-size:11px\">").append(esc(blankToDash(item.getAiBasis())))
                    .append("</td><td style=\"text-align:center;font-weight:700;color:")
                    .append(conclusionColor(item.getAiConclusion())).append("\">")
                    .append(esc(conclusionText(item.getAiConclusion()))).append("</td>");
            if (locked) {
                sb.append("<td style=\"font-size:11px\">").append(esc(blankToDash(item.getConfirmOpinion())))
                        .append("</td><td style=\"text-align:center;font-weight:700;color:")
                        .append(conclusionColor(item.getConfirmConclusion())).append("\">")
                        .append(esc(conclusionText(item.getConfirmConclusion() == null
                                ? item.getAiConclusion() : item.getConfirmConclusion()))).append("</td>");
            }
            sb.append("</tr>");
        }
        sb.append("</tbody></table>");
        return sb.toString();
    }

    private static String suggestionBlock(BizAuditReport report) {
        String text;
        if ("FAIL".equals(report.getConclusion())) {
            text = "建议暂缓本次专项债券申报，申报单位应针对不通过项逐项整改：补正材料、修正测算口径，"
                    + "达到评审规则要求后重新提交审核。";
        } else if ("INSUFFICIENT".equals(report.getConclusion())) {
            text = "建议暂缓出具审核意见，待申报单位补齐缺失材料、明确关键数据依据后重新组织评审。";
        } else {
            text = "建议按程序提交发行审核，并在发行后加强项目资金使用与建设进度监管，按年度开展绩效评价。";
        }
        return "<p>" + text + "</p>";
    }

    private static String traceBlock(BizAuditReport report, BizTask task, List<BizAuditReportItem> items) {
        StringBuilder sb = new StringBuilder("<div class=\"rpt-trace\">");
        sb.append("<p><b>① 依据的知识条文：</b>本次审核适用的政策条文与评审标准来源于债务知识库，"
                + "各审核项的知识依据可在规则库管理对应规则详情中查看。</p>");
        sb.append("<p><b>② 引用的指标数据：</b>审核所用指标取自申报材料原文提取记录，"
                + "包括《实施方案》《财务评价报告》《法律意见书》等，提取来源与定位见审核明细。</p>");
        sb.append("<p><b>③ 应用的评审规则：</b>本次共应用 ").append(items.size()).append(" 项审核规则");
        if (task != null) {
            sb.append("，所属任务「").append(esc(task.getName())).append("」");
        }
        sb.append("。</p>");
        sb.append("<p><b>④ 复核留痕：</b>复核人 ").append(esc(blankToDash(report.getFinalizedName())))
                .append("，复核时间 ").append(esc(formatTime(report.getFinalizedTime())))
                .append("，复核意见：").append(esc(blankToDash(report.getRemark() != null
                        && !report.getRemark().isBlank() ? report.getRemark() : reviewOpinion(items))))
                .append("。</p>");
        long confirmed = items.stream().filter(i -> Integer.valueOf(1).equals(i.getConfirmed())).count();
        sb.append("<p>审核项确认 ").append(confirmed).append(" / ").append(items.size())
                .append(" 项；报告生成人 ").append(esc(blankToDash(report.getGeneratedName())))
                .append("，生成时间 ").append(esc(formatTime(report.getGeneratedTime()))).append("。</p>");
        sb.append("</div>");
        return sb.toString();
    }

    private static String signBlock(BizAuditReport report, boolean locked, SignInfo sign) {
        StringBuilder sb = new StringBuilder("<div class=\"sign\">审核单位：财政评审中心<br/>经办人：")
                .append(esc(blankToDash(report.getGeneratedName())))
                .append("　　复核人：").append(esc(locked ? blankToDash(report.getFinalizedName()) : "（待确认）"))
                .append("<br/>").append(esc(formatDate(locked ? report.getFinalizedTime() : report.getGeneratedTime())));
        if (locked) {
            sb.append("<br/>正文摘要（SM3）：")
                    .append(esc(blankToDash(sign == null ? null : sign.contentSm3())));
            if (sign != null && "CA".equals(sign.mode())) {
                sb.append("<br/>电子签章：").append(esc(blankToDash(sign.signNo())));
                if (sign.signOrg() != null && !sign.signOrg().isBlank()) {
                    sb.append("（").append(esc(sign.signOrg())).append("）");
                }
                sb.append("　签章时间：").append(esc(blankToDash(sign.signTime())));
            } else {
                sb.append("<br/>电子签章：未接入电子签章服务，本报告以正文摘要留痕");
            }
        }
        sb.append("</div>");
        return sb.toString();
    }

    /**
     * 签章信息：mode=CA 为第三方电子签章，HASH 为摘要留痕（未接入签章服务）。
     */
    public record SignInfo(String mode, String signNo, String signOrg, String signTime, String contentSm3) {
    }

    private static String reviewOpinion(List<BizAuditReportItem> items) {
        if (items == null) {
            return null;
        }
        Map<String, String> opinions = new LinkedHashMap<>();
        for (BizAuditReportItem item : items) {
            if (item.getConfirmOpinion() != null && !item.getConfirmOpinion().isBlank()) {
                opinions.putIfAbsent(item.getConfirmOpinion().trim(), item.getConfirmOpinion().trim());
            }
        }
        return opinions.isEmpty() ? null : String.join("；", opinions.values());
    }

    public static String conclusionText(String code) {
        if (code == null) {
            return "—";
        }
        return switch (code) {
            case "PASS" -> "通过";
            case "FAIL" -> "不通过";
            case "INSUFFICIENT" -> "依据不足";
            default -> code;
        };
    }

    private static String conclusionColor(String code) {
        if (code == null) {
            return "#6b7280";
        }
        return switch (code) {
            case "PASS" -> "#1a8a5c";
            case "FAIL" -> "#bf3a2b";
            case "INSUFFICIENT" -> "#b87810";
            default -> "#6b7280";
        };
    }

    private static String riskText(String code) {
        if (code == null) {
            return "低";
        }
        return switch (code) {
            case "HIGH" -> "高";
            case "MID" -> "中";
            default -> "低";
        };
    }

    private static String projectTypeText(BizProject project) {
        if (project == null) {
            return "—";
        }
        String value = project.getProjectType();
        if (value == null || value.isBlank()) {
            value = project.getFundField();
        }
        return blankToDash(value);
    }

    private static String bondTermText(BizProject project) {
        if (project == null || project.getBondTerm() == null || project.getBondTerm().isBlank()) {
            return "";
        }
        String value = project.getBondTerm().trim();
        return value.matches("\\d+(\\.\\d+)?") ? value + " 年" : value;
    }

    private static String amountText(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        return new java.text.DecimalFormat("#,##0.##").format(amount.setScale(2, RoundingMode.HALF_UP)) + " 万元";
    }

    private static String formatDate(LocalDateTime time) {
        return time == null ? "—" : DATE.format(time);
    }

    private static String formatTime(LocalDateTime time) {
        return time == null ? "—" : DATETIME.format(time);
    }

    private static String blankToDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    public static String esc(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }
}
