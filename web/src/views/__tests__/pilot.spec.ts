import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchPilotStats: vi.fn(),
  fetchPilotBatches: vi.fn(),
  fetchPilotBatch: vi.fn(),
  fetchPilotTaskOptions: vi.fn(),
  createPilotBatch: vi.fn(),
  startPilotBatch: vi.fn(),
  downloadPilotReport: vi.fn(),
  downloadPilotConfig: vi.fn(),
  fetchSampleStats: vi.fn(),
  fetchSamples: vi.fn(),
  fetchSampleOptions: vi.fn(),
  createSample: vi.fn(),
  toast: vi.fn(),
  confirm: vi.fn(),
  push: vi.fn()
}))

vi.mock('@/api/pilot', () => ({
  fetchPilotStats: mocks.fetchPilotStats,
  fetchPilotBatches: mocks.fetchPilotBatches,
  fetchPilotBatch: mocks.fetchPilotBatch,
  fetchPilotTaskOptions: mocks.fetchPilotTaskOptions,
  createPilotBatch: mocks.createPilotBatch,
  startPilotBatch: mocks.startPilotBatch,
  downloadPilotReport: mocks.downloadPilotReport,
  downloadPilotConfig: mocks.downloadPilotConfig,
  fetchSampleStats: mocks.fetchSampleStats,
  fetchSamples: mocks.fetchSamples,
  fetchSampleOptions: mocks.fetchSampleOptions,
  createSample: mocks.createSample
}))

vi.mock('@/api/system', () => ({
  fetchDicts: vi.fn().mockResolvedValue({
    pilot_status: [
      { code: 'DRAFT', name: '待启动', remark: 'amber' },
      { code: 'RUNNING', name: '运行中', remark: 'blue' },
      { code: 'COMPLETED', name: '已完成', remark: 'green' }
    ],
    report_conclusion: [
      { code: 'PASS', name: '通过', remark: 'green' },
      { code: 'FAIL', name: '不通过', remark: 'red' },
      { code: 'INSUFFICIENT', name: '依据不足', remark: 'amber' }
    ],
    sample_result: [
      { code: 'CONSISTENT', name: '一致', remark: 'green' },
      { code: 'INCONSISTENT', name: '不一致', remark: 'red' },
      { code: 'PENDING', name: '待判定', remark: 'amber' }
    ],
    sample_type: [
      { code: 'RANDOM', name: '随机抽检', remark: 'blue' },
      { code: 'RISK', name: '高风险抽检', remark: 'amber' }
    ]
  })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push }),
  useRoute: () => ({ query: {} })
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: mocks.confirm, alert: vi.fn(), prompt: vi.fn() }
}))

import PilotList from '@/views/pilot/index.vue'
import PilotSample from '@/views/pilot/sample.vue'

const batchRows = [
  {
    id: 1,
    batchNo: 'PILOT-202612-001',
    name: '首批试点运行',
    taskName: '2026年首批自审自发试点项目评审',
    status: 'COMPLETED',
    projectCount: 4,
    passCount: 2,
    failCount: 1,
    insufficientCount: 1,
    avgDuration: 47.5,
    p95Duration: 60,
    throughput: 75.79,
    consistencyRate: 93.33,
    sampleCount: 30
  },
  {
    id: 2,
    batchNo: 'PILOT-202612-002',
    name: '第二批试点',
    taskName: '2026年第3批次在建项目评审',
    status: 'DRAFT',
    projectCount: 3,
    passCount: 0,
    failCount: 0,
    insufficientCount: 0,
    sampleCount: 0
  }
]

const sampleRows = [
  {
    id: 1,
    sampleNo: 'QC-202612-001',
    batchNo: 'PILOT-202612-001',
    projectName: '城东区智慧停车场建设项目',
    projectCode: '3401002026004',
    dim: '文本内一致性：一案两书关键要素同文一致性',
    aiConclusion: 'PASS',
    humanConclusion: 'PASS',
    consistent: 1,
    sampleType: 'RANDOM',
    status: 'DONE',
    sampleBy: '债务科 · 质检员',
    sampleTime: '2026-12-10T15:20:00'
  },
  {
    id: 2,
    sampleNo: 'QC-202612-007',
    batchNo: 'PILOT-202612-001',
    projectName: '市住建局老旧小区改造项目',
    projectCode: '3401002026005',
    dim: '材料合规性：实施方案盖章规范性核验',
    aiConclusion: 'PASS',
    humanConclusion: 'FAIL',
    consistent: 0,
    sampleType: 'RISK',
    status: 'DONE',
    sampleBy: '债务科 · 质检员',
    sampleTime: '2026-12-10T16:05:00'
  }
]

beforeEach(() => {
  mocks.fetchPilotStats.mockResolvedValue({
    total: 2,
    running: 0,
    completed: 1,
    avgConsistency: 93.33,
    avgDuration: 47.5
  })
  mocks.fetchPilotBatches.mockResolvedValue({ total: 2, records: batchRows })
  mocks.fetchPilotBatch.mockResolvedValue({
    batch: batchRows[0],
    projects: [
      {
        id: 11,
        projectName: '城东区智慧停车场建设项目',
        projectCode: '3401002026004',
        unit: '城东区住建局',
        status: 'PASS',
        riskLevel: 'LOW',
        reviewStatus: 'DONE',
        itemTotal: 8,
        duration: 42
      }
    ],
    samples: [sampleRows[0]],
    sampleStats: { total: 30, consistent: 28, inconsistent: 2, rate: 93.33 }
  })
  mocks.fetchPilotTaskOptions.mockResolvedValue([
    {
      taskId: 9,
      taskName: '试点任务',
      batch: '2026年第4批次',
      projectCount: 2,
      projects: [
        { id: 1001, projectName: '城东区产业园区基础设施建设项目', projectCode: '3401002026001', unit: '城东区管委会' },
        { id: 1002, projectName: '市本级保障性安居工程配套项目', projectCode: '3401002026002', unit: '市住建局' }
      ]
    }
  ])
  mocks.fetchSampleStats.mockResolvedValue({ total: 30, done: 30, consistent: 28, inconsistent: 2, rate: 93.33 })
  mocks.fetchSamples.mockResolvedValue({ total: 2, records: sampleRows })
  mocks.fetchSampleOptions.mockResolvedValue([
    {
      pilotProjectId: 11,
      projectId: 1001,
      projectCode: '3401002026001',
      projectName: '城东区智慧停车场建设项目',
      items: [{ itemSort: 1, dim: '文本内一致性：一案两书关键要素同文一致性', aiConclusion: 'PASS' }]
    }
  ])
  mocks.createPilotBatch.mockResolvedValue(3)
  mocks.createSample.mockResolvedValue(9)
  mocks.startPilotBatch.mockResolvedValue({})
  mocks.confirm.mockResolvedValue(true)
  mocks.toast.mockReset()
  mocks.push.mockReset()
})

describe('试点运行批次', () => {
  it('渲染批次统计、状态与性能指标', async () => {
    const wrapper = mount(PilotList)
    await flushPromises()

    expect(wrapper.text()).toContain('平均抽检一致率')
    expect(wrapper.text()).toContain('PILOT-202612-001')
    expect(wrapper.text()).toContain('已完成')
    expect(wrapper.text()).toContain('93.33%')
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
  })

  it('查看批次详情时回填项目运行结果与抽检摘要', async () => {
    const wrapper = mount(PilotList)
    await flushPromises()

    const viewLink = wrapper.findAll('td.op a').find((link) => link.text() === '查看')
    await viewLink!.trigger('click')
    await flushPromises()

    expect(mocks.fetchPilotBatch).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('项目运行结果')
    expect(wrapper.text()).toContain('城东区智慧停车场建设项目')
    expect(wrapper.text()).toContain('抽检 30 条')
  })

  it('新建试点批次默认全选任务项目并提交创建', async () => {
    const wrapper = mount(PilotList)
    await flushPromises()

    const createButton = wrapper.findAll('button').find((button) => button.text().includes('新建试点批次'))
    await createButton!.trigger('click')
    await flushPromises()

    const taskSelect = wrapper.find('.rpt-modal select')
    await taskSelect.setValue('9')
    await flushPromises()
    expect((wrapper.find('.rpt-modal input').element as HTMLInputElement).value).toContain('试点批次')

    const submit = wrapper.findAll('.rpt-modal button').find((button) => button.text() === '创建批次')
    await submit!.trigger('click')
    await flushPromises()

    expect(mocks.createPilotBatch).toHaveBeenCalledWith(
      expect.objectContaining({ taskId: 9, projectIds: [1001, 1002] })
    )
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('试点批次已创建'))
  })

  it('待启动批次可启动试点', async () => {
    const wrapper = mount(PilotList)
    await flushPromises()

    const startLink = wrapper.findAll('td.op a').find((link) => link.text() === '启动')
    await startLink!.trigger('click')
    await flushPromises()

    expect(mocks.confirm).toHaveBeenCalled()
    expect(mocks.startPilotBatch).toHaveBeenCalledWith(2)
  })
})

describe('结论质量抽检', () => {
  it('渲染抽检统计与一致性标签', async () => {
    const wrapper = mount(PilotSample)
    await flushPromises()

    expect(wrapper.text()).toContain('结论一致')
    expect(wrapper.text()).toContain('QC-202612-001')
    expect(wrapper.text()).toContain('93.33%')
    expect(wrapper.text()).toContain('不一致')
  })

  it('新增抽检自动带出 AI 结论并判定一致性', async () => {
    const wrapper = mount(PilotSample)
    await flushPromises()

    const createButton = wrapper.findAll('button').find((button) => button.text().includes('新增抽检'))
    await createButton!.trigger('click')
    await flushPromises()

    const selects = wrapper.findAll('.rpt-modal select')
    await selects[0].setValue('1')
    await flushPromises()
    await selects[1].setValue('11')
    await selects[2].setValue('文本内一致性：一案两书关键要素同文一致性')
    await selects[3].setValue('PASS')
    await flushPromises()

    expect(wrapper.find('.pilot-consistency').text()).toContain('一致')

    const submit = wrapper.findAll('.rpt-modal button').find((button) => button.text() === '保存抽检')
    await submit!.trigger('click')
    await flushPromises()

    expect(mocks.createSample).toHaveBeenCalledWith(
      expect.objectContaining({ batchId: 1, pilotProjectId: 11, humanConclusion: 'PASS' })
    )
  })
})
