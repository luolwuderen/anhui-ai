<template>
  <div class="page">
    <div ref="splitRef" class="split rule-split" :class="{ 'is-resizing': treeResizing }" :style="{ gridTemplateColumns: `${treeWidth}px minmax(0, 1fr)` }">
      <div class="card rule-tree-card">
        <div
          class="tree-resizer"
          role="separator"
          aria-orientation="vertical"
          aria-label="拖动调整规则分类树宽度"
          :aria-valuenow="treeWidth"
          :aria-valuemin="TREE_WIDTH_MIN"
          :aria-valuemax="TREE_WIDTH_MAX"
          title="拖动调整分类树宽度"
          tabindex="0"
          @mousedown="startTreeResize"
          @keydown="onTreeResizerKeydown"
        ><span /></div>
        <div class="rule-cat-head">
          <h3>规则分类树</h3>
          <a v-if="canBatchOperate" class="rule-batch-entry" @click="toggleBatchMode">
            {{ batchMode ? '完成' : '批量操作' }}
          </a>
        </div>
        <div class="toolbar" style="margin-bottom: 8px">
          <input v-model="keyword" class="search" placeholder="模糊查询规则名称..." style="flex: 1; min-width: 0" @input="loadTree()" />
          <select v-model="statusFilter" class="search" style="width: 96px; flex: none; padding-left: 8px" @change="loadTree()">
            <option value="">全部状态</option>
            <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
        </div>
        <div class="tree rule-tree-list" :class="{ 'is-batch': batchMode }" style="max-height: 470px; overflow-y: auto">
          <div class="tree-node tree-root-node" @click="toggleAll">
            <span class="rule-cat-name">
              <span class="rule-cat-arrow">{{ allExpanded ? '▾' : '▶' }}</span>
              全部规则
            </span>
            <span class="count">{{ rootCount }}</span>
          </div>
          <template v-for="row in treeRows" :key="row.key">
            <div
              v-if="row.type === 'category'"
              class="tree-node l1 ana rule-cat-node rule-tree-child"
              :class="{ 'is-last-child': row.lastChild }"
              :style="{
                paddingLeft: `${22 + row.depth * 14}px`,
                '--guide-x': `${15 + row.depth * 14}px`
              }"
              @click="toggleCat(row.key)"
            >
              <span class="rule-cat-name">
                <span class="rule-cat-arrow">{{ row.hasChildren ? (row.expanded ? '▾' : '▶') : '' }}</span>
                {{ row.name }}
              </span>
              <span class="rule-cat-tools">
                <a
                  v-if="row.depth === 0 && row.id != null && !treeFiltering"
                  v-perm="'rule:delete'"
                  class="rule-cat-del"
                  :class="{ 'is-blocked': row.hasChildren }"
                  :aria-label="row.hasChildren ? '分类非空，不可删除' : `删除分类 ${row.name}`"
                  :title="row.hasChildren ? '分类下存在子分类或规则，清空后可删除' : '删除空的一级分类'"
                  @click.stop="removeTreeCategory(row)"
                >×</a>
                <span class="count">{{ row.count }}</span>
              </span>
            </div>
            <div
              v-else
              class="tree-node l2 rule-leaf-node rule-tree-child"
              :class="{
                sel: form.id === row.rule.id,
                'is-off': row.rule.status === 'DISABLED' || row.rule.status === 'ARCHIVED',
                'is-last-child': row.lastChild
              }"
              :style="{
                paddingLeft: `${30 + row.depth * 14}px`,
                '--guide-x': `${15 + row.depth * 14}px`
              }"
              :title="`${row.rule.code} ${row.rule.l2 || row.rule.name}`"
              @click="selectRule(row.rule)"
            >
              <input
                v-if="batchMode"
                v-perm="'rule:status'"
                v-model="selectedIds"
                class="rule-chk"
                type="checkbox"
                :value="row.rule.id"
                @click.stop
              />
              <span class="ind-code">{{ row.rule.code }}</span>
              <span class="ind-nm">{{ row.rule.name }}</span>
              <span v-if="row.rule.status !== 'EFFECTIVE'" class="ind-st" :class="row.rule.status === 'DRAFT' ? 'draft' : 'off'">
                {{ statusLabel(row.rule.status) }}
              </span>
            </div>
          </template>
          <div v-if="!treeRows.length" style="font-size: 12px; color: #9ca3af; padding: 10px 8px">未检索到匹配规则</div>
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
        <div class="rule-tree-actions">
          <div v-perm="'rule:create'" class="rule-add-wrap">
            <button class="btn primary rule-add-trigger" @click="addMenuOpen = !addMenuOpen">
              ＋ 新增规则
              <span class="rule-add-caret">▾</span>
            </button>
            <template v-if="addMenuOpen">
              <div class="rule-add-mask" @click="addMenuOpen = false"></div>
              <div class="rule-add-menu">
                <a @click="chooseAddRule">新增具体规则</a>
                <a @click="chooseAddCategory">新增分类（支持多级）</a>
              </div>
            </template>
          </div>
        </div>
        <div class="rule-tree-expand">
          <a @click="toggleAll">展开/收起</a>
        </div>
      </div>

      <div class="card">
        <h3 style="margin-bottom: 8px">
          规则配置
          <span style="font-weight: 400; font-size: 13px; color: #4b5563">
            　{{ form.id ? `${form.name}（${form.code}）` : creating ? '新建规则' : '—' }}
          </span>
          <span v-if="form.id" class="ind-log-inline">
            <a
              v-if="canViewHistory"
              class="ind-log-link"
              title="查看变更详情"
              @click="openHistory"
            >
              最近更新 {{ formatTime(form.updateTime) }}　<span class="who">by {{ form.updatedBy || '—' }}</span>
            </a>
            <span v-else>最近更新 {{ formatTime(form.updateTime) }}　<span class="who">by {{ form.updatedBy || '—' }}</span></span>
          </span>
        </h3>
        <div class="ind-ops">
          <span class="tag" :class="statusTag(form.status)">{{ statusLabel(form.status) }}</span>
          <span v-if="form.isKey" class="tag red">关键项</span>
          <span style="margin-left: auto" class="row-flex">
            <button v-perm="'rule:status'" class="btn ghost small" :disabled="!form.id" @click="toggleStatus">
              {{ form.status === 'EFFECTIVE' ? '停用' : '启用' }}
            </button>
            <button class="btn ghost small" @click="resetForm">重置</button>
            <button v-perm="'rule:delete'" class="btn danger small" :disabled="!form.id" @click="deleteState.show = true">删除</button>
            <button v-perm="form.id ? 'rule:update' : 'rule:create'" class="btn primary small" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存配置' }}
            </button>
          </span>
        </div>

        <div class="form-grid rule-base-grid">
          <div class="field">
            <label>规则名称 <em>*</em></label>
            <input v-model="form.name" />
          </div>
          <div class="field">
            <label>规则编码 <em>*</em></label>
            <input v-model="form.code" :readonly="!!form.id" :style="form.id ? 'background:#F0F1F3;color:#6B7280;cursor:not-allowed' : ''" />
          </div>
          <div class="field">
            <label>规则实现方式 <em>*</em></label>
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
          <div class="field rule-key-field">
            <label>是否关键项</label>
            <label class="rule-key-box">
              <input v-model="form.isKey" type="checkbox" :true-value="1" :false-value="0" />
              <span>标记为关键项</span>
            </label>
          </div>
        </div>
        <div class="field rule-desc-field">
          <label>规则描述</label>
          <textarea v-model="form.description" rows="3" />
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
            <span class="rule-hint">变量格式：指标编码@文档编码，如 IMPL-003@SFA</span>
          </div>
          <textarea
            ref="exprRef"
            v-model="form.expression"
            class="ex-ta"
            rows="4"
            placeholder="例：SIMILAR(IMPL-003@SFA, IMPL-003@CPB, 0) AND EQ(IMPL-000@SFA, UNIT-000@UNIT)"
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

    <!-- 新增规则分类（支持多级） -->
    <div v-if="categoryState.show" class="modal-mask" @click.self="closeCategoryDialog">
      <div class="modal rule-cat-modal" style="width: 480px">
        <div class="modal-head">
          新增规则分类
          <span class="x" @click="closeCategoryDialog">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>分类名称 <em>*</em></label>
            <input
              v-model="categoryState.name"
              maxlength="100"
              placeholder="请输入分类名称"
              @keyup.enter="saveCategory"
            />
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>上级分类</label>
            <select v-model="categoryState.parentId">
              <option :value="0">一级分类（不选上级）</option>
              <option v-for="item in categorySelectOptions" :key="item.id" :value="item.id">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="rule-cat-hint">选择已有分类作为上级，可创建二级、三级等多级分类。</div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeCategoryDialog">取消</button>
          <button class="btn primary" :disabled="categoryState.saving" @click="saveCategory">
            {{ categoryState.saving ? '保存中…' : '保存分类' }}
          </button>
        </div>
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
            <textarea v-model="caseEditState.inputJson" rows="5" placeholder='{"IMPL-003@SFA":"45300","IMPL-003@CPB":"45300"}' />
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
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  batchDeleteRules,
  batchUpdateRuleStatus,
  createRule,
  createRuleCase,
  createRuleCategory,
  deleteRule,
  deleteRuleCase,
  deleteRuleCategory,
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
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canViewHistory = computed(() => userStore.perms.includes('rule:history'))
const canBatchOperate = computed(() =>
  userStore.perms.some((perm) => ['rule:status', 'rule:delete'].includes(perm))
)

const TREE_WIDTH_STORAGE_KEY = 'rule-definition.tree-width'
const TREE_WIDTH_DEFAULT = 312
const TREE_WIDTH_MIN = 260
const TREE_WIDTH_MAX = 560
const CONFIG_PANEL_MIN_WIDTH = 420
const splitRef = ref<HTMLElement | null>(null)

function getMaxTreeWidth() {
  const containerWidth = splitRef.value?.clientWidth || 0
  if (!containerWidth) return TREE_WIDTH_MAX
  return Math.max(
    TREE_WIDTH_MIN,
    Math.min(TREE_WIDTH_MAX, containerWidth - 12 - CONFIG_PANEL_MIN_WIDTH)
  )
}

function clampTreeWidth(width: number) {
  const safeWidth = Number.isFinite(width) ? Math.round(width) : TREE_WIDTH_DEFAULT
  return Math.min(getMaxTreeWidth(), Math.max(TREE_WIDTH_MIN, safeWidth))
}

function readStoredTreeWidth() {
  try {
    const raw = window.localStorage.getItem(TREE_WIDTH_STORAGE_KEY)
    if (raw !== null) {
      const stored = Number(raw)
      if (Number.isFinite(stored)) return clampTreeWidth(stored)
    }
  } catch {
    // 本地存储不可用时使用默认宽度
  }
  return TREE_WIDTH_DEFAULT
}

const treeWidth = ref(readStoredTreeWidth())
const treeResizing = ref(false)
let treeDragState: { startX: number; startWidth: number } | null = null

function persistTreeWidth() {
  try {
    window.localStorage.setItem(TREE_WIDTH_STORAGE_KEY, String(treeWidth.value))
  } catch {
    // 宽度偏好仅在当前会话生效
  }
}

function onTreeResizeMove(event: MouseEvent) {
  if (!treeDragState) return
  treeWidth.value = clampTreeWidth(treeDragState.startWidth + event.clientX - treeDragState.startX)
}

function stopTreeResize() {
  if (!treeResizing.value) return
  treeResizing.value = false
  treeDragState = null
  window.document.body.classList.remove('rule-tree-resizing')
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  persistTreeWidth()
}

function startTreeResize(event: MouseEvent) {
  event.preventDefault()
  treeDragState = { startX: event.clientX, startWidth: treeWidth.value }
  treeResizing.value = true
  window.document.body.classList.add('rule-tree-resizing')
  window.addEventListener('mousemove', onTreeResizeMove)
  window.addEventListener('mouseup', stopTreeResize)
}

function onTreeResizerKeydown(event: KeyboardEvent) {
  let nextWidth: number | null = null
  if (event.key === 'ArrowLeft') nextWidth = treeWidth.value - 16
  if (event.key === 'ArrowRight') nextWidth = treeWidth.value + 16
  if (event.key === 'Home') nextWidth = TREE_WIDTH_MIN
  if (event.key === 'End') nextWidth = getMaxTreeWidth()
  if (nextWidth === null) return
  event.preventDefault()
  treeWidth.value = clampTreeWidth(nextWidth)
  persistTreeWidth()
}

const dicts = ref<DictMap>({})
const groups = ref<any[]>([])
const categories = ref<any[]>([])
const stats = reactive({ total: 0, effective: 0, disabled: 0, draft: 0, archived: 0 })
const keyword = ref('')
const statusFilter = ref('')
const collapsed = reactive<Record<string, boolean>>({})
const batchMode = ref(false)
const addMenuOpen = ref(false)
const categoryState = reactive({
  show: false,
  saving: false,
  parentId: 0 as number,
  name: ''
})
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
const caseTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_case_type'))
const sealTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_seal_type'))
const sealDocOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_seal_doc'))
const varDocOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_var_doc'))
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

onBeforeUnmount(() => {
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  window.document.body.classList.remove('rule-tree-resizing')
})

onMounted(async () => {
  await Promise.all([loadDicts(), loadIndicators(), loadTree(true)])
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'rule_type',
      'rule_status',
      'rule_case_type',
      'rule_seal_type',
      'rule_seal_doc',
      'rule_var_doc',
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

const allTreeRules = computed<any[]>(() =>
  groups.value.flatMap((group: any) => group.rules || [])
)

const categoryMap = computed(() => {
  const map = new Map<number, any>()
  categories.value.forEach((item) => map.set(item.id, item))
  return map
})

const categoryChildrenMap = computed(() => {
  const map = new Map<number, any[]>()
  categories.value.forEach((item) => {
    const parentId = Number(item.parentId || 0)
    if (!map.has(parentId)) {
      map.set(parentId, [])
    }
    map.get(parentId)!.push(item)
  })
  map.forEach((list) => list.sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0) || a.id - b.id))
  return map
})

const rulesByCategory = computed(() => {
  const map = new Map<number | null, any[]>()
  allTreeRules.value.forEach((rule) => {
    const key = rule.categoryId ?? null
    if (!map.has(key)) {
      map.set(key, [])
    }
    map.get(key)!.push(rule)
  })
  map.forEach((list) => list.sort((a, b) => String(a.code).localeCompare(String(b.code))))
  return map
})

const categoryDepthRows = computed(() => {
  const rows: any[] = []
  const walk = (category: any, depth: number) => {
    rows.push({ ...category, depth })
    ;(categoryChildrenMap.value.get(category.id) || []).forEach((child) => walk(child, depth + 1))
  }
  ;(categoryChildrenMap.value.get(0) || []).forEach((root) => walk(root, 0))
  return rows
})

const categorySelectOptions = computed(() =>
  categoryDepthRows.value.map((item) => ({
    id: item.id,
    label: `${'　'.repeat(item.depth)}${item.name}`
  }))
)

const visibleCategoryCounts = computed(() => {
  const counts = new Map<number, number>()
  allTreeRules.value.forEach((rule) => {
    let currentId = rule.categoryId ? Number(rule.categoryId) : null
    const guard = new Set<number>()
    while (currentId && categoryMap.value.has(currentId) && !guard.has(currentId)) {
      guard.add(currentId)
      counts.set(currentId, (counts.get(currentId) || 0) + 1)
      currentId = Number(categoryMap.value.get(currentId)?.parentId || 0) || null
    }
  })
  return counts
})

const treeFiltering = computed(() => Boolean(keyword.value.trim() || statusFilter.value))

const allCategoryKeys = computed(() => {
  const keys = categoryDepthRows.value.map((item) => `cat-${item.id}`)
  if ((rulesByCategory.value.get(null) || []).length) {
    keys.push('cat-uncategorized')
  }
  return keys
})

const allExpanded = computed(() => {
  const keys = allCategoryKeys.value
  return keys.length > 0 && keys.every((key) => !collapsed[key])
})

const rootCount = computed(() =>
  treeFiltering.value ? allTreeRules.value.length : stats.total
)

const treeRows = computed(() => {
  const rows: any[] = []
  const filtering = treeFiltering.value

  const walkCategory = (category: any, depth: number) => {
    const count = visibleCategoryCounts.value.get(category.id) || 0
    if (filtering && count === 0) {
      return
    }
    const key = `cat-${category.id}`
    const children = categoryChildrenMap.value.get(category.id) || []
    const rules = rulesByCategory.value.get(category.id) || []
    const hasChildren = children.length > 0 || rules.length > 0
    rows.push({
      type: 'category',
      key,
      id: category.id,
      name: category.name,
      depth,
      count,
      hasChildren,
      expanded: !collapsed[key]
    })
    if (!collapsed[key]) {
      children.forEach((child) => walkCategory(child, depth + 1))
      rules.forEach((rule) => {
        rows.push({ type: 'rule', key: `rule-${rule.id}`, rule, depth: depth + 1 })
      })
    }
  }

  ;(categoryChildrenMap.value.get(0) || []).forEach((root) => walkCategory(root, 0))

  const uncategorized = rulesByCategory.value.get(null) || []
  if (uncategorized.length > 0) {
    const key = 'cat-uncategorized'
    rows.push({
      type: 'category',
      key,
      id: null,
      name: '未分类',
      depth: 0,
      count: uncategorized.length,
      hasChildren: uncategorized.length > 0,
      expanded: !collapsed[key]
    })
    if (!collapsed[key]) {
      uncategorized.forEach((rule) => {
        rows.push({ type: 'rule', key: `rule-${rule.id}`, rule, depth: 1 })
      })
    }
  }

  for (let index = 0; index < rows.length; index += 1) {
    let lastChild = true
    for (let next = index + 1; next < rows.length; next += 1) {
      if (rows[next].depth <= rows[index].depth) {
        lastChild = rows[next].depth < rows[index].depth
        break
      }
    }
    rows[index].lastChild = lastChild
  }

  return rows
})

async function loadTree(autoSelect = false) {
  const tree = await fetchRuleTree({
    keyword: keyword.value.trim() || undefined,
    status: statusFilter.value || undefined
  })
  groups.value = tree.groups || []
  categories.value = tree.categories || []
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

function toggleCat(key: string) {
  collapsed[key] = !collapsed[key]
}

function toggleAll() {
  const keys = allCategoryKeys.value
  const anyOpen = keys.some((key) => !collapsed[key])
  keys.forEach((key) => {
    collapsed[key] = anyOpen
  })
}

function chooseAddRule() {
  addMenuOpen.value = false
  newRule()
}

function chooseAddCategory() {
  addMenuOpen.value = false
  openCategoryCreate()
}

function openCategoryCreate(parentId = 0) {
  categoryState.parentId = Number(parentId || 0)
  categoryState.name = ''
  categoryState.saving = false
  categoryState.show = true
}

function closeCategoryDialog() {
  if (categoryState.saving) {
    return
  }
  categoryState.show = false
}

async function saveCategory() {
  const name = categoryState.name.trim()
  if (!name) {
    toast('请填写分类名称', 'warn')
    return
  }
  const payload = {
    parentId: Number(categoryState.parentId || 0),
    name
  }
  categoryState.saving = true
  try {
    const created = await createRuleCategory(payload)
    toast('规则分类已新增')
    categoryState.show = false
    await loadTree()
    if (payload.parentId > 0) {
      collapsed[`cat-${payload.parentId}`] = false
    }
    if (created?.id != null) {
      collapsed[`cat-${created.id}`] = false
    }
  } finally {
    categoryState.saving = false
  }
}

async function removeTreeCategory(item: any) {
  if (item.hasChildren) {
    toast('该分类下存在子分类或规则，请先清空或调整归属后再删除', 'warn')
    return
  }
  await removeCategory(item)
}

async function removeCategory(item: any) {
  try {
    await ElMessageBox.confirm(`确认删除分类「${item.name}」？存在子分类或规则时无法删除。`, '删除规则分类')
  } catch {
    return
  }
  await deleteRuleCategory(item.id)
  await loadTree()
  toast('规则分类已删除')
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
    analysisType: 'COMPLETENESS',
    categoryId: null as number | null,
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
  const currentCategoryId = form.categoryId
  const currentAnalysisType = form.analysisType
  Object.assign(form, blankForm())
  form.code = nextCode()
  form.categoryId = currentCategoryId
  form.analysisType = currentAnalysisType || form.analysisType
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
    toast('请填写规则编码', 'err')
    return
  }
  if (!form.ruleType) {
    toast('请选择规则实现方式', 'err')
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
    categoryId: form.categoryId || null,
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

function toggleBatchMode() {
  batchMode.value = !batchMode.value
  if (!batchMode.value) {
    selectedIds.value = []
  }
}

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
.rule-tree-card {
  position: relative;
  min-width: 0;
}

.tree-resizer {
  position: absolute;
  top: 0;
  right: -7px;
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 100%;
  cursor: col-resize;
}

.tree-resizer span {
  width: 3px;
  height: 52px;
  border-radius: 3px;
  background: transparent;
  transition: background-color 0.15s ease;
  pointer-events: none;
}

.tree-resizer:hover span,
.tree-resizer:focus-visible span,
.rule-split.is-resizing .tree-resizer span {
  background: #8abce8;
}

.tree-resizer:focus-visible {
  outline: none;
}

.rule-split.is-resizing {
  user-select: none;
}

.ind-log-link {
  color: #2563eb;
  cursor: pointer;
  text-decoration: none;
}

.ind-log-link:hover {
  text-decoration: underline;
}
.rule-cat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.rule-cat-head h3 {
  margin: 0;
}

.rule-batch-entry {
  flex: none;
  font-size: 13px;
  color: #1677b8;
  cursor: pointer;
  white-space: nowrap;
}

.rule-tree-list .tree-root-node {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px 9px 8px;
  margin-bottom: 4px;
  border-radius: 9px;
  background: #f1f7fb;
  color: #0c447c;
  font-size: 14px;
  font-weight: 600;
  user-select: none;
}

.rule-tree-list .tree-root-node::after {
  content: '';
  position: absolute;
  left: 15px;
  top: 50%;
  bottom: -4px;
  border-left: 1px solid #dbe4ee;
  pointer-events: none;
}

.rule-tree-list .tree-root-node .count {
  font-size: 13px;
  font-weight: 400;
  color: #6b7280;
}

.rule-tree-list .rule-cat-node.ana {
  background-color: transparent;
  font-size: 14px;
}

.rule-tree-list .tree-node:hover {
  background-color: #eef5fb;
}

.rule-tree-child {
  position: relative;
  background-image: linear-gradient(#dbe4ee, #dbe4ee);
  background-repeat: no-repeat;
  background-size: 1px 100%;
  background-position: var(--guide-x) 0;
}

.rule-tree-child.is-last-child {
  background-size: 1px 50%;
}

.rule-tree-child::after {
  content: '';
  position: absolute;
  left: var(--guide-x);
  top: 50%;
  width: 13px;
  border-top: 1px solid #dbe4ee;
  pointer-events: none;
}

.rule-tree-list.is-batch .rule-tree-child {
  background-image: none;
}

.rule-tree-list.is-batch .rule-tree-child::after {
  display: none;
}

.rule-tree-list .rule-leaf-node {
  padding-top: 9px;
  padding-bottom: 9px;
}

.rule-tree-list .ind-code {
  min-width: 68px;
  margin-right: 10px;
  font-size: 12px;
  color: #5f9fcb;
  opacity: 1;
}

.rule-tree-list .tree-node.sel .ind-nm {
  color: #1677b8;
  font-weight: 500;
}

.rule-base-grid .field {
  margin-bottom: 18px;
}

.rule-key-box {
  display: flex;
  align-items: center;
  gap: 10px;
  box-sizing: border-box;
  width: 100%;
  min-height: 38px;
  padding: 8px 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: #fff;
  color: #1f2937;
  font-size: 13px;
  cursor: pointer;
}

.rule-key-box input[type='checkbox'] {
  width: 16px;
  height: 16px;
  accent-color: #a32c2d;
}

.rule-desc-field textarea {
  min-height: 82px;
  line-height: 1.7;
}

.rule-cat-name {
  display: inline-flex;
  align-items: center;
  min-width: 0;
}

.rule-cat-arrow {
  display: inline-block;
  width: 14px;
  flex: none;
  color: #8a94a6;
  font-size: 10px;
}

.rule-tree-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.rule-tree-actions .rule-add-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
}

.rule-add-trigger {
  width: 100%;
  justify-content: center;
  white-space: nowrap;
}

.rule-add-caret {
  margin-left: 4px;
  font-size: 10px;
}

.rule-add-mask {
  position: fixed;
  inset: 0;
  z-index: 30;
  background: transparent;
}

.rule-add-menu {
  position: absolute;
  left: 0;
  right: 0;
  bottom: calc(100% + 6px);
  z-index: 31;
  padding: 4px;
  background: #fff;
  border: 1px solid #e5e9f0;
  border-radius: 8px;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14);
}

.rule-add-menu a {
  display: block;
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  white-space: nowrap;
}

.rule-add-menu a:hover {
  background: #f1f6fc;
  color: #155a9e;
}

.rule-cat-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #8a94a6;
}

.rule-tree-expand {
  margin-top: 8px;
  font-size: 12.5px;
  text-align: right;
}

.rule-tree-expand a {
  cursor: pointer;
}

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

.rule-cat-tools {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.rule-cat-del {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 4px;
  font-size: 16px;
  font-weight: 600;
  line-height: 1;
  color: #d92d20;
  text-decoration: none;
  cursor: pointer;
  user-select: none;
  opacity: 0;
  visibility: hidden;
  transition: opacity 0.15s ease, background-color 0.15s ease, color 0.15s ease;
}

.rule-cat-node:hover .rule-cat-del,
.rule-cat-node:focus-within .rule-cat-del,
.rule-cat-del:focus-visible {
  opacity: 1;
  visibility: visible;
}

.rule-cat-del:hover {
  color: #b42318;
  background: rgba(217, 45, 32, 0.1);
}

.rule-cat-del.is-blocked {
  color: #d92d20;
}

.rule-cat-del.is-blocked:hover {
  color: #b42318;
}

@media (hover: none) {
  .rule-cat-del {
    opacity: 1;
    visibility: visible;
  }
}

@media (max-width: 900px) {
  .tree-resizer {
    display: none;
  }
}
</style>

<style>
body.rule-tree-resizing,
body.rule-tree-resizing * {
  cursor: col-resize !important;
  user-select: none !important;
}
</style>
