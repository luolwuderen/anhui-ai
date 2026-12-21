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
        <div>安全管理员</div>
        <button class="wb-btn" :disabled="reportLoading" @click="openReport">
          {{ reportLoading ? '生成中…' : '导出摘要' }}
        </button>
      </div>
    </div>

    <div class="wb-statbar">
      <div class="sb-i amber" @click="go('/system/user', { status: '9' })">
        <b>{{ data?.pendingGrantUsers ?? 0 }}</b>
        <span>待授权账号</span>
        <em>共 {{ data?.totalUsers ?? 0 }} 个账号 · 授权完成度 {{ data?.grantCompletionRate ?? 0 }}%</em>
      </div>
      <div class="sb-i purple" @click="go('/system/role')">
        <b>{{ data?.roleCount ?? 0 }}</b>
        <span>角色数量</span>
        <em>启用 {{ data?.enabledRoleCount ?? 0 }} · 停用 {{ (data?.roleCount ?? 0) - (data?.enabledRoleCount ?? 0) }}</em>
      </div>
      <div class="sb-i" @click="go('/system/audit', { keyword: '授权' })">
        <b>{{ data?.monthGrantCount ?? 0 }}</b>
        <span>本月授权</span>
        <em>近 7 日 {{ data?.weekGrantCount ?? 0 }} 次 · 来源 sys_grant_log</em>
      </div>
    </div>

    <div class="wb-grid">
      <div class="card">
        <h3>待办清单<span class="wb-h3sub">按风险排序 · 点条目直达处理</span></h3>
        <div class="wb-focus" @click="go('/system/user')">
          <div class="wb-focus-l">
            <span class="wb-tag" :class="{ ok: (data?.pendingGrantUsers ?? 0) === 0 }">
              {{ (data?.pendingGrantUsers ?? 0) > 0 ? '今日必办' : '已完成' }}
            </span>
            <b v-if="(data?.pendingGrantUsers ?? 0) > 0">
              {{ data?.pendingGrantUsers }} 个账号待授予业务角色
            </b>
            <b v-else>当前无待授权账号</b>
            <p>
              {{
                (data?.pendingGrantUsers ?? 0) > 0
                  ? '系统管理员已建户，未授予业务角色前无法登录、不参与任何业务；授权后即时生效'
                  : '已建户账号均已授予业务角色；新建账号会立即出现在这里，请及时授权'
              }}
            </p>
          </div>
          <div class="wb-ringwrap">
            <div class="wb-ring" :style="ringStyle">
              <b>{{ data?.grantCompletionRate ?? 0 }}%</b>
            </div>
            <span>授权完成度</span>
          </div>
        </div>

        <div v-if="data?.todos?.length">
          <div v-for="todo in data.todos" :key="todo.title" class="wb-todo" @click="go(todo.path)">
            <div class="wb-todo-ic" :class="todo.tone">{{ todoToneText(todo) }}</div>
            <div class="wb-todo-tx">
              <div class="wb-todo-t1">{{ todo.title }}</div>
              <div class="wb-todo-t2">{{ todo.hint }}</div>
            </div>
            <span class="wb-todo-go">去处理 ›</span>
          </div>
        </div>
        <div v-else-if="failed" class="wb-error">工作台数据加载失败，请稍后重试。</div>
        <div v-else class="wb-empty">暂无需要人工介入的权限事项</div>
        <div class="wb-foot"><a @click="go('/system/audit')">查看最近处理记录 →</a></div>
      </div>

      <div class="wb-col">
        <div class="card">
          <h3>近 7 日授权次数<span class="wb-h3sub">共 {{ data?.weekGrantCount ?? 0 }} 次</span></h3>
          <div class="wb-bars">
            <div v-for="bar in data?.weeklyGrants || []" :key="bar.label" class="col">
              <em>{{ bar.num }}</em>
              <i :style="{ height: grantHeight(bar.num) + '%' }"></i>
              <span>{{ bar.label }}</span>
            </div>
          </div>
        </div>
        <div class="card">
          <h3>安全风险提示<span class="wb-h3sub">近 24 小时</span></h3>
          <div class="wb-svc-grid" style="grid-template-columns: 1fr">
            <div v-for="risk in risks" :key="risk.name" class="wb-svc clickable" @click="go(risk.path, risk.query)">
              <span class="wb-dot" :class="risk.tone"></span>
              <div class="nm">
                {{ risk.name }}
                <div class="tx">{{ risk.hint }}</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="wb-grid2">
      <div class="card">
        <h3>近 7 日登录态势<span class="wb-h3sub">成功 / 失败</span></h3>
        <div class="wb-bars">
          <div v-for="bar in data?.loginTrend || []" :key="bar.label" class="col">
            <em>{{ bar.num }}/{{ bar.extra }}</em>
            <i :style="{ height: loginHeight(bar.num) + '%' }"></i>
            <i class="fail" :style="{ height: loginHeight(bar.extra) + '%' }"></i>
            <span>{{ bar.label }}</span>
          </div>
        </div>
        <div class="wb-mini3" style="margin: 10px 0 0">
          <div><b>{{ data?.successLogin7d ?? 0 }}</b><span>成功登录</span></div>
          <div><b>{{ data?.failedLogin7d ?? 0 }}</b><span>失败登录</span></div>
          <div><b>{{ loginFailRate }}%</b><span>失败率</span></div>
        </div>
        <div class="wb-foot" style="color: #8a97a6">统计口径：近 7 个自然日 · 含统一身份认证与本地账号登录</div>
      </div>

      <div class="card">
        <h3>权限分布<span class="wb-h3sub">按账号数</span></h3>
        <div class="wb-kvlist">
          <div v-for="row in data?.roleDistribution || []" :key="row.name" class="wb-kv">
            <span class="k">{{ row.name }}</span>
            <span class="b"><i :style="{ width: row.percent + '%' }"></i></span>
            <span class="v">{{ row.num }} 人</span>
          </div>
        </div>
        <div v-if="!data?.roleDistribution?.length" class="wb-empty">暂无角色分配数据</div>
        <div class="wb-h3sub" style="margin: 14px 0 10px; padding-top: 12px; border-top: 1px dashed #eef2f7">
          数据范围分布
        </div>
        <div class="wb-kvlist">
          <div v-for="row in data?.scopeDistribution || []" :key="row.name" class="wb-kv">
            <span class="k">{{ row.name }}</span>
            <span class="b"><i class="safe" :style="{ width: row.percent + '%' }"></i></span>
            <span class="v">{{ row.num }} 人</span>
          </div>
        </div>
        <div v-if="!data?.scopeDistribution?.length" class="wb-empty">暂无数据范围数据</div>
      </div>
    </div>

    <div class="card">
      <h3>最近授权与权限变更<span class="wb-h3sub">用户授权 / 角色 / 菜单 / 安全策略 · 最近 6 条</span></h3>
      <table>
        <thead>
          <tr>
            <th style="width: 110px">时间</th>
            <th style="width: 100px">操作人</th>
            <th style="width: 100px">模块</th>
            <th>操作内容</th>
            <th style="width: 90px">结果</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in data?.recentGrants || []" :key="`${row.timeLabel}-${index}`">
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
          <tr v-if="!data?.recentGrants?.length">
            <td colspan="5" class="wb-empty" style="text-align: center">暂无授权变更记录</td>
          </tr>
        </tbody>
      </table>
      <div class="wb-foot">
        <a @click="go('/system/user')">查看用户授权</a>
        <a style="margin-left: 12px" @click="go('/system/audit')">查看操作日志</a>
      </div>
    </div>

    <div v-if="reportVisible" class="wb-report-mask" @click.self="closeReport">
      <div class="wb-report">
        <div class="wb-report-hd">
          <span>{{ report?.title || '授权与安全工作台摘要' }} · {{ report?.rangeLabel || '生成中' }}</span>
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
import {
  fetchSecurityWorkbench,
  fetchWorkbenchReport,
  type SecurityWorkbench,
  type WorkbenchReport,
  type WorkbenchTodo
} from '@/api/home'
import '@/views/home/workbench.css'

const router = useRouter()
const store = useUserStore()

const data = ref<SecurityWorkbench | null>(null)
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

const roleName = computed(() => (store.roleNames && store.roleNames[0]) || '安全管理员')

const dateText = computed(() => {
  const now = new Date()
  const week = '日一二三四五六'[now.getDay()]
  return `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 星期${week}`
})

const todoTotal = computed(() => (data.value?.todos || []).reduce((sum, item) => sum + item.count, 0))

const ringStyle = computed(() => {
  const rate = Math.min(100, Math.max(0, data.value?.grantCompletionRate ?? 0))
  return { background: `conic-gradient(#2e7fc4 ${rate}%, #e8eff7 0)` }
})

const loginFailRate = computed(() => {
  const success = data.value?.successLogin7d ?? 0
  const fail = data.value?.failedLogin7d ?? 0
  const total = success + fail
  return total === 0 ? 0 : Math.round((fail * 1000) / total) / 10
})

const maxGrant = computed(() => Math.max(1, ...(data.value?.weeklyGrants || []).map((bar) => bar.num)))
const maxLogin = computed(() =>
  Math.max(1, ...(data.value?.loginTrend || []).flatMap((bar) => [bar.num, bar.extra]))
)

interface SecurityRisk {
  name: string
  hint: string
  tone: string
  path: string
  query: Record<string, string>
}

const risks = computed<SecurityRisk[]>(() => {
  const d = data.value
  const list: SecurityRisk[] = [
    {
      name: `受保护角色授予被拒 ${d?.deniedGrant24h ?? 0} 起`,
      hint: (d?.deniedGrant24h ?? 0) > 0 ? '越权授予尝试已被服务端拒绝并记入操作日志' : '近 24 小时无越权授予尝试',
      tone: (d?.deniedGrant24h ?? 0) > 0 ? 'err' : '',
      path: '/system/audit',
      query: { module: '用户授权', result: 'FAIL' }
    },
    {
      name: `失败登录 ${d?.failedLogin24h ?? 0} 次`,
      hint: (d?.failedLogin24h ?? 0) > 0 ? '请核对是否为口令错误或异常尝试' : '近 24 小时无失败登录',
      tone: (d?.failedLogin24h ?? 0) > 0 ? 'warn' : '',
      path: '/system/loginlog',
      query: { success: '0' }
    },
    {
      name: `锁定账号 ${d?.lockedUsers ?? 0} 个`,
      hint: '登录失败达到策略阈值触发锁定，需人工解锁',
      tone: (d?.lockedUsers ?? 0) > 0 ? 'warn' : '',
      path: '/system/user',
      query: {}
    }
  ]
  return list
})

function grantHeight(num: number) {
  return Math.max(3, Math.round((num / maxGrant.value) * 100))
}

function loginHeight(num: number) {
  return Math.max(2, Math.round((num / maxLogin.value) * 100))
}

function todoToneText(todo: WorkbenchTodo) {
  if (todo.tone === 'red') return '拒'
  if (todo.tone === 'gray') return '期'
  if (todo.tone === 'amber') return '授'
  return '办'
}

function go(path: string, query?: Record<string, string>) {
  router.push(query && Object.keys(query).length ? { path, query } : path)
}

async function openReport() {
  reportVisible.value = true
  reportLoading.value = true
  report.value = null
  try {
    report.value = await fetchWorkbenchReport('security')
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
  link.download = `授权与安全工作台摘要-${new Date().toISOString().slice(0, 10)}.html`
  link.click()
  URL.revokeObjectURL(url)
}

async function load() {
  failed.value = false
  try {
    data.value = await fetchSecurityWorkbench()
  } catch {
    failed.value = true
  }
}

onMounted(load)
</script>
