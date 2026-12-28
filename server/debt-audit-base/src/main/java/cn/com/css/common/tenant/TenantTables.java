package cn.com.css.common.tenant;

import java.util.Locale;
import java.util.Set;

/**
 * 租户隔离表白名单（T11-12）：仅业务数据表参与行级隔离，
 * 用户、角色、菜单、部门、安全策略、日志等平台表按全局共享处理。
 */
public final class TenantTables {

    private static final Set<String> TABLES = Set.of(
            "biz_ai_prompt", "biz_ai_prompt_ab", "biz_ai_prompt_ab_detail", "biz_ai_usage",
            "biz_audit_report", "biz_audit_report_item", "biz_audit_report_pdf",
            "biz_indicator", "biz_indicator_eval", "biz_indicator_synonym",
            "biz_indicator_synonym_word", "biz_indicator_value", "biz_indicator_value_log",
            "biz_kb_chunk", "biz_kb_doc", "biz_kb_lib", "biz_kb_search_cache",
            "biz_parse_log", "biz_parse_sensitive_hit", "biz_parse_task",
            "biz_pilot_batch", "biz_pilot_project",
            "biz_project", "biz_project_approval", "biz_project_archive", "biz_project_assignment",
            "biz_project_candidate", "biz_project_budget", "biz_project_declare",
            "biz_project_file", "biz_project_flow_log", "biz_project_income",
            "biz_project_record", "biz_project_revenue_detail", "biz_project_rule_exclude",
            "biz_reviewer_region", "biz_revenue_benchmark",
            "biz_quality_sample",
            "biz_rag_eval_batch", "biz_rag_eval_case", "biz_rag_eval_detail",
            "biz_report_annotation", "biz_report_template", "biz_report_template_version",
            "biz_rule", "biz_rule_category", "biz_rule_case", "biz_rule_conclusion_elem", "biz_rule_conclusion_item",
            "biz_rule_ocr_item", "biz_rule_project_rule", "biz_rule_risk_rule",
            "biz_rule_seal_item", "biz_rule_strategy", "biz_rule_strategy_rel", "biz_rule_version",
            "biz_sensitive_word", "biz_sync_cursor", "biz_sync_log", "biz_sync_log_item", "biz_sync_result",
            "biz_sync_result_error",
            "biz_task", "biz_task_project", "biz_task_run", "biz_task_run_project",
            "biz_task_run_project_item", "biz_workflow", "biz_workflow_run",
            "sys_param", "sys_dict_type", "sys_dict_item"
    );

    private TenantTables() {
    }

    /** 表名可能带反引号或库名前缀，统一归一化后再判断。 */
    public static boolean contains(String tableName) {
        if (tableName == null) {
            return false;
        }
        String name = tableName.replace("`", "").trim().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            name = name.substring(dot + 1);
        }
        return TABLES.contains(name);
    }

    public static Set<String> all() {
        return TABLES;
    }
}
