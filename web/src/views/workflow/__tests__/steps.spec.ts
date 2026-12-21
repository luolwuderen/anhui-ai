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
    const rows = wrapper.findAll('.se-table')[0]?.findAll('tbody tr') || []
    expect(rows).toHaveLength(4)
    expect(rows[2].text()).toContain('ragq')
    expect(rows[2].text()).toContain('失败跳过')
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
    expect(wrapper.findAll('.se-table')[0]?.findAll('tbody tr')).toHaveLength(2)

    const save = buttons.find((button) => button.text().includes('保存步骤'))
    await save?.trigger('click')
    await flushPromises()
    expect(mocks.saveWorkflowSteps).toHaveBeenCalledWith(
      22,
      expect.arrayContaining([expect.objectContaining({ nodeCode: 'input' })])
    )
    expect(wrapper.emitted('changed')).toBeTruthy()
  })
})
