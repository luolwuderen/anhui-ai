<template>
  <div class="card">
    <h3>登录日志</h3>
    <div class="um-note">
      记录本地认证与统一身份认证的登录结果，失败原因用于口令爆破与异常登录排查。
    </div>

    <div class="rpt-filters">
      <select v-model="range" style="width: 120px" @change="applyRange">
        <option value="">全部时间</option>
        <option value="1">今天</option>
        <option value="7">近 7 天</option>
        <option value="30">近 30 天</option>
      </select>
      <input v-model="query.keyword" class="search" placeholder="账号 / 姓名 / 部门" @keyup.enter="search" />
      <select v-model="query.loginType" @change="search">
        <option value="">全部登录方式</option>
        <option v-for="item in options('login_type')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <select v-model="query.success" @change="search">
        <option value="">全部结果</option>
        <option v-for="item in options('login_success')" :key="item.code" :value="Number(item.code)">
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
          <th style="width: 14%">时间</th>
          <th style="width: 10%">账号</th>
          <th style="width: 8%">姓名</th>
          <th style="width: 17%">所属部门</th>
          <th style="width: 13%">来源 IP</th>
          <th style="width: 18%">终端</th>
          <th style="width: 7%">结果</th>
          <th style="width: 13%">失败原因</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ formatTime(row.createTime) }}</td>
          <td>{{ row.username }}</td>
          <td>{{ row.realName || '—' }}</td>
          <td>{{ row.deptName || '—' }}</td>
          <td>{{ row.ip || '—' }}</td>
          <td class="client-cell" :title="row.client">{{ row.client || '—' }}</td>
          <td>
            <span class="tag" :class="dictColor('login_success', String(row.success))">
              {{ row.success === 1 ? '成功' : '失败' }}
            </span>
          </td>
          <td>{{ row.failReason || '—' }}</td>
        </tr>
        <tr v-if="!rows.length"><td colspan="8" class="empty-cell">暂无登录日志</td></tr>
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
import { fetchDicts, fetchLoginLogs } from '@/api/system'

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const total = ref(0)
const route = useRoute()
const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  loginType: '',
  success: '' as '' | number,
  startDate: '',
  endDate: ''
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))

const range = ref('')
const WEEK_MS = 24 * 60 * 60 * 1000

function formatDate(date: Date) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

// 时间范围快捷项：按自然日换算起止日期，选择「全部时间」时清空日期条件
function applyRange() {
  if (!range.value) {
    query.startDate = ''
    query.endDate = ''
  } else {
    const days = Number(range.value)
    const end = new Date()
    const start = new Date(end.getTime() - (days - 1) * WEEK_MS)
    query.startDate = formatDate(start)
    query.endDate = formatDate(end)
  }
  search()
}

function options(type: string) {
  return dicts.value[type] || []
}

function dictColor(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.remark || 'gray'
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

async function load() {
  const params: Record<string, unknown> = { ...query }
  if (params.success === '') {
    delete params.success
  }
  const data = await fetchLoginLogs(params)
  rows.value = data.records || []
  total.value = data.total || 0
}

function search() {
  query.pageNum = 1
  load()
}

function resetQuery() {
  range.value = ''
  query.keyword = ''
  query.loginType = ''
  query.success = ''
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
  const success = route.query.success
  if (success !== undefined && success !== '') {
    const parsed = Number(success)
    if (!Number.isNaN(parsed)) {
      query.success = parsed
    }
  }
  const keyword = route.query.keyword
  if (typeof keyword === 'string') {
    query.keyword = keyword
  }
  try {
    dicts.value = await fetchDicts(['login_type', 'login_success'])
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

.client-cell {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.client-cell em {
  font-style: normal;
  color: #9ca3af;
}

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}
</style>
