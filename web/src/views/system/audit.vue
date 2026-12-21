<template>
  <div class="card">
    <h3>
      操作日志
      <span class="h3-acts">
        <button class="btn ghost small" :disabled="exporting" @click="exportLogs">
          {{ exporting ? '导出中…' : '导出审计日志' }}
        </button>
        <button class="btn ghost small" :disabled="loading" @click="load">刷新</button>
      </span>
    </h3>
    <div class="um-note">
      操作日志采用哈希链方式只追加存储，记录操作人、模块、动作、对象与结果，供安全审计与等保核查使用。
    </div>

    <div class="rpt-filters">
      <input v-model="query.keyword" class="search" placeholder="账号 / 模块 / 动作 / 对象" @keyup.enter="search" />
      <input v-model="query.module" class="search" style="width: 150px" placeholder="模块" @keyup.enter="search" />
      <select v-model="query.result" @change="search">
        <option value="">全部结果</option>
        <option v-for="item in options('audit_result')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <input v-model="query.startDate" type="date" />
      <span class="date-sep">至</span>
      <input v-model="query.endDate" type="date" />
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 12%">时间</th>
          <th style="width: 14%">操作人</th>
          <th style="width: 14%">角色</th>
          <th style="width: 40%">操作内容</th>
          <th style="width: 12%">来源 IP</th>
          <th style="width: 8%">结果</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ formatTime(row.createTime) }}</td>
          <td>{{ row.username }}</td>
          <td>{{ row.roleName || '—' }}</td>
          <td class="content-cell">
            <div class="content-main">
              {{ row.module }} · {{ row.action }}
              <span v-if="row.target" class="content-target">· {{ row.target }}</span>
            </div>
            <div v-if="row.detail" class="content-detail" :title="row.detail">{{ row.detail }}</div>
          </td>
          <td>{{ row.ip || '—' }}</td>
          <td>
            <span class="tag" :class="dictColor('audit_result', row.result)">
              {{ dictName('audit_result', row.result) }}
            </span>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="6" class="empty-cell">暂无操作日志</td></tr>
      </tbody>
    </table>

    <div class="pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s">
        <button class="btn ghost small" :disabled="query.pageNum <= 1" @click="prev">上一页</button>
        <span class="pg-cur">{{ query.pageNum }} / {{ totalPages }}</span>
        <button class="btn ghost small" :disabled="query.pageNum >= totalPages" @click="next">下一页</button>
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { fetchAuditLogs, fetchDicts, exportAuditLogs } from '@/api/system'
import { ElMessage } from 'element-plus'

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const exporting = ref(false)
const route = useRoute()
const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  module: '',
  result: '',
  startDate: '',
  endDate: ''
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))

function options(type: string) {
  return dicts.value[type] || []
}

function dictName(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.name || code || '—'
}

function dictColor(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.remark || 'gray'
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

async function load() {
  loading.value = true
  try {
    const data = await fetchAuditLogs({ ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

async function exportLogs() {
  exporting.value = true
  try {
    const blob = await exportAuditLogs({
      keyword: query.keyword,
      module: query.module,
      result: query.result,
      startDate: query.startDate,
      endDate: query.endDate
    })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `审计日志-${new Date().toISOString().slice(0, 10)}.csv`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 3000)
    ElMessage.success('审计日志已导出')
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

function search() {
  query.pageNum = 1
  load()
}

function resetQuery() {
  query.keyword = ''
  query.module = ''
  query.result = ''
  query.startDate = ''
  query.endDate = ''
  search()
}

function prev() {
  if (query.pageNum > 1) {
    query.pageNum -= 1
    load()
  }
}

function next() {
  if (query.pageNum < totalPages.value) {
    query.pageNum += 1
    load()
  }
}

onMounted(async () => {
  const { keyword, module, result } = route.query
  if (typeof keyword === 'string') query.keyword = keyword
  if (typeof module === 'string') query.module = module
  if (typeof result === 'string') query.result = result
  try {
    dicts.value = await fetchDicts(['audit_result'])
  } catch {
    dicts.value = {}
  }
  await load()
})
</script>

<style scoped>
.um-note {
  font-size: 12.5px;
  color: #6b7280;
  background: #f7f9fc;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 12px;
  line-height: 1.7;
}

.date-sep {
  font-size: 12px;
  color: #9ca3af;
}

.detail-cell {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.content-cell {
  max-width: 420px;
}

.content-main {
  color: #374151;
}

.content-target {
  color: #6b7280;
}

.content-detail {
  margin-top: 2px;
  font-size: 11.5px;
  color: #9ca3af;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

.h3-acts {
  display: inline-flex;
  gap: 8px;
  margin-left: 10px;
  vertical-align: middle;
}
</style>
