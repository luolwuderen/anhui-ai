import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchAuditAnalysis: vi.fn(),
  fetchAuditCompare: vi.fn(),
  fetchAuditAnomalies: vi.fn(),
  fetchAuditIntegrity: vi.fn(),
  exportAuditIntegrityBreaks: vi.fn(),
  fetchAuditIntegrityTrend: vi.fn(),
  saveAuditIntegritySnapshot: vi.fn(),
  fetchAuditRules: vi.fn(),
  saveAuditRule: vi.fn(),
  deleteAuditRule: vi.fn(),
  evaluateAuditRules: vi.fn(),
  followUpAuditRule: vi.fn(),
  fetchAuditLoginCheck: vi.fn(),
  fetchAuditLogDetail: vi.fn(),
  fetchAuditLogs: vi.fn(),
  fetchAuditModules: vi.fn(),
  fetchAuditObjectDetail: vi.fn(),
  fetchAuditObjectRisk: vi.fn(),
  fetchAuditOperatorBaseline: vi.fn(),
  fetchAuditObjects: vi.fn(),
  fetchAuditDisposals: vi.fn(),
  fetchAuditDisposalSla: vi.fn(),
  compareAuditReports: vi.fn(),
  saveAuditDisposal: vi.fn(),
  deleteAuditDisposal: vi.fn(),
  fetchAuditAttention: vi.fn(),
  fetchAuditReport: vi.fn(),
  fetchAuditReportArchives: vi.fn(),
  fetchAuditReportArchive: vi.fn(),
  fetchAuditTimeline: vi.fn(),
  fetchAuditViews: vi.fn(),
  saveAuditView: vi.fn(),
  deleteAuditView: vi.fn(),
  setDefaultAuditView: vi.fn(),
  fetchAuditExports: vi.fn(),
  exportAuditLogs: vi.fn(),
  fetchDicts: vi.fn()
}))

vi.mock('@/api/system', () => ({
  fetchAuditAnalysis: mocks.fetchAuditAnalysis,
  fetchAuditCompare: mocks.fetchAuditCompare,
  fetchAuditAnomalies: mocks.fetchAuditAnomalies,
  fetchAuditIntegrity: mocks.fetchAuditIntegrity,
  exportAuditIntegrityBreaks: mocks.exportAuditIntegrityBreaks,
  fetchAuditIntegrityTrend: mocks.fetchAuditIntegrityTrend,
  saveAuditIntegritySnapshot: mocks.saveAuditIntegritySnapshot,
  fetchAuditRules: mocks.fetchAuditRules,
  saveAuditRule: mocks.saveAuditRule,
  deleteAuditRule: mocks.deleteAuditRule,
  evaluateAuditRules: mocks.evaluateAuditRules,
  followUpAuditRule: mocks.followUpAuditRule,
  fetchAuditLoginCheck: mocks.fetchAuditLoginCheck,
  fetchAuditLogDetail: mocks.fetchAuditLogDetail,
  fetchAuditLogs: mocks.fetchAuditLogs,
  fetchAuditModules: mocks.fetchAuditModules,
  fetchAuditObjectDetail: mocks.fetchAuditObjectDetail,
  fetchAuditObjectRisk: mocks.fetchAuditObjectRisk,
  fetchAuditOperatorBaseline: mocks.fetchAuditOperatorBaseline,
  fetchAuditObjects: mocks.fetchAuditObjects,
  fetchAuditDisposals: mocks.fetchAuditDisposals,
  fetchAuditDisposalSla: mocks.fetchAuditDisposalSla,
  compareAuditReports: mocks.compareAuditReports,
  saveAuditDisposal: mocks.saveAuditDisposal,
  deleteAuditDisposal: mocks.deleteAuditDisposal,
  fetchAuditAttention: mocks.fetchAuditAttention,
  fetchAuditReport: mocks.fetchAuditReport,
  fetchAuditReportArchives: mocks.fetchAuditReportArchives,
  fetchAuditReportArchive: mocks.fetchAuditReportArchive,
  fetchAuditTimeline: mocks.fetchAuditTimeline,
  fetchAuditViews: mocks.fetchAuditViews,
  saveAuditView: mocks.saveAuditView,
  deleteAuditView: mocks.deleteAuditView,
  setDefaultAuditView: mocks.setDefaultAuditView,
  fetchAuditExports: mocks.fetchAuditExports,
  exportAuditLogs: mocks.exportAuditLogs,
  fetchDicts: mocks.fetchDicts
}))

vi.mock('@/stores/user', () => ({
  useUserStore: () => ({ roleNames: ['审计管理员'] })
}))

import AuditWorkbench from '@/views/system/auditworkbench.vue'

const hourStats = Array.from({ length: 24 }, (_, index) => ({
  label: String(index).padStart(2, '0'),
  num: index === 10 ? 5 : 0,
  extra: index === 10 ? 2 : 0
}))

const analysis = {
  summary: {
    total: 20,
    successCount: 18,
    failCount: 2,
    operatorCount: 4,
    moduleCount: 6,
    exportCount: 2,
    nightCount: 1,
    deniedGrantCount: 1
  },
  previousSummary: {
    total: 10,
    successCount: 8,
    failCount: 4,
    operatorCount: 4,
    moduleCount: 3,
    exportCount: 0,
    nightCount: 0,
    deniedGrantCount: 0
  },
  trend: [
    { label: '12-12', num: 8, extra: 1 },
    { label: '12-13', num: 12, extra: 1 }
  ],
  hourStats,
  moduleStats: [
    { name: '用户管理', num: 10, percent: 100 },
    { name: '角色管理', num: 5, percent: 50 }
  ],
  operatorTop: [{ name: 'auditadmin', num: 12, percent: 100 }],
  resultStats: [
    { name: '成功', num: 18, percent: 90 },
    { name: '失败', num: 2, percent: 10 }
  ],
  thresholds: {
    nightStart: 22,
    nightEnd: 6,
    frequentFactor: 2,
    frequentMin: 3,
    failRate: 20,
    note: '夜间时段 22:00 — 06:00；高频为操作次数达到人均 2 倍且不少于 3 次；失败率预警线 20%。'
  },
  rangeLabel: '2026-12-07 至 2026-12-13',
  previousRangeLabel: '2026-12-01 至 2026-12-06'
}

const compare = {
  rangeLabel: '2026-12-07 至 2026-12-13',
  previousRangeLabel: '2026-12-01 至 2026-12-06',
  modules: {
    label: '模块',
    newCount: 1,
    changedCount: 3,
    increases: [
      { name: '用户授权', current: 6, previous: 0, delta: 6, deltaPercent: null, trend: 'NEW' },
      { name: '用户管理', current: 12, previous: 6, delta: 6, deltaPercent: 100, trend: 'UP' }
    ],
    decreases: [
      { name: '角色管理', current: 2, previous: 5, delta: -3, deltaPercent: -60, trend: 'DOWN' }
    ]
  },
  operators: {
    label: '操作人',
    newCount: 0,
    changedCount: 1,
    increases: [
      { name: 'auditadmin', current: 15, previous: 9, delta: 6, deltaPercent: 67, trend: 'UP' }
    ],
    decreases: []
  },
  note: '上一区间为当前区间等长前移（2026-12-01 至 2026-12-06），口径与当前检索条件一致。'
}

const integrity = {
  total: 20,
  checked: 20,
  linkedCount: 20,
  brokenCount: 0,
  firstBrokenId: null,
  firstBrokenTime: null,
  genesisOk: true,
  limited: false,
  status: 'PASS',
  checkedAt: '2026-12-13 17:40:00',
  note: '校验范围：全部 20 条；逐条比对 prev_hash 与上一条 hash，日志表仅追加写入。'
}

const anomalies = {
  rangeLabel: '2026-12-07 至 2026-12-13',
  failedLoginTotal: 7,
  failedLoginTop: [{ name: 'unknown', num: 4, percent: 100 }],
  frequentOperators: [{ name: 'auditadmin', num: 12, percent: 100 }],
  deniedGrants: [{ name: 'secadmin', num: 2, percent: 100 }],
  nightOperators: [{ name: 'secadmin', num: 1, percent: 100 }],
  thresholds: {
    nightStart: 22,
    nightEnd: 6,
    frequentFactor: 2,
    frequentMin: 3,
    failRate: 20,
    note: '夜间时段 22:00 — 06:00；高频为操作次数达到人均 2 倍且不少于 3 次；失败率预警线 20%。'
  },
  note: '失败登录来自登录日志，其余来自操作日志。'
}

const loginCheck = {
  username: 'unknown',
  rangeLabel: '2026-12-07 至 2026-12-13',
  total: 8,
  failed: 4,
  success: 4,
  activeSessionCount: 1,
  sessionIps: [{ ip: '10.0.0.8', num: 1, lastActiveTime: '2026-12-13T11:20:00' }],
  events: [
    {
      id: 31,
      username: 'unknown',
      ip: '10.0.0.9',
      client: 'Chrome / macOS',
      success: 0,
      failReason: '口令错误',
      createTime: '2026-12-13T11:00:00'
    }
  ],
  note: '登录记录来自登录日志，在线会话按 status=1 实时统计；失败登录 4 次，占 50%。'
}

const timeline = {
  username: 'auditadmin',
  rangeLabel: '2026-12-07 至 2026-12-13',
  events: [
    {
      type: '登录',
      id: 31,
      time: '2026-12-13T11:00:00',
      module: '登录认证',
      action: '登录成功',
      target: 'Chrome / macOS',
      result: 'SUCCESS',
      ip: '10.0.0.8',
      detail: '客户端：Chrome / macOS'
    },
    {
      type: '操作',
      id: 21,
      time: '2026-12-13T10:00:00',
      module: '用户管理',
      action: '新增用户',
      target: 'sys_user#4',
      result: 'SUCCESS',
      ip: '10.0.0.8',
      detail: '新增用户 secadmin'
    }
  ],
  note: '时间线合并操作日志与登录日志，按发生时间倒序，最多展示 60 条；操作记录取该账号精确匹配。'
}

const attention = {
  rangeLabel: '2026-12-07 至 2026-12-13',
  hitCount: 6,
  note: '阈值统一取自系统参数：夜间 22:00 — 06:00；高频为人均 2 倍且不少于 3 次；失败率预警线 20%。命中 6 项，点击命中项可筛出对应明细。',
  items: [
    {
      key: 'failRate',
      level: 'high',
      hit: true,
      title: '失败率超预警线',
      value: 2,
      condition: '10%（预警线 20%）',
      hint: '失败集中在登录认证与越权访问，建议逐条核对失败明细',
      action: 'FILTER_RESULT',
      actionParam: 'FAIL',
      actionLabel: '筛出失败明细'
    },
    {
      key: 'denied',
      level: 'high',
      hit: true,
      title: '越权授予被拒',
      value: 1,
      condition: '命中条件：受保护角色授予被拒至少 1 起',
      hint: '服务端已拒绝并留痕，请核对授权人与目标角色',
      action: 'FILTER_DENIED',
      actionParam: '',
      actionLabel: '筛出授权被拒'
    },
    {
      key: 'night',
      level: 'medium',
      hit: true,
      title: '夜间时段操作',
      value: 1,
      condition: '夜间时段 22:00 — 06:00',
      hint: '夜间操作需人工确认是否为计划内运维',
      action: 'NONE',
      actionParam: '',
      actionLabel: ''
    },
    {
      key: 'frequent',
      level: 'medium',
      hit: true,
      title: '高频操作人',
      value: 1,
      condition: '判定：达到人均 2 倍且不少于 3 次',
      hint: '优先核查 auditadmin 的操作明细与对象分布',
      action: 'FILTER_OPERATOR',
      actionParam: 'auditadmin',
      actionLabel: '筛出该操作人明细'
    },
    {
      key: 'failedLogin',
      level: 'medium',
      hit: true,
      title: '失败登录',
      value: 3,
      condition: '来源 sys_login_log，按账号聚合失败次数',
      hint: '点击查看该账号的登录核查与行为时间线',
      action: 'LOGIN_CHECK',
      actionParam: 'unknown',
      actionLabel: '查看登录核查'
    },
    {
      key: 'export',
      level: 'info',
      hit: true,
      title: '导出操作留痕',
      value: 2,
      condition: '导出操作全部留痕，命中即提示核查',
      hint: '导出行为已记录，可按关键字筛出导出明细',
      action: 'FILTER_KEYWORD',
      actionParam: '导出',
      actionLabel: '筛出导出明细'
    }
  ]
}

const report = {
  title: '审计摘要报告',
  rangeLabel: '2026-12-07 至 2026-12-13',
  generatedAt: '2026-12-13 18:00:00',
  html: '<!DOCTYPE html><html><body><h1>审计摘要报告</h1></body></html>'
}

const objectList = {
  rangeLabel: '2026-12-07 至 2026-12-13',
  note: '按模块 + 操作对象聚合，取操作次数 TOP 12；点击对象可查看该对象在当前区间内的全部操作与首末操作时间。',
  objects: [
    {
      module: '用户管理',
      target: 'sys_user#5',
      num: 6,
      operatorCount: 2,
      failCount: 1,
      firstTime: '2026-12-11T08:00:00',
      lastTime: '2026-12-13T10:00:00'
    }
  ]
}

const objectRisk = {
  rangeLabel: '2026-12-07 至 2026-12-13',
  candidateCount: 2,
  highCount: 1,
  mediumCount: 1,
  note: '风险分 = 失败比 40% + 夜间占比 20% + 越权关联 20% + 高频变更 20%；候选池为区间内操作次数前 200 个对象。',
  objects: [
    {
      module: '用户授权',
      target: 'sys_role#2',
      account: null,
      num: 10,
      operatorCount: 3,
      failCount: 6,
      nightCount: 3,
      deniedCount: 2,
      firstTime: '2026-12-11T02:00:00',
      lastTime: '2026-12-13T03:00:00',
      failRate: 60,
      nightRate: 30,
      numRatio: 1.4,
      riskScore: 78,
      riskLevel: 'high',
      reasons: ['失败率 60%（预警线 20%）', '夜间操作 3 次，占比 30%', '越权授予被拒 2 次'],
      advice: '优先核查：调取该对象操作明细与关联账号登录记录，确认失败原因与夜间操作授权依据'
    },
    {
      module: '用户管理',
      target: 'sys_user#5',
      account: 'secadmin',
      num: 8,
      operatorCount: 2,
      failCount: 1,
      nightCount: 0,
      deniedCount: 0,
      firstTime: '2026-12-12T09:00:00',
      lastTime: '2026-12-13T10:00:00',
      failRate: 13,
      nightRate: 0,
      numRatio: 1.1,
      riskScore: 31,
      riskLevel: 'medium',
      reasons: ['失败率 13%（预警线 20%）'],
      advice: '建议抽查：核对近期失败操作与夜间时段是否属于计划外变更',
      disposalId: 21,
      disposalStatus: 'CONFIRMED',
      disposalStatusLabel: '已核查',
      disposalRemark: '已核对授权记录',
      disposalHandler: 'auditadmin',
      disposalHandleTime: '2026-12-13T18:00:00'
    }
  ]
}

const objectDetail = {
  module: '用户管理',
  target: 'sys_user#5',
  account: 'secadmin',
  rangeLabel: '2026-12-07 至 2026-12-13',
  total: 6,
  successCount: 5,
  failCount: 1,
  operatorCount: 2,
  firstTime: '2026-12-11T08:00:00',
  lastTime: '2026-12-13T10:00:00',
  events: [
    {
      type: '登录',
      id: 31,
      time: '2026-12-13T11:00:00',
      module: '登录认证',
      action: '登录失败',
      target: 'Chrome / macOS',
      result: 'FAIL',
      ip: '10.0.0.9',
      detail: '失败原因：口令错误'
    },
    {
      type: '操作',
      id: 21,
      time: '2026-12-13T10:00:00',
      module: '用户管理',
      action: '锁定账号',
      target: 'sys_user#5',
      result: 'SUCCESS',
      ip: '10.0.0.8',
      detail: '执行成功'
    }
  ],
  note: '对象为用户实体，已关联账号 secadmin 的登录事件；操作与登录事件合并后按时间倒序，最多展示 100 条。'
}

const detail = {
  id: 22,
  createTime: '2026-12-13T10:12:00',
  username: 'auditadmin',
  module: '操作日志',
  action: '导出操作日志',
  target: 'sys_audit_log',
  result: 'SUCCESS',
  ip: '10.0.0.8',
  detail: '导出 20 条',
  prevHash: 'h1',
  hash: 'h2',
  prevId: 21,
  nextId: null,
  genesis: false,
  prevMatches: true,
  nextMatches: null,
  status: 'PASS',
  note: '上一条 #21 的 hash 与当前 prev_hash 一致；当前为最后一条记录，无后继可比对。'
}

const logs = {
  total: 2,
  records: [
    {
      id: 22,
      createTime: '2026-12-13T10:12:00',
      username: 'auditadmin',
      module: '操作日志',
      action: '导出操作日志',
      target: 'sys_audit_log',
      result: 'SUCCESS',
      ip: '10.0.0.8',
      detail: '导出 20 条'
    },
    {
      id: 21,
      createTime: '2026-12-13T09:58:00',
      username: 'secadmin',
      module: '用户授权',
      action: '授予角色',
      target: 'sys_user#4',
      result: 'FAIL',
      ip: '10.0.0.9',
      detail: '受保护角色不可授予'
    }
  ]
}

async function mountPage() {
  const wrapper = mount(AuditWorkbench)
  await flushPromises()
  return wrapper
}

describe('审计工作台', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchAuditAnalysis.mockResolvedValue(analysis)
    mocks.fetchAuditCompare.mockResolvedValue(compare)
    mocks.fetchAuditAnomalies.mockResolvedValue(anomalies)
    mocks.fetchAuditIntegrity.mockResolvedValue(integrity)
    mocks.exportAuditIntegrityBreaks.mockResolvedValue(new Blob(['日志ID']))
    mocks.fetchAuditIntegrityTrend.mockResolvedValue({
      snapshots: [],
      passCount: 0,
      failCount: 0,
      worsened: false,
      brokenDelta: 0,
      note: ''
    })
    mocks.saveAuditIntegritySnapshot.mockResolvedValue({ id: 1 })
    mocks.fetchAuditRules.mockResolvedValue([])
    mocks.saveAuditRule.mockResolvedValue({ id: 1 })
    mocks.deleteAuditRule.mockResolvedValue(undefined)
    mocks.evaluateAuditRules.mockResolvedValue({
      rangeLabel: '2026-12-07 至 2026-12-13',
      evaluatedCount: 0,
      hitCount: 0,
      hits: [],
      note: ''
    })
    mocks.followUpAuditRule.mockResolvedValue({ objectLabel: '审计规则 · sys_audit_rule#1' })
    mocks.fetchAuditLoginCheck.mockResolvedValue(loginCheck)
    mocks.fetchAuditLogDetail.mockResolvedValue(detail)
    mocks.fetchAuditLogs.mockResolvedValue(logs)
    mocks.fetchAuditModules.mockResolvedValue(['用户管理', '角色管理', '操作日志'])
    mocks.fetchAuditObjects.mockResolvedValue(objectList)
    mocks.fetchAuditObjectRisk.mockResolvedValue(objectRisk)
    mocks.fetchAuditOperatorBaseline.mockResolvedValue({
      rangeLabel: '2026-12-07 至 2026-12-13',
      baseline: { total: 0, operatorCount: 0, failCount: 0, failRate: 0, nightRate: 0, avgOps: 0 },
      candidateCount: 0,
      highCount: 0,
      mediumCount: 0,
      operators: [],
      note: '基线取同一筛选条件下的区间整体'
    })
    mocks.fetchAuditDisposals.mockResolvedValue([])
    mocks.compareAuditReports.mockResolvedValue(null)
    mocks.fetchAuditDisposalSla.mockResolvedValue({
      slaHours: 24,
      total: 0,
      followUpCount: 0,
      confirmedCount: 0,
      falsePositiveCount: 0,
      closedCount: 0,
      closeRate: 0,
      overdueCount: 0,
      avgCloseHours: null,
      oldestPendingHours: null,
      overdue: [],
      handlers: [],
      generatedAt: '',
      note: ''
    })
    mocks.saveAuditDisposal.mockResolvedValue({ id: 21 })
    mocks.deleteAuditDisposal.mockResolvedValue(undefined)
    mocks.fetchAuditObjectDetail.mockResolvedValue(objectDetail)
    mocks.fetchAuditAttention.mockResolvedValue(attention)
    mocks.fetchAuditReport.mockResolvedValue(report)
    mocks.fetchAuditReportArchives.mockResolvedValue([])
    mocks.fetchAuditReportArchive.mockResolvedValue({ id: 31, html: '<html>归档报告</html>' })
    mocks.fetchAuditTimeline.mockResolvedValue(timeline)
    mocks.fetchAuditViews.mockResolvedValue([])
    mocks.fetchAuditExports.mockResolvedValue([])
    mocks.exportAuditLogs.mockResolvedValue(new Blob(['日志ID']))
    mocks.fetchDicts.mockResolvedValue({
      audit_result: [
        { code: 'SUCCESS', name: '成功', remark: 'green' },
        { code: 'FAIL', name: '失败', remark: 'red' }
      ]
    })
    globalThis.URL.createObjectURL = vi.fn(() => 'blob:audit')
    globalThis.URL.revokeObjectURL = vi.fn()
  })

  it('展示筛选口径下的规模、分布与明细', async () => {
    const wrapper = await mountPage()

    expect(wrapper.find('.aw-hero-main h2').text()).toContain('审计管理员')
    expect(wrapper.find('.aw-hero-main p').exists()).toBe(false)
    expect(wrapper.findAll('.aw-kpi')).toHaveLength(6)
    expect(wrapper.findAll('.aw-kpi')[0].find('.n').text()).toBe('20')
    expect(wrapper.text()).toContain('2026-12-07 至 2026-12-13')
    expect(wrapper.text()).toContain('用户管理')
    expect(wrapper.find('.aw-top .acc').text()).toBe('auditadmin')
    expect(wrapper.text()).toContain('auditadmin')
    expect(wrapper.text()).toContain('受保护角色不可授予')
    expect(wrapper.find('.tag.green').text()).toBe('校验通过')
    expect(mocks.fetchAuditLogs).toHaveBeenCalledWith(
      expect.objectContaining({ pageNum: 1, pageSize: 10 })
    )
  })

  it('展示哈希链断点明细并支持下钻与导出', async () => {
    mocks.fetchAuditIntegrity.mockResolvedValue({
      ...integrity,
      status: 'FAIL',
      brokenCount: 1,
      firstBrokenId: 22,
      firstBrokenTime: '2026-12-13 10:00:00',
      breakTruncated: false,
      breaks: [
        {
          id: 22,
          createTime: '2026-12-13T10:00:00',
          username: 'auditadmin',
          module: '操作日志',
          action: '查询',
          target: 'sys_user#5',
          result: 'SUCCESS',
          ip: '10.0.0.8',
          breakType: 'CHAIN',
          breakTypeLabel: '链式断开',
          prevHash: 'tampered-hash-value',
          expectedHash: 'h21-expected-value',
          hash: 'h22-value'
        }
      ]
    })

    const wrapper = await mountPage()
    const openButton = wrapper.findAll('.aw-broken button').find((button) => button.text().includes('断点明细'))
    await openButton!.trigger('click')
    await flushPromises()

    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('哈希链断点 · 共 1 条')
    expect(drawer.text()).toContain('链式断开')
    expect(drawer.text()).toContain('#22')
    expect(drawer.text()).toContain('记录 prev：tampered')
    expect(drawer.text()).toContain('应然：h21-expected')

    const drillButton = drawer.findAll('button').find((button) => button.text().includes('下钻'))
    await drillButton!.trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditLogDetail).toHaveBeenCalledWith(22)

    const exportButton = wrapper.findAll('.aw-broken button').find((button) => button.text().includes('导出清单'))
    await exportButton!.trigger('click')
    await flushPromises()

    expect(mocks.exportAuditIntegrityBreaks).toHaveBeenCalledTimes(1)
    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
  })

  it('模块、操作人与时段图表支持联动筛选明细', async () => {
    const wrapper = await mountPage()

    await wrapper.findAll('.aw-kv.clickable')[0].trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditAnalysis).toHaveBeenLastCalledWith(
      expect.objectContaining({ module: '用户管理', keyword: undefined, username: undefined })
    )

    const filterButton = wrapper.find('.aw-top-filter')
    await filterButton.trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditAnalysis).toHaveBeenLastCalledWith(
      expect.objectContaining({ username: 'auditadmin', module: undefined, keyword: undefined })
    )
    expect(mocks.fetchAuditTimeline).not.toHaveBeenCalled()

    await wrapper.findAll('.aw-bars-hour .col')[10].trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ hour: 10, pageNum: 1 })
    )
    expect(wrapper.text()).toContain('时段 10:00 — 11:00')

    await wrapper.find('.aw-hour-tag').trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ hour: undefined })
    )
    expect(wrapper.text()).not.toContain('时段 10:00 — 11:00')
  })

  it('可留存完整性快照并展示校验趋势', async () => {
    mocks.fetchAuditIntegrityTrend.mockResolvedValue({
      snapshots: [
        {
          id: 2,
          total: 1200,
          checked: 1200,
          linkedCount: 1199,
          brokenCount: 1,
          firstBrokenId: 22,
          breakIds: [22],
          genesisOk: true,
          limited: false,
          status: 'FAIL',
          checkedAt: '2026-12-13T11:00:00',
          operator: 'auditadmin'
        },
        {
          id: 1,
          total: 1200,
          checked: 1200,
          linkedCount: 1200,
          brokenCount: 0,
          firstBrokenId: null,
          breakIds: [],
          genesisOk: true,
          limited: false,
          status: 'PASS',
          checkedAt: '2026-12-13T10:00:00',
          operator: 'auditadmin'
        }
      ],
      passCount: 1,
      failCount: 1,
      latestStatus: 'FAIL',
      latestCheckedAt: '2026-12-13 11:00:00',
      worsened: true,
      brokenDelta: 1,
      note: '按校验时间倒序展示最近 20 次留存快照'
    })

    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('校验趋势 · 通过 1 / 失败 1')
    expect(wrapper.text()).toContain('较上次恶化 +1')

    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('校验并留存'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.saveAuditIntegritySnapshot).toHaveBeenCalledTimes(1)
    expect(mocks.fetchAuditIntegrityTrend).toHaveBeenCalledTimes(2)
  })

  it('可新增、评估并删除自定义异常规则', async () => {
    mocks.fetchAuditRules.mockResolvedValue([
      {
        id: 1,
        name: '失败率偏高',
        metric: 'FAIL_RATE',
        metricLabel: '失败率(%)',
        comparator: 'GTE',
        comparatorLabel: '≥',
        threshold: '20',
        enabled: true,
        conditionText: '失败率(%) ≥ 20',
        createdBy: 'auditadmin',
        createTime: '2026-12-13 10:00:00'
      }
    ])
    mocks.evaluateAuditRules.mockResolvedValue({
      rangeLabel: '2026-12-07 至 2026-12-13',
      evaluatedCount: 1,
      hitCount: 1,
      hits: [
        {
          ruleId: 1,
          name: '失败率偏高',
          metricLabel: '失败率(%)',
          conditionText: '失败率(%) ≥ 20',
          metricValue: '25.5',
          threshold: '20',
          hit: true
        }
      ],
      note: '按当前区间的日志统计指标评估启用规则'
    })

    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('失败率(%) ≥ 20')

    const evalButton = wrapper.findAll('button').find((button) => button.text().includes('评估命中'))
    await evalButton!.trigger('click')
    await flushPromises()
    expect(mocks.evaluateAuditRules).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.aw-rule-hit').text()).toContain('当前 25.5')

    const followButton = wrapper
      .findAll('.aw-rule-hit button')
      .find((button) => button.text().includes('登记跟进'))
    await followButton!.trigger('click')
    await flushPromises()
    expect(mocks.followUpAuditRule).toHaveBeenCalledWith(1, expect.anything())

    await wrapper.findAll('.aw-rule-form input')[0].setValue('夜间操作突增')
    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('新增规则'))
    await saveButton!.trigger('click')
    await flushPromises()
    expect(mocks.saveAuditRule).toHaveBeenCalledWith(
      expect.objectContaining({ name: '夜间操作突增', metric: 'FAIL_RATE', comparator: 'GTE' })
    )
    expect(mocks.fetchAuditRules).toHaveBeenCalledTimes(2)

    const deleteButton = wrapper.findAll('.aw-rule-row button').find((button) => button.text().includes('删除'))
    await deleteButton!.trigger('click')
    await flushPromises()
    expect(mocks.deleteAuditRule).toHaveBeenCalledWith(1)
  })

  it('展示处置时效看板并支持切换超时阈值', async () => {
    mocks.fetchAuditDisposalSla.mockResolvedValue({
      slaHours: 24,
      total: 4,
      followUpCount: 2,
      confirmedCount: 1,
      falsePositiveCount: 1,
      closedCount: 2,
      closeRate: 50,
      overdueCount: 1,
      avgCloseHours: 3.5,
      oldestPendingHours: 50,
      overdue: [
        {
          id: 1,
          module: '用户管理',
          target: 'sys_user#1',
          objectLabel: '用户管理 · sys_user#1',
          handler: 'alice',
          createTime: '2026-12-11 09:00:00',
          pendingHours: 50
        }
      ],
      handlers: [
        { handler: 'alice', total: 2, closedCount: 1, followUpCount: 1, overdueCount: 1, avgCloseHours: 6 }
      ],
      generatedAt: '2026-12-13 12:00:00',
      note: '闭环指已核查或误报'
    })

    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('闭环率 50%')
    expect(wrapper.find('.aw-sla-od').text()).toContain('超时 50h')
    expect(wrapper.find('.aw-sla-od').text()).toContain('用户管理 · sys_user#1')
    expect(mocks.fetchAuditDisposalSla).toHaveBeenNthCalledWith(1, 24)

    await wrapper.find('.aw-sla-bar select').setValue('48')
    await flushPromises()
    expect(mocks.fetchAuditDisposalSla).toHaveBeenLastCalledWith(48)
  })

  it('支持归档报告两两对比', async () => {
    mocks.fetchAuditReportArchives.mockResolvedValue([
      {
        id: 1,
        title: '审计摘要报告',
        rangeLabel: '2026-12-01 至 2026-12-07',
        totalCount: 100,
        failCount: 10,
        conditionText: '全部日志',
        generatedBy: 'auditadmin',
        createTime: '2026-12-07 10:00:00'
      },
      {
        id: 2,
        title: '审计摘要报告',
        rangeLabel: '2026-12-07 至 2026-12-13',
        totalCount: 120,
        failCount: 24,
        conditionText: '全部日志',
        generatedBy: 'auditadmin',
        createTime: '2026-12-13 10:00:00'
      }
    ])
    mocks.compareAuditReports.mockResolvedValue({
      left: { id: 1, totalCount: 100, failCount: 10 },
      right: { id: 2, totalCount: 120, failCount: 24 },
      totalDelta: 20,
      failDelta: 14,
      leftFailRate: 10,
      rightFailRate: 20,
      failRateDelta: 10,
      modules: {
        label: '模块',
        newCount: 0,
        changedCount: 1,
        increases: [{ name: '用户管理', delta: 6 }],
        decreases: []
      },
      operators: { label: '操作人', newCount: 0, changedCount: 0, increases: [], decreases: [] },
      note: '差异方向为对照（右）- 基准（左）'
    })

    const wrapper = await mountPage()
    const openButton = wrapper.findAll('button').find((button) => button.text() === '报告归档')
    await openButton!.trigger('click')
    await flushPromises()

    const selects = wrapper.findAll('.aw-arc-cmp select')
    await selects[0].setValue('1')
    await selects[1].setValue('2')
    const compareButton = wrapper.findAll('button').find((button) => button.text() === '对比')
    await compareButton!.trigger('click')
    await flushPromises()

    expect(mocks.compareAuditReports).toHaveBeenCalledWith(1, 2)
    expect(wrapper.find('.aw-arc-cmp-result').text()).toContain('100 → 120')
    expect(wrapper.find('.aw-arc-cmp-result').text()).toContain('用户管理 +6')
  })

  it('展示环比、24 小时分布与异常核查', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('环比 +100%')
    expect(wrapper.text()).toContain('环比 -50%')
    expect(wrapper.text()).toContain('环比持平')
    expect(wrapper.findAll('.aw-bars-hour .col')).toHaveLength(24)
    expect(wrapper.text()).toContain('失败登录 TOP')
    expect(wrapper.text()).toContain('unknown')
    expect(wrapper.text()).toContain('越权授予被拒')
    expect(wrapper.find('.aw-an-row').text()).toContain('unknown')
  })

  it('点击核查项按失败结果筛出明细', async () => {
    const wrapper = await mountPage()

    await wrapper.findAll('.aw-risk')[0].trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditAnalysis).toHaveBeenLastCalledWith(expect.objectContaining({ result: 'FAIL' }))
    expect(mocks.fetchAuditLogs).toHaveBeenLastCalledWith(expect.objectContaining({ result: 'FAIL' }))
  })

  it('展示阈值命中关注清单与阈值口径', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('阈值命中关注清单')
    expect(wrapper.text()).toContain('失败率超预警线')
    expect(wrapper.text()).toContain('命中 6 项')
    expect(wrapper.findAll('.aw-risk')).toHaveLength(6)
    expect(wrapper.find('.aw-risk.clickable').text()).toContain('筛出失败明细')
    expect(wrapper.text()).toContain('夜间 22:00 — 06:00')
  })

  it('点击高频操作人命中项按账号筛出明细', async () => {
    const wrapper = await mountPage()

    const target = wrapper
      .findAll('.aw-risk')
      .find((item) => item.text().includes('高频操作人'))
    await target!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ username: 'auditadmin', result: undefined })
    )
  })

  it('点击高频操作人行按账号筛出明细', async () => {
    const wrapper = await mountPage()

    await wrapper.findAll('.aw-an-row')[1].trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ username: 'auditadmin', result: undefined })
    )
    expect(mocks.fetchAuditAnomalies).toHaveBeenLastCalledWith(
      expect.objectContaining({ startDate: undefined, endDate: undefined })
    )
  })

  it('点击失败登录行打开登录核查抽屉', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-an-row').trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLoginCheck).toHaveBeenCalledWith(
      expect.objectContaining({ username: 'unknown', startDate: undefined, endDate: undefined })
    )
    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('登录核查 · unknown')
    expect(drawer.text()).toContain('在线会话')
    expect(drawer.text()).toContain('10.0.0.8')
    expect(drawer.text()).toContain('口令错误')
    expect(drawer.text()).toContain('占 50%')
  })

  it('点击操作人 TOP 打开行为时间线', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-top.clickable').trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditTimeline).toHaveBeenCalledWith(
      expect.objectContaining({ username: 'auditadmin', startDate: undefined, endDate: undefined })
    )
    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('行为时间线 · auditadmin')
    expect(drawer.text()).toContain('用户管理')
    expect(drawer.text()).toContain('新增用户')
    expect(drawer.text()).toContain('登录成功')
  })

  it('展示操作人行为基线并支持下钻时间线', async () => {
    mocks.fetchAuditOperatorBaseline.mockResolvedValue({
      rangeLabel: '2026-12-07 至 2026-12-13',
      baseline: { total: 30, operatorCount: 2, failCount: 8, failRate: 27, nightRate: 20, avgOps: 15 },
      candidateCount: 2,
      highCount: 1,
      mediumCount: 0,
      operators: [
        {
          username: 'auditadmin',
          num: 20,
          failCount: 8,
          failRate: 40,
          nightCount: 6,
          nightRate: 30,
          deniedCount: 2,
          moduleCount: 2,
          opsShare: 67,
          opsRatio: 1.3,
          topModule: '用户管理',
          topModuleShare: 60,
          topHours: ['10:00', '22:00'],
          deviationScore: 78,
          deviationLevel: 'high',
          reasons: ['失败率 40%（基线 27%，预警线 20%）'],
          advice: '优先核查：调取该账号行为时间线与登录记录'
        }
      ],
      note: '基线取同一筛选条件下的区间整体'
    })

    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('操作人行为基线')
    expect(wrapper.text()).toContain('基线失败率 27%')
    const row = wrapper.find('.aw-base-row')
    expect(row.text()).toContain('auditadmin')
    expect(row.text()).toContain('高偏离')
    expect(row.text()).toContain('10:00、22:00')
    expect(row.text()).toContain('用户管理（60%）')

    await row.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditTimeline).toHaveBeenCalledWith(
      expect.objectContaining({ username: 'auditadmin' })
    )
  })

  it('生成审计摘要并支持下载 HTML', async () => {
    const wrapper = await mountPage()

    const reportButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text().includes('审计摘要'))
    expect(reportButton).toBeTruthy()
    await reportButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditReport).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: undefined, startDate: undefined })
    )
    const frame = wrapper.find('iframe.aw-report-frame')
    expect(frame.exists()).toBe(true)
    expect(frame.attributes('srcdoc')).toContain('审计摘要报告')

    const downloadButton = wrapper
      .findAll('.aw-report-actions button')
      .find((button) => button.text().includes('下载 HTML'))
    await downloadButton!.trigger('click')

    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
  })

  it('展示报告归档并支持回看归档 HTML', async () => {
    mocks.fetchAuditReportArchives.mockResolvedValue([
      {
        id: 31,
        title: '审计摘要报告',
        rangeLabel: '2026-12-07 至 2026-12-13',
        totalCount: 20,
        failCount: 2,
        generatedBy: 'auditadmin',
        createTime: '2026-12-13T18:30:00',
        conditionText: '模块 用户管理 · 结果 失败'
      }
    ])
    mocks.fetchAuditReportArchive.mockResolvedValue({
      id: 31,
      title: '审计摘要报告',
      rangeLabel: '2026-12-07 至 2026-12-13',
      totalCount: 20,
      failCount: 2,
      generatedBy: 'auditadmin',
      createTime: '2026-12-13 18:30:00',
      conditionText: '模块 用户管理 · 结果 失败',
      html: '<html>归档报告</html>'
    })

    const wrapper = await mountPage()
    const archiveButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text().includes('报告归档'))
    await archiveButton!.trigger('click')
    await flushPromises()

    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('报告归档 · 最近 1 份')
    expect(drawer.text()).toContain('模块 用户管理')
    expect(drawer.text()).toContain('失败 2 条')
    expect(mocks.fetchAuditReportArchives).toHaveBeenCalledTimes(1)

    const reviewButton = drawer
      .findAll('button')
      .find((button) => button.text().includes('回看'))
    await reviewButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditReportArchive).toHaveBeenCalledWith(31)
    const frame = wrapper.find('iframe.aw-report-frame')
    expect(frame.exists()).toBe(true)
    expect(frame.attributes('srcdoc')).toContain('归档报告')
  })

  it('展示阈值口径并在失败率超预警线时标记', async () => {
    mocks.fetchAuditAnalysis.mockResolvedValue({
      ...analysis,
      thresholds: { ...analysis.thresholds, failRate: 5 }
    })

    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('22:00 — 06:00')
    expect(wrapper.text()).toContain('阈值口径')
    expect(wrapper.text()).toContain('失败率预警线 20%')
    expect(wrapper.text()).toContain('超预警线 5%')
  })

  it('点击明细行打开哈希追溯详情并可切换上一条', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-row-click').trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLogDetail).toHaveBeenCalledWith(22)
    expect(wrapper.find('.aw-drawer').text()).toContain('哈希链关系一致')
    expect(wrapper.find('.aw-drawer').text()).toContain('h2')
    expect(wrapper.find('.aw-drawer').text()).toContain('导出 20 条')

    const navButtons = wrapper.findAll('.aw-chain-nav button')
    await navButtons[0].trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLogDetail).toHaveBeenLastCalledWith(21)
  })

  it('按当前条件导出 CSV', async () => {
    const wrapper = await mountPage()

    const exportButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text().includes('导出 CSV'))
    expect(exportButton).toBeTruthy()
    await exportButton!.trigger('click')
    await flushPromises()

    expect(mocks.exportAuditLogs).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: undefined, startDate: undefined })
    )
    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
  })

  it('哈希链存在断点时展示断点并可重新校验', async () => {
    mocks.fetchAuditIntegrity.mockResolvedValue({
      ...integrity,
      brokenCount: 1,
      linkedCount: 19,
      firstBrokenId: 22,
      firstBrokenTime: '2026-12-13 10:12:00',
      status: 'FAIL'
    })

    const wrapper = await mountPage()

    expect(wrapper.find('.tag.red').text()).toBe('发现断点')
    expect(wrapper.find('.aw-broken').text()).toContain('#22')
    expect(wrapper.find('.aw-broken').text()).toContain('2026-12-13 10:12:00')

    const refreshButton = wrapper
      .findAll('.aw-integrity-actions button')
      .find((button) => button.text().includes('重新校验'))
    await refreshButton!.trigger('click')
    await flushPromises()
    expect(mocks.fetchAuditIntegrity).toHaveBeenCalledTimes(2)
  })

  it('无日志时展示空态', async () => {
    mocks.fetchAuditLogs.mockResolvedValue({ total: 0, records: [] })

    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('暂无操作日志')
  })

  it('日志接口异常时提示加载失败', async () => {
    mocks.fetchAuditLogs.mockRejectedValue(new Error('boom'))

    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('日志加载失败，请稍后重试')
  })

  it('展示对象追踪聚合并下钻对象全生命周期', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('对象追踪')
    expect(wrapper.text()).toContain('sys_user#5')
    expect(mocks.fetchAuditObjects).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: undefined, startDate: undefined })
    )

    await wrapper.find('.aw-obj-row').trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditObjectDetail).toHaveBeenCalledWith(
      expect.objectContaining({ module: '用户管理', target: 'sys_user#5' })
    )
    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('对象全生命周期 · sys_user#5')
    expect(drawer.text()).toContain('关联账号 secadmin')
    expect(drawer.findAll('.aw-tl')).toHaveLength(2)
    expect(drawer.text()).toContain('锁定账号')
  })

  it('展示对象风险画像并标注等级与处置建议', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('操作对象风险画像')
    expect(wrapper.text()).toContain('高风险 1 项')
    expect(wrapper.text()).toContain('中风险 1 项')
    expect(mocks.fetchAuditObjectRisk).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: undefined, startDate: undefined })
    )

    const rows = wrapper.findAll('.aw-ork-row')
    expect(rows).toHaveLength(2)
    expect(rows[0].find('.tag.red').text()).toBe('高风险')
    expect(rows[0].text()).toContain('78')
    expect(rows[0].text()).toContain('越权授予被拒 2 次')
    expect(rows[0].text()).toContain('优先核查')
    expect(rows[1].find('.tag.amber').text()).toBe('中风险')
    expect(rows[1].text()).toContain('secadmin')
  })

  it('点击风险对象行下钻全生命周期', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-ork-row').trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditObjectDetail).toHaveBeenCalledWith(
      expect.objectContaining({ module: '用户授权', target: 'sys_role#2' })
    )
  })

  it('展示区间对比与新增异常源', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('区间对比与新增异常源')
    expect(wrapper.text()).toContain('2026-12-01 至 2026-12-06')
    expect(mocks.fetchAuditCompare).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: undefined, startDate: undefined })
    )

    const rows = wrapper.findAll('.aw-cmp-row')
    expect(rows).toHaveLength(4)
    expect(rows[0].text()).toContain('用户授权')
    expect(rows[0].text()).toContain('新增')
    expect(rows[1].text()).toContain('+6')
    expect(rows[1].text()).toContain('+100%')
    expect(rows[2].text()).toContain('角色管理')
    expect(rows[2].text()).toContain('-3')
    expect(rows[3].text()).toContain('auditadmin')
  })

  it('关键字查询后重新加载区间对比', async () => {
    const wrapper = await mountPage()
    mocks.fetchAuditCompare.mockClear()

    await wrapper.find('.aw-filters input').setValue('导出')
    const queryButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text() === '查询')
    await queryButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditCompare).toHaveBeenLastCalledWith(
      expect.objectContaining({ keyword: '导出' })
    )
  })

  it('风险画像展示处置状态并按状态筛选', async () => {
    const wrapper = await mountPage()

    const rows = wrapper.findAll('.aw-ork-row')
    expect(rows[0].text()).toContain('未处置')
    expect(rows[1].text()).toContain('已核查')

    await wrapper.find('.aw-ork-bar select').setValue('NONE')
    await flushPromises()

    expect(mocks.fetchAuditObjectRisk).toHaveBeenLastCalledWith(
      expect.objectContaining({ disposal: 'NONE' })
    )
  })

  it('登记对象处置并刷新风险画像', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-ork-btn').trigger('click')
    await flushPromises()

    const modal = wrapper.find('.aw-modal')
    expect(modal.text()).toContain('对象核查处置')
    expect(modal.text()).toContain('用户授权')

    await modal.find('select').setValue('FALSE_POSITIVE')
    await modal.find('textarea').setValue('确认是误报')
    const saveButton = modal.findAll('button').find((button) => button.text() === '保存')
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.saveAuditDisposal).toHaveBeenCalledWith({
      module: '用户授权',
      target: 'sys_role#2',
      status: 'FALSE_POSITIVE',
      remark: '确认是误报'
    })
    expect(mocks.fetchAuditObjectRisk).toHaveBeenCalledTimes(2)
  })

  it('查看处置记录并撤销处置', async () => {
    mocks.fetchAuditDisposals.mockResolvedValue([
      {
        id: 31,
        module: '用户管理',
        target: 'sys_user#5',
        objectLabel: '用户管理 · sys_user#5',
        status: 'CONFIRMED',
        statusLabel: '已核查',
        remark: '已核对授权记录',
        handler: 'auditadmin',
        handleTime: '2026-12-13T18:00:00'
      }
    ])
    const wrapper = await mountPage()

    const recordButton = wrapper.findAll('.aw-ork-bar button').find((button) => button.text() === '处置记录')
    await recordButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditDisposals).toHaveBeenCalled()
    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('用户管理 · sys_user#5')
    expect(drawer.text()).toContain('已核查')

    await drawer.find('button').trigger('click')
    await flushPromises()

    expect(mocks.deleteAuditDisposal).toHaveBeenCalledWith(31)
  })

  it('关键字查询后重新加载对象追踪', async () => {
    const wrapper = await mountPage()
    mocks.fetchAuditObjects.mockClear()

    await wrapper.find('.aw-filters input').setValue('sys_user')
    const queryButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text() === '查询')
    await queryButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditObjects).toHaveBeenLastCalledWith(
      expect.objectContaining({ keyword: 'sys_user' })
    )
  })

  it('保存当前筛选为视图并默认勾选', async () => {
    const saved = {
      id: 9,
      name: '失败核查',
      keyword: '登录',
      module: '',
      username: '',
      result: 'FAIL',
      startDate: null,
      endDate: null,
      defaultView: true,
      createBy: 'auditadmin',
      createTime: '2026-12-13 18:00:00',
      updateTime: '2026-12-13 18:00:00',
      conditionText: '关键字「登录」 · 结果 失败'
    }
    mocks.saveAuditView.mockResolvedValue(saved)
    mocks.fetchAuditViews.mockResolvedValueOnce([]).mockResolvedValue([saved])

    const wrapper = await mountPage()
    await wrapper.find('.aw-filters input').setValue('登录')
    const saveButton = wrapper
      .findAll('.aw-views button')
      .find((button) => button.text().includes('保存当前视图'))
    await saveButton!.trigger('click')
    await wrapper.find('.aw-modal-bd input.aw-input').setValue('失败核查')
    await wrapper.find('.aw-modal-bd input[type="checkbox"]').setValue(true)
    await wrapper.find('.aw-modal-actions .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.saveAuditView).toHaveBeenCalledWith(
      expect.objectContaining({ name: '失败核查', keyword: '登录', result: undefined, defaultView: true })
    )
    expect(wrapper.find('.aw-modal').exists()).toBe(false)
    expect(
      wrapper.findAll('.aw-views option').some((option) => option.text().includes('失败核查'))
    ).toBe(true)
  })

  it('默认视图进入页面自动还原筛选条件', async () => {    mocks.fetchAuditViews.mockResolvedValue([
      {
        id: 5,
        name: '授权被拒',
        keyword: '授权',
        module: '用户授权',
        username: '',
        result: 'FAIL',
        startDate: '2026-12-01',
        endDate: '2026-12-13',
        defaultView: true,
        createBy: 'auditadmin',
        createTime: '2026-12-13 18:00:00',
        conditionText: '关键字「授权」 · 模块 用户授权 · 结果 失败'
      }
    ])

    const wrapper = await mountPage()

    expect(mocks.fetchAuditLogs).toHaveBeenCalledWith(
      expect.objectContaining({
        keyword: '授权',
        module: '用户授权',
        result: 'FAIL',
        startDate: '2026-12-01'
      })
    )
    expect((wrapper.find('.aw-views select').element as HTMLSelectElement).value).toBe('5')
    expect(wrapper.text()).toContain('关键字「授权」')
  })

  it('按所选导出范围导出 CSV', async () => {
    const wrapper = await mountPage()

    await wrapper.find('.aw-filters select[title="导出范围"]').setValue('FAIL')
    const exportButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text().includes('导出 CSV'))
    await exportButton!.trigger('click')
    await flushPromises()

    expect(mocks.exportAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ scope: 'FAIL', startDate: undefined })
    )
    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
  })

  it('展示导出记录并支持按原条件重新导出', async () => {
    mocks.fetchAuditExports.mockResolvedValue([
      {
        id: 6,
        scope: 'FAIL',
        scopeLabel: '仅失败',
        keyword: '',
        module: '用户授权',
        username: '',
        result: 'FAIL',
        startDate: '2026-12-01',
        endDate: '2026-12-13',
        rowCount: 3,
        fileName: '审计日志-仅失败-2026-12-13.csv',
        operator: 'auditadmin',
        createTime: '2026-12-13T18:30:00',
        conditionText: '范围 仅失败 · 模块 用户授权 · 结果 失败'
      }
    ])

    const wrapper = await mountPage()
    const recordsButton = wrapper
      .findAll('.aw-filters button')
      .find((button) => button.text().includes('导出记录'))
    await recordsButton!.trigger('click')
    await flushPromises()

    const drawer = wrapper.find('.aw-drawer')
    expect(drawer.text()).toContain('导出记录 · 最近 1 条')
    expect(drawer.text()).toContain('仅失败')
    expect(drawer.text()).toContain('用户授权')
    expect(mocks.fetchAuditExports).toHaveBeenCalledTimes(1)

    await drawer.find('.aw-exp button').trigger('click')
    await flushPromises()

    expect(mocks.exportAuditLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({
        module: '用户授权',
        result: 'FAIL',
        startDate: '2026-12-01',
        endDate: '2026-12-13',
        scope: 'FAIL'
      })
    )
  })
})
