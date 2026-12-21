<template>
  <div class="page">
    <div class="card">
      <h3>
        文档解析任务
        <button v-perm="'parse:create'" class="btn primary small" style="margin-left: auto" @click="openCreate">
          ＋ 提交解析
        </button>
      </h3>

      <div class="kb-stats">
        <div class="kb-st"><span>解析任务总数</span><b>{{ stats.total || 0 }}</b></div>
        <div class="kb-st"><span>解析成功率</span><b>{{ rateText }}</b></div>
        <div class="kb-st"><span>平均耗时</span><b>{{ avgText }}</b></div>
        <div class="kb-st"><span>印章检测数</span><b>{{ stats.stampTotal || 0 }}</b></div>
      </div>

      <div class="toolbar">
        <input v-model="query.keyword" class="search" placeholder="项目名称 / 材料名称" @keydown.enter="search" />
        <select v-model="query.status" class="parse-select" @change="search">
          <option value="">全部状态</option>
          <option value="PENDING">待解析</option>
          <option value="PARSING">解析中</option>
          <option value="SUCCESS">解析成功</option>
          <option value="FAILED">解析失败</option>
        </select>
        <select v-model="query.parseRoute" class="parse-select" style="width: 150px" @change="search">
          <option value="">全部解析路由</option>
          <option value="TEXT_LAYER">PDF 文本层</option>
          <option value="OCR">扫描件 OCR</option>
          <option value="DOCX">DOCX 结构化</option>
          <option value="XLSX">XLSX 结构化</option>
          <option value="IMAGE">图片 OCR</option>
          <option value="OFD">OFD 转换</option>
        </select>
        <button class="btn ghost small" @click="search">查询</button>
        <button class="btn ghost small" @click="reset">重置</button>
      </div>

      <table>
        <thead>
          <tr>
            <th>项目 / 材料</th>
            <th style="width: 120px">解析路由</th>
            <th style="width: 110px">页数 / 表格</th>
            <th style="width: 70px">印章</th>
            <th style="width: 86px">置信度</th>
            <th style="width: 86px">耗时</th>
            <th style="width: 120px">状态</th>
            <th style="width: 120px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>
              <div style="font-weight: 500">{{ row.fileName }}</div>
              <span style="font-size: 11px; color: #9ca3af">{{ row.projectName }}</span>
            </td>
            <td>{{ routeText(row.parseRoute) }}</td>
            <td>{{ row.pageCount || 0 }} 页 · {{ row.tableCount || 0 }} 表</td>
            <td>{{ row.stampCount || 0 }} 处</td>
            <td>{{ confidenceText(row.confidence) }}</td>
            <td>{{ elapsedText(row.elapsedMs) }}</td>
            <td>
              <span class="tag" :class="statusColor(row.status)">{{ statusText(row.status) }}</span>
              <div v-if="row.status === 'FAILED'" style="font-size: 10.5px; color: #a32d2d; margin-top: 3px">
                {{ row.failReason }}
              </div>
            </td>
            <td>
              <a v-if="row.status !== 'SUCCESS'" @click="execute(row)">{{ row.status === 'FAILED' ? '重试解析' : '解析' }}</a>
              <span v-if="row.status !== 'SUCCESS'"> · </span>
              <a @click="openLogs(row)">日志</a>
            </td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="8" style="text-align: center; color: #9ca3af; padding: 28px">暂无解析任务</td>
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
        <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="onPage(query.pageNum + 1)">›</button>
      </div>
    </div>

    <div v-if="createState.show" class="modal-mask" @click.self="createState.show = false">
      <div class="modal" style="width: 520px">
        <div class="modal-head">
          提交解析任务
          <span class="x" @click="createState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>选择项目</label>
            <select v-model.number="createState.projectId">
              <option :value="0">请选择项目</option>
              <option v-for="project in projects" :key="project.id" :value="project.id">
                {{ project.projectName }}（{{ project.projectCode }}）
              </option>
            </select>
          </div>
          <div class="field">
            <label>解析材料</label>
            <select v-model="createState.fileName">
              <option v-for="name in materialOptions" :key="name" :value="name">{{ name }}</option>
            </select>
          </div>
          <div class="field">
            <label>文件地址</label>
            <input
              v-model="createState.fileUrl"
              placeholder="可选，填写解析服务可下载的文件地址"
              style="width: 100%; box-sizing: border-box"
            />
          </div>
          <div style="font-size: 11.5px; color: #8a94a6; line-height: 1.8">
            提交后任务进入「待解析」，可在列表中点击「解析」执行；扫描件自动路由 OCR，表格自动结构化。
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="createState.show = false">取消</button>
          <button class="btn primary" :disabled="creating" @click="submitCreate">
            {{ creating ? '提交中…' : '提交解析' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="logState.show" class="modal-mask" @click.self="logState.show = false">
      <div class="modal" style="width: 600px">
        <div class="modal-head">
          解析日志 — {{ logState.row?.fileName }}
          <span class="x" @click="logState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="logState.loading" style="color: #9ca3af; font-size: 12.5px">加载中…</div>
          <div v-else-if="!logState.logs.length" style="color: #9ca3af; font-size: 12.5px">暂无解析日志</div>
          <div
            v-for="line in logState.logs"
            :key="line.id"
            style="display: flex; gap: 10px; font-size: 12px; line-height: 1.9; padding: 3px 0"
          >
            <span style="color: #9ca3af; flex: none">{{ formatTime(line.createTime) }}</span>
            <span :style="{ color: levelColor(line.level), flex: 'none', width: '42px' }">{{ line.level }}</span>
            <span style="color: #374151">{{ line.content }}</span>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="logState.show = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createParseTask, executeParseTask, fetchParseLogs, fetchParseStats, fetchParseTasks } from '@/api/parse'
import { fetchProjects } from '@/api/task'
import { toast } from '@/utils/feedback'

const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const stats = ref<any>({})
const projects = ref<any[]>([])
const creating = ref(false)
const query = reactive({ keyword: '', status: '', parseRoute: '', pageNum: 1, pageSize: 10 })
const materialOptions = [
  '项目实施方案.pdf',
  '财务评估报告.pdf',
  '法律意见书.pdf',
  '项目信息表.xlsx',
  '用地预审意见（扫描件）.pdf',
  '环评批复.pdf'
]
const createState = reactive({ show: false, projectId: 0, fileName: materialOptions[0], fileUrl: '' })
const logState = reactive<{ show: boolean; loading: boolean; row: any; logs: any[] }>({
  show: false,
  loading: false,
  row: null,
  logs: []
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})
const rateText = computed(() => `${((stats.value.successRate || 0) * 100).toFixed(1)}%`)
const avgText = computed(() => elapsedText(stats.value.avgElapsedMs))

function routeText(value?: string) {
  const map: Record<string, string> = {
    TEXT_LAYER: 'PDF 文本层',
    OCR: '扫描件 OCR',
    DOCX: 'DOCX 结构化',
    XLSX: 'XLSX 结构化',
    IMAGE: '图片 OCR',
    OFD: 'OFD 转换'
  }
  return map[value || ''] || '—'
}

function statusText(value?: string) {
  const map: Record<string, string> = { PENDING: '待解析', PARSING: '解析中', SUCCESS: '解析成功', FAILED: '解析失败' }
  return map[value || ''] || '—'
}

function statusColor(value?: string) {
  if (value === 'SUCCESS') return 'green'
  if (value === 'FAILED') return 'red'
  if (value === 'PARSING') return 'blue'
  return 'gray'
}

function confidenceText(value?: number) {
  return value === null || value === undefined ? '—' : `${(Number(value) * 100).toFixed(1)}%`
}

function elapsedText(value?: number) {
  if (!value) return '—'
  return value >= 1000 ? `${(value / 1000).toFixed(1)} s` : `${value} ms`
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(5, 19) : '—'
}

function levelColor(level?: string) {
  return level === 'ERROR' ? '#a32d2d' : level === 'WARN' ? '#ba7517' : level === 'OK' ? '#0f6e56' : '#6b7280'
}

async function load() {
  loading.value = true
  try {
    const data = await fetchParseTasks({ ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  stats.value = await fetchParseStats()
}

function search() {
  query.pageNum = 1
  load()
}

function onPage(page: number) {
  query.pageNum = page
  load()
}

function reset() {
  query.keyword = ''
  query.status = ''
  query.parseRoute = ''
  search()
}

function openCreate() {
  createState.projectId = 0
  createState.fileName = materialOptions[0]
  createState.fileUrl = ''
  createState.show = true
  if (!projects.value.length) {
    fetchProjects({ pageNum: 1, pageSize: 200 }).then((data: any) => {
      projects.value = data.records || []
    })
  }
}

async function submitCreate() {
  if (!createState.projectId) {
    toast('请先选择项目', 'warn')
    return
  }
  creating.value = true
  try {
    await createParseTask({
      projectId: createState.projectId,
      fileName: createState.fileName,
      fileUrl: createState.fileUrl.trim() || undefined
    })
    toast('解析任务已提交，等待调度')
    createState.show = false
    await Promise.all([load(), loadStats()])
  } finally {
    creating.value = false
  }
}

async function execute(row: any) {
  await executeParseTask(row.id)
  toast(row.status === 'FAILED' ? '重试解析完成' : '解析完成')
  await Promise.all([load(), loadStats()])
}

async function openLogs(row: any) {
  logState.row = row
  logState.logs = []
  logState.show = true
  logState.loading = true
  try {
    logState.logs = await fetchParseLogs(row.id)
  } finally {
    logState.loading = false
  }
}

onMounted(() => {
  load()
  loadStats()
})
</script>

<style scoped>
.parse-select {
  width: 132px;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  font-family: inherit;
}
</style>
