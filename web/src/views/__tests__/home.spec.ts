import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchHomeOverview: vi.fn(),
  fetchHomePendingProjects: vi.fn(),
  fetchHomeBatchStats: vi.fn(),
  fetchHomeTaskCoverage: vi.fn(),
  fetchDicts: vi.fn(),
  push: vi.fn(),
  toast: vi.fn(),
  perms: ['task:list', 'exec:list', 'review:workbench', 'rule:list', 'indicator:list', 'report:list']
}))

vi.mock('@/api/home', () => ({
  fetchHomeOverview: mocks.fetchHomeOverview,
  fetchHomePendingProjects: mocks.fetchHomePendingProjects,
  fetchHomeBatchStats: mocks.fetchHomeBatchStats,
  fetchHomeTaskCoverage: mocks.fetchHomeTaskCoverage
}))

vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))

vi.mock('@/stores/user', () => ({
  useUserStore: () => ({ perms: mocks.perms })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push })
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import Home from '@/views/home/index.vue'

const overview = {
  pendingProjectCount: 12,
  totalProjectCount: 160,
  includedProjectCount: 148,
  coverageRate: 93,
  unIncludedCount: 12,
  pendingReviewCount: 8,
  doingReviewCount: 3,
  weekNewPendingCount: 5,
  weekNewBatches: '2026年第4批次补录',
  recentRuns: [
    {
      runId: 9,
      taskId: 2,
      taskName: '2026年第3批次在建项目评审',
      roundNo: 2,
      status: 'RUNNING',
      passCount: 6,
      failCount: 3,
      insufficientCount: 2,
      startTime: '2026-12-18 09:32:00'
    }
  ]
}

describe('首页业务工作台', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    mocks.fetchHomeOverview.mockResolvedValue(overview)
    mocks.fetchDicts.mockResolvedValue({
      task_exec_status: [
        { code: 'RUNNING', name: '执行中' },
        { code: 'COMPLETED', name: '执行完成' }
      ],
      task_publish_status: [{ code: 'PUBLISHED', name: '已发布' }]
    })
    mocks.fetchHomePendingProjects.mockResolvedValue([
      {
        projectCode: 'CZB-2026-0312',
        projectName: '城东新区市政道路提升改造工程',
        region: '城东区',
        unit: '城东区住建局',
        applyAmount: 6800
      }
    ])
    mocks.fetchHomeBatchStats.mockResolvedValue([
      { batch: '2026年第3批次', totalCount: 28, reviewedCount: 25, pendingCount: 3 }
    ])
    mocks.fetchHomeTaskCoverage.mockResolvedValue([])
  })

  it('展示关键指标、待办与最近执行记录', async () => {
    const wrapper = mount(Home)
    await flushPromises()

    expect(wrapper.find('.hm-stat.a .hs-n').text()).toBe('12')
    expect(wrapper.findAll('.hm-stat .hs-n')[1].text()).toBe('160')
    expect(wrapper.text()).toContain('覆盖率 93%')
    expect(wrapper.text()).toContain('未纳入 12 个')
    expect(wrapper.find('.td-cnt').text()).toBe('2 项')
    expect(wrapper.text()).toContain('待人工复核项目')
    expect(wrapper.text()).toContain('待开始 8 个、复核中 3 个')
    expect(wrapper.text()).toContain('其中 5 个为本周新增（2026年第4批次补录）')
    expect(wrapper.text()).toContain('2026年第3批次在建项目评审')
    expect(wrapper.text()).toContain('执行中')
  })

  it('待办为 0 时不再占位', async () => {
    mocks.fetchHomeOverview.mockResolvedValue({
      ...overview,
      pendingReviewCount: 0,
      doingReviewCount: 0,
      unIncludedCount: 0,
      weekNewPendingCount: 0
    })
    const wrapper = mount(Home)
    await flushPromises()

    expect(wrapper.find('.td-cnt').exists()).toBe(false)
    expect(wrapper.find('.hm-todo').exists()).toBe(false)
    expect(wrapper.text()).toContain('暂无待办')
  })

  it('快捷入口按权限过滤并支持移除', async () => {
    const wrapper = mount(Home)
    await flushPromises()

    const cards = wrapper.findAll('.hm-qbtn')
    expect(cards.map((card) => card.text())).toEqual([
      expect.stringContaining('审核任务配置'),
      expect.stringContaining('任务执行监控'),
      expect.stringContaining('评审规则定义'),
      expect.stringContaining('审核指标定义'),
      expect.stringContaining('人工复核确认')
    ])
    expect(wrapper.text()).not.toContain('工作流配置')

    await cards[0].find('.qx').trigger('click')
    expect(wrapper.findAll('.hm-qbtn')).toHaveLength(4)
    expect(localStorage.getItem('home.quick.entries')).not.toContain('"task"')
    expect(mocks.toast).toHaveBeenCalledWith('已从快捷入口移除：审核任务配置')
  })

  it('点击 KPI 数字打开待审核项目下钻', async () => {
    const wrapper = mount(Home)
    await flushPromises()

    await wrapper.find('.hm-stat.a .hs-n').trigger('click')
    await flushPromises()

    expect(mocks.fetchHomePendingProjects).toHaveBeenCalled()
    expect(wrapper.find('.modal.wide').exists()).toBe(true)
    expect(wrapper.text()).toContain('待审核项目明细')
    expect(wrapper.text()).toContain('城东新区市政道路提升改造工程')
    expect(wrapper.text()).toContain('6,800')
  })

  it('执行中的记录点击进入执行工作台', async () => {
    const wrapper = mount(Home)
    await flushPromises()

    await wrapper.find('.hm-run-row').trigger('click')
    expect(mocks.push).toHaveBeenCalledWith('/exec/run/2')
  })
})
