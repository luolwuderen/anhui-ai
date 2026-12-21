import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchParams: vi.fn(),
  fetchDicts: vi.fn(),
  updateParam: vi.fn(),
  resetParam: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/system', () => mocks)

vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal<typeof import('element-plus')>()
  return {
    ...actual,
    ElMessage: {
      success: feedback.success,
      warning: feedback.warning,
      error: feedback.error
    },
    ElMessageBox: { confirm: feedback.confirm }
  }
})

import ParamPage from '@/views/system/param.vue'

const params = [
  {
    id: 1,
    paramKey: 'task.concurrency',
    paramName: '任务执行并发度',
    paramValue: '8',
    defaultValue: '8',
    paramType: 'NUMBER',
    category: 'BUSINESS',
    updateTime: '2026-12-12 10:00:00'
  },
  {
    id: 2,
    paramKey: 'ai.confidence.threshold',
    paramName: 'AI 结论置信度阈值',
    paramValue: '0.7',
    defaultValue: '0.6',
    paramType: 'DECIMAL',
    category: 'BUSINESS',
    updateTime: '2026-12-12 10:00:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchParams.mockResolvedValue(params)
  mocks.fetchDicts.mockResolvedValue({
    param_category: [{ code: 'BUSINESS', name: '业务参数', remark: 'blue' }],
    param_type: [
      { code: 'NUMBER', name: '整数' },
      { code: 'DECIMAL', name: '小数' }
    ]
  })
  mocks.updateParam.mockResolvedValue({})
  mocks.resetParam.mockResolvedValue({})
  feedback.confirm.mockResolvedValue('confirm')
})

function mountPage() {
  return mount(ParamPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('参数配置页', () => {
  it('参数值与默认值不一致时标记已调整', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('task.concurrency')
    expect(wrapper.text()).toContain('已调整')
    expect(wrapper.text()).toContain('业务参数')
    expect(wrapper.text()).toContain('小数')
  })

  it('行内修改参数值并保存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const editButton = wrapper.findAll('button').filter((item) => item.text().includes('修改'))[0]
    await editButton.trigger('click')

    const input = wrapper.find('.inline-input')
    expect(input.exists()).toBe(true)
    await input.setValue('16')

    const saveButton = wrapper.findAll('button').find((item) => item.text().includes('保存'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.updateParam).toHaveBeenCalledWith(1, '16')
    expect(feedback.success).toHaveBeenCalled()
  })

  it('恢复默认值需确认后调用接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const resetButton = wrapper.findAll('button').filter((item) => item.text().includes('恢复默认'))[1]
    await resetButton.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.resetParam).toHaveBeenCalledWith(2)
  })

  it('AI 模型分类下的置信度阈值参数可渲染与编辑', async () => {
    mocks.fetchParams.mockResolvedValue([
      {
        id: 10,
        paramKey: 'ai.confidence.doc_classify',
        paramName: '文档分类置信度阈值',
        paramValue: '0.75',
        defaultValue: '0.75',
        paramType: 'DECIMAL',
        category: 'AI',
        updateTime: '2026-12-13 10:00:00'
      },
      {
        id: 11,
        paramKey: 'ai.confidence.similarity',
        paramName: '文本相似度阈值',
        paramValue: '0.82',
        defaultValue: '0.82',
        paramType: 'DECIMAL',
        category: 'AI',
        updateTime: '2026-12-13 10:00:00'
      }
    ])
    mocks.fetchDicts.mockResolvedValue({
      param_category: [
        { code: 'BUSINESS', name: '业务参数', remark: 'blue' },
        { code: 'AI', name: 'AI 模型', remark: 'purple' }
      ],
      param_type: [
        { code: 'NUMBER', name: '整数' },
        { code: 'DECIMAL', name: '小数' }
      ]
    })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('ai.confidence.doc_classify')
    expect(wrapper.text()).toContain('文档分类置信度阈值')
    expect(wrapper.text()).toContain('AI 模型')
    expect(wrapper.text()).toContain('0.75')

    const editButton = wrapper.findAll('button').filter((item) => item.text().includes('修改'))[0]
    await editButton.trigger('click')
    const input = wrapper.find('.inline-input')
    expect(input.exists()).toBe(true)
    await input.setValue('0.90')
    const saveButton = wrapper.findAll('button').find((item) => item.text().includes('保存'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.updateParam).toHaveBeenCalledWith(10, '0.90')
    expect(feedback.success).toHaveBeenCalled()
  })
})
