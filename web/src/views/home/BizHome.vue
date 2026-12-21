<template>
  <div>
    <div class="hm-stats">
      <div class="hm-stat a" title="点击查看待审核项目明细" @click="goTask">
        <div class="hs-h">
          <span class="hs-l">待审核项目</span>
          <svg class="hs-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.3" stroke-linejoin="round">
            <path d="M6.4 3.6h7.2l4 4v12.8H6.4z" />
            <path d="M13.4 3.6v4.2h4.2" />
            <circle cx="12.4" cy="15.2" r="2.6" />
            <path d="M12.4 14v1.4l1 .6" />
          </svg>
        </div>
        <div class="hs-n amber" title="查看待审核项目明细" @click.stop="openStat('pend')">
          {{ overview ? overview.pendingProjectCount : '—' }}
        </div>
        <div class="hs-s">债务模块状态为「待审核」</div>
      </div>

      <div class="hm-stat" title="点击查看按批次的项目分布" @click="goTask">
        <div class="hs-h">
          <span class="hs-l">项目总数</span>
          <svg class="hs-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.3" stroke-linejoin="round">
            <ellipse cx="12" cy="6.4" rx="6.6" ry="2.6" />
            <path d="M5.4 6.4v5.2c0 1.4 3 2.6 6.6 2.6s6.6-1.2 6.6-2.6V6.4" />
            <path d="M5.4 11.6v5.2c0 1.4 3 2.6 6.6 2.6s6.6-1.2 6.6-2.6v-5.2" />
          </svg>
        </div>
        <div class="hs-n" title="查看按批次的项目分布" @click.stop="openStat('total')">
          {{ overview ? overview.totalProjectCount : '—' }}
        </div>
        <div class="hs-s">{{ currentYear }} 年度入库项目</div>
      </div>

      <div class="hm-stat b" title="点击查看各任务的项目覆盖明细" @click="goTask">
        <div class="hs-h">
          <span class="hs-l">已纳入任务</span>
          <svg class="hs-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.3" stroke-linejoin="round">
            <rect x="4.4" y="4.6" width="15.2" height="15.2" rx="2.4" />
            <path d="M8.2 12.4 10.8 15l5-5.6" />
          </svg>
        </div>
        <div class="hs-n blue" title="查看各任务的项目覆盖明细" @click.stop="openStat('in')">
          {{ overview ? overview.includedProjectCount : '—' }}
        </div>
        <div class="hs-s">
          覆盖率 {{ overview ? overview.coverageRate : 0 }}% · 未纳入
          {{ overview ? overview.unIncludedCount : 0 }} 个
        </div>
      </div>
    </div>

    <div class="card hm-todocard">
      <h3>
        我的待办
        <span v-if="todoCount > 0" class="td-cnt">{{ todoCount }} 项</span>
      </h3>

      <div v-if="reviewTotal > 0" class="hm-todo big" @click="go('/review/workbench')">
        <div class="ic amber">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="12" cy="12" r="8.2" />
            <path d="M12 7.4V12l3.2 2" />
          </svg>
        </div>
        <div class="tx">
          <div class="t1">待人工复核项目 <b>{{ reviewTotal }}</b> 个</div>
          <div class="t2">{{ reviewHint }}</div>
        </div>
        <button class="btn-tool line">去复核 ›</button>
      </div>

      <div v-if="overview && overview.unIncludedCount > 0" class="hm-todo big" @click="createTask">
        <div class="ic blue">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
            <path d="M4.6 7.2h5.1l1.7 2.1h8v9.9H4.6z" />
            <path d="M4.6 7.2V5.1h5.6l1.6 2.1" />
          </svg>
        </div>
        <div class="tx">
          <div class="t1">待审核项目 <b>{{ overview.unIncludedCount }}</b> 个尚未纳入任务</div>
          <div class="t2">{{ untaskedHint }}</div>
        </div>
        <button class="btn-tool line">新建任务处理 ›</button>
      </div>

      <div v-if="overview && todoCount === 0" class="hm-todo-empty">
        暂无待办，当前项目均已纳入任务并完成复核
      </div>
    </div>

    <div class="card">
      <h3>
        快捷入口
        <span class="hm-qset"><a @click="openQuickSettings">＋ 设置</a></span>
      </h3>
      <div class="hm-quick">
        <div
          v-for="(item, index) in visibleQuick"
          :key="item.code"
          class="hm-qbtn"
          :class="`c${index % 6}`"
          @click="go(item.path)"
        >
          <b>
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              stroke-linejoin="round"
              v-html="item.icon"
            ></svg>
            {{ item.name }}
          </b>
          <span>{{ item.desc }}</span>
          <i class="qx" title="从快捷入口移除" @click.stop="removeQuick(item)">✕</i>
        </div>
        <div v-if="!visibleQuick.length" class="hm-q-empty">暂无快捷入口，点右上「＋ 设置」添加</div>
      </div>
    </div>

    <div class="card">
      <h3>最近执行记录</h3>
      <table>
        <thead>
          <tr>
            <th style="width: 32%">任务名称</th>
            <th style="width: 10%">轮次</th>
            <th style="width: 14%">执行状态</th>
            <th style="width: 18%">执行时间</th>
            <th style="width: 26%">结论分布</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="run in overview?.recentRuns || []"
            :key="run.runId"
            class="hm-run-row"
            @click="openRun(run)"
          >
            <td>{{ run.taskName }}</td>
            <td>{{ run.roundNo ? `第${run.roundNo}轮` : '—' }}</td>
            <td>
              <span class="tag" :class="runTag(run.status)">{{ runText(run.status) }}</span>
            </td>
            <td>{{ timeText(run) }}</td>
            <td>
              通过 {{ run.passCount ?? 0 }} / 不通过 {{ run.failCount ?? 0 }} / 依据不足
              {{ run.insufficientCount ?? 0 }}
            </td>
          </tr>
          <tr v-if="!overview?.recentRuns?.length">
            <td colspan="5" class="hm-empty-cell">暂无执行记录</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="statVisible" class="modal-mask">
      <div class="modal wide">
        <div class="modal-head">
          <span>{{ statTitle }}</span>
          <span class="x" @click="statVisible = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="statLoading" class="hm-empty-cell">加载中…</div>

          <template v-else-if="statKind === 'pend'">
            <div class="stat-sum">
              <span>待审核项目 <b>{{ pendingRows.length }}</b> 个</span>
              <em></em>
              <span>合计申请金额 <b>{{ pendingAmount.toLocaleString() }} 万元</b></span>
            </div>
            <table class="stat-table">
              <thead>
                <tr>
                  <th style="width: 52px">序号</th>
                  <th>项目名称</th>
                  <th style="width: 130px">项目编码</th>
                  <th style="width: 90px">区划</th>
                  <th style="width: 180px">申报单位</th>
                  <th style="width: 120px">申请金额(万元)</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in pendingRows" :key="row.projectCode">
                  <td>{{ index + 1 }}</td>
                  <td style="text-align: left">{{ row.projectName }}</td>
                  <td style="color: #6b7280">{{ row.projectCode }}</td>
                  <td>{{ row.region || '—' }}</td>
                  <td style="text-align: left">{{ row.unit || '—' }}</td>
                  <td class="num">{{ (row.applyAmount ?? 0).toLocaleString() }}</td>
                </tr>
                <tr v-if="!pendingRows.length">
                  <td colspan="6" class="hm-empty-cell">暂无待审核项目</td>
                </tr>
              </tbody>
            </table>
            <div class="stat-note">
              数据来源：一体化债务模块，状态为「待审核」。可在「新建任务」页的项目范围中批量选取这些项目纳入评审。
            </div>
          </template>

          <template v-else-if="statKind === 'total'">
            <table class="stat-table">
              <thead>
                <tr>
                  <th>发行批次</th>
                  <th style="width: 110px">项目数</th>
                  <th style="width: 110px">已评审</th>
                  <th style="width: 110px">待审核</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in batchRows" :key="row.batch">
                  <td style="text-align: left; font-weight: 600; color: #1f2937">{{ row.batch || '未分批' }}</td>
                  <td class="num">{{ row.totalCount }}</td>
                  <td class="num">{{ row.reviewedCount }}</td>
                  <td class="num">{{ row.pendingCount }}</td>
                </tr>
                <tr class="sum-row">
                  <td style="text-align: left; font-weight: 600; color: #0c447c">合计</td>
                  <td class="num">{{ batchTotal.total }}</td>
                  <td class="num">{{ batchTotal.reviewed }}</td>
                  <td class="num">{{ batchTotal.pending }}</td>
                </tr>
                <tr v-if="!batchRows.length">
                  <td colspan="4" class="hm-empty-cell">暂无项目数据</td>
                </tr>
              </tbody>
            </table>
            <div class="stat-note">
              「待审核」指尚未纳入任务的待审项目；已纳入任务的项目进入执行流程后不再计入待审核，因此「已评审 +
              待审核」可能小于项目总数。
            </div>
          </template>

          <template v-else>
            <div class="stat-sum">
              <span>已纳入任务 <b>{{ overview?.includedProjectCount ?? 0 }}</b> 个</span>
              <em></em>
              <span>未纳入 <b>{{ overview?.unIncludedCount ?? 0 }}</b> 个</span>
              <em></em>
              <span>覆盖率 <b>{{ overview?.coverageRate ?? 0 }}%</b></span>
            </div>
            <table class="stat-table">
              <thead>
                <tr>
                  <th>任务名称</th>
                  <th style="width: 96px">发布状态</th>
                  <th style="width: 80px">项目数</th>
                  <th style="width: 120px">项目范围</th>
                  <th style="width: 140px">执行轮次</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in coverageRows" :key="row.taskId">
                  <td style="text-align: left; font-weight: 600; color: #1f2937">{{ row.taskName }}</td>
                  <td>
                    <span class="tag" :class="publishTag(row.publishStatus)">{{
                      publishText(row.publishStatus)
                    }}</span>
                  </td>
                  <td class="num">{{ row.projectCount }}</td>
                  <td>{{ row.rangeLabel }}</td>
                  <td>{{ row.execRound || '—' }}</td>
                </tr>
                <tr v-if="!coverageRows.length">
                  <td colspan="5" class="hm-empty-cell">暂无已纳入任务的项目</td>
                </tr>
              </tbody>
            </table>
          </template>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="statVisible = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="quickVisible" class="modal-mask">
      <div class="modal">
        <div class="modal-head">
          <span>设置快捷入口</span>
          <span class="x" @click="quickVisible = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="qk-tip">勾选需展示在首页的菜单入口（仅列出当前角色可访问的末级菜单）。</div>
          <div class="qk-list">
            <label v-for="item in availableQuick" :key="item.code" class="qk-item">
              <input v-model="quickDraft" type="checkbox" :value="item.code" />
              <span>{{ item.name }}</span>
            </label>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="quickVisible = false">取消</button>
          <button class="btn primary" @click="saveQuick">保存</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import {
  fetchHomeBatchStats,
  fetchHomeOverview,
  fetchHomePendingProjects,
  fetchHomeTaskCoverage,
  type HomeBatchStat,
  type HomeOverview,
  type HomePendingProject,
  type HomeRun,
  type HomeTaskCoverage
} from '@/api/home'
import { fetchDicts } from '@/api/system'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

interface QuickDef {
  code: string
  name: string
  desc: string
  perm: string
  path: string
  icon: string
}

const QUICK_KEY = 'home.quick.entries'
const DEFAULT_QUICK = ['task', 'exec', 'rule-def', 'indicator', 'review']

const QUICK_DEFS: QuickDef[] = [
  {
    code: 'task',
    name: '审核任务配置',
    desc: '圈定项目范围并配置任务',
    perm: 'task:list',
    path: '/task/list',
    icon: '<path d="M7 3.7h7.3l3.7 3.7v12.9H7z"/><path d="M14.1 3.7v3.9h3.9"/><path d="M9.7 12.4h4.6M9.7 15.8h3"/>'
  },
  {
    code: 'exec',
    name: '任务执行监控',
    desc: '执行进度、结果与记录',
    perm: 'exec:list',
    path: '/exec/list',
    icon: '<circle cx="12" cy="12" r="8.2"/><path d="M10.2 8.8l5.2 3.2-5.2 3.2z"/>'
  },
  {
    code: 'review',
    name: '人工复核确认',
    desc: '确认 AI 初审结论与意见',
    perm: 'review:workbench',
    path: '/review/workbench',
    icon: '<circle cx="12" cy="12" r="8.2"/><path d="M8.2 12.2 11 15l5-5.4"/>'
  },
  {
    code: 'report',
    name: '项目审核报告管理',
    desc: '报告查看、归档与案例',
    perm: 'report:list',
    path: '/report',
    icon: '<path d="M6 3.6h8.4L19 8.2v12.2H6z"/><path d="M14.2 3.6v4.8H19M9 12.6h7M9 16h4.6"/>'
  },
  {
    code: 'tpl',
    name: '审核报告模板',
    desc: '模板字段与章节配置',
    perm: 'report:template',
    path: '/report/template',
    icon: '<rect x="4.4" y="4.2" width="15.2" height="15.6" rx="2"/><path d="M4.4 9.4h15.2M9.8 9.4v10.4"/>'
  },
  {
    code: 'rule-def',
    name: '评审规则定义',
    desc: '代码逻辑 / 印章识别 / AI 智能体',
    perm: 'rule:list',
    path: '/rule/def',
    icon: '<path d="M12 4.2v15.4M7.8 19.8h8.4M4.5 8.2h15"/><path d="M9 8.2 6 14.1h6zM15 8.2l-3 5.9h6z"/>'
  },
  {
    code: 'rule-ana',
    name: '评审策略管理',
    desc: '分析策略与内置能力',
    perm: 'rule:strategy',
    path: '/rule/strategy',
    icon: '<circle cx="10.6" cy="10.6" r="6"/><path d="M15.2 15.2 20 20"/><path d="M8.2 12.4V9.6M10.6 12.4V7.6M13 12.4v-2"/>'
  },
  {
    code: 'rule-con',
    name: '评审结论管理',
    desc: '项目级结论与汇总规则',
    perm: 'rule:conclusion',
    path: '/rule/conclusion',
    icon: '<path d="M6 3.8h9l3.6 3.6v12.8H6z"/><path d="M9.2 9.4h6.4M9.2 12.8h6.4M9.2 16.2h3.8"/>'
  },
  {
    code: 'indicator',
    name: '审核指标定义',
    desc: '指标分类、配置与试提取',
    perm: 'indicator:list',
    path: '/indicator',
    icon: '<path d="M4.4 20V13M9.1 20V7.5M13.9 20V15.2M18.6 20V10.3"/><path d="M3.2 20.6h17.6"/>'
  },
  {
    code: 'kb',
    name: '债务知识库维护',
    desc: '政策法规与案例入库',
    perm: 'kb:list',
    path: '/kb',
    icon: '<path d="M5.1 5.4a1.7 1.7 0 0 1 1.7-1.7h11.1v16.6H6.8a1.7 1.7 0 0 0-1.7 1.7z"/><path d="M8.5 7.6h6.6M8.5 10.9h6.6"/>'
  },
  {
    code: 'workflow',
    name: '工作流配置',
    desc: '流程编排与节点配置',
    perm: 'workflow:design',
    path: '/workflow/design',
    icon: '<path d="M4.8 4.5h4.4v4.4H4.8zM14.8 15.1h4.4v4.4h-4.4z"/><path d="M7 8.9v5.1a1.5 1.5 0 0 0 1.5 1.5h6.3"/>'
  },
  {
    code: 'data',
    name: '审核结果推送',
    desc: '对接配置与同步记录',
    perm: 'sync:list',
    path: '/sync/log',
    icon: '<path d="M4.1 9.2h13.2M14.5 6.3l3 2.9M19.9 14.8H6.7M9.5 11.9l-3 2.9"/>'
  }
]

const router = useRouter()
const store = useUserStore()

const overview = ref<HomeOverview | null>(null)
const dicts = ref<DictMap>({})

const currentYear = new Date().getFullYear()
const reviewTotal = computed(
  () => (overview.value?.pendingReviewCount ?? 0) + (overview.value?.doingReviewCount ?? 0)
)
const todoCount = computed(() => {
  const review = reviewTotal.value > 0 ? 1 : 0
  const untasked = (overview.value?.unIncludedCount ?? 0) > 0 ? 1 : 0
  return review + untasked
})
const reviewHint = computed(() => {
  if (!overview.value) {
    return 'AI 初审已完成并同步至债务模块，需经办人员确认结论与调整意见'
  }
  const doing = overview.value.doingReviewCount
  const pending = overview.value.pendingReviewCount
  const prefix = doing > 0 ? `待开始 ${pending} 个、复核中 ${doing} 个；` : ''
  return `${prefix}AI 初审已完成并同步至债务模块，需经办人员确认结论与调整意见`
})
const untaskedHint = computed(() => {
  if (!overview.value) {
    return '需新建任务纳入评审，避免漏审'
  }
  const week = overview.value.weekNewPendingCount
  const batches = overview.value.weekNewBatches
  if (!week) {
    return '需新建任务纳入评审，避免漏审'
  }
  return `其中 ${week} 个为本周新增${batches ? `（${batches}）` : ''}，需新建任务纳入评审，避免漏审`
})

const selected = ref<string[]>(loadSelected())
const quickVisible = ref(false)
const quickDraft = ref<string[]>([])

const canAccess = (perm: string) => store.perms.includes(perm)
const availableQuick = computed(() => QUICK_DEFS.filter((item) => canAccess(item.perm)))
const visibleQuick = computed(() =>
  selected.value
    .map((code) => QUICK_DEFS.find((item) => item.code === code))
    .filter((item): item is QuickDef => !!item && canAccess(item.perm))
)

function loadSelected(): string[] {
  try {
    const raw = localStorage.getItem(QUICK_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed)) {
        return parsed.filter((code) => typeof code === 'string')
      }
    }
  } catch {
    // 本地配置损坏时回落到默认入口
  }
  return [...DEFAULT_QUICK]
}

function persistSelected() {
  localStorage.setItem(QUICK_KEY, JSON.stringify(selected.value))
}

function openQuickSettings() {
  quickDraft.value = selected.value.filter((code) => canAccess(quickCodePerm(code)))
  quickVisible.value = true
}

function saveQuick() {
  const chosen = new Set(quickDraft.value)
  const next = selected.value.filter((code) => chosen.has(code) && canAccess(quickCodePerm(code)))
  QUICK_DEFS.forEach((item) => {
    if (chosen.has(item.code) && canAccess(item.perm) && !next.includes(item.code)) {
      next.push(item.code)
    }
  })
  selected.value = next
  persistSelected()
  quickVisible.value = false
  toast(`快捷入口已保存（${next.length} 项）`)
}

function removeQuick(item: QuickDef) {
  selected.value = selected.value.filter((code) => code !== item.code)
  persistSelected()
  toast(`已从快捷入口移除：${item.name}`)
}

function quickCodePerm(code: string) {
  return QUICK_DEFS.find((item) => item.code === code)?.perm || ''
}

function go(path: string) {
  router.push(path)
}

function goTask() {
  router.push('/task/list')
}

function createTask() {
  router.push('/task/create')
}

function openRun(run: HomeRun) {
  if (run.status === 'RUNNING') {
    router.push(`/exec/run/${run.taskId}`)
  } else {
    router.push('/exec/list')
  }
}

const statVisible = ref(false)
const statLoading = ref(false)
const statKind = ref<'pend' | 'total' | 'in'>('pend')
const pendingRows = ref<HomePendingProject[]>([])
const batchRows = ref<HomeBatchStat[]>([])
const coverageRows = ref<HomeTaskCoverage[]>([])

const statTitle = computed(() => {
  if (statKind.value === 'pend') {
    return '待审核项目明细'
  }
  if (statKind.value === 'total') {
    return '项目总数 · 按发行批次分布'
  }
  return '已纳入任务 · 项目覆盖明细'
})

const pendingAmount = computed(() =>
  pendingRows.value.reduce((sum, row) => sum + Number(row.applyAmount || 0), 0)
)

const batchTotal = computed(() =>
  batchRows.value.reduce(
    (sum, row) => ({
      total: sum.total + Number(row.totalCount || 0),
      reviewed: sum.reviewed + Number(row.reviewedCount || 0),
      pending: sum.pending + Number(row.pendingCount || 0)
    }),
    { total: 0, reviewed: 0, pending: 0 }
  )
)

async function openStat(kind: 'pend' | 'total' | 'in') {
  statKind.value = kind
  statVisible.value = true
  statLoading.value = true
  try {
    if (kind === 'pend') {
      pendingRows.value = await fetchHomePendingProjects()
    } else if (kind === 'total') {
      batchRows.value = await fetchHomeBatchStats()
    } else {
      coverageRows.value = await fetchHomeTaskCoverage()
    }
  } finally {
    statLoading.value = false
  }
}

function runText(status?: string) {
  return dictLabel(dicts.value, 'task_exec_status', status || '')
}

function runTag(status?: string) {
  if (status === 'RUNNING') {
    return 'amber'
  }
  if (status === 'INTERRUPTED') {
    return 'red'
  }
  return 'green'
}

function publishText(status: string) {
  return dictLabel(dicts.value, 'task_publish_status', status)
}

function publishTag(status: string) {
  return status === 'PUBLISHED' ? 'green' : 'gray'
}

function timeText(run: HomeRun) {
  if (!run.startTime) {
    return '—'
  }
  const start = run.startTime.slice(5, 16)
  return run.status === 'RUNNING' ? `${start} —` : start
}

async function loadOverview() {
  try {
    overview.value = await fetchHomeOverview()
  } catch {
    // 首页接口异常时保留占位数字，不阻断页面
  }
}

onMounted(async () => {
  await Promise.all([
    loadOverview(),
    fetchDicts(['task_exec_status', 'task_publish_status'])
      .then((data) => {
        dicts.value = data
      })
      .catch(() => undefined)
  ])
})
</script>

<style scoped>
.hm-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin-bottom: 16px;
}
.hm-stat {
  position: relative;
  background: #fff;
  border-radius: 10px;
  padding: 16px 18px 15px;
  box-shadow: 0 1px 4px rgba(16, 24, 40, 0.06);
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.15s, box-shadow 0.15s;
}
.hm-stat::before {
  content: '';
  position: absolute;
  left: 0;
  top: 14px;
  bottom: 14px;
  width: 4px;
  border-radius: 0 3px 3px 0;
  background: #3e7fc0;
}
.hm-stat.a::before {
  background: #c08a2a;
}
.hm-stat.b::before {
  background: #3e7fc0;
}
.hm-stat:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(16, 24, 40, 0.1);
}
.hs-h {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.hs-l {
  font-size: 12.5px;
  color: #6b7280;
  letter-spacing: 0.3px;
}
.hs-ic {
  width: 34px;
  height: 34px;
  padding: 7px;
  border-radius: 9px;
  background: #eef5fc;
  color: #2a6fa8;
  flex: none;
  box-sizing: border-box;
}
.hm-stat.a .hs-ic {
  background: #fdf3e3;
  color: #b4791f;
}
.hm-stat.b .hs-ic {
  background: #eaf2fa;
  color: #185fa5;
}
.hs-n {
  font-size: 30px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.15;
  margin-top: 5px;
  font-variant-numeric: tabular-nums;
  display: inline-block;
  cursor: pointer;
  transition: color 0.14s;
}
.hs-n:hover {
  text-decoration: underline;
  text-decoration-style: dotted;
  text-underline-offset: 5px;
}
.hm-stat .hs-n:hover {
  color: #185fa5;
}
.hm-stat.a .hs-n.amber:hover {
  color: #b45309;
}
.hm-stat.b .hs-n.blue:hover {
  color: #0c447c;
}
.hs-n.amber {
  color: #b45309;
}
.hs-n.blue {
  color: #185fa5;
}
.hs-s {
  font-size: 11.5px;
  color: #9ca3af;
  margin-top: 4px;
}
.hm-todocard {
  padding: 16px 20px 10px;
  border: 1px solid #e5eef8;
  box-shadow: 0 4px 16px rgba(16, 60, 110, 0.07);
}
.hm-todocard h3 {
  margin-bottom: 4px;
}
.td-cnt {
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  background: #c0392b;
  border-radius: 999px;
  padding: 2px 10px;
  letter-spacing: 0.2px;
}
.td-hint {
  margin-left: auto;
  font-size: 11.5px;
  color: #9ca3af;
  font-weight: 400;
}
.hm-todo {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px dashed #eef2f7;
}
.hm-todo.big {
  padding: 14px 6px;
  gap: 14px;
  border-bottom: 1px dashed #e8eff7;
  cursor: pointer;
}
.hm-todo.big .ic {
  width: 40px;
  height: 40px;
  border-radius: 11px;
  background: #fff4e3;
  color: #b45309;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
}
.hm-todo.big .ic.blue {
  background: #eaf2fa;
  color: #185fa5;
}
.hm-todo.big .ic svg {
  width: 21px;
  height: 21px;
  display: block;
}
.hm-todo .tx {
  flex: 1;
  min-width: 0;
}
.hm-todo.big .t1 {
  font-size: 14.5px;
  font-weight: 600;
  color: #17293d;
}
.hm-todo.big .t1 b {
  color: #c0392b;
  font-size: 16px;
  padding: 0 1px;
}
.hm-todo.big .t2 {
  font-size: 12px;
  margin-top: 5px;
  color: #8a97a6;
}
.hm-todo.big .btn-tool {
  margin-left: auto;
  flex: none;
}
.hm-todo.big:hover .btn-tool.line {
  border-color: #9cc3e6;
  background: #edf5fd;
}
.hm-todo-empty {
  padding: 18px 6px 12px;
  font-size: 12.5px;
  color: #9ca3af;
}
.hm-qset {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
}
.hm-qset a {
  cursor: pointer;
}
.hm-quick {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 10px;
}
.hm-qbtn {
  position: relative;
  border-radius: 10px;
  padding: 13px 14px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: transform 0.15s, box-shadow 0.15s, background 0.15s;
}
.hm-qbtn:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 14px rgba(16, 24, 40, 0.09);
}
.hm-qbtn b {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
}
.hm-qbtn b svg {
  width: 15px;
  height: 15px;
  flex: none;
  opacity: 0.9;
}
.hm-qbtn span {
  display: block;
  font-size: 11.5px;
  margin-top: 6px;
  line-height: 1.5;
}
.hm-qbtn .qx {
  position: absolute;
  top: 5px;
  right: 7px;
  width: 17px;
  height: 17px;
  line-height: 15px;
  text-align: center;
  border-radius: 50%;
  background: #eef2f7;
  color: #94a3b8;
  font-size: 11px;
  font-style: normal;
  display: none;
}
.hm-qbtn:hover .qx {
  display: block;
}
.hm-qbtn .qx:hover {
  background: #fde3e3;
  color: #b42318;
}
.hm-qbtn.c0 {
  background: #edf4fc;
  border-color: #d6e5f6;
}
.hm-qbtn.c0 b {
  color: #14568f;
}
.hm-qbtn.c0 span {
  color: #69869f;
}
.hm-qbtn.c0:hover {
  border-color: #a9c9e6;
  background: #e5f0fb;
}
.hm-qbtn.c1 {
  background: #ecf7f1;
  border-color: #cfe8da;
}
.hm-qbtn.c1 b {
  color: #12715a;
}
.hm-qbtn.c1 span {
  color: #6b8c7e;
}
.hm-qbtn.c1:hover {
  border-color: #a8d8c0;
  background: #e4f4ec;
}
.hm-qbtn.c2 {
  background: #fdf4e3;
  border-color: #f1dfbd;
}
.hm-qbtn.c2 b {
  color: #8a5714;
}
.hm-qbtn.c2 span {
  color: #9a8a6c;
}
.hm-qbtn.c2:hover {
  border-color: #e4c88f;
  background: #fbefd9;
}
.hm-qbtn.c3 {
  background: #f2f0fd;
  border-color: #dfd9f8;
}
.hm-qbtn.c3 b {
  color: #5346a8;
}
.hm-qbtn.c3 span {
  color: #817c9e;
}
.hm-qbtn.c3:hover {
  border-color: #c3b9f0;
  background: #ece9fb;
}
.hm-qbtn.c4 {
  background: #e8f6f6;
  border-color: #cde8e8;
}
.hm-qbtn.c4 b {
  color: #10636b;
}
.hm-qbtn.c4 span {
  color: #6c8b8d;
}
.hm-qbtn.c4:hover {
  border-color: #a6d8d8;
  background: #e0f2f2;
}
.hm-qbtn.c5 {
  background: #fdf0f1;
  border-color: #f6d8db;
}
.hm-qbtn.c5 b {
  color: #a03441;
}
.hm-qbtn.c5 span {
  color: #9c7d81;
}
.hm-qbtn.c5:hover {
  border-color: #eab8bd;
  background: #fbe7e9;
}
.hm-q-empty {
  grid-column: 1 / -1;
  font-size: 12px;
  color: #9ca3af;
  padding: 8px 2px;
}
.hm-run-row {
  cursor: pointer;
}
.hm-empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px;
}
.stat-sum {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: #374151;
}
.stat-sum em {
  width: 1px;
  height: 12px;
  background: #e5e7eb;
}
.stat-sum b {
  color: #0c447c;
}
.stat-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.stat-table th,
.stat-table td {
  padding: 8px 10px;
  border-bottom: 1px solid #eef2f7;
  text-align: center;
  color: #374151;
}
.stat-table th {
  background: #f7f9fc;
  font-weight: 500;
  color: #64748b;
}
.stat-table .num {
  font-variant-numeric: tabular-nums;
}
.stat-table .sum-row td {
  background: #f7f9fc;
}
.stat-note {
  margin-top: 12px;
  font-size: 11.5px;
  color: #8a97a6;
  line-height: 1.7;
}
.qk-tip {
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 10px;
}
.qk-list {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 14px;
  max-height: 52vh;
  overflow: auto;
  padding-right: 4px;
}
.qk-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border: 1px solid #e7edf4;
  border-radius: 7px;
  cursor: pointer;
  font-size: 12.5px;
  color: #374151;
}
.qk-item:hover {
  background: #f6fafe;
  border-color: #cfe1f2;
}
.qk-item input {
  accent-color: #185fa5;
}
</style>
