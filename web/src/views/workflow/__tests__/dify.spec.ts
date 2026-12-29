import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchDifyConfig: vi.fn(),
  fetchDifyRuns: vi.fn(),
  runDifyWorkflow: vi.fn(),
  testDifyConnectivity: vi.fn(),
  fetchWorkflow: vi.fn(),
  fetchWorkflowDifyBinding: vi.fn(),
  fetchWorkflowDifyApps: vi.fn(),
  bindWorkflowDifyApp: vi.fn(),
  publishWorkflow: vi.fn(),
  disableWorkflow: vi.fn(),
  fetchDicts: vi.fn(),
  fetchParams: vi.fn(),
  updateParam: vi.fn(),
  fetchKbLibs: vi.fn(),
  searchKb: vi.fn(),
  fetchAiServices: vi.fn(),
  confirm: vi.fn(),
  toast: vi.fn(),
  push: vi.fn(),
  query: {} as Record<string, string>
}))

vi.mock('@/api/dify', () => ({
  fetchDifyConfig: mocks.fetchDifyConfig,
  fetchDifyRuns: mocks.fetchDifyRuns,
  runDifyWorkflow: mocks.runDifyWorkflow,
  testDifyConnectivity: mocks.testDifyConnectivity
}))

vi.mock('@/api/workflow', () => ({
  fetchWorkflow: mocks.fetchWorkflow,
  fetchWorkflowDifyBinding: mocks.fetchWorkflowDifyBinding,
  fetchWorkflowDifyApps: mocks.fetchWorkflowDifyApps,
  bindWorkflowDifyApp: mocks.bindWorkflowDifyApp,
  publishWorkflow: mocks.publishWorkflow,
  disableWorkflow: mocks.disableWorkflow
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts,
  fetchParams: mocks.fetchParams,
  updateParam: mocks.updateParam
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs,
  searchKb: mocks.searchKb
}))

vi.mock('@/api/ai', () => ({ fetchAiServices: mocks.fetchAiServices }))

vi.mock('element-plus', () => ({ ElMessageBox: { confirm: mocks.confirm } }))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

vi.mock('vue-router', () => ({
  useRoute: () => ({ query: mocks.query }),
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
  notice: '未启用 Dify 编排（dify.enabled=false），请先开启后再进入流程编排'
}

describe('工作流编排（Dify）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.query = {}
    mocks.fetchDifyRuns.mockResolvedValue([])
    mocks.fetchKbLibs.mockResolvedValue([])
    mocks.fetchAiServices.mockResolvedValue([])
    mocks.fetchParams.mockResolvedValue([])
    mocks.updateParam.mockResolvedValue({})
    mocks.searchKb.mockResolvedValue([])
    mocks.fetchDicts.mockResolvedValue({
      workflow_status: [
        { code: 'ENABLED', name: '已启用', remark: 'green' },
        { code: 'DRAFT', name: '草稿', remark: 'amber' },
        { code: 'DISABLED', name: '已停用', remark: 'gray' }
      ]
    })
    mocks.fetchWorkflow.mockImplementation(async (id: number) => ({
      id,
      name: `流程${id}`,
      status: 'DRAFT',
      version: 'V1.0'
    }))
    mocks.publishWorkflow.mockImplementation(async (id: number) => ({
      id,
      name: `流程${id}`,
      status: 'ENABLED',
      version: 'V1.0'
    }))
    mocks.disableWorkflow.mockImplementation(async (id: number) => ({
      id,
      name: `流程${id}`,
      status: 'DISABLED',
      version: 'V1.0'
    }))
    mocks.confirm.mockResolvedValue(true)
    mocks.fetchWorkflowDifyBinding.mockResolvedValue({
      workflowId: 9,
      engineType: 'LOCAL',
      appId: null,
      embedUrl: '',
      ready: false
    })
    mocks.bindWorkflowDifyApp.mockResolvedValue({
      workflowId: 9,
      engineType: 'DIFY',
      appId: 'app-9',
      embedUrl: '/dify/app/app-9/workflow',
      ready: true
    })
  })

  it('未启用时展示配置指引，不嵌入 iframe', async () => {
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig })
    const wrapper = mount(DifyPage)
    await flushPromises()

    expect(wrapper.text()).toContain('流程编排未就绪')
    expect(wrapper.text()).toContain('dify.api.base-url')
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.findAll('.wf-tab').map((tab) => tab.text())).toEqual([
      '流程编排',
      '执行追踪与审计',
      '模型与置信度配置'
    ])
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
    expect(wrapper.find('.wf-frame-stage').exists()).toBe(true)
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
    expect(wrapper.find('.wf-tool-btn').exists()).toBe(true)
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

    await wrapper.findAll('.wf-tab').find((tab) => tab.text().includes('执行追踪与审计'))!.trigger('click')
    await flushPromises()

    expect(mocks.fetchDifyRuns).toHaveBeenCalled()
    expect(wrapper.text()).toContain('DF20261217120000001')
    expect(wrapper.text()).toContain('成功')
  })

  it('指定 workflowId 但未绑定时展示开通卡片，绑定后使用独立应用地址', async () => {
    mocks.query = { workflowId: '9' }
    mocks.fetchDifyConfig.mockResolvedValue({
      ...baseConfig,
      enabled: true,
      ready: true,
      embedUrl: '/dify/app/global/workflow'
    })
    const wrapper = mount(DifyPage)
    await flushPromises()

    expect(mocks.fetchWorkflowDifyBinding).toHaveBeenCalledWith(9)
    expect(mocks.fetchWorkflow).toHaveBeenCalledWith(9)
    expect(wrapper.text()).toContain('接入独立 Dify 画布')
    expect(wrapper.find('iframe').exists()).toBe(false)

    await wrapper.findAll('button').find((btn) => btn.text().includes('创建并绑定'))!.trigger('click')
    await flushPromises()

    expect(mocks.bindWorkflowDifyApp).toHaveBeenCalledWith(9, {})
    const frame = wrapper.find('iframe')
    expect(frame.exists()).toBe(true)
    expect(frame.attributes('src')).toBe('/dify/app/app-9/workflow')
  })

  it('可从工作流应用选择已有应用并自动绑定，已占用应用禁选', async () => {
    mocks.query = { workflowId: '9' }
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig, enabled: true, ready: true })
    mocks.fetchWorkflowDifyApps.mockResolvedValue([
      { appId: 'app-a', name: '测试4', mode: 'workflow' },
      { appId: 'app-b', name: '测试熵舟', mode: 'workflow', boundWorkflowId: 21, boundWorkflowName: '已有流程' }
    ])

    const wrapper = mount(DifyPage)
    await flushPromises()

    const modeSelect = wrapper.find('.dify-bind-card select')
    await modeSelect.setValue('pick')
    await flushPromises()

    expect(mocks.fetchWorkflowDifyApps).toHaveBeenCalledTimes(1)
    const selects = wrapper.findAll('.dify-bind-card select')
    expect(selects).toHaveLength(2)
    const options = selects[1].findAll('option')
    expect(options.map((option) => option.text())).toEqual([
      '请选择工作流应用',
      '测试4',
      '测试熵舟（已绑定流程 21）'
    ])
    expect(options[2].attributes('disabled')).toBeDefined()

    await selects[1].setValue('app-a')
    await wrapper.findAll('button').find((btn) => btn.text() === '绑定所选应用')!.trigger('click')
    await flushPromises()

    expect(mocks.bindWorkflowDifyApp).toHaveBeenCalledWith(9, { appId: 'app-a' })
    expect(wrapper.find('iframe').attributes('src')).toBe('/dify/app/app-9/workflow')
  })

  it('已绑定流程使用后端返回的独立 embedUrl，而非全局应用', async () => {
    mocks.query = { workflowId: '3' }
    mocks.fetchWorkflowDifyBinding.mockResolvedValue({
      workflowId: 3,
      engineType: 'DIFY',
      appId: 'app-3',
      embedUrl: '/dify/app/app-3/workflow',
      ready: true
    })
    mocks.fetchDifyConfig.mockResolvedValue({
      ...baseConfig,
      enabled: true,
      ready: true,
      embedUrl: '/dify/app/global/workflow'
    })
    const wrapper = mount(DifyPage)
    await flushPromises()

    expect(wrapper.find('iframe').attributes('src')).toBe('/dify/app/app-3/workflow')
    expect(wrapper.find('.wf-name').text()).toBe('流程3')
    expect(wrapper.find('.wf-head .tag').text()).toContain('草稿')
  })

  it('头部支持启用/停用流程', async () => {
    mocks.query = { workflowId: '3' }
    mocks.fetchWorkflowDifyBinding.mockResolvedValue({
      workflowId: 3,
      engineType: 'DIFY',
      appId: 'app-3',
      embedUrl: '/dify/app/app-3/workflow',
      ready: true
    })
    mocks.fetchWorkflow.mockResolvedValue({ id: 3, name: '审核流程', status: 'ENABLED', version: 'V1.0' })
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig, enabled: true, ready: true })

    const wrapper = mount(DifyPage)
    await flushPromises()

    const disableBtn = wrapper.findAll('button').find((btn) => btn.text().includes('停用'))!
    await disableBtn.trigger('click')
    await flushPromises()

    expect(mocks.confirm).toHaveBeenCalled()
    expect(mocks.disableWorkflow).toHaveBeenCalledWith(3)
    expect(wrapper.find('.wf-head .tag').text()).toContain('已停用')
  })

  it('模型与置信度配置页签加载知识库、模型配置与权重并可保存', async () => {
    mocks.query = { workflowId: '3' }
    mocks.fetchWorkflowDifyBinding.mockResolvedValue({
      workflowId: 3,
      engineType: 'DIFY',
      appId: 'app-3',
      embedUrl: '/dify/app/app-3/workflow',
      ready: true
    })
    mocks.fetchDifyConfig.mockResolvedValue({ ...baseConfig, enabled: true, ready: true })
    mocks.fetchKbLibs.mockResolvedValue([
      {
        id: 11,
        name: '专项债券政策法规库',
        fileCount: 186,
        chunkCount: 8420,
        status: 'ENABLED',
        updateTime: '2026-11-12T08:01:00'
      }
    ])
    mocks.fetchAiServices.mockResolvedValue([
      { code: 'parse', name: '文档解析', baseUrl: 'http://parse', model: 'ocr', usable: true },
      { code: 'small-model', classifyModel: 'small-cls' },
      { code: 'similarity', model: 'vec-model' }
    ])
    mocks.fetchParams.mockResolvedValue([
      { id: 101, paramKey: 'ai.confidence.weight_model', paramName: '模型自评权重', paramValue: '0.20' },
      { id: 102, paramKey: 'ai.confidence.weight_consistency', paramName: '原文一致性权重', paramValue: '0.60' },
      { id: 103, paramKey: 'ai.confidence.weight_format', paramName: '格式与规则校验权重', paramValue: '0.20' },
      { id: 104, paramKey: 'ai.confidence.threshold_pass', paramName: '通过阈值', paramValue: '0.85' }
    ])

    const wrapper = mount(DifyPage)
    await flushPromises()

    const configTab = wrapper.findAll('.wf-tab').find((tab) => tab.text().includes('模型与置信度'))!
    await configTab.trigger('click')
    await flushPromises()

    expect(mocks.fetchKbLibs).toHaveBeenCalledTimes(1)
    expect(mocks.fetchAiServices).toHaveBeenCalledTimes(1)
    expect(mocks.fetchParams).toHaveBeenCalledTimes(1)

    const text = wrapper.text()
    expect(text).toContain('知识库列表')
    expect(text).toContain('专项债券政策法规库')
    expect(text).toContain('8,420')
    expect(text).toContain('模型与检索配置')
    const modelInputs = wrapper.findAll('.wf-cfg-grid input').map((input) => (input.element as HTMLInputElement).value)
    expect(modelInputs).toEqual(expect.arrayContaining(['vec-model', 'small-cls']))
    expect(text).toContain('置信度策略')
    expect(text).toContain('权重合计 1.00')
    expect(text).toContain('ai.confidence.threshold_pass')
    expect(text).toContain('审核结果输出规范')

    const weightInputs = wrapper.findAll('.cw-in input')
    expect(weightInputs.map((input) => (input.element as HTMLInputElement).value)).toEqual([
      '0.20',
      '0.60',
      '0.20'
    ])

    await wrapper.findAll('button').find((btn) => btn.text().includes('保存策略'))!.trigger('click')
    await flushPromises()

    expect(mocks.updateParam).toHaveBeenCalledTimes(3)
    expect(mocks.updateParam).toHaveBeenNthCalledWith(1, 101, '0.20')
    expect(mocks.updateParam).toHaveBeenNthCalledWith(2, 102, '0.60')
    expect(mocks.updateParam).toHaveBeenNthCalledWith(3, 103, '0.20')
  })
})
