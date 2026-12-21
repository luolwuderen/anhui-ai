import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchAiUsageSummary: vi.fn(),
  fetchResourceQueues: vi.fn(),
  exportAiUsage: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/ai', () => ({
  fetchAiUsageSummary: mocks.fetchAiUsageSummary,
  fetchResourceQueues: mocks.fetchResourceQueues,
  exportAiUsage: mocks.exportAiUsage
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import AiUsage from '@/views/ai/usage.vue'

const summary = {
  today: {
    calls: 10,
    successCalls: 10,
    failedCalls: 0,
    degradedCalls: 1,
    rateLimitedCalls: 0,
    totalTokens: 12_000,
    avgLatencyMs: 860,
    successRate: 100,
    estimatedCost: 0
  },
  month: {
    calls: 120,
    successCalls: 114,
    failedCalls: 6,
    degradedCalls: 7,
    rateLimitedCalls: 2,
    totalTokens: 260_000,
    avgLatencyMs: 910,
    successRate: 95,
    estimatedCost: 2.6
  },
  total: {
    calls: 420,
    successCalls: 402,
    failedCalls: 18,
    degradedCalls: 21,
    rateLimitedCalls: 5,
    totalTokens: 980_000,
    avgLatencyMs: 905,
    successRate: 95.71,
    estimatedCost: 9.8
  },
  quota: {
    dailyLimit: 277_000_000,
    dailyUsed: 12_000,
    dailyRemain: 276_988_000,
    dailyPercent: 0,
    monthlyLimit: 554_000_000,
    monthlyUsed: 260_000,
    monthlyRemain: 553_740_000,
    monthlyPercent: 0.05,
    perProjectTokens: 659_900,
    remainingProjects: 839,
    maxConcurrency: 10,
    tpm: 210_000,
    rpm: 22,
    costPerMillionTokens: 10
  },
  scenes: [
    { code: 'RULE', calls: 60, totalTokens: 160_000, avgLatencyMs: 1020, degradedCalls: 4, rateLimitedCalls: 1 },
    { code: 'INDICATOR', calls: 40, totalTokens: 90_000, avgLatencyMs: 640, degradedCalls: 0, rateLimitedCalls: 0 }
  ],
  models: [
    { code: 'Qwen3-235B-A22B', calls: 55, totalTokens: 180_000, avgLatencyMs: 990, degradedCalls: 3, rateLimitedCalls: 2 }
  ],
  projects: [{ projectId: 7, projectName: '城东产业园区基础设施建设项目', calls: 32, totalTokens: 120_000 }],
  trend: [
    { date: '2026-12-10', calls: 3, totalTokens: 4000, rateLimitedCalls: 0 },
    { date: '2026-12-11', calls: 5, totalTokens: 6000, rateLimitedCalls: 1 },
    { date: '2026-12-12', calls: 10, totalTokens: 12000, rateLimitedCalls: 0 }
  ],
  generatedAt: '2026-12-12 12:30:00'
}

const queues = [
  {
    type: 'PARSE',
    typeName: '解析',
    enabled: true,
    concurrency: 2,
    capacity: 20,
    active: 0,
    waiting: 1,
    rejected: 2,
    completed: 5,
    waitMs: 3000
  },
  {
    type: 'MODEL',
    typeName: '模型',
    enabled: true,
    concurrency: 10,
    capacity: 50,
    active: 3,
    waiting: 0,
    rejected: 0,
    completed: 120,
    waitMs: 3000
  },
  {
    type: 'RULE',
    typeName: '规则',
    enabled: true,
    concurrency: 4,
    capacity: 30,
    active: 1,
    waiting: 0,
    rejected: 0,
    completed: 40,
    waitMs: 3000
  }
]

beforeEach(() => {
  mocks.fetchAiUsageSummary.mockResolvedValue(summary)
  mocks.fetchResourceQueues.mockResolvedValue(queues)
  mocks.fetchDicts.mockResolvedValue({
    ai_scene: [
      { code: 'RULE', name: '规则语义研判', remark: 'green' },
      { code: 'INDICATOR', name: '指标结构化抽取', remark: 'blue' }
    ]
  })
  mocks.exportAiUsage.mockResolvedValue(new Blob(['csv']))
  mocks.toast.mockReset()
})

describe('模型用量与成本看板', () => {
  it('加载用量指标、字典场景名称与配额余量', async () => {
    const wrapper = mount(AiUsage)
    await flushPromises()

    expect(wrapper.text()).toContain('今日 token')
    expect(wrapper.text()).toContain('1.2 万')
    expect(wrapper.text()).toContain('26.0 万')
    expect(wrapper.text()).toContain('规则语义研判')
    expect(wrapper.text()).toContain('指标结构化抽取')
    expect(wrapper.text()).toContain('Qwen3-235B-A22B')
    expect(wrapper.text()).toContain('城东产业园区基础设施建设项目')
    expect(wrapper.text()).toContain('剩余可承载约')
    expect(wrapper.text()).toContain('839')
    expect(wrapper.findAll('.ai-trend-col')).toHaveLength(3)
    expect(mocks.fetchAiUsageSummary).toHaveBeenCalledWith(14)
    expect(wrapper.text()).toContain('资源队列（隔离）')
    expect(wrapper.text()).toContain('解析')
    expect(wrapper.text()).toContain('模型')
    expect(wrapper.text()).toContain('规则')
    expect(wrapper.text()).toContain('累计拒绝')
    expect(wrapper.text()).toContain('3,000 ms')
  })

  it('切换统计窗口后按新的天数重新汇总', async () => {
    const wrapper = mount(AiUsage)
    await flushPromises()
    mocks.fetchAiUsageSummary.mockClear()

    await wrapper.find('.ai-ctrl select').setValue(30)
    await flushPromises()

    expect(mocks.fetchAiUsageSummary).toHaveBeenCalledWith(30)
  })

  it('导出 CSV 按天数为参数并提示导出成功', async () => {
    globalThis.URL.createObjectURL = vi.fn(() => 'blob:usage')
    globalThis.URL.revokeObjectURL = vi.fn()
    HTMLAnchorElement.prototype.click = vi.fn()

    const wrapper = mount(AiUsage)
    await flushPromises()

    const exportButton = wrapper.findAll('button').find((btn) => btn.text().includes('导出 CSV'))
    await exportButton!.trigger('click')
    await flushPromises()

    expect(mocks.exportAiUsage).toHaveBeenCalledWith(14)
    expect(mocks.toast).toHaveBeenCalledWith('用量明细已导出')
  })

  it('成本单价已配置时展示折算金额', async () => {
    const wrapper = mount(AiUsage)
    await flushPromises()

    expect(wrapper.text()).toContain('¥ 2.60')
    expect(wrapper.text()).toContain('¥ 9.80')
  })
})
