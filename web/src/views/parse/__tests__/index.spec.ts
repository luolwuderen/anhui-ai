import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchParseTasks: vi.fn(),
  fetchParseStats: vi.fn(),
  fetchParseLogs: vi.fn(),
  createParseTask: vi.fn(),
  executeParseTask: vi.fn(),
  fetchProjects: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/parse', () => ({
  fetchParseTasks: mocks.fetchParseTasks,
  fetchParseStats: mocks.fetchParseStats,
  fetchParseLogs: mocks.fetchParseLogs,
  createParseTask: mocks.createParseTask,
  executeParseTask: mocks.executeParseTask
}))
vi.mock('@/api/task', () => ({ fetchProjects: mocks.fetchProjects }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import ParsePage from '@/views/parse/index.vue'

const tasks = [
  {
    id: 1,
    projectName: '城东产业园区基础设施建设项目',
    fileName: '项目实施方案.pdf',
    fileType: 'PDF',
    parseRoute: 'TEXT_LAYER',
    status: 'SUCCESS',
    pageCount: 42,
    tableCount: 8,
    stampCount: 0,
    confidence: 0.99,
    elapsedMs: 18400,
    createTime: '2026-11-12T14:02:00'
  },
  {
    id: 2,
    projectName: '市本级保障性安居工程配套项目',
    fileName: '用地预审意见（扫描件）.pdf',
    fileType: 'PDF',
    parseRoute: 'OCR',
    status: 'FAILED',
    pageCount: 6,
    tableCount: 0,
    stampCount: 0,
    elapsedMs: 9000,
    failReason: '第 3-4 页图像损坏，OCR 识别失败',
    createTime: '2026-11-12T14:05:20'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchParseTasks.mockResolvedValue({ records: tasks, total: 2 })
  mocks.fetchParseStats.mockResolvedValue({
    total: 9,
    success: 5,
    failed: 1,
    running: 3,
    successRate: 5 / 9,
    avgElapsedMs: 18400,
    stampTotal: 5
  })
  mocks.fetchParseLogs.mockResolvedValue([
    { id: 1, level: 'INFO', content: '开始解析，路由 OCR', createTime: '2026-11-12T14:05:20' },
    { id: 2, level: 'ERROR', content: '第 3-4 页图像损坏，OCR 识别失败', createTime: '2026-11-12T14:05:29' }
  ])
  mocks.fetchProjects.mockResolvedValue({ records: [{ id: 1, projectName: '城东产业园区基础设施建设项目', projectCode: '3401002026001' }] })
  mocks.createParseTask.mockResolvedValue({ id: 9 })
  mocks.executeParseTask.mockResolvedValue({ id: 2 })
})

const mountPage = () =>
  mount(ParsePage, { global: { directives: { perm: () => undefined } } })

describe('文档解析任务页', () => {
  it('展示解析概览与任务列表', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('解析任务总数')
    expect(wrapper.text()).toContain('55.6%')
    expect(wrapper.text()).toContain('18.4 s')
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.text()).toContain('扫描件 OCR')
    expect(wrapper.text()).toContain('第 3-4 页图像损坏')
  })

  it('失败任务可重试解析并刷新列表', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const retry = wrapper.findAll('tbody tr')[1].findAll('a')[0]
    await retry.trigger('click')
    await flushPromises()

    expect(mocks.executeParseTask).toHaveBeenCalledWith(2)
    expect(mocks.fetchParseTasks).toHaveBeenCalledTimes(2)
  })

  it('提交解析任务与查看解析日志', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('h3 .btn').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('提交解析任务')

    const selects = wrapper.findAll('.modal select')
    await selects[0].setValue('1')
    await wrapper.find('.modal input').setValue('http://127.0.0.1:9100/files/a.pdf')
    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()
    expect(mocks.createParseTask).toHaveBeenCalledWith({
      projectId: 1,
      fileName: '项目实施方案.pdf',
      fileUrl: 'http://127.0.0.1:9100/files/a.pdf'
    })

    await wrapper.findAll('tbody tr')[1].findAll('a')[1].trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('第 3-4 页图像损坏，OCR 识别失败')
  })
})
