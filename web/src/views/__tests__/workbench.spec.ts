import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { nextTick } from 'vue'

const mocks = vi.hoisted(() => ({
  fetchHomeOverview: vi.fn(),
  fetchHomePendingProjects: vi.fn(),
  fetchHomeBatchStats: vi.fn(),
  fetchHomeTaskCoverage: vi.fn(),
  fetchSystemWorkbench: vi.fn(),
  fetchSecurityWorkbench: vi.fn(),
  fetchAuditWorkbench: vi.fn(),
  fetchWorkbenchReport: vi.fn(),
  fetchDicts: vi.fn(),
  push: vi.fn(),
  toast: vi.fn(),
  roles: [] as string[],
  roleNames: [] as string[],
  perms: ['task:list', 'exec:list']
}))

vi.mock('@/api/home', () => ({
  fetchHomeOverview: mocks.fetchHomeOverview,
  fetchHomePendingProjects: mocks.fetchHomePendingProjects,
  fetchHomeBatchStats: mocks.fetchHomeBatchStats,
  fetchHomeTaskCoverage: mocks.fetchHomeTaskCoverage,
  fetchSystemWorkbench: mocks.fetchSystemWorkbench,
  fetchSecurityWorkbench: mocks.fetchSecurityWorkbench,
  fetchAuditWorkbench: mocks.fetchAuditWorkbench,
  fetchWorkbenchReport: mocks.fetchWorkbenchReport
}))

vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))

vi.mock('@/stores/user', () => ({
  useUserStore: () => ({ roles: mocks.roles, roleNames: mocks.roleNames, perms: mocks.perms })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push })
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import Home from '@/views/home/index.vue'

const overview = {
  pendingProjectCount: 0,
  totalProjectCount: 0,
  includedProjectCount: 0,
  coverageRate: 0,
  unIncludedCount: 0,
  pendingReviewCount: 0,
  doingReviewCount: 0,
  weekNewPendingCount: 0,
  weekNewBatches: '',
  recentRuns: []
}

const systemData = {
  totalUsers: 10,
  enabledUsers: 6,
  pendingGrantUsers: 2,
  disabledUsers: 1,
  frozenUsers: 1,
  protectedUsers: 3,
  totalDepts: 4,
  activeDepts: 3,
  passwordExpiredUsers: 2,
  lockedUsers: 1,
  todayLoginCount: 24,
  todayAuditCount: 12,
  weeklyEvents: [{ label: '12-13', num: 5, extra: 0 }],
  services: [
    { name: '数据库连接', detail: '响应 3 ms', status: 'ok' },
    { name: 'JVM 堆内存', detail: '已用 100 MB / 512 MB', status: 'warn' }
  ],
  resources: [{ name: 'JVM 堆内存', value: '20%', percent: 20, tone: 'safe', hint: '已用 100 MB' }],
  todos: [
    { title: '待授权账号 2 个', hint: '未授予业务角色前无法登录', path: '/system/user', tone: 'amber', count: 2 },
    { title: '口令超期 2 个', hint: '超过策略有效期', path: '/system/user', tone: 'red', count: 2 }
  ],
  recentEvents: [
    {
      timeLabel: '12-13 10:02',
      operator: 'admin',
      module: '用户管理',
      content: '新建用户 · sys_user#5',
      result: 'SUCCESS',
      level: ''
    }
  ]
}

const securityData = {
  totalUsers: 4,
  pendingGrantUsers: 1,
  grantCompletionRate: 75,
  roleCount: 5,
  enabledRoleCount: 4,
  monthGrantCount: 12,
  weekGrantCount: 8,
  failedLogin24h: 3,
  lockedUsers: 1,
  deniedGrant24h: 1,
  successLogin7d: 8,
  failedLogin7d: 2,
  weeklyGrants: [{ label: '12-13', num: 6, extra: 0 }],
  loginTrend: [{ label: '12-13', num: 8, extra: 2 }],
  roleDistribution: [
    { name: '系统管理员', num: 3, percent: 100 },
    { name: '财政人员', num: 1, percent: 33 }
  ],
  scopeDistribution: [{ name: '全省', num: 3, percent: 100 }],
  todos: [
    { title: '待授权账号 1 个', hint: '授权后即时生效', path: '/system/user', tone: 'amber', count: 1 },
    { title: '受保护角色授予被拒 1 起', hint: '越权授予已被拒绝', path: '/system/audit', tone: 'red', count: 1 }
  ],
  recentGrants: [
    {
      timeLabel: '12-13 09:58',
      operator: 'secadmin',
      module: '用户授权',
      content: '授予角色 · sys_user#4',
      result: 'SUCCESS',
      level: ''
    },
    {
      timeLabel: '12-13 09:59',
      operator: 'secadmin',
      module: '用户授权',
      content: '授予角色 · sys_user#5',
      result: 'FAIL',
      level: 'err'
    }
  ]
}

const auditData = {
  todayLogCount: 20,
  todaySuccessCount: 18,
  todayFailCount: 2,
  todayLoginCount: 15,
  todayFailedLoginCount: 1,
  todayModuleCount: 6,
  todayExportCount: 2,
  weeklyLogs: [
    { label: '12-12', num: 4, extra: 1 },
    { label: '12-13', num: 7, extra: 2 }
  ],
  moduleStats: [
    { name: '用户管理', num: 10, percent: 100 },
    { name: '角色管理', num: 5, percent: 50 }
  ],
  resultStats: [
    { name: '成功', num: 18, percent: 90 },
    { name: '失败', num: 2, percent: 10 }
  ],
  operatorTop: [{ name: 'admin', num: 12, percent: 100 }],
  todos: [
    { title: '失败操作 2 条', hint: '需核对失败原因', path: '/system/audit', tone: 'red', count: 2 },
    { title: '登录失败 1 次', hint: '关注连续口令错误', path: '/system/loginlog', tone: 'amber', count: 1 },
    { title: '日志导出 2 次', hint: '导出行为已留痕', path: '/system/audit', tone: 'blue', count: 2 }
  ],
  recentEvents: [
    {
      timeLabel: '12-13 10:12',
      operator: 'auditadmin',
      module: '操作日志',
      content: '导出操作日志 · sys_audit_log',
      result: 'SUCCESS',
      level: ''
    }
  ]
}

async function mountHome() {
  const wrapper = mount(Home)
  await flushPromises()
  await nextTick()
  await flushPromises()
  return wrapper
}

describe('首页三员工作台', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    mocks.roles = []
    mocks.roleNames = []
    mocks.perms = ['task:list', 'exec:list']
    mocks.fetchHomeOverview.mockResolvedValue(overview)
    mocks.fetchHomePendingProjects.mockResolvedValue([])
    mocks.fetchHomeBatchStats.mockResolvedValue([])
    mocks.fetchHomeTaskCoverage.mockResolvedValue([])
    mocks.fetchDicts.mockResolvedValue({})
    mocks.fetchSystemWorkbench.mockResolvedValue(systemData)
    mocks.fetchSecurityWorkbench.mockResolvedValue(securityData)
    mocks.fetchAuditWorkbench.mockResolvedValue(auditData)
    mocks.fetchWorkbenchReport.mockResolvedValue({
      type: 'audit',
      title: '审计工作台摘要',
      rangeLabel: '生成时点实时采集',
      generatedAt: '2026-12-13 10:30:00',
      html: '<html><body>工作台摘要预览</body></html>'
    })
  })

  it('系统管理员渲染系统管理工作台', async () => {
    mocks.roles = ['SYS_ADMIN']
    mocks.roleNames = ['系统管理员']

    const wrapper = await mountHome()

    expect(wrapper.find('.wb-hero-main h2').text()).toContain('系统管理员')
    expect(wrapper.find('.wb-hero-main p').exists()).toBe(false)
    expect(wrapper.text()).toContain('待授权账号')
    expect(wrapper.findAll('.wb-todo')).toHaveLength(2)
    expect(wrapper.find('.wb-todo-ic').text()).toBe('授')
    expect(wrapper.text()).toContain('响应 3 ms')
    expect(wrapper.text()).toContain('今日审计事件')
    expect(mocks.fetchSystemWorkbench).toHaveBeenCalled()
    expect(mocks.fetchHomeOverview).not.toHaveBeenCalled()
  })

  it('安全管理员渲染授权与安全工作台', async () => {
    mocks.roles = ['SEC_ADMIN']
    mocks.roleNames = ['安全管理员']

    const wrapper = await mountHome()

    expect(wrapper.find('.wb-hero-main h2').text()).toContain('安全管理员')
    expect(wrapper.find('.wb-hero-main p').exists()).toBe(false)
    expect(wrapper.find('.wb-ring b').text()).toBe('75%')
    expect(wrapper.text()).toContain('授权完成度')
    expect(wrapper.text()).toContain('系统管理员')
    expect(wrapper.text()).toContain('财政人员')
    expect(wrapper.text()).toContain('失败')
    expect(wrapper.text()).toContain('受保护角色授予被拒 1 起')
    expect(mocks.fetchSecurityWorkbench).toHaveBeenCalled()
    expect(mocks.fetchHomeOverview).not.toHaveBeenCalled()
  })

  it('审计管理员渲染审计工作台', async () => {
    mocks.roles = ['AUDIT_ADMIN']
    mocks.roleNames = ['审计管理员']

    const wrapper = await mountHome()

    expect(wrapper.find('.wb-hero-main h2').text()).toContain('审计管理员')
    expect(wrapper.find('.wb-hero-main p').exists()).toBe(false)
    expect(wrapper.findAll('.wb-kpi')).toHaveLength(6)
    expect(wrapper.findAll('.wb-kpi')[0].find('.n').text()).toBe('20')
    expect(wrapper.text()).toContain('操作域统计')
    expect(wrapper.text()).toContain('用户管理')
    expect(wrapper.find('.wb-top .acc').text()).toBe('admin')
    expect(wrapper.findAll('.wb-todo')).toHaveLength(3)
    expect(mocks.fetchAuditWorkbench).toHaveBeenCalled()
    expect(mocks.fetchHomeOverview).not.toHaveBeenCalled()
  })

  it('业务角色仍进入业务工作台', async () => {
    mocks.roles = ['BIZ_USER']
    mocks.roleNames = ['财政人员']

    const wrapper = await mountHome()

    expect(wrapper.text()).toContain('我的待办')
    expect(wrapper.text()).toContain('快捷入口')
    expect(mocks.fetchHomeOverview).toHaveBeenCalled()
    expect(mocks.fetchSystemWorkbench).not.toHaveBeenCalled()
  })

  it('工作台接口异常时展示加载失败提示', async () => {
    mocks.roles = ['SYS_ADMIN']
    mocks.roleNames = ['系统管理员']
    mocks.fetchSystemWorkbench.mockRejectedValue(new Error('boom'))

    const wrapper = await mountHome()

    expect(wrapper.text()).toContain('工作台数据加载失败')
  })

  it('审计工作台展示近 7 日日志趋势与失败叠加', async () => {
    mocks.roles = ['AUDIT_ADMIN']
    mocks.roleNames = ['审计管理员']

    const wrapper = await mountHome()

    expect(wrapper.text()).toContain('近 7 日日志趋势')
    expect(wrapper.find('.wb-bars .col em').text()).toBe('4/1')
    expect(wrapper.findAll('.wb-bars .col')).toHaveLength(2)
    expect(wrapper.text()).toContain('近 7 日失败')
  })

  it('KPI 点击按口径下钻到对应列表', async () => {
    mocks.roles = ['SYS_ADMIN']
    mocks.roleNames = ['系统管理员']

    const wrapper = await mountHome()
    await wrapper.find('.wb-kpi.clickable').trigger('click')

    expect(mocks.push).toHaveBeenCalledWith({ path: '/system/user', query: { status: '9' } })

    mocks.push.mockClear()
    mocks.roles = ['AUDIT_ADMIN']
    mocks.roleNames = ['审计管理员']
    const auditWrapper = await mountHome()
    const failKpi = auditWrapper
      .findAll('.wb-kpi.clickable')
      .find((item) => item.text().includes('失败操作'))
    await failKpi!.trigger('click')

    expect(mocks.push).toHaveBeenCalledWith({ path: '/system/audit', query: { result: 'FAIL' } })
  })

  it('安全风险提示点击进入失败登录明细', async () => {
    mocks.roles = ['SEC_ADMIN']
    mocks.roleNames = ['安全管理员']

    const wrapper = await mountHome()
    const risk = wrapper
      .findAll('.wb-svc.clickable')
      .find((item) => item.text().includes('失败登录'))
    await risk!.trigger('click')

    expect(mocks.push).toHaveBeenCalledWith({ path: '/system/loginlog', query: { success: '0' } })
  })

  it('工作台摘要按角色生成预览并可关闭', async () => {
    mocks.roles = ['AUDIT_ADMIN']
    mocks.roleNames = ['审计管理员']

    const wrapper = await mountHome()
    await wrapper.find('.wb-hero-date .wb-btn').trigger('click')
    await flushPromises()

    expect(mocks.fetchWorkbenchReport).toHaveBeenCalledWith('audit')
    expect(wrapper.find('.wb-report-frame').attributes('srcdoc')).toContain('工作台摘要预览')

    const closeBtn = wrapper
      .findAll('.wb-report-hd .acts .wb-btn')
      .find((item) => item.text() === '关闭')
    await closeBtn!.trigger('click')

    expect(wrapper.find('.wb-report-mask').exists()).toBe(false)
  })
})
