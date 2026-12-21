-- ============================================================
-- V54 二期（M10）验收用例
-- 说明：幂等。字典项用 WHERE NOT EXISTS 保护；用例以 case_no 唯一键 + INSERT IGNORE。
--       新增用例初始为 PENDING，由验收执行时逐条更新结果与留痕。
-- ============================================================

-- 1. 验收模块字典：新增二期两个模块
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'acceptance_module', 'WORKFLOW', '流程编排', 12, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'acceptance_module' AND code = 'WORKFLOW');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'acceptance_module', 'WORKBENCH', '审计工作台', 13, 1, 'purple' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'acceptance_module' AND code = 'WORKBENCH');

-- 2. 二期验收用例 AC-019 ~ AC-032
INSERT IGNORE INTO sys_acceptance_case (case_no, module, name, steps, expected, result, executor, execute_time, defect_level, remark) VALUES
('AC-019', 'WORKFLOW', '编排条件分支与并行网关执行',
 '打开流程编排，配置条件节点按入参分支，加入并行网关与汇聚节点，保存后试运行',
 '命中分支正确，并行节点按汇聚规则继续，运行状态为成功且节点追踪可查',
 'PENDING', NULL, NULL, NULL, ''),
('AC-020', 'WORKFLOW', '子流程嵌套与失败策略',
 '配置嵌套子流程（不超过 5 层），分别设置 ABORT/RETRY/SKIP/CONTINUE 失败策略后试运行',
 '嵌套层级与失败策略按配置生效，执行结果与节点追踪一致',
 'PENDING', NULL, NULL, NULL, ''),
('AC-021', 'WORKFLOW', '非法流程 DSL 保存拦截',
 '构造缺少开始节点或存在环路的流程，执行校验与保存',
 '校验返回明确错误，非法流程不落库',
 'PENDING', NULL, NULL, NULL, ''),
('AC-022', 'WORKFLOW', '画布节点库、连线与撤销重做',
 '从节点库搜索并拖动节点入画布，连线并配置参数映射，执行撤销与重做后保存',
 '节点与连线正确落位，撤销重做顺序一致，保存后重新打开回显一致',
 'PENDING', NULL, NULL, NULL, '待验收会演示执行'),
('AC-023', 'WORKFLOW', '单节点调试、断点暂停与继续',
 '配置断点后启动调试运行，命中断点暂停，查看调试状态后继续执行',
 '单节点调试返回追踪结果，断点暂停落库且可继续，恢复后运行完成',
 'PENDING', NULL, NULL, NULL, ''),
('AC-024', 'WORKFLOW', '节点级追踪视图',
 '打开执行追踪，查看运行摘要、状态流与节点输入/输出/日志三页签',
 '成功/失败/跳过统计与占比正确，节点日志可按级别查看',
 'PENDING', NULL, NULL, NULL, ''),
('AC-025', 'REPORT', '报告模板四类配置',
 '在模板页配置字段、审核项、样式与结论逻辑规则，保存后重新打开',
 '四类配置均保存并回显，结论逻辑生成 IF/ELSE 伪代码预览',
 'PENDING', NULL, NULL, NULL, ''),
('AC-026', 'REPORT', '模板版本快照与历史回溯',
 '保存模板产生新版本，再回溯至历史版本并检查历史快照',
 '每次保存新增版本快照，回溯生成新版本且历史快照不被篡改',
 'PENDING', NULL, NULL, NULL, ''),
('AC-027', 'REPORT', '典型案例标记、脱敏与案例库检索',
 '对已归档终稿标记典型案例并选择脱敏项，随后在案例库检索',
 '仅终稿可标记，脱敏生效，案例正文可被检索引用',
 'PENDING', NULL, NULL, NULL, '待验收会演示执行'),
('AC-028', 'CONFIG', '模型通道与分场景置信度阈值',
 '在系统参数页修改文档分类/敏感词/多模态/相似度阈值并保存',
 '参数即时生效、越界夹取、缺省回落默认值，写操作留审计',
 'PENDING', NULL, NULL, NULL, ''),
('AC-029', 'SYNC', '审核结果推送幂等与重推',
 '连续两次回传同一批已复核项目，再触发失败重推',
 '已推送不重复入库，推送日志可追溯，失败可重推（当前为本地模拟对接）',
 'PENDING', NULL, NULL, NULL, ''),
('AC-030', 'WORKBENCH', '审计工作台二期增强',
 '执行检索视图保存与还原、导出并查看导出记录、风险画像登记处置、规则集评估、完整性校验留存快照',
 '各增强功能结果正确，写操作均产生审计留痕',
 'PENDING', NULL, NULL, NULL, ''),
('AC-031', 'WORKBENCH', '审计摘要归档、区间对比与归档报告对比',
 '生成审计摘要并归档，执行区间对比与两份归档报告对比',
 '归档内容可回看下载，对比结果按归档口径统计',
 'PENDING', NULL, NULL, NULL, ''),
('AC-032', 'ACCEPTANCE', '二期迁移幂等与回归测试',
 '在干净库连续执行 Flyway 迁移两次，并运行二期集成回归用例',
 '第二次迁移无新增，二期种子数据完整，集成回归全部通过',
 'PENDING', NULL, NULL, NULL, '');
