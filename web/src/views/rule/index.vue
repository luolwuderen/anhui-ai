<template>
  <div class="page">
    <div class="split" style="grid-template-columns: 312px 1fr">
      <div class="card">
        <h3>规则分类树</h3>
        <div class="toolbar" style="margin-bottom: 8px">
          <input v-model="keyword" class="search" placeholder="模糊查询规则名称..." style="flex: 1; min-width: 0" @input="loadTree()" />
          <select v-model="statusFilter" class="search" style="width: 96px; flex: none; padding-left: 8px" @change="loadTree()">
            <option value="">全部状态</option>
            <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
        </div>
        <div class="tree" style="max-height: 470px; overflow-y: auto">
          <template v-for="group in groups" :key="group.analysisType">
            <div class="tree-node l1 ana" @click="toggle(group.analysisType)">
              <span>{{ collapsed[group.analysisType] ? '▶' : '▾' }} {{ analysisLabel(group.analysisType) }}</span>
              <span class="count">{{ group.total }}</span>
            </div>
            <template v-if="!collapsed[group.analysisType]">
              <div
                v-for="rule in group.rules"
                :key="rule.id"
                class="tree-node l2"
                :class="{ sel: form.id === rule.id, 'is-off': rule.status === 'DISABLED' || rule.status === 'ARCHIVED' }"
                :title="`${rule.code} ${rule.l2 || rule.name}`"
                @click="selectRule(rule)"
              >
                <input
                  v-perm="'rule:status'"
                  v-model="selectedIds"
                  class="rule-chk"
                  type="checkbox"
                  :value="rule.id"
                  @click.stop
                />
                <span class="ind-code">{{ rule.code }}</span>
                <span class="ind-nm">{{ rule.l2 || rule.name }}</span>
                <span v-if="rule.status !== 'EFFECTIVE'" class="ind-st" :class="rule.status === 'DRAFT' ? 'draft' : 'off'">
                  {{ statusLabel(rule.status) }}
                </span>
              </div>
            </template>
          </template>
          <div v-if="!groups.length" style="font-size: 12px; color: #9ca3af; padding: 10px 8px">未检索到匹配规则</div>
        </div>
        <div v-if="selectedIds.length" class="rule-batch-bar">
          <b>已选 {{ selectedIds.length }} 条</b>
          <button v-perm="'rule:status'" class="btn ghost small" @click="batchStatus('EFFECTIVE')">批量启用</button>
          <button v-perm="'rule:status'" class="btn ghost small" @click="batchStatus('DISABLED')">批量停用</button>
          <button v-perm="'rule:delete'" class="btn ghost small" style="color: #a32d2d" @click="batchRemove">
            批量删除
          </button>
          <a style="margin-left: auto" @click="selectedIds = []">取消选择</a>
        </div>
        <div style="border-top: 1px solid #eceade; margin-top: 10px; padding-top: 8px; text-align: right">
          <span class="rule-count">
            共 {{ stats.total }} 条 · 生效 {{ stats.effective }} / 停用 {{ stats.disabled }} / 草稿 {{ stats.draft }} / 归档 {{ stats.archived }}
          </span>
        </div>
        <div style="display: flex; align-items: center; gap: 8px; margin-top: 8px">
          <button v-perm="'rule:create'" class="btn primary" style="flex: 1; justify-content: center; white-space: nowrap" @click="newRule">
            ＋ 新增规则
          </button>
          <a style="font-size: 12.5px; white-space: nowrap; cursor: pointer" @click="toggleAll">展开/收起</a>
        </div>
      </div>

      <div class="card">
        <h3 style="margin-bottom: 8px">
          规则配置
          <span style="font-weight: 400; font-size: 13px; color: #4b5563">
            　{{ form.id ? `${form.name}（${form.code}）` : creating ? '新建规则' : '—' }}
          </span>
          <span v-if="form.id" class="ind-log-inline">
            <span>最近更新 {{ formatTime(form.updateTime) }}　<span class="who">by {{ form.updatedBy || '—' }}</span></span>
          </span>
        </h3>
        <div class="ind-ops">
          <span class="tag" :class="statusTag(form.status)">{{ statusLabel(form.status) }}</span>
          <span v-if="form.isKey" class="tag red">关键项</span>
          <span style="margin-left: auto" class="row-flex">
            <button v-perm="'rule:status'" class="btn ghost small" :disabled="!form.id" @click="toggleStatus">
              {{ form.status === 'EFFECTIVE' ? '停用' : '启用' }}
            </button>
            <button v-perm="'rule:history'" class="btn ghost small" :disabled="!form.id" @click="openHistory">查看修改记录</button>
            <button v-perm="'rule:case'" class="btn ghost small" :disabled="!form.id" @click="openCases">规则用例</button>
            <button class="btn ghost small" @click="resetForm">重置</button>
            <button v-perm="'rule:delete'" class="btn danger small" :disabled="!form.id" @click="deleteState.show = true">删除</button>
            <button v-perm="form.id ? 'rule:update' : 'rule:create'" class="btn primary small" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存配置' }}
            </button>
          </span>
        </div>

        <div class="form-grid" style="grid-template-columns: repeat(4, minmax(0, 1fr))">
          <div class="field">
            <label>规则名称 <em>*</em></label>
            <input v-model="form.name" />
          </div>
          <div class="field">
            <label>规则唯一编号 <em>*</em></label>
            <input v-model="form.code" :readonly="!!form.id" :style="form.id ? 'background:#F0F1F3;color:#6B7280;cursor:not-allowed' : ''" />
          </div>
          <div class="field">
            <label>规则类型 <em>*</em></label>
            <select v-model="form.ruleType">
              <option value="">未选择</option>
              <option v-for="item in typeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>状态</label>
            <select v-model="form.status">
              <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>分析类型 <em>*</em></label>
            <select v-model="form.analysisType">
              <option v-for="item in analysisOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>一级条目</label>
            <input v-model="form.l1" placeholder="如 项目一致性" />
          </div>
          <div class="field">
            <label>二级条目 / 审核要点</label>
            <input v-model="form.l2" />
          </div>
          <div class="field">
            <label>责任人</label>
            <input v-model="form.owner" />
          </div>
          <div class="field">
            <label>项目类型</label>
            <select v-model="form.projectType">
              <option value="">全部项目</option>
              <option v-for="item in projectTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>资金投向领域</label>
            <select v-model="form.fundField">
              <option value="">全部领域</option>
              <option v-for="item in fundFieldOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>批次版本</label>
            <input v-model="form.batchVer" placeholder="如 2026-B3" />
          </div>
          <div class="field">
            <label>当前版本</label>
            <input :value="form.versionNo || 'V1.0'" readonly style="background: #f7f8fa; color: #6b7280" />
          </div>
          <div class="field" style="grid-column: span 2">
            <label>是否关键项</label>
            <label class="rule-checkline">
              <input v-model="form.isKey" type="checkbox" :true-value="1" :false-value="0" />
              <span>标记为关键项（参与风险等级判定）</span>
            </label>
          </div>
        </div>
        <div class="field">
          <label>规则描述</label>
          <textarea v-model="form.description" rows="2" />
        </div>
        <div class="field">
          <label>评审内容</label>
          <textarea v-model="form.content" rows="2" placeholder="具体审核问题 / 要求" />
        </div>

        <div class="er-sec">
          类型配置
          <span class="tag" :class="typeTag(form.ruleType)">{{ typeLabel(form.ruleType) }}</span>
        </div>

        <div v-if="form.ruleType === 'CODE'" class="rule-cfg">
          <div class="ex-fields">
            <span
              v-for="fieldItem in quickFields"
              :key="fieldItem.code"
              class="ex-f"
              :title="fieldItem.name"
              @click="insertToken(fieldItem.code)"
            >
              {{ fieldItem.code }}
            </span>
          </div>
          <div class="ex-ops">
            <button v-for="op in operators" :key="op.value" class="ex-op" @click="insertToken(op.value)">{{ op.label }}</button>
            <input v-model="constInput" class="ex-const" placeholder="常量" />
            <button class="ex-op" @click="insertConst">插入</button>
          </div>
          <div class="ex-insert-line">
            <select v-model="insertIndicator" class="search" style="width: 190px">
              <option value="">选择指标字段</option>
              <option v-for="item in indicatorOptions" :key="item.code" :value="item.code">{{ item.code }} {{ item.name }}</option>
            </select>
            <select v-model="insertDoc" class="search" style="width: 130px">
              <option v-for="item in varDocOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
            <button class="btn ghost small" @click="insertVar">插入指标变量</button>
            <span class="rule-hint">变量格式：指标编码@文档编码，如 IMPL-A04@SFA</span>
          </div>
          <textarea
            ref="exprRef"
            v-model="form.expression"
            class="ex-ta"
            rows="4"
            placeholder="例：SIMILAR(IMPL-A04@SFA, IMPL-A04@CPB, 0) AND EQ(IMPL-A01@SFA, UNIT-D01@UNIT)"
            @input="testResult = null"
          />
          <div class="rule-test-bar">
            <div class="etb-l">
              <span class="etb-ic">▶</span>
              <div>
                <div class="etb-t">
                  执行测试（保存前必需）
                  <span class="etb-state" :class="testStateClass">{{ testStateText }}</span>
                </div>
              </div>
            </div>
            <div class="etb-r">
              <button v-perm="'rule:test'" class="btn ghost small" @click="openSample">维护样例数据</button>
              <button v-perm="'rule:test'" class="btn primary small" :disabled="testing" @click="runTest">
                {{ testing ? '测试中…' : '▶ 执行测试' }}
              </button>
            </div>
          </div>
          <div v-if="testResult" class="rule-test-result" :class="testResult.conclusion === 'PASS' ? 'ok' : testResult.conclusion === 'FAIL' ? 'bad' : 'warn'">
            <b>{{ testResult.conclusion === 'PASS' ? '测试通过' : testResult.conclusion === 'FAIL' ? '判定不通过' : '依据不足' }}</b>
            <span>{{ testResult.message }}</span>
            <span style="margin-left: auto">耗时 {{ testResult.durationMs }} ms</span>
          </div>
        </div>

        <div v-else-if="form.ruleType === 'AI'" class="rule-cfg">
          <div class="field">
            <label>AI 系统提示词（角色与知识设定）</label>
            <textarea v-model="form.aiSystemPrompt" rows="4" />
          </div>
          <div class="field">
            <label>AI 用户提示词（任务指令模板 · 支持变量填充）</label>
            <textarea v-model="form.aiUserPrompt" rows="8" />
          </div>
          <div class="form-grid" style="grid-template-columns: repeat(3, minmax(0, 1fr))">
            <div class="field">
              <label>解析重试次数</label>
              <input v-model.number="form.aiRetry" type="number" min="1" max="5" />
            </div>
            <div class="field">
              <label>最低置信度</label>
              <input v-model="form.aiMinConfidence" />
            </div>
            <div class="field">
              <label>输出规范</label>
              <input value="JSON：结论 / 依据 / 差异清单" readonly style="background: #f7f8fa; color: #6b7280" />
            </div>
          </div>
          <div class="rule-ai-test">
            <div class="field" style="flex: 1">
              <label>AI 试跑材料文本</label>
              <textarea v-model="aiText" rows="4" placeholder="粘贴一段材料原文，验证提示词与结论口径" />
            </div>
            <div class="rule-ai-side">
              <button v-perm="'rule:test'" class="btn primary small" :disabled="aiRunning || !form.id" @click="runAiTest">
                {{ aiRunning ? '试跑中…' : '▶ AI 试跑' }}
              </button>
              <div v-if="aiResult" class="rule-ai-result">
                <span class="tag" :class="aiResult.conclusion === 'PASS' ? 'green' : aiResult.conclusion === 'FAIL' ? 'red' : 'amber'">
                  {{ conclusionLabel(aiResult.conclusion) }}
                </span>
                <div class="rule-ai-meta">置信度 {{ aiResult.confidence }} · 重试 {{ aiResult.attempts }} 次</div>
                <div class="rule-ai-basis">{{ aiResult.basis }}</div>
                <pre class="syn-mono" style="margin-top: 6px">{{ aiResult.outputJson }}</pre>
              </div>
              <div v-else class="rule-hint">保存后可试跑，结论以 JSON 输出并带置信度</div>
            </div>
          </div>
        </div>

        <div v-else-if="form.ruleType === 'SEAL'" class="rule-cfg">
          <div class="form-grid" style="grid-template-columns: 1.6fr 1fr 1fr 1fr">
            <div class="field">
              <label>识别对象</label>
              <input v-model="form.sealDocScope" placeholder="如 《实施方案》《财评报告》落款页" />
            </div>
            <div class="field">
              <label>最低置信度</label>
              <input v-model="form.sealMinConfidence" />
            </div>
            <div class="field">
              <label>倾斜角度上限（°）</label>
              <input v-model.number="form.sealTiltMax" type="number" />
            </div>
            <div class="field">
              <label>遮挡面积上限（%）</label>
              <input v-model.number="form.sealCoverMax" type="number" />
            </div>
          </div>
          <div class="rule-seal-head">
            <b>应盖公章清单 <em>*</em></b>
            <button v-perm="'rule:update'" class="btn ghost small" style="margin-left: auto" @click="openSealItem()">＋ 新增应盖公章</button>
          </div>
          <table class="rule-tb">
            <thead>
              <tr>
                <th style="width: 22%">识别对象</th>
                <th style="width: 15%">页码 / 区域</th>
                <th style="width: 16%">公章类型</th>
                <th>预期盖章单位名称</th>
                <th style="width: 74px">盖章顺序</th>
                <th style="width: 82px">一致性</th>
                <th style="width: 60px">必需</th>
                <th style="width: 74px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in form.sealItems" :key="index">
                <td>{{ sealDocLabel(item.docName) }}</td>
                <td>{{ item.pageRegion || '—' }}</td>
                <td>{{ sealTypeLabel(item.sealType) }}</td>
                <td>{{ item.expectedUnit || '—' }}</td>
                <td>{{ item.sealOrder }}</td>
                <td><span class="s-cons" :class="item.consistency ? 'on' : 'off'">{{ item.consistency ? '校验' : '不校验' }}</span></td>
                <td><span class="s-req" :class="item.required ? 'on' : 'off'">{{ item.required ? '必需' : '选填' }}</span></td>
                <td class="rule-ops">
                  <a @click="openSealItem(index)">编辑</a> ·
                  <a class="danger" @click="form.sealItems.splice(index, 1)">删除</a>
                </td>
              </tr>
              <tr v-if="!form.sealItems.length">
                <td colspan="8" class="syn-empty">尚未配置应盖公章</td>
              </tr>
            </tbody>
          </table>
          <div class="er-sec" style="margin-top: 16px">四项综合判定</div>
          <div class="er-checks">
            <label class="er-chk"><input v-model="sealChecks.ocr" type="checkbox" /><span>章内文字识别：OCR 识别章内单位名称，与预期名称做包含 / 全等比对</span></label>
            <label class="er-chk"><input v-model="sealChecks.pos" type="checkbox" /><span>位置校验：章图像中心点须落在预期区域（落款栏）内</span></label>
            <label class="er-chk"><input v-model="sealChecks.abn" type="checkbox" /><span>异常识别：模糊（低于置信度）、遮挡（超出面积上限）、倾斜（超出角度上限）、缺失</span></label>
            <label class="er-chk"><input v-model="sealChecks.order" type="checkbox" /><span>流程完整性：同一文档内多章按顺序齐备，跨文档盖章层级逐级完整</span></label>
          </div>
          <div class="rule-seal-head" style="margin-top: 14px">
            <b>OCR 检测项</b>
            <button v-perm="'rule:update'" class="btn ghost small" style="margin-left: auto" @click="openOcrItem()">＋ 新增检测项</button>
          </div>
          <table class="rule-tb">
            <thead>
              <tr>
                <th style="width: 64px">页码</th>
                <th style="width: 110px">检测项</th>
                <th>识别文字 / 关键词</th>
                <th style="width: 130px">提示说明</th>
                <th style="width: 54px">次数</th>
                <th style="width: 54px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in form.ocrItems" :key="index">
                <td>{{ item.pageNo || '—' }}</td>
                <td>{{ item.itemName }}</td>
                <td>{{ item.expectText || '—' }}</td>
                <td>{{ item.tip || '—' }}</td>
                <td>{{ item.minCount }}</td>
                <td class="rule-ops"><a class="danger" @click="form.ocrItems.splice(index, 1)">删除</a></td>
              </tr>
              <tr v-if="!form.ocrItems.length">
                <td colspan="6" class="syn-empty">尚未配置 OCR 检测项</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-else class="rule-hint" style="padding: 12px 0">请选择规则类型后配置对应判定方式。</div>
      </div>
    </div>

    <!-- 样例数据 -->
    <div v-if="sampleState.show" class="modal-mask" @click.self="sampleState.show = false">
      <div class="modal" style="width: 680px">
        <div class="modal-head">维护样例数据<span class="x" @click="sampleState.show = false">✕</span></div>
        <div class="modal-body">
          <div class="imp-sum">
            <span>样例用于保存前强制测试，按变量逐项填写指标取值</span>
            <span style="margin-left: auto">已配置 <b>{{ sampleRows.length }}</b> 项</span>
          </div>
          <table class="rule-tb">
            <thead><tr><th>指标变量</th><th>样例取值</th><th style="width: 54px">操作</th></tr></thead>
            <tbody>
              <tr v-for="(row, index) in sampleRows" :key="index">
                <td>{{ row.variable }}</td>
                <td><input v-model="row.value" style="width: 100%" /></td>
                <td class="rule-ops"><a class="danger" @click="sampleRows.splice(index, 1)">删除</a></td>
              </tr>
              <tr v-if="!sampleRows.length"><td colspan="3" class="syn-empty">尚未配置样例数据</td></tr>
            </tbody>
          </table>
          <div class="ex-insert-line" style="margin-top: 10px">
            <select v-model="sampleState.indicator" class="search" style="width: 200px">
              <option value="">选择指标字段</option>
              <option v-for="item in indicatorOptions" :key="item.code" :value="item.code">{{ item.code }} {{ item.name }}</option>
            </select>
            <select v-model="sampleState.doc" class="search" style="width: 130px">
              <option v-for="item in varDocOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
            <input v-model="sampleState.value" class="search" style="width: 170px" placeholder="样例取值" />
            <button class="btn ghost small" @click="addSampleRow">＋ 添加变量</button>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="sampleState.show = false">取消</button>
          <button class="btn primary" @click="saveSample">保存样例</button>
        </div>
      </div>
    </div>

    <!-- 规则用例 -->
    <div v-if="caseState.show" class="modal-mask" @click.self="caseState.show = false">
      <div class="modal" style="width: 900px">
        <div class="modal-head">
          规则用例集 · {{ form.code }}
          <span class="x" @click="caseState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="imp-sum">
            <span>正向 / 反向 / 边界 / 依据不足四类场景</span>
            <span>共 <b>{{ caseState.cases.length }}</b> 条</span>
            <span v-if="caseState.summary" style="margin-left: auto">
              回归结果：通过 <b style="color: #0f6e56">{{ caseState.summary.passed }}</b> /
              失败 <b style="color: #a32d2d">{{ caseState.summary.failed }}</b>
            </span>
          </div>
          <div style="display: flex; gap: 8px; margin-bottom: 8px">
            <button v-perm="'rule:case'" class="btn primary small" @click="openCaseEdit()">＋ 新增用例</button>
            <button v-perm="'rule:case'" class="btn ghost small" :disabled="caseState.running" @click="runCases">
              {{ caseState.running ? '回归中…' : '▶ 执行回归' }}
            </button>
            <button v-perm="'rule:case'" class="btn ghost small" :disabled="caseState.running" @click="runAllCases">全量回归脚本</button>
          </div>
          <div style="max-height: 300px; overflow: auto; border: 1px solid #eef2f7; border-radius: 8px">
            <table class="rule-tb">
              <thead>
                <tr>
                  <th style="width: 118px">用例编号</th>
                  <th style="width: 76px">类型</th>
                  <th>用例标题</th>
                  <th style="width: 88px">期望结论</th>
                  <th style="width: 92px">最近结果</th>
                  <th style="width: 74px">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in caseState.cases" :key="item.id">
                  <td>{{ item.caseNo }}</td>
                  <td><span class="tag gray">{{ caseTypeLabel(item.caseType) }}</span></td>
                  <td>{{ item.title }}</td>
                  <td>{{ conclusionLabel(item.expectedConclusion) }}</td>
                  <td>
                    <span v-if="item.lastPass === 1" class="tag green">通过</span>
                    <span v-else-if="item.lastPass === 0" class="tag red">失败</span>
                    <span v-else class="tag gray">未执行</span>
                  </td>
                  <td class="rule-ops">
                    <a @click="openCaseEdit(item)">编辑</a> ·
                    <a class="danger" @click="removeCase(item)">删除</a>
                  </td>
                </tr>
                <tr v-if="!caseState.cases.length"><td colspan="6" class="syn-empty">该规则尚未配置用例</td></tr>
              </tbody>
            </table>
          </div>
          <div v-if="caseState.summary" style="margin-top: 10px">
            <div v-for="detail in caseState.summary.details" :key="detail.caseNo" class="rule-case-run" :class="detail.passed ? 'ok' : 'bad'">
              <b>{{ detail.caseNo }}</b>
              <span>{{ detail.title }}</span>
              <span>期望 {{ conclusionLabel(detail.expectedConclusion) }}</span>
              <span>实际 {{ conclusionLabel(detail.actualConclusion) }}</span>
              <span style="margin-left: auto">{{ detail.passed ? '通过' : '失败' }}</span>
            </div>
          </div>
          <div v-if="caseState.allSummary" class="syn-mono" style="margin-top: 10px">
            全量回归：共 {{ caseState.allSummary.total }} 条，通过 {{ caseState.allSummary.passed }} 条，失败
            {{ caseState.allSummary.failed }} 条
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="caseState.show = false">关闭</button>
        </div>
      </div>
    </div>

    <!-- 用例编辑 -->
    <div v-if="caseEditState.show" class="modal-mask" @click.self="caseEditState.show = false">
      <div class="modal" style="width: 640px">
        <div class="modal-head">{{ caseEditState.id ? '编辑用例' : '新增用例' }}<span class="x" @click="caseEditState.show = false">✕</span></div>
        <div class="modal-body">
          <div class="form-grid" style="grid-template-columns: 1fr 1fr">
            <div class="field">
              <label>用例类型 <em>*</em></label>
              <select v-model="caseEditState.caseType">
                <option v-for="item in caseTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
            <div class="field">
              <label>期望结论 <em>*</em></label>
              <select v-model="caseEditState.expectedConclusion">
                <option v-for="item in conclusionOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
          </div>
          <div class="field">
            <label>用例标题 <em>*</em></label>
            <input v-model="caseEditState.title" />
          </div>
          <div class="field">
            <label>指标样例 JSON</label>
            <textarea v-model="caseEditState.inputJson" rows="5" placeholder='{"IMPL-A04@SFA":"45300","IMPL-A04@CPB":"45300"}' />
          </div>
          <div class="field">
            <label>期望依据</label>
            <input v-model="caseEditState.expectedBasis" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="caseEditState.show = false">取消</button>
          <button class="btn primary" @click="saveCase">保存用例</button>
        </div>
      </div>
    </div>

    <!-- 修改记录 -->
    <div v-if="historyState.show" class="modal-mask" @click.self="historyState.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">规则修改记录 · {{ form.code }}<span class="x" @click="historyState.show = false">✕</span></div>
        <div class="modal-body">
          <div v-for="item in historyState.list" :key="item.id" class="rule-history-item">
            <div class="rule-history-head">
              <b>{{ item.versionNo }}</b>
              <span>{{ formatTime(item.createTime) }}</span>
              <span style="margin-left: auto">{{ item.operator || '—' }}</span>
            </div>
            <div class="rule-history-note">{{ item.changeNote }}</div>
          </div>
          <div v-if="!historyState.list.length" class="syn-empty">暂无修改记录</div>
        </div>
        <div class="modal-foot"><button class="btn ghost" @click="historyState.show = false">关闭</button></div>
      </div>
    </div>

    <!-- 应盖公章编辑 -->
    <div v-if="sealEdit.show" class="modal-mask" @click.self="sealEdit.show = false">
      <div class="modal" style="width: 620px">
        <div class="modal-head">{{ sealEdit.index === null ? '新增应盖公章' : '编辑应盖公章' }}<span class="x" @click="sealEdit.show = false">✕</span></div>
        <div class="modal-body">
          <div class="form-grid" style="grid-template-columns: 1fr 1fr">
            <div class="field">
              <label>所在文档</label>
              <select v-model="sealEdit.item.docName">
                <option v-for="item in sealDocOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
            <div class="field">
              <label>页码 / 区域</label>
              <input v-model="sealEdit.item.pageRegion" placeholder="如 落款页" />
            </div>
            <div class="field">
              <label>公章类型</label>
              <select v-model="sealEdit.item.sealType">
                <option v-for="item in sealTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
            <div class="field">
              <label>盖章顺序</label>
              <input v-model.number="sealEdit.item.sealOrder" type="number" min="1" />
            </div>
          </div>
          <div class="field">
            <label>预期盖章单位名称</label>
            <input v-model="sealEdit.item.expectedUnit" />
          </div>
          <div class="er-checks">
            <label class="er-chk"><input v-model="sealEdit.item.required" type="checkbox" :true-value="1" :false-value="0" /><span>必需公章</span></label>
            <label class="er-chk"><input v-model="sealEdit.item.consistency" type="checkbox" :true-value="1" :false-value="0" /><span>校验单位一致性</span></label>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="sealEdit.show = false">取消</button>
          <button class="btn primary" @click="saveSealItem">保存</button>
        </div>
      </div>
    </div>

    <!-- OCR 检测项 -->
    <div v-if="ocrEdit.show" class="modal-mask" @click.self="ocrEdit.show = false">
      <div class="modal" style="width: 620px">
        <div class="modal-head">新增 OCR 检测项<span class="x" @click="ocrEdit.show = false">✕</span></div>
        <div class="modal-body">
          <div class="form-grid" style="grid-template-columns: 1fr 1.4fr 0.7fr">
            <div class="field"><label>页码</label><input v-model="ocrEdit.item.pageNo" placeholder="P1 / 落款页" /></div>
            <div class="field"><label>检测项</label><input v-model="ocrEdit.item.itemName" placeholder="如 项目名称" /></div>
            <div class="field"><label>最少次数</label><input v-model.number="ocrEdit.item.minCount" type="number" min="1" /></div>
          </div>
          <div class="field"><label>识别文字 / 关键词</label><input v-model="ocrEdit.item.expectText" /></div>
          <div class="field"><label>提示说明</label><input v-model="ocrEdit.item.tip" /></div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="ocrEdit.show = false">取消</button>
          <button class="btn primary" @click="saveOcrItem">保存</button>
        </div>
      </div>
    </div>

    <!-- 删除确认 -->
    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal" style="width: 440px">
        <div class="modal-head">删除规则<span class="x" @click="deleteState.show = false">✕</span></div>
        <div class="modal-body">
          <div style="font-size: 13px; line-height: 1.9; color: #374151">
            确定删除规则「{{ form.name }}」（{{ form.code }}）吗？
            <div style="font-size: 12px; color: #9ca3af">仅草稿规则可删除，删除后版本记录与用例一并清除。</div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="removeRule">{{ deleting ? '删除中…' : '确认删除' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  batchDeleteRules,
  batchUpdateRuleStatus,
  createRule,
  createRuleCase,
  deleteRule,
  deleteRuleCase,
  fetchRuleCases,
  fetchRuleDetail,
  fetchRuleHistory,
  fetchRuleTree,
  runAiRule,
  runAllRuleCases,
  runRuleCases,
  testRuleExpression,
  updateRule,
  updateRuleCase,
  updateRuleStatus
} from '@/api/rule'
import { ElMessageBox } from 'element-plus'
import { fetchIndicatorOptions } from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const dicts = ref<DictMap>({})
const groups = ref<any[]>([])
const stats = reactive({ total: 0, effective: 0, disabled: 0, draft: 0, archived: 0 })
const keyword = ref('')
const statusFilter = ref('')
const collapsed = reactive<Record<string, boolean>>({})
const indicatorOptions = ref<any[]>([])
const creating = ref(false)
const saving = ref(false)
const deleting = ref(false)
const testing = ref(false)
const aiRunning = ref(false)
const testResult = ref<any>(null)
const aiResult = ref<any>(null)
const aiText = ref('')
const constInput = ref('')
const insertIndicator = ref('')
const insertDoc = ref('SFA')
const exprRef = ref<HTMLTextAreaElement | null>(null)
const sealChecks = reactive({ ocr: true, pos: true, abn: true, order: true })

const form = reactive<any>(blankForm())
const sampleRows = reactive<{ variable: string; value: string }[]>([])
const sampleState = reactive({
  show: false,
  indicator: '',
  doc: 'SFA',
  value: ''
})
const caseState = reactive({ show: false, cases: [] as any[], running: false, summary: null as any, allSummary: null as any })
const caseEditState = reactive({
  show: false,
  id: null as number | null,
  caseType: 'POSITIVE',
  title: '',
  inputJson: '',
  expectedConclusion: 'PASS',
  expectedBasis: ''
})
const historyState = reactive({ show: false, list: [] as any[] })
const deleteState = reactive({ show: false })
const sealEdit = reactive({ show: false, index: null as number | null, item: sealItem() })
const ocrEdit = reactive({ show: false, item: ocrItem() })

const typeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_type'))
const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_status'))
const analysisOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_analysis_type'))
const caseTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_case_type'))
const sealTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_seal_type'))
const sealDocOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_seal_doc'))
const varDocOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_var_doc'))
const projectTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'project_type'))
const fundFieldOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'fund_field'))
const conclusionOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_conclusion'))

const operators = [
  { label: '+', value: ' + ' },
  { label: '-', value: ' - ' },
  { label: '×', value: ' * ' },
  { label: '÷', value: ' / ' },
  { label: '==', value: ' == ' },
  { label: '!=', value: ' != ' },
  { label: '>', value: ' > ' },
  { label: '<', value: ' < ' },
  { label: '≥', value: ' >= ' },
  { label: '≤', value: ' <= ' },
  { label: 'AND', value: ' AND ' },
  { label: 'OR', value: ' OR ' },
  { label: 'NOT', value: ' NOT ' },
  { label: '(', value: '(' },
  { label: ')', value: ')' }
]

const docByCategory: Record<string, string> = { IMPL: 'SFA', FIN: 'CPB', LAW: 'LGL', UNIT: 'UNIT' }
const quickFields = computed(() =>
  indicatorOptions.value.slice(0, 12).map((item) => ({
    code: `${item.code}@${docByCategory[item.category] || 'UNIT'}`,
    name: item.name
  }))
)

const testStateText = computed(() => (testResult.value ? `已测试 · ${conclusionLabel(testResult.value.conclusion)}` : '未测试'))
const testStateClass = computed(() => (testResult.value ? (testResult.value.conclusion === 'PASS' ? 'ok' : 'warn') : ''))

onMounted(async () => {
  await Promise.all([loadDicts(), loadIndicators(), loadTree(true)])
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'rule_type',
      'rule_status',
      'rule_analysis_type',
      'rule_case_type',
      'rule_seal_type',
      'rule_seal_doc',
      'rule_var_doc',
      'project_type',
      'fund_field',
      'rule_conclusion'
    ])
  } catch {
    dicts.value = {}
  }
}

async function loadIndicators() {
  try {
    indicatorOptions.value = await fetchIndicatorOptions()
  } catch {
    indicatorOptions.value = []
  }
}

async function loadTree(autoSelect = false) {
  const tree = await fetchRuleTree({
    keyword: keyword.value.trim() || undefined,
    status: statusFilter.value || undefined
  })
  groups.value = tree.groups || []
  stats.total = tree.total || 0
  stats.effective = tree.effective || 0
  stats.disabled = tree.disabled || 0
  stats.draft = tree.draft || 0
  stats.archived = tree.archived || 0
  if (autoSelect && !form.id && !creating.value) {
    const first = groups.value.find((group) => group.rules?.length)?.rules?.[0]
    if (first) {
      await selectRule(first)
    }
  }
}

function toggle(key: string) {
  collapsed[key] = !collapsed[key]
}

function toggleAll() {
  const anyOpen = groups.value.some((group) => !collapsed[group.analysisType] && group.rules?.length)
  groups.value.forEach((group) => {
    collapsed[group.analysisType] = anyOpen
  })
}

async function selectRule(rule: any) {
  const detail = await fetchRuleDetail(rule.id)
  fillForm(detail)
  creating.value = false
  testResult.value = null
  aiResult.value = null
  aiText.value = ''
  loadSample(rule.code)
}

function fillForm(detail: any) {
  const rule = detail.rule || {}
  Object.assign(form, blankForm(), rule, {
    isKey: rule.isKey || 0,
    sealItems: detail.sealItems || [],
    ocrItems: detail.ocrItems || []
  })
  form.aiRetry = rule.aiRetry ?? 1
  form.aiMinConfidence = rule.aiMinConfidence ?? 0.7
  form.sealMinConfidence = rule.sealMinConfidence ?? 0.85
  form.sealTiltMax = rule.sealTiltMax ?? 15
  form.sealCoverMax = rule.sealCoverMax ?? 20
  sealChecks.ocr = rule.sealOcr !== 0
  sealChecks.pos = rule.sealPos !== 0
  sealChecks.abn = rule.sealAbn !== 0
  sealChecks.order = rule.sealOrder !== 0
  if (rule.ruleType === 'AI' && (!rule.aiSystemPrompt || !rule.aiUserPrompt)) {
    fillAiPrompt()
  }
}

function blankForm() {
  return {
    id: null,
    code: '',
    name: '',
    analysisType: 'CONSISTENCY',
    ruleType: '',
    l1: '',
    l2: '',
    content: '',
    description: '',
    projectType: '',
    fundField: '',
    batchVer: '',
    versionNo: 'V1.0',
    owner: '',
    isKey: 0,
    status: 'DRAFT',
    expression: '',
    aiSystemPrompt: '',
    aiUserPrompt: '',
    aiRetry: 1,
    aiMinConfidence: 0.7,
    sealDocScope: '《实施方案》落款页',
    sealMinConfidence: 0.85,
    sealTiltMax: 15,
    sealCoverMax: 20,
    sealItems: [] as any[],
    ocrItems: [] as any[],
    updateTime: '',
    updatedBy: ''
  }
}

function newRule() {
  creating.value = true
  Object.assign(form, blankForm())
  form.code = nextCode()
  form.status = 'DRAFT'
  sampleRows.splice(0, sampleRows.length)
  testResult.value = null
  aiResult.value = null
  aiText.value = ''
}

function nextCode() {
  let max = 0
  groups.value.forEach((group) => {
    ;(group.rules || []).forEach((rule: any) => {
      const matched = /R-\d{4}-(\d+)/.exec(rule.code || '')
      if (matched) {
        max = Math.max(max, Number(matched[1]))
      }
    })
  })
  return `R-2026-${String(max + 1).padStart(3, '0')}`
}

async function resetForm() {
  if (!form.id) {
    newRule()
    toast('已重置新建表单')
    return
  }
  await selectRule({ id: form.id })
  toast('已恢复为上次保存的配置')
}

function fillAiPrompt() {
  const l1 = form.l1 || '材料'
  form.aiSystemPrompt = `你是政府专项债券项目申报材料审核专家，负责“${l1}”类审核。仅依据给定材料原文判断，不得臆测或补写；结论须给出原文摘录与页码。`
  form.aiUserPrompt = `审核对象：《实施方案》《财务评价报告》《法律意见书》《系统填报数据》\n审核要点：${form.l2 || form.content || '按规则描述逐条核对'}\n输出格式：JSON {"conclusion":"PASS/FAIL/INSUFFICIENT","basis":"原文摘录 + 页码","differences":["差异项"]}`
}

async function save() {
  if (!form.name?.trim()) {
    toast('请填写规则名称', 'err')
    return
  }
  if (!form.code?.trim()) {
    toast('请填写规则唯一编号', 'err')
    return
  }
  if (!form.ruleType) {
    toast('请选择规则类型', 'err')
    return
  }
  if (form.ruleType === 'CODE' && !form.expression?.trim()) {
    toast('代码逻辑规则必须配置判定表达式', 'err')
    return
  }
  const sampleData = sampleMap()
  if (form.ruleType === 'CODE' && Object.keys(sampleData).length === 0 && (!form.id || !form.exprTested)) {
    toast('保存前必须维护样例数据并执行测试', 'warn')
    sampleState.show = true
    return
  }
  saving.value = true
  try {
    const payload = buildPayload(sampleData)
    if (form.id) {
      await updateRule(form.id, payload)
      toast('规则配置已保存')
    } else {
      const created = await createRule(payload)
      toast('规则已创建')
      await loadTree()
      await selectRule({ id: created.id })
      return
    }
    await loadTree()
    await selectRule({ id: form.id })
  } finally {
    saving.value = false
  }
}

function buildPayload(sampleData: Record<string, any>) {
  return {
    code: form.code.trim(),
    name: form.name.trim(),
    analysisType: form.analysisType,
    ruleType: form.ruleType,
    l1: form.l1,
    l2: form.l2,
    content: form.content,
    description: form.description,
    projectType: form.projectType || null,
    fundField: form.fundField || null,
    batchVer: form.batchVer,
    owner: form.owner,
    isKey: form.isKey ? 1 : 0,
    status: form.status,
    expression: form.expression,
    aiSystemPrompt: form.aiSystemPrompt,
    aiUserPrompt: form.aiUserPrompt,
    aiRetry: form.aiRetry,
    aiMinConfidence: form.aiMinConfidence,
    sealDocScope: form.sealDocScope,
    sealMinConfidence: form.sealMinConfidence,
    sealTiltMax: form.sealTiltMax,
    sealCoverMax: form.sealCoverMax,
    sealOcr: sealChecks.ocr ? 1 : 0,
    sealPos: sealChecks.pos ? 1 : 0,
    sealAbn: sealChecks.abn ? 1 : 0,
    sealOrder: sealChecks.order ? 1 : 0,
    sealItems: form.sealItems,
    ocrItems: form.ocrItems,
    sampleData
  }
}

async function toggleStatus() {
  const target = form.status === 'EFFECTIVE' ? 'DISABLED' : 'EFFECTIVE'
  await updateRuleStatus(form.id, target)
  toast(`规则已${target === 'EFFECTIVE' ? '启用' : '停用'}`)
  await loadTree()
  await selectRule({ id: form.id })
}

async function removeRule() {
  deleting.value = true
  try {
    await deleteRule(form.id)
    deleteState.show = false
    toast('规则已删除')
    Object.assign(form, blankForm())
    await loadTree()
  } finally {
    deleting.value = false
  }
}

// ============ 批量操作 ============
const selectedIds = ref<number[]>([])

async function batchStatus(status: 'EFFECTIVE' | 'DISABLED') {
  if (!selectedIds.value.length) {
    return
  }
  const label = status === 'EFFECTIVE' ? '启用' : '停用'
  const tip =
    status === 'EFFECTIVE'
      ? '草稿 / 停用 / 归档规则将启用（代码规则需已通过表达式测试），其余自动跳过。'
      : '仅生效规则会停用，其余自动跳过。'
  try {
    await ElMessageBox.confirm(`确认批量${label}所选 ${selectedIds.value.length} 条规则？${tip}`, `批量${label}`)
  } catch {
    return
  }
  try {
    const ids = [...selectedIds.value]
    const result = await batchUpdateRuleStatus(ids, status)
    toast(`已${label} ${result?.updated ?? 0} 条${result?.skipped ? `，跳过 ${result.skipped} 条` : ''}`)
    selectedIds.value = []
    await loadTree()
    if (form.id && ids.includes(form.id)) {
      await selectRule({ id: form.id })
    }
  } catch (e: any) {
    toast(e?.message || `批量${label}失败`, 'err')
  }
}

async function batchRemove() {
  if (!selectedIds.value.length) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认批量删除所选 ${selectedIds.value.length} 条规则？仅草稿规则可删除，其余自动跳过，删除后不可恢复。`,
      '批量删除'
    )
  } catch {
    return
  }
  try {
    const ids = [...selectedIds.value]
    const result = await batchDeleteRules(ids)
    toast(`已删除 ${result?.deleted ?? 0} 条${result?.skipped ? `，跳过 ${result.skipped} 条` : ''}`)
    selectedIds.value = []
    if (form.id && ids.includes(form.id)) {
      Object.assign(form, blankForm())
    }
    await loadTree()
  } catch (e: any) {
    toast(e?.message || '批量删除失败', 'err')
  }
}

// ============ 表达式 ============
function insertToken(token: string) {
  const textarea = exprRef.value
  if (!textarea) {
    form.expression = (form.expression || '') + token
    return
  }
  const start = textarea.selectionStart ?? textarea.value.length
  const end = textarea.selectionEnd ?? textarea.value.length
  form.expression = `${textarea.value.slice(0, start)}${token}${textarea.value.slice(end)}`
  requestAnimationFrame(() => {
    textarea.focus()
    textarea.selectionStart = textarea.selectionEnd = start + token.length
  })
  testResult.value = null
}

function insertConst() {
  if (!constInput.value.trim()) {
    toast('请先输入常量', 'warn')
    return
  }
  insertToken(constInput.value.trim())
}

function insertVar() {
  if (!insertIndicator.value) {
    toast('请选择指标字段', 'warn')
    return
  }
  insertToken(`${insertIndicator.value}@${insertDoc.value}`)
}

async function runTest() {
  if (!form.expression?.trim()) {
    toast('请先配置判定表达式', 'err')
    return
  }
  if (!Object.keys(sampleMap()).length) {
    toast('请先维护样例数据', 'warn')
    sampleState.show = true
    return
  }
  testing.value = true
  try {
    testResult.value = await testRuleExpression({ expression: form.expression, sampleData: sampleMap() })
    toast(testResult.value.conclusion === 'PASS' ? '测试通过' : testResult.value.message)
  } finally {
    testing.value = false
  }
}

// ============ 样例数据 ============
function openSample() {
  loadSample(form.code)
  sampleState.show = true
}

function loadSample(code: string) {
  sampleRows.splice(0, sampleRows.length)
  if (!code) {
    return
  }
  try {
    const raw = localStorage.getItem(`rule-sample-${code}`)
    if (raw) {
      const parsed = JSON.parse(raw)
      Object.entries(parsed).forEach(([variable, value]) => {
        sampleRows.push({ variable, value: String(value) })
      })
    }
  } catch {
    // 本地样例损坏时忽略
  }
}

function addSampleRow() {
  if (!sampleState.indicator) {
    toast('请选择指标字段', 'warn')
    return
  }
  const variable = `${sampleState.indicator}@${sampleState.doc}`
  if (sampleRows.some((row) => row.variable === variable)) {
    toast('该变量已存在', 'warn')
    return
  }
  sampleRows.push({ variable, value: sampleState.value })
  sampleState.value = ''
}

function saveSample() {
  if (!Object.keys(sampleMap()).length) {
    toast('请至少配置一项样例数据', 'warn')
    return
  }
  if (form.code) {
    localStorage.setItem(`rule-sample-${form.code}`, JSON.stringify(sampleMap()))
  }
  sampleState.show = false
  toast('样例数据已保存')
}

function sampleMap() {
  const map: Record<string, any> = {}
  sampleRows.forEach((row) => {
    if (row.variable.trim()) {
      map[row.variable.trim()] = row.value
    }
  })
  return map
}

// ============ AI 试跑 ============
async function runAiTest() {
  if (!aiText.value.trim()) {
    toast('请先填写材料文本', 'warn')
    return
  }
  aiRunning.value = true
  try {
    aiResult.value = await runAiRule(form.id, aiText.value)
  } finally {
    aiRunning.value = false
  }
}

// ============ 用例 ============
async function openCases() {
  caseState.summary = null
  caseState.allSummary = null
  caseState.cases = await fetchRuleCases(form.id)
  caseState.show = true
}

function openCaseEdit(item?: any) {
  if (item) {
    Object.assign(caseEditState, {
      show: true,
      id: item.id,
      caseType: item.caseType,
      title: item.title,
      inputJson: item.inputJson || '',
      expectedConclusion: item.expectedConclusion,
      expectedBasis: item.expectedBasis || ''
    })
    return
  }
  Object.assign(caseEditState, {
    show: true,
    id: null,
    caseType: 'POSITIVE',
    title: '',
    inputJson: '',
    expectedConclusion: 'PASS',
    expectedBasis: ''
  })
}

async function saveCase() {
  if (!caseEditState.title.trim()) {
    toast('请填写用例标题', 'err')
    return
  }
  if (caseEditState.inputJson.trim()) {
    try {
      JSON.parse(caseEditState.inputJson)
    } catch {
      toast('指标样例不是合法 JSON', 'err')
      return
    }
  }
  const payload = {
    caseType: caseEditState.caseType,
    title: caseEditState.title.trim(),
    inputJson: caseEditState.inputJson,
    expectedConclusion: caseEditState.expectedConclusion,
    expectedBasis: caseEditState.expectedBasis
  }
  if (caseEditState.id) {
    await updateRuleCase(caseEditState.id, payload)
  } else {
    await createRuleCase(form.id, payload)
  }
  caseEditState.show = false
  caseState.cases = await fetchRuleCases(form.id)
  toast('用例已保存')
}

async function removeCase(item: any) {
  await deleteRuleCase(item.id)
  caseState.cases = await fetchRuleCases(form.id)
  toast('用例已删除')
}

async function runCases() {
  caseState.running = true
  try {
    caseState.summary = await runRuleCases(form.id)
    caseState.cases = await fetchRuleCases(form.id)
    toast(`回归完成：通过 ${caseState.summary.passed} / 失败 ${caseState.summary.failed}`)
  } finally {
    caseState.running = false
  }
}

async function runAllCases() {
  caseState.running = true
  try {
    caseState.allSummary = await runAllRuleCases()
    caseState.cases = await fetchRuleCases(form.id)
    toast(`全量回归完成：${caseState.allSummary.passed}/${caseState.allSummary.total} 通过`)
  } finally {
    caseState.running = false
  }
}

// ============ 版本记录 ============
async function openHistory() {
  historyState.list = await fetchRuleHistory(form.id)
  historyState.show = true
}

// ============ 印章配置 ============
function sealItem() {
  return {
    docName: 'IMPL',
    pageRegion: '落款页',
    sealType: 'BAR_UNIT',
    expectedUnit: '',
    sealOrder: 1,
    required: 1,
    consistency: 1
  }
}

function ocrItem() {
  return { pageNo: 'P1', itemName: '', expectText: '', minCount: 1, tip: '' }
}

function openSealItem(index?: number) {
  if (typeof index === 'number') {
    sealEdit.index = index
    sealEdit.item = { ...form.sealItems[index] }
  } else {
    sealEdit.index = null
    sealEdit.item = sealItem()
    sealEdit.item.sealOrder = form.sealItems.length + 1
  }
  sealEdit.show = true
}

function saveSealItem() {
  if (!sealEdit.item.expectedUnit?.trim()) {
    toast('请填写预期盖章单位名称', 'warn')
    return
  }
  if (sealEdit.index === null) {
    form.sealItems.push({ ...sealEdit.item })
  } else {
    form.sealItems[sealEdit.index] = { ...sealEdit.item }
  }
  sealEdit.show = false
  toast('应盖公章已更新，保存配置后生效')
}

function openOcrItem() {
  ocrEdit.item = ocrItem()
  ocrEdit.show = true
}

function saveOcrItem() {
  if (!ocrEdit.item.itemName.trim()) {
    toast('请填写检测项名称', 'warn')
    return
  }
  form.ocrItems.push({ ...ocrEdit.item })
  ocrEdit.show = false
  toast('OCR 检测项已添加，保存配置后生效')
}

// ============ 展示辅助 ============
function analysisLabel(code?: string) {
  return analysisOptions.value.find((item) => item.code === code)?.name || code || '未分类'
}

function statusLabel(code?: string) {
  return statusOptions.value.find((item) => item.code === code)?.name || code || '草稿'
}

function statusTag(code?: string) {
  if (code === 'EFFECTIVE') return 'green'
  if (code === 'DRAFT') return 'amber'
  return 'gray'
}

function typeLabel(code?: string) {
  return typeOptions.value.find((item) => item.code === code)?.name || '未选择'
}

function typeTag(code?: string) {
  if (code === 'CODE') return 'blue'
  if (code === 'AI') return 'purple'
  if (code === 'SEAL') return 'amber'
  return 'gray'
}

function caseTypeLabel(code?: string) {
  return caseTypeOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function sealTypeLabel(code?: string) {
  return sealTypeOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function sealDocLabel(code?: string) {
  return sealDocOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function conclusionLabel(code?: string) {
  return conclusionOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}
</script>

<style scoped>
.rule-chk {
  margin-right: 6px;
  flex: none;
  cursor: pointer;
}

.rule-batch-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
  padding: 8px 10px;
  background: #eff5fc;
  border: 1px solid #c8def2;
  border-radius: 8px;
  font-size: 12px;
}

.rule-batch-bar b {
  color: #1b7fb8;
  font-weight: 600;
}

.rule-batch-bar a {
  font-size: 12px;
  cursor: pointer;
}
</style>
