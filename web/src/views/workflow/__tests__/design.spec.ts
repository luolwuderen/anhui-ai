import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchWorkflows: vi.fn(),
  fetchWorkflow: vi.fn(),
  fetchWorkflowRuns: vi.fn(),
  validateWorkflow: vi.fn(),
  saveWorkflow: vi.fn(),
  createWorkflow: vi.fn(),
  publishWorkflow: vi.fn(),
  disableWorkflow: vi.fn(),
  runWorkflow: vi.fn(),
  submitWorkflowRun: vi.fn(),
  fetchWorkflowRun: vi.fn(),
  cancelWorkflowRun: vi.fn(),
  debugWorkflowNode: vi.fn(),
  debugWorkflowRun: vi.fn(),
  resumeWorkflowDebug: vi.fn(),
  bindWorkflowDifyApp: vi.fn(),
  fetchDicts: vi.fn(),
  fetchParams: vi.fn(),
  updateParam: vi.fn(),
  fetchKbLibs: vi.fn(),
  searchKb: vi.fn(),
  fetchAiServices: vi.fn(),
  toast: vi.fn(),
  routerPush: vi.fn(),
  routeQuery: {} as Record<string, string>
}))

vi.mock('@/api/workflow', () => ({
  fetchWorkflows: mocks.fetchWorkflows,
  fetchWorkflow: mocks.fetchWorkflow,
  fetchWorkflowRuns: mocks.fetchWorkflowRuns,
  validateWorkflow: mocks.validateWorkflow,
  saveWorkflow: mocks.saveWorkflow,
  createWorkflow: mocks.createWorkflow,
  publishWorkflow: mocks.publishWorkflow,
  disableWorkflow: mocks.disableWorkflow,
  runWorkflow: mocks.runWorkflow,
  submitWorkflowRun: mocks.submitWorkflowRun,
  fetchWorkflowRun: mocks.fetchWorkflowRun,
  cancelWorkflowRun: mocks.cancelWorkflowRun,
  debugWorkflowNode: mocks.debugWorkflowNode,
  debugWorkflowRun: mocks.debugWorkflowRun,
  resumeWorkflowDebug: mocks.resumeWorkflowDebug,
  bindWorkflowDifyApp: mocks.bindWorkflowDifyApp
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.routerPush }),
  useRoute: () => ({ query: mocks.routeQuery })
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

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import Design from '@/views/workflow/design.vue'
import WorkflowCanvas from '@/views/workflow/WorkflowCanvas.vue'

const dictMap = {
  workflow_status: [
    { code: 'DRAFT', name: '草稿', remark: 'amber' },
    { code: 'ENABLED', name: '已启用', remark: 'green' },
    { code: 'DISABLED', name: '已停用', remark: 'gray' }
  ],
  workflow_fail_strategy: [
    { code: 'ABORT', name: '终止并标记依据不足' },
    { code: 'RETRY', name: '重试后终止' },
    { code: 'SKIP', name: '跳过继续' }
  ],
  workflow_run_status: [
    { code: 'SUCCESS', name: '成功', remark: 'green' },
    { code: 'PARTIAL', name: '部分成功', remark: 'amber' },
    { code: 'FAILED', name: '失败', remark: 'red' }
  ],
  workflow_trigger_type: [{ code: 'MANUAL', name: '手动试运行' }],
  workflow_node_type: [
    { code: 'input', name: '数据接入', remark: '#1B7FB8' },
    { code: 'rule', name: '规则判断', remark: '#A32D2D' },
    { code: 'output', name: '结果输出', remark: '#334155' }
  ],
  workflow_cond_mode: [{ code: 'EXCLUSIVE', name: '单路路由（命中首个分支）' }],
  workflow_node_status: [
    { code: 'SUCCESS', name: '成功' },
    { code: 'FAILED', name: '失败' },
    { code: 'SKIPPED', name: '已跳过' }
  ]
}

const items = [
  {
    id: 1,
    name: '标准审核流程',
    description: '数据接入 → 解析入库 → 三路研判 → 聚合输出',
    status: 'ENABLED',
    version: 'V3.2',
    nodeCount: 11,
    edgeCount: 12,
    engineType: 'DIFY',
    difyAppId: 'app-1',
    updatedBy: '系统管理员',
    updateTime: '2026-12-12T16:52:00'
  },
  {
    id: 2,
    name: '复核抽查并行流程',
    description: '并行分支同时调度 AI 抽查与规则复核',
    status: 'DRAFT',
    version: 'V0.9',
    engineType: 'LOCAL',
    nodeCount: 2,
    edgeCount: 1,
    updatedBy: '系统管理员',
    updateTime: '2026-12-12T15:20:00'
  }
]

const definition = {
  name: '复核抽查并行流程',
  description: '',
  failStrategy: 'RETRY',
  nodes: [
    { id: 'n1', type: 'input', name: '数据接入', config: {}, x: 16, y: 110 },
    { id: 'n2', type: 'output', name: '结果输出', config: {}, x: 260, y: 110 }
  ],
  edges: [{ from: 'n1', to: 'n2', condition: '', label: '' }]
}

const detail = { ...items[1], failStrategy: 'RETRY', definition }

const validation = {
  valid: true,
  nodeCount: 2,
  edgeCount: 1,
  topologicalOrder: ['n1', 'n2'],
  issues: []
}

const pausedRun = {
  id: 31,
  runNo: 'RUN-DBG-001',
  workflowId: 2,
  workflowName: '复核抽查并行流程',
  workflowVersion: 'V0.9',
  status: 'PAUSED',
  triggerType: 'DEBUG',
  operator: '系统管理员',
  nodeCount: 2,
  durationMs: 12,
  input: {},
  output: {},
  trace: [
    {
      nodeId: 'n1',
      nodeType: 'input',
      nodeName: '数据接入',
      status: 'SUCCESS',
      attempts: 1,
      startEpochMs: 0,
      durationMs: 8,
      input: {},
      output: { nodeId: 'n1' }
    }
  ],
  paused: true,
  pendingNodeId: 'n2',
  startTime: '2026-12-13T17:00:00',
  createTime: '2026-12-13T17:00:00'
}

const finishedRun = {
  ...pausedRun,
  status: 'SUCCESS',
  paused: false,
  pendingNodeId: undefined,
  trace: [
    ...pausedRun.trace,
    {
      nodeId: 'n2',
      nodeType: 'output',
      nodeName: '结果输出',
      status: 'SUCCESS',
      attempts: 1,
      startEpochMs: 0,
      durationMs: 5,
      input: { nodeId: 'n1' },
      output: { nodeId: 'n2' }
    }
  ],
  output: { nodeId: 'n2' }
}

const nodeDebugResult = {
  trace: {
    nodeId: 'n1',
    nodeType: 'input',
    nodeName: '数据接入',
    status: 'SUCCESS',
    attempts: 1,
    startEpochMs: 0,
    durationMs: 6,
    input: {},
    output: { nodeId: 'n1' }
  },
  output: { nodeId: 'n1' },
  routedEdges: ['n1->n2']
}

const traceRunDetail = {
  ...finishedRun,
  status: 'PARTIAL',
  trace: [
    {
      ...finishedRun.trace[0],
      logs: [
        { epochMs: 1000, level: 'INFO', message: '开始执行，输入字段 1 个，失败策略 ABORT' },
        { epochMs: 1008, level: 'INFO', message: '执行成功，耗时 8 ms' }
      ]
    },
    {
      ...finishedRun.trace[1],
      status: 'FAILED',
      durationMs: 3,
      output: {},
      error: '规则表达式执行失败',
      logs: [
        { epochMs: 1010, level: 'ERROR', message: '第 1 次执行失败：规则表达式执行失败' }
      ]
    }
  ]
}

function mountDesign() {
  return mount(Design, {
    global: { directives: { perm: { mounted() {} } } }
  })
}

async function mountLocalWorkflowDetail() {
  mocks.routeQuery.workflowId = '2'
  const wrapper = mountDesign()
  await flushPromises()
  return wrapper
}

describe('工作流编排页面', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.routeQuery = {}
    mocks.fetchDicts.mockResolvedValue(dictMap)
    mocks.fetchWorkflows.mockResolvedValue(items)
    mocks.fetchWorkflow.mockResolvedValue(detail)
    mocks.fetchWorkflowRuns.mockResolvedValue([])
    mocks.validateWorkflow.mockResolvedValue(validation)
    mocks.saveWorkflow.mockResolvedValue({ ...detail, version: 'V1.0' })
    mocks.debugWorkflowRun.mockResolvedValue(pausedRun)
    mocks.resumeWorkflowDebug.mockResolvedValue(finishedRun)
    mocks.debugWorkflowNode.mockResolvedValue(nodeDebugResult)
    mocks.bindWorkflowDifyApp.mockResolvedValue({
      workflowId: 3,
      engineType: 'DIFY',
      appId: 'app-3',
      embedUrl: '/dify/app/app-3/workflow',
      ready: true
    })
    mocks.fetchKbLibs.mockResolvedValue([])
    mocks.fetchAiServices.mockResolvedValue([])
    mocks.fetchParams.mockResolvedValue([])
    mocks.updateParam.mockResolvedValue({})
  })

  it('列表只展示 Dify 流程并屏蔽本地创建、本地行和绑定入口', async () => {
    const wrapper = mountDesign()
    await flushPromises()

    expect(wrapper.find('.wf-stat .sv').text()).toContain('1')
    expect(wrapper.text()).toContain('流程总数')
    expect(wrapper.text()).toContain('标准审核流程')
    expect(wrapper.text()).not.toContain('复核抽查并行流程')
    expect(wrapper.text()).not.toContain('新建本地流程')
    expect(wrapper.text()).not.toContain('绑定 Dify')
    expect(wrapper.text()).not.toContain('Dify 中心')
    expect(wrapper.text()).not.toContain('Dify 引擎')
    expect(wrapper.findAll('a').some((a) => a.text() === '查看')).toBe(true)
    expect(wrapper.text()).toContain('已启用')
    expect(wrapper.text()).toContain('最近运行')
    expect(wrapper.text()).toContain('更新时间')
  })

  it('DIFY 流程点击名称或查看进入流程详情画布', async () => {
    mocks.fetchWorkflows.mockResolvedValueOnce([
      { ...items[0], engineType: 'DIFY', difyAppId: 'app-1' }
    ])
    const wrapper = mountDesign()
    await flushPromises()

    expect(wrapper.find('.engine-tag.dify').exists()).toBe(false)
    await wrapper.find('.wf-name').trigger('click')
    expect(mocks.routerPush).toHaveBeenCalledWith({
      path: '/workflow/dify',
      query: { workflowId: '1' }
    })
  })

  it('新建流程仅提供 Dify 创建并自动绑定独立应用', async () => {
    mocks.createWorkflow.mockResolvedValue({ id: 3, name: '新 Dify 流程' })
    const wrapper = mountDesign()
    await flushPromises()

    await wrapper.findAll('button').find((node) => node.text().includes('新建流程'))!.trigger('click')
    const nameInput = wrapper.find('.wf-modal input')
    await nameInput.setValue('新 Dify 流程')
    await wrapper.findAll('button').find((node) => node.text().includes('创建并进入编排'))!.trigger('click')
    await flushPromises()

    expect(mocks.createWorkflow).toHaveBeenCalledWith(expect.objectContaining({
      name: '新 Dify 流程',
      changeNote: '新建流程初始化记录'
    }))
    expect(mocks.bindWorkflowDifyApp).toHaveBeenCalledWith(3)
    expect(mocks.routerPush).toHaveBeenCalledWith({
      path: '/workflow/dify',
      query: { workflowId: '3' }
    })
  })

  it('通过保留的 workflowId 直达参数进入存量本地画布并加载运行记录', async () => {
    const wrapper = await mountLocalWorkflowDetail()

    expect(mocks.fetchWorkflow).toHaveBeenCalledWith(2)
    expect(mocks.fetchWorkflowRuns).toHaveBeenCalledWith(2)
    expect(wrapper.text()).toContain('流程编排')
    expect(wrapper.text()).toContain('执行追踪与审计')
    expect(wrapper.findAll('.wf-node')).toHaveLength(2)
    expect(wrapper.text()).toContain('数据接入')
  })

  it('模型与置信度配置页签首次打开时懒加载共享配置组件', async () => {
    const wrapper = await mountLocalWorkflowDetail()

    expect(mocks.fetchKbLibs).not.toHaveBeenCalled()
    expect(mocks.fetchParams).not.toHaveBeenCalled()

    await wrapper.findAll('.wf-tab').find((tab) => tab.text().includes('模型与置信度'))!.trigger('click')
    await flushPromises()

    expect(mocks.fetchKbLibs).toHaveBeenCalledTimes(1)
    expect(mocks.fetchAiServices).toHaveBeenCalledTimes(1)
    expect(mocks.fetchParams).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.wf-cfg').exists()).toBe(true)
    expect(wrapper.text()).toContain('置信度策略')
    expect(wrapper.text()).toContain('审核结果输出规范')
  })

  it('保存草稿前执行本地与后端 DSL 校验', async () => {
    const wrapper = await mountLocalWorkflowDetail()

    const saveButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('保存草稿'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.validateWorkflow).toHaveBeenCalledTimes(1)
    expect(mocks.validateWorkflow.mock.calls[0][0]).toMatchObject({
      id: 2,
      name: '复核抽查并行流程',
      failStrategy: 'RETRY'
    })
    expect(mocks.saveWorkflow).toHaveBeenCalledWith(2, expect.objectContaining({ id: 2 }))
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('草稿已保存'))
  })

  it('本地校验不通过时阻断保存并展示问题', async () => {
    const wrapper = await mountLocalWorkflowDetail()

    const canvas = wrapper.findComponent(WorkflowCanvas)
    canvas.vm.$emit('update:modelValue', {
      ...definition,
      edges: []
    })
    await flushPromises()

    const saveButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('保存草稿'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.validateWorkflow).not.toHaveBeenCalled()
    expect(mocks.saveWorkflow).not.toHaveBeenCalled()
    expect(wrapper.find('.wf-modal').text()).toContain('DSL 校验问题')
    expect(wrapper.text()).toContain('流程需且仅需一个出口节点')
  })

  it('调试面板支持断点暂停、继续执行与单节点调试', async () => {
    const wrapper = await mountLocalWorkflowDetail()

    await wrapper.findAll('.wf-node')[0].trigger('click')
    const debugButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('⛯'))
    await debugButton!.trigger('click')

    const startButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('开始调试'))
    await startButton!.trigger('click')
    await flushPromises()

    expect(mocks.debugWorkflowRun).toHaveBeenCalledWith(
      2,
      expect.objectContaining({ breakpoints: [] })
    )
    expect(wrapper.find('.dbg-paused').text()).toContain('已暂停在「结果输出」之前')
    expect(wrapper.text()).toContain('继续执行')

    const resumeButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('继续执行'))
    await resumeButton!.trigger('click')
    await flushPromises()

    expect(mocks.resumeWorkflowDebug).toHaveBeenCalledWith(2, 31)
    expect(wrapper.find('.dbg-paused').exists()).toBe(false)
    expect(wrapper.text()).toContain('运行追踪（2 个节点）')

    const nodeButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('执行当前节点'))
    await nodeButton!.trigger('click')
    await flushPromises()

    expect(mocks.debugWorkflowNode).toHaveBeenCalledWith(
      2,
      expect.objectContaining({ nodeId: 'n1' })
    )
    expect(wrapper.text()).toContain('命中出线：n1->n2')
  })

  it('试运行异步提交，支持轮询完成与取消执行', async () => {
    const runningRun = { ...finishedRun, id: 41, status: 'RUNNING', durationMs: 0, trace: [] }
    mocks.submitWorkflowRun.mockResolvedValue(runningRun)
    mocks.fetchWorkflowRun
      .mockResolvedValueOnce(runningRun)
      .mockResolvedValue({ ...finishedRun, id: 41, status: 'CANCELLED', trace: [] })
    mocks.cancelWorkflowRun.mockResolvedValue({ ...finishedRun, id: 41, status: 'CANCELLED', trace: [] })

    const wrapper = await mountLocalWorkflowDetail()

    const runButton = wrapper.findAll('button').find((button) => button.text().includes('▶ 试运行'))
    await runButton!.trigger('click')
    const startButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('开始试运行'))
    await startButton!.trigger('click')
    await flushPromises()

    expect(mocks.submitWorkflowRun).toHaveBeenCalledWith(2, {})
    expect(wrapper.text()).toContain('已提交后台执行')

    const cancelButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('取消执行'))
    await cancelButton!.trigger('click')
    await flushPromises()
    expect(mocks.cancelWorkflowRun).toHaveBeenCalledWith(41)

    await vi.waitFor(() => expect(mocks.fetchWorkflowRun).toHaveBeenCalledTimes(2), { timeout: 5000 })
    await flushPromises()

    expect(wrapper.find('.wf-trace').text()).toContain('RUN-DBG-001')
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('试运行结束'), 'warn')
  })

  it('节点级追踪展示状态流、输入输出与执行日志', async () => {
    mocks.fetchWorkflowRuns.mockResolvedValue([traceRunDetail])
    const wrapper = await mountLocalWorkflowDetail()

    const traceTab = wrapper
      .findAll('.wf-tab')
      .find((tab) => tab.text().includes('执行追踪'))
    await traceTab!.trigger('click')
    await flushPromises()

    const traceLink = wrapper.findAll('a').find((link) => link.text() === '节点追踪')
    await traceLink!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('状态流')
    expect(wrapper.findAll('.wf-flow-step')).toHaveLength(2)
    expect(wrapper.find('.wf-trace-stats').text()).toContain('失败')

    expect(wrapper.text()).toContain('规则表达式执行失败')
    expect(wrapper.text()).toContain('开始偏移')

    const logTab = wrapper
      .findAll('.wf-trace-tab')
      .find((tab) => tab.text().includes('日志'))
    await logTab!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('第 1 次执行失败：规则表达式执行失败')

    const outputTab = wrapper
      .findAll('.wf-trace-tab')
      .find((tab) => tab.text().includes('输出'))
    await outputTab!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.wf-json').text()).toContain('{}')
  })
})
