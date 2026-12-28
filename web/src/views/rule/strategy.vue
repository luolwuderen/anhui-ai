<template>
  <div class="page">
    <div class="card">
      <div class="ext-head" style="margin-bottom: 8px">
        <div style="display: flex; align-items: baseline; gap: 10px">
          <div class="ext-title">策略配置</div>
          <div class="rule-count">
            共 <b>{{ total }}</b> 条策略　生效 <b style="color: #0f6e56">{{ stats.effective }}</b>　停用
            <b style="color: #9ca3af">{{ stats.disabled }}</b>　关联规则 <b style="color: #185fa5">{{ stats.rules }}</b> 条
          </div>
        </div>
      </div>
      <div class="toolbar" style="margin-bottom: 16px">
        <input v-model="keyword" class="search" placeholder="策略名称 / 关联规则关键字搜索" @keydown.enter="loadPage" />
        <select v-model="analysisFilter" class="search" style="width: 120px" @change="loadPage">
          <option value="">全部分析类型</option>
          <option v-for="item in analysisOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <select v-model="statusFilter" class="search" style="width: 120px" @change="loadPage">
          <option value="">全部状态</option>
          <option v-for="item in strategyStatusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <button class="btn primary small" @click="loadPage">查询</button>
        <button class="btn ghost small" @click="resetQuery">重置</button>
        <button v-perm="'rule:strategy:create'" class="btn primary small" style="margin-left: auto" @click="openEdit()">＋ 新增策略</button>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 22%">策略名称</th>
            <th style="width: 13%">分析类型</th>
            <th style="width: 15%">资金投向领域</th>
            <th style="width: 13%">项目类型</th>
            <th style="width: 62px">状态</th>
            <th style="width: 178px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.strategy.id">
            <td><b style="font-weight: 500">{{ row.strategy.name }}</b></td>
            <td>
              <span v-for="code in splitCodes(row.strategy.analysisTypes)" :key="code" class="tag" :class="analysisTag(code)" style="margin-right: 4px">
                {{ analysisLabel(code) }}
              </span>
            </td>
            <td><span class="tag blue">{{ fundFieldLabel(row.strategy.fundField) }}</span></td>
            <td>{{ projectTypeLabel(row.strategy.projectTypes) }}</td>
            <td>
              <span class="tag" :class="row.strategy.status === 'EFFECTIVE' ? 'green' : 'gray'">
                {{ row.strategy.status === 'EFFECTIVE' ? '生效' : '停用' }}
              </span>
            </td>
            <td class="rule-ops">
              <template v-if="row.strategy.status === 'EFFECTIVE'">
                <a v-perm="'rule:strategy:status'" @click="toggleStatus(row, 'DISABLED')">停用</a> ·
                <a @click="openView(row)">查看</a>
              </template>
              <template v-else>
                <a v-perm="'rule:strategy:status'" @click="toggleStatus(row, 'EFFECTIVE')">启用</a> ·
                <a v-perm="'rule:strategy:update'" @click="openEdit(row)">编辑</a> ·
                <a v-perm="'rule:strategy:delete'" class="danger" @click="removeRow(row)">删除</a> ·
                <a @click="openView(row)">查看</a>
              </template>
            </td>
          </tr>
          <tr v-if="!rows.length"><td colspan="6" class="syn-empty">暂无符合条件的策略</td></tr>
        </tbody>
      </table>
      <div class="pager" style="margin-top: 10px">
        <span class="rule-hint">第 {{ pageNum }} 页 · 共 {{ total }} 条</span>
        <button class="btn ghost small" :disabled="pageNum <= 1" @click="turn(-1)">上一页</button>
        <button class="btn ghost small" :disabled="pageNum * pageSize >= total" @click="turn(1)">下一页</button>
      </div>
    </div>

    <div class="card" style="margin-top: 12px">
      <h3>项目适用规则解析</h3>
      <div class="toolbar" style="margin-bottom: 8px">
        <select v-model="resolveForm.projectType" class="search" style="width: 150px">
          <option value="">全部项目类型</option>
          <option v-for="item in projectTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <select v-model="resolveForm.fundField" class="search" style="width: 190px">
          <option value="">全部资金投向领域</option>
          <option v-for="item in fundFieldOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <input v-model.number="resolveForm.projectId" class="search" style="width: 130px" placeholder="项目ID（可选）" />
        <button class="btn primary small" :disabled="resolving" @click="doResolve">{{ resolving ? '解析中…' : '解析适用规则' }}</button>
        <span class="rule-hint">按生效策略组合规则，并剔除该项目临时取消的规则</span>
      </div>
      <div v-if="resolveResult" class="rule-resolve">
        <div class="rule-resolve-head">
          <span>命中策略 <b>{{ resolveResult.strategyNames.length }}</b> 条</span>
          <span>适用规则 <b style="color: #185fa5">{{ resolveResult.rules.length }}</b> 条</span>
          <span>临时取消 <b style="color: #a32d2d">{{ resolveResult.excluded.length }}</b> 条</span>
        </div>
        <div v-if="resolveResult.strategyNames.length" class="rule-hint" style="margin-bottom: 6px">
          策略：{{ resolveResult.strategyNames.join('、') }}
        </div>
        <div class="rule-resolve-grid">
          <div>
            <div class="rule-sub-title">适用规则清单</div>
            <div v-for="rule in resolveResult.rules" :key="rule.code" class="rule-resolve-row">
              <span class="rl-chip">{{ rule.code }}</span>
              <span class="rule-resolve-name">{{ rule.name }}</span>
              <span class="tag" :class="ruleTypeTag(rule.ruleType)">{{ ruleTypeLabel(rule.ruleType) }}</span>
              <a v-perm="'rule:exclude'" class="rule-resolve-op" @click="openExclude(rule)">临时取消</a>
            </div>
            <div v-if="!resolveResult.rules.length" class="syn-empty">未解析到适用规则</div>
          </div>
          <div>
            <div class="rule-sub-title">临时取消留痕</div>
            <div v-for="item in resolveResult.excluded" :key="item.id">
              <div class="rule-resolve-row">
                <span class="rl-chip">{{ item.ruleCode }}</span>
                <span class="rule-resolve-name" :title="item.reason">{{ item.ruleName }}</span>
                <span class="rule-hint">{{ item.operator }} · {{ formatTime(item.createTime) }}</span>
                <a v-perm="'rule:exclude'" class="rule-resolve-op" @click="restore(item)">恢复</a>
              </div>
              <div class="rule-resolve-reason">取消原因：{{ item.reason }}</div>
            </div>
            <div v-if="!resolveResult.excluded.length" class="syn-empty">该项目暂无临时取消记录</div>
          </div>
        </div>
      </div>
    </div>

    <!-- 策略编辑 -->
    <div v-if="editState.show" class="modal-mask" @click.self="editState.show = false">
      <div class="modal" style="width: 780px">
        <div class="modal-head">{{ editState.id ? '编辑分析策略' : '新增分析策略' }}<span class="x" @click="editState.show = false">✕</span></div>
        <div class="modal-body">
          <div class="field">
            <label>策略名称 <em>*</em></label>
            <input v-model="editState.name" placeholder="如：跨文档关键数值一致性" />
          </div>
          <div class="field">
            <label>资金投向领域 <em>*</em></label>
            <select v-model="editState.fundField">
              <option v-for="item in fundFieldOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>分析类型 <em>*</em></label>
            <div class="rule-checkrow">
              <label v-for="item in analysisOptions" :key="item.code" class="pt-cb" :class="{ on: editState.analysisTypes.includes(item.code) }">
                <input
                  type="checkbox"
                  :value="item.code"
                  :checked="editState.analysisTypes.includes(item.code)"
                  @change="toggleAnalysis(item.code)"
                />
                {{ item.name }}
              </label>
            </div>
          </div>
          <div class="field">
            <label>适用项目类型</label>
            <div class="rule-checkrow">
              <label v-for="item in projectTypeOptions" :key="item.code" class="pt-cb" :class="{ on: editState.projectTypes.includes(item.code) }">
                <input
                  type="checkbox"
                  :value="item.code"
                  :checked="editState.projectTypes.includes(item.code)"
                  @change="toggleProjectType(item.code)"
                />
                {{ item.name }}
              </label>
              <span class="rule-hint">不勾选表示全部项目类型</span>
            </div>
          </div>
          <div class="field">
            <label>关联规则 <em>*</em></label>
            <div ref="ruleMsRef" class="ms" :class="{ open: ruleMsOpen }">
              <div class="ms-box" @click="ruleMsOpen = !ruleMsOpen">
                <span v-if="!selectedRules.length" class="ms-ph">点击选择规则，可多选</span>
                <span v-for="rule in selectedRules" :key="rule.id" class="ms-chip" :title="rule.name">
                  {{ rule.code }}<i @click.stop="toggleRule(rule.id)">✕</i>
                </span>
                <span class="ms-arrow">▾</span>
              </div>
              <div v-if="ruleMsOpen" class="ms-pop" @click.stop>
                <input v-model="ruleSearch" class="ms-search" placeholder="搜索规则编号 / 名称" />
                <div class="ms-list">
                  <template v-for="group in pickerGroups" :key="group.analysisType">
                    <div class="ms-grp">{{ analysisLabel(group.analysisType) }}</div>
                    <label v-for="rule in group.rules" :key="rule.code" class="ms-it">
                      <input
                        type="checkbox"
                        :checked="editState.ruleIds.includes(rule.id)"
                        @change="toggleRule(rule.id)"
                      />
                      <span class="cd">{{ rule.code }}</span>
                      <span>{{ rule.name }}</span>
                      <span class="st" :class="{ on: rule.status === 'EFFECTIVE' }">
                        {{ rule.status === 'EFFECTIVE' ? '生效' : '未生效' }}
                      </span>
                    </label>
                  </template>
                  <div v-if="!pickerGroups.length" class="ms-empty">未检索到规则</div>
                </div>
              </div>
            </div>
          </div>
          <div class="field">
            <label>备注</label>
            <textarea v-model="editState.remark" rows="2" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="editState.show = false">取消</button>
          <button class="btn primary" :disabled="editState.saving" @click="saveStrategy">
            {{ editState.saving ? '保存中…' : editState.id ? '保存修改' : '新增策略' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 策略详情 -->
    <div v-if="viewState.show" class="modal-mask" @click.self="closeView">
      <div class="modal strategy-detail-modal">
        <div class="sd-head">
          <span>策略详情：{{ viewState.row?.strategy?.name }}</span>
          <span class="x" @click="closeView">✕</span>
        </div>
        <div class="sd-body">
          <div class="sd-row">
            <div class="sd-label">策略名称</div>
            <div class="sd-value">{{ viewState.row?.strategy?.name }}</div>
          </div>
          <div class="sd-row">
            <div class="sd-label">分析类型</div>
            <div class="sd-value">
              <span
                v-for="code in splitCodes(viewState.row?.strategy?.analysisTypes)"
                :key="code"
                class="tag purple sd-tag"
              >{{ analysisLabel(code) }}</span>
              <span v-if="!splitCodes(viewState.row?.strategy?.analysisTypes).length" class="sd-empty-text">—</span>
            </div>
          </div>
          <div class="sd-row">
            <div class="sd-label">资金投向领域</div>
            <div class="sd-value">
              <span class="tag blue sd-tag">{{ fundFieldLabel(viewState.row?.strategy?.fundField) }}</span>
            </div>
          </div>
          <div class="sd-row sd-rules-row">
            <div class="sd-label">关联规则</div>
            <div class="sd-rules-main">
              <div class="sd-rules-toolbar">
                <span class="sd-rules-total">共 <b>{{ detailRules.length }}</b> 条</span>
                <div v-if="detailGroups.length" class="sd-expand-actions">
                  <a @click="expandAllDetailGroups">展开全部</a>
                  <a @click="collapseAllDetailGroups">收起全部</a>
                </div>
              </div>
              <div v-if="detailGroups.length" class="sd-groups">
                <div v-for="group in detailGroups" :key="group.code" class="sd-group">
                  <div class="sd-group-head" @click="toggleDetailGroup(group.code)">
                    <span class="sd-group-arrow">{{ detailCollapsed[group.code] ? '▸' : '▾' }}</span>
                    <span class="sd-group-name">{{ analysisLabel(group.code) }}</span>
                    <span class="sd-group-count">{{ group.rules.length }}</span>
                  </div>
                  <div v-show="!detailCollapsed[group.code]" class="sd-group-body">
                    <div v-for="rule in group.rules" :key="rule.id || rule.code" class="sd-rule-item">
                      <span class="sd-rule-code">{{ rule.code }}</span>
                      <span class="sd-rule-name">{{ rule.name }}</span>
                    </div>
                  </div>
                </div>
              </div>
              <div v-else class="sd-rules-empty">未关联规则</div>
            </div>
          </div>
          <div class="sd-row sd-status-row">
            <div class="sd-label">状态</div>
            <div class="sd-value">
              <span class="tag sd-status-tag" :class="viewState.row?.strategy?.status === 'EFFECTIVE' ? 'green' : 'gray'">
                {{ viewState.row?.strategy?.status === 'EFFECTIVE' ? '生效' : '停用' }}
              </span>
            </div>
          </div>
        </div>
        <div class="sd-foot">
          <button class="btn ghost sd-close-btn" @click="closeView">关闭</button>
          <button class="btn primary sd-close-btn" @click="closeView">关闭</button>
        </div>
      </div>
    </div>

    <!-- 临时取消 -->
    <div v-if="excludeState.show" class="modal-mask" @click.self="excludeState.show = false">
      <div class="modal" style="width: 520px">
        <div class="modal-head">临时取消规则<span class="x" @click="excludeState.show = false">✕</span></div>
        <div class="modal-body">
          <div class="imp-sum">
            <span>规则 <b>{{ excludeState.rule?.code }}</b> {{ excludeState.rule?.name }}</span>
          </div>
          <div class="field">
            <label>取消原因 <em>*</em></label>
            <textarea v-model="excludeState.reason" rows="3" placeholder="如：项目材料已线下确认，本次不参与该规则判定" />
          </div>
          <div class="rule-hint">取消仅对当前项目当前批次生效，记录操作人与时间，可恢复。</div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="excludeState.show = false">取消</button>
          <button class="btn danger" :disabled="excludeState.saving" @click="saveExclude">
            {{ excludeState.saving ? '提交中…' : '确认取消' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import {
  createStrategy,
  deleteStrategy,
  excludeProjectRule,
  fetchRuleOptions,
  fetchRuleTree,
  fetchStrategyPage,
  resolveStrategyRules,
  restoreProjectRule,
  updateStrategy,
  updateStrategyStatus
} from '@/api/rule'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const dicts = ref<DictMap>({})
const rows = ref<any[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const analysisFilter = ref('')
const statusFilter = ref('')
const stats = reactive({ effective: 0, disabled: 0, rules: 0 })
const allRules = ref<any[]>([])
const ruleSearch = ref('')
const ruleMsOpen = ref(false)
const ruleMsRef = ref<HTMLElement | null>(null)
const selectedRules = computed(() => allRules.value.filter((rule) => editState.ruleIds.includes(rule.id)))
const resolving = ref(false)
const resolveResult = ref<any>(null)

const resolveForm = reactive({ projectType: '', fundField: '', projectId: undefined as number | undefined })

const editState = reactive({
  show: false,
  id: null as number | null,
  saving: false,
  name: '',
  fundField: '',
  analysisTypes: [] as string[],
  projectTypes: [] as string[],
  ruleIds: [] as number[],
  remark: ''
})
const viewState = reactive({ show: false, row: null as any })
const detailCollapsed = reactive<Record<string, boolean>>({})
const excludeState = reactive({
  show: false,
  saving: false,
  rule: null as any,
  reason: ''
})

const analysisOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_analysis_type'))
const projectTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'project_type'))
const fundFieldOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'fund_field'))
const strategyStatusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_status').filter((item) => ['EFFECTIVE', 'DISABLED'].includes(item.code)))
const pickerGroups = computed(() => {
  const query = ruleSearch.value.trim()
  const pool = allRules.value.filter((rule) =>
    !query || rule.code.includes(query) || (rule.name || '').includes(query))
  const map = new Map<string, any>()
  pool.forEach((rule) => {
    if (!map.has(rule.analysisType)) {
      map.set(rule.analysisType, { analysisType: rule.analysisType, rules: [] })
    }
    map.get(rule.analysisType).rules.push(rule)
  })
  return Array.from(map.values())
})

const detailRules = computed<any[]>(() => viewState.row?.rules || [])

const detailGroups = computed(() => {
  const strategyTypes = splitCodes(viewState.row?.strategy?.analysisTypes)
  const order = analysisOptions.value.map((item) => item.code)
  const map = new Map<string, { code: string; rules: any[] }>()

  detailRules.value.forEach((rule) => {
    const code = rule.analysisType || strategyTypes[0] || 'UNCLASSIFIED'
    if (!map.has(code)) {
      map.set(code, { code, rules: [] })
    }
    map.get(code)!.rules.push(rule)
  })

  return Array.from(map.values()).sort((left, right) => {
    const leftIndex = order.indexOf(left.code)
    const rightIndex = order.indexOf(right.code)
    return (leftIndex === -1 ? Number.MAX_SAFE_INTEGER : leftIndex)
      - (rightIndex === -1 ? Number.MAX_SAFE_INTEGER : rightIndex)
  })
})

function expandAllDetailGroups() {
  detailGroups.value.forEach((group) => {
    detailCollapsed[group.code] = false
  })
}

function collapseAllDetailGroups() {
  detailGroups.value.forEach((group) => {
    detailCollapsed[group.code] = true
  })
}

function toggleDetailGroup(code: string) {
  detailCollapsed[code] = !detailCollapsed[code]
}

function resetDetailGroups() {
  Object.keys(detailCollapsed).forEach((code) => {
    delete detailCollapsed[code]
  })
}

onMounted(async () => {
  document.addEventListener('click', closeRulePicker)
  await Promise.all([loadDicts(), loadRules()])
  await loadPage()
})

onUnmounted(() => {
  document.removeEventListener('click', closeRulePicker)
})

function closeRulePicker(event: MouseEvent) {
  if (ruleMsOpen.value && ruleMsRef.value && !ruleMsRef.value.contains(event.target as Node)) {
    ruleMsOpen.value = false
  }
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['rule_analysis_type', 'project_type', 'fund_field', 'rule_status', 'rule_type'])
  } catch {
    dicts.value = {}
  }
}

async function loadRules() {
  try {
    const tree = await fetchRuleTree({})
    allRules.value = (tree.groups || []).flatMap((group: any) => group.rules || [])
  } catch {
    allRules.value = []
  }
}

async function loadPage() {
  const page = await fetchStrategyPage({
    pageNum: pageNum.value,
    pageSize: pageSize.value,
    keyword: keyword.value.trim() || undefined,
    analysisType: analysisFilter.value || undefined,
    status: statusFilter.value || undefined
  })
  rows.value = page.records || []
  total.value = page.total || 0
  await refreshStats()
}

async function refreshStats() {
  const all = await fetchStrategyPage({ pageNum: 1, pageSize: 200 })
  const records = all.records || []
  stats.effective = records.filter((row: any) => row.strategy.status === 'EFFECTIVE').length
  stats.disabled = records.length - stats.effective
  const codes = new Set<string>()
  records.forEach((row: any) => (row.rules || []).forEach((rule: any) => codes.add(rule.code)))
  stats.rules = codes.size
}

function resetQuery() {
  keyword.value = ''
  analysisFilter.value = ''
  statusFilter.value = ''
  pageNum.value = 1
  loadPage()
}

function turn(delta: number) {
  pageNum.value = Math.max(1, pageNum.value + delta)
  loadPage()
}

function openEdit(row?: any) {
  if (row) {
    Object.assign(editState, {
      show: true,
      id: row.strategy.id,
      name: row.strategy.name,
      fundField: row.strategy.fundField || 'MUNICIPAL',
      analysisTypes: splitCodes(row.strategy.analysisTypes),
      projectTypes: splitCodes(row.strategy.projectTypes),
      ruleIds: (row.rules || []).map((rule: any) => rule.id),
      remark: row.strategy.remark || '',
      saving: false
    })
    return
  }
  Object.assign(editState, {
    show: true,
    id: null,
    name: '',
    fundField: 'MUNICIPAL',
    analysisTypes: ['COMPLETENESS'],
    projectTypes: [],
    ruleIds: [],
    remark: '',
    saving: false
  })
  ruleSearch.value = ''
}

function toggleAnalysis(code: string) {
  const index = editState.analysisTypes.indexOf(code)
  if (index >= 0) {
    editState.analysisTypes.splice(index, 1)
  } else {
    editState.analysisTypes.push(code)
  }
}

function toggleProjectType(code: string) {
  const index = editState.projectTypes.indexOf(code)
  if (index >= 0) {
    editState.projectTypes.splice(index, 1)
  } else {
    editState.projectTypes.push(code)
  }
}

function toggleRule(id: number) {
  const index = editState.ruleIds.indexOf(id)
  if (index >= 0) {
    editState.ruleIds.splice(index, 1)
  } else {
    editState.ruleIds.push(id)
  }
}

async function saveStrategy() {
  if (!editState.name.trim()) {
    toast('请填写策略名称', 'err')
    return
  }
  if (!editState.analysisTypes.length) {
    toast('请至少选择一种分析类型', 'err')
    return
  }
  if (!editState.ruleIds.length) {
    toast('请至少关联一条规则', 'err')
    return
  }
  editState.saving = true
  try {
    const payload = {
      name: editState.name.trim(),
      fundField: editState.fundField,
      analysisTypes: editState.analysisTypes,
      projectTypes: editState.projectTypes,
      ruleIds: editState.ruleIds,
      remark: editState.remark,
      status: editState.id ? undefined : 'EFFECTIVE'
    }
    if (editState.id) {
      await updateStrategy(editState.id, payload)
      toast('策略已更新')
    } else {
      await createStrategy(payload)
      toast('策略已新增')
    }
    editState.show = false
    await loadPage()
  } finally {
    editState.saving = false
  }
}

async function toggleStatus(row: any, status: string) {
  await updateStrategyStatus(row.strategy.id, status)
  toast(`策略已${status === 'EFFECTIVE' ? '启用' : '停用'}`)
  await loadPage()
}

async function removeRow(row: any) {
  await deleteStrategy(row.strategy.id)
  toast(`策略「${row.strategy.name}」已删除`)
  await loadPage()
}

function openView(row: any) {
  resetDetailGroups()
  viewState.row = row
  viewState.show = true
}

function closeView() {
  viewState.show = false
}

async function doResolve() {
  resolving.value = true
  try {
    resolveResult.value = await resolveStrategyRules({
      projectType: resolveForm.projectType || undefined,
      fundField: resolveForm.fundField || undefined,
      projectId: resolveForm.projectId || undefined
    })
  } finally {
    resolving.value = false
  }
}

function openExclude(rule: any) {
  if (!resolveForm.projectId) {
    toast('请先填写项目ID，取消记录按项目留痕', 'warn')
    return
  }
  excludeState.rule = rule
  excludeState.reason = ''
  excludeState.show = true
}

async function saveExclude() {
  if (!excludeState.reason.trim()) {
    toast('请填写取消原因', 'err')
    return
  }
  excludeState.saving = true
  try {
    await excludeProjectRule({
      projectId: resolveForm.projectId,
      ruleId: excludeState.rule.id,
      reason: excludeState.reason.trim()
    })
    excludeState.show = false
    toast('已临时取消并留痕')
    await doResolve()
  } finally {
    excludeState.saving = false
  }
}

async function restore(item: any) {
  await restoreProjectRule(item.id)
  toast('已恢复该规则')
  await doResolve()
}

function splitCodes(value?: string) {
  return (value || '').split(',').map((item) => item.trim()).filter(Boolean)
}

function analysisLabel(code?: string) {
  return analysisOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function analysisTag(code: string) {
  const tagMap: Record<string, string> = {
    COMPLETENESS: 'blue',
    NECESSITY: 'purple',
    FEASIBILITY: 'green',
    MATURITY: 'amber',
    ECONOMY: 'amber',
    RATIONALITY: 'blue',
    COMPLIANCE: 'green'
  }
  return tagMap[code] || 'gray'
}

function fundFieldLabel(code?: string) {
  if (!code) return '全部领域'
  return fundFieldOptions.value.find((item) => item.code === code)?.name || code
}

function projectTypeLabel(value?: string) {
  const codes = splitCodes(value)
  if (!codes.length) return '全部项目'
  return codes.map((code) => projectTypeOptions.value.find((item) => item.code === code)?.name || code).join('、')
}

function ruleTypeLabel(code?: string) {
  return dictItems(dicts.value, 'rule_type').find((item) => item.code === code)?.name || code || '—'
}

function ruleTypeTag(code?: string) {
  return code === 'CODE' ? 'blue' : code === 'AI' ? 'purple' : 'amber'
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}
</script>

<style scoped>
.strategy-detail-modal {
  width: 824px;
  max-width: calc(100vw - 48px);
  max-height: 86vh;
  border-radius: 16px;
}

.sd-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex: none;
  padding: 24px 28px 18px;
  border-bottom: 1px solid #f1f4f8;
  color: #1f2937;
  font-size: 18px;
  font-weight: 700;
  line-height: 26px;
}

.sd-head .x {
  padding: 0 2px;
  color: #6b7280;
  font-size: 20px;
  font-weight: 400;
  cursor: pointer;
}

.sd-body {
  flex: 1;
  overflow-y: auto;
  padding: 0 28px;
}

.sd-row {
  display: grid;
  grid-template-columns: 112px minmax(0, 1fr);
  column-gap: 16px;
  align-items: center;
  padding: 13px 0;
  border-bottom: 1px solid #f1f4f8;
}

.sd-label {
  color: #6b7280;
  font-size: 15px;
  line-height: 24px;
}

.sd-value {
  min-width: 0;
  color: #374151;
  font-size: 15px;
  line-height: 24px;
}

.sd-tag {
  padding: 3px 12px;
  font-size: 12.5px;
  line-height: 20px;
}

.sd-rules-row {
  align-items: start;
  padding-top: 18px;
  padding-bottom: 18px;
}

.sd-rules-main {
  min-width: 0;
}

.sd-rules-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.sd-rules-total {
  color: #1f2937;
  font-size: 16px;
  line-height: 24px;
}

.sd-rules-total b {
  font-size: 18px;
  font-weight: 700;
}

.sd-expand-actions {
  display: flex;
  align-items: center;
  gap: 24px;
}

.sd-expand-actions a {
  color: #1683bd;
  font-size: 14px;
  cursor: pointer;
  white-space: nowrap;
}

.sd-groups {
  padding: 14px 18px 16px;
  border: 1px solid #e2edf4;
  border-radius: 12px;
  background: #f8fbfd;
}

.sd-group + .sd-group {
  margin-top: 10px;
}

.sd-group-head {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  user-select: none;
}

.sd-group-arrow {
  width: 12px;
  color: #8a98a6;
  font-size: 12px;
  text-align: center;
}

.sd-group-name {
  color: #0c447c;
  font-size: 16px;
  font-weight: 600;
  line-height: 24px;
}

.sd-group-count {
  min-width: 25px;
  padding: 1px 8px;
  border-radius: 999px;
  background: #e8f3fa;
  color: #2b87bd;
  font-size: 13px;
  line-height: 22px;
  text-align: center;
}

.sd-group-body {
  position: relative;
  margin-left: 5px;
  padding: 5px 0 3px 25px;
}

.sd-group-body::before {
  content: '';
  position: absolute;
  top: 10px;
  bottom: 10px;
  left: 7px;
  border-left: 1px dashed #d3e1ea;
}

.sd-rule-item {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 42px;
}

.sd-rule-code {
  flex: none;
  min-width: 78px;
  padding: 4px 10px;
  border: 1px solid #d7e9f5;
  border-radius: 6px;
  background: #edf6fc;
  color: #2b8ec4;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 13px;
  line-height: 20px;
  text-align: center;
}

.sd-rule-name {
  min-width: 0;
  color: #374151;
  font-size: 15px;
  line-height: 24px;
}

.sd-rules-empty,
.sd-empty-text {
  color: #9ca3af;
  font-size: 14px;
}

.sd-status-row {
  border-bottom: 0;
}

.sd-status-tag {
  padding: 3px 13px;
  font-size: 12.5px;
  line-height: 20px;
}

.sd-foot {
  display: flex;
  justify-content: flex-end;
  gap: 14px;
  flex: none;
  padding: 22px 28px 24px;
}

.sd-close-btn {
  min-width: 92px;
  height: 44px;
  border-radius: 12px;
  font-size: 16px;
}

.sd-foot .btn.primary {
  background: #39a8dd;
  box-shadow: none;
}

.sd-foot .btn.primary:hover {
  background: #2698ce;
}

@media (max-width: 900px) {
  .strategy-detail-modal {
    width: calc(100vw - 28px);
  }

  .sd-head,
  .sd-foot {
    padding-left: 18px;
    padding-right: 18px;
  }

  .sd-body {
    padding: 0 18px;
  }

  .sd-row {
    grid-template-columns: 92px minmax(0, 1fr);
  }

  .sd-expand-actions {
    gap: 14px;
  }
}
</style>
