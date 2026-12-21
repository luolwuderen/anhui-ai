<template>
  <div class="card">
    <div class="stat-row" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ stats.total }}</div>
        <div class="lbl">试点批次</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.running }}</div>
        <div class="lbl">运行中</div>
      </div>
      <div class="stat green">
        <div class="num">{{ stats.completed }}</div>
        <div class="lbl">已完成</div>
      </div>
      <div class="stat">
        <div class="num">{{ rateText(stats.avgConsistency) }}</div>
        <div class="lbl">平均抽检一致率</div>
      </div>
      <div class="stat amber">
        <div class="num">{{ seconds(stats.avgDuration) }}</div>
        <div class="lbl">平均单项目耗时</div>
      </div>
    </div>

    <div class="sec-title" style="margin: 16px 0 10px">试点批次</div>
    <div class="rpt-filters">
      <input
        v-model="query.keyword"
        class="search"
        style="width: 220px"
        placeholder="按批次编号 / 名称 / 任务检索"
        @keyup.enter="search"
      />
      <select v-model="query.status" @change="search">
        <option value="">全部状态</option>
        <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button v-perm="'pilot:create'" class="btn primary small" style="margin-left: auto" @click="openCreate">
        ＋ 新建试点批次
      </button>
    </div>

    <table class="rpt-tb">
      <thead>
        <tr>
          <th style="width: 150px">批次编号</th>
          <th>批次名称</th>
          <th style="width: 88px">状态</th>
          <th style="width: 66px">项目数</th>
          <th style="width: 186px">审核结果</th>
          <th style="width: 96px">平均耗时</th>
          <th style="width: 76px">P95</th>
          <th style="width: 96px">吞吐</th>
          <th style="width: 78px">一致率</th>
          <th style="width: 168px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td class="rpt-no">{{ row.batchNo }}</td>
          <td class="rpt-proj">
            <b>{{ row.name }}</b>
            <span>{{ row.taskName }}</span>
          </td>
          <td>
            <span class="tag" :class="dictTag('pilot_status', row.status)">
              {{ dictLabelOf('pilot_status', row.status) }}
            </span>
          </td>
          <td>{{ row.projectCount }}</td>
          <td class="pilot-result">
            <span class="tag green">通过 {{ row.passCount }}</span>
            <span class="tag red">不通过 {{ row.failCount }}</span>
            <span class="tag amber">依据不足 {{ row.insufficientCount }}</span>
          </td>
          <td>{{ seconds(row.avgDuration) }}</td>
          <td>{{ seconds(row.p95Duration) }}</td>
          <td>{{ throughput(row.throughput) }}</td>
          <td>
            <span :class="rateClass(row.consistencyRate)">{{ rateText(row.consistencyRate) }}</span>
          </td>
          <td class="op">
            <a @click="openDetail(row)">查看</a>
            <a v-if="row.status === 'DRAFT'" v-perm="'pilot:start'" @click="start(row)">启动</a>
            <a v-perm="'pilot:report'" @click="downloadReport(row)">报告</a>
            <a v-perm="'pilot:config'" @click="downloadConfig(row)">配置</a>
          </td>
        </tr>
        <tr v-if="!rows.length">
          <td colspan="10" class="rpt-empty">暂无试点批次，可新建试点批次后启动运行</td>
        </tr>
      </tbody>
    </table>

    <div class="pager" style="margin-top: 10px">
      <span class="pg-t">共 {{ total }} 条 · 第 {{ query.pageNum }}/{{ pages }} 页</span>
      <span class="pg-s">
        每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条
      </span>
      <span style="display: inline-flex; align-items: center; gap: 4px">
        <button class="pg-b" :disabled="query.pageNum <= 1" @click="go(query.pageNum - 1)">‹</button>
        <button
          v-for="p in pageButtons"
          :key="p"
          class="pg-b"
          :class="{ on: p === query.pageNum }"
          @click="go(p)"
        >
          {{ p }}
        </button>
        <button class="pg-b" :disabled="query.pageNum >= pages" @click="go(query.pageNum + 1)">›</button>
      </span>
    </div>
  </div>

  <!-- 试点批次详情 -->
  <div v-if="detail.open" class="rpt-mask" @click.self="detail.open = false">
    <div class="rpt-drawer">
      <div class="rpt-drawer-hd">
        <div>
          <div class="t">试点批次详情 — {{ detail.data?.batch?.name }}</div>
          <div class="s">
            {{ detail.data?.batch?.batchNo }} · {{ dictLabelOf('pilot_status', detail.data?.batch?.status) }} ·
            关联任务 {{ detail.data?.batch?.taskName }} · 第 {{ detail.data?.batch?.roundNo || '—' }} 轮
          </div>
        </div>
        <div class="rpt-x" title="关闭" @click="detail.open = false">✕</div>
      </div>
      <div class="rpt-drawer-bd">
        <div v-if="detail.loading" style="text-align: center; color: #6b7280; padding: 60px 0">批次加载中…</div>
        <template v-else-if="detail.data">
          <div class="stat-row" style="margin-bottom: 16px">
            <div class="stat">
              <div class="num">{{ detail.data?.batch?.projectCount }}</div>
              <div class="lbl">试点项目数</div>
            </div>
            <div class="stat">
              <div class="num">{{ seconds(detail.data?.batch?.avgDuration) }}</div>
              <div class="lbl">平均单项目耗时</div>
            </div>
            <div class="stat">
              <div class="num">{{ seconds(detail.data?.batch?.p95Duration) }}</div>
              <div class="lbl">P95 单项目耗时</div>
            </div>
            <div class="stat">
              <div class="num">{{ throughput(detail.data?.batch?.throughput) }}</div>
              <div class="lbl">处理吞吐</div>
            </div>
            <div class="stat green">
              <div class="num">{{ rateText(detail.data?.batch?.consistencyRate) }}</div>
              <div class="lbl">抽检一致率（目标 ≥90%）</div>
            </div>
          </div>

          <div class="pilot-panel">
            <div class="sec-title" style="margin-bottom: 8px">项目运行结果</div>
            <table class="pilot-tb">
              <thead>
                <tr>
                  <th>项目名称</th>
                  <th style="width: 128px">项目编码</th>
                  <th style="width: 152px">申报单位</th>
                  <th style="width: 86px">审核结论</th>
                  <th style="width: 72px">风险</th>
                  <th style="width: 86px">复核状态</th>
                  <th style="width: 72px">审核项</th>
                  <th style="width: 76px">耗时</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="project in detail.data?.projects || []" :key="project.id">
                  <td>{{ project.projectName }}</td>
                  <td>{{ project.projectCode }}</td>
                  <td>{{ project.unit }}</td>
                  <td>
                    <span class="tag" :class="conclusionTag(project.status)">
                      {{ conclusionLabel(project.status) }}
                    </span>
                  </td>
                  <td>{{ riskLabel(project.riskLevel) }}</td>
                  <td>{{ reviewLabel(project.reviewStatus) }}</td>
                  <td>{{ project.itemTotal ?? '—' }}</td>
                  <td>{{ seconds(project.duration) }}</td>
                </tr>
                <tr v-if="!(detail.data?.projects || []).length">
                  <td colspan="8" class="rpt-empty">本批次暂无项目结果</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="pilot-panel">
            <div class="sec-title" style="display: flex; align-items: center; margin-bottom: 8px">
              <span>最近抽检结论</span>
              <span style="margin-left: auto; font-size: 12px; color: #185fa5; cursor: pointer" @click="goToSamples(detail.data.batch.id)">
                前往质量抽检 ›
              </span>
            </div>
            <table class="pilot-tb">
              <thead>
                <tr>
                  <th style="width: 116px">抽检编号</th>
                  <th>项目</th>
                  <th>审核项</th>
                  <th style="width: 76px">AI 结论</th>
                  <th style="width: 76px">人工结论</th>
                  <th style="width: 66px">一致性</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="sample in detail.data?.samples || []" :key="sample.id">
                  <td>{{ sample.sampleNo }}</td>
                  <td>{{ sample.projectName }}</td>
                  <td>{{ sample.dim }}</td>
                  <td>{{ conclusionLabel(sample.aiConclusion) }}</td>
                  <td>{{ conclusionLabel(sample.humanConclusion) }}</td>
                  <td>
                    <span class="tag" :class="sample.consistent === 1 ? 'green' : 'red'">
                      {{ sample.consistent === 1 ? '一致' : '不一致' }}
                    </span>
                  </td>
                </tr>
                <tr v-if="!(detail.data?.samples || []).length">
                  <td colspan="6" class="rpt-empty">暂无抽检记录</td>
                </tr>
              </tbody>
            </table>
            <div class="pilot-tip">
              抽检 {{ detail.data?.sampleStats?.total ?? 0 }} 条，一致
              {{ detail.data?.sampleStats?.consistent ?? 0 }} 条，不一致
              {{ detail.data?.sampleStats?.inconsistent ?? 0 }} 条，一致率
              {{ rateText(detail.data?.sampleStats?.rate) }}。
            </div>
          </div>
        </template>
      </div>
      <div class="rpt-drawer-ft">
        <span class="hint">
          试点负责人 {{ detail.data?.batch?.operator || '—' }} · 启动
          {{ shortTime(detail.data?.batch?.startTime) }} · 完成 {{ shortTime(detail.data?.batch?.endTime) }}
        </span>
        <span style="margin-left: auto; display: flex; gap: 8px">
          <button v-perm="'pilot:report'" class="dbtn primary" @click="downloadReport(detail.data?.batch)">
            ⬇ 试点报告
          </button>
          <button v-perm="'pilot:config'" class="dbtn" @click="downloadConfig(detail.data?.batch)">
            ⚙ 配置资产
          </button>
          <button class="dbtn" @click="detail.open = false">关闭</button>
        </span>
      </div>
    </div>
  </div>

  <!-- 新建试点批次 -->
  <div v-if="create.open" class="rpt-mask" @click.self="create.open = false">
    <div class="rpt-modal">
      <div class="rpt-modal-hd">
        <span class="t">新建试点批次</span>
        <span class="rpt-x" style="margin-left: auto" @click="create.open = false">✕</span>
      </div>
      <div class="rpt-modal-bd">
        <div class="field">
          <label>批次名称<em>*</em></label>
          <input v-model="create.form.name" placeholder="如：2026 年第四批次试点运行" maxlength="160" />
        </div>
        <div class="form-grid">
          <div class="field">
            <label>申报批次</label>
            <input v-model="create.form.batchName" placeholder="留空则沿用任务批次" />
          </div>
          <div class="field">
            <label>关联任务<em>*</em></label>
            <select v-model.number="create.form.taskId" @change="onTaskChange">
              <option :value="0">请选择已发布任务</option>
              <option v-for="task in create.tasks" :key="task.taskId" :value="task.taskId">
                {{ task.taskName }}（{{ task.projectCount }} 个项目）
              </option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>项目范围<em>*</em></label>
          <div v-if="!currentTask" class="pilot-empty">请选择关联任务后选择试点项目</div>
          <div v-else class="pilot-proj-picker">
            <label
              v-for="project in currentTask.projects"
              :key="project.id"
              class="pilot-proj"
              :class="{ on: create.form.projectIds.includes(project.id) }"
            >
              <input v-model="create.form.projectIds" type="checkbox" :value="project.id" />
              <span>
                <b>{{ project.projectName }}</b>
                <i>{{ project.projectCode }} · {{ project.unit }}</i>
              </span>
            </label>
            <div class="pilot-proj-all">
              <a @click="selectAllProjects">全选</a>
              <a @click="create.form.projectIds = []">清空</a>
              <span>已选 {{ create.form.projectIds.length }} / {{ currentTask.projects.length }}</span>
            </div>
          </div>
        </div>
        <div class="field">
          <label>试点说明</label>
          <textarea
            v-model="create.form.remark"
            rows="2"
            placeholder="说明本批次试点范围、验证目标与关注环节"
          ></textarea>
        </div>
      </div>
      <div class="rpt-modal-ft">
        <button class="btn ghost small" @click="create.open = false">取消</button>
        <button class="btn primary small" :disabled="create.submitting" @click="submitCreate">创建批次</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import {
  createPilotBatch,
  downloadPilotConfig,
  downloadPilotReport,
  fetchPilotBatch,
  fetchPilotBatches,
  fetchPilotStats,
  fetchPilotTaskOptions,
  startPilotBatch
} from '@/api/pilot'

const router = useRouter()
const stats = reactive({
  total: 0,
  running: 0,
  completed: 0,
  avgConsistency: null as number | null,
  avgDuration: null as number | null
})
const rows = ref<any[]>([])
const total = ref(0)
const dicts = ref<DictMap>({})
const query = reactive({ keyword: '', status: '', pageNum: 1, pageSize: 10 })

const detail = reactive({ open: false, loading: false, data: null as any })

const create = reactive({
  open: false,
  submitting: false,
  tasks: [] as any[],
  form: { name: '', batchName: '', taskId: 0, projectIds: [] as number[], remark: '' }
})

const statusOptions = computed(() => dictItems(dicts.value, 'pilot_status'))
const currentTask = computed(() => create.tasks.find((task) => task.taskId === create.form.taskId) || null)
const pages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageButtons = computed(() => {
  const list: number[] = []
  const start = Math.max(1, query.pageNum - 2)
  const end = Math.min(pages.value, start + 4)
  for (let i = start; i <= end; i++) {
    list.push(i)
  }
  return list
})

function dictLabelOf(typeCode: string, code?: string | null) {
  if (!code) {
    return '—'
  }
  const hit = dictItems(dicts.value, typeCode).find((item) => item.code === code)
  return hit ? hit.name : code
}

function dictTag(typeCode: string, code?: string | null) {
  const hit = dictItems(dicts.value, typeCode).find((item) => item.code === code)
  const color = hit?.remark || ''
  return ['green', 'red', 'amber', 'gray', 'blue', 'purple'].includes(color) ? color : ''
}

function conclusionLabel(code?: string | null) {
  return dictLabelOf('report_conclusion', code)
}

function conclusionTag(code?: string | null) {
  return dictTag('report_conclusion', code)
}

function riskLabel(code?: string | null) {
  if (code === 'HIGH') {
    return '高'
  }
  if (code === 'MID') {
    return '中'
  }
  if (code === 'LOW') {
    return '低'
  }
  return '—'
}

function reviewLabel(code?: string | null) {
  if (code === 'DONE') {
    return '已复核'
  }
  if (code === 'DOING') {
    return '复核中'
  }
  if (code === 'PENDING') {
    return '待复核'
  }
  return '—'
}

function seconds(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  const num = Number(value)
  if (!Number.isFinite(num)) {
    return '—'
  }
  return `${num % 1 === 0 ? num : num.toFixed(1)} 秒`
}

function throughput(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  return `${Number(value)} 项目/时`
}

function rateText(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  return `${Number(value)}%`
}

function rateClass(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return 'pilot-rate'
  }
  return Number(value) >= 90 ? 'pilot-rate ok' : 'pilot-rate bad'
}

function shortTime(value?: string | null) {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(5, 16)
}

async function loadStats() {
  const data = await fetchPilotStats()
  Object.assign(stats, {
    total: data.total || 0,
    running: data.running || 0,
    completed: data.completed || 0,
    avgConsistency: data.avgConsistency ?? null,
    avgDuration: data.avgDuration ?? null
  })
}

async function loadList() {
  const data = await fetchPilotBatches({
    keyword: query.keyword || undefined,
    status: query.status || undefined,
    pageNum: query.pageNum,
    pageSize: query.pageSize
  })
  rows.value = data.records || []
  total.value = data.total || 0
}

async function load() {
  await Promise.all([loadStats(), loadList()])
}

function search() {
  query.pageNum = 1
  loadList()
}

function resetQuery() {
  Object.assign(query, { keyword: '', status: '', pageNum: 1 })
  loadList()
}

function go(page: number) {
  const target = Math.min(pages.value, Math.max(1, page))
  if (target === query.pageNum) {
    return
  }
  query.pageNum = target
  loadList()
}

async function openDetail(row: any) {
  detail.open = true
  detail.loading = true
  detail.data = null
  try {
    detail.data = await fetchPilotBatch(row.id)
  } finally {
    detail.loading = false
  }
}

async function start(row: any) {
  try {
    await ElMessageBox.confirm(
      `启动后将按关联任务执行全部项目审核，执行结果与指标将回填至本试点批次。`,
      `确认启动「${row.name}」？`,
      { confirmButtonText: '启动试点', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  await startPilotBatch(row.id)
  toast('试点批次已启动，项目执行中')
  await load()
}

async function openCreate() {
  create.form = { name: '', batchName: '', taskId: 0, projectIds: [], remark: '' }
  create.open = true
  if (!create.tasks.length) {
    create.tasks = await fetchPilotTaskOptions()
  }
}

function onTaskChange() {
  const task = currentTask.value
  if (!task) {
    create.form.projectIds = []
    return
  }
  create.form.projectIds = task.projects.map((project: any) => project.id)
  if (!create.form.name.trim()) {
    create.form.name = `试点批次 · ${task.taskName}`
  }
  if (!create.form.batchName) {
    create.form.batchName = task.batch || ''
  }
}

function selectAllProjects() {
  create.form.projectIds = (currentTask.value?.projects || []).map((project: any) => project.id)
}

async function submitCreate() {
  if (!create.form.name.trim()) {
    toast('请填写批次名称', 'err')
    return
  }
  if (!create.form.taskId) {
    toast('请选择关联任务', 'err')
    return
  }
  if (!create.form.projectIds.length) {
    toast('请至少选择一个试点项目', 'err')
    return
  }
  create.submitting = true
  try {
    await createPilotBatch({
      name: create.form.name.trim(),
      batchName: create.form.batchName.trim() || undefined,
      taskId: create.form.taskId,
      projectIds: create.form.projectIds,
      remark: create.form.remark.trim() || undefined
    })
    create.open = false
    toast('试点批次已创建，可点击启动')
    await load()
  } finally {
    create.submitting = false
  }
}

async function downloadReport(row: any) {
  if (!row) {
    return
  }
  const blob = await downloadPilotReport(row.id)
  saveBlob(blob, `${row.batchNo}-试点运行报告.doc`)
  toast('试点运行报告已开始下载')
}

async function downloadConfig(row: any) {
  if (!row) {
    return
  }
  const blob = await downloadPilotConfig(row.id)
  saveBlob(blob, `${row.batchNo}-配置资产.json`)
  toast('配置资产已导出（任务 / 规则 / 指标 / 模板）')
}

function saveBlob(blob: Blob, fileName: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
}

function goToSamples(batchId: number) {
  detail.open = false
  router.push({ path: '/pilot/sample', query: { batchId: String(batchId) } })
}

onMounted(async () => {
  dicts.value = await fetchDicts(['pilot_status', 'report_conclusion'])
  await load()
})
</script>
