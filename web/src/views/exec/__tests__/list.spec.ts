import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, type Pinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  fetchExecTasks: vi.fn(),
  fetchExecRecords: vi.fn(),
  stopTaskRun: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push })
}))
vi.mock('@/api/exec', () => ({
  fetchExecTasks: mocks.fetchExecTasks,
  fetchExecRecords: mocks.fetchExecRecords,
  stopTaskRun: mocks.stopTaskRun
}))
vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))
vi.mock('@/utils/feedback', () => ({
  toast: mocks.toast
}))

import ExecList from '@/views/exec/list.vue'
import { permission } from '@/directives/permission'
import { useUserStore } from '@/stores/user'

const rows = [
  {
    taskId: 2,
    name: '2026年第3批次在建项目评审',
    region: '全省',
    projectCount: 3,
    execMode: 'AUTO',
    publishStatus: 'PUBLISHED',
    execStatus: 'RUNNING',
    roundNo: 2,
    runId: 9,
    progress: 50,
    startTime: '2026-12-18 09:00:00',
    endTime: null,
    durationSeconds: null,
    passCount: 1,
    failCount: 1,
    insufficientCount: 1,
    resultCount: 3,
    pendingReviewCount: 1,
    doingReviewCount: 2,
    doneReviewCount: 0
  },
  {
    taskId: 3,
    name: '2026年第6批次新申报项目评审',
    region: '合肥市',
    projectCount: 18,
    execMode: 'MANUAL',
    publishStatus: 'PUBLISHED',
    execStatus: 'NOT_STARTED',
    progress: 0,
    startTime: null,
    endTime: null,
    durationSeconds: null,
    roundNo: null,
    passCount: 0,
    failCount: 0,
    insufficientCount: 0,
    resultCount: 0,
    pendingReviewCount: 18,
    doingReviewCount: 0,
    doneReviewCount: 0
  },
  {
    taskId: 4,
    name: '2026年首批自审自发试点项目评审',
    region: '全省',
    projectCount: 4,
    execMode: 'MANUAL',
    publishStatus: 'PUBLISHED',
    execStatus: 'COMPLETED',
    roundNo: 2,
    runId: 7,
    progress: 100,
    startTime: '2026-12-16 08:30:00',
    endTime: '2026-12-16 10:42:00',
    durationSeconds: 7920,
    passCount: 2,
    failCount: 1,
    insufficientCount: 1,
    resultCount: 4,
    pendingReviewCount: 2,
    doingReviewCount: 1,
    doneReviewCount: 1
  },
  {
    taskId: 5,
    name: '2026年第2批次新申报项目评审',
    projectCount: 2,
    execMode: 'AUTO',
    publishStatus: 'DISABLED',
    execStatus: 'COMPLETED',
    roundNo: 1,
    runId: 3,
    passCount: 1,
    failCount: 1,
    insufficientCount: 0,
    resultCount: 2,
    pendingReviewCount: 1,
    doingReviewCount: 0,
    doneReviewCount: 1
  }
]

let pinia: Pinia

async function mountList(): Promise<VueWrapper> {
  mocks.fetchExecTasks.mockResolvedValue({ records: rows, total: rows.length })
  const wrapper = mount(ExecList, {
    global: { plugins: [pinia], directives: { perm: permission } }
  })
  await flushPromises()
  return wrapper
}

function rowLinks(wrapper: VueWrapper, index: number) {
  return wrapper.findAll('tbody tr')[index].findAll('a').map((item) => item.text())
}

function findRowLink(wrapper: VueWrapper, index: number, text: string) {
  const link = wrapper.findAll('tbody tr')[index].findAll('a').find((item) => item.text() === text)
  if (!link) {
    throw new Error(`未找到操作链接：${text}`)
  }
  return link
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().perms = ['exec:list', 'exec:run', 'exec:stop']
  mocks.fetchDicts.mockResolvedValue({
    task_publish_status: [
      { code: 'DRAFT', name: '草稿' },
      { code: 'PUBLISHED', name: '已发布' },
      { code: 'DISABLED', name: '已停用' }
    ],
    task_exec_mode: [
      { code: 'AUTO', name: '自动执行' },
      { code: 'MANUAL', name: '手动执行' }
    ],
    task_exec_status: [
      { code: 'NOT_STARTED', name: '未执行' },
      { code: 'RUNNING', name: '执行中' },
      { code: 'INTERRUPTED', name: '执行中断' },
      { code: 'COMPLETED', name: '执行完成' }
    ],
    task_audit_result: [
      { code: 'PASS', name: '建议通过' },
      { code: 'FAIL', name: '建议不通过' },
      { code: 'INSUFFICIENT', name: '依据不足' }
    ],
    task_review_status: [
      { code: 'PENDING', name: '未复核' },
      { code: 'DOING', name: '复核中' },
      { code: 'DONE', name: '已复核' }
    ]
  })
  mocks.fetchExecRecords.mockResolvedValue([
    {
      runId: 9,
      roundNo: 2,
      status: 'COMPLETED',
      totalCount: 3,
      passCount: 1,
      failCount: 1,
      insufficientCount: 1,
      startTime: '2026-12-10 14:00:00',
      projects: [
        {
          projectId: 1,
          projectName: '城东产业园区基础设施建设项目',
          projectCode: 'CZB-2026-0301',
          projectType: '产业园区基础设施',
          materialCompleteness: 100,
          status: 'PASS',
          reviewStatus: 'PENDING'
        }
      ]
    }
  ])
  mocks.stopTaskRun.mockResolvedValue(undefined)
})

describe('任务执行监控（原型布局）', () => {
  it('按原型渲染标题与双行表头', async () => {
    const wrapper = await mountList()

    expect(wrapper.find('.card h3').text()).toBe('任务执行监控')
    expect(wrapper.find('.toolbar .search').exists()).toBe(true)
    expect(wrapper.findAll('thead tr')[0].findAll('th').map((item) => item.text())).toEqual([
      '任务名称',
      '区划',
      '项目数',
      '执行方式',
      '发布状态',
      '执行进度',
      '开始时间',
      '结束时间',
      '耗时',
      '当前轮次',
      '上轮结果',
      '人工复核情况',
      '操作'
    ])
    expect(wrapper.findAll('thead tr')[1].findAll('th').map((item) => item.text())).toEqual([
      '建议通过',
      '建议不通过',
      '依据不足',
      '未复核',
      '复核中',
      '已复核'
    ])
    expect(wrapper.findAll('tbody tr')).toHaveLength(4)
    expect(wrapper.text()).toContain('合肥市')
    expect(wrapper.text()).toContain('50%')
    expect(wrapper.text()).toContain('2 小时 12 分')
    expect(wrapper.find('.pager').text()).toContain('共 4 条')
  })

  it('发布状态筛选项来自字典且不展示草稿', async () => {
    const wrapper = await mountList()

    expect(mocks.fetchDicts).toHaveBeenCalledWith([
      'task_publish_status',
      'task_exec_mode',
      'task_exec_status',
      'task_audit_result',
      'task_review_status'
    ])
    expect(wrapper.findAll('.toolbar select')[0].findAll('option').map((item) => item.text())).toEqual([
      '全部发布状态',
      '已发布',
      '已停用'
    ])
    expect(wrapper.findAll('.toolbar select')[1].findAll('option').map((item) => item.text())).toEqual([
      '全部执行状态',
      '未执行',
      '执行中',
      '执行中断',
      '执行完成'
    ])
  })

  it('不同执行状态展示原型规定的操作组合', async () => {
    const wrapper = await mountList()

    expect(rowLinks(wrapper, 0)).toEqual(['终止执行', '执行记录'])
    expect(rowLinks(wrapper, 1)).toEqual(['执行任务'])
    expect(rowLinks(wrapper, 2)).toEqual(['重新执行', '执行记录'])
    expect(rowLinks(wrapper, 3)).toEqual(['执行记录'])
  })

  it('未执行任务的上轮结果展示为短横线，复核数量为项目数', async () => {
    const wrapper = await mountList()
    const cells = wrapper.findAll('tbody tr')[1].findAll('td')

    expect(cells[6].text()).toBe('—')
    expect(cells[7].text()).toBe('—')
    expect(cells[9].text()).toBe('—')
    expect(cells[10].text()).toBe('—')
    expect(cells[11].text()).toBe('—')
    expect(cells[12].text()).toBe('—')
    expect(cells[13].text()).toBe('18')
  })

  it('执行中任务的终止执行需二次确认并调用接口', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 0, '终止执行').trigger('click')
    expect(wrapper.find('.modal-head').text()).toContain('确认终止执行？')

    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()

    expect(mocks.stopTaskRun).toHaveBeenCalledWith(9)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('执行中断'), 'warn')
    expect(mocks.fetchExecTasks).toHaveBeenCalledTimes(2)
  })

  it('执行任务与重新执行都进入执行工作台', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 1, '执行任务').trigger('click')
    expect(mocks.push).toHaveBeenCalledWith('/exec/run/3')

    await findRowLink(wrapper, 2, '重新执行').trigger('click')
    expect(mocks.push).toHaveBeenCalledWith('/exec/run/4')
  })

  it('执行记录弹窗展示轮次与项目结果', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 2, '执行记录').trigger('click')
    await flushPromises()

    expect(mocks.fetchExecRecords).toHaveBeenCalledWith(4)
    expect(wrapper.find('.modal.wide .modal-head').text()).toContain('执行记录 · 2026年首批自审自发试点项目评审')
    expect(wrapper.find('.rec-round').text()).toContain('第 2 轮')
    expect(wrapper.find('.rec-stat').text()).toContain('项目数')
    expect(wrapper.find('.rec-tb tbody').text()).toContain('城东产业园区基础设施建设项目')
  })

  it('无执行权限时执行入口不渲染', async () => {
    useUserStore().perms = ['exec:list']
    const wrapper = await mountList()

    expect(rowLinks(wrapper, 0)).toEqual(['执行记录'])
    expect(rowLinks(wrapper, 1)).toEqual([])
    expect(rowLinks(wrapper, 2)).toEqual(['执行记录'])
  })
})
