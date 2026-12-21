import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  askAiAssistant: vi.fn(),
  fetchKbLibs: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/ai', () => ({
  askAiAssistant: mocks.askAiAssistant
}))
vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs
}))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import AssistantPage from '@/views/ai/assistant.vue'

const citations = [
  {
    docId: 11,
    docName: '专项债券项目财务评估报告编制指引.pdf',
    libName: '财政评审标准库',
    pageNo: 9,
    section: '四、覆盖倍数',
    content: '专项债券项目本息覆盖倍数原则上不低于 1.2 倍。',
    score: 0.96
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchKbLibs.mockResolvedValue([{ id: 1, name: '财政评审标准库' }])
})

const mountPage = () => mount(AssistantPage)

describe('AI 助手问答页', () => {
  it('接入模型时展示答案、模型与引用片段', async () => {
    mocks.askAiAssistant.mockResolvedValue({
      answer: '本息覆盖倍数原则上不低于 1.2 倍 [1]。',
      citations,
      method: 'RAG_MODEL',
      model: 'qwen3.5-fast',
      topScore: 0.96,
      degraded: false,
      elapsedMs: 820
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('textarea').setValue('覆盖倍数参考线是多少？')
    await wrapper.find('.ask-actions .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.askAiAssistant).toHaveBeenCalledWith({ query: '覆盖倍数参考线是多少？', libId: undefined, topK: 5 })
    expect(wrapper.text()).toContain('检索增强生成')
    expect(wrapper.text()).toContain('qwen3.5-fast')
    expect(wrapper.find('.ask-answer').text()).toContain('1.2 倍')
    expect(wrapper.findAll('.ask-hit')).toHaveLength(1)
    expect(wrapper.find('.ask-hit').text()).toContain('第 9 页')
    expect(wrapper.find('.ask-hit').text()).toContain('96.0%')
  })

  it('未接入模型时展示降级提示并仅返回检索片段', async () => {
    mocks.askAiAssistant.mockResolvedValue({
      answer: null,
      citations,
      method: 'RETRIEVAL_ONLY',
      model: null,
      topScore: 0.96,
      degraded: true,
      notice: '未接入模型（app.ai.base-url 为空），仅返回知识库检索片段，未生成答案',
      elapsedMs: 40
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('textarea').setValue('覆盖倍数参考线是多少？')
    await wrapper.find('.ask-actions .btn.primary').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('仅检索片段')
    expect(wrapper.find('.ask-notice').text()).toContain('未接入模型')
    expect(wrapper.find('.ask-empty').text()).toContain('未生成模型答案')
    expect(wrapper.findAll('.ask-hit')).toHaveLength(1)
  })

  it('接口异常时提示且不渲染结果', async () => {
    mocks.askAiAssistant.mockRejectedValue(new Error('网络异常'))
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('textarea').setValue('覆盖倍数参考线是多少？')
    await wrapper.find('.ask-actions .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith('网络异常')
    expect(wrapper.find('.ask-result').exists()).toBe(false)
  })
})
