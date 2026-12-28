import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchWorkflowNodes: vi.fn(),
  fetchWorkflowSteps: vi.fn(),
  fetchWorkflowVersions: vi.fn(),
  convertWorkflowSteps: vi.fn(),
  saveWorkflowSteps: vi.fn(),
  switchWorkflowMode: vi.fn(),
  rollbackWorkflow: vi.fn(),
  fetchRunNodeLogs: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/workflow', () => ({
  fetchWorkflowNodes: mocks.fetchWorkflowNodes,
  fetchWorkflowSteps: mocks.fetchWorkflowSteps,
  fetchWorkflowVersions: mocks.fetchWorkflowVersions,
  convertWorkflowSteps: mocks.convertWorkflowSteps,
  saveWorkflowSteps: mocks.saveWorkflowSteps,
  switchWorkflowMode: mocks.switchWorkflowMode,
  rollbackWorkflow: mocks.rollbackWorkflow,
  fetchRunNodeLogs: mocks.fetchRunNodeLogs
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import WorkflowStepEditor from '@/views/workflow/WorkflowStepEditor.vue'

const catalog = [
  {
    code: 'input',
    name: '数据接入',
    description: '归一化流程入参',
    defaultPolicy: 'FAIL_FAST',
    consumes: [],
    produces: ['files'],
    policies: ['FAIL_FAST', 'SKIP', 'RETRY'],
    conditionExamples: []
  },
  {
    code: 'fmt',
    name: '多格式兼容',
    description: '归类材料类型',
    defaultPolicy: 'SKIP',
    consumes: [],
    produces: ['files'],
    policies: ['FAIL_FAST', 'SKIP', 'RETRY'],
    conditionExamples: []
  },
  {
    code: 'ragq',
    name: 'RAG 检索增强',
    description: '检索知识库片段',
    defaultPolicy: 'SKIP',
    consumes: [],
    produces: ['context'],
    policies: ['FAIL_FAST', 'SKIP', 'RETRY'],
    conditionExamples: []
  },
  {
    code: 'output',
    name: '结果输出',
    description: '组装结构化结论',
    defaultPolicy: 'FAIL_FAST',
    consumes: [],
    produces: ['conclusion'],
    policies: ['FAIL_FAST', 'SKIP', 'RETRY'],
    conditionExamples: []
  }
]

const steps = [
  { nodeCode: 'input', nodeName: '数据接入', stepOrder: 10, enabledWhen: null, policy: null, config: {} },
  { nodeCode: 'fmt', nodeName: '格式归一', stepOrder: 20, enabledWhen: null, policy: null, config: {} },
  {
    nodeCode: 'ragq',
    nodeName: 'RAG 检索',
    stepOrder: 30,
    enabledWhen: null,
    policy: 'SKIP',
    config: { knowledgeBase: 'E2E-不存在的知识库' }
  },
  { nodeCode: 'output', nodeName: '结果输出', stepOrder: 40, enabledWhen: null, policy: null, config: {} }
]

const versions = [
  { id: 3, versionNo: 3, operator: '张伟', remark: '回滚至 v1', createTime: '2026-12-17 15:44:30', current: true },
  { id: 2, versionNo: 2, operator: '张伟', remark: '发布编排', createTime: '2026-12-17 15:44:20', current: false },
  { id: 1, versionNo: 1, operator: '张伟', remark: '发布编排', createTime: '2026-12-17 15:44:10', current: false }
]

describe('步骤编排编辑器', () => {
  beforeEach(() => {
    mocks.fetchWorkflowNodes.mockResolvedValue(catalog)
    mocks.fetchWorkflowSteps.mockResolvedValue({
      workflowId: 21,
      pipelineMode: 'STEP',
      steps,
      validation: { valid: true, errors: [], warnings: [] },
      conversionWarnings: []
    })
    mocks.fetchWorkflowVersions.mockResolvedValue(versions)
  })

  it('展示有序步骤、失败策略与发布版本', async () => {
    const wrapper = mount(WorkflowStepEditor, { props: { workflowId: 21, readonly: true } })
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('有序步骤编排')
    expect(text).toContain('步骤模式（执行依据为步骤）')
    expect(text).toContain('发布版本')
    const rows = wrapper.findAll('.step-card')
    expect(rows).toHaveLength(4)
    expect(rows[2].text()).toContain('ragq')
    expect(rows[2].text()).toContain('失败跳过')
    expect(rows[2].find('.meta-chip.condition').text()).toContain('始终执行')
    expect(wrapper.text()).toContain('v3')
    expect(wrapper.text()).toContain('回滚至 v1')
    expect(wrapper.text()).toContain('流程已启用，步骤编排为只读')
  })

  it('非只读时可从图形生成步骤草案并保存', async () => {
    mocks.convertWorkflowSteps.mockResolvedValue({
      workflowId: 22,
      pipelineMode: 'DAG',
      steps: [steps[0], steps[3]],
      validation: { valid: true, errors: [], warnings: [] },
      conversionWarnings: ['已忽略控制节点「并行分支」（fork）：步骤编排为顺序执行，不含分支与子流程']
    })
    mocks.saveWorkflowSteps.mockResolvedValue({
      workflowId: 22,
      pipelineMode: 'STEP',
      steps,
      validation: { valid: true, errors: [], warnings: [] },
      conversionWarnings: []
    })

    const wrapper = mount(WorkflowStepEditor, { props: { workflowId: 22, readonly: false } })
    await flushPromises()

    const buttons = wrapper.findAll('button')
    const convert = buttons.find((button) => button.text().includes('从图形生成'))
    await convert?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('已忽略控制节点')
    expect(wrapper.findAll('.step-card')).toHaveLength(2)

    const save = buttons.find((button) => button.text().includes('保存步骤'))
    await save?.trigger('click')
    await flushPromises()
    expect(mocks.saveWorkflowSteps).toHaveBeenCalledWith(
      22,
      expect.arrayContaining([expect.objectContaining({ nodeCode: 'input' })])
    )
    expect(wrapper.emitted('changed')).toBeTruthy()
  })

  it('点击步骤卡片打开 Dify 风格配置抽屉，可修改策略并校验 JSON', async () => {
    const wrapper = mount(WorkflowStepEditor, { props: { workflowId: 21, readonly: false } })
    await flushPromises()

    await wrapper.findAll('.step-card')[2].trigger('click')
    await flushPromises()

    const drawer = wrapper.find('.step-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('基础信息')
    expect(drawer.text()).toContain('启用条件')
    expect(drawer.text()).toContain('失败策略')
    expect(drawer.text()).toContain('高级 JSON 参数')
    expect((drawer.find('.json-editor').element as HTMLTextAreaElement).value).toContain('knowledgeBase')

    // 切换失败策略为 RETRY
    const retryOption = drawer.findAll('.policy-option').find((item) => item.text().includes('重试后跳过'))
    await retryOption?.find('input').setValue(true)
    await flushPromises()
    expect(wrapper.findAll('.step-card')[2].text()).toContain('重试后跳过')

    // 非法 JSON 不允许应用关闭
    await drawer.find('.json-editor').setValue('{"topK":}')
    await drawer.find('.drawer-ft .btn.primary').trigger('click')
    await flushPromises()
    expect(wrapper.find('.json-error').text()).toContain('JSON 解析失败')
    expect(wrapper.find('.step-drawer').exists()).toBe(true)

    // 合法 JSON 应用后同步到卡片摘要
    await drawer.find('.json-editor').setValue(JSON.stringify({ topK: 5 }))
    await drawer.find('.drawer-ft .btn.primary').trigger('click')
    await flushPromises()
    expect(wrapper.find('.step-drawer').exists()).toBe(false)
    expect(wrapper.findAll('.step-card')[2].text()).toContain('召回 Top 5')
  })

  it('HTTP 节点在步骤抽屉中渲染 Dify 风格常用参数并同步 JSON', async () => {
    const httpSpec = {
      code: 'http',
      name: 'HTTP 请求',
      description: '调用 HTTP 接口',
      defaultPolicy: 'FAIL_FAST',
      consumes: [],
      produces: ['httpStatus', 'httpBody'],
      policies: ['FAIL_FAST', 'SKIP', 'RETRY'],
      conditionExamples: []
    }
    mocks.fetchWorkflowNodes.mockResolvedValueOnce([...catalog, httpSpec])
    mocks.fetchWorkflowSteps.mockResolvedValueOnce({
      workflowId: 23,
      pipelineMode: 'STEP',
      steps: [{
        nodeCode: 'http',
        nodeName: '接口调用',
        stepOrder: 10,
        enabledWhen: null,
        policy: null,
        config: { method: 'POST', url: 'https://api.example.com/v1/run' }
      }],
      validation: { valid: true, errors: [], warnings: [] },
      conversionWarnings: []
    })

    const wrapper = mount(WorkflowStepEditor, { props: { workflowId: 23, readonly: false } })
    await flushPromises()
    await wrapper.find('.step-card').trigger('click')
    await flushPromises()

    const drawer = wrapper.find('.step-drawer')
    expect(drawer.text()).toContain('请求方法')
    expect(drawer.text()).toContain('请求头 JSON')
    const methodSelect = drawer.findAll('select').find((node) => node.text().includes('POST'))
    expect(methodSelect?.element.value).toBe('POST')

    const urlInput = drawer.find<HTMLInputElement>('input[placeholder*="api.example"]')
    await urlInput.setValue('https://api.example.com/v2/run')
    await urlInput.trigger('change')
    await flushPromises()

    expect((drawer.find('.json-editor').element as HTMLTextAreaElement).value)
      .toContain('https://api.example.com/v2/run')
    expect(wrapper.find('.step-card').text()).toContain('POST https://api.example.c')
  })

  it('通过节点选择器添加未使用步骤并随保存提交', async () => {
    mocks.saveWorkflowSteps.mockResolvedValue({
      workflowId: 21,
      pipelineMode: 'STEP',
      steps,
      validation: { valid: true, errors: [], warnings: [] },
      conversionWarnings: []
    })
    const wrapper = mount(WorkflowStepEditor, { props: { workflowId: 21, readonly: false } })
    await flushPromises()

    // 四个目录节点均已使用时，添加入口禁用
    expect(wrapper.find('.add-step-card').attributes('disabled')).toBeDefined()

    // 移除末尾步骤后可从选择器添加回末尾
    await wrapper.findAll('.step-ops .text-btn.danger')[3].trigger('click')
    await wrapper.find('.panel-hd .btn.primary').trigger('click')
    await flushPromises()

    const picker = wrapper.find('.node-picker')
    expect(picker.exists()).toBe(true)
    await picker.findAll('.picker-item').find((item) => item.text().includes('结果输出'))!.trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.step-card')).toHaveLength(4)

    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('保存步骤'))
    await saveButton?.trigger('click')
    await flushPromises()
    const calls = mocks.saveWorkflowSteps.mock.calls
    const payload = calls[calls.length - 1]?.[1] as Array<{ nodeCode: string }>
    expect(payload.map((item) => item.nodeCode)).toEqual(['input', 'fmt', 'ragq', 'output'])
  })
})
