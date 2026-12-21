import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchKbLibs: vi.fn(),
  fetchAiPrompts: vi.fn(),
  createAiPrompt: vi.fn(),
  updateAiPrompt: vi.fn(),
  publishAiPrompt: vi.fn(),
  copyAiPrompt: vi.fn(),
  deleteAiPrompt: vi.fn(),
  runAiPromptAb: vi.fn(),
  fetchAiPromptAbHistory: vi.fn(),
  fetchAiPromptAbDetail: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs
}))

vi.mock('@/api/ai', () => ({
  fetchAiPrompts: mocks.fetchAiPrompts,
  createAiPrompt: mocks.createAiPrompt,
  updateAiPrompt: mocks.updateAiPrompt,
  publishAiPrompt: mocks.publishAiPrompt,
  copyAiPrompt: mocks.copyAiPrompt,
  deleteAiPrompt: mocks.deleteAiPrompt,
  runAiPromptAb: mocks.runAiPromptAb,
  fetchAiPromptAbHistory: mocks.fetchAiPromptAbHistory,
  fetchAiPromptAbDetail: mocks.fetchAiPromptAbDetail
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import PromptIteration from '@/views/ai/promptIteration.vue'

function prompt(overrides: Record<string, any>) {
  return {
    id: 1,
    scene: 'QA',
    sceneName: '问答助手',
    variant: 'DEFAULT',
    variantName: '通用',
    version: 1,
    systemPrompt: '系统提示词',
    userTemplate: '资料：{{context}}\n问题：{{query}}',
    variables: 'query,context',
    status: 'PUBLISHED',
    statusName: '已发布',
    builtin: true,
    effective: true,
    remark: '内置默认',
    operator: '系统',
    publishTime: '2026-12-14T10:00:00',
    updateTime: '2026-12-14T10:00:00',
    ...overrides
  }
}

const qaPublished = prompt({ id: 1 })
const qaDraft = prompt({
  id: 2,
  version: 2,
  status: 'DRAFT',
  statusName: '草稿',
  builtin: false,
  effective: false,
  remark: '调优版',
  operator: '张伟',
  publishTime: null,
  updateTime: '2026-12-14T11:00:00'
})
const indicatorSingle = prompt({
  id: 3,
  scene: 'INDICATOR',
  sceneName: '指标提取',
  variant: 'SINGLE',
  variantName: '单条提取',
  variables: 'docName,indicator,requirement,context'
})
const indicatorBatch = prompt({
  id: 4,
  scene: 'INDICATOR',
  sceneName: '指标提取',
  variant: 'BATCH',
  variantName: '批量提取',
  variables: 'context,indicators'
})
const ruleDefault = prompt({
  id: 5,
  scene: 'RULE',
  sceneName: '规则研判',
  variant: 'DEFAULT',
  variantName: '通用',
  variables: 'code,name,content,text'
})

const prompts = [qaPublished, qaDraft, indicatorSingle, indicatorBatch, ruleDefault]

const trialResult = {
  id: 8,
  abNo: 'AB-20261214120000123',
  mode: 'TRIAL',
  modeName: '试跑对比',
  scene: 'QA',
  sceneName: '问答助手',
  variant: 'DEFAULT',
  variantName: '通用',
  baseVersion: 1,
  targetVersion: 2,
  baseThinking: false,
  targetThinking: true,
  caseTotal: 1,
  baseKeywordRate: null,
  targetKeywordRate: null,
  keywordRateDelta: null,
  baseFullHitCount: 0,
  targetFullHitCount: 0,
  baseRefusalCount: 0,
  targetRefusalCount: 0,
  baseLatencyMs: 120,
  targetLatencyMs: 200,
  baseTotalTokens: 300,
  targetTotalTokens: 500,
  baseReasoningTokens: 40,
  targetReasoningTokens: 0,
  notice: '试跑对比不做自动评分，请人工判读两侧输出',
  operator: '张伟',
  details: [
    {
      question: '试跑输入：query=资金用途；context=片段',
      baseOutput: '基准回答：资金用于公益性项目',
      baseHitKeywords: 0,
      baseKeywordTotal: 0,
      baseRefused: false,
      baseLatencyMs: 120,
      baseTotalTokens: 300,
      baseReasoningTokens: 40,
      targetOutput: '对比回答：资料未提及',
      targetHitKeywords: 0,
      targetKeywordTotal: 0,
      targetRefused: true,
      targetLatencyMs: 200,
      targetTotalTokens: 500,
      targetReasoningTokens: 0
    }
  ]
}

const batchResult = {
  ...trialResult,
  mode: 'BATCH',
  modeName: '问题集批量',
  caseTotal: 2,
  baseKeywordRate: 0.5,
  targetKeywordRate: 1,
  keywordRateDelta: 50,
  baseFullHitCount: 1,
  targetFullHitCount: 2,
  baseRefusalCount: 1,
  targetRefusalCount: 0,
  notice: '批量指标按 RAG 评测问题集的期望要点统计，答案为模型真实输出',
  details: [
    {
      question: '专项债券资金如何管理',
      expectedKeywords: '资金管理|专项债券',
      baseOutput: '资金管理包含专项债券',
      baseHitKeywords: 2,
      baseKeywordTotal: 2,
      baseRefused: false,
      baseLatencyMs: 100,
      baseTotalTokens: 300,
      baseReasoningTokens: 0,
      targetOutput: '资金管理包含专项债券并按专款专用',
      targetHitKeywords: 2,
      targetKeywordTotal: 2,
      targetRefused: false,
      targetLatencyMs: 80,
      targetTotalTokens: 220,
      targetReasoningTokens: 0
    },
    {
      question: '收益平衡如何测算',
      expectedKeywords: '收益平衡',
      baseOutput: '资料未提及',
      baseHitKeywords: 0,
      baseKeywordTotal: 1,
      baseRefused: true,
      baseLatencyMs: 50,
      baseTotalTokens: 120,
      baseReasoningTokens: 0,
      targetOutput: '收益平衡按覆盖倍数测算',
      targetHitKeywords: 1,
      targetKeywordTotal: 1,
      targetRefused: false,
      targetLatencyMs: 70,
      targetTotalTokens: 240,
      targetReasoningTokens: 0
    }
  ]
}

const historyRow = {
  id: 8,
  abNo: 'AB-20261214120000123',
  mode: 'BATCH',
  modeName: '问题集批量',
  scene: 'QA',
  sceneName: '问答助手',
  variant: 'DEFAULT',
  variantName: '通用',
  baseVersion: 1,
  targetVersion: 2,
  baseThinking: false,
  targetThinking: false,
  caseTotal: 2,
  keywordRateDelta: 50,
  createTime: '2026-12-14T12:00:00'
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchKbLibs.mockResolvedValue([{ id: 1, name: '专项债券政策法规库' }])
  mocks.fetchAiPrompts.mockResolvedValue(prompts)
  mocks.fetchAiPromptAbHistory.mockResolvedValue([historyRow])
  mocks.publishAiPrompt.mockResolvedValue(qaDraft)
  mocks.createAiPrompt.mockResolvedValue({ ...qaDraft, id: 9, version: 3 })
  mocks.runAiPromptAb.mockResolvedValue(trialResult)
  mocks.fetchAiPromptAbDetail.mockResolvedValue(batchResult)
})

const mountPage = () => mount(PromptIteration)

function linkByText(wrapper: ReturnType<typeof mountPage>, text: string) {
  return wrapper.findAll('a').find((item) => item.text() === text)
}

function buttonByText(wrapper: ReturnType<typeof mountPage>, text: string) {
  return wrapper.findAll('button').find((item) => item.text().includes(text))
}

async function openAbTab(wrapper: ReturnType<typeof mountPage>) {
  await wrapper.findAll('.pi-tab')[1].trigger('click')
  await flushPromises()
}

describe('提示词迭代', () => {
  it('按场景与变体分组展示版本，统计生效与草稿', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchAiPrompts).toHaveBeenCalled()
    expect(wrapper.findAll('.pi-panel').length).toBeGreaterThanOrEqual(4)
    expect(wrapper.text()).toContain('问答助手 · 通用')
    expect(wrapper.text()).toContain('指标提取 · 批量提取')
    expect(wrapper.text()).toContain('规则研判 · 通用')
    expect(wrapper.text()).toContain('生效 v1')
    expect(wrapper.text()).toContain('草稿待发布')
    expect(wrapper.text()).toContain('调优版')
  })

  it('按场景筛选只保留所选场景的单元', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('select')[0].setValue('INDICATOR')
    await flushPromises()

    expect(wrapper.text()).toContain('指标提取 · 单条提取')
    expect(wrapper.text()).not.toContain('规则研判 · 通用')
  })

  it('新建草稿校验占位符后提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonByText(wrapper, '新建草稿')!.trigger('click')
    await flushPromises()

    const textareas = wrapper.findAll('.modal textarea')
    await textareas[0].setValue('你是问答助手')
    await textareas[1].setValue('问题：{{query}}')
    await buttonByText(wrapper, '保存草稿')!.trigger('click')
    await flushPromises()

    expect(mocks.createAiPrompt).not.toHaveBeenCalled()
    expect(mocks.toast).toHaveBeenCalledWith(
      '用户模板缺少必需占位符：{{context}}',
      'warn'
    )

    await wrapper.findAll('.modal textarea')[1].setValue('资料：{{context}}\n问题：{{query}}')
    await buttonByText(wrapper, '保存草稿')!.trigger('click')
    await flushPromises()

    expect(mocks.createAiPrompt).toHaveBeenCalledWith({
      scene: 'QA',
      variant: 'DEFAULT',
      systemPrompt: '你是问答助手',
      userTemplate: '资料：{{context}}\n问题：{{query}}',
      remark: null
    })
  })

  it('发布草稿后重新加载版本列表', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await linkByText(wrapper, '发布')!.trigger('click')
    await flushPromises()

    expect(mocks.publishAiPrompt).toHaveBeenCalledWith(2)
    expect(mocks.fetchAiPrompts).toHaveBeenCalledTimes(2)
    expect(mocks.toast).toHaveBeenCalledWith('v2 已发布并生效')
  })

  it('试跑对比按占位符录入输入并展示两侧输出', async () => {
    const wrapper = mountPage()
    await flushPromises()
    await openAbTab(wrapper)

    const textareas = wrapper.findAll('.pi-form-col textarea')
    expect(textareas.length).toBe(2)
    await textareas[0].setValue('资金用途')
    await textareas[1].setValue('专项债券资金应当用于公益性项目')
    await wrapper.findAll('.pi-check input')[1].setValue(true)
    await buttonByText(wrapper, '执行对比')!.trigger('click')
    await flushPromises()

    expect(mocks.runAiPromptAb).toHaveBeenCalledWith({
      mode: 'TRIAL',
      scene: 'QA',
      variant: 'DEFAULT',
      basePromptId: 1,
      targetPromptId: 2,
      baseThinking: false,
      targetThinking: true,
      input: { query: '资金用途', context: '专项债券资金应当用于公益性项目' }
    })
    expect(wrapper.text()).toContain('基准回答：资金用于公益性项目')
    expect(wrapper.text()).toContain('对比回答：资料未提及')
    expect(wrapper.text()).toContain('试跑对比不做自动评分')
  })

  it('批量模式提交知识库与题数并展示覆盖率变化', async () => {
    mocks.runAiPromptAb.mockResolvedValue(batchResult)
    const wrapper = mountPage()
    await flushPromises()
    await openAbTab(wrapper)

    const selects = wrapper.findAll('select')
    await selects[3].setValue('BATCH')
    await flushPromises()
    await buttonByText(wrapper, '执行对比')!.trigger('click')
    await flushPromises()

    expect(mocks.runAiPromptAb).toHaveBeenCalledWith({
      mode: 'BATCH',
      scene: 'QA',
      variant: 'DEFAULT',
      basePromptId: 1,
      targetPromptId: 2,
      baseThinking: false,
      targetThinking: false,
      libId: null,
      topK: 5,
      limit: 10
    })
    expect(wrapper.text()).toContain('50.0%')
    expect(wrapper.text()).toContain('100.0%')
    expect(wrapper.text()).toContain('+50.00pp')
    expect(wrapper.text()).toContain('收益平衡如何测算')
  })

  it('历史批次可回看当时的明细', async () => {
    const wrapper = mountPage()
    await flushPromises()
    await openAbTab(wrapper)

    expect(wrapper.text()).toContain('AB-20261214120000123')
    await linkByText(wrapper, '回看')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAiPromptAbDetail).toHaveBeenCalledWith(8)
    expect(wrapper.text()).toContain('批量指标按 RAG 评测问题集的期望要点统计')
  })
})
