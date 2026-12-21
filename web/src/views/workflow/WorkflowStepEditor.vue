<template>
  <div class="step-editor">
    <div class="se-head">
      <div>
        <div class="se-title">有序步骤编排</div>
        <div class="se-sub">
          步骤按顺序执行，前序输出自动合并为后续入参；画布坐标只影响展示，不影响执行顺序。
        </div>
      </div>
      <div class="se-actions">
        <span class="se-mode" :class="mode === 'STEP' ? 'on' : ''">
          {{ mode === 'STEP' ? '步骤模式（执行依据为步骤）' : '图形模式（执行依据为画布）' }}
        </span>
        <button class="btn ghost small" :disabled="readonly || loading" @click="reload">刷新</button>
        <button class="btn ghost small" :disabled="readonly || loading" @click="convertFromGraph">从图形生成</button>
        <button class="btn primary small" :disabled="readonly || loading || !steps.length" @click="save">
          保存步骤
        </button>
        <button v-if="mode === 'STEP'" class="btn ghost small" :disabled="readonly" @click="backToDag">
          切回图形模式
        </button>
      </div>
    </div>

    <div v-if="readonly" class="se-alert info">流程已启用，步骤编排为只读；如需调整请先停用。</div>
    <div v-if="errors.length" class="se-alert error">
      <div class="se-alert-title">校验未通过</div>
      <div v-for="(item, index) in errors" :key="`e-${index}`">· {{ item }}</div>
    </div>
    <div v-if="warnings.length" class="se-alert warn">
      <div class="se-alert-title">提示</div>
      <div v-for="(item, index) in warnings" :key="`w-${index}`">· {{ item }}</div>
    </div>

    <table class="se-table">
      <thead>
        <tr>
          <th style="width: 86px">顺序</th>
          <th style="width: 190px">节点</th>
          <th style="width: 170px">名称</th>
          <th>启用条件</th>
          <th style="width: 140px">失败策略</th>
          <th style="width: 150px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(step, index) in steps" :key="`${step.nodeCode}-${index}`">
          <td>
            <div class="se-order">
              <button class="se-mini" :disabled="readonly || index === 0" @click="move(index, -1)">↑</button>
              <b>{{ index + 1 }}</b>
              <button
                class="se-mini"
                :disabled="readonly || index === steps.length - 1"
                @click="move(index, 1)"
              >
                ↓
              </button>
            </div>
          </td>
          <td>
            <select v-model="step.nodeCode" :disabled="readonly" @change="onCodeChange(step)">
              <option v-for="spec in catalog" :key="spec.code" :value="spec.code">
                {{ spec.name }}（{{ spec.code }}）
              </option>
            </select>
          </td>
          <td>
            <input v-model="step.nodeName" :disabled="readonly" placeholder="节点名称" />
          </td>
          <td>
            <input
              v-model="step.enabledWhen"
              :disabled="readonly"
              :placeholder="conditionPlaceholder(step.nodeCode)"
            />
          </td>
          <td>
            <select v-model="step.policy" :disabled="readonly">
              <option value="">节点默认（{{ defaultPolicy(step.nodeCode) }}）</option>
              <option v-for="policy in policyOptions" :key="policy" :value="policy">
                {{ policyLabel(policy) }}
              </option>
            </select>
          </td>
          <td class="se-ops">
            <a @click="openConfig(index)">{{ hasConfig(step) ? '编辑配置' : '添加配置' }}</a>
            <i>·</i>
            <a class="danger" @click="removeStep(index)">移除</a>
          </td>
        </tr>
        <tr v-if="!steps.length">
          <td colspan="6" class="se-empty">
            还没有步骤：点击「从图形生成」按当前画布生成草案，或在下方选择节点逐个添加。
          </td>
        </tr>
      </tbody>
    </table>

    <div class="se-add">
      <select v-model="addCode" :disabled="readonly">
        <option value="">选择要添加的节点…</option>
        <option v-for="spec in addableSpecs" :key="spec.code" :value="spec.code">
          {{ spec.name }}（{{ spec.code }}）{{ spec.consumes.length ? ` · 依赖 ${spec.consumes.join('、')}` : '' }}
        </option>
      </select>
      <button class="btn ghost small" :disabled="readonly || !addCode" @click="addStep">添加步骤</button>
      <span class="se-note">同一节点在一个流程中只能配置一次；控制节点（条件/并行/子流程）仅支持图形编排。</span>
    </div>

    <div class="se-versions">
      <div class="se-head">
        <div>
          <div class="se-title">发布版本</div>
          <div class="se-sub">发布与回滚都会生成新的版本快照，版本号按流程单调递增，可随时回滚到历史版本。</div>
        </div>
        <div class="se-actions">
          <button class="btn ghost small" :disabled="loading" @click="loadVersions">刷新版本</button>
        </div>
      </div>
      <table class="se-table">
        <thead>
          <tr>
            <th style="width: 90px">版本</th>
            <th>说明</th>
            <th style="width: 110px">操作人</th>
            <th style="width: 160px">发布时间</th>
            <th style="width: 100px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="version in versions" :key="version.id">
            <td>
              v{{ version.versionNo }}
              <span v-if="version.current" class="se-current">当前</span>
            </td>
            <td>{{ version.remark || '—' }}</td>
            <td>{{ version.operator || '—' }}</td>
            <td>{{ version.createTime || '—' }}</td>
            <td>
              <a v-if="!version.current" @click="rollback(version)">回滚</a>
              <span v-else class="se-note">—</span>
            </td>
          </tr>
          <tr v-if="!versions.length">
            <td colspan="5" class="se-empty">还没有发布版本，发布后会自动生成快照。</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="configIndex !== null" class="se-mask" @click.self="configIndex = null">
      <div class="se-modal">
        <div class="se-modal-hd">
          <b>节点配置 · {{ steps[configIndex]?.nodeName || steps[configIndex]?.nodeCode }}</b>
          <a @click="configIndex = null">关闭</a>
        </div>
        <div class="se-modal-bd">
          <div class="se-note" style="margin-bottom: 8px">
            配置为该节点的真实执行参数（如规则集 ruleSet、提示词 template、知识库 knowledgeBase、重试次数 maxRetries），
            保存前会校验必须为合法 JSON 对象。
          </div>
          <textarea v-model="configText" rows="12" spellcheck="false"></textarea>
          <div v-if="configError" class="se-alert error">{{ configError }}</div>
        </div>
        <div class="se-modal-ft">
          <button class="btn ghost small" @click="configIndex = null">取消</button>
          <button class="btn primary small" @click="applyConfig">确定</button>
        </div>
      </div>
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

const loading = ref(false)
const mode = ref('DAG')
const steps = ref<WorkflowStep[]>([])
const catalog = ref<WorkflowNodeSpec[]>([])
const errors = ref<string[]>([])
const warnings = ref<string[]>([])
const versions = ref<WorkflowVersion[]>([])
const addCode = ref('')
const configIndex = ref<number | null>(null)
const configText = ref('{}')
const configError = ref('')
const policyOptions = ['FAIL_FAST', 'SKIP', 'RETRY']

const addableSpecs = computed(() => {
  const used = new Set(steps.value.map((step) => step.nodeCode))
  return catalog.value.filter((spec) => !used.has(spec.code))
})

function policyLabel(policy: string) {
  return POLICY_LABELS[policy] || policy
}

function specOf(code: string) {
  return catalog.value.find((item) => item.code === code)
}

function defaultPolicy(code: string) {
  return policyLabel(specOf(code)?.defaultPolicy || 'FAIL_FAST')
}

function conditionPlaceholder(code: string) {
  const needs = specOf(code)?.consumes || []
  return needs.length ? `如 hasKey('${needs[0]}')` : "留空表示始终执行，如 hasKey('files')"
}

function hasConfig(step: WorkflowStep) {
  return !!step.config && Object.keys(step.config).length > 0
}

async function loadCatalog() {
  if (catalog.value.length) {
    return
  }
  try {
    catalog.value = await fetchWorkflowNodes()
  } catch {
    catalog.value = []
  }
}

async function loadSteps() {
  if (!props.workflowId) {
    return
  }
  loading.value = true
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
  if (!props.workflowId) {
    return
  }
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
  if (!props.workflowId) {
    return
  }
  loading.value = true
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

async function save() {
  if (!props.workflowId) {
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
  if (!props.workflowId) {
    return
  }
  try {
    await switchWorkflowMode(props.workflowId, 'DAG')
    mode.value = 'DAG'
    toast('已切回图形模式，执行以画布定义为准（步骤配置保留）', 'ok')
    emit('changed')
  } catch (error: any) {
    toast(error?.response?.data?.message || '切换编排模式失败', 'err')
  }
}

function move(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= steps.value.length) {
    return
  }
  const next = [...steps.value]
  const [row] = next.splice(index, 1)
  next.splice(target, 0, row)
  steps.value = next
}

function onCodeChange(step: WorkflowStep) {
  const spec = specOf(step.nodeCode)
  if (spec && !step.nodeName) {
    step.nodeName = spec.name
  }
}

function addStep() {
  const spec = specOf(addCode.value)
  if (!spec) {
    return
  }
  steps.value = [...steps.value, { nodeCode: spec.code, nodeName: spec.name, config: {} }]
  addCode.value = ''
}

function removeStep(index: number) {
  steps.value = steps.value.filter((_, current) => current !== index)
}

function openConfig(index: number) {
  configIndex.value = index
  configError.value = ''
  configText.value = JSON.stringify(steps.value[index]?.config || {}, null, 2)
}

function applyConfig() {
  if (configIndex.value === null) {
    return
  }
  const raw = configText.value.trim()
  if (!raw) {
    steps.value[configIndex.value].config = {}
    configIndex.value = null
    return
  }
  try {
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      configError.value = '配置必须是 JSON 对象，例如 {"ruleSet": "专项债初审"}'
      return
    }
    steps.value[configIndex.value].config = parsed
    configIndex.value = null
  } catch {
    configError.value = 'JSON 解析失败，请检查引号与逗号'
  }
}

async function rollback(version: WorkflowVersion) {
  if (!props.workflowId) {
    return
  }
  if (!window.confirm(`确认回滚到 v${version.versionNo}？回滚会以新版本号重新发布。`)) {
    return
  }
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
</script>

<style scoped>
.step-editor {
  padding: 16px;
}
.se-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 12px;
}
.se-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
}
.se-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.6;
}
.se-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.se-mode {
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  background: #f3f4f6;
  color: #6b7280;
}
.se-mode.on {
  background: #e8f5ee;
  color: #1f7a4d;
}
.se-alert {
  margin-bottom: 10px;
  padding: 8px 12px;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.7;
}
.se-alert.error {
  background: #fdecec;
  color: #a32d2d;
}
.se-alert.warn {
  background: #fff7e6;
  color: #9a6700;
}
.se-alert.info {
  background: #eef4ff;
  color: #2f5bd3;
}
.se-alert-title {
  font-weight: 600;
  margin-bottom: 2px;
}
.se-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.se-table th,
.se-table td {
  border-bottom: 1px solid #eef0f3;
  padding: 8px 10px;
  text-align: left;
  vertical-align: middle;
}
.se-table th {
  background: #fafbfc;
  color: #6b7280;
  font-weight: 500;
}
.se-table input,
.se-table select {
  width: 100%;
  padding: 5px 8px;
  border: 1px solid #dcdfe4;
  border-radius: 4px;
  font-size: 12px;
}
.se-order {
  display: flex;
  align-items: center;
  gap: 6px;
}
.se-mini {
  width: 22px;
  height: 22px;
  border: 1px solid #dcdfe4;
  background: #fff;
  border-radius: 4px;
  cursor: pointer;
  line-height: 1;
}
.se-mini:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.se-ops a {
  color: #2f5bd3;
  cursor: pointer;
  margin: 0 4px;
}
.se-ops a.danger {
  color: #a32d2d;
}
.se-empty {
  padding: 22px 12px;
  text-align: center;
  color: #9aa1ab;
}
.se-add {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 10px;
  border-top: 1px dashed #e6e8eb;
}
.se-add select {
  min-width: 320px;
  padding: 5px 8px;
  border: 1px solid #dcdfe4;
  border-radius: 4px;
  font-size: 12px;
}
.se-note {
  font-size: 12px;
  color: #9aa1ab;
}
.se-versions {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid #eef0f3;
}
.se-current {
  margin-left: 6px;
  padding: 1px 6px;
  border-radius: 999px;
  background: #e8f5ee;
  color: #1f7a4d;
  font-size: 11px;
}
.se-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 60;
}
.se-modal {
  width: 640px;
  max-height: 80vh;
  background: #fff;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
}
.se-modal-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  border-bottom: 1px solid #eef0f3;
}
.se-modal-hd a {
  cursor: pointer;
  color: #6b7280;
}
.se-modal-bd {
  padding: 16px 18px;
  overflow: auto;
}
.se-modal-bd textarea {
  width: 100%;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  border: 1px solid #dcdfe4;
  border-radius: 6px;
  padding: 10px;
}
.se-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 18px;
  border-top: 1px solid #eef0f3;
}
</style>
