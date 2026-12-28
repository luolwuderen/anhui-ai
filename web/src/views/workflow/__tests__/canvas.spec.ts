import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'

vi.mock('@/utils/feedback', () => ({ toast: vi.fn() }))

import WorkflowCanvas from '@/views/workflow/WorkflowCanvas.vue'
import {
  autoLayout,
  buildDefinition,
  localCheck,
  minimalDefinition,
  normalizeDefinition
} from '@/views/workflow/workflowCanvas'
import type { WorkflowDefinition } from '@/api/workflow'

const dicts = {
  workflow_node_type: [
    { code: 'input', name: '数据接入', remark: '#1B7FB8' },
    { code: 'fmt', name: '多格式兼容', remark: '#7C3AED' },
    { code: 'rule', name: '规则判断', remark: '#A32D2D' },
    { code: 'cond', name: '条件分支', remark: '#B7791F' },
    { code: 'http', name: 'HTTP 请求', remark: '#2563EB' },
    { code: 'template', name: '模板转换', remark: '#0284C7' },
    { code: 'aggregator', name: '变量聚合器', remark: '#7C3AED' },
    { code: 'assigner', name: '变量赋值', remark: '#B45309' },
    { code: 'listop', name: '列表操作', remark: '#0F766E' },
    { code: 'output', name: '结果输出', remark: '#334155' }
  ],
  workflow_cond_mode: [
    { code: 'EXCLUSIVE', name: '单路路由（命中首个分支）' },
    { code: 'MULTI', name: '多路分发（命中分支并行执行）' }
  ],
  workflow_fail_strategy: [
    { code: 'ABORT', name: '终止并标记依据不足' },
    { code: 'SKIP', name: '跳过继续' }
  ],
  workflow_node_status: [
    { code: 'SUCCESS', name: '成功' },
    { code: 'FAILED', name: '失败' },
    { code: 'SKIPPED', name: '已跳过' }
  ]
}

function mountCanvas(
  definition: WorkflowDefinition = normalizeDefinition(),
  extraProps: Record<string, unknown> = {}
) {
  return mount(WorkflowCanvas, {
    props: { modelValue: definition, dicts, ...extraProps },
    global: { directives: { perm: { mounted() {} } } }
  })
}

describe('工作流画布逻辑', () => {
  it('自动排版按执行层级分列并对齐起始坐标', () => {
    const nodes = [
      { id: 'a', type: 'input', name: '数据接入', x: 0, y: 300 },
      { id: 'b', type: 'fmt', name: '多格式兼容', x: 0, y: 0 },
      { id: 'c', type: 'output', name: '结果输出', x: 0, y: 150 }
    ]
    const edges = [
      { from: 'a', to: 'b' },
      { from: 'b', to: 'c' }
    ]
    const result = autoLayout(nodes, edges)
    const [a, b, c] = ['a', 'b', 'c'].map((id) => result.find((node) => node.id === id)!)
    expect(a.x).toBe(16)
    expect(b.x).toBeGreaterThan(a.x!)
    expect(c.x).toBeGreaterThan(b.x!)
    expect([a.y, b.y, c.y]).toEqual([110, 110, 110])
  })

  it('DSL 序列化剔除空映射与空白条件', () => {
    const definition = buildDefinition({
      name: '测试流程',
      nodes: [
        { id: 'a', type: 'input', name: '数据接入', x: 12.6, y: 20.2 },
        { id: 'b', type: 'output', name: '结果输出' }
      ],
      edges: [{ from: 'a', to: 'b', condition: '   ', label: '', mapping: {} }]
    })
    expect(definition.nodes[0].x).toBe(13)
    expect(definition.edges[0].condition).toBe('')
    expect('mapping' in definition.edges[0]).toBe(false)
    expect(definition.failStrategy).toBe('ABORT')
  })

  it('条件分支缺少条件表达式时给出本地校验提示', () => {
    const definition = normalizeDefinition({
      nodes: [
        { id: 'n1', type: 'input', name: '数据接入' },
        { id: 'c1', type: 'cond', name: '指标齐备性判断', config: { mode: 'exclusive' } },
        { id: 'r1', type: 'rule', name: '规则判断' },
        { id: 'o1', type: 'output', name: '结果输出' }
      ],
      edges: [
        { from: 'n1', to: 'c1' },
        { from: 'c1', to: 'r1', condition: 'indicatorComplete == true' },
        { from: 'c1', to: 'o1', condition: '' },
        { from: 'r1', to: 'o1' }
      ]
    })
    expect(localCheck(definition)).toEqual([])

    definition.edges[1].condition = ''
    const issues = localCheck(definition)
    expect(issues.map((issue) => issue.code)).toContain('LOCAL_COND_NO_CONDITION')
    expect(issues.map((issue) => issue.message).join('；')).toContain('至少需要 1 条带条件表达式')
  })

  it('空白画布初始化链路可通过本地校验', () => {
    expect(localCheck(minimalDefinition('新流程'))).toEqual([])
  })
})

describe('工作流画布交互', () => {
  async function addNodeFromPicker(wrapper: ReturnType<typeof mountCanvas>, index = 0) {
    await wrapper.find('.rail-add').trigger('click')
    await nextTick()
    const items = wrapper.findAll('.pal-item')
    expect(items.length).toBeGreaterThan(index)
    await items[index].trigger('click')
    await nextTick()
  }

  it('从浮动节点面板添加节点，右侧抽屉显示配置并可撤销', async () => {
    const wrapper = mountCanvas()
    await addNodeFromPicker(wrapper, 0)

    expect(wrapper.findAll('.wf-node')).toHaveLength(1)
    expect(wrapper.find('.studio-drawer').text()).toContain('节点名称')

    await wrapper.find('.rail-undo').trigger('click')
    await nextTick()
    expect(wrapper.findAll('.wf-node')).toHaveLength(0)
  })

  it('节点面板支持分类筛选、搜索联动和悬停说明', async () => {
    const wrapper = mountCanvas()
    await wrapper.find('.rail-add').trigger('click')
    await nextTick()

    expect(wrapper.find('.np-tabs').text()).toContain('节点')
    expect(wrapper.findAll('.np-cat').map((node) => node.text())).toContain('智能研判')

    await wrapper.findAll('.np-cat').find((node) => node.text() === '智能研判')!.trigger('click')
    await nextTick()
    expect(wrapper.findAll('.pal-item')).toHaveLength(1)
    expect(wrapper.find('.pal-label').text()).toBe('规则判断')

    await wrapper.find('.np-search input').setValue('output')
    await nextTick()
    expect(wrapper.findAll('.pal-item')).toHaveLength(1)
    expect(wrapper.find('.pal-label').text()).toBe('结果输出')
    expect(wrapper.find('.np-cat.active').text()).toBe('全部')

    await wrapper.find('.pal-item').trigger('mouseenter')
    await nextTick()
    expect(wrapper.find('.np-foot').text()).toContain('结果输出')
  })

  it('通用工具节点提供 HTTP、模板、聚合、赋值和列表配置表单', async () => {
    const wrapper = mountCanvas()
    await wrapper.find('.rail-add').trigger('click')
    await nextTick()
    await wrapper.findAll('.np-cat').find((node) => node.text() === '通用工具')!.trigger('click')
    await nextTick()

    const labels = wrapper.findAll('.pal-label').map((node) => node.text())
    expect(labels).toEqual(['HTTP 请求', '模板转换', '变量聚合器', '变量赋值', '列表操作'])

    await wrapper.findAll('.pal-item')[0].trigger('click')
    await nextTick()
    const drawer = wrapper.find('.studio-drawer')
    expect(drawer.text()).toContain('请求头（JSON 对象）')
    expect(drawer.find<HTMLSelectElement>('.http-method-url select').element.value).toBe('GET')

    const urlInput = drawer.find<HTMLInputElement>('.http-method-url input')
    await urlInput.setValue('https://api.example.com/v1/items')
    await urlInput.trigger('change')
    await nextTick()

    const emitted = wrapper.emitted('update:modelValue') || []
    const latest = emitted[emitted.length - 1][0] as WorkflowDefinition
    const httpNode = latest.nodes.find((node) => node.type === 'http')
    expect(httpNode?.config?.url).toBe('https://api.example.com/v1/items')

    // 赋值节点支持键值行编辑
    await wrapper.find('.dr-delete').trigger('click')
    await nextTick()
    await wrapper.find('.rail-add').trigger('click')
    await nextTick()
    await wrapper.findAll('.np-cat').find((node) => node.text() === '通用工具')!.trigger('click')
    await nextTick()
    await wrapper.findAll('.pal-item')[3].trigger('click')
    await nextTick()
    await wrapper.find('.binding-add').trigger('click')
    await nextTick()
    const targetInput = wrapper.find<HTMLInputElement>('.binding-target')
    await targetInput.setValue('summary')
    await targetInput.trigger('change')
    await nextTick()
    const bindingEmitted = wrapper.emitted('update:modelValue') || []
    const bindingDefinition = bindingEmitted[bindingEmitted.length - 1][0] as WorkflowDefinition
    const assignerNode = bindingDefinition.nodes.find((node) => node.type === 'assigner')
    expect(assignerNode?.config?.bindings?.[0]?.target).toBe('summary')
  })

  it('通过节点“+”面板添加下游节点并自动连线，点击连线打开配置', async () => {
    const wrapper = mountCanvas()
    await addNodeFromPicker(wrapper, 0)

    await wrapper.find('.nc-handle.source').trigger('click')
    await nextTick()
    // 面板中第二个类型为“多格式兼容”
    await wrapper.findAll('.pal-item')[1].trigger('click')
    await nextTick()

    const emitted = wrapper.emitted('update:modelValue') || []
    const latest = emitted[emitted.length - 1][0] as WorkflowDefinition
    expect(wrapper.findAll('.wf-node')).toHaveLength(2)
    expect(latest.edges).toHaveLength(1)
    expect(latest.edges[0].from).toBe(latest.nodes[0].id)
    expect(latest.edges[0].to).toBe(latest.nodes[1].id)

    await wrapper.find('.wf-edge-hit').trigger('click')
    await nextTick()
    expect(wrapper.find('.wf-modal').text()).toContain('字段映射')
    expect(wrapper.find('.wf-modal').text()).toContain('分支条件表达式')
  })

  it('通过连线中间的“+”插入节点，并把一条连线拆成两条', async () => {
    const wrapper = mountCanvas(minimalDefinition('插入流程'))
    await nextTick()
    expect(wrapper.findAll('.wf-node')).toHaveLength(2)

    await wrapper.find('.edge-add').trigger('click')
    await nextTick()
    // 节点面板顺序为 input、fmt、rule、cond、output
    await wrapper.findAll('.pal-item')[1].trigger('click')
    await nextTick()

    const emitted = wrapper.emitted('update:modelValue') || []
    const latest = emitted[emitted.length - 1][0] as WorkflowDefinition
    expect(latest.nodes).toHaveLength(3)
    expect(latest.edges).toHaveLength(2)
  })

  it('断点节点显示标记并可从配置抽屉切换断点', async () => {
    const wrapper = mount(WorkflowCanvas, {
      props: {
        modelValue: minimalDefinition('断点流程'),
        dicts,
        breakpoints: ['n1']
      },
      global: { directives: { perm: { mounted() {} } } }
    })

    expect(wrapper.findAll('.wf-node')[0].find('.bp-dot').exists()).toBe(true)

    await wrapper.findAll('.wf-node')[0].trigger('click')
    expect(wrapper.emitted('select')?.[0]).toEqual(['n1'])

    const button = wrapper.find('.wf-bp-btn')
    expect(button.text()).toContain('取消断点')
    await button.trigger('click')
    expect(wrapper.emitted('toggle-breakpoint')?.[0]).toEqual(['n1'])
  })

  it('节点抽屉按 Dify 分组展示能力配置与输入输出变量', async () => {
    const definition = normalizeDefinition({
      nodes: [
        { id: 'rule1', type: 'rule', name: '规则判断', config: { ruleSet: 'R-001' } }
      ],
      edges: []
    })
    const wrapper = mountCanvas(definition)
    await wrapper.find('.wf-node').trigger('click')
    await nextTick()

    const drawer = wrapper.find('.studio-drawer')
    expect(drawer.text()).toContain('规则集绑定')
    expect(drawer.text()).toContain('变量与连线映射')
    expect(drawer.findAll('.var-chip').length).toBeGreaterThan(0)
    const titleInput = wrapper.find<HTMLInputElement>('.dr-title-input')
    expect(titleInput.element.value).toBe('规则判断')

    // 标题输入框仍是节点改名入口
    await titleInput.setValue('规则复核')
    await titleInput.trigger('change')
    const emitted = wrapper.emitted('update:modelValue') || []
    const latest = emitted[emitted.length - 1][0] as WorkflowDefinition
    expect(latest.nodes[0].name).toBe('规则复核')
  })

  it('“上次运行”页签展示节点状态、输入输出与日志', async () => {
    const definition = normalizeDefinition({
      nodes: [{ id: 'n1', type: 'input', name: '数据接入' }],
      edges: []
    })
    const trace = [
      {
        nodeId: 'n1',
        status: 'SUCCESS',
        attempts: 1,
        startEpochMs: new Date('2026-12-24T09:00:00+08:00').getTime(),
        durationMs: 128,
        input: { projectId: 1 },
        output: { files: 2 },
        logs: [{ epochMs: 1, level: 'INFO', message: '读取完成' }]
      }
    ]
    const wrapper = mountCanvas(definition, { trace })
    await wrapper.find('.wf-node').trigger('click')
    await nextTick()

    const tabs = wrapper.findAll('.dw-tab')
    await tabs[1].trigger('click')
    await nextTick()

    const runBody = wrapper.find('.dw-run-body')
    expect(runBody.text()).toContain('成功')
    expect(runBody.text()).toContain('"projectId": 1')
    expect(runBody.text()).toContain('读取完成')
  })
})
