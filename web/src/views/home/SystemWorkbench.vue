<template>
  <div class="wb">
    <div class="wb-hero">
      <div class="wb-hero-main">
        <h2>{{ greeting }}，{{ roleName }}</h2>
      </div>
      <div class="wb-hero-num">
        <b>{{ todoTotal }}</b>
        <span>项待办需要处理</span>
      </div>
      <div class="wb-hero-date">
        <div>{{ dateText }}</div>
        <div>系统管理员</div>
        <button class="wb-btn" :disabled="reportLoading" @click="openReport">
          {{ reportLoading ? '生成中…' : '导出摘要' }}
        </button>
      </div>
    </div>

    <div class="wb-kpis">
      <div class="wb-kpi amber clickable" @click="go('/system/user', { status: '9' })">
        <div class="n">{{ data?.pendingGrantUsers ?? '—' }}</div>
        <div class="l">待授权账号</div>
        <div class="s">建户后未授予业务角色</div>
      </div>
      <div class="wb-kpi green clickable" @click="go('/system/user', { status: '1' })">
        <div class="n">{{ data?.enabledUsers ?? '—' }}</div>
        <div class="l">启用账号</div>
        <div class="s">共 {{ data?.totalUsers ?? 0 }} 个账号</div>
      </div>
      <div class="wb-kpi">
        <div class="n">{{ data?.totalDepts ?? '—' }}</div>
        <div class="l">接入部门</div>
        <div class="s">启用 {{ data?.activeDepts ?? 0 }} 个</div>
      </div>
      <div class="wb-kpi red clickable" @click="go('/system/user')">
        <div class="n">{{ data?.passwordExpiredUsers ?? '—' }}</div>
        <div class="l">口令超期</div>
        <div class="s">超过策略有效期的启用账号</div>
      </div>
      <div class="wb-kpi amber clickable" @click="go('/system/user')">
        <div class="n">{{ data?.lockedUsers ?? '—' }}</div>
        <div class="l">锁定账号</div>
        <div class="s">登录失败触发策略锁定</div>
      </div>
      <div class="wb-kpi purple clickable" @click="go('/system/user')">
        <div class="n">{{ data?.protectedUsers ?? '—' }}</div>
        <div class="l">三员受保护账号</div>
        <div class="s">角色不可删除且不可互授</div>
      </div>
    </div>

    <div class="wb-grid">
      <div class="card">
        <h3>待办清单<span class="wb-h3sub">按风险排序 · 点条目直达处理</span></h3>
        <div v-if="data?.todos?.length">
          <div v-for="todo in data.todos" :key="todo.title" class="wb-todo" @click="go(todo.path)">
            <div class="wb-todo-ic" :class="todo.tone">{{ todoToneText(todo.tone) }}</div>
            <div class="wb-todo-tx">
              <div class="wb-todo-t1">{{ todo.title }}</div>
              <div class="wb-todo-t2">{{ todo.hint }}</div>
            </div>
            <span class="wb-todo-go">去处理 ›</span>
          </div>
        </div>
        <div v-else-if="failed" class="wb-error">工作台数据加载失败，请稍后重试。</div>
        <div v-else class="wb-empty">暂无需要人工处理的系统事项</div>
        <div class="wb-foot"><a @click="go('/system/audit')">查看最近处理记录 →</a></div>
      </div>

      <div class="wb-col">
        <div class="card">
          <h3>今日运行态势<span class="wb-h3sub">近 7 天操作审计</span></h3>
          <div class="wb-mini3">
            <div><b>{{ data?.todayLoginCount ?? 0 }}</b><span>今日成功登录</span></div>
            <div><b>{{ data?.todayAuditCount ?? 0 }}</b><span>今日审计事件</span></div>
            <div><b>{{ data?.services?.length ?? 0 }}</b><span>监控服务项</span></div>
          </div>
          <div class="wb-bars">
            <div v-for="bar in data?.weeklyEvents || []" :key="bar.label" class="col">
              <em>{{ bar.num }}</em>
              <i :style="{ height: barHeight(bar.num) + '%' }"></i>
              <span>{{ bar.label }}</span>
            </div>
          </div>
        </div>

        <div class="card">
          <h3>系统服务<span class="wb-h3sub">{{ serviceSummary }}</span></h3>
          <div class="wb-svc-grid">
            <div v-for="item in data?.services || []" :key="item.name" class="wb-svc">
              <span class="wb-dot" :class="item.status === 'ok' ? '' : item.status === 'err' ? 'err' : 'warn'"></span>
              <div class="nm">
                {{ item.name }}
                <div class="tx">{{ item.detail }}</div>
              </div>
            </div>
          </div>
          <div v-if="!data?.services?.length" class="wb-empty">暂无服务状态数据</div>
        </div>
      </div>
    </div>

    <div class="wb-grid2">
      <div class="card">
        <h3>账号与部门概览</h3>
        <div class="wb-kvlist">
          <div v-for="row in accountKvs" :key="row.k" class="wb-kv">
            <span class="k">{{ row.k }}</span>
            <span class="b"><i :class="row.tone" :style="{ width: row.p + '%' }"></i></span>
            <span class="v">{{ row.v }}</span>
          </div>
        </div>
        <div class="wb-foot" style="color: #8a97a6">
          账号状态取 sys_user.status，部门取 sys_dept 启用数；数据范围由角色统一划定。
        </div>
      </div>

      <div class="card">
        <h3>最近运维事件<span class="wb-h3sub">时间轴 · 最近 5 条</span></h3>
        <div v-if="data?.recentEvents?.length" class="wb-tl">
          <div
            v-for="(event, index) in data.recentEvents"
            :key="`${event.timeLabel}-${index}`"
            class="wb-tl-i"
            :class="event.level"
          >
            <div class="wb-tl-t">{{ event.timeLabel }} · {{ event.operator }}</div>
            <div class="wb-tl-c">{{ event.content }}</div>
          </div>
        </div>
        <div v-else class="wb-empty">暂无运维事件</div>
        <div class="wb-foot"><a @click="go('/system/audit')">查看全部操作日志 →</a></div>
      </div>
    </div>

    <div class="card">
      <h3>资源占用<span class="wb-h3sub">运行时实测 · 请求时采样</span></h3>
      <div class="wb-metric4">
        <div v-for="row in data?.resources || []" :key="row.name" class="wb-kv">
          <span class="k">{{ row.name }}</span>
          <span class="b" :title="row.hint">
            <i :class="row.tone === 'safe' ? 'safe' : row.tone === 'err' ? 'err' : 'warn'" :style="{ width: row.percent + '%' }"></i>
          </span>
          <span class="v">{{ row.value }}</span>
        </div>
      </div>
      <div v-if="!data?.resources?.length" class="wb-empty">暂无资源采样数据</div>
    </div>

    <div v-if="reportVisible" class="wb-report-mask" @click.self="closeReport">
      <div class="wb-report">
        <div class="wb-report-hd">
          <span>{{ report?.title || '系统管理工作台摘要' }} · {{ report?.rangeLabel || '生成中' }}</span>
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
import { fetchSystemWorkbench, fetchWorkbenchReport, type SystemWorkbench, type WorkbenchReport } from '@/api/home'
import '@/views/home/workbench.css'

const router = useRouter()
const store = useUserStore()

const data = ref<SystemWorkbench | null>(null)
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

const roleName = computed(() => (store.roleNames && store.roleNames[0]) || '系统管理员')

const dateText = computed(() => {
  const now = new Date()
  const week = '日一二三四五六'[now.getDay()]
  return `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 星期${week}`
})

const todoTotal = computed(() => (data.value?.todos || []).reduce((sum, item) => sum + item.count, 0))

const serviceSummary = computed(() => {
  const list = data.value?.services || []
  const bad = list.filter((item) => item.status !== 'ok').length
  if (!list.length) {
    return '未采集'
  }
  return bad === 0 ? `${list.length} 项正常` : `${list.length - bad} 项正常 · ${bad} 项需关注`
})

const maxBar = computed(() => Math.max(1, ...(data.value?.weeklyEvents || []).map((bar) => bar.num)))

const accountKvs = computed(() => {
  const d = data.value
  if (!d) {
    return []
  }
  return [
    { k: '启用账号', v: `${d.enabledUsers} / ${d.totalUsers}`, p: pct(d.enabledUsers, d.totalUsers), tone: 'safe' },
    { k: '待授权账号', v: String(d.pendingGrantUsers), p: pct(d.pendingGrantUsers, d.totalUsers), tone: 'warn' },
    {
      k: '冻结 / 停用',
      v: String(d.frozenUsers + d.disabledUsers),
      p: pct(d.frozenUsers + d.disabledUsers, d.totalUsers),
      tone: 'err'
    },
    { k: '三员受保护账号', v: String(d.protectedUsers), p: pct(d.protectedUsers, d.totalUsers), tone: 'safe' },
    { k: '部门已启用', v: `${d.activeDepts} / ${d.totalDepts}`, p: pct(d.activeDepts, d.totalDepts), tone: '' }
  ]
})

function pct(num: number, total: number) {
  if (!total) {
    return 0
  }
  return Math.max(3, Math.round((num * 100) / total))
}

function barHeight(num: number) {
  return Math.max(3, Math.round((num / maxBar.value) * 100))
}

function todoToneText(tone: string) {
  if (tone === 'red') return '险'
  if (tone === 'blue') return '办'
  if (tone === 'gray') return '停'
  return '授'
}

function go(path: string, query?: Record<string, string>) {
  router.push(query ? { path, query } : path)
}

async function openReport() {
  reportVisible.value = true
  reportLoading.value = true
  report.value = null
  try {
    report.value = await fetchWorkbenchReport('system')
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
  link.download = `系统管理工作台摘要-${new Date().toISOString().slice(0, 10)}.html`
  link.click()
  URL.revokeObjectURL(url)
}

async function load() {
  failed.value = false
  try {
    data.value = await fetchSystemWorkbench()
  } catch {
    failed.value = true
  }
}

onMounted(load)
</script>
