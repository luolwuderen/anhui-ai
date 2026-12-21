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

    <table id="exec-tb">
      <thead>
        <tr>
          <th rowspan="2">任务名称</th>
          <th rowspan="2">项目数</th>
          <th rowspan="2">执行方式</th>
          <th rowspan="2">发布状态</th>
          <th rowspan="2" title="执行作业状态：未执行 / 执行中 / 执行中断 / 执行完成">执行状态</th>
          <th rowspan="2">当前轮次</th>
          <th colspan="3" style="text-align: center">上轮结果</th>
          <th colspan="3" style="text-align: center">人工复核情况</th>
          <th rowspan="2">操作</th>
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
          <td>{{ row.projectCount ?? 0 }}</td>
          <td>{{ modeText(row.execMode) }}</td>
          <td>
            <span class="tag" :class="publishTag(row.publishStatus)">{{ publishText(row.publishStatus) }}</span>
          </td>
          <td>
            <span class="tag" :class="execTag(row.execStatus)">{{ execText(row.execStatus) }}</span>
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
          <td>
            <template v-if="row.publishStatus === 'DISABLED'">
              <a @click="openRecords(row)">执行记录</a>
            </template>
            <template v-else-if="row.execStatus === 'NOT_STARTED'">
              <a v-perm="'exec:run'" @click="openRun(row)">执行任务</a>
            </template>
            <template v-else-if="row.execStatus === 'RUNNING'">
              <a v-perm="'exec:stop'" @click="stop(row)">终止执行</a> ·
              <a @click="openRecords(row)">执行记录</a>
            </template>
            <template v-else>
              <a v-perm="'exec:run'" @click="openRun(row)">重新执行</a> ·
              <a @click="openRecords(row)">执行记录</a>
            </template>
          </td>
        </tr>
        <tr v-if="!loading && !rows.length">
          <td colspan="13" style="text-align: center; color: #9ca3af; padding: 18px">
            暂无已发布的任务
          </td>
        </tr>
      </tbody>
    </table>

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
