import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchDifyConfig: vi.fn(),
  fetchDifyRuns: vi.fn(),
  runDifyWorkflow: vi.fn(),
  testDifyConnectivity: vi.fn(),
  toast: vi.fn(),
  push: vi.fn()
}))

vi.mock('@/api/dify', () => ({
  fetchDifyConfig: mocks.fetchDifyConfig,
  fetchDifyRuns: mocks.fetchDifyRuns,
  runDifyWorkflow: mocks.runDifyWorkflow,
  testDifyConnectivity: mocks.testDifyConnectivity
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

vi.mock('vue-router', () => ({
  useRoute: () => ({ query: {} }),
  useRouter: () => ({ push: mocks.push })
}))

import DifyPage from '@/views/workflow/dify.vue'

const baseConfig = {
  enabled: false,
  consoleBaseUrl: '',
  apiBaseUrl: '',
  appId: '',
  apiKeyConfigured: false,
  user: 'debt-audit',
  timeoutSeconds: 120,
  embedUrl: '',
  ready: false,
  notice: '未启用 Dify 编排（dify.enabled=false），流程编排仍使用本地引擎'
}

describe('工作流编排（Dify）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchDifyRuns.mockResolvedValue([])
  })

  it('未启用时展示配置指引，不嵌入 iframe', async () => {
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig })
    const wrapper = mount(DifyPage)
    await flushPromises()

    expect(wrapper.text()).toContain('Dify 编排未就绪')
    expect(wrapper.text()).toContain('dify.api.base-url')
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.text()).toContain('本地引擎')
  })

  it('已就绪时嵌入 Dify 编排页并展示嵌入地址', async () => {
    mocks.fetchDifyConfig.mockResolvedValue({
      ...baseConfig,
      enabled: true,
      ready: true,
      consoleBaseUrl: 'http://127.0.0.1:8088',
      apiBaseUrl: 'http://127.0.0.1:8088/v1',
      appId: 'app-1',
      apiKeyConfigured: true,
      embedUrl: 'http://127.0.0.1:8088/app/app-1/workflow',
      notice: ''
    })
    const wrapper = mount(DifyPage)
    await flushPromises()

    const frame = wrapper.find('iframe')
    expect(frame.exists()).toBe(true)
    expect(frame.attributes('src')).toBe('http://127.0.0.1:8088/app/app-1/workflow')
    expect(wrapper.text()).toContain('已接入 Dify')
  })

  it('开启同源代理时嵌入本站相对地址并展示代理标记', async () => {
    mocks.fetchDifyConfig.mockResolvedValue({
      ...baseConfig,
      enabled: true,
      ready: true,
      proxyEnabled: true,
      proxyTarget: 'http://127.0.0.1:8088',
      appId: 'app-1',
      apiKeyConfigured: true,
      embedUrl: '/dify/app/app-1/workflow',
      notice: ''
    })
    const wrapper = mount(DifyPage)
    await flushPromises()

    const frame = wrapper.find('iframe')
    expect(frame.exists()).toBe(true)
    expect(frame.attributes('src')).toBe('/dify/app/app-1/workflow')
    expect(wrapper.text()).toContain('同源代理')
  })

  it('打开运行记录时加载并展示 Dify 运行结果', async () => {
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig, enabled: true, ready: true })
    mocks.fetchDifyRuns.mockResolvedValue([
      {
        id: 1,
        runNo: 'DF20261217120000001',
        appId: 'app-1',
        responseMode: 'blocking',
        status: 'SUCCEEDED',
        inputs: {},
        outputs: { summary: '通过' },
        steps: [{ index: 1, title: '开始', status: 'succeeded' }],
        elapsedMs: 1200,
        totalTokens: 88,
        totalSteps: 1,
        operator: '张三'
      }
    ])
    const wrapper = mount(DifyPage)
    await flushPromises()

    await wrapper.findAll('button').find((btn) => btn.text().includes('运行记录'))!.trigger('click')
    await flushPromises()

    expect(mocks.fetchDifyRuns).toHaveBeenCalled()
    expect(wrapper.text()).toContain('DF20261217120000001')
    expect(wrapper.text()).toContain('成功')
  })
})
