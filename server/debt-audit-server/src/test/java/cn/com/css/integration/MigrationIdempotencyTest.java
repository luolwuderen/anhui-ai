package cn.com.css.integration;

import cn.com.css.biz.rule.RuleExpressionEngine;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 形态 B：迁移幂等回归。
 *
 * <p>在全新库 debt_audit_it_idem 上连续触发 Flyway migrate 两次，
 * 断言第二次无新增迁移、无异常；并断言二期种子数据
 * （报告模板 logic、report_field/report_block 字典、AI 置信度参数）就位。
 * 与 debt_audit_it 完全隔离，互不干扰。
 */
@EnabledIf("dbAvailable")
class MigrationIdempotencyTest {

    private static final String DB = "debt_audit_it_idem";

    static boolean dbAvailable() {
        return AbstractIntegrationTest.dbAvailable();
    }

    @Test
    @DisplayName("二期迁移可重复执行：二次 migrate 无新增，且种子数据完整")
    void shouldApplyMigrationsIdempotentlyWithSeedData() throws Exception {
        dropAndCreate(DB);
        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(AbstractIntegrationTest.DB_BASE + DB
                                    + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                            AbstractIntegrationTest.DB_USER, AbstractIntegrationTest.DB_PASSWORD)
                    .locations("classpath:db/migration")
                    .load();

            // 第一次：全量迁移到最新版本
            flyway.migrate();
            MigrationInfoService afterFirst = flyway.info();
            assertThat(afterFirst.pending()).as("首次迁移后不应存在 pending 迁移").isEmpty();
            int appliedAfterFirst = afterFirst.applied().length;
            assertThat(appliedAfterFirst).as("至少迁移到 V113").isGreaterThanOrEqualTo(113);

            // 第二次：幂等，不应新增也不应抛异常
            flyway.migrate();
            MigrationInfoService afterSecond = flyway.info();
            assertThat(afterSecond.applied().length)
                    .as("二次 migrate 不应新增迁移记录").isEqualTo(appliedAfterFirst);
            assertThat(afterSecond.pending()).as("二次 migrate 后仍无 pending").isEmpty();

            // 二期种子数据断言
            try (Connection c = AbstractIntegrationTest.newConnection(DB)) {
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_report_template"))
                        .as("报告模板种子数").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_report_template "
                                + "WHERE JSON_LENGTH(JSON_EXTRACT(config_json,'$.logic')) = 4"))
                        .as("两个模板均含 4 条默认 logic 规则").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item WHERE type_code='report_field'"))
                        .as("report_field 字典项").isEqualTo(13);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item WHERE type_code='report_block'"))
                        .as("report_block 字典项").isEqualTo(6);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                                + "WHERE type_code='task_review_result' AND status=1"))
                        .as("人工复核整体结论字典项").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_param WHERE param_key LIKE 'ai.confidence.%'"))
                        .as("AI 置信度参数（5 项阈值 + 3 项策略权重）").isEqualTo(8);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator "
                                + "WHERE prompt_extract LIKE '%以 JSON 输出%'"))
                        .as("旧中文 JSON 提示词应全部修正").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator WHERE extract_mode='LLM' "
                                + "AND prompt_extract LIKE '%未取到时留空，不得编造。%'"))
                        .as("指标级提示词不再重复定义 JSON 契约").isGreaterThan(0);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_param WHERE param_key LIKE 'resource.queue.%'"))
                        .as("资源队列参数").isEqualTo(8);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code IN "
                        + "('R-2026-021','R-2026-102','R-2026-103','R-2026-104',"
                        + "'R-2026-063','R-2026-105','R-2026-012','R-2026-065','R-2026-106') "
                        + "AND rule_type='CODE' AND status='EFFECTIVE' AND expression IS NOT NULL"))
                        .as("V93 第一批材料合规与一致性规则").isEqualTo(9);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='rule_var_doc' AND code='APR'"))
                        .as("批复材料变量文档字典").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator WHERE code IN "
                        + "('IMPL-009','FIN-012','LAW-005','LAW-006',"
                        + "'APR-001','APR-002','APR-003','UNIT-013')"))
                        .as("V93 补充指标（V117 后流水编码从 001 开始）").isEqualTo(8);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_strategy_rel rel "
                        + "JOIN biz_rule_strategy s ON s.id=rel.strategy_id "
                        + "WHERE s.name='智能辅审模型V1-材料与一致性'"))
                        .as("V93 策略关联规则数").isEqualTo(9);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code IN "
                        + "('R-2026-107','R-2026-108','R-2026-109','R-2026-110','R-2026-111') "
                        + "AND rule_type='CODE' AND status='EFFECTIVE' AND expression IS NOT NULL"))
                        .as("V94 第二批项目合规规则").isEqualTo(5);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code IN "
                        + "('R-2026-112','R-2026-113','R-2026-114','R-2026-115') "
                        + "AND rule_type='CODE' AND status='EFFECTIVE' AND expression IS NOT NULL"))
                        .as("V95 第三批成本资本金预算规则").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code REGEXP "
                        + "'^R-2026-2(0[1-9]|1[0-9]|2[0-3])$' "
                        + "AND rule_type='CODE' AND status='EFFECTIVE' AND expression IS NOT NULL"))
                        .as("V96 第四批23类收入规则").isEqualTo(23);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_project_budget'"))
                        .as("收支预算明细表").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN "
                        + "('biz_revenue_benchmark','biz_project_revenue_detail')"))
                        .as("收入基准与项目收入明细表").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_revenue_benchmark "
                        + "WHERE income_type IN ('TOLL','SERVICE_AREA','SUBSIDY')"))
                        .as("23类收入依据目录至少含代表类型").isGreaterThanOrEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='rule_var_doc' AND code IN ('BUD','REV')"))
                        .as("预算与收入变量文档字典").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_kb_lib p "
                        + "LEFT JOIN biz_kb_lib r ON r.id = p.parent_id "
                        + "WHERE p.scope='PROJECT' AND (r.id IS NULL OR r.name <> '项目知识库')"))
                        .as("V98 后项目库均应挂在「项目知识库」分组下").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_kb_lib "
                        + "WHERE name='项目知识库' AND scope='GLOBAL' AND parent_id=0"))
                        .as("项目知识库根分组存在").isEqualTo(1);

                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id=11 AND name='审核任务配置'"))
                        .as("V99 任务配置菜单改名").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id=30 AND name='人工确认'"))
                        .as("V99 人工确认分组改名").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id=16 AND name='中间库数据对接'"))
                        .as("V99 中间库菜单改名").isEqualTo(1);
                assertThat(scalar(c, "SELECT parent_id FROM sys_menu WHERE id=41"))
                        .as("报告管理归入人工确认分组").isEqualTo(30);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id=40 AND visible=1"))
                        .as("原报告一级空目录已隐藏").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='task_audit_tier' AND code IN ('CITY','PROVINCE')"))
                        .as("审核层级字典").isEqualTo(2);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_region"))
                        .as("V100 安徽省市区划数据").isEqualTo(121);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_region WHERE level=2"))
                        .as("V100 16 个省辖市").isEqualTo(16);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_project "
                        + "WHERE project_code='3401002026001' AND region_code='340100'"))
                        .as("历史“城东区”演示项目按编码前缀回填到合肥市").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_project_candidate' "
                        + "AND COLUMN_NAME='region_code'"))
                        .as("候选项目表包含区划编码列").isEqualTo(1);

                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN "
                        + "('biz_project_assignment','biz_project_flow_log','biz_reviewer_region')"))
                        .as("V101 分配流转三张表").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE perm IN "
                        + "('alloc:list','alloc:assign','alloc:reassign')"))
                        .as("项目分配菜单与按钮权限").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role WHERE code IN "
                        + "('PROVINCE_ASSIGNER','CITY_REVIEWER','PROVINCE_REVIEWER')"))
                        .as("项目分配与审核角色").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role_menu rm "
                        + "JOIN sys_role r ON r.id=rm.role_id "
                        + "JOIN sys_menu m ON m.id=rm.menu_id "
                        + "WHERE r.code='PROVINCE_ASSIGNER' AND m.perm='alloc:assign'"))
                        .as("省厅分配岗拥有分配权限").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='alloc_flow_status' AND tenant_id=1"))
                        .as("分配状态字典").isEqualTo(6);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role "
                        + "WHERE code IN ('CITY_REVIEWER','PROVINCE_REVIEWER') AND data_scope='ALL'"))
                        .as("审核角色不叠加部门数据范围，归属由分配表过滤").isEqualTo(2);

                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_project_assignment' "
                        + "AND COLUMN_NAME IN ('flow_status','flow_run_project_id','flow_remark',"
                        + "'reported_at','returned_at','finished_at','return_target')"))
                        .as("V103 分配单流转字段").isEqualTo(7);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_project_flow_log' "
                        + "AND COLUMN_NAME IN ('from_tier','to_tier')"))
                        .as("V103 流水层级字段").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='alloc_flow_action' AND code IN "
                        + "('REPORT_PROVINCE','REVIEW_COMPLETE','RETURN_COUNTY','RETURN_CITY')"))
                        .as("V103 流转动作字典").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='alloc_flow_node' AND tenant_id=1"))
                        .as("V103 当前节点字典").isEqualTo(10);

                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='sys_dept_seal_log'"))
                        .as("V104 部门印章变更记录表").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='dept_seal_action' AND code IN ('UPLOAD','REPLACE','REMOVE') "
                        + "AND tenant_id=1"))
                        .as("V104 印章动作字典").isEqualTo(3);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_category WHERE tenant_id=1"))
                        .as("V106 默认租户分类严格对齐文档章节，共19个节点").isEqualTo(19);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_rule_category' "
                        + "AND COLUMN_NAME='built_in'"))
                        .as("V106 移除未使用的内置标记列").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_category c "
                        + "WHERE c.tenant_id NOT IN (SELECT t.id FROM sys_tenant t)"))
                        .as("V105 分类仅属于已有租户").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE category_id IS NOT NULL"))
                        .as("V107 本地56条规则均已归入文档分类").isEqualTo(56);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_rule' "
                        + "AND COLUMN_NAME='review_dimension'"))
                        .as("规则模型未定义评审维度字段，V106 已移除该列").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_type "
                        + "WHERE code='rule_review_dimension'"))
                        .as("不新增规则模型之外的评审维度字典").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule r "
                        + "JOIN biz_rule_category c ON c.id=r.category_id "
                        + "WHERE c.category_code IN ('MAT_IMPL','MAT_FIN','CONS_DOC_DATA')"))
                        .as("V106 不保留每条规则对应的同名分类文件夹").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_category "
                        + "WHERE category_code IN ('CMP_MATERIAL','MAT_SUPPLEMENT','CONS_SUPPLEMENT')"))
                        .as("V106 删除文档目录之外的自创分类").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE category_id IS NOT NULL AND ("
                        + "code IN ('R-2026-021','R-2026-063','R-2026-012','R-2026-065',"
                        + "'R-2026-102','R-2026-103','R-2026-104','R-2026-105','R-2026-106',"
                        + "'R-2026-107','R-2026-108','R-2026-109','R-2026-110','R-2026-111',"
                        + "'R-2026-112','R-2026-113','R-2026-114','R-2026-115') "
                        + "OR code REGEXP '^R-2026-2(0[1-9]|1[0-9]|2[0-3])$')"))
                        .as("《智能辅审规则模型》41条规则全部完成分类").isEqualTo(41);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule r "
                        + "JOIN biz_rule_category c ON c.id=r.category_id "
                        + "WHERE c.category_code='COMPLIANCE'"))
                        .as("合规性一级分类直接承载11条同主题规则").isEqualTo(11);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule r "
                        + "JOIN biz_rule_category c ON c.id=r.category_id "
                        + "WHERE c.category_code='CONSISTENCY'"))
                        .as("一致性一级分类直接承载12条规则").isEqualTo(12);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule r "
                        + "JOIN biz_rule_category c ON c.id=r.category_id "
                        + "WHERE c.category_code LIKE 'REV_%'"))
                        .as("23类收入规则加4条前置性规则均挂在收入章节").isEqualTo(27);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule r "
                        + "JOIN biz_rule_category c ON c.id=r.category_id "
                        + "WHERE c.category_code='REV_PRECONDITION' "
                        + "AND r.code IN ('R-2026-224','R-2026-225','R-2026-226','R-2026-227') "
                        + "AND r.expression IS NOT NULL AND r.status='EFFECTIVE'"))
                        .as("前置性评审规则维护4条可执行规则").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_strategy_rel rel "
                        + "JOIN biz_rule_strategy s ON s.id=rel.strategy_id "
                        + "JOIN biz_rule r ON r.id=rel.rule_id "
                        + "WHERE s.name='智能辅审模型V4-23类收入合理性' "
                        + "AND r.code IN ('R-2026-224','R-2026-225','R-2026-226','R-2026-227')"))
                        .as("4条前置规则纳入收入合理性执行策略").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule "
                        + "WHERE code='R-2026-108' AND description LIKE '%小于或等于当前月份%'"))
                        .as("V107 规则描述回填文档原文").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code='R-2026-111' "
                        + "AND expression LIKE '%CMP_CAPITAL_RATIO_OK%' "
                        + "AND expression LIKE '%BUD_ISSUE_STEP_OK%'"))
                        .as("R-2026-111 补齐资本金和年度发行金额校验").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE code='R-2026-115' "
                        + "AND expression LIKE '%IMPL-009@SFA > 1.2%' "
                        + "AND expression LIKE '%BUD_COVERAGE_OK@BUD = 1%'"))
                        .as("R-2026-115 同时校验实施方案覆盖倍数").isEqualTo(1);

                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='rule_analysis_type' AND tenant_id=1 "
                        + "AND code IN ('COMPLETENESS','NECESSITY','FEASIBILITY','MATURITY',"
                        + "'ECONOMY','RATIONALITY','COMPLIANCE')"))
                        .as("V108 分析类型严格为七类").isEqualTo(7);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='rule_analysis_type' AND code='CONSISTENCY'"))
                        .as("旧 CONSISTENCY 分析类型字典已移除").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='CONSISTENCY'"))
                        .as("旧规则分析类型全部完成迁移").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='COMPLETENESS'"))
                        .as("完整性规则1条").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='NECESSITY'"))
                        .as("必要性类型保留，但当前模型无独立规则").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='FEASIBILITY'"))
                        .as("可行性规则4条").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='MATURITY'"))
                        .as("成熟度规则1条").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='ECONOMY'"))
                        .as("经济性规则1条").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='RATIONALITY'"))
                        .as("合理性规则38条").isEqualTo(38);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule WHERE analysis_type='COMPLIANCE'"))
                        .as("合规性规则11条").isEqualTo(11);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_strategy "
                        + "WHERE FIND_IN_SET('CONSISTENCY', analysis_types) > 0"))
                        .as("策略分析类型不再包含旧编码").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule_strategy s "
                        + "WHERE s.name='智能辅审模型V4-23类收入合理性' "
                        + "AND FIND_IN_SET('RATIONALITY', s.analysis_types) > 0 "
                        + "AND FIND_IN_SET('COMPLIANCE', s.analysis_types) > 0"))
                        .as("收入策略按关联规则聚合合理性与合规性类型").isEqualTo(1);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_task "
                        + "WHERE config_json IS NOT NULL AND JSON_VALID(config_json) "
                        + "AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.trigger')), '') <> 'PROJECT_NEW'"))
                        .as("V109 后任务触发事件统一为新项目入库").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='task_exec_mode' AND code='AUTO' "
                        + "AND remark='新项目入库即触发'"))
                        .as("自动执行说明同步为新项目入库").isGreaterThanOrEqualTo(1);

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator "
                        + "WHERE level=2 AND code REGEXP '-[A-Z][0-9]{2}$'"))
                        .as("V110 后不存在旧字母流水编码").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator "
                        + "WHERE level=2 AND code REGEXP '-[0-9]{3}$' "
                        + "AND short_code REGEXP '^[0-9]{3}$'"))
                        .as("V110 末级指标均为三位数字流水码").isGreaterThan(0);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule "
                        + "WHERE expression REGEXP "
                        + "'(IMPL|FIN|LAW|UNIT|APR|CUS[0-9]+)-[A-Z][0-9]{2}'"))
                        .as("规则表达式中的指标编码同步迁移").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator_value v "
                        + "LEFT JOIN biz_indicator i ON i.tenant_id=v.tenant_id AND i.code=v.indicator_code "
                        + "WHERE i.id IS NULL"))
                        .as("指标值编码均可关联到迁移后的指标编码").isZero();

                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator "
                        + "WHERE level=2 AND (code REGEXP '-000$' OR short_code='000')"))
                        .as("V117 后末级编码从 001 开始，不存在 000 流水号").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_indicator "
                        + "WHERE level=2 AND code <> CONCAT("
                        + "SUBSTRING_INDEX(code, '-', 1), '-', short_code)"))
                        .as("V117 后 code 后缀与 short_code 保持一致").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_rule "
                        + "WHERE expression REGEXP "
                        + "'(IMPL|FIN|LAW|UNIT|APR|CUS[0-9]+)-000([^0-9]|$)'"))
                        .as("V117 后规则表达式不再引用 000 流水编码").isZero();

                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='biz_project' "
                        + "AND COLUMN_NAME IN ('material_completeness','bond_term')"))
                        .as("V111 项目表包含材料完整度与债券期限两个独立字段").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('biz_project','biz_pilot_project') "
                        + "AND COLUMN_NAME='maturity'"))
                        .as("V111 后旧 maturity 列已移除").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_project p JOIN ("
                        + "SELECT project_id, ROUND(100 * SUM(required_flag=1 AND uploaded_flag=1) "
                        + "/ NULLIF(SUM(required_flag=1),0)) AS completeness "
                        + "FROM biz_project_file GROUP BY project_id"
                        + ") f ON f.project_id=p.id "
                        + "WHERE NOT p.material_completeness <=> f.completeness"))
                        .as("材料完整度按必传材料上传情况回填").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_project p LEFT JOIN ("
                        + "SELECT project_id, SUM(required_flag=1) required_count "
                        + "FROM biz_project_file GROUP BY project_id"
                        + ") f ON f.project_id=p.id "
                        + "WHERE COALESCE(f.required_count,0)=0 AND p.material_completeness IS NOT NULL"))
                        .as("没有必传材料的项目完整度保持为空，不写默认 33").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_project p "
                        + "JOIN biz_project_archive a ON a.project_id=p.id "
                        + "WHERE NULLIF(TRIM(a.bond_term),'') IS NOT NULL "
                        + "AND p.bond_term = NULLIF(TRIM(a.bond_term),'')"))
                        .as("债券期限从一户式档案回填").isGreaterThan(0);
                assertThat(scalar(c, "SELECT COUNT(*) FROM biz_audit_report "
                        + "WHERE content_html REGEXP "
                        + "'债券期限</th><td>[0-9]+([.][0-9]+)? 年</td>'"))
                        .as("V112 后存量报告不再把完整度数字误显示为债券期限").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_dict_item "
                        + "WHERE type_code='revenue_income_type' AND status=1 AND tenant_id=1"))
                        .as("V113 维护 23 类收入字典").isEqualTo(23);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu "
                        + "WHERE perm IN ('project:finance','benchmark:list','benchmark:edit')"))
                        .as("V113 注册财务明细和收入基准维护权限").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role_menu rm "
                        + "JOIN sys_role r ON r.id=rm.role_id "
                        + "JOIN sys_menu m ON m.id=rm.menu_id "
                        + "WHERE r.code IN ('SYS_ADMIN','BIZ_USER') "
                        + "AND m.perm IN ('project:finance','benchmark:list','benchmark:edit')"))
                        .as("V113 向管理员和财政业务用户授权").isEqualTo(6);

                RuleExpressionEngine expressionEngine = new RuleExpressionEngine();
                int compiledExpressions = 0;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT code, expression FROM biz_rule WHERE expression IS NOT NULL");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        expressionEngine.compile(rs.getString("expression"));
                        compiledExpressions++;
                    }
                }
                assertThat(compiledExpressions).as("所有种子表达式均可编译").isGreaterThanOrEqualTo(9);

                // 租户隔离（V61）：默认租户就位，业务表带 tenant_id，唯一键含租户前缀
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_tenant WHERE id = 1 AND tenant_code = 'DEFAULT'"))
                        .as("默认租户").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.COLUMNS "
                                + "WHERE TABLE_SCHEMA = DATABASE() AND COLUMN_NAME = 'tenant_id'"))
                        .as("租户列覆盖业务表与参数字典表").isGreaterThanOrEqualTo(64);
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.STATISTICS "
                                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' "
                                + "AND INDEX_NAME = 'uk_project_code' AND COLUMN_NAME = 'tenant_id' "
                                + "AND SEQ_IN_INDEX = 1"))
                        .as("项目编码唯一键带租户前缀").isEqualTo(1);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE perm LIKE 'system:tenant:%'"))
                        .as("租户管理权限点").isEqualTo(4);

                // AI 服务配置（V69）：三类服务种子、页面与按钮权限
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_ai_service"))
                        .as("AI 服务配置种子数").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id IN (97, 9701)"))
                        .as("AI 服务配置菜单与按钮").isEqualTo(2);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role_menu WHERE menu_id IN (97, 9701)"))
                        .as("AI 服务配置角色授权").isEqualTo(5);

                // 开放接口（V62）：三张表、四个参数与四个权限点就位
                assertThat(scalar(c, "SELECT COUNT(*) FROM information_schema.TABLES "
                                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN "
                                + "('sys_open_app','sys_open_api_log','sys_open_idempotent')"))
                        .as("开放接口三张表").isEqualTo(3);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_param WHERE param_key LIKE 'open.api.%'"))
                        .as("开放接口参数").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE perm LIKE 'system:openapp:%'"))
                        .as("开放应用权限点").isEqualTo(4);
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_role_menu WHERE menu_id BETWEEN 5020 AND 5023"))
                        .as("开放应用菜单授予系统管理员").isEqualTo(4);

                // 遗留菜单清理（V63）：被新分组取代的旧菜单不再出现在侧边栏
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE id IN (20,21,22,23,24,25) "
                                + "AND (visible = 1 OR status = 1)"))
                        .as("遗留指标库 / 规则库 / 债务知识库菜单应全部隐藏").isZero();
                assertThat(scalar(c, "SELECT COUNT(*) FROM sys_menu WHERE type = 'C' "
                                + "AND status = 1 AND visible = 1 "
                                + "AND path IN ('/indicator/list','/rule/list','/knowledge/list')"))
                        .as("指向已不存在视图的菜单不可见").isZero();
            }
        } finally {
            dropIfExists(DB);
        }
    }

    private static int scalar(Connection c, String sql) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void dropAndCreate(String db) throws Exception {
        try (Connection c = AbstractIntegrationTest.newConnection("");
             var st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + db);
            st.execute("CREATE DATABASE " + db + " DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
        }
    }

    private static void dropIfExists(String db) {
        try (Connection c = AbstractIntegrationTest.newConnection("");
             var st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + db);
        } catch (Exception ignored) {
            // 清理失败不影响测试结果
        }
    }
}
