<template>
  <div class="wb">
    <div class="wb-hero">
      <div class="wb-hero-main">
        <h2>{{ greeting }}，{{ roleName }}</h2>
      </div>
      <div class="wb-hero-num">
        <b>{{ todoTotal }}</b>
        <span>项核查事项</span>
      </div>
      <div class="wb-hero-date">
        <div>{{ dateText }}</div>
        <div>审计管理员</div>
        <button class="wb-btn" :disabled="reportLoading" @click="openReport">
          {{ reportLoading ? '生成中…' : '导出摘要' }}
        </button>
      </div>
    </div>

    <div class="wb-kpis">
      <div class="wb-kpi clickable" @click="go('/system/audit')">
        <div class="n">{{ data?.todayLogCount ?? 0 }}</div>
        <div class="l">今日日志</div>
        <div class="s">操作日志写入条数</div>
      </div>
      <div class="wb-kpi green clickable" @click="go('/system/audit', { result: 'SUCCESS' })">
        <div class="n">{{ data?.todaySuccessCount ?? 0 }}</div>
        <div class="l">成功操作</div>
        <div class="s">结果 SUCCESS</div>
      </div>
      <div class="wb-kpi red clickable" @click="go('/system/audit', { result: 'FAIL' })">
        <div class="n">{{ data?.todayFailCount ?? 0 }}</div>
        <div class="l">失败操作</div>
        <div class="s">结果 FAIL</div>
      </div>
      <div class="wb-kpi purple clickable" @click="go('/system/audit')">
        <div class="n">{{ data?.todayModuleCount ?? 0 }}</div>
        <div class="l">行为域</div>
        <div class="s">今日涉及模块数</div>
      </div>
      <div class="wb-kpi clickable" @click="go('/system/loginlog')">
        <div class="n">{{ data?.todayLoginCount ?? 0 }}</div>
        <div class="l">今日登录</div>
        <div class="s">成功 {{ data?.todayLoginCount ?? 0 }} · 失败 {{ data?.todayFailedLoginCount ?? 0 }}</div>
      </div>
      <div class="wb-kpi amber clickable" @click="go('/system/audit', { keyword: '导出' })">
        <div class="n">{{ data?.todayExportCount ?? 0 }}</div>
        <div class="l">导出操作</div>
        <div class="s">导出行为已留痕</div>
      </div>
    </div>

    <div class="card">
      <h3>近 7 日日志趋势<span class="wb-h3sub">日志总数 / 失败操作</span></h3>
      <div class="wb-bars">
        <div v-for="bar in data?.weeklyLogs || []" :key="bar.label" class="col">
          <em>{{ bar.num }}/{{ bar.extra }}</em>
          <i :style="{ height: weekHeight(bar.num) + '%' }"></i>
          <i class="fail" :style="{ height: weekHeight(bar.extra) + '%' }"></i>
          <span>{{ bar.label }}</span>
        </div>
      </div>
      <div v-if="!data?.weeklyLogs?.length" class="wb-empty">暂无趋势数据</div>
      <div class="wb-mini3" style="margin: 10px 0 0">
        <div><b>{{ weekTotal }}</b><span>近 7 日日志</span></div>
        <div><b>{{ weekFailTotal }}</b><span>近 7 日失败</span></div>
        <div><b>{{ weekFailRate }}%</b><span>失败率</span></div>
      </div>
      <div class="wb-foot" style="color: #8a97a6">统计口径：近 7 个自然日 · 来源 sys_audit_log，按自然日补零</div>
    </div>

    <div class="wb-panel">
      <div class="card">
        <h3>操作域统计<span class="wb-h3sub">今日合计 {{ data?.todayLogCount ?? 0 }} 条</span></h3>
        <div class="wb-atype-wrap">
          <div v-for="row in data?.moduleStats || []" :key="row.name" class="wb-atype">
            <div class="ic">{{ row.name.slice(0, 1) }}</div>
            <div>
              <div class="n">{{ row.num }}</div>
              <div class="l">{{ row.name }}</div>
            </div>
          </div>
        </div>
        <div v-if="!data?.moduleStats?.length" class="wb-empty">今日暂无操作日志</div>
      </div>

      <div class="card">
        <h3>结果统计<span class="wb-h3sub">总数 {{ data?.todayLogCount ?? 0 }} 条</span></h3>
        <div class="wb-res">
          <div class="ok">
            <div class="n">✓ {{ data?.todaySuccessCount ?? 0 }}</div>
            <div class="l">成功</div>
            <div class="bar"><i :style="{ width: successPercent + '%' }"></i></div>
          </div>
          <div class="fail">
            <div class="n">✕ {{ data?.todayFailCount ?? 0 }}</div>
            <div class="l">失败</div>
            <div class="bar"><i :style="{ width: 100 - successPercent + '%' }"></i></div>
          </div>
        </div>
        <div class="wb-foot" style="color: #8a97a6">失败率 {{ failRate }}% · 失败集中在登录认证与越权访问</div>
      </div>
    </div>

    <div class="wb-panel">
      <div class="card">
        <h3>操作人 TOP<span class="wb-h3sub">按操作条数 · 今日</span></h3>
        <div
          v-for="(row, index) in data?.operatorTop || []"
          :key="row.name"
          class="wb-top"
        >
          <span class="rk" :class="{ hot: index < 3 }">{{ index + 1 }}</span>
          <span class="acc">{{ row.name || '匿名' }}</span>
          <span class="bar"><i :style="{ width: row.percent + '%' }"></i></span>
          <span class="val">{{ row.num }}</span>
        </div>
        <div v-if="!data?.operatorTop?.length" class="wb-empty">今日暂无操作人数据</div>
      </div>

      <div class="card">
        <h3>待办与核查</h3>
        <div v-if="data?.todos?.length">
          <div v-for="todo in data.todos" :key="todo.title" class="wb-todo" @click="go(todo.path)">
            <div class="wb-todo-ic" :class="todo.tone">{{ todoToneText(todo.tone) }}</div>
            <div class="wb-todo-tx">
              <div class="wb-todo-t1">{{ todo.title }}</div>
              <div class="wb-todo-t2">{{ todo.hint }}</div>
            </div>
            <span class="wb-todo-go">查看明细 ›</span>
          </div>
        </div>
        <div v-else-if="failed" class="wb-error">工作台数据加载失败，请稍后重试。</div>
        <div v-else class="wb-empty">今日暂无需核查事项</div>
        <div class="wb-foot" style="color: #8a97a6">
          完整性：日志表仅追加，禁止修改删除；每条记录带前一哈希值形成校验链。
        </div>
      </div>
    </div>

    <div class="card">
      <h3>最近审计事件<span class="wb-h3sub">最近 6 条</span></h3>
      <table>
        <thead>
          <tr>
            <th style="width: 110px">时间</th>
            <th style="width: 100px">操作人</th>
            <th style="width: 100px">模块</th>
            <th>对象 / 描述</th>
            <th style="width: 90px">结果</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in data?.recentEvents || []" :key="`${row.timeLabel}-${index}`">
            <td>{{ row.timeLabel }}</td>
            <td>{{ row.operator }}</td>
            <td>{{ row.module }}</td>
            <td style="text-align: left">{{ row.content }}</td>
            <td>
              <span class="tag" :class="row.result === 'FAIL' ? 'red' : 'green'">
                {{ row.result === 'FAIL' ? '失败' : '成功' }}
              </span>
            </td>
          </tr>
          <tr v-if="!data?.recentEvents?.length">
            <td colspan="5" class="wb-empty" style="text-align: center">暂无审计事件</td>
          </tr>
        </tbody>
      </table>
      <div class="wb-foot">
        <a @click="go('/system/audit')">查看全部操作日志</a>
        <a style="margin-left: 12px" @click="go('/system/loginlog')">查看登录日志</a>
      </div>
    </div>

    <div v-if="reportVisible" class="wb-report-mask" @click.self="closeReport">
      <div class="wb-report">
        <div class="wb-report-hd">
          <span>{{ report?.title || '审计工作台摘要' }} · {{ report?.rangeLabel || '生成中' }}</span>
          <span class="acts">
            <button class="wb-btn" :disabled="!report?.html" @click="downloadReport">下载 HTML</button>
            <button class="wb-btn" @click="closeReport">关闭</button>
          </span>
        </div>
        <div v-if="reportLoading" class="wb-empty" style="padding: 40px">正在生成工作台摘要…</div>
        <div v-else-if="!report" class="wb-empty" style="padding: 40px">摘要生成失败，请稍后重试</div>
        <iframe v-else class="wb-report-frame" :srcdoc="report.html" title="工作台摘要预览"></iframe>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { fetchAuditWorkbench, fetchWorkbenchReport, type AuditWorkbench, type WorkbenchReport } from '@/api/home'
import '@/views/home/workbench.css'

const router = useRouter()
const store = useUserStore()

const data = ref<AuditWorkbench | null>(null)
const failed = ref(false)
const reportVisible = ref(false)
const reportLoading = ref(false)
const report = ref<WorkbenchReport | null>(null)

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '凌晨好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const roleName = computed(() => (store.roleNames && store.roleNames[0]) || '审计管理员')

const dateText = computed(() => {
  const now = new Date()
  const week = '日一二三四五六'[now.getDay()]
  return `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 星期${week}`
})

const todoTotal = computed(() => (data.value?.todos || []).reduce((sum, item) => sum + item.count, 0))

const successPercent = computed(() => {
  const total = data.value?.todayLogCount ?? 0
  if (!total) {
    return 0
  }
  return Math.round(((data.value?.todaySuccessCount ?? 0) * 100) / total)
})

const failRate = computed(() => {
  const total = data.value?.todayLogCount ?? 0
  if (!total) {
    return 0
  }
  return Math.round(((data.value?.todayFailCount ?? 0) * 1000) / total) / 10
})

const weekTotal = computed(() =>
  (data.value?.weeklyLogs || []).reduce((sum, bar) => sum + bar.num, 0)
)
const weekFailTotal = computed(() =>
  (data.value?.weeklyLogs || []).reduce((sum, bar) => sum + bar.extra, 0)
)
const weekFailRate = computed(() => {
  if (!weekTotal.value) {
    return 0
  }
  return Math.round((weekFailTotal.value * 1000) / weekTotal.value) / 10
})
const maxWeek = computed(() =>
  Math.max(1, ...(data.value?.weeklyLogs || []).flatMap((bar) => [bar.num, bar.extra]))
)

function weekHeight(num: number) {
  return Math.max(2, Math.round((num / maxWeek.value) * 100))
}

function todoToneText(tone: string) {
  if (tone === 'red') return '失'
  if (tone === 'amber') return '核'
  return '导'
}

function go(path: string, query?: Record<string, string>) {
  router.push(query ? { path, query } : path)
}

async function openReport() {
  reportVisible.value = true
  reportLoading.value = true
  report.value = null
  try {
    report.value = await fetchWorkbenchReport('audit')
  } catch {
    report.value = null
  } finally {
    reportLoading.value = false
  }
}

function closeReport() {
  reportVisible.value = false
  report.value = null
}

function downloadReport() {
  if (!report.value?.html) {
    return
  }
  const blob = new Blob([report.value.html], { type: 'text/html;charset=UTF-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `审计工作台摘要-${new Date().toISOString().slice(0, 10)}.html`
  link.click()
  URL.revokeObjectURL(url)
}

async function load() {
  failed.value = false
  try {
    data.value = await fetchAuditWorkbench()
  } catch {
    failed.value = true
  }
}

onMounted(load)
</script>
