<template>
  <div>
    <div class="page-tabs">
      <div class="ptab" @click="back">▶ 执行任务列表</div>
      <div class="ptab active">
        <span>执行工作台 · {{ task.name }}</span>
        <span class="x" title="返回执行任务列表" @click="back">✕</span>
      </div>
    </div>

    <div class="card">
      <div class="ex-hd-row">
        <h3 style="margin: 0">
          执行工作台<span style="font-weight: 400; font-size: 12.5px; color: #6b7280">{{ task.name }}</span>
        </h3>
        <div class="ex-meta">
          发布状态
          <span class="tag" :class="task.publishStatus === 'PUBLISHED' ? 'green' : 'gray'">
            {{ publishText }}
          </span>
          <span class="ex-sep"></span>执行方式 {{ modeText }}
          <span class="ex-sep"></span>执行引擎 {{ engineText }}
          <span v-if="task.workflowRunId" class="ex-sep"></span>
          <span v-if="task.workflowRunId">流程运行 #{{ task.workflowRunId }}</span>
          <span class="ex-sep"></span>项目 {{ task.projectCount ?? 0 }} 个
          <span class="ex-sep"></span><span>{{ roundText }}</span>
        </div>
      </div>

      <div
        v-if="task.errorMessage"
        style="
          margin-top: 10px;
          padding: 8px 10px;
          border-radius: 6px;
          background: #fef3c7;
          color: #92400e;
          font-size: 12.5px;
        "
      >
        本轮失败原因：{{ task.errorMessage }}
      </div>

      <div class="ex-sec" style="margin-top: 14px">
        <div class="ex-sec-l">
          <div class="wz-t">项目清单</div>
          <div class="pl-stat">
            <span class="dot" :class="dotClass"></span><span>{{ summaryText }}</span>
          </div>
        </div>
        <div class="ex-sec-r">
          <button
            v-perm="'exec:run'"
            class="btn primary rx-run-list"
            :disabled="task.execStatus === 'RUNNING'"
            @click="runNow"
          >
            <span class="rx-run-ic">▶</span>{{ task.execStatus === 'RUNNING' ? '执行中' : '立即执行' }}
          </button>
          <button class="btn-tool" @click="recordState.show = true"><i class="ic">▤</i>执行记录</button>
        </div>
      </div>

      <div class="tb-scroll">
        <table class="pm-tb">
          <thead>
            <tr>
              <th style="width: 30px">
                <input type="checkbox" :checked="allChecked" @change="toggleAll" />
              </th>
              <th style="width: 178px">项目名称 / 编码</th>
              <th style="width: 54px">所在区划</th>
              <th style="width: 46px">年度</th>
              <th style="width: 96px">申报单位</th>
              <th style="width: 84px">项目类型</th>
              <th style="width: 84px">资金投向领域</th>
              <th style="width: 66px">
                项目总投资<br /><span style="font-weight: 400; font-size: 9.5px">万元</span>
              </th>
              <th style="width: 66px">
                申请金额<br /><span style="font-weight: 400; font-size: 9.5px">万元</span>
              </th>
              <th style="width: 78px">材料完整度</th>
              <th style="width: 132px">执行进度</th>
              <th style="width: 84px">审核结果</th>
              <th style="width: 320px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in pagedRows"
              :key="row.projectId"
              :class="{
                'rx-done-row': isFinal(row.projectStatus),
                'rx-cur-row': row.projectStatus === 'RUNNING'
              }"
            >
              <td><input v-model="checked" type="checkbox" class="ex-chk" :value="row.projectId" /></td>
              <td>
                <div class="pm-nm" :title="row.projectName">{{ row.projectName }}</div>
                <div class="pm-cd">{{ row.projectCode }}</div>
              </td>
              <td>{{ row.region || '—' }}</td>
              <td>{{ yearOf(row.batch) }}</td>
              <td :title="row.unit">{{ row.unit || '—' }}</td>
              <td>
                <span v-if="row.projectType" class="tag blue">{{ row.projectType }}</span>
                <span v-else>—</span>
              </td>
              <td :title="row.fundField">{{ row.fundField || '—' }}</td>
              <td class="num">{{ amountText(row.totalInvest) }}</td>
              <td class="num">{{ amountText(row.applyAmount) }}</td>
              <td>
                <span class="tag" :class="completenessTag(row.materialCompleteness)">
                  {{ completenessText(row.materialCompleteness) }}
                </span>
              </td>
              <td class="rx-pr">
                <div class="rx-pcell" :class="progressClass(row)">
                  <div class="rx-pcell-top">
                    <span class="tag" :class="progressTag(row)">{{ progressLabel(row) }}</span>
                    <span class="rx-pcell-pct">{{ progressOf(row) }}%</span>
                  </div>
                  <div class="rx-pbar-track">
                    <i class="rx-pbar-i" :style="{ width: `${progressOf(row)}%` }"></i>
                  </div>
                </div>
              </td>
              <td class="rx-res">
                <template v-if="isFinal(row.projectStatus)">
                  <span class="tag dim" :class="resultTag(row.projectStatus)">
                    {{ resultLabel(row.projectStatus) }}
                  </span>
                  <div class="rl-t">
                    {{ task.execStatus === 'RUNNING' ? '本轮' : '上次' }} · 第{{ row.lastRoundNo }}轮
                  </div>
                </template>
                <span v-else style="color: #b4bcc8">暂无审核记录</span>
              </td>
              <td class="rx-ops">
                <a @click="openRuleLibrary(row)">查看规则</a> ·
                <a @click="openKnowledge(row)">项目知识库</a> ·
                <a @click="openIndicators(row)">查看指标</a> ·
                <a @click="openRecords">评审结果</a> ·
                <a @click="openArchive(row.projectId)">一户式</a>
              </td>
            </tr>
            <tr v-if="!loading && !rows.length">
              <td colspan="13" style="text-align: center; color: #9ca3af; padding: 18px">
                该任务尚未配置项目
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="pager">
        <span class="pg-t">共 {{ rows.length }} 条</span>
        <span class="pg-s"
          >每页
          <select v-model.number="pageSize" @change="onPageSize">
            <option :value="10">10</option>
            <option :value="20">20</option>
            <option :value="50">50</option>
          </select>
          条</span
        >
        <button class="pg-b" :disabled="pageNum <= 1" @click="onPage(pageNum - 1)">‹</button>
        <button
          v-for="page in pageList"
          :key="page"
          class="pg-b"
          :class="{ on: page === pageNum }"
          @click="onPage(page)"
        >
          {{ page }}
        </button>
        <button class="pg-b" :disabled="pageNum >= totalPages" @click="onPage(pageNum + 1)">›</button>
      </div>
    </div>

    <ExecRecordsModal
      v-if="recordState.show"
      :task-id="taskId"
      :task-name="task.name"
      :dicts="dicts"
      @close="recordState.show = false"
    />
    <ProjectArchiveModal v-if="archiveId" :project-id="archiveId" @close="archiveId = null" />
    <ProjectInsightModal
      v-if="insight.show"
      :mode="insight.mode"
      :task-id="taskId"
      :project-id="insight.projectId"
      :project-name="insight.projectName"
      @close="insight.show = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { executeTask, fetchExecWorkbench } from '@/api/exec'
import { fetchDicts } from '@/api/system'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import ExecRecordsModal from '@/components/ExecRecordsModal.vue'
import ProjectArchiveModal from '@/components/ProjectArchiveModal.vue'
import ProjectInsightModal from '@/components/ProjectInsightModal.vue'

const route = useRoute()
const router = useRouter()
const taskId = Number(route.params.id)

const task = ref<any>({})
const rows = ref<any[]>([])
const checked = ref<number[]>([])
const loading = ref(false)
const dicts = ref<DictMap>({})
const recordState = reactive({ show: false })
const archiveId = ref<number | null>(null)
const insight = reactive({
  show: false,
  mode: 'rules' as 'rules' | 'indicators' | 'knowledge',
  projectId: 0,
  projectName: ''
})

let timer: number | undefined

const publishText = computed(() => dictLabel(dicts.value, 'task_publish_status', task.value.publishStatus))
const modeText = computed(() => dictLabel(dicts.value, 'task_exec_mode', task.value.execMode))
const roundText = computed(() => (task.value.roundNo ? `第 ${task.value.roundNo} 轮` : '—'))
const engineText = computed(() => {
  if (task.value.engine === 'WORKFLOW') {
    return '工作流'
  }
  if (task.value.engine === 'BUILTIN') {
    return '内置执行器'
  }
  return '—'
})

const pageNum = ref(1)
const pageSize = ref(10)
const pagedRows = computed(() =>
  rows.value.slice((pageNum.value - 1) * pageSize.value, pageNum.value * pageSize.value)
)
const totalPages = computed(() => Math.max(1, Math.ceil(rows.value.length / pageSize.value)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(pageNum.value - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})

function onPage(page: number) {
  pageNum.value = Math.min(Math.max(1, page), totalPages.value)
}

function onPageSize() {
  pageNum.value = 1
}

const allChecked = computed(
  () => pagedRows.value.length > 0 && pagedRows.value.every((row) => checked.value.includes(row.projectId))
)

const doneCount = computed(() => rows.value.filter((row) => isFinal(row.projectStatus)).length)
const runningCount = computed(
  () => rows.value.filter((row) => row.projectStatus === 'RUNNING').length
)

const dotClass = computed(() => {
  if (task.value.execStatus === 'COMPLETED') return 'green'
  if (task.value.execStatus === 'INTERRUPTED') return 'red'
  if (task.value.execStatus === 'RUNNING') return 'amber'
  return 'gray'
})

const summaryText = computed(() => {
  const total = rows.value.length
  if (task.value.execStatus === 'RUNNING') {
    return `本轮 ${total} 个项目 · 已完成 ${doneCount.value} · 并行执行中 ${runningCount.value}`
  }
  if (task.value.execStatus === 'COMPLETED') {
    return `本轮 ${total} 个项目 · 已完成 ${doneCount.value} · 全部审核完成`
  }
  if (task.value.execStatus === 'INTERRUPTED') {
    return `本轮 ${total} 个项目 · 已中断 · 已完成 ${doneCount.value}`
  }
  return `尚未执行 · 本轮 ${total} 个项目待审核`
})

const resultLabel = (status?: string) => dictLabel(dicts.value, 'task_audit_result', status)

function isFinal(status?: string) {
  return ['PASS', 'FAIL', 'INSUFFICIENT'].includes(status || '')
}

function resultTag(status?: string) {
  if (status === 'PASS') return 'green'
  if (status === 'FAIL') return 'red'
  if (status === 'INSUFFICIENT') return 'amber'
  return 'gray'
}

function completenessText(value?: number | null) {
  return value === null || value === undefined ? '未登记' : `${value}%`
}

function completenessTag(value?: number | null) {
  if (value === null || value === undefined) return 'gray'
  if (value >= 80) return 'green'
  if (value >= 50) return 'amber'
  return 'red'
}

function progressOf(row: any) {
  if (isFinal(row.projectStatus)) return 100
  if (row.projectStatus === 'RUNNING') return row.progress ?? 0
  return 0
}

function progressClass(row: any) {
  if (isFinal(row.projectStatus)) return 'done'
  if (row.projectStatus === 'RUNNING') return 'run'
  return 'wait'
}

function progressTag(row: any) {
  if (isFinal(row.projectStatus)) return 'green'
  if (row.projectStatus === 'RUNNING') return 'blue'
  return 'gray'
}

function progressLabel(row: any) {
  if (isFinal(row.projectStatus)) return '已审核'
  if (row.projectStatus === 'RUNNING') return '审核中'
  return '待执行'
}

function yearOf(batch?: string) {
  const hit = (batch || '').match(/(20\d{2})/)
  return hit ? hit[1] : '—'
}

function amountText(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  return Number(value).toLocaleString('zh-CN')
}

function toggleAll(event: Event) {
  const target = event.target as HTMLInputElement
  const ids = pagedRows.value.map((row) => row.projectId)
  const set = new Set(checked.value)
  if (target.checked) {
    ids.forEach((id) => set.add(id))
  } else {
    ids.forEach((id) => set.delete(id))
  }
  checked.value = [...set]
}

async function load() {
  loading.value = true
  try {
    const data = await fetchExecWorkbench(taskId)
    task.value = data
    rows.value = data.rows || []
    if (pageNum.value > totalPages.value) {
      pageNum.value = 1
    }
  } finally {
    loading.value = false
  }
}

function stopPoll() {
  if (timer) {
    window.clearInterval(timer)
    timer = undefined
  }
}

function startPoll() {
  stopPoll()
  timer = window.setInterval(async () => {
    await load()
    if (task.value.execStatus !== 'RUNNING') {
      stopPoll()
    }
  }, 1200)
}

async function runNow() {
  if (task.value.execStatus === 'RUNNING') {
    return
  }
  await executeTask(taskId)
  toast('已开始执行 · 正在逐项目审核')
  await load()
  startPoll()
}

function openRecords() {
  recordState.show = true
}

/**
 * 规则命中 / 指标提取值 / 项目知识库：打开项目级明细弹窗，数据取自真实执行产物。
 */
function openInsight(mode: 'rules' | 'indicators' | 'knowledge', row: any) {
  insight.mode = mode
  insight.projectId = row.projectId
  insight.projectName = row.projectName
  insight.show = true
}

function openRuleLibrary(row: any) {
  openInsight('rules', row)
}

function openKnowledge(row: any) {
  openInsight('knowledge', row)
}

function openIndicators(row: any) {
  openInsight('indicators', row)
}

function openArchive(projectId: number) {
  archiveId.value = projectId
}

function back() {
  router.push('/exec/list')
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
  if (task.value.execStatus === 'RUNNING') {
    startPoll()
  }
})

onUnmounted(stopPoll)
</script>
