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

function mountCanvas(definition: WorkflowDefinition = normalizeDefinition()) {
  return mount(WorkflowCanvas, {
    props: { modelValue: definition, dicts },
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
  it('点击节点库添加节点并可撤销', async () => {
    const wrapper = mountCanvas()
    const first = wrapper.findAll('.pal-item')[0]
    await first.trigger('click')
    await nextTick()

    expect(wrapper.findAll('.wf-node')).toHaveLength(1)
    expect(wrapper.find('.wf-insp').text()).toContain('节点名称')

    const undo = wrapper.findAll('.tb-btn').find((button) => button.text().includes('撤销'))
    await undo!.trigger('click')
    await nextTick()
    expect(wrapper.findAll('.wf-node')).toHaveLength(0)
  })

  it('连线模式在两个节点之间建立连线并打开参数映射', async () => {
    const wrapper = mountCanvas()
    await wrapper.findAll('.pal-item')[0].trigger('click')
    await wrapper.findAll('.pal-item')[1].trigger('click')
    await nextTick()

    const nodeElements = wrapper.findAll('.wf-node')
    expect(nodeElements).toHaveLength(2)
    await nodeElements[0].trigger('click')

    const linkButton = wrapper.findAll('.tb-btn').find((button) => button.text().includes('连线模式'))
    await linkButton!.trigger('click')
    await wrapper.findAll('.wf-node')[1].trigger('click')
    await nextTick()

    const emitted = wrapper.emitted('update:modelValue') || []
    const latest = emitted[emitted.length - 1][0] as WorkflowDefinition
    expect(latest.edges).toHaveLength(1)
    expect(latest.edges[0].from).toBe(latest.nodes[0].id)
    expect(latest.edges[0].to).toBe(latest.nodes[1].id)
    expect(wrapper.find('.wf-modal').text()).toContain('参数映射')
  })

  it('断点节点显示标记并可从检查器切换断点', async () => {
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
})
