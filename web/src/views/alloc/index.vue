<template>
  <div class="card al-page">
    <h3>项目分配</h3>

    <div class="tabs al-tabs">
      <div class="tab" :class="{ active: activeTab === 'pending' }" @click="switchTab('pending')">
        待分配（{{ pendingTotal }}）
      </div>
      <div class="tab" :class="{ active: activeTab === 'assigned' }" @click="switchTab('assigned')">
        已分配（{{ assignedTotal }}）
      </div>
      <div class="al-acts">
        <button class="btn ghost small" :disabled="syncing" @click="fetchFromMiddleDb">
          从中间库获取项目
        </button>
        <button
          v-if="activeTab === 'pending'"
          v-perm="'alloc:assign'"
          class="btn primary small"
          @click="openRegionAssign"
        >
          按区划一键分配
        </button>
      </div>
    </div>

    <div class="toolbar al-toolbar">
      <input
        v-model="query.projectName"
        class="search"
        placeholder="项目名称"
        style="width: 170px"
        @input="scheduleSearch"
        @keyup.enter="search"
      />
      <input
        v-model="query.projectCode"
        class="search"
        placeholder="项目编码"
        style="width: 140px"
        @input="scheduleSearch"
        @keyup.enter="search"
      />
      <input
        v-model="query.region"
        class="search"
        placeholder="所在区划"
        style="width: 120px"
        @input="scheduleSearch"
        @keyup.enter="search"
      />
      <select v-model="query.status" class="filter-select" style="width: 140px" @change="search">
        <option value="">全部状态</option>
        <option v-for="item in statusOptions" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <span v-if="activeTab === 'pending'" class="al-unit">金额单位：万元</span>
    </div>

    <div v-if="selectedRows.length" class="al-progbar">
      <span class="al-sel-info">已选 <b>{{ selectedRows.length }}</b> 个项目</span>
      <a class="al-clear" @click="clearSelection">取消选择</a>
      <button
        v-perm="activeTab === 'pending' ? 'alloc:assign' : 'alloc:reassign'"
        class="btn primary small"
        @click="openSelectedAssign"
      >
        {{ activeTab === 'pending' ? '一键分配' : '批量改派' }}
      </button>
    </div>

    <table v-if="activeTab === 'pending'">
      <thead>
        <tr>
          <th class="ck-cell">
            <input type="checkbox" :checked="allPageChecked" @change="toggleAllPage" />
          </th>
          <th style="min-width: 210px">项目名称</th>
          <th style="width: 130px">项目编码</th>
          <th style="width: 82px">所在区划</th>
          <th style="width: 150px">申报单位</th>
          <th style="width: 160px">申报批次</th>
          <th style="width: 100px; text-align: right">申请金额</th>
          <th style="width: 100px">上报来源</th>
          <th style="width: 140px">上报时间</th>
          <!-- 上报时间取低层级任务最近一次 REPORT_PROVINCE 流水 -->
          <th style="width: 120px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="rowKey(row)">
          <td class="ck-cell">
            <input type="checkbox" :checked="isSelected(row)" @change="toggleRow(row)" />
          </td>
          <td>
            <b class="al-name">{{ row.projectName }}</b>
            <div class="al-task" :title="row.taskName">{{ row.taskName }}</div>
          </td>
          <td class="al-code">{{ row.projectCode || '—' }}</td>
          <td>{{ row.regionName || row.regionCode || '—' }}</td>
          <td :title="row.unit">{{ row.unit || '—' }}</td>
          <td class="al-batch" :title="row.batch">{{ row.batch || '—' }}</td>
          <td class="num amount">{{ amountText(row.applyAmount) }}</td>
          <td>{{ sourceText(row.dataSource) }}</td>
          <td class="al-time">{{ formatTime(row.sourceReportedAt) }}</td>
          <td class="al-ops">
            <a v-perm="'alloc:assign'" @click="openSingleAssign(row)">分配</a>
            <span class="sep">·</span>
            <a @click="openFlow(row)">流转记录</a>
          </td>
        </tr>
        <tr v-if="!loading && !rows.length">
          <td colspan="10" class="al-empty">暂无待分配项目</td>
        </tr>
      </tbody>
    </table>

    <table v-else>
      <thead>
        <tr>
          <th class="ck-cell">
            <input
              type="checkbox"
              :checked="allPageChecked"
              :disabled="!selectableRows.length"
              @change="toggleAllPage"
            />
          </th>
          <th style="min-width: 210px">项目名称</th>
          <th style="width: 130px">项目编码</th>
          <th style="width: 82px">所在区划</th>
          <th style="width: 92px">审核人员</th>
          <th style="width: 120px">当前节点</th>
          <th style="width: 104px">状态</th>
          <th style="width: 142px">分配时间</th>
          <th style="width: 130px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="rowKey(row)">
          <td class="ck-cell">
            <input
              type="checkbox"
              :checked="isSelected(row)"
              :disabled="!canReassign(row)"
              @change="toggleRow(row)"
            />
          </td>
          <td>
            <b class="al-name">{{ row.projectName }}</b>
            <div class="al-task" :title="row.taskName">{{ row.taskName }}</div>
          </td>
          <td class="al-code">{{ row.projectCode || '—' }}</td>
          <td>{{ row.regionName || row.regionCode || '—' }}</td>
          <td>{{ row.assigneeName || '—' }}</td>
          <td>
            <span class="al-node" :class="nodeClass(row)">
              <i></i>{{ nodeText(row) }}
            </span>
          </td>
          <td>
            <span class="tag" :class="statusTagClass(row.flowStatus)">
              {{ statusText(row.flowStatus) }}
            </span>
          </td>
          <td class="al-time">{{ formatTime(row.assignedAt) }}</td>
          <td class="al-ops">
            <template v-if="canReassign(row)">
              <a v-perm="'alloc:reassign'" @click="openReassign(row)">改派</a>
              <span class="sep">·</span>
            </template>
            <a @click="openFlow(row)">流转记录</a>
          </td>
        </tr>
        <tr v-if="!loading && !rows.length">
          <td colspan="9" class="al-empty">暂无已分配项目</td>
        </tr>
      </tbody>
    </table>

    <div class="pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s">
        每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条
      </span>
      <button class="pg-b" :disabled="query.pageNum <= 1" @click="onPage(query.pageNum - 1)">‹</button>
      <button
        v-for="page in pageList"
        :key="page"
        class="pg-b"
        :class="{ on: page === query.pageNum }"
        @click="onPage(page)"
      >
        {{ page }}
      </button>
      <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="onPage(query.pageNum + 1)">
        ›
      </button>
    </div>

    <!-- 单个/批量分配、改派 -->
    <div v-if="assignModal.show" class="modal-mask" @click.self="closeAssign">
      <div class="modal al-modal-wide">
        <div class="modal-head">
          {{ assignModal.title }}
          <span class="x" @click="closeAssign">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="assignModal.loading" class="al-modal-empty">正在加载审核人员…</div>
          <div v-else-if="!assignModal.rows.length" class="al-modal-empty">没有可分配的项目</div>
          <div v-else class="al-rv-list">
            <div v-for="item in assignModal.rows" :key="item.key" class="al-rvrow">
              <div class="al-rv-info">
                <div class="al-rvregion">
                  所在区划：<span class="rg">{{ item.regionName || item.regionCode || '—' }}</span>
                </div>
                <div class="nm" :title="item.projectName">{{ item.projectName }}</div>
                <div class="cd">{{ item.projectCode }}</div>
              </div>
              <select v-model="item.assigneeId" class="al-rv-sel">
                <option :value="undefined" disabled>选择审核人员</option>
                <option v-for="candidate in item.candidates" :key="candidate.userId" :value="candidate.userId">
                  {{ candidate.realName }}（在办 {{ candidate.activeCount ?? 0 }}）
                </option>
              </select>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeAssign">取消</button>
          <button class="btn primary" :disabled="assignModal.submitting" @click="submitRowAssign">
            确认{{ assignModal.reassign ? '改派' : '分配' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 按区划批量分配 -->
    <div v-if="regionModal.show" class="modal-mask" @click.self="closeRegion">
      <div class="modal al-modal-region">
        <div class="modal-head">
          按区划分配审核人员
          <span class="x" @click="closeRegion">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="regionModal.loading" class="al-modal-empty">正在按区划汇总待分配项目…</div>
          <table v-else class="al-rg-tbl">
            <thead>
              <tr>
                <th>区划</th>
                <th style="width: 92px">项目数</th>
                <th style="width: 230px">审核人员</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="group in regionModal.groups" :key="group.key">
                <td>{{ group.regionName || group.regionCode }}</td>
                <td class="n">{{ group.items.length }} 个</td>
                <td>
                  <select v-model="group.assigneeId" class="al-rv-sel">
                    <option :value="undefined" disabled>选择审核人员</option>
                    <option v-for="candidate in group.candidates" :key="candidate.userId" :value="candidate.userId">
                      {{ candidate.realName }}（在办 {{ candidate.activeCount ?? 0 }}）
                    </option>
                  </select>
                </td>
              </tr>
              <tr v-if="!regionModal.groups.length">
                <td colspan="3" class="al-modal-empty">当前筛选条件下没有待分配项目</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeRegion">取消</button>
          <button class="btn primary" :disabled="regionModal.submitting" @click="submitRegionAssign">
            确认分配
          </button>
        </div>
      </div>
    </div>

    <!-- 流转记录 -->
    <div v-if="flowModal.show" class="modal-mask" @click.self="closeFlow">
      <div class="modal al-modal-flow">
        <div class="modal-head">
          项目流转记录 — {{ flowModal.row?.projectName }}
          <span class="x" @click="closeFlow">✕</span>
        </div>
        <div class="modal-body">
          <div class="al-flow-meta">
            <div><label>项目编码</label><span>{{ flowModal.row?.projectCode || '—' }}</span></div>
            <div><label>所在区划</label><span>{{ flowModal.row?.regionName || '—' }}</span></div>
            <div><label>申报单位</label><span>{{ flowModal.row?.unit || '—' }}</span></div>
            <div><label>审核层级</label><span>{{ tierText(flowModal.row?.auditTier) }}</span></div>
            <div><label>当前节点</label><span>{{ nodeText(flowModal.row) }}</span></div>
            <div><label>当前状态</label><span>{{ statusText(flowModal.row?.flowStatus) }}</span></div>
            <div><label>审核人员</label><span>{{ flowModal.row?.assigneeName || '—' }}</span></div>
            <div><label>分配时间</label><span>{{ formatTime(flowModal.row?.assignedAt) }}</span></div>
            <div v-if="flowModal.row?.flowRemark"><label>流转意见</label><span>{{ flowModal.row.flowRemark }}</span></div>
          </div>
          <div class="al-flow-title">流转记录</div>
          <div v-if="flowModal.loading" class="al-modal-empty">加载中…</div>
          <div v-else-if="!flowModal.logs.length" class="al-flow-empty">暂无流转记录</div>
          <div v-else class="al-tl">
            <div v-for="log in flowModal.logs" :key="log.id" class="it">
              <div class="t">
                <span class="al-log-action">{{ actionText(log.action) }}</span>
                <span class="al-log-time">{{ formatTime(log.createTime) }}</span>
              </div>
              <div class="x">
                <span v-if="log.fromTier || log.toTier" class="al-tier-route">
                  {{ flowTierText(log.fromTier) }} → {{ flowTierText(log.toTier) }}
                </span>
                <template v-else-if="log.fromAssigneeName || log.toAssigneeName">
                  {{ log.fromAssigneeName || '—' }} → {{ log.toAssigneeName || '—' }}
                </template>
                <template v-else-if="log.action === 'PROJECT_REMOVED'">
                  {{ log.comment || '项目被移出任务清单' }}
                </template>
                <template v-else>—</template>
                <span v-if="log.taskName && log.taskId !== flowModal.row?.taskId" class="al-source-task">
                  来源任务：{{ log.taskName }}
                </span>
                <span v-if="log.operatorName" class="al-operator">操作人：{{ log.operatorName }}</span>
              </div>
              <div v-if="log.comment && log.action !== 'PROJECT_REMOVED'" class="al-comment">
                {{ log.comment }}
              </div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeFlow">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  assignProjects,
  fetchAllocPage,
  fetchFlowLogs,
  fetchReviewers,
  reassignProjects,
  type AllocProject,
  type AssignItem,
  type FlowLog,
  type ReviewerCandidate
} from '@/api/alloc'
import { pullSync } from '@/api/sync'
import { fetchDicts } from '@/api/system'
import { dictItems, dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

type TabKey = 'pending' | 'assigned'

interface AssignRow {
  key: string
  taskId: number
  projectId: number
  projectName: string
  projectCode?: string
  regionCode?: string
  regionName?: string
  auditTier?: string
  candidates: ReviewerCandidate[]
  assigneeId?: number
}

interface RegionGroup {
  key: string
  regionCode: string
  regionName: string
  auditTier: string
  items: AssignItem[]
  candidates: ReviewerCandidate[]
  assigneeId?: number
}

const activeTab = ref<TabKey>('pending')
const rows = ref<AllocProject[]>([])
const total = ref(0)
const pendingTotal = ref(0)
const assignedTotal = ref(0)
const loading = ref(false)
const syncing = ref(false)
const dicts = ref<DictMap>({})

const query = reactive({
  projectName: '',
  projectCode: '',
  region: '',
  status: '',
  pageNum: 1,
  pageSize: 10
})

const selected = reactive(new Map<string, AllocProject>())
let searchTimer: ReturnType<typeof setTimeout> | undefined

const statusOptions = computed(() => dictItems(dicts.value, 'alloc_flow_status'))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})
const TERMINAL_FLOW_STATUSES = new Set(['PROVINCE_REPORTED', 'RETURNED', 'REVIEW_DONE'])

function canReassign(row: AllocProject) {
  return row.reviewStatus !== 'DONE' && !TERMINAL_FLOW_STATUSES.has(row.flowStatus || '')
}

const selectableRows = computed(() =>
  activeTab.value === 'assigned' ? rows.value.filter(canReassign) : rows.value
)
const selectedRows = computed(() =>
  Array.from(selected.values()).filter(
    (row) => activeTab.value === 'pending' || canReassign(row)
  )
)
const currentPageKeys = computed(() => selectableRows.value.map(rowKey))
const allPageChecked = computed(() =>
  selectableRows.value.length > 0 && currentPageKeys.value.every((key) => selected.has(key))
)

const assignModal = reactive({
  show: false,
  loading: false,
  submitting: false,
  reassign: false,
  title: '',
  rows: [] as AssignRow[]
})

const regionModal = reactive({
  show: false,
  loading: false,
  submitting: false,
  groups: [] as RegionGroup[]
})

const flowModal = reactive({
  show: false,
  loading: false,
  row: null as AllocProject | null,
  logs: [] as FlowLog[]
})

function rowKey(row: AllocProject) {
  return `${row.taskId}:${row.projectId}`
}

function statusText(code?: string) {
  return code ? dictLabel(dicts.value, 'alloc_flow_status', code) : '—'
}

function actionText(code: string) {
  return dictLabel(dicts.value, 'alloc_flow_action', code) || code
}

function tierText(code?: string) {
  return dictLabel(dicts.value, 'task_audit_tier', code || 'CITY') || '地市审核'
}

function flowTierText(code?: string) {
  if (!code) return '—'
  return dictLabel(dicts.value, 'alloc_flow_node', code)
    || dictLabel(dicts.value, 'task_audit_tier', code)
    || code
}

function nodeText(row?: AllocProject | null) {
  if (!row) return '—'
  if (row.flowNode) {
    const label = dictLabel(dicts.value, 'alloc_flow_node', row.flowNode)
    if (label) return label
  }
  return tierText(row.auditTier)
}

function nodeClass(row?: AllocProject | null) {
  const status = row?.flowStatus
  if (status === 'RETURNED') return 'red'
  if (status === 'PROVINCE_REPORTED' || status === 'REVIEW_DONE') return 'green'
  if (status === 'REVIEW_PENDING') return 'orange'
  return row?.auditTier === 'PROVINCE' ? 'purple' : 'blue'
}

function sourceText(code?: string) {
  return code ? dictLabel(dicts.value, 'task_data_source', code) : '—'
}

function statusTagClass(code?: string) {
  if (code === 'REVIEW_DONE') return 'green'
  if (code === 'PROVINCE_REPORTED') return 'purple'
  if (code === 'RETURNED') return 'red'
  if (code === 'REVIEW_PENDING') return 'orange'
  return 'blue'
}

function amountText(value?: number | string) {
  if (value === null || value === undefined || value === '') return '—'
  const number = Number(value)
  return Number.isFinite(number) ? number.toLocaleString('zh-CN') : String(value)
}

function formatTime(value?: string | null) {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 19)
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'alloc_flow_status',
      'alloc_flow_action',
      'alloc_flow_node',
      'task_audit_tier',
      'task_data_source'
    ])
  } catch {
    dicts.value = {}
  }
}

async function load() {
  loading.value = true
  try {
    const data = await fetchAllocPage({
      tab: activeTab.value,
      projectName: query.projectName.trim() || undefined,
      projectCode: query.projectCode.trim() || undefined,
      region: query.region.trim() || undefined,
      status: query.status || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = data.records || []
    total.value = data.total || 0
    pendingTotal.value = data.pendingTotal || 0
    assignedTotal.value = data.assignedTotal || 0
  } finally {
    loading.value = false
  }
}

function scheduleSearch() {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    query.pageNum = 1
    load()
  }, 280)
}

function search() {
  query.pageNum = 1
  load()
}

function resetQuery() {
  query.projectName = ''
  query.projectCode = ''
  query.region = ''
  query.status = ''
  query.pageNum = 1
  load()
}

function switchTab(tab: TabKey) {
  if (activeTab.value === tab) return
  activeTab.value = tab
  query.pageNum = 1
  query.status = ''
  selected.clear()
  load()
}

function onPage(page: number) {
  if (page < 1 || page > totalPages.value) return
  query.pageNum = page
  load()
}

function isSelected(row: AllocProject) {
  return selected.has(rowKey(row))
}

function toggleRow(row: AllocProject) {
  const key = rowKey(row)
  if (selected.has(key)) {
    selected.delete(key)
  } else {
    selected.set(key, row)
  }
}

function toggleAllPage(event: Event) {
  const checked = (event.target as HTMLInputElement).checked
  selectableRows.value.forEach((row) => {
    const key = rowKey(row)
    if (checked) {
      selected.set(key, row)
    } else {
      selected.delete(key)
    }
  })
}

function clearSelection() {
  selected.clear()
}

function toAssignItem(row: AllocProject): AssignItem {
  return { taskId: row.taskId, projectId: row.projectId }
}

async function loadCandidates(row: AllocProject): Promise<ReviewerCandidate[]> {
  if (!row.regionCode) return []
  return fetchReviewers({
    taskId: row.taskId,
    projectId: row.projectId,
    regionCode: row.regionCode,
    tier: row.auditTier || 'CITY'
  })
}

async function buildAssignRows(projectRows: AllocProject[]): Promise<AssignRow[]> {
  const cache = new Map<string, ReviewerCandidate[]>()
  const result: AssignRow[] = []
  for (const row of projectRows) {
    const cacheKey = `${row.auditTier || 'CITY'}:${row.regionCode || ''}`
    let candidates = cache.get(cacheKey)
    if (!candidates) {
      candidates = await loadCandidates(row)
      cache.set(cacheKey, candidates)
    }
    const suggested = candidates[0]?.userId
    result.push({
      key: rowKey(row),
      taskId: row.taskId,
      projectId: row.projectId,
      projectName: row.projectName || '',
      projectCode: row.projectCode,
      regionCode: row.regionCode,
      regionName: row.regionName,
      auditTier: row.auditTier,
      candidates,
      assigneeId: row.assigneeId || suggested
    })
  }
  return result
}

async function openSingleAssign(row: AllocProject) {
  await openRowModal([row], false)
}

async function openReassign(row: AllocProject) {
  await openRowModal([row], true)
}

async function openSelectedAssign() {
  const list = selectedRows.value
  if (!list.length) {
    toast('请先选择项目', 'warn')
    return
  }
  await openRowModal(list, activeTab.value === 'assigned')
}

async function openRowModal(projectRows: AllocProject[], reassign: boolean) {
  assignModal.show = true
  assignModal.loading = true
  assignModal.reassign = reassign
  assignModal.title = `${reassign ? '改派' : '分配'}项目至审核人员`
  assignModal.rows = []
  try {
    assignModal.rows = await buildAssignRows(projectRows)
  } finally {
    assignModal.loading = false
  }
}

function closeAssign() {
  if (assignModal.submitting) return
  assignModal.show = false
}

async function submitRowAssign() {
  const missing = assignModal.rows.find((item) => !item.assigneeId)
  if (missing) {
    toast(`请为「${missing.projectName}」选择审核人员`, 'warn')
    return
  }
  assignModal.submitting = true
  try {
    const groups = new Map<number, AssignRow[]>()
    assignModal.rows.forEach((item) => {
      const assigneeId = item.assigneeId as number
      groups.set(assigneeId, [...(groups.get(assigneeId) || []), item])
    })
    let count = 0
    for (const [assigneeId, list] of groups) {
      const payload = {
        items: list.map((item) => ({ taskId: item.taskId, projectId: item.projectId })),
        assigneeId,
        assignType: 'SINGLE' as const
      }
      count += assignModal.reassign
        ? await reassignProjects(payload)
        : await assignProjects(payload)
    }
    toast(`已${assignModal.reassign ? '改派' : '分配'} ${count} 个项目`)
    assignModal.show = false
    selected.clear()
    await load()
  } finally {
    assignModal.submitting = false
  }
}

async function openRegionAssign() {
  regionModal.show = true
  regionModal.loading = true
  regionModal.groups = []
  try {
    const all = await fetchAllocPage({
      tab: 'pending',
      projectName: query.projectName.trim() || undefined,
      projectCode: query.projectCode.trim() || undefined,
      region: query.region.trim() || undefined,
      status: query.status || undefined,
      pageNum: 1,
      pageSize: 1000
    })
    const groupMap = new Map<string, RegionGroup>()
    for (const row of all.records || []) {
      const tier = row.auditTier || 'CITY'
      const regionCode = row.regionCode || 'UNKNOWN'
      const key = `${tier}:${regionCode}`
      let group = groupMap.get(key)
      if (!group) {
        group = {
          key,
          regionCode: row.regionCode || '',
          regionName: row.regionName || '未识别区划',
          auditTier: tier,
          items: [],
          candidates: [],
          assigneeId: undefined
        }
        groupMap.set(key, group)
      }
      group.items.push(toAssignItem(row))
    }

    const groups = Array.from(groupMap.values())
    const candidateCache = new Map<string, ReviewerCandidate[]>()
    for (const group of groups) {
      if (!group.regionCode) continue
      const cacheKey = `${group.auditTier}:${group.regionCode}`
      let candidates = candidateCache.get(cacheKey)
      if (!candidates) {
        candidates = await fetchReviewers({
          regionCode: group.regionCode,
          tier: group.auditTier
        })
        candidateCache.set(cacheKey, candidates)
      }
      group.candidates = candidates
      group.assigneeId = candidates[0]?.userId
    }
    regionModal.groups = groups
  } finally {
    regionModal.loading = false
  }
}

function closeRegion() {
  if (regionModal.submitting) return
  regionModal.show = false
}

async function submitRegionAssign() {
  const missing = regionModal.groups.find((group) => !group.assigneeId)
  if (missing) {
    toast(`请为「${missing.regionName}」选择审核人员`, 'warn')
    return
  }
  regionModal.submitting = true
  try {
    let count = 0
    for (const group of regionModal.groups) {
      if (!group.items.length || !group.assigneeId) continue
      count += await assignProjects({
        items: group.items,
        assigneeId: group.assigneeId,
        assignType: 'REGION'
      })
    }
    toast(`已按区划分配 ${count} 个项目`)
    regionModal.show = false
    selected.clear()
    await load()
  } finally {
    regionModal.submitting = false
  }
}

async function openFlow(row: AllocProject) {
  flowModal.show = true
  flowModal.loading = true
  flowModal.row = row
  flowModal.logs = []
  try {
    flowModal.logs = await fetchFlowLogs(row.taskId, row.projectId)
  } finally {
    flowModal.loading = false
  }
}

function closeFlow() {
  flowModal.show = false
}

async function fetchFromMiddleDb() {
  syncing.value = true
  try {
    const result = await pullSync()
    toast(result?.message || '中间库同步已触发，请稍后查看同步日志')
    query.pageNum = 1
    await load()
  } finally {
    syncing.value = false
  }
}

onMounted(async () => {
  await loadDicts()
  await load()
})

onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})
</script>

<style scoped>
.al-tabs {
  align-items: center;
}

.al-acts {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

.al-toolbar .search {
  width: auto;
}

.al-unit {
  margin-left: auto;
  font-size: 12px;
  color: #9ca3af;
  white-space: nowrap;
}

.ck-cell {
  width: 34px;
  text-align: center;
}

.ck-cell input {
  width: 14px;
  height: 14px;
}

.al-name {
  font-weight: 500;
  color: #1f2937;
}

.al-task {
  margin-top: 3px;
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11px;
  color: #9ca3af;
}

.al-code,
.al-batch,
.al-time {
  font-size: 11.5px;
  color: #4b5563;
  white-space: nowrap;
}

.al-time {
  color: #6b7280;
}

.amount {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.al-ops {
  white-space: nowrap;
}

.al-ops .sep {
  color: #c4ccd6;
  margin: 0 2px;
}

.al-empty {
  text-align: center;
  color: #9ca3af;
  padding: 26px;
  font-size: 12.5px;
}

.al-progbar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  margin: 0 0 10px;
  background: #f5f9fd;
  border: 1px solid #e1edf7;
  border-radius: 8px;
  font-size: 12.5px;
  color: #4b5563;
}

.al-sel-info b {
  color: #155f8c;
}

.al-clear {
  cursor: pointer;
  color: #6b7280;
}

.al-progbar .btn {
  margin-left: auto;
}

.al-node {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  white-space: nowrap;
}

.al-node i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.al-node.blue {
  color: #155f8c;
}

.al-node.purple {
  color: #534ab7;
}

.modal-wide {
  width: 720px;
  max-width: calc(100vw - 40px);
}

.al-modal-region {
  width: 560px;
  max-width: calc(100vw - 40px);
}

.al-modal-flow {
  width: 680px;
  max-width: calc(100vw - 40px);
}

.al-rv-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 52vh;
  overflow: auto;
}

.al-rvrow {
  display: flex;
  align-items: center;
  gap: 14px;
  justify-content: space-between;
  padding: 10px 12px;
  border: 1px solid #e5eaf1;
  border-radius: 8px;
}

.al-rv-info {
  min-width: 0;
  flex: 1;
}

.al-rvregion {
  font-size: 12px;
  color: #4b5563;
  margin-bottom: 4px;
}

.al-rvregion .rg {
  color: #155f8c;
  font-weight: 600;
}

.al-rv-info .nm {
  font-size: 13px;
  color: #1f2937;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.al-rv-info .cd {
  margin-top: 2px;
  font-size: 11px;
  color: #9ca3af;
}

.al-rv-sel {
  width: 210px;
  flex: none;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 7px;
  padding: 0 10px;
  font-size: 12.5px;
  background: #fff;
}

.al-rg-tbl {
  width: 100%;
  border-collapse: collapse;
}

.al-rg-tbl th {
  background: #f8fafc;
  font-size: 12px;
  color: #6b7280;
  font-weight: 500;
  padding: 9px 10px;
  border-bottom: 1px solid #e8edf3;
  text-align: left;
}

.al-rg-tbl td {
  padding: 10px;
  border-bottom: 1px solid #eef2f6;
  font-size: 12.5px;
  color: #374151;
}

.al-rg-tbl .n {
  text-align: left;
  color: #155f8c;
}

.al-modal-empty {
  padding: 26px 12px;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}

.al-flow-meta {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px 18px;
  padding: 10px 12px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.al-flow-meta > div {
  display: flex;
  gap: 8px;
  font-size: 12.5px;
  line-height: 1.8;
  min-width: 0;
}

.al-flow-meta label {
  width: 72px;
  flex: none;
  color: #9ca3af;
}

.al-flow-meta span {
  color: #374151;
}

.al-flow-title {
  margin: 14px 0 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #374151;
}

.al-flow-empty {
  padding: 20px;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}

.al-tl {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.al-tl .it {
  position: relative;
  padding-left: 16px;
  border-left: 2px solid #dbe7f1;
}

.al-tl .it::before {
  content: '';
  position: absolute;
  left: -5px;
  top: 3px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #39a8dd;
}

.al-tl .t {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
}

.al-log-action {
  color: #155f8c;
  font-weight: 600;
}

.al-log-time {
  color: #9ca3af;
  font-size: 11px;
}

.al-tl .x {
  margin-top: 3px;
  font-size: 12px;
  color: #4b5563;
}

.al-tier-route {
  color: #374151;
  font-weight: 500;
}

.al-source-task {
  margin-left: 10px;
  color: #6b7280;
}

.al-operator {
  margin-left: 10px;
  color: #9ca3af;
}

.al-comment {
  margin-top: 3px;
  font-size: 12px;
  color: #6b7280;
}

@media (max-width: 900px) {
  .al-tabs {
    flex-wrap: wrap;
  }

  .al-acts {
    margin-left: 0;
    width: 100%;
  }

  .al-toolbar .search,
  .al-toolbar select {
    width: 100% !important;
  }

  .al-unit {
    margin-left: 0;
    width: 100%;
  }

  .al-rvrow {
    flex-direction: column;
    align-items: stretch;
  }

  .al-rv-sel {
    width: 100%;
  }

  .al-flow-meta {
    grid-template-columns: 1fr;
  }
}
</style>
