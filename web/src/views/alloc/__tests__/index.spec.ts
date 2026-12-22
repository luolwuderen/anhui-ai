import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchAllocPage: vi.fn(),
  fetchReviewers: vi.fn(),
  assignProjects: vi.fn(),
  reassignProjects: vi.fn(),
  fetchFlowLogs: vi.fn(),
  pullSync: vi.fn(),
  fetchDicts: vi.fn()
}))

vi.mock('@/api/alloc', () => ({
  fetchAllocPage: mocks.fetchAllocPage,
  fetchReviewers: mocks.fetchReviewers,
  assignProjects: mocks.assignProjects,
  reassignProjects: mocks.reassignProjects,
  fetchFlowLogs: mocks.fetchFlowLogs
}))

vi.mock('@/api/sync', () => ({
  pullSync: mocks.pullSync
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))

import AllocPage from '../index.vue'

const pendingRow = {
  taskId: 11,
  taskName: '2026年专项债审核任务',
  auditTier: 'CITY',
  dataSource: 'MIDDLE_DB',
  projectId: 100,
  projectCode: '3401022026001',
  projectName: '瑶海区路网项目',
  regionCode: '340102',
  regionName: '瑶海区',
  unit: '区住建局',
  batch: '第一批',
  applyAmount: 15000,
  sourceReportedAt: '2026-12-22T10:38:16'
}

const assignedRow = {
  ...pendingRow,
  assigneeId: 5,
  assigneeName: '王审核',
  assignedAt: '2026-12-21T17:20:00',
  flowStatus: 'REVIEW_PENDING'
}

const dicts = {
  alloc_flow_status: [
    { code: 'PENDING', name: '待分配' },
    { code: 'REVIEW_PENDING', name: '待人工复核' }
  ],
  alloc_flow_action: [
    { code: 'ASSIGN', name: '分配' },
    { code: 'REASSIGN', name: '改派' },
    { code: 'REPORT_PROVINCE', name: '上报省厅' }
  ],
  alloc_flow_node: [
    { code: 'REVIEW_PENDING', name: '人工复核' },
    { code: 'PROVINCE_REPORTED', name: '已上报省厅' },
    { code: 'CITY', name: '地市' },
    { code: 'PROVINCE', name: '省厅' }
  ],
  task_audit_tier: [
    { code: 'CITY', name: '地市审核' },
    { code: 'PROVINCE', name: '省厅审核' }
  ],
  task_data_source: [{ code: 'MIDDLE_DB', name: '中间库' }]
}

function mountPage() {
  return mount(AllocPage, {
    global: {
      directives: { perm: () => {} },
      stubs: { RegionMultiSelect: true }
    }
  })
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchDicts.mockResolvedValue(dicts)
  mocks.fetchReviewers.mockResolvedValue([
    { userId: 5, realName: '王审核', activeCount: 2 },
    { userId: 6, realName: '李审核', activeCount: 4 }
  ])
  mocks.assignProjects.mockResolvedValue(1)
  mocks.reassignProjects.mockResolvedValue(1)
  mocks.fetchFlowLogs.mockResolvedValue([
    {
      id: 1,
      taskId: 12,
      taskName: '省级任务',
      action: 'REPORT_PROVINCE',
      fromTier: 'CITY',
      toTier: 'PROVINCE',
      fromAssigneeName: null,
      toAssigneeName: '王审核',
      comment: '市级复核通过，上报省厅',
      operatorName: 'admin',
      createTime: '2026-12-21T17:20:00'
    }
  ])
  mocks.pullSync.mockResolvedValue({ message: 'ok' })
})

describe('项目分配页', () => {
  it('待分配页展示真实计数、项目字段并完成单个分配', async () => {
    mocks.fetchAllocPage.mockResolvedValue({
      records: [pendingRow],
      total: 1,
      pendingTotal: 3,
      assignedTotal: 2
    })
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('待分配（3）')
    expect(wrapper.text()).toContain('已分配（2）')
    expect(wrapper.text()).toContain('瑶海区路网项目')
    expect(wrapper.text()).toContain('3401022026001')
    expect(wrapper.text()).toContain('中间库')
    expect(wrapper.text()).toContain('2026-12-22 10:38:16')

    await wrapper.findAll('a').find((node) => node.text() === '分配')!.trigger('click')
    await flushPromises()
    expect(mocks.fetchReviewers).toHaveBeenCalledWith(expect.objectContaining({
      taskId: 11,
      projectId: 100,
      regionCode: '340102',
      tier: 'CITY'
    }))

    const select = wrapper.find('.al-rv-sel')
    await select.setValue('5')
    const confirm = wrapper.findAll('button').find((node) => node.text().includes('确认分配'))!
    await confirm.trigger('click')
    await flushPromises()

    expect(mocks.assignProjects).toHaveBeenCalledWith({
      items: [{ taskId: 11, projectId: 100 }],
      assigneeId: 5,
      assignType: 'SINGLE'
    })
  })

  it('切换已分配页后展示审核人、状态并支持改派', async () => {
    mocks.fetchAllocPage
      .mockResolvedValueOnce({ records: [pendingRow], total: 1, pendingTotal: 1, assignedTotal: 1 })
      .mockResolvedValueOnce({ records: [assignedRow], total: 1, pendingTotal: 1, assignedTotal: 1 })

    const wrapper = mountPage()
    await flushPromises()
    await wrapper.findAll('.tab').find((node) => node.text().includes('已分配'))!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('王审核')
    expect(wrapper.text()).toContain('待人工复核')
    expect(wrapper.text()).toContain('2026-12-21 17:20:00')

    await wrapper.findAll('a').find((node) => node.text() === '改派')!.trigger('click')
    await flushPromises()
    const select = wrapper.find('.al-rv-sel')
    await select.setValue('6')
    await wrapper.findAll('button').find((node) => node.text().includes('确认改派'))!.trigger('click')
    await flushPromises()

    expect(mocks.reassignProjects).toHaveBeenCalledWith({
      items: [{ taskId: 11, projectId: 100 }],
      assigneeId: 6,
      assignType: 'SINGLE'
    })
  })

  it('按区划一键分配时按区划分组提交', async () => {
    mocks.fetchAllocPage.mockImplementation(async (params: any) => {
      if (params.pageSize === 1000) {
        return { records: [pendingRow, { ...pendingRow, projectId: 101 }], total: 2 }
      }
      return { records: [pendingRow], total: 1, pendingTotal: 2, assignedTotal: 0 }
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('button').find((node) => node.text().includes('按区划一键分配'))!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('瑶海区')
    const select = wrapper.find('.al-rv-sel')
    await select.setValue('5')
    await wrapper.findAll('button').find((node) => node.text() === '确认分配')!.trigger('click')
    await flushPromises()

    expect(mocks.assignProjects).toHaveBeenCalledWith({
      items: [
        { taskId: 11, projectId: 100 },
        { taskId: 11, projectId: 101 }
      ],
      assigneeId: 5,
      assignType: 'REGION'
    })
  })

  it('打开流转记录并展示真实时间线', async () => {
    mocks.fetchAllocPage.mockResolvedValue({
      records: [assignedRow],
      total: 1,
      pendingTotal: 0,
      assignedTotal: 1
    })
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.findAll('a').find((node) => node.text() === '流转记录')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchFlowLogs).toHaveBeenCalledWith(11, 100)
    expect(wrapper.text()).toContain('地市 → 省厅')
    expect(wrapper.text()).toContain('来源任务：省级任务')
    expect(wrapper.text()).toContain('市级复核通过，上报省厅')
    expect(wrapper.text()).toContain('操作人：admin')
  })
})
