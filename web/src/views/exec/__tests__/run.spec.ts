import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, type Pinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  fetchExecWorkbench: vi.fn(),
  executeTask: vi.fn(),
  fetchExecRecords: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRoute: () => ({ params: { id: '2' } }),
  useRouter: () => ({ push: mocks.push })
}))
vi.mock('@/api/exec', () => ({
  fetchExecWorkbench: mocks.fetchExecWorkbench,
  fetchExecRecords: mocks.fetchExecRecords,
  executeTask: mocks.executeTask
}))
vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))
vi.mock('@/utils/feedback', () => ({
  toast: mocks.toast
}))

import ExecRun from '@/views/exec/run.vue'
import { permission } from '@/directives/permission'
import { useUserStore } from '@/stores/user'

const workbench = {
  taskId: 2,
  name: '2026年第3批次在建项目评审',
  batch: '发行申报·2026年第3批次',
  execMode: 'AUTO',
  publishStatus: 'PUBLISHED',
  execStatus: 'NOT_STARTED',
  projectCount: 2,
  roundNo: 1,
  runId: 8,
  runStatus: 'COMPLETED',
  rows: [
    {
      projectId: 1,
      projectCode: 'CZB-2026-0301',
      projectName: '城东产业园区基础设施建设项目',
      region: '城东区',
      batch: '发行申报·2026年第3批次',
      unit: '城东开发区管委会',
      projectType: '产业园区基础设施',
      fundField: '产业园区基础设施领域',
      applyAmount: 28500,
      materialCompleteness: 100,
      projectStatus: 'PENDING',
      progress: 0,
      reviewStatus: 'PENDING',
      lastRoundNo: null
    },
    {
      projectId: 2,
      projectCode: 'CZB-2026-0302',
      projectName: '老旧小区改造配套工程',
      region: '市本级',
      batch: '需求申报·2026年第3批次',
      unit: '市住建局',
      projectType: '保障性安居工程',
      fundField: '保障性安居领域',
      applyAmount: 15200,
      materialCompleteness: 33,
      projectStatus: 'PASS',
      progress: 100,
      reviewStatus: 'PENDING',
      lastRoundNo: 1
    }
  ]
}

let pinia: Pinia
let wrapper: VueWrapper | null = null

async function mountRun(): Promise<VueWrapper> {
  wrapper = mount(ExecRun, {
    global: { plugins: [pinia], directives: { perm: permission } }
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().perms = ['exec:list', 'exec:run', 'exec:stop']
  mocks.fetchExecWorkbench.mockResolvedValue(JSON.parse(JSON.stringify(workbench)))
  mocks.executeTask.mockResolvedValue(9)
  mocks.fetchExecRecords.mockResolvedValue([])
  mocks.fetchDicts.mockResolvedValue({
    task_publish_status: [{ code: 'PUBLISHED', name: '已发布' }],
    task_exec_mode: [{ code: 'AUTO', name: '自动执行' }],
    task_exec_status: [
      { code: 'NOT_STARTED', name: '未执行' },
      { code: 'RUNNING', name: '执行中' },
      { code: 'INTERRUPTED', name: '执行中断' },
      { code: 'COMPLETED', name: '执行完成' }
    ],
    task_audit_result: [
      { code: 'PASS', name: '建议通过' },
      { code: 'FAIL', name: '建议不通过' },
      { code: 'INSUFFICIENT', name: '依据不足' }
    ],
    task_review_status: [{ code: 'PENDING', name: '未复核' }]
  })
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = null
})

describe('执行工作台（原型布局）', () => {
  it('渲染页签、任务信息与原型规定的 13 列表头', async () => {
    const view = await mountRun()

    expect(view.find('.page-tabs .ptab').text()).toContain('执行任务列表')
    expect(view.find('.ptab.active').text()).toContain('执行工作台 · 2026年第3批次在建项目评审')
    expect(view.find('.ex-hd-row h3').text()).toContain('执行工作台')
    expect(view.find('.ex-meta').text()).toContain('已发布')
    expect(view.find('.ex-meta').text()).toContain('自动执行')
    expect(view.find('.ex-meta').text()).toContain('项目 2 个')
    expect(view.find('.ex-meta').text()).toContain('第 1 轮')
    expect(view.findAll('.pm-tb thead th')).toHaveLength(13)
    expect(view.findAll('.pm-tb tbody tr')).toHaveLength(2)
  })

  it('项目清单展示区划、年度、金额、材料完整度与执行进度', async () => {
    const view = await mountRun()
    const first = view.findAll('.pm-tb tbody tr')[0]

    expect(first.find('.pm-nm').text()).toBe('城东产业园区基础设施建设项目')
    expect(first.find('.pm-cd').text()).toBe('CZB-2026-0301')
    expect(first.text()).toContain('2026')
    expect(first.text()).toContain('28,500')
    expect(first.find('.tag.green').text()).toBe('100%')
    expect(first.find('.rx-pcell').text()).toContain('待执行')
    expect(first.find('.rx-pcell').text()).toContain('0%')
    expect(first.find('.rx-res').text()).toContain('暂无审核记录')
  })

  it('材料完整度未登记时展示“未登记”而不是伪造 0%', async () => {
    const data = JSON.parse(JSON.stringify(workbench))
    data.rows = [{ ...data.rows[0], materialCompleteness: null }]
    mocks.fetchExecWorkbench.mockResolvedValueOnce(data)

    const view = await mountRun()
    const tag = view.findAll('.pm-tb tbody tr')[0].find('.tag.gray')

    expect(tag.text()).toBe('未登记')
  })

  it('已出结论的项目展示审核结果与上次轮次', async () => {
    const view = await mountRun()
    const second = view.findAll('.pm-tb tbody tr')[1]

    expect(second.find('.tag.red').text()).toBe('33%')
    expect(second.find('.rx-pcell').text()).toContain('已审核')
    expect(second.find('.rx-pcell').text()).toContain('100%')
    expect(second.find('.rx-res').text()).toContain('建议通过')
    expect(second.find('.rl-t').text()).toBe('上次 · 第1轮')
  })

  it('项目清单标题展示待执行状态提示', async () => {
    const view = await mountRun()

    expect(view.find('.pl-stat').text()).toBe('尚未执行 · 本轮 2 个项目待审核')
    expect(view.find('.pl-stat .dot').classes()).toContain('gray')
  })

  it('立即执行调用后端并刷新工作台', async () => {
    const view = await mountRun()
    mocks.fetchExecWorkbench.mockClear()

    await view.find('.rx-run-list').trigger('click')
    await flushPromises()

    expect(mocks.executeTask).toHaveBeenCalledWith(2)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('已开始执行'))
    expect(mocks.fetchExecWorkbench).toHaveBeenCalledWith(2)
  })

  it('执行中任务禁用立即执行按钮并展示执行中提示', async () => {
    const running = JSON.parse(JSON.stringify(workbench))
    running.execStatus = 'RUNNING'
    running.rows[0].projectStatus = 'RUNNING'
    running.rows[0].progress = 50
    mocks.fetchExecWorkbench.mockResolvedValue(running)

    const view = await mountRun()

    expect(view.find('.rx-run-list').attributes('disabled')).toBeDefined()
    expect(view.find('.rx-run-list').text()).toContain('执行中')
    expect(view.find('.pl-stat').text()).toContain('并行执行中 1')
    expect(view.findAll('.pm-tb tbody tr')[0].find('.rx-pcell').text()).toContain('50%')
  })

  it('点击执行记录打开宽弹窗', async () => {
    const view = await mountRun()
    mocks.fetchExecRecords.mockResolvedValue([])

    const button = view.findAll('.ex-sec-r .btn-tool')[0]
    await button.trigger('click')
    await flushPromises()

    expect(mocks.fetchExecRecords).toHaveBeenCalledWith(2)
    expect(view.find('.modal.wide').exists()).toBe(true)
    expect(view.find('.modal.wide').text()).toContain('该任务尚未执行，暂无执行记录')
  })
})
