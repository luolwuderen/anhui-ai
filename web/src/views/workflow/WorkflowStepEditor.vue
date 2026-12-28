<template>
  <div class="step-studio">
    <div class="se-toolbar">
      <div class="se-toolbar-info">
        <div class="se-title-row">
          <span class="se-title-icon">☰</span>
          <div>
            <div class="se-title">有序步骤编排</div>
            <div class="se-sub">步骤按顺序执行，前序输出自动合并为后续入参；画布坐标只影响展示，不影响执行顺序。</div>
          </div>
        </div>
        <span class="se-mode" :class="mode === 'STEP' ? 'on' : 'graph'">
          {{ mode === 'STEP' ? '步骤模式（执行依据为步骤）' : '图形模式（执行依据为画布）' }}
        </span>
      </div>
      <div class="se-actions">
        <button class="btn ghost small" :disabled="readonly || loading" @click="reload">
          <span class="btn-ic">↻</span>刷新
        </button>
        <button class="btn ghost small convert-btn" :disabled="readonly || loading" @click="convertFromGraph">
          <span class="btn-ic">⌘</span>从图形生成
        </button>
        <button
          class="btn primary small save-btn"
          :disabled="readonly || loading || !steps.length"
          @click="save"
        >
          保存步骤
        </button>
        <button v-if="mode === 'STEP'" class="btn ghost small" :disabled="readonly" @click="backToDag">
          切回图形模式
        </button>
      </div>
    </div>

    <div class="se-alert-stack">
      <div v-if="readonly" class="se-alert info">
        <span class="alert-ic">🔒</span>
        <div>流程已启用，步骤编排为只读；如需调整请先停用。</div>
      </div>
      <div v-if="errors.length" class="se-alert error">
        <span class="alert-ic">!</span>
        <div class="alert-body">
          <div class="se-alert-title">校验未通过（{{ errors.length }}）</div>
          <div v-for="(item, index) in errors" :key="'e-' + index">· {{ item }}</div>
        </div>
      </div>
      <div v-if="warnings.length" class="se-alert warn">
        <span class="alert-ic">i</span>
        <div class="alert-body">
          <div class="se-alert-title">转换与校验提示（{{ warnings.length }}）</div>
          <div v-for="(item, index) in warnings" :key="'w-' + index">· {{ item }}</div>
        </div>
      </div>
    </div>

    <div class="se-layout">
      <section class="flow-panel">
        <header class="panel-hd">
          <div class="panel-title">
            <b>执行顺序</b>
            <span class="count-pill">{{ steps.length }} 步</span>
          </div>
          <button type="button" class="btn primary small" :disabled="readonly" @click="openPicker">
            ＋ 添加步骤
          </button>
        </header>

        <div class="flow-canvas">
          <div v-if="steps.length" class="step-flow">
            <div
              v-for="(step, index) in steps"
              :key="step.nodeCode + '-' + index"
              class="step-item"
              :class="{ dragging: dragIndex === index }"
              @dragover.prevent
              @drop="onDrop(index)"
            >
              <div class="step-rail">
                <span class="rail-index">{{ index + 1 }}</span>
                <span v-if="index < steps.length - 1" class="rail-line"></span>
              </div>

              <article
                class="step-card"
                :class="{ active: activeIndex === index, readonly }"
                @click="openConfig(index)"
              >
                <span
                  class="drag-handle"
                  :class="{ disabled: readonly }"
                  draggable="true"
                  title="拖拽调整顺序"
                  @dragstart="onDragStart(index, $event)"
                  @dragend="dragIndex = null"
                  @click.stop
                >⠿</span>

                <span class="step-icon" :style="{ background: colorOf(step.nodeCode) }">
                  {{ iconOf(step.nodeCode) }}
                </span>

                <div class="step-main">
                  <div class="step-title-line">
                    <b :title="step.nodeName || specOf(step.nodeCode)?.name || step.nodeCode">
                      {{ step.nodeName || specOf(step.nodeCode)?.name || step.nodeCode }}
                    </b>
                    <code>{{ step.nodeCode }}</code>
                  </div>
                  <div class="step-meta-line">
                    <span class="meta-chip condition" :class="{ off: !step.enabledWhen }">
                      <i>IF</i>{{ conditionSummary(step.enabledWhen) }}
                    </span>
                    <span class="meta-chip policy" :class="policyTone(step)">
                      {{ effectivePolicyLabel(step) }}
                    </span>
                    <span class="meta-chip config" :class="{ set: hasConfig(step) }">
                      {{ configSummary(step) }}
                    </span>
                  </div>
                </div>

                <div class="step-ops" @click.stop>
                  <button
                    type="button"
                    class="icon-btn"
                    title="上移"
                    :disabled="readonly || index === 0"
                    @click="move(index, -1)"
                  >↑</button>
                  <button
                    type="button"
                    class="icon-btn"
                    title="下移"
                    :disabled="readonly || index === steps.length - 1"
                    @click="move(index, 1)"
                  >↓</button>
                  <button type="button" class="text-btn" @click="openConfig(index)">
                    {{ hasConfig(step) ? '编辑' : '配置' }}
                  </button>
                  <button
                    type="button"
                    class="text-btn danger"
                    :disabled="readonly"
                    @click="removeStep(index)"
                  >移除</button>
                </div>
              </article>
            </div>
          </div>

          <button
            v-if="!readonly"
            type="button"
            class="add-step-card"
            :disabled="!addableSpecs.length"
            @click="openPicker"
          >
            <span class="add-plus">＋</span>
            <span>
              <b>{{ addableSpecs.length ? '添加执行节点' : '节点均已添加' }}</b>
              <small>同一节点在一个流程中只能配置一次</small>
            </span>
          </button>

          <div v-if="!steps.length" class="flow-empty">
            <div class="empty-art">☰</div>
            <b>还没有执行步骤</b>
            <p>点击「从图形生成」按当前画布生成草案，或添加节点逐个配置。控制节点（条件 / 并行 / 子流程）仅支持图形编排。</p>
            <div class="empty-actions">
              <button type="button" class="btn ghost small" :disabled="readonly" @click="convertFromGraph">
                从图形生成
              </button>
              <button type="button" class="btn primary small" :disabled="readonly" @click="openPicker">
                ＋ 添加节点
              </button>
            </div>
          </div>
        </div>
      </section>

      <aside class="side-panel">
        <section class="version-card">
          <header class="side-hd">
            <div>
              <b>发布版本</b>
              <span>{{ versions.length }} 个快照</span>
            </div>
            <button type="button" class="icon-btn" title="刷新版本" :disabled="loading" @click="loadVersions">↻</button>
          </header>
          <p class="side-desc">发布与回滚都会生成新的版本快照，版本号单调递增，可随时回滚历史版本。</p>

          <div class="version-list">
            <div v-for="version in versions" :key="version.id" class="version-item" :class="{ current: version.current }">
              <div class="version-dot"></div>
              <div class="version-main">
                <div class="version-title">
                  <b>v{{ version.versionNo }}</b>
                  <span v-if="version.current" class="current-badge">当前</span>
                </div>
                <div class="version-remark" :title="version.remark || ''">{{ version.remark || '—' }}</div>
                <div class="version-meta">
                  <span>{{ version.operator || '—' }}</span>
                  <i>·</i>
                  <span>{{ version.createTime || '—' }}</span>
                </div>
              </div>
              <a v-if="!version.current && !readonly" class="rollback-link" @click="rollback(version)">回滚</a>
            </div>
            <div v-if="!versions.length" class="version-empty">还没有发布版本，发布后会自动生成快照。</div>
          </div>
        </section>

        <section class="tip-card">
          <b>执行说明</b>
          <ul>
            <li>启用条件为空时，该步骤始终执行。</li>
            <li>失败策略选择“节点默认”时，使用节点目录中的默认策略。</li>
            <li>参数配置保存前会校验 JSON 对象，保存步骤后才写入编排版本。</li>
          </ul>
        </section>
      </aside>
    </div>

    <!-- 节点选择器 -->
    <div v-if="pickerOpen" class="se-overlay" @click.self="pickerOpen = false">
      <div class="node-picker">
        <header class="picker-hd">
          <b>添加执行节点</b>
          <button type="button" class="picker-close" @click="pickerOpen = false">✕</button>
        </header>
        <div class="picker-search">
          <span>⌕</span>
          <input v-model="pickerQuery" placeholder="搜索节点名称、编码或能力" />
        </div>
        <div class="picker-list">
          <button
            v-for="spec in filteredCatalog"
            :key="spec.code"
            type="button"
            class="picker-item"
            :disabled="!addableCodes.has(spec.code)"
            @click="pickNode(spec.code)"
          >
            <span class="picker-icon" :style="{ background: colorOf(spec.code) }">{{ iconOf(spec.code) }}</span>
            <span class="picker-text">
              <b>{{ spec.name }} <code>{{ spec.code }}</code></b>
              <small>{{ spec.description || '平台内置处理节点' }}</small>
              <span v-if="spec.consumes.length" class="picker-deps">依赖：{{ spec.consumes.join('、') }}</span>
            </span>
            <span v-if="!addableCodes.has(spec.code)" class="added-tag">已添加</span>
          </button>
          <div v-if="!filteredCatalog.length" class="picker-empty">未找到匹配节点</div>
        </div>
      </div>
    </div>

    <!-- 节点配置抽屉 -->
    <div v-if="activeStep" class="drawer-mask" @click.self="closeConfig">
      <aside class="step-drawer">
        <header class="drawer-hd">
          <span class="drawer-icon" :style="{ background: colorOf(activeStep.nodeCode) }">
            {{ iconOf(activeStep.nodeCode) }}
          </span>
          <div class="drawer-heading">
            <input
              :value="activeStep.nodeName || ''"
              :disabled="readonly"
              class="drawer-name-input"
              aria-label="步骤名称"
              @change="updateStepName"
            />
            <div class="drawer-sub">
              <code>{{ activeStep.nodeCode }}</code>
              <span>第 {{ (activeIndex ?? 0) + 1 }} 步</span>
            </div>
          </div>
          <button type="button" class="drawer-close" @click="closeConfig">✕</button>
        </header>

        <div class="drawer-body">
          <section class="d-card">
            <div class="card-hd"><b>基础信息</b><span>选择节点类型并维护步骤名称</span></div>
            <div class="field">
              <label>节点类型</label>
              <select v-model="activeStep.nodeCode" :disabled="readonly" @change="onTypeChange">
                <option v-for="spec in catalog" :key="spec.code" :value="spec.code">
                  {{ spec.name }}（{{ spec.code }}）
                </option>
              </select>
            </div>
            <div class="field">
              <label>步骤名称</label>
              <input
                :value="activeStep.nodeName || ''"
                :disabled="readonly"
                placeholder="展示在步骤流和执行轨迹中"
                @input="onNameInput"
                @change="onNameChange"
              />
            </div>
            <div v-if="activeSpec?.consumes.length || activeSpec?.produces.length" class="io-row">
              <div v-if="activeSpec?.consumes.length">
                <span>输入</span>
                <em v-for="item in activeSpec.consumes" :key="'in-' + item">{{ item }}</em>
              </div>
              <div v-if="activeSpec?.produces.length">
                <span>输出</span>
                <em v-for="item in activeSpec.produces" :key="'out-' + item">{{ item }}</em>
              </div>
            </div>
          </section>

          <section class="d-card">
            <div class="card-hd"><b>启用条件</b><span>留空表示始终执行；可使用后端条件函数表达式</span></div>
            <textarea
              :value="activeStep.enabledWhen || ''"
              rows="3"
              :disabled="readonly"
              :placeholder="conditionPlaceholder(activeStep.nodeCode)"
              @input="onConditionInput"
            ></textarea>
            <div v-if="conditionExamples.length" class="example-list">
              <span>示例：</span>
              <button
                v-for="example in conditionExamples"
                :key="example"
                type="button"
                :disabled="readonly"
                @click="setCondition(example)"
              >{{ example }}</button>
            </div>
          </section>

          <section class="d-card">
            <div class="card-hd"><b>失败策略</b><span>决定该步骤异常后如何继续</span></div>
            <div class="policy-list">
              <label
                class="policy-option"
                :class="{ active: !activeStep.policy, disabled: readonly }"
              >
                <input type="radio" :checked="!activeStep.policy" :disabled="readonly" @change="setPolicy('')" />
                <span>
                  <b>节点默认（{{ defaultPolicy(activeStep.nodeCode) }}）</b>
                  <small>使用节点目录中配置的默认失败策略</small>
                </span>
              </label>
              <label
                v-for="policy in policyOptions"
                :key="policy"
                class="policy-option"
                :class="{ active: activeStep.policy === policy, disabled: readonly }"
              >
                <input
                  type="radio"
                  :checked="activeStep.policy === policy"
                  :disabled="readonly"
                  @change="setPolicy(policy)"
                />
                <span>
                  <b>{{ policyLabel(policy) }}</b>
                  <small>{{ policyDesc(policy) }}</small>
                </span>
              </label>
            </div>
          </section>

          <section v-if="configFields.length" class="d-card">
            <div class="card-hd"><b>常用参数</b><span>按当前节点类型展示，修改会同步到高级 JSON</span></div>
            <template v-for="field in configFields" :key="field.key">
              <div class="field">
                <label>{{ field.label }}</label>
                <label v-if="field.type === 'boolean'" class="check-row">
                  <input
                    type="checkbox"
                    :checked="Boolean(configValue(field.key))"
                    :disabled="readonly"
                    @change="setConfigValue(field.key, ($event.target as HTMLInputElement).checked)"
                  />
                  <span>{{ field.help || '启用该选项' }}</span>
                </label>
                <textarea
                  v-else-if="field.type === 'textarea'"
                  :rows="field.rows || 3"
                  :value="stringConfigValue(field.key)"
                  :disabled="readonly"
                  :placeholder="field.placeholder"
                  @change="setConfigValue(field.key, ($event.target as HTMLTextAreaElement).value)"
                ></textarea>
                <select
                  v-else-if="field.type === 'select'"
                  :value="stringConfigValue(field.key)"
                  :disabled="readonly"
                  @change="setConfigValue(field.key, ($event.target as HTMLSelectElement).value)"
                >
                  <option v-for="option in field.options || []" :key="option.value" :value="option.value">
                    {{ option.label }}
                  </option>
                </select>
                <input
                  v-else-if="field.type === 'number'"
                  type="number"
                  :value="numberConfigValue(field.key)"
                  :disabled="readonly"
                  :placeholder="field.placeholder"
                  @change="setConfigValue(field.key, ($event.target as HTMLInputElement).value === '' ? undefined : Number(($event.target as HTMLInputElement).value))"
                />
                <input
                  v-else
                  type="text"
                  :value="stringConfigValue(field.key)"
                  :disabled="readonly"
                  :placeholder="field.placeholder"
                  @change="setConfigValue(field.key, ($event.target as HTMLInputElement).value)"
                />
                <small v-if="field.help && field.type !== 'boolean'" class="field-help">{{ field.help }}</small>
              </div>
            </template>

            <div class="common-grid">
              <div class="field">
                <label>超时秒数</label>
                <input
                  type="number"
                  min="1"
                  :value="numberConfigValue('timeoutSeconds')"
                  :disabled="readonly"
                  placeholder="120"
                  @change="setConfigValue('timeoutSeconds', ($event.target as HTMLInputElement).value === '' ? undefined : Number(($event.target as HTMLInputElement).value))"
                />
              </div>
              <div class="field">
                <label>重试次数</label>
                <input
                  type="number"
                  min="0"
                  max="10"
                  :value="numberConfigValue('maxRetries')"
                  :disabled="readonly"
                  placeholder="0-10"
                  @change="setConfigValue('maxRetries', ($event.target as HTMLInputElement).value === '' ? undefined : Number(($event.target as HTMLInputElement).value))"
                />
              </div>
            </div>
          </section>

          <section class="d-card json-card">
            <div class="card-hd">
              <b>高级 JSON 参数</b>
              <span>真实执行参数，必须是 JSON 对象；结构化字段与 JSON 双向同步。</span>
            </div>
            <textarea
              v-model="configText"
              class="json-editor"
              rows="12"
              spellcheck="false"
              :disabled="readonly"
              @input="configDirty = true"
            ></textarea>
            <div v-if="configError" class="json-error">{{ configError }}</div>
            <div class="json-actions">
              <button type="button" class="btn ghost tiny" :disabled="readonly" @click="formatConfig">格式化</button>
              <button type="button" class="btn ghost tiny" :disabled="readonly" @click="resetConfigText">重置</button>
              <span class="json-state" :class="{ dirty: configDirty, invalid: !!configError }">
                {{ configError ? 'JSON 校验失败' : configDirty ? 'JSON 已编辑，待应用' : '已与节点参数同步' }}
              </span>
            </div>
          </section>
        </div>

        <footer class="drawer-ft">
          <span class="ft-hint">{{ readonly ? '只读模式：停用流程后可编辑' : '参数应用后，记得点击页面上方“保存步骤”' }}</span>
          <button type="button" class="btn ghost small" @click="closeConfig">关闭</button>
          <button type="button" class="btn primary small" :disabled="readonly" @click="applyConfig(true)">
            应用并关闭
          </button>
        </footer>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  convertWorkflowSteps,
  fetchWorkflowNodes,
  fetchWorkflowSteps,
  fetchWorkflowVersions,
  rollbackWorkflow,
  saveWorkflowSteps,
  switchWorkflowMode,
  type WorkflowNodeSpec,
  type WorkflowStep,
  type WorkflowVersion
} from '@/api/workflow'
import { toast } from '@/utils/feedback'
import { NODE_ICONS } from './workflowCanvas'

const props = defineProps<{
  workflowId: number
  readonly?: boolean
}>()

const emit = defineEmits<{
  (event: 'changed'): void
}>()

const POLICY_LABELS: Record<string, string> = {
  FAIL_FAST: '失败即终止',
  SKIP: '失败跳过',
  RETRY: '重试后跳过'
}

const POLICY_DESCS: Record<string, string> = {
  FAIL_FAST: '该步骤失败后立即中断整个流程',
  SKIP: '记录失败信息并继续执行后续步骤',
  RETRY: '按超时与重试次数重试，仍失败则跳过'
}

const TYPE_COLORS: Record<string, string> = {
  input: '#0e7c86',
  file: '#0e7c86',
  fmt: '#0e7c86',
  ocr: '#0e7c86',
  parse: '#0e7c86',
  kb: '#6d4fc2',
  rag: '#6d4fc2',
  ragq: '#6d4fc2',
  extract: '#6d4fc2',
  expert: '#6d4fc2',
  rule: '#185fa5',
  ai: '#185fa5',
  cond: '#b54708',
  fork: '#b54708',
  agg: '#b54708',
  subflow: '#0f766e',
  dify: '#0f766e',
  http: '#2563eb',
  template: '#0284c7',
  aggregator: '#7c3aed',
  assigner: '#b45309',
  listop: '#0f766e',
  output: '#15805a'
}

interface ConfigField {
  key: string
  label: string
  type: 'text' | 'number' | 'boolean' | 'textarea' | 'select'
  placeholder?: string
  help?: string
  rows?: number
  options?: Array<{ value: string; label: string }>
}

const CONFIG_SCHEMA: Record<string, ConfigField[]> = {
  rule: [
    { key: 'ruleSet', label: '绑定规则集', type: 'text', placeholder: '如 R-2026-012', help: '填写规则集编码' },
    { key: 'veto', label: '一票否决', type: 'boolean', help: '命中规则后直接判定为高风险/不通过' }
  ],
  ai: [
    { key: 'systemPrompt', label: '系统提示词', type: 'textarea', rows: 3, placeholder: '留空使用平台默认财政审核专家提示词' },
    { key: 'model', label: '调用模型（记录用，实际按场景路由）', type: 'text', placeholder: '留空按场景路由' },
    { key: 'prompt', label: '提示词模板', type: 'textarea', placeholder: '支持 {rule_name}、材料片段等变量' },
    { key: 'knowledgeBase', label: '知识库', type: 'text', placeholder: '知识库名称或编码' }
  ],
  http: [
    {
      key: 'method', label: '请求方法', type: 'select',
      options: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'].map((value) => ({ value, label: value }))
    },
    { key: 'url', label: '请求地址', type: 'text', placeholder: 'https://api.example.com/v1/items，支持 {{key}}' },
    { key: 'headers', label: '请求头 JSON', type: 'textarea', rows: 3, placeholder: '{"Authorization":"Bearer {{token}}"}' },
    {
      key: 'bodyType', label: '请求体类型', type: 'select',
      options: [
        { value: 'none', label: '无请求体' },
        { value: 'json', label: 'JSON' },
        { value: 'text', label: '文本' }
      ]
    },
    { key: 'body', label: '请求体', type: 'textarea', rows: 5, placeholder: 'JSON 或支持 {{key}} 的文本' }
  ],
  template: [
    { key: 'template', label: '模板内容', type: 'textarea', rows: 8, placeholder: '项目 {{projectName}} 的结论：{{content}}' }
  ],
  aggregator: [
    { key: 'sources', label: '候选来源变量', type: 'text', placeholder: '多个键用逗号分隔，如 ruleConclusion,aiConclusion' },
    { key: 'targetKey', label: '输出变量名', type: 'text', placeholder: 'aggregatedValue' },
    { key: 'defaultValue', label: '全部为空时默认值', type: 'text' }
  ],
  assigner: [
    {
      key: 'bindings', label: '赋值项 JSON 数组', type: 'textarea', rows: 7,
      placeholder: '[{"target":"summary","source":"aiContent","defaultValue":"无结论"}]',
      help: '也可在高级 JSON 中以数组维护；保存后由后端按数组或 JSON 字符串解析。'
    }
  ],
  listop: [
    { key: 'sourceKey', label: '数组来源字段', type: 'text', placeholder: 'items' },
    {
      key: 'operation', label: '操作', type: 'select',
      options: [
        { value: 'count', label: '计数' },
        { value: 'first', label: '取首项' },
        { value: 'last', label: '取末项' },
        { value: 'join', label: '拼接文本' },
        { value: 'slice', label: '截取前 N 项' }
      ]
    },
    { key: 'separator', label: '拼接分隔符', type: 'text', placeholder: ',' },
    { key: 'limit', label: '截取数量', type: 'number', placeholder: '10' }
  ],
  rag: [{ key: 'topK', label: '召回条数', type: 'number', placeholder: '默认由服务端配置' }],
  ragq: [{ key: 'topK', label: '召回条数', type: 'number', placeholder: '默认由服务端配置' }],
  expert: [{ key: 'topK', label: '专家召回条数', type: 'number', placeholder: '默认由服务端配置' }],
  extract: [
    { key: 'indicatorScope', label: '指标范围', type: 'text', placeholder: '留空表示全量指标，或填写分类编码' }
  ],
  output: [
    { key: 'outputConclusion', label: '结构化结论', type: 'boolean', help: '回传中间库结构化审核结论' },
    { key: 'outputReport', label: '审核报告', type: 'boolean', help: '生成审核报告文件' }
  ],
  dify: [
    { key: 'inputs', label: '输入模板（JSON 字符串）', type: 'textarea', placeholder: '{"projectId":"{{projectId}}"}' }
  ]
}

const loading = ref(false)
const mode = ref('DAG')
const steps = ref<WorkflowStep[]>([])
const catalog = ref<WorkflowNodeSpec[]>([])
const errors = ref<string[]>([])
const warnings = ref<string[]>([])
const versions = ref<WorkflowVersion[]>([])
const activeIndex = ref<number | null>(null)
const configText = ref('{}')
const configError = ref('')
const configDirty = ref(false)
const pickerOpen = ref(false)
const pickerQuery = ref('')
const dragIndex = ref<number | null>(null)
const policyOptions = ['FAIL_FAST', 'SKIP', 'RETRY']

const activeStep = computed(() =>
  activeIndex.value === null ? null : steps.value[activeIndex.value] || null
)
const activeSpec = computed(() => (activeStep.value ? specOf(activeStep.value.nodeCode) : undefined))
const configFields = computed(() =>
  activeStep.value ? CONFIG_SCHEMA[activeStep.value.nodeCode] || [] : []
)
const conditionExamples = computed(() => activeSpec.value?.conditionExamples || [])

const addableCodes = computed(() => new Set(addableSpecs.value.map((spec) => spec.code)))
const addableSpecs = computed(() => {
  const used = new Set(steps.value.map((step) => step.nodeCode))
  return catalog.value.filter((spec) => !used.has(spec.code))
})
const filteredCatalog = computed(() => {
  const keyword = pickerQuery.value.trim().toLowerCase()
  if (!keyword) return catalog.value
  return catalog.value.filter(
    (spec) =>
      spec.name.toLowerCase().includes(keyword) ||
      spec.code.toLowerCase().includes(keyword) ||
      (spec.description || '').toLowerCase().includes(keyword)
  )
})

function policyLabel(policy: string) {
  return POLICY_LABELS[policy] || policy
}

function policyDesc(policy: string) {
  return POLICY_DESCS[policy] || ''
}

function specOf(code: string) {
  return catalog.value.find((item) => item.code === code)
}

function iconOf(code: string) {
  return NODE_ICONS[code] || '◫'
}

function colorOf(code: string) {
  return TYPE_COLORS[code] || '#475467'
}

function defaultPolicy(code: string) {
  return policyLabel(specOf(code)?.defaultPolicy || 'FAIL_FAST')
}

function effectivePolicy(step: WorkflowStep) {
  return step.policy || specOf(step.nodeCode)?.defaultPolicy || 'FAIL_FAST'
}

function effectivePolicyLabel(step: WorkflowStep) {
  const label = policyLabel(effectivePolicy(step))
  return step.policy ? label : `默认 · ${label}`
}

function policyTone(step: WorkflowStep) {
  const policy = effectivePolicy(step)
  return {
    fail: policy === 'FAIL_FAST',
    skip: policy === 'SKIP',
    retry: policy === 'RETRY',
    override: !!step.policy
  }
}

function conditionPlaceholder(code: string) {
  const needs = specOf(code)?.consumes || []
  return needs.length ? `如 hasKey('${needs[0]}')` : "留空表示始终执行，如 hasKey('files')"
}

function conditionSummary(condition?: string | null) {
  const value = (condition || '').trim()
  if (!value) return '始终执行'
  return value.length > 24 ? `${value.slice(0, 24)}…` : value
}

function hasConfig(step: WorkflowStep) {
  return !!step.config && Object.keys(step.config).length > 0
}

function configSummary(step: WorkflowStep) {
  const config = step.config || {}
  const keys = Object.keys(config)
  if (!keys.length) return '未配置参数'

  if (step.nodeCode === 'http') {
    const method = String(config.method || 'GET').toUpperCase()
    const url = config.url ? String(config.url) : '未配置 URL'
    const summary = `${method} ${url}`
    return summary.length > 26 ? `${summary.slice(0, 26)}…` : summary
  }
  if (step.nodeCode === 'template' && config.template) return '已配置模板'
  if (step.nodeCode === 'aggregator' && config.sources) {
    return `聚合 ${String(config.sources).split(/[,，;；\s]+/).filter(Boolean).length} 个来源`
  }
  if (step.nodeCode === 'assigner') {
    const count = Array.isArray(config.bindings)
      ? config.bindings.length
      : (typeof config.bindings === 'string' && config.bindings.trim() ? 'JSON' : 0)
    return count ? `${count} 个赋值项` : `${keys.length} 项参数`
  }
  if (step.nodeCode === 'listop' && config.operation) {
    const labels: Record<string, string> = {
      first: '取首项', last: '取末项', count: '计数', join: '拼接', slice: '截取'
    }
    return labels[String(config.operation)] || String(config.operation)
  }

  const preferred = ['ruleSet', 'model', 'knowledgeBase', 'indicatorScope', 'topK', 'workflowId']
  for (const key of preferred) {
    const value = config[key]
    if (value !== undefined && value !== null && value !== '') {
      const raw = typeof value === 'object' ? JSON.stringify(value) : String(value)
      const text = key === 'topK' ? `召回 Top ${raw}` : raw
      return text.length > 22 ? `${text.slice(0, 22)}…` : text
    }
  }
  return `${keys.length} 项参数`
}

async function loadCatalog() {
  if (catalog.value.length) return
  try {
    catalog.value = await fetchWorkflowNodes()
  } catch {
    catalog.value = []
  }
}

function closeDrawerState() {
  activeIndex.value = null
  configError.value = ''
  configDirty.value = false
  configText.value = '{}'
}

async function loadSteps() {
  if (!props.workflowId) return
  loading.value = true
  closeDrawerState()
  try {
    const detail = await fetchWorkflowSteps(props.workflowId)
    mode.value = detail.pipelineMode || 'DAG'
    steps.value = detail.steps || []
    errors.value = detail.validation?.errors || []
    warnings.value = detail.validation?.warnings || []
  } catch {
    steps.value = []
  } finally {
    loading.value = false
  }
}

async function loadVersions() {
  if (!props.workflowId) return
  try {
    versions.value = await fetchWorkflowVersions(props.workflowId)
  } catch {
    versions.value = []
  }
}

async function reload() {
  await Promise.all([loadCatalog(), loadSteps()])
  await loadVersions()
}

async function convertFromGraph() {
  if (!props.workflowId || props.readonly) return
  loading.value = true
  closeDrawerState()
  try {
    const detail = await convertWorkflowSteps(props.workflowId)
    steps.value = detail.steps || []
    errors.value = detail.validation?.errors || []
    warnings.value = detail.conversionWarnings || []
    if (!warnings.value.length) {
      warnings.value = detail.validation?.warnings || []
    }
    toast(`已生成 ${steps.value.length} 个步骤草案，确认后点击「保存步骤」生效`, 'ok')
  } catch (error: any) {
    toast(error?.response?.data?.message || '生成步骤草案失败', 'err')
  } finally {
    loading.value = false
  }
}

function parseConfigIntoStep(): boolean {
  const step = activeStep.value
  if (!step) return true
  const raw = configText.value.trim()
  if (!raw) {
    step.config = {}
    configError.value = ''
    configDirty.value = false
    return true
  }
  try {
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      configError.value = '配置必须是 JSON 对象，例如 {"ruleSet": "专项债初审"}'
      return false
    }
    step.config = parsed
    configText.value = JSON.stringify(parsed, null, 2)
    configError.value = ''
    configDirty.value = false
    return true
  } catch {
    configError.value = 'JSON 解析失败，请检查引号与逗号'
    return false
  }
}

async function save() {
  if (!props.workflowId || props.readonly) return
  if (activeStep.value && configDirty.value && !parseConfigIntoStep()) {
    toast('当前节点 JSON 配置不合法，请先修正或重置', 'err')
    return
  }
  loading.value = true
  try {
    const detail = await saveWorkflowSteps(
      props.workflowId,
      steps.value.map((step) => ({
        nodeCode: step.nodeCode,
        nodeName: step.nodeName,
        enabledWhen: step.enabledWhen,
        policy: step.policy || null,
        config: step.config || {},
        layoutX: step.layoutX,
        layoutY: step.layoutY
      }))
    )
    mode.value = detail.pipelineMode || 'STEP'
    errors.value = detail.validation?.errors || []
    warnings.value = detail.validation?.warnings || []
    toast('步骤已保存，编排模式切换为步骤模式', 'ok')
    await loadVersions()
    emit('changed')
  } catch (error: any) {
    toast(error?.response?.data?.message || '保存步骤失败', 'err')
  } finally {
    loading.value = false
  }
}

async function backToDag() {
  if (!props.workflowId || props.readonly) return
  try {
    await switchWorkflowMode(props.workflowId, 'DAG')
    mode.value = 'DAG'
    toast('已切回图形模式，执行以画布定义为准（步骤配置保留）', 'ok')
    emit('changed')
  } catch (error: any) {
    toast(error?.response?.data?.message || '切换编排模式失败', 'err')
  }
}

function reorder(from: number, to: number) {
  if (to < 0 || to >= steps.value.length || from === to) return
  const next = [...steps.value]
  const [row] = next.splice(from, 1)
  next.splice(to, 0, row)
  steps.value = next
  if (activeIndex.value === from) {
    activeIndex.value = to
  } else if (activeIndex.value === to) {
    activeIndex.value = from
  }
}

function move(index: number, delta: number) {
  reorder(index, index + delta)
}

function onDragStart(index: number, event: DragEvent) {
  if (props.readonly) return
  dragIndex.value = index
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', String(index))
  }
}

function onDrop(index: number) {
  if (dragIndex.value === null) return
  reorder(dragIndex.value, index)
  dragIndex.value = null
}

function onTypeChange() {
  const step = activeStep.value
  if (!step) return
  onCodeChange(step)
  syncConfigText()
}

function onCodeChange(step: WorkflowStep) {
  const spec = specOf(step.nodeCode)
  if (spec && !step.nodeName) {
    step.nodeName = spec.name
  }
}

function openPicker() {
  if (props.readonly) return
  pickerQuery.value = ''
  pickerOpen.value = true
}

function pickNode(code: string) {
  addStep(code)
  pickerOpen.value = false
}

function addStep(code?: string) {
  const nodeCode = code || ''
  const spec = specOf(nodeCode)
  if (!spec || props.readonly) return
  const index = steps.value.length
  steps.value = [
    ...steps.value,
    { nodeCode: spec.code, nodeName: spec.name, enabledWhen: null, policy: null, config: {} }
  ]
  activeIndex.value = index
  resetConfigText()
}

function removeStep(index: number) {
  steps.value = steps.value.filter((_, current) => current !== index)
  if (activeIndex.value === index) {
    closeDrawerState()
  } else if (activeIndex.value !== null && activeIndex.value > index) {
    activeIndex.value -= 1
  }
}

function openConfig(index: number) {
  activeIndex.value = index
  configError.value = ''
  configDirty.value = false
  resetConfigText()
}

function closeConfig() {
  closeDrawerState()
}

function updateStepName(event: Event) {
  if (!activeStep.value || props.readonly) return
  activeStep.value.nodeName = (event.target as HTMLInputElement).value.trim()
}

function onNameInput(event: Event) {
  if (!activeStep.value || props.readonly) return
  activeStep.value.nodeName = (event.target as HTMLInputElement).value
}

function onNameChange(event: Event) {
  if (!activeStep.value || props.readonly) return
  const value = (event.target as HTMLInputElement).value.trim()
  activeStep.value.nodeName = value || specOf(activeStep.value.nodeCode)?.name || activeStep.value.nodeCode
}

function onConditionInput(event: Event) {
  if (!activeStep.value || props.readonly) return
  activeStep.value.enabledWhen = (event.target as HTMLTextAreaElement).value
}

function setCondition(example: string) {
  if (!activeStep.value || props.readonly) return
  activeStep.value.enabledWhen = example
}

function setPolicy(policy: string) {
  if (!activeStep.value || props.readonly) return
  activeStep.value.policy = policy || null
}

function configValue(key: string) {
  return activeStep.value?.config?.[key]
}

function stringConfigValue(key: string): string {
  const value = configValue(key)
  if (value === undefined || value === null) return ''
  return typeof value === 'object' ? JSON.stringify(value, null, 2) : String(value)
}

function numberConfigValue(key: string): number | string {
  const value = configValue(key)
  if (value === undefined || value === null || value === '') return ''
  const numberValue = Number(value)
  return Number.isNaN(numberValue) ? '' : numberValue
}

function syncConfigText() {
  if (!activeStep.value) return
  configText.value = JSON.stringify(activeStep.value.config || {}, null, 2)
  configError.value = ''
  configDirty.value = false
}

function setConfigValue(key: string, value: unknown) {
  const step = activeStep.value
  if (!step || props.readonly) return
  const config = { ...(step.config || {}) }
  if (value === undefined || value === null || value === '') {
    delete config[key]
  } else {
    config[key] = value
  }
  step.config = config
  syncConfigText()
}

function resetConfigText() {
  configText.value = JSON.stringify(activeStep.value?.config || {}, null, 2)
  configError.value = ''
  configDirty.value = false
}

function formatConfig() {
  if (!parseConfigIntoStep()) {
    toast('JSON 不合法，无法格式化', 'err')
  }
}

function applyConfig(closeAfter = false) {
  if (!parseConfigIntoStep()) {
    toast('请先修正 JSON 格式', 'err')
    return
  }
  toast('节点参数已应用', 'ok')
  if (closeAfter) closeConfig()
}

async function rollback(version: WorkflowVersion) {
  if (!props.workflowId || props.readonly) return
  if (!window.confirm(`确认回滚到 v${version.versionNo}？回滚会以新版本号重新发布。`)) return
  try {
    await rollbackWorkflow(props.workflowId, version.versionNo)
    toast(`已回滚到 v${version.versionNo} 并以新版本号重新发布`, 'ok')
    await reload()
    emit('changed')
  } catch (error: any) {
    toast(error?.response?.data?.message || '回滚失败', 'err')
  }
}

onMounted(reload)
watch(
  () => props.workflowId,
  () => reload()
)
watch(
  () => props.readonly,
  () => {
    if (props.readonly && pickerOpen.value) pickerOpen.value = false
  }
)
</script>

<style scoped>
.step-studio {
  --line: #e6eaf0;
  --muted: #98a2b3;
  --text: #1f2937;
  --primary: #185fa5;
  padding: 18px;
  background: #f6f8fb;
}

.se-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 14px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.se-toolbar-info {
  display: flex;
  flex-direction: column;
  gap: 9px;
  min-width: 0;
}

.se-title-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.se-title-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #eef4fa;
  color: var(--primary);
  font-size: 15px;
}

.se-title {
  font-size: 15px;
  font-weight: 650;
  color: var(--text);
}

.se-sub {
  margin-top: 3px;
  font-size: 11.5px;
  line-height: 1.65;
  color: #667085;
  max-width: 720px;
}

.se-mode {
  align-self: flex-start;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11px;
  background: #f2f4f7;
  color: #667085;
  border: 1px solid #eaecf0;
}

.se-mode.on {
  background: #e9f7f1;
  color: #15805a;
  border-color: #cdeedd;
}

.se-mode.graph {
  background: #eef4fa;
  color: var(--primary);
  border-color: #d8e7f3;
}

.se-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.btn-ic {
  margin-right: 4px;
  font-size: 12px;
}

.save-btn {
  box-shadow: 0 6px 16px -8px rgba(24, 95, 165, 0.55);
}

button:disabled {
  cursor: not-allowed;
}

.btn.primary:disabled {
  background: #b9c9d8;
  border-color: #b9c9d8;
  color: #fff;
  box-shadow: none;
  opacity: 0.72;
}

.se-alert-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
}

.se-alert {
  display: flex;
  gap: 10px;
  padding: 10px 13px;
  border-radius: 11px;
  font-size: 12px;
  line-height: 1.7;
  border: 1px solid transparent;
}

.alert-ic {
  flex: none;
  width: 19px;
  height: 19px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  font-style: normal;
}

.alert-body {
  min-width: 0;
}

.se-alert.error {
  background: #fef3f2;
  color: #a52a1e;
  border-color: #f4d6d2;
}

.se-alert.error .alert-ic {
  background: #d92d20;
  color: #fff;
}

.se-alert.warn {
  background: #fffaeb;
  color: #93370d;
  border-color: #f5dfa6;
}

.se-alert.warn .alert-ic {
  background: #dc6803;
  color: #fff;
}

.se-alert.info {
  background: #eff8ff;
  color: #175cd3;
  border-color: #d1e9ff;
}

.se-alert.info .alert-ic {
  background: #175cd3;
  color: #fff;
}

.se-alert-title {
  font-weight: 650;
  margin-bottom: 2px;
}

.se-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 14px;
  margin-top: 14px;
  align-items: start;
}

.flow-panel,
.version-card,
.tip-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 14px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.035);
}

.panel-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 13px 16px;
  border-bottom: 1px solid #edf1f5;
}

.panel-title {
  display: flex;
  align-items: center;
  gap: 9px;
}

.panel-title b {
  font-size: 13.5px;
  color: var(--text);
}

.count-pill {
  padding: 1px 8px;
  border-radius: 999px;
  background: #f2f5f8;
  color: #667085;
  font-size: 10.5px;
}

.flow-canvas {
  min-height: 430px;
  padding: 20px 22px 24px;
  background-color: #fbfcfe;
  background-image: radial-gradient(#dce3ec 1px, transparent 1px);
  background-size: 20px 20px;
  border-radius: 0 0 14px 14px;
}

.step-flow {
  display: flex;
  flex-direction: column;
  max-width: 760px;
  margin: 0 auto;
}

.step-item {
  display: flex;
  gap: 12px;
  min-height: 102px;
}

.step-rail {
  width: 26px;
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: 15px;
}

.rail-index {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: #fff;
  border: 1px solid #cfdae6;
  color: #475467;
  font-size: 11px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(16, 24, 40, 0.06);
  z-index: 1;
}

.rail-line {
  width: 2px;
  flex: 1;
  min-height: 34px;
  margin-top: 4px;
  background: #d7e0ea;
}

.step-card {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 11px;
  margin-bottom: 12px;
  padding: 12px 13px;
  background: #fff;
  border: 1px solid #e1e7ef;
  border-radius: 13px;
  box-shadow: 0 2px 10px -8px rgba(16, 24, 40, 0.2);
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s;
}

.step-card:hover {
  border-color: #bfd0e1;
  box-shadow: 0 12px 28px -16px rgba(16, 24, 40, 0.28);
  transform: translateY(-1px);
}

.step-card.active {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.1);
}

.step-item.dragging .step-card {
  opacity: 0.5;
  border-style: dashed;
}

.drag-handle {
  color: #b6c1ce;
  cursor: grab;
  font-size: 15px;
  line-height: 1;
  user-select: none;
}

.drag-handle.disabled {
  cursor: not-allowed;
}

.step-icon {
  flex: none;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.step-main {
  flex: 1;
  min-width: 0;
}

.step-title-line {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.step-title-line b {
  font-size: 13px;
  color: #1f2937;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.step-title-line code {
  flex: none;
  padding: 1px 6px;
  border-radius: 5px;
  background: #f2f5f8;
  color: #7a8797;
  font-size: 10px;
}

.step-meta-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.meta-chip {
  max-width: 240px;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  height: 21px;
  border-radius: 6px;
  background: #f7f9fb;
  border: 1px solid #edf1f5;
  color: #667085;
  font-size: 10.5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.meta-chip i {
  font-style: normal;
  font-size: 9px;
  font-weight: 700;
  color: #98a2b3;
}

.meta-chip.condition:not(.off) {
  background: #fff8eb;
  border-color: #f1dfb2;
  color: #935806;
}

.meta-chip.policy.fail {
  background: #fef3f2;
  border-color: #f2d2ce;
  color: #a52a1e;
}

.meta-chip.policy.skip {
  background: #eff8ff;
  border-color: #d1e6f8;
  color: #175cd3;
}

.meta-chip.policy.retry {
  background: #f4f3ff;
  border-color: #e1ddfb;
  color: #5937b8;
}

.meta-chip.config.set {
  background: #ecfdf3;
  border-color: #c7f0da;
  color: #15734d;
}

.step-ops {
  flex: none;
  display: flex;
  align-items: center;
  gap: 4px;
}

.icon-btn {
  width: 26px;
  height: 26px;
  border: 1px solid #e1e7ef;
  background: #fff;
  border-radius: 7px;
  color: #667085;
  cursor: pointer;
  font-size: 12px;
  padding: 0;
}

.icon-btn:hover:not(:disabled) {
  border-color: #bdd0e2;
  color: var(--primary);
  background: #f3f8fc;
}

.icon-btn:disabled {
  opacity: 0.38;
  cursor: not-allowed;
}

.text-btn {
  border: 0;
  background: transparent;
  color: var(--primary);
  font-size: 11.5px;
  cursor: pointer;
  padding: 4px 6px;
  border-radius: 6px;
}

.text-btn:hover:not(:disabled) {
  background: #eef5fb;
}

.text-btn.danger {
  color: #b42318;
}

.text-btn.danger:hover:not(:disabled) {
  background: #fef3f2;
}

.text-btn:disabled {
  color: #c2c8d1;
  cursor: not-allowed;
}

.add-step-card {
  width: 100%;
  max-width: 760px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 14px;
  background: rgba(255, 255, 255, 0.7);
  border: 1px dashed #bfccd9;
  border-radius: 13px;
  color: #667085;
  cursor: pointer;
}

.add-step-card:hover:not(:disabled) {
  border-color: var(--primary);
  background: #fff;
  color: var(--primary);
}

.add-step-card:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.add-plus {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: #eef4fa;
  color: var(--primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
}

.add-step-card b,
.add-step-card small {
  display: block;
  text-align: left;
}

.add-step-card b {
  font-size: 12.5px;
}

.add-step-card small {
  margin-top: 2px;
  font-size: 10.5px;
  color: var(--muted);
}

.flow-empty {
  max-width: 520px;
  margin: 34px auto;
  text-align: center;
  padding: 28px 24px;
  border: 1px dashed #ccd7e3;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.86);
}

.empty-art {
  font-size: 32px;
  color: #9fb2c6;
}

.flow-empty b {
  display: block;
  margin-top: 8px;
  color: #344054;
  font-size: 14px;
}

.flow-empty p {
  margin: 8px 0 16px;
  color: #7a8797;
  font-size: 12px;
  line-height: 1.8;
}

.empty-actions {
  display: flex;
  justify-content: center;
  gap: 8px;
}

.side-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.side-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 13px 15px 8px;
}

.side-hd b {
  display: block;
  font-size: 13px;
  color: var(--text);
}

.side-hd span {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  color: var(--muted);
}

.side-desc {
  margin: 0;
  padding: 0 15px 10px;
  font-size: 11px;
  line-height: 1.7;
  color: #7a8797;
  border-bottom: 1px solid #f0f3f7;
}

.version-list {
  padding: 8px 15px 13px;
  max-height: 430px;
  overflow-y: auto;
}

.version-item {
  position: relative;
  display: flex;
  gap: 9px;
  padding: 11px 0 4px 2px;
}

.version-dot {
  flex: none;
  width: 9px;
  height: 9px;
  margin-top: 5px;
  border-radius: 50%;
  background: #c8d2de;
  box-shadow: 0 0 0 3px #f4f7fa;
}

.version-item.current .version-dot {
  background: #15805a;
  box-shadow: 0 0 0 3px #e7f6ef;
}

.version-main {
  flex: 1;
  min-width: 0;
}

.version-title {
  display: flex;
  align-items: center;
  gap: 7px;
}

.version-title b {
  font-size: 12px;
  color: #344054;
}

.current-badge {
  padding: 1px 7px;
  border-radius: 999px;
  background: #e9f7f1;
  color: #15805a;
  font-size: 10px;
}

.version-remark {
  margin-top: 3px;
  font-size: 11.5px;
  color: #475467;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.version-meta {
  margin-top: 3px;
  display: flex;
  gap: 5px;
  color: #98a2b3;
  font-size: 10.5px;
}

.rollback-link {
  flex: none;
  color: var(--primary);
  cursor: pointer;
  font-size: 11.5px;
  padding-top: 2px;
}

.version-empty {
  padding: 22px 4px;
  text-align: center;
  color: var(--muted);
  font-size: 11.5px;
}

.tip-card {
  padding: 13px 15px;
}

.tip-card b {
  font-size: 12.5px;
  color: #344054;
}

.tip-card ul {
  margin: 8px 0 0;
  padding-left: 16px;
  color: #7a8797;
  font-size: 11px;
  line-height: 1.85;
}

.se-overlay,
.drawer-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.34);
  z-index: 2400;
  display: flex;
}

.se-overlay {
  align-items: center;
  justify-content: center;
}

.node-picker {
  width: min(560px, 92vw);
  max-height: 74vh;
  display: flex;
  flex-direction: column;
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
  box-shadow: 0 28px 70px -20px rgba(16, 24, 40, 0.45);
}

.picker-hd {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 18px 8px;
  font-size: 14px;
  color: var(--text);
}

.picker-close,
.drawer-close {
  border: 0;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  width: 28px;
  height: 28px;
  border-radius: 8px;
}

.picker-close:hover,
.drawer-close:hover {
  background: #f2f5f8;
  color: #344054;
}

.picker-search {
  position: relative;
  margin: 6px 18px 12px;
}

.picker-search span {
  position: absolute;
  left: 11px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--muted);
}

.picker-search input {
  width: 100%;
  box-sizing: border-box;
  height: 36px;
  border: 1px solid #d8e0e9;
  border-radius: 10px;
  padding: 0 12px 0 32px;
  outline: none;
  font-size: 12.5px;
}

.picker-search input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.1);
}

.picker-list {
  overflow-y: auto;
  padding: 0 10px 14px;
}

.picker-item {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 11px;
  padding: 10px;
  border: 0;
  border-radius: 11px;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.picker-item:hover:not(:disabled) {
  background: #f2f7fb;
}

.picker-item:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.picker-icon {
  flex: none;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.picker-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.picker-text b {
  font-size: 12.5px;
  color: #344054;
}

.picker-text code {
  margin-left: 6px;
  padding: 1px 5px;
  border-radius: 4px;
  background: #f1f4f7;
  color: #7a8797;
  font-size: 10px;
}

.picker-text small,
.picker-deps {
  color: var(--muted);
  font-size: 10.5px;
  line-height: 1.5;
}

.added-tag {
  flex: none;
  padding: 2px 8px;
  border-radius: 999px;
  background: #f2f4f7;
  color: #667085;
  font-size: 10px;
}

.picker-empty {
  padding: 30px;
  text-align: center;
  color: var(--muted);
  font-size: 12px;
}

.drawer-mask {
  justify-content: flex-end;
}

.step-drawer {
  width: 440px;
  max-width: 94vw;
  height: 100%;
  background: #f6f8fb;
  display: flex;
  flex-direction: column;
  box-shadow: -20px 0 60px -24px rgba(16, 24, 40, 0.4);
  animation: slide-in 0.18s ease;
}

@keyframes slide-in {
  from { transform: translateX(24px); opacity: 0.4; }
  to { transform: translateX(0); opacity: 1; }
}

.drawer-hd {
  flex: none;
  display: flex;
  align-items: flex-start;
  gap: 11px;
  padding: 15px 16px 13px;
  background: #fff;
  border-bottom: 1px solid #e8edf3;
}

.drawer-icon {
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.drawer-heading {
  flex: 1;
  min-width: 0;
}

.drawer-name-input {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid transparent;
  border-radius: 8px;
  padding: 4px 7px;
  margin-left: -7px;
  font-size: 14.5px;
  font-weight: 650;
  color: var(--text);
  outline: none;
}

.drawer-name-input:hover:not(:disabled) {
  border-color: #e1e7ef;
  background: #fbfcfe;
}

.drawer-name-input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.09);
}

.drawer-sub {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 3px;
  font-size: 10.5px;
  color: var(--muted);
}

.drawer-sub code {
  padding: 1px 6px;
  border-radius: 5px;
  background: #f2f5f8;
  color: #667085;
}

.drawer-body {
  flex: 1;
  overflow-y: auto;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.d-card {
  background: #fff;
  border: 1px solid #e6ebf1;
  border-radius: 12px;
  padding: 13px 14px;
}

.card-hd {
  margin-bottom: 11px;
}

.card-hd b {
  display: block;
  font-size: 12.5px;
  color: #1f2937;
}

.card-hd span {
  display: block;
  margin-top: 3px;
  font-size: 10.5px;
  line-height: 1.55;
  color: var(--muted);
}

.field {
  margin-bottom: 10px;
}

.field label {
  display: block;
  margin-bottom: 6px;
  font-size: 11.5px;
  font-weight: 550;
  color: #475467;
}

.field input:not([type='checkbox']),
.field select,
.field textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d5dee8;
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 12px;
  color: #1f2937;
  background: #fff;
  font-family: inherit;
  outline: none;
}

.field textarea {
  resize: vertical;
  line-height: 1.6;
}

.field input:focus,
.field select:focus,
.field textarea:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.09);
}

.field input:disabled,
.field select:disabled,
.field textarea:disabled {
  background: #f4f6f8;
  color: var(--muted);
}

.field-help {
  display: block;
  margin-top: 5px;
  color: var(--muted);
  line-height: 1.5;
}

.check-row {
  display: flex !important;
  align-items: center;
  gap: 8px;
  font-weight: 400 !important;
  margin-bottom: 0 !important;
  cursor: pointer;
}

.check-row input {
  width: auto;
}

.io-row {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding-top: 2px;
}

.io-row > div {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px;
}

.io-row span {
  font-size: 10.5px;
  color: var(--muted);
  margin-right: 2px;
}

.io-row em {
  font-style: normal;
  padding: 2px 7px;
  border-radius: 6px;
  background: #f2f7fb;
  border: 1px solid #ddeaf3;
  color: #175c86;
  font-size: 10px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.example-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
  color: var(--muted);
  font-size: 10.5px;
}

.example-list button {
  border: 1px solid #dce5ee;
  background: #f8fbfd;
  color: #175c86;
  border-radius: 999px;
  padding: 3px 9px;
  font-size: 10.5px;
  cursor: pointer;
}

.example-list button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.policy-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.policy-option {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 9px 10px;
  border: 1px solid #e3e9f0;
  border-radius: 10px;
  cursor: pointer;
  background: #fbfcfe;
}

.policy-option.active {
  border-color: #a9c7df;
  background: #f1f7fc;
}

.policy-option.disabled {
  cursor: not-allowed;
}

.policy-option input {
  margin-top: 2px;
}

.policy-option b {
  display: block;
  font-size: 12px;
  color: #344054;
}

.policy-option small {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  line-height: 1.5;
  color: var(--muted);
}

.common-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.json-editor {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace !important;
  font-size: 11px !important;
  line-height: 1.65;
  min-height: 210px;
}

.json-actions {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 9px;
}

.btn.tiny {
  padding: 4px 9px;
  font-size: 11px;
}

.json-state {
  margin-left: auto;
  font-size: 10.5px;
  color: var(--muted);
}

.json-state.dirty {
  color: #935806;
}

.json-state.invalid,
.json-error {
  color: #b42318;
}

.json-error {
  margin-top: 8px;
  padding: 7px 9px;
  background: #fef3f2;
  border-radius: 8px;
  font-size: 11px;
  line-height: 1.6;
}

.drawer-ft {
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 15px;
  background: #fff;
  border-top: 1px solid #e7ecf2;
}

.ft-hint {
  flex: 1;
  font-size: 10.5px;
  line-height: 1.5;
  color: var(--muted);
}

@media (max-width: 1180px) {
  .se-layout {
    grid-template-columns: 1fr;
  }

  .side-panel {
    display: grid;
    grid-template-columns: 1.2fr 0.8fr;
  }
}

@media (max-width: 820px) {
  .se-toolbar {
    flex-direction: column;
  }

  .se-actions {
    justify-content: flex-start;
  }

  .side-panel {
    grid-template-columns: 1fr;
  }

  .step-ops .text-btn.danger {
    display: none;
  }
}
</style>
