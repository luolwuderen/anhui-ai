import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, type Pinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  fetchProjects: vi.fn(),
  fetchProjectOptions: vi.fn(),
  fetchRegionTree: vi.fn(),
  fetchDicts: vi.fn(),
  fetchTaskDetail: vi.fn(),
  fetchWorkflowExecutionOptions: vi.fn(),
  adoptDifyApp: vi.fn(),
  createTask: vi.fn(),
  updateTask: vi.fn(),
  deleteProjects: vi.fn(),
  toast: vi.fn(),
  route: { params: {} as Record<string, string> }
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push }),
  useRoute: () => ({ params: mocks.route.params })
}))
vi.mock('@/api/task', () => ({
  fetchProjects: mocks.fetchProjects,
  fetchProjectOptions: mocks.fetchProjectOptions,
  fetchTaskDetail: mocks.fetchTaskDetail,
  createTask: mocks.createTask,
  updateTask: mocks.updateTask
}))
vi.mock('@/api/region', () => ({
  fetchRegionTree: mocks.fetchRegionTree
}))
vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))
vi.mock('@/api/workflow', () => ({
  fetchWorkflowExecutionOptions: mocks.fetchWorkflowExecutionOptions,
  adoptDifyApp: mocks.adoptDifyApp
}))
vi.mock('@/api/project', () => ({
  deleteProjects: mocks.deleteProjects,
  fetchProjectArchive: vi.fn(),
  fetchProjectCandidates: vi.fn(),
  importProjectRows: vi.fn(),
  parseProjectExcel: vi.fn()
}))
vi.mock('@/utils/feedback', () => ({
  toast: mocks.toast
}))

import TaskForm from '@/views/task/form.vue'
import { permission } from '@/directives/permission'
import { useUserStore } from '@/stores/user'

const projects = [
  {
    id: 1,
    projectName: '城东区产业园区基础设施建设项目',
    projectCode: '3401002026001',
    region: '城东区',
    unit: '城东开发区管委会',
    projectType: '园区基础设施',
    fundField: '产业园区基础设施领域',
    applyAmount: 28500,
    materialCompleteness: 100
  },
  {
    id: 2,
    projectName: '市本级保障性安居工程配套项目',
    projectCode: '3401002026002',
    region: '市本级',
    unit: '市住建局',
    projectType: '保障性安居工程',
    fundField: '保障性安居领域',
    applyAmount: 15200,
    materialCompleteness: 33
  }
]

let pinia: Pinia

const RegionSelectStub = {
  props: ['modelValue', 'fallbackLabel'],
  emits: ['update:modelValue', 'select'],
  template: `
    <select class="region-stub" :value="modelValue || ''" @change="onChange">
      <option value="">请选择区划</option>
      <option value="340102">瑶海区</option>
      <option value="340100">合肥市</option>
    </select>
  `,
  methods: {
    onChange(this: any, event: Event) {
      const code = (event.target as HTMLSelectElement).value
      const names: Record<string, string> = { '340102': '瑶海区', '340100': '合肥市' }
      this.$emit('update:modelValue', code)
      this.$emit('select', code ? { code, name: names[code], path: `安徽省 / ${names[code]}` } : null)
    }
  }
}

const dicts = {
  task_exec_mode: [
    { code: 'AUTO', name: '自动执行', remark: '新项目入库即触发' },
    { code: 'TIMER', name: '定时执行', remark: '按固定周期自动运行' },
    { code: 'MANUAL', name: '手动执行', remark: '仅保存配置，人工发起' }
  ],
  task_audit_tier: [
    { code: 'CITY', name: '地市审核' },
    { code: 'PROVINCE', name: '省厅审核' }
  ],
  task_trigger_event: [
    { code: 'BATCH_READY', name: '批次数据就绪（推荐）' },
    { code: 'PROJECT_NEW', name: '新项目入库' }
  ],
  task_trigger_delay: [
    { code: 'IMMEDIATE', name: '立即触发' },
    { code: 'DELAY_5', name: '延迟 5 分钟（等材料落定）' }
  ],
  task_retry_policy: [
    { code: 'NONE', name: '不重试' },
    { code: 'ONCE', name: '1 次（间隔 10 分钟）' }
  ],
  task_exec_freq: [
    { code: 'DAILY', name: '每日' },
    { code: 'WEEKLY', name: '每周' },
    { code: 'MONTHLY', name: '每月' },
    { code: 'CRON', name: '自定义（Cron）' }
  ],
  task_exec_weekday: [
    { code: 'MON', name: '每周一' },
    { code: 'FRI', name: '每周五' }
  ],
  task_exec_monthday: [
    { code: 'DAY1', name: '每月 1 日' },
    { code: 'DAY25', name: '每月 25 日' }
  ],
  task_miss_policy: [
    { code: 'DEFER', name: '顺延补跑（推荐）' },
    { code: 'SKIP', name: '跳过本次' }
  ]
}

const projectOptions = {
  regions: ['城东区', '市本级'],
  units: ['城东开发区管委会', '市住建局', '市水务集团'],
  batches: ['发行申报·2026年第3批次', '需求申报·2026年第3批次'],
  projectTypes: ['园区基础设施', '保障性安居工程', '市政基础设施'],
  fundFields: ['产业园区基础设施领域', '保障性安居领域']
}

function mockImportTaskDetail(projectIds: number[] = []) {
  mocks.route.params = { id: '3' }
  mocks.fetchTaskDetail.mockResolvedValue({
    id: 3,
    name: '导入清单任务',
    execMode: 'AUTO',
    publishStatus: 'DISABLED',
    projectCount: projectIds.length,
    remark: '',
    projectIds,
    workflowId: null,
    configJson: JSON.stringify({
      exec: 'AUTO',
      trigger: 'PROJECT_NEW',
      projMode: 'import',
      scope: {}
    })
  })
}

async function mountForm(): Promise<VueWrapper> {
  const wrapper = mount(TaskForm, {
    global: {
      plugins: [pinia],
      directives: { perm: permission },
      stubs: {
        ProjectImportModal: { template: '<div class="imp-stub" />' },
        ProjectArchiveModal: { template: '<div class="arc-stub" />' },
        RegionSelect: RegionSelectStub
      }
    }
  })
  await flushPromises()
  return wrapper
}

function nameInput(wrapper: VueWrapper) {
  return wrapper.find('input[placeholder^="如："]')
}

function saveButton(wrapper: VueWrapper) {
  return wrapper.find('.wz-foot .btn.primary')
}

function configOf(payload: any) {
  return JSON.parse(payload.configJson)
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  mocks.route.params = {}
  pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().perms = ['task:create', 'task:update']
  mocks.fetchProjects.mockResolvedValue({ records: projects, total: projects.length })
  mocks.fetchProjectOptions.mockResolvedValue(projectOptions)
  mocks.fetchRegionTree.mockResolvedValue([])
  mocks.fetchDicts.mockResolvedValue(dicts)
  mocks.fetchWorkflowExecutionOptions.mockResolvedValue({
    workflows: [
      { id: 7, name: '标准审核流程', status: 'ENABLED', engineType: 'DIFY', version: 'V1.2', nodeCount: 4, edgeCount: 3 },
      { id: 8, name: '简化审核流程', status: 'DISABLED', engineType: 'DIFY', version: 'V1.0', nodeCount: 2, edgeCount: 1 }
    ],
    unboundApps: []
  })
  mocks.createTask.mockResolvedValue(1)
  mocks.updateTask.mockResolvedValue(undefined)
  mocks.deleteProjects.mockResolvedValue({ deleted: 1, skipped: 0 })
})

describe('新建/编辑任务页（原型布局）', () => {
  it('新建模式渲染页签、基本信息、执行方式与项目范围', async () => {
    const wrapper = await mountForm()

    expect(wrapper.find('.page-tabs').text()).toContain('审核任务配置')
    expect(wrapper.find('.ptab.active').text()).toContain('新建评审任务')
    expect(wrapper.findAll('.nt-sec').map((item) => item.text())).toEqual([
      '基本信息',
      '执行方式',
      '项目范围'
    ])
    expect(wrapper.findAll('.nt-mode')).toHaveLength(3)
    expect(wrapper.findAll('.nt-mode').map((item) => item.find('b').text())).toEqual([
      '自动执行',
      '定时执行',
      '手动执行'
    ])
    expect(wrapper.text()).toContain('新项目入库即触发')
    expect(wrapper.text()).not.toContain('审核层级')
    expect(wrapper.text()).not.toContain('数据来源')
    expect(wrapper.text()).not.toContain('中间库（区县上报 / 地市上报项目数据）')
    const triggerField = wrapper
      .findAll('.nt-cfg .field')
      .find((field) => field.find('label').text() === '触发事件')
    expect((triggerField?.find('input').element as HTMLInputElement | undefined)?.value).toBe('新项目入库')
    expect(triggerField?.find('select').exists()).toBe(false)
    expect(wrapper.findAll('.nt-mode')[0].classes()).toContain('on')
    expect(wrapper.findAll('.wz-grid select')).toHaveLength(5)
    expect(wrapper.findAll('.wz-grid select')[0].findAll('option').map((item) => item.text())).toEqual([
      '请选择区划',
      '瑶海区',
      '合肥市'
    ])
    expect(mocks.fetchDicts).toHaveBeenCalledWith(
      expect.arrayContaining(['task_exec_mode', 'task_miss_policy'])
    )
    expect(mocks.fetchProjectOptions).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.pm-switch').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('导入项目清单')
    expect(wrapper.find('.wz-foot').text()).toContain('保存')
  })

  it('执行工作流取任务可选流程并标注未启用流程', async () => {
    const wrapper = await mountForm()

    expect(mocks.fetchWorkflowExecutionOptions).toHaveBeenCalledTimes(1)
    const options = wrapper
      .findAll('.form-grid select')[0]
      .findAll('option')
      .map((item) => item.text())
    expect(options).toEqual([
      '未绑定（内置执行器）',
      '标准审核流程',
      '简化审核流程（未启用）'
    ])
  })

  it('工作流应用页面新建的应用可选，选中后自动接入并绑定', async () => {
    mocks.fetchWorkflowExecutionOptions.mockResolvedValue({
      workflows: [{ id: 7, name: '标准审核流程', status: 'ENABLED', engineType: 'DIFY' }],
      unboundApps: [{ appId: 'app-new', name: '一句话构建的应用' }]
    })
    mocks.adoptDifyApp.mockResolvedValue({
      id: 31,
      name: '一句话构建的应用',
      status: 'ENABLED',
      engineType: 'DIFY',
      difyAppId: 'app-new'
    })

    const wrapper = await mountForm()

    const select = wrapper.findAll('.form-grid select')[0]
    expect(select.findAll('option').map((item) => item.text())).toContain('一句话构建的应用')

    await select.setValue('app:app-new')
    await flushPromises()

    expect(mocks.adoptDifyApp).toHaveBeenCalledWith('app-new')
    expect((select.element as HTMLSelectElement).value).toBe('wf:31')
  })

  it('编辑任务时已删除应用的绑定流程回显并标注，原值不被清空', async () => {
    mocks.route.params = { id: '9' }
    mocks.fetchTaskDetail.mockResolvedValue({
      id: 9,
      name: '存量任务',
      execMode: 'AUTO',
      workflowId: 12,
      projectIds: [1],
      configJson: JSON.stringify({ exec: 'AUTO', projMode: 'import' })
    })
    mocks.fetchWorkflowExecutionOptions.mockResolvedValue({
      workflows: [
        { id: 7, name: '标准审核流程', status: 'ENABLED', engineType: 'DIFY' },
        { id: 12, name: '已删除流程 (#12)', status: 'ENABLED', engineType: 'DIFY', stale: true }
      ],
      unboundApps: []
    })

    const wrapper = await mountForm()

    expect(mocks.fetchWorkflowExecutionOptions).toHaveBeenCalledWith(12)
    const select = wrapper.findAll('.form-grid select')[0]
    expect(select.findAll('option').map((item) => item.text())).toContain('已删除流程 (#12)（应用已删除）')
    expect((select.element as HTMLSelectElement).value).toBe('wf:12')
  })

  it('任务名称为空时提示且不提交', async () => {
    const wrapper = await mountForm()

    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith('请填写任务名称', 'err')
    expect(mocks.createTask).not.toHaveBeenCalled()
  })

  it('按条件归集时校验必录项并提交命中的项目与配置', async () => {
    const wrapper = await mountForm()
    await nameInput(wrapper).setValue('2026年第7批次项目评审')

    await saveButton(wrapper).trigger('click')
    await flushPromises()
    expect(mocks.toast).toHaveBeenCalledWith('区划为必录项，请选择区划', 'err')
    expect(mocks.createTask).not.toHaveBeenCalled()

    const selects = wrapper.findAll('.wz-grid select')
    await selects[0].setValue('340102')
    await selects[3].setValue('产业园区基础设施领域')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.createTask).toHaveBeenCalledTimes(1)
    const payload = mocks.createTask.mock.calls[0][0]
    expect(payload).toMatchObject({
      name: '2026年第7批次项目评审',
      execMode: 'AUTO',
      projectIds: [1, 2]
    })
    const config = configOf(payload)
    expect(config.projMode).toBe('cond')
    expect(config.auditTier).toBe('CITY')
    expect(config.dataSource).toBe('MIDDLE_DB')
    expect(config.trigger).toBe('PROJECT_NEW')
    expect(config.scope.region).toBe('瑶海区')
    expect(config.scope.regionCode).toBe('340102')
    expect(config.scope.regionPath).toBe('安徽省 / 瑶海区')
    expect(config.scope.fundField).toBe('产业园区基础设施领域')
  })

  it('按条件归集会带上区划、资金投向等筛选条件查询项目', async () => {
    const wrapper = await mountForm()
    const selects = wrapper.findAll('.wz-grid select')
    await selects[0].setValue('340100')
    await selects[4].setValue('市住建局')

    await nameInput(wrapper).setValue('条件查询校验')
    await selects[3].setValue('保障性安居领域')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.fetchProjects).toHaveBeenLastCalledWith(
      expect.objectContaining({
        region: '合肥市',
        regionCode: '340100',
        unit: '市住建局',
        fundField: '保障性安居领域'
      })
    )
  })

  it('历史导入清单任务仍可勾选并加入任务后保存', async () => {
    mockImportTaskDetail()
    const wrapper = await mountForm()

    expect(wrapper.find('.pm-switch').exists()).toBe(false)
    expect(wrapper.find('.pm-tb').exists()).toBe(true)
    expect(wrapper.findAll('.pm-tb tbody tr')).toHaveLength(2)

    await saveButton(wrapper).trigger('click')
    await flushPromises()
    expect(mocks.toast).toHaveBeenCalledWith('请先勾选项目并点「导入任务」', 'warn')
    expect(mocks.updateTask).not.toHaveBeenCalled()

    await wrapper.findAll('.pm-tb tbody tr')[0].find('input[type="checkbox"]').setValue(true)
    await wrapper.findAll('.toolbar .btn')[0].trigger('click')
    expect(wrapper.find('.wz-stat').text()).toContain('已加入任务 1 个')

    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.updateTask).toHaveBeenCalledTimes(1)
    const payload = mocks.updateTask.mock.calls[0][1]
    expect(payload.projectIds).toEqual([1])
    expect(configOf(payload).projMode).toBe('import')
  })

  it('编辑模式回填任务信息与扩展配置，保存调用更新接口', async () => {
    mocks.route.params = { id: '3' }
    mocks.fetchTaskDetail.mockResolvedValue({
      id: 3,
      name: '2026年第6批次新申报项目评审',
      execMode: 'TIMER',
      publishStatus: 'DISABLED',
      projectCount: 1,
      remark: '对存量项目复核',
      projectIds: [2],
      workflowId: 7,
      configJson: JSON.stringify({
        exec: 'TIMER',
        trigger: 'BATCH_READY',
        freq: 'WEEKLY',
        time: '03:30',
        miss: 'SKIP',
        projMode: 'import',
        scope: {
          region: '市本级',
          batch: '',
          projectType: '',
          fundField: '保障性安居领域',
          unit: '市住建局',
          sqlOn: false,
          sql: ''
        }
      })
    })

    const wrapper = await mountForm()

    expect(wrapper.find('.ptab.active').text()).toContain('编辑评审任务')
    expect((nameInput(wrapper).element as HTMLInputElement).value).toBe('2026年第6批次新申报项目评审')
    expect(wrapper.findAll('.nt-mode')[1].classes()).toContain('on')
    const freqSelect = wrapper.findAll('.nt-cfg select')[0].element as HTMLSelectElement
    expect(freqSelect.value).toBe('WEEKLY')
    expect(wrapper.find('.pm-switch').exists()).toBe(false)
    expect(wrapper.find('.wz-stat').text()).toContain('已加入任务 1 个')

    await nameInput(wrapper).setValue('第6批次复核（修订）')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.updateTask).toHaveBeenCalledTimes(1)
    const [id, payload] = mocks.updateTask.mock.calls[0]
    expect(id).toBe(3)
    expect(payload).toMatchObject({ name: '第6批次复核（修订）', execMode: 'TIMER', workflowId: 7 })
    expect(configOf(payload).trigger).toBe('PROJECT_NEW')
  })

  it('历史导入清单任务保留批量导入弹窗，删除后重新加载项目', async () => {
    mockImportTaskDetail([2])
    const wrapper = await mountForm()

    await wrapper.findAll('.toolbar .btn')[2].trigger('click')
    expect(wrapper.find('.imp-stub').exists()).toBe(true)

    await wrapper.findAll('.pm-tb tbody tr')[0].find('input[type="checkbox"]').setValue(true)
    await wrapper.findAll('.toolbar .btn')[3].trigger('click')
    expect(wrapper.find('.modal-mask').text()).toContain('确定删除选中的')
    await wrapper.find('.modal-foot .btn.danger').trigger('click')
    await flushPromises()

    expect(mocks.deleteProjects).toHaveBeenCalledWith([1])
    expect(mocks.fetchProjects).toHaveBeenCalledTimes(2)
  })

  it('取消返回任务列表', async () => {
    const wrapper = await mountForm()

    await wrapper.find('.wz-foot .btn.ghost').trigger('click')

    expect(mocks.push).toHaveBeenCalledWith('/task/list')
  })
})
