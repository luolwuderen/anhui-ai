import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchAiProviders: vi.fn(),
  saveAiProvider: vi.fn(),
  switchAiProvider: vi.fn(),
  saveAiSceneRoutes: vi.fn(),
  testAiProvider: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/ai', () => ({
  fetchAiProviders: mocks.fetchAiProviders,
  saveAiProvider: mocks.saveAiProvider,
  switchAiProvider: mocks.switchAiProvider,
  saveAiSceneRoutes: mocks.saveAiSceneRoutes,
  testAiProvider: mocks.testAiProvider
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import ModelAccess from '@/views/ai/modelAccess.vue'

const overview = {
  active: 'deepseek',
  fallbackConfigured: false,
  providers: [
    {
      code: 'deepseek',
      name: 'DeepSeek',
      baseUrl: 'https://api.deepseek.com/v1',
      apiKeyMasked: 'sk-d********1234',
      apiKeyConfigured: true,
      fastModel: 'deepseek-chat',
      mainModel: 'deepseek-chat',
      reviewModel: 'deepseek-reasoner',
      enabled: true,
      usable: true
    },
    {
      code: 'qwen',
      name: '通义千问',
      baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
      apiKeyMasked: '',
      apiKeyConfigured: false,
      fastModel: 'qwen-turbo',
      mainModel: 'qwen-plus',
      reviewModel: 'qwen-max',
      enabled: true,
      usable: false
    }
  ],
  scenes: [
    { scene: 'fragment', providerCode: '' },
    { scene: 'indicator', providerCode: '' },
    { scene: 'rule', providerCode: '' },
    { scene: 'rule_review', providerCode: 'qwen' },
    { scene: 'report', providerCode: '' },
    { scene: 'qa', providerCode: '' },
    { scene: 'similarity', providerCode: '' }
  ]
}

function buttonsOf(wrapper: ReturnType<typeof mount>, text: string) {
  return wrapper.findAll('button').filter((button) => button.text() === text)
}

describe('模型接入页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchAiProviders.mockResolvedValue(overview)
    mocks.saveAiProvider.mockResolvedValue({})
    mocks.switchAiProvider.mockResolvedValue({})
    mocks.saveAiSceneRoutes.mockResolvedValue({})
  })

  it('渲染两家供应商与七个场景，密钥只显示掩码', async () => {
    const wrapper = mount(ModelAccess)
    await flushPromises()

    expect(wrapper.findAll('.ma-card')).toHaveLength(2)
    expect(wrapper.findAll('.ma-table tbody tr')).toHaveLength(7)
    expect(wrapper.text()).toContain('DeepSeek')
    const keyInput = wrapper.findAll('input[type="password"]')[0]
    expect(keyInput.attributes('placeholder')).toContain('已配置 sk-d********1234，留空不修改')
    expect(wrapper.text()).toContain('待配置密钥')
    expect(wrapper.text()).not.toContain('sk-deepseek')
  })

  it('切换默认供应商时调用切换接口并重新加载', async () => {
    const wrapper = mount(ModelAccess)
    await flushPromises()

    await buttonsOf(wrapper, '切换')[0].trigger('click')
    await flushPromises()

    expect(mocks.switchAiProvider).toHaveBeenCalledWith('deepseek')
    expect(mocks.fetchAiProviders).toHaveBeenCalledTimes(2)
  })

  it('保存时密钥留空不下传 apiKey', async () => {
    const wrapper = mount(ModelAccess)
    await flushPromises()

    await buttonsOf(wrapper, '保存')[0].trigger('click')
    await flushPromises()

    const payload = mocks.saveAiProvider.mock.calls[0][1]
    expect(mocks.saveAiProvider.mock.calls[0][0]).toBe('deepseek')
    expect(payload.baseUrl).toBe('https://api.deepseek.com/v1')
    expect(payload.apiKey).toBeUndefined()
    expect(payload.enabled).toBe(true)
  })

  it('连通性测试展示结果', async () => {
    mocks.testAiProvider.mockResolvedValue({
      provider: 'deepseek',
      model: 'deepseek-chat',
      success: false,
      latencyMs: 0,
      message: '未配置接入地址或 API Key，请先保存配置'
    })
    const wrapper = mount(ModelAccess)
    await flushPromises()

    await buttonsOf(wrapper, '连通性测试')[0].trigger('click')
    await flushPromises()

    expect(mocks.testAiProvider).toHaveBeenCalledWith('deepseek')
    expect(wrapper.text()).toContain('未配置接入地址或 API Key')
  })

  it('保存场景路由时把空值作为跟随全局提交', async () => {
    const wrapper = mount(ModelAccess)
    await flushPromises()

    await buttonsOf(wrapper, '保存场景路由')[0].trigger('click')
    await flushPromises()

    const routes = mocks.saveAiSceneRoutes.mock.calls[0][0]
    expect(routes).toHaveLength(7)
    expect(routes[3]).toEqual({ scene: 'rule_review', providerCode: 'qwen' })
    expect(routes[0]).toEqual({ scene: 'fragment', providerCode: '' })
  })
})
