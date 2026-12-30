<template>
  <div>
    <div class="page-tabs">
      <div class="ptab" @click="backToTask">▤ 审核任务配置</div>
      <div class="ptab active">
        <span>{{ isEdit ? '编辑评审任务' : '新建评审任务' }}</span>
        <span class="x" title="关闭并返回任务列表" @click="backToTask">✕</span>
      </div>
    </div>

    <div class="card">
      <div class="nt-sec">基本信息</div>
      <div class="form-grid">
        <div class="field">
          <label>任务名称<em>*</em></label>
          <input ref="nameInput" v-model="form.name" placeholder="如：2026年第5批次项目评审" />
        </div>
        <div class="field">
          <label>评审流程</label>
          <select v-model="workflowSelection" :disabled="adopting" @change="onWorkflowChange">
            <option value="">未绑定（内置执行器）</option>
            <optgroup v-if="workflowOptions.length" label="已接入流程">
              <option v-for="item in workflowOptions" :key="item.id" :value="`wf:${item.id}`">
                {{ workflowLabel(item) }}
              </option>
            </optgroup>
            <optgroup v-if="workflowApps.length" label="工作流应用（选择后自动接入）">
              <option v-for="app in workflowApps" :key="app.appId" :value="`app:${app.appId}`">
                {{ app.name }}
              </option>
            </optgroup>
          </select>
        </div>
      </div>
      <div class="field">
        <label>任务描述</label>
        <textarea
          v-model="form.desc"
          rows="2"
          placeholder="描述本批次评审范围与重点，如：对 2026 年第 5 批次新申报项目开展 AI 辅助审核"
        ></textarea>
      </div>

      <div class="nt-sec">执行方式</div>
      <div class="nt-modes">
        <div
          v-for="mode in execModes"
          :key="mode.code"
          class="nt-mode"
          :class="{ on: form.exec === mode.code }"
          @click="form.exec = mode.code"
        >
          <b>{{ mode.name }}</b><span>{{ mode.remark }}</span>
          <span class="nt-tick">✓</span>
        </div>
      </div>

      <div v-if="form.exec === 'AUTO'" class="nt-cfg">
        <div class="form-grid">
          <div class="field">
            <label>触发事件</label>
            <input :value="fixedTriggerName" readonly style="background: #f8fafc; color: #475569" />
          </div>
          <div class="field">
            <label>触发延迟</label>
            <select v-model="form.delay">
              <option v-for="item in delayOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>最小项目数（不足不执行）</label>
            <input v-model="form.min" type="number" min="1" />
          </div>
          <div class="field">
            <label>失败重试</label>
            <select v-model="form.retry">
              <option v-for="item in retryOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
        </div>
        <p style="margin: 8px 0 0; font-size: 12px; line-height: 1.6; color: #8a94a6">
          触发事件固定为“新项目入库”，需已发布并绑定执行工作流；触发对象为本任务的项目清单。
        </p>
      </div>

      <div v-if="form.exec === 'TIMER'" class="nt-cfg">
        <div class="form-grid">
          <div class="field">
            <label>执行频率</label>
            <select v-model="form.freq">
              <option v-for="item in freqOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>执行时间</label>
            <input v-model="form.time" type="time" />
          </div>
          <div v-if="form.freq === 'WEEKLY'" class="field">
            <label>执行日（周）</label>
            <select v-model="form.week">
              <option v-for="item in weekOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div v-if="form.freq === 'MONTHLY'" class="field">
            <label>执行日（月）</label>
            <select v-model="form.day">
              <option v-for="item in dayOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div v-if="form.freq === 'CRON'" class="field">
            <label>Cron 表达式</label>
            <input v-model="form.cron" />
          </div>
          <div class="field">
            <label>生效日期</label>
            <input v-model="form.start" type="date" />
          </div>
          <div class="field">
            <label>结束日期（可留空表示长期）</label>
            <input v-model="form.end" type="date" />
          </div>
          <div class="field">
            <label>错过执行策略</label>
            <select v-model="form.miss">
              <option v-for="item in missOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
        </div>
      </div>

      <div v-if="form.exec === 'MANUAL'" class="nt-cfg"></div>

      <div class="nt-sec">项目范围</div>

      <div v-if="projMode === 'cond'">
        <div class="wz-grid">
          <label>
            <span>区划<em>*</em></span>
            <RegionSelect
              v-model="scope.regionCode"
              :fallback-label="scope.region"
              @select="onRegionSelect"
            />
          </label>
          <label>
            <span>发行申报批次 / 需求申报批次</span>
            <select v-model="scope.batch">
              <option value="">全部批次</option>
              <option v-for="item in batchOptions" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label>
            <span>项目类型</span>
            <select v-model="scope.projectType">
              <option value="">全部项目</option>
              <option v-for="item in projectTypeOptions" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label>
            <span>资金投向领域</span>
            <select v-model="scope.fundField">
              <option value="">全部投向领域</option>
              <option v-for="item in fundFieldOptions" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label>
            <span>申报单位</span>
            <select v-model="scope.unit">
              <option value="">全部单位</option>
              <option v-for="item in unitOptions" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
        </div>

        <div class="wz-cs">
          <div class="wz-cs-hd">
            <label class="wz-cs-tog">
              <input v-model="scope.sqlOn" type="checkbox" />
              <span>自定义条件（SQL）</span>
            </label>
            <span class="wz-cs-tip">勾选后可记录自定义 SQL；当前自动归集暂不解析 SQL 条件</span>
          </div>
          <div v-if="scope.sqlOn" class="wz-cs-bd">
            <textarea
              v-model="scope.sql"
              rows="4"
              spellcheck="false"
              placeholder="SELECT * FROM proj WHERE region = '城东区' AND unit = '城东开发区管委会'"
            ></textarea>
            <div class="wz-cs-ft">
              <button class="btn ghost small" @click="clearSql">清空</button>
              <button class="btn primary small" @click="applySql">应用 SQL 条件</button>
            </div>
            <div class="wz-cs-msg" :class="{ err: sqlMessage.error }">{{ sqlMessage.text }}</div>
          </div>
        </div>
      </div>

      <div v-else>
        <div class="toolbar" style="margin-bottom: 10px">
          <button class="btn primary small" @click="joinSelected">导入任务</button>
          <button class="btn ghost small" :disabled="!joinedIds.length" @click="openJoined">
            查看已加入清单
          </button>
          <button class="btn primary small" @click="importModal = true">导入</button>
          <button class="btn ghost small" style="color: #a32d2d" :disabled="!checkedIds.length" @click="askDelete">
            删除
          </button>
          <div class="wz-stat" style="margin-left: auto">
            <span>待导入 <b>{{ pendingCount }}</b> 个</span><em></em>
            <span>已加入任务 <b style="color: #0f6e56">{{ joinedIds.length }}</b> 个</span>
          </div>
        </div>
        <table class="pm-tb">
          <thead>
            <tr>
              <th style="width: 2.6%"><input type="checkbox" :checked="allChecked" @change="toggleAll" /></th>
              <th style="width: 26%">项目名称</th>
              <th style="width: 13%">项目编码</th>
              <th style="width: 7%">区划</th>
              <th style="width: 13%">申报单位</th>
              <th style="width: 14%">项目类型</th>
              <th style="width: 12%">申请金额<br /><span style="font-weight: 400; font-size: 10px">万元</span></th>
              <th style="width: 12.4%">材料完整度</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="project in projects" :key="project.id">
              <td>
                <input
                  type="checkbox"
                  :checked="checkedIds.includes(project.id)"
                  @change="toggleCheck(project.id)"
                />
              </td>
              <td>{{ project.projectName }}</td>
              <td>{{ project.projectCode }}</td>
              <td>{{ project.region }}</td>
              <td :title="project.unit">{{ project.unit }}</td>
              <td><span class="tag blue">{{ project.projectType }}</span></td>
              <td>{{ formatAmount(project.applyAmount) }}</td>
              <td>
                <div class="mat-pct">
                  <span class="tag" :class="completenessTag(project.materialCompleteness)">
                    {{ completenessText(project.materialCompleteness) }}
                  </span>
                </div>
              </td>
            </tr>
            <tr v-if="!projects.length">
              <td colspan="8" style="text-align: center; color: #9ca3af; padding: 18px">该口径下暂无项目</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="wz-foot center">
        <button class="btn ghost" @click="backToTask">取 消</button>
        <button
          v-perm="isEdit ? 'task:update' : 'task:create'"
          class="btn primary"
          :disabled="saving"
          @click="save"
        >
          {{ isEdit ? '保存修改' : '保存' }}
        </button>
      </div>
    </div>

    <template v-if="joinedDrawer">
      <div class="drawer-mask" @click="joinedDrawer = false"></div>
      <div class="drawer">
        <div class="drawer-hd">
          <div>
            <div class="dt">已加入任务的项目清单</div>
            <div class="ds">
              导入项目清单 · 共 {{ joinedProjects.length }} 个项目
            </div>
          </div>
          <div class="drawer-x" @click="joinedDrawer = false">✕</div>
        </div>
        <div class="drawer-bd">
          <table class="dr-tb">
            <thead>
              <tr>
                <th style="width: 4%">
                  <input
                    type="checkbox"
                    :checked="joinedChecked.length > 0 && joinedChecked.length === joinedProjects.length"
                    @change="toggleJoinedAll"
                  />
                </th>
                <th style="width: 6%">序号</th>
                <th>项目名称</th>
                <th style="width: 15%">项目编码</th>
                <th style="width: 9%">区划</th>
                <th style="width: 16%">申报单位</th>
                <th style="width: 12%">材料完整度</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(project, index) in joinedProjects" :key="project.id">
                <td>
                  <input
                    type="checkbox"
                    :checked="joinedChecked.includes(project.id)"
                    @change="toggleJoinedCheck(project.id)"
                  />
                </td>
                <td>{{ index + 1 }}</td>
                <td><a @click="openArchive(project.id)">{{ project.projectName }}</a></td>
                <td>{{ project.projectCode }}</td>
                <td>{{ project.region }}</td>
                <td>{{ project.unit }}</td>
                <td>
                  <span class="tag" :class="completenessTag(project.materialCompleteness)">
                    {{ completenessText(project.materialCompleteness) }}
                  </span>
                </td>
              </tr>
              <tr v-if="!joinedProjects.length">
                <td colspan="7" class="dr-empty">本任务暂无已加入的项目，关闭后可在「待导入」中重新选择加入</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="drawer-ft">
          <span>
            共 <b>{{ joinedProjects.length }}</b> 个项目 · 已选 <b>{{ joinedChecked.length }}</b> 项
          </span>
          <button
            class="btn ghost small"
            style="margin-left: auto; color: #a32d2d"
            :disabled="!joinedChecked.length"
            @click="removeJoined"
          >
            移出任务{{ joinedChecked.length ? `（${joinedChecked.length}）` : '' }}
          </button>
          <button class="btn ghost small" @click="joinedDrawer = false">关闭</button>
        </div>
      </div>
    </template>

    <ProjectImportModal v-if="importModal" @close="importModal = false" @imported="onImported" />
    <ProjectArchiveModal v-if="archiveId" :project-id="archiveId" @close="archiveId = null" />

    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">
          {{ deleteState.title }}
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d" v-html="deleteState.message"></div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="confirmDelete">
            {{ deleting ? '删除中…' : '删除' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createTask, fetchProjectOptions, fetchProjects, fetchTaskDetail, updateTask } from '@/api/task'
import {
  adoptDifyApp,
  fetchWorkflowExecutionOptions,
  type WorkflowDifyApp,
  type WorkflowItem
} from '@/api/workflow'
import { deleteProjects } from '@/api/project'
import { fetchDicts } from '@/api/system'
import ProjectArchiveModal from '@/components/ProjectArchiveModal.vue'
import ProjectImportModal from '@/components/ProjectImportModal.vue'
import RegionSelect from '@/components/RegionSelect.vue'
import { dictItems, toDictCode, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const route = useRoute()
const router = useRouter()
const isEdit = computed(() => !!route.params.id)

const nameInput = ref<HTMLInputElement | null>(null)
const saving = ref(false)
const projMode = ref<'cond' | 'import'>('cond')
const FIXED_TRIGGER_EVENT = 'PROJECT_NEW'

const form = reactive({
  name: '',
  auditTier: 'CITY',
  workflowId: null as number | null,
  desc: '',
  exec: '',
  trigger: FIXED_TRIGGER_EVENT,
  delay: '',
  min: 1,
  retry: '',
  freq: '',
  time: '02:00',
  week: '',
  day: '',
  cron: '0 0 2 * * ?',
  start: new Date().toISOString().slice(0, 10),
  end: '',
  miss: ''
})

const dicts = ref<DictMap>({})
const workflowOptions = ref<WorkflowItem[]>([])
const workflowApps = ref<WorkflowDifyApp[]>([])
const workflowSelection = ref('')
const adopting = ref(false)
const projectOptions = reactive({
  regions: [] as string[],
  units: [] as string[],
  batches: [] as string[],
  projectTypes: [] as string[],
  fundFields: [] as string[]
})

const execModes = computed(() => dictItems(dicts.value, 'task_exec_mode'))
const fixedTriggerName = computed(
  () => dictItems(dicts.value, 'task_trigger_event').find((item) => item.code === FIXED_TRIGGER_EVENT)?.name
    || '新项目入库'
)
const delayOptions = computed(() => dictItems(dicts.value, 'task_trigger_delay'))
const retryOptions = computed(() => dictItems(dicts.value, 'task_retry_policy'))
const freqOptions = computed(() => dictItems(dicts.value, 'task_exec_freq'))
const weekOptions = computed(() => dictItems(dicts.value, 'task_exec_weekday'))
const dayOptions = computed(() => dictItems(dicts.value, 'task_exec_monthday'))
const missOptions = computed(() => dictItems(dicts.value, 'task_miss_policy'))
const unitOptions = computed(() => projectOptions.units)
const batchOptions = computed(() => projectOptions.batches)
const projectTypeOptions = computed(() => projectOptions.projectTypes)
const fundFieldOptions = computed(() => projectOptions.fundFields)

const scope = reactive({
  region: '',
  regionCode: '',
  regionPath: '',
  batch: '',
  projectType: '',
  fundField: '',
  unit: '',
  sqlOn: false,
  sql: ''
})

const sqlMessage = reactive({ text: '', error: false })
const projects = ref<any[]>([])
const joinedIds = ref<number[]>([])
const checkedIds = ref<number[]>([])
const joinedDrawer = ref(false)
const importModal = ref(false)
const archiveId = ref<number | null>(null)
const deleting = ref(false)
const deleteState = reactive({
  show: false,
  title: '删除项目',
  message: ''
})

const pendingCount = computed(() => projects.value.filter((item) => !joinedIds.value.includes(item.id)).length)
const allChecked = computed(
  () => projects.value.length > 0 && checkedIds.value.length === projects.value.length
)
const joinedProjects = computed(() => projects.value.filter((item) => joinedIds.value.includes(item.id)))

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'task_exec_mode',
      'task_trigger_event',
      'task_trigger_delay',
      'task_retry_policy',
      'task_exec_freq',
      'task_exec_weekday',
      'task_exec_monthday',
      'task_miss_policy'
    ])
  } catch {
    dicts.value = {}
  }
}

/**
 * 评审流程与「工作流应用」页面同源：已接入的 Dify 流程直接可选；
 * 工作流应用侧新建、本地尚未接入的应用，选中后按需接入再绑定。
 */
async function loadWorkflows(includeId?: number | null) {
  try {
    const data = await fetchWorkflowExecutionOptions(includeId ?? undefined)
    workflowOptions.value = data.workflows || []
    workflowApps.value = data.unboundApps || []
  } catch {
    workflowOptions.value = []
    workflowApps.value = []
  }
  syncWorkflowSelection()
}

function syncWorkflowSelection() {
  workflowSelection.value = form.workflowId ? `wf:${form.workflowId}` : ''
}

async function onWorkflowChange() {
  const value = workflowSelection.value
  if (!value) {
    form.workflowId = null
    return
  }
  if (value.startsWith('wf:')) {
    form.workflowId = Number(value.slice(3))
    return
  }
  const appId = value.slice(4)
  const app = workflowApps.value.find((item) => item.appId === appId)
  adopting.value = true
  try {
    const adopted = await adoptDifyApp(appId)
    workflowOptions.value = [adopted, ...workflowOptions.value]
    workflowApps.value = workflowApps.value.filter((item) => item.appId !== appId)
    form.workflowId = adopted.id
    workflowSelection.value = `wf:${adopted.id}`
    toast(`工作流应用「${adopted.name || app?.name || ''}」已接入，可直接绑定执行`)
  } catch {
    // 请求层已提示失败原因，回退到当前已绑定值
    syncWorkflowSelection()
  } finally {
    adopting.value = false
  }
}

function workflowLabel(item: WorkflowItem) {
  if (item.stale) {
    return `${item.name}（应用已删除）`
  }
  return item.status === 'ENABLED' ? item.name : `${item.name}（未启用）`
}

async function loadProjectOptions() {
  try {
    const data = await fetchProjectOptions()
    projectOptions.regions = data.regions || []
    projectOptions.units = data.units || []
    projectOptions.batches = data.batches || []
    projectOptions.projectTypes = data.projectTypes || []
    projectOptions.fundFields = data.fundFields || []
  } catch {
    // 选项加载失败时保持空选项，页面仍可展示
  }
}

function firstCode(items: DictItem[]) {
  return items.length ? items[0].code : ''
}

/** 默认值同样取自字典，避免在页面写死枚举 */
function applyDictDefaults() {
  form.exec = form.exec || firstCode(execModes.value)
  form.trigger = FIXED_TRIGGER_EVENT
  form.delay = form.delay || firstCode(delayOptions.value)
  form.retry = form.retry || firstCode(retryOptions.value)
  form.freq = form.freq || firstCode(freqOptions.value)
  form.week = form.week || firstCode(weekOptions.value)
  form.day = form.day || firstCode(dayOptions.value)
  form.miss = form.miss || firstCode(missOptions.value)
}

function onRegionSelect(payload: { code: string; name: string; path: string } | null) {
  if (payload) {
    scope.region = payload.name
    scope.regionPath = payload.path
  } else {
    scope.region = ''
    scope.regionCode = ''
    scope.regionPath = ''
  }
}

function backToTask() {
  router.push('/task/list')
}

function formatAmount(value: number | null | undefined) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function completenessText(value: number | null | undefined) {
  return value === null || value === undefined ? '未登记' : `${value}%`
}

function completenessTag(value: number | null | undefined) {
  if (value === null || value === undefined) return 'gray'
  return value >= 100 ? 'green' : 'amber'
}

function clearSql() {
  scope.sql = ''
  sqlMessage.text = ''
  sqlMessage.error = false
}

function applySql() {
  const sql = scope.sql.trim()
  if (!sql) {
    sqlMessage.text = '请先填写 SQL 条件'
    sqlMessage.error = true
    return
  }
  if (!/^select\s/i.test(sql)) {
    sqlMessage.text = '仅支持以 SELECT 开头的查询条件'
    sqlMessage.error = true
    return
  }
  sqlMessage.error = false
  sqlMessage.text = 'SQL 条件已记录并随任务配置留存；当前自动归集按上方结构化条件匹配，启用自定义 SQL 后暂不自动追加新项目'
}

function toggleCheck(id: number) {
  const index = checkedIds.value.indexOf(id)
  if (index > -1) {
    checkedIds.value.splice(index, 1)
  } else {
    checkedIds.value.push(id)
  }
}

function toggleAll() {
  checkedIds.value = allChecked.value ? [] : projects.value.map((item) => item.id)
}

function joinSelected() {
  if (!checkedIds.value.length) {
    toast('请先勾选要加入任务的项目', 'warn')
    return
  }
  const merged = new Set([...joinedIds.value, ...checkedIds.value])
  joinedIds.value = [...merged]
  checkedIds.value = []
  toast(`已加入 ${joinedIds.value.length} 个项目`)
}

function openArchive(id: number) {
  archiveId.value = id
}

// 已加入清单：勾选移出任务（移出后回到待导入清单，可重新加入）
const joinedChecked = ref<number[]>([])

function openJoined() {
  joinedChecked.value = []
  joinedDrawer.value = true
}

function toggleJoinedCheck(id: number) {
  const index = joinedChecked.value.indexOf(id)
  if (index >= 0) {
    joinedChecked.value.splice(index, 1)
  } else {
    joinedChecked.value.push(id)
  }
}

function toggleJoinedAll() {
  joinedChecked.value =
    joinedChecked.value.length === joinedProjects.value.length ? [] : joinedProjects.value.map((item) => item.id)
}

function removeJoined() {
  if (!joinedChecked.value.length) {
    return
  }
  const removing = new Set(joinedChecked.value)
  joinedIds.value = joinedIds.value.filter((id) => !removing.has(id))
  toast(`已移出 ${removing.size} 个项目，可在待导入清单中重新加入`)
  joinedChecked.value = []
}

function askDelete() {
  if (!checkedIds.value.length) {
    toast('请先勾选要删除的项目', 'warn')
    return
  }
  deleteState.message = `确定删除选中的 <b>${checkedIds.value.length}</b> 个项目吗？删除后需重新导入。`
  deleteState.show = true
}

async function confirmDelete() {
  deleting.value = true
  try {
    const result = await deleteProjects([...checkedIds.value])
    toast(
      `已删除 ${result.deleted} 个项目${result.skipped ? `，${result.skipped} 个已被任务引用未删除` : ''}`,
      result.skipped ? 'warn' : 'ok'
    )
    checkedIds.value = []
    deleteState.show = false
    await Promise.all([loadProjects(), loadProjectOptions()])
    const ids = new Set(projects.value.map((item) => item.id))
    joinedIds.value = joinedIds.value.filter((id) => ids.has(id))
  } finally {
    deleting.value = false
  }
}

async function onImported() {
  await Promise.all([loadProjects(), loadProjectOptions()])
}

async function loadProjects() {
  const data = await fetchProjects({ pageNum: 1, pageSize: 500 })
  projects.value = data.records || []
}

async function loadDetail() {
  const detail = await fetchTaskDetail(Number(route.params.id))
  form.name = detail.name
  form.desc = detail.remark || ''
  form.exec = toDictCode(execModes.value, detail.execMode) || form.exec
  form.workflowId = detail.workflowId ?? null
  scope.batch = detail.batch || ''
  joinedIds.value = detail.projectIds || []
  projMode.value = joinedIds.value.length ? 'import' : 'cond'

  if (detail.configJson) {
    try {
      const config = JSON.parse(detail.configJson)
      form.auditTier = config.auditTier || 'CITY'
      form.exec = toDictCode(execModes.value, config.exec) || form.exec
      // 触发事件已按业务要求固定；编辑历史任务时也统一迁移为新项目入库。
      form.trigger = FIXED_TRIGGER_EVENT
      form.delay = toDictCode(delayOptions.value, config.delay) || form.delay
      form.min = config.min ?? form.min
      form.retry = toDictCode(retryOptions.value, config.retry) || form.retry
      form.freq = toDictCode(freqOptions.value, config.freq) || form.freq
      form.time = config.time ?? form.time
      form.week = toDictCode(weekOptions.value, config.week) || form.week
      form.day = toDictCode(dayOptions.value, config.day) || form.day
      form.cron = config.cron ?? form.cron
      form.start = config.start ?? form.start
      form.end = config.end ?? form.end
      form.miss = toDictCode(missOptions.value, config.miss) || form.miss
      projMode.value = config.projMode === 'import' ? 'import' : 'cond'
      Object.assign(scope, config.scope || {})
    } catch {
      // 配置解析失败时保留基础信息，不影响编辑
    }
  }
}

async function save() {
  if (!form.name.trim()) {
    toast('请填写任务名称', 'err')
    nameInput.value?.focus()
    return
  }
  if (form.workflowId) {
    const bound = workflowOptions.value.find((item) => item.id === form.workflowId)
    // 已删除应用的存量绑定可保留保存，避免用户无法修改其他字段；执行时会提示重新绑定
    if (bound && bound.status !== 'ENABLED' && !bound.stale) {
      toast(`执行工作流「${bound.name}」未启用，请先在编排页面启用后再绑定`, 'err')
      return
    }
  }

  let projectIds: number[] = []
  if (projMode.value === 'cond') {
    if (!scope.regionCode && !scope.region) {
      toast('区划为必录项，请选择区划', 'err')
      return
    }
    const data = await fetchProjects({
      region: scope.region,
      regionCode: scope.regionCode,
      batch: scope.batch,
      unit: scope.unit,
      projectType: scope.projectType,
      fundField: scope.fundField,
      pageNum: 1,
      pageSize: 500
    })
    projectIds = (data.records || []).map((item: any) => item.id)
  } else {
    projectIds = [...joinedIds.value]
    if (!projectIds.length) {
      toast('请先勾选项目并点「导入任务」', 'warn')
      return
    }
  }

  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      batch: scope.batch,
      execMode: form.exec,
      workflowId: form.workflowId,
      remark: form.desc,
      configJson: JSON.stringify({
        auditTier: form.auditTier,
        dataSource: 'MIDDLE_DB',
        exec: form.exec,
        trigger: form.trigger,
        delay: form.delay,
        min: form.min,
        retry: form.retry,
        freq: form.freq,
        time: form.time,
        week: form.week,
        day: form.day,
        cron: form.cron,
        start: form.start,
        end: form.end,
        miss: form.miss,
        projMode: projMode.value,
        scope: { ...scope }
      }),
      projectIds
    }
    if (isEdit.value) {
      await updateTask(Number(route.params.id), payload)
      toast(`任务「${form.name.trim()}」已更新`)
    } else {
      await createTask(payload)
      toast(`任务「${form.name.trim()}」已保存`)
    }
    window.setTimeout(backToTask, 300)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadDicts(), loadProjectOptions()])
  applyDictDefaults()
  await loadProjects()
  if (isEdit.value) {
    await loadDetail()
  }
  await loadWorkflows(isEdit.value ? form.workflowId : null)
})
</script>
