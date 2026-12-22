import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, type Pinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  fetchTasks: vi.fn(),
  fetchDicts: vi.fn(),
  publishTask: vi.fn(),
  disableTask: vi.fn(),
  deleteTask: vi.fn(),
  toast: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push })
}))
vi.mock('@/api/task', () => ({
  fetchTasks: mocks.fetchTasks,
  publishTask: mocks.publishTask,
  disableTask: mocks.disableTask,
  deleteTask: mocks.deleteTask
}))
vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))
vi.mock('@/utils/feedback', () => ({
  toast: mocks.toast
}))

import TaskList from '@/views/task/list.vue'
import { permission } from '@/directives/permission'
import { useUserStore } from '@/stores/user'

const draftRow = {
  id: 1,
  name: '2026年第5批次项目评审',
  region: '瑶海区',
  publishStatus: 'DRAFT',
  execMode: 'MANUAL',
  projectCount: 0,
  execRound: null
}
const publishedRow = {
  id: 2,
  name: '2026年第3批次在建项目评审',
  region: '省本级',
  publishStatus: 'PUBLISHED',
  execMode: 'AUTO',
  projectCount: 25,
  addedCount: 3,
  removedCount: 0,
  execRound: '第2轮（执行中）'
}

let pinia: Pinia

function perms(values: string[]) {
  useUserStore().perms = values
}

async function mountList(rows = [draftRow, publishedRow]): Promise<VueWrapper> {
  mocks.fetchTasks.mockResolvedValue({ records: rows, total: rows.length })
  const wrapper = mount(TaskList, {
    global: { plugins: [pinia], directives: { perm: permission } }
  })
  await flushPromises()
  return wrapper
}

function rowLinks(wrapper: VueWrapper, index: number) {
  return wrapper.findAll('tbody tr')[index].findAll('a').map((item) => item.text())
}

function findRowLink(wrapper: VueWrapper, index: number, text: string) {
  const link = wrapper.findAll('tbody tr')[index].findAll('a').find((item) => item.text() === text)
  if (!link) {
    throw new Error(`未找到操作链接：${text}`)
  }
  return link
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  perms(['task:create', 'task:update', 'task:publish', 'task:delete'])
  mocks.fetchDicts.mockResolvedValue({
    task_publish_status: [
      { code: 'DRAFT', name: '草稿' },
      { code: 'PUBLISHED', name: '已发布' },
      { code: 'DISABLED', name: '已停用' }
    ],
    task_exec_mode: [
      { code: 'AUTO', name: '自动执行' },
      { code: 'TIMER', name: '定时执行' },
      { code: 'MANUAL', name: '手动执行' }
    ]
  })
  mocks.publishTask.mockResolvedValue(undefined)
  mocks.disableTask.mockResolvedValue(undefined)
  mocks.deleteTask.mockResolvedValue(undefined)
})

describe('任务列表页（原型布局）', () => {
  it('按原型渲染卡片标题、工具栏、表头与分页', async () => {
    const wrapper = await mountList()

    expect(wrapper.find('.card h3').text()).toContain('任务列表')
    expect(wrapper.find('.toolbar .search').exists()).toBe(true)
    expect(wrapper.find('.toolbar select').exists()).toBe(true)
    expect(wrapper.findAll('.toolbar .btn').map((item) => item.text())).toEqual([
      '查询',
      '重置',
      '＋ 新建任务'
    ])
    expect(wrapper.findAll('th').map((item) => item.text())).toEqual([
      '任务名称',
      '区划',
      '发布状态',
      '执行方式',
      '项目数',
      '执行轮次',
      '操作'
    ])
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.text()).toContain('瑶海区')
    expect(wrapper.text()).toContain('省本级')
    expect(wrapper.text()).toContain('▲3')
    expect(wrapper.text()).toContain('手动执行')
    expect(wrapper.text()).toContain('第2轮（执行中）')
    expect(wrapper.find('.pager').text()).toContain('共 2 条')
  })

  it('发布状态筛选项与执行方式文案来自后端字典', async () => {
    const wrapper = await mountList()

    expect(mocks.fetchDicts).toHaveBeenCalledWith(['task_publish_status', 'task_exec_mode'])
    expect(wrapper.findAll('.toolbar select option').map((item) => item.text())).toEqual([
      '全部发布状态',
      '草稿',
      '已发布',
      '已停用'
    ])
    expect(wrapper.findAll('tbody tr')[0].text()).toContain('手动执行')
    expect(wrapper.findAll('tbody tr')[1].text()).toContain('自动执行')
  })

  it('草稿任务展示编辑/发布/删除，已发布任务仅展示停用', async () => {
    const wrapper = await mountList()

    expect(rowLinks(wrapper, 0)).toEqual(['编辑', '发布', '删除'])
    expect(rowLinks(wrapper, 1)).toEqual(['停用'])
    expect(wrapper.findAll('tbody tr')[0].find('.tag').classes()).toContain('gray')
    expect(wrapper.findAll('tbody tr')[1].find('.tag').classes()).toContain('green')
  })

  it('关键字查询会把条件带入接口并重置到第一页', async () => {
    const wrapper = await mountList()
    mocks.fetchTasks.mockClear()

    await wrapper.find('.search').setValue('存量复核')
    await wrapper.findAll('.toolbar .btn')[0].trigger('click')
    await flushPromises()

    expect(mocks.fetchTasks).toHaveBeenCalledWith(
      expect.objectContaining({ keyword: '存量复核', publishStatus: '', pageNum: 1 })
    )
  })

  it('点击新建任务跳转到原型的新建页面', async () => {
    const wrapper = await mountList()

    await wrapper.findAll('.toolbar .btn')[2].trigger('click')

    expect(mocks.push).toHaveBeenCalledWith('/task/create')
  })

  it('无按钮权限时不渲染新建任务与行内操作', async () => {
    perms([])
    const wrapper = await mountList()

    expect(wrapper.text()).not.toContain('新建任务')
    expect(rowLinks(wrapper, 0)).toEqual([])
    expect(rowLinks(wrapper, 1)).toEqual([])
  })

  it('发布需二次确认，确认后刷新列表', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 0, '发布').trigger('click')
    expect(wrapper.find('.modal-mask').exists()).toBe(true)
    expect(wrapper.find('.modal-head').text()).toContain('确认发布？')

    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()

    expect(mocks.publishTask).toHaveBeenCalledWith(1)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('已发布'))
    expect(mocks.fetchTasks).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
  })

  it('取消确认框时不发起停用请求', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 1, '停用').trigger('click')
    expect(wrapper.find('.modal-head').text()).toContain('确认停用？')

    await wrapper.findAll('.modal-foot .btn')[0].trigger('click')
    await flushPromises()

    expect(mocks.disableTask).not.toHaveBeenCalled()
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
  })

  it('停用与删除确认后分别调用接口', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 1, '停用').trigger('click')
    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()
    expect(mocks.disableTask).toHaveBeenCalledWith(2)

    await findRowLink(wrapper, 0, '删除').trigger('click')
    expect(wrapper.find('.modal-head').text()).toContain('确认删除？')
    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()
    expect(mocks.deleteTask).toHaveBeenCalledWith(1)
  })

  it('编辑跳转到独立的编辑页面', async () => {
    const wrapper = await mountList()

    await findRowLink(wrapper, 0, '编辑').trigger('click')

    expect(mocks.push).toHaveBeenCalledWith('/task/edit/1')
  })
})
