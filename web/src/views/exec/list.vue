<template>
  <div class="card">
    <h3>任务执行监控</h3>

    <div class="toolbar">
      <input
        v-model="query.keyword"
        class="search"
        placeholder="按任务名称搜索"
        @keyup.enter="search"
      />
      <select v-model="query.publishStatus" class="ex-sel" @change="search">
        <option value="">全部发布状态</option>
        <option v-for="item in publishOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <select v-model="query.execStatus" class="ex-sel" @change="search">
        <option value="">全部执行状态</option>
        <option v-for="item in execOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <button class="btn ghost small" @click="search">查询</button>
    </div>

    <div class="tb-scroll exec-table-scroll">
      <table id="exec-tb">
        <colgroup>
          <col style="width: 140px" />
          <col style="width: 54px" />
          <col style="width: 44px" />
          <col style="width: 62px" />
          <col style="width: 68px" />
          <col style="width: 118px" />
          <col class="col-time" style="width: 84px" />
          <col class="col-time" style="width: 84px" />
          <col style="width: 48px" />
          <col style="width: 54px" />
          <col span="6" style="width: 44px" />
          <col class="col-actions" style="width: 76px" />
        </colgroup>
        <thead>
        <tr>
          <th rowspan="2">任务名称</th>
          <th rowspan="2">区划</th>
          <th rowspan="2">项目数</th>
          <th rowspan="2">执行方式</th>
          <th rowspan="2">发布状态</th>
          <th rowspan="2" title="执行进度：以最近一轮已产出审核结果的项目占比计算">执行进度</th>
          <th rowspan="2" class="col-time">开始时间</th>
          <th rowspan="2" class="col-time">结束时间</th>
          <th rowspan="2">耗时</th>
          <th rowspan="2">当前轮次</th>
          <th colspan="3" style="text-align: center">上轮结果</th>
          <th colspan="3" style="text-align: center">人工复核情况</th>
          <th rowspan="2" class="col-actions">操作</th>
        </tr>
        <tr>
          <th class="sub">建议通过</th>
          <th class="sub">建议不通过</th>
          <th class="sub">依据不足</th>
          <th class="sub">未复核</th>
          <th class="sub">复核中</th>
          <th class="sub">已复核</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.taskId">
          <td><b style="font-weight: 500">{{ row.name }}</b></td>
          <td>{{ row.region || '—' }}</td>
          <td>{{ row.projectCount ?? 0 }}</td>
          <td>{{ modeText(row.execMode) }}</td>
          <td>
            <span class="tag" :class="publishTag(row.publishStatus)">{{ publishText(row.publishStatus) }}</span>
          </td>
          <td>
            <div class="exec-prog">
              <div class="progress"><i :style="{ width: `${progressPercent(row)}%` }"></i></div>
              <span class="exec-pct">{{ progressPercent(row) }}%</span>
            </div>
            <span class="exec-status-tag tag" :class="execTag(row.execStatus)">
              {{ execText(row.execStatus) }}
            </span>
          </td>
          <td class="time-cell">
            <template v-if="row.startTime">
              <span class="time-date">{{ datePart(row.startTime) }}</span>
              <span class="time-clock">{{ timePart(row.startTime) }}</span>
            </template>
            <template v-else>—</template>
          </td>
          <td class="time-cell">
            <template v-if="row.endTime">
              <span class="time-date">{{ datePart(row.endTime) }}</span>
              <span class="time-clock">{{ timePart(row.endTime) }}</span>
            </template>
            <template v-else>—</template>
          </td>
          <td>
            <span :class="durationClass(row)">{{ durationText(row) }}</span>
          </td>
          <td>{{ row.roundNo ? `第${row.roundNo}轮` : '—' }}</td>
          <td class="num" style="color: #0f6e56">{{ resultText(row.passCount, row.resultCount) }}</td>
          <td class="num" style="color: #a32d2d">{{ resultText(row.failCount, row.resultCount) }}</td>
          <td class="num" style="color: #854f0b">
            {{ resultText(row.insufficientCount, row.resultCount) }}
          </td>
          <td class="num" style="color: #5f5e5a">{{ row.pendingReviewCount ?? 0 }}</td>
          <td class="num" style="color: #854f0b">{{ row.doingReviewCount ?? 0 }}</td>
          <td class="num" style="color: #0f6e56">{{ row.doneReviewCount ?? 0 }}</td>
          <td class="col-actions">
            <div class="row-actions">
              <template v-if="row.publishStatus === 'DISABLED'">
                <a @click="openRecords(row)">执行记录</a>
              </template>
              <template v-else-if="row.execStatus === 'NOT_STARTED'">
                <a v-perm="'exec:run'" @click="openRun(row)">执行任务</a>
              </template>
              <template v-else-if="row.execStatus === 'RUNNING'">
                <a v-perm="'exec:stop'" @click="stop(row)">终止执行</a>
                <a @click="openRecords(row)">执行记录</a>
              </template>
              <template v-else>
                <a v-perm="'exec:run'" @click="openRun(row)">重新执行</a>
                <a @click="openRecords(row)">执行记录</a>
              </template>
            </div>
          </td>
        </tr>
        <tr v-if="!loading && !rows.length">
          <td colspan="17" style="text-align: center; color: #9ca3af; padding: 18px">
            暂无已发布的任务
          </td>
        </tr>
        </tbody>
      </table>
    </div>

    <div class="pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s"
        >每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条</span
      >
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

    <div v-if="confirmState.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">
          {{ confirmState.title }}
          <span class="x" @click="closeConfirm(false)">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic warn">!</div>
            <div class="cf-tx">
              <div class="cf-d">{{ confirmState.message }}</div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeConfirm(false)">取消</button>
          <button class="btn danger" @click="closeConfirm(true)">{{ confirmState.okText }}</button>
        </div>
      </div>
    </div>

    <ExecRecordsModal
      v-if="recordState.show"
      :task-id="recordState.taskId"
      :task-name="recordState.taskName"
      :dicts="dicts"
      @close="recordState.show = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchExecTasks, stopTaskRun } from '@/api/exec'
import { fetchDicts } from '@/api/system'
import { dictItems, dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import ExecRecordsModal from '@/components/ExecRecordsModal.vue'

const router = useRouter()
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ keyword: '', publishStatus: '', execStatus: '', pageNum: 1, pageSize: 10 })
const dicts = ref<DictMap>({})

const publishOptions = computed(() =>
  dictItems(dicts.value, 'task_publish_status').filter((item) => item.code !== 'DRAFT')
)
const execOptions = computed(() => dictItems(dicts.value, 'task_exec_status'))

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})

const publishText = (value: string) => dictLabel(dicts.value, 'task_publish_status', value)
const execText = (value: string) => dictLabel(dicts.value, 'task_exec_status', value)
const modeText = (value: string) => dictLabel(dicts.value, 'task_exec_mode', value)

function publishTag(status: string) {
  return status === 'PUBLISHED' ? 'green' : 'gray'
}

function execTag(status: string) {
  if (status === 'RUNNING') return 'amber'
  if (status === 'COMPLETED') return 'green'
  if (status === 'INTERRUPTED') return 'red'
  return 'gray'
}

function resultText(value: number | null | undefined, resultCount: number | null | undefined) {
  return resultCount ? (value ?? 0) : '—'
}

function progressPercent(row: any) {
  const value = Number(row.progress ?? 0)
  if (!Number.isFinite(value)) {
    return 0
  }
  return Math.max(0, Math.min(100, Math.round(value)))
}

function formatDateTime(value?: string | null) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

function datePart(value?: string | null) {
  return formatDateTime(value).split(' ')[0]
}

function timePart(value?: string | null) {
  return formatDateTime(value).split(' ')[1] || ''
}

function formatDuration(seconds?: number | null) {
  if (seconds == null || seconds < 0) {
    return ''
  }
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  if (hours > 0) {
    return minutes > 0 ? `${hours} 小时 ${minutes} 分` : `${hours} 小时`
  }
  if (minutes > 0) {
    return `${minutes} 分`
  }
  return `${seconds} 秒`
}

function durationText(row: any) {
  if (row.execStatus === 'RUNNING') {
    return '进行中'
  }
  if (row.execStatus === 'NOT_STARTED') {
    return '—'
  }
  const duration = formatDuration(row.durationSeconds)
  if (!duration) {
    return row.execStatus === 'INTERRUPTED' ? '中断' : '—'
  }
  return row.execStatus === 'INTERRUPTED' ? `${duration}（中断）` : duration
}

function durationClass(row: any) {
  if (row.execStatus === 'RUNNING') return 'duration-running'
  if (row.execStatus === 'INTERRUPTED') return 'duration-interrupted'
  if (row.execStatus === 'COMPLETED') return 'duration-done'
  return 'duration-empty'
}

async function load() {
  loading.value = true
  try {
    const data = await fetchExecTasks({ ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  load()
}

function onPage(page: number) {
  if (page < 1 || page > totalPages.value) {
    return
  }
  query.pageNum = page
  load()
}

function openRun(row: any) {
  router.push(`/exec/run/${row.taskId}`)
}

const recordState = reactive({ show: false, taskId: 0, taskName: '' })

function openRecords(row: any) {
  recordState.taskId = row.taskId
  recordState.taskName = row.name
  recordState.show = true
}

const confirmState = reactive({ show: false, title: '确认终止执行？', message: '', okText: '确认终止' })
let confirmResolve: ((value: boolean) => void) | null = null

function confirmBox(message: string) {
  confirmState.message = message
  confirmState.show = true
  return new Promise<boolean>((resolve) => {
    confirmResolve = resolve
  })
}

function closeConfirm(value: boolean) {
  confirmState.show = false
  confirmResolve?.(value)
  confirmResolve = null
}

async function stop(row: any) {
  const ok = await confirmBox('终止后本轮执行中断，已完成部分保留，可重新执行。确定终止执行吗？')
  if (!ok) {
    return
  }
  await stopTaskRun(row.runId)
  toast('已终止执行 · 本轮状态改为「执行中断」，可重新执行', 'warn')
  load()
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'task_publish_status',
      'task_exec_mode',
      'task_exec_status',
      'task_audit_result',
      'task_review_status'
    ])
  } catch {
    dicts.value = {}
  }
}

onMounted(async () => {
  await loadDicts()
  await load()
})
</script>

<style scoped>
.exec-table-scroll {
  width: 100%;
  max-width: 100%;
  padding-bottom: 4px;
}

#exec-tb {
  table-layout: fixed;
  width: 100%;
  min-width: 1096px;
}

/* 17 列高密度表：收紧非数值列间距，时间分两行，优先保证操作完整可见 */
#exec-tb th,
#exec-tb td {
  padding-left: 8px;
  padding-right: 8px;
}

#exec-tb th.sub {
  white-space: normal;
  line-height: 1.3;
}

#exec-tb th.col-time,
#exec-tb td.time-cell {
  white-space: normal;
  font-size: 12px;
  line-height: 1.45;
}

.time-date,
.time-clock {
  display: block;
  white-space: nowrap;
}

#exec-tb .exec-prog .progress {
  width: 58px;
}

/* 操作列固定在滚动区右侧；操作项纵向排列，避免被挤成单字竖排 */
#exec-tb .col-actions {
  position: sticky;
  right: 0;
  z-index: 2;
  width: 76px;
  min-width: 76px;
  padding-left: 8px;
  padding-right: 10px;
  text-align: center;
  vertical-align: middle;
  background: #fff;
  box-shadow: inset 1px 0 0 #e6ebf2, -10px 0 14px -12px rgba(23, 63, 95, 0.35);
}

#exec-tb th.col-actions {
  z-index: 3;
  white-space: nowrap;
  background: #f7f9fc;
}

#exec-tb tbody tr:hover td.col-actions {
  background: #fafcfe;
}

.row-actions {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
}

.row-actions a {
  white-space: nowrap;
  line-height: 1.3;
}

.exec-prog {
  display: flex;
  align-items: center;
  gap: 7px;
  white-space: nowrap;
}

.exec-prog .progress {
  width: 82px;
  flex: none;
}

.progress {
  display: inline-block;
  width: 110px;
  height: 8px;
  overflow: hidden;
  border-radius: 999px;
  background: #f1efe8;
  vertical-align: middle;
}

.progress i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: #1b7fb8;
  transition: width 0.3s ease;
}

.exec-pct {
  flex: none;
  color: #4b5563;
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
}

.exec-status-tag {
  margin-top: 5px;
}

.time-cell {
  white-space: nowrap;
  color: #4b5563;
  font-variant-numeric: tabular-nums;
}

.duration-running {
  color: #854f0b;
  white-space: nowrap;
}

.duration-interrupted {
  color: #a32d2d;
  white-space: nowrap;
}

.duration-done {
  color: #0f6e56;
  white-space: nowrap;
}

.duration-empty {
  color: #b4bcc8;
}
</style>
