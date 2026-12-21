import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchAiServices: vi.fn(),
  saveAiService: vi.fn(),
  testAiService: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/ai', () => ({
  fetchAiServices: mocks.fetchAiServices,
  saveAiService: mocks.saveAiService,
  testAiService: mocks.testAiService
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import ServiceConfig from '@/views/ai/serviceConfig.vue'

const services = [
  {
    code: 'parse',
    name: '文档解析服务',
    baseUrl: '',
    apiKeyConfigured: false,
    apiKeyMasked: '',
    enabled: true,
    usable: false,
    model: ''
  },
  {
    code: 'small-model',
    name: '解析小模型服务',
    baseUrl: 'http://10.0.0.1:8000/v1',
    apiKeyConfigured: true,
    apiKeyMasked: 'sk-1********abcd',
    enabled: true,
    usable: true,
    classifyModel: 'ERNIE-3.0-Tiny',
    sensitiveModel: 'ERNIE-3.0-Tiny',
    multimodalModel: 'Qwen2.5-VL-3B'
  },
  {
    code: 'similarity',
    name: '文本向量服务',
    baseUrl: '',
    apiKeyConfigured: false,
    apiKeyMasked: '',
    enabled: false,
    usable: false,
    model: 'bge-small-zh',
    threshold: 0.82
  },
  {
    code: 'milvus',
    name: '向量检索库',
    baseUrl: '',
    apiKeyConfigured: false,
    apiKeyMasked: '',
    enabled: true,
    usable: false,
    collection: 'debt_audit_kb',
    dimension: 512
  }
]

function buttonsOf(wrapper: ReturnType<typeof mount>, text: string) {
  return wrapper.findAll('button').filter((button) => button.text() === text)
}

describe('AI 服务配置页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchAiServices.mockResolvedValue(services)
    mocks.saveAiService.mockResolvedValue({})
  })

  it('渲染四类服务与接入状态，密钥只显示掩码', async () => {
    const wrapper = mount(ServiceConfig)
    await flushPromises()

    expect(wrapper.findAll('.ma-card')).toHaveLength(4)
    expect(wrapper.text()).toContain('文档解析服务')
    expect(wrapper.text()).toContain('解析小模型服务')
    expect(wrapper.text()).toContain('文本向量服务')
    expect(wrapper.text()).toContain('向量检索库')
    expect(wrapper.text()).toContain('待配置地址')
    expect(wrapper.text()).toContain('已接入')
    expect(wrapper.text()).toContain('已停用')
    const keyInput = wrapper.findAll('input[type="password"]')[1]
    expect(keyInput.attributes('placeholder')).toContain('已配置 sk-1********abcd，留空不修改')
    expect(wrapper.text()).not.toContain('sk-1234567890')
  })

  it('保存小模型服务时密钥留空不下传 apiKey', async () => {
    const wrapper = mount(ServiceConfig)
    await flushPromises()

    await buttonsOf(wrapper, '保存')[1].trigger('click')
    await flushPromises()

    const payload = mocks.saveAiService.mock.calls[0][1]
    expect(mocks.saveAiService.mock.calls[0][0]).toBe('small-model')
    expect(payload.baseUrl).toBe('http://10.0.0.1:8000/v1')
    expect(payload.apiKey).toBeUndefined()
    expect(payload.classifyModel).toBe('ERNIE-3.0-Tiny')
    expect(payload.multimodalModel).toBe('Qwen2.5-VL-3B')
    expect(payload.enabled).toBe(true)
  })

  it('保存向量服务时提交模型名与阈值', async () => {
    const wrapper = mount(ServiceConfig)
    await flushPromises()

    await buttonsOf(wrapper, '保存')[2].trigger('click')
    await flushPromises()

    const payload = mocks.saveAiService.mock.calls[0][1]
    expect(mocks.saveAiService.mock.calls[0][0]).toBe('similarity')
    expect(payload.model).toBe('bge-small-zh')
    expect(payload.threshold).toBe(0.82)
  })

  it('保存向量检索库时提交集合名与维度', async () => {
    const wrapper = mount(ServiceConfig)
    await flushPromises()

    await buttonsOf(wrapper, '保存')[3].trigger('click')
    await flushPromises()

    const payload = mocks.saveAiService.mock.calls[0][1]
    expect(mocks.saveAiService.mock.calls[0][0]).toBe('milvus')
    expect(payload.collection).toBe('debt_audit_kb')
    expect(payload.dimension).toBe(512)
  })

  it('连通性测试失败时展示失败原因', async () => {
    mocks.testAiService.mockResolvedValue({
      service: 'parse',
      success: false,
      latencyMs: 0,
      message: '未配置接入地址，请先保存配置'
    })
    const wrapper = mount(ServiceConfig)
    await flushPromises()

    await buttonsOf(wrapper, '连通性测试')[0].trigger('click')
    await flushPromises()

    expect(mocks.testAiService).toHaveBeenCalledWith('parse')
    expect(wrapper.text()).toContain('未配置接入地址')
  })
})
