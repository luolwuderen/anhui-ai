import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchMenuTree: vi.fn(),
  fetchDicts: vi.fn(),
  createMenu: vi.fn(),
  updateMenu: vi.fn(),
  deleteMenu: vi.fn(),
  batchMenuStatus: vi.fn(),
  exportMenuJson: vi.fn(),
  importMenuJson: vi.fn(),
  copyMenu: vi.fn(),
  fetchMenuPermAudit: vi.fn(),
  batchDeleteMenus: vi.fn(),
  fetchMenuHistory: vi.fn(),
  fetchMenuDetail: vi.fn(),
  previewRoleMenus: vi.fn(),
  previewMenuImport: vi.fn(),
  fetchRoles: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/system', () => mocks)

vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal<typeof import('element-plus')>()
  return {
    ...actual,
    ElMessage: {
      success: feedback.success,
      warning: feedback.warning,
      error: feedback.error
    },
    ElMessageBox: { confirm: feedback.confirm }
  }
})

import MenuPage from '@/views/system/menu.vue'

const tree = [
  {
    id: 50,
    parentId: 0,
    name: '系统管理',
    type: 'M',
    sort: 90,
    visible: 1,
    status: 1,
    children: [
      {
        id: 52,
        parentId: 50,
        name: '角色管理',
        type: 'C',
        path: '/system/role',
        component: 'system/role',
        perm: 'system:role:list',
        sort: 2,
        visible: 1,
        status: 1,
        children: []
      }
    ]
  },
  {
    id: 70,
    parentId: 0,
    name: '业务管理',
    type: 'M',
    sort: 10,
    visible: 1,
    status: 1,
    children: [
      {
        id: 71,
        parentId: 70,
        name: '项目管理',
        type: 'C',
        path: '/biz/project',
        component: 'biz/project',
        perm: 'biz:project:list',
        sort: 1,
        visible: 1,
        status: 1,
        children: []
      }
    ]
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchMenuTree.mockResolvedValue(tree)
  mocks.fetchDicts.mockResolvedValue({
    menu_type: [
      { code: 'M', name: '模块', remark: 'blue' },
      { code: 'C', name: '菜单', remark: 'green' },
      { code: 'B', name: '按钮', remark: 'gray' }
    ],
    menu_visible: [
      { code: '1', name: '显示', remark: 'green' },
      { code: '0', name: '隐藏', remark: 'gray' }
    ],
    menu_status: [
      { code: '1', name: '启用', remark: 'green' },
      { code: '0', name: '停用', remark: 'gray' }
    ]
  })
  mocks.createMenu.mockResolvedValue(1)
  mocks.deleteMenu.mockResolvedValue({})
  mocks.batchMenuStatus.mockResolvedValue({})
  mocks.copyMenu.mockResolvedValue(100)
  mocks.fetchMenuPermAudit.mockResolvedValue({
    missingInMenu: ['system:menu:copy'],
    unusedInMenu: ['system:role:list']
  })
  mocks.batchDeleteMenus.mockResolvedValue({})
  mocks.fetchMenuHistory.mockResolvedValue({
    records: [{ id: 1, createTime: '2026-12-12 10:00:00', username: 'secadmin', action: '修改菜单', result: 'SUCCESS' }],
    total: 1
  })
  mocks.fetchRoles.mockResolvedValue([{ id: 2, name: '安全管理员' }])
  mocks.fetchMenuDetail.mockResolvedValue({
    id: 50,
    parentId: 0,
    name: '系统管理',
    type: 'M',
    path: '/system',
    sort: 90,
    visible: 1,
    status: 1,
    parentPath: '',
    roles: [{ id: 2, name: '安全管理员' }],
    userCount: 3
  })
  mocks.previewRoleMenus.mockResolvedValue(tree)
  mocks.importMenuJson.mockResolvedValue({ imported: 1, skipped: 1, errors: [] })
  mocks.previewMenuImport.mockResolvedValue({
    total: 2,
    toCreate: 1,
    skipped: 1,
    conflict: 0,
    details: ['将新增：角色管理', '已存在将跳过：系统管理']
  })
  feedback.confirm.mockResolvedValue('confirm')
})

function mountPage() {
  return mount(MenuPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('菜单管理页', () => {
  it('以树形缩进展示菜单与权限标识', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('系统管理')
    expect(wrapper.text()).toContain('角色管理')
    expect(wrapper.text()).toContain('模块')
    expect(wrapper.text()).toContain('system:role:list')
  })

  it('点击新建菜单打开表单弹窗并默认顶级菜单', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const button = wrapper.findAll('button').find((item) => item.text().includes('新建菜单'))
    await button!.trigger('click')

    expect(wrapper.find('.modal-mask').exists()).toBe(true)
    expect(wrapper.text()).toContain('上级菜单')
    expect(wrapper.text()).toContain('顶级菜单')
  })

  it('删除菜单需二次确认后调用接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const button = wrapper.findAll('button').filter((item) => item.text().includes('删除'))[1]
    await button.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.deleteMenu).toHaveBeenCalledWith(52)
    expect(mocks.fetchMenuTree).toHaveBeenCalledTimes(2)
  })

  it('关键字检索保留上级节点', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.rpt-filters input.search').setValue('项目')
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('业务管理')
    expect(text).toContain('项目管理')
    expect(text).not.toContain('角色管理')
  })

  it('折叠父节点隐藏其子节点', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const carets = wrapper.findAll('button.caret')
    await carets[0].trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('系统管理')
    expect(wrapper.text()).not.toContain('角色管理')
  })

  it('勾选非系统菜单后批量停用', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const checkboxes = wrapper.findAll('tbody input[type="checkbox"]')
    const projectIndex = wrapper
      .findAll('tbody tr')
      .findIndex((row) => row.text().includes('项目管理'))
    await checkboxes[projectIndex].setValue(true)

    expect(wrapper.text()).toContain('已选 1 个菜单')
    const batchButton = wrapper.findAll('button').find((button) => button.text() === '批量停用')
    await batchButton!.trigger('click')
    await flushPromises()

    expect(mocks.batchMenuStatus).toHaveBeenCalledWith([71], 0)
    expect(mocks.fetchMenuTree).toHaveBeenCalledTimes(2)
  })

  it('复制菜单需二次确认后调用接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const copyButton = wrapper.findAll('button').filter((button) => button.text() === '复制')[0]
    await copyButton.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.copyMenu).toHaveBeenCalledWith(50)
    expect(mocks.fetchMenuTree).toHaveBeenCalledTimes(2)
  })

  it('权限点扫描展示缺失与冗余权限', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const auditButton = wrapper.findAll('button').find((button) => button.text() === '权限点扫描')
    await auditButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchMenuPermAudit).toHaveBeenCalled()
    expect(wrapper.text()).toContain('system:menu:copy')
    expect(wrapper.text()).toContain('system:role:list')
    expect(wrapper.text()).toContain('接口已声明、菜单未配置')
  })

  it('图标选择器可检索并回填图标名', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const createButton = wrapper.findAll('button').find((button) => button.text().includes('新建菜单'))
    await createButton!.trigger('click')

    const pickButton = wrapper.findAll('button').find((button) => button.text() === '选择图标')
    await pickButton!.trigger('click')
    await flushPromises()

    const search = wrapper.findAll('.modal-mask input.search')
    await search[search.length - 1].setValue('user')
    await flushPromises()

    const iconItem = wrapper.findAll('button.icon-item')[0]
    expect(iconItem.text()).toContain('User')
    await iconItem.trigger('click')
    await flushPromises()

    const iconInput = wrapper.find('.icon-field input').element as HTMLInputElement
    expect(iconInput.value).toBe('User')
  })

  it('批量删除需确认并调用接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const projectIndex = wrapper
      .findAll('tbody tr')
      .findIndex((row) => row.text().includes('项目管理'))
    const checkboxes = wrapper.findAll('tbody input[type="checkbox"]')
    await checkboxes[projectIndex].setValue(true)

    const deleteButton = wrapper.findAll('button').find((button) => button.text() === '批量删除')
    await deleteButton!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.batchDeleteMenus).toHaveBeenCalledWith([71])
  })

  it('拖拽同级菜单调整顺序', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const rows = wrapper.findAll('tbody tr')
    const bizRow = rows.find((row) => row.text().includes('业务管理'))
    const sysRow = rows.find((row) => row.text().includes('系统管理'))

    await bizRow!.trigger('dragstart')
    await sysRow!.trigger('drop')
    await flushPromises()

    expect(mocks.updateMenu).toHaveBeenCalled()
    const moved = mocks.updateMenu.mock.calls.find((call: any[]) => call[0] === 70)
    expect(moved?.[1].sort).toBe(1)
  })

  it('菜单详情展示上级路径与引用角色影响面', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const detailButton = wrapper.findAll('button').filter((button) => button.text() === '详情')[0]
    await detailButton.trigger('click')
    await flushPromises()

    expect(mocks.fetchMenuDetail).toHaveBeenCalledWith(50)
    expect(wrapper.text()).toContain('菜单详情 · 系统管理')
    expect(wrapper.text()).toContain('顶级菜单')
    expect(wrapper.text()).toContain('安全管理员')
    expect(wrapper.text()).toContain('3 个')
  })

  it('角色预览按所选角色渲染菜单树', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const previewButton = wrapper.findAll('button').find((button) => button.text() === '角色预览')
    await previewButton!.trigger('click')
    await flushPromises()

    const select = wrapper.find('.preview-filter select')
    await select.setValue('2')
    await flushPromises()

    expect(mocks.previewRoleMenus).toHaveBeenCalledWith(2)
    expect(wrapper.text()).toContain('角色管理')
    expect(wrapper.text()).toContain('/system/role')
  })

  it('导入先预检再确认落库', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const fileInput = wrapper.find('input[type="file"]')
    const file = new File(['[]'], 'menus.json', { type: 'application/json' })
    Object.defineProperty(fileInput.element, 'files', { value: [file] })
    await fileInput.trigger('change')
    await flushPromises()

    expect(mocks.previewMenuImport).toHaveBeenCalledWith(file)
    expect(wrapper.text()).toContain('导入预检')
    expect(wrapper.text()).toContain('将新增：角色管理')
    expect(mocks.importMenuJson).not.toHaveBeenCalled()

    const confirmButton = wrapper.findAll('button').find((button) => button.text() === '确认导入')
    await confirmButton!.trigger('click')
    await flushPromises()

    expect(mocks.importMenuJson).toHaveBeenCalledWith(file)
    expect(mocks.fetchMenuTree).toHaveBeenCalledTimes(2)
  })

  it('变更历史展示菜单操作日志', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const historyButton = wrapper.findAll('button').find((button) => button.text() === '变更历史')
    await historyButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchMenuHistory).toHaveBeenCalledWith({
      pageNum: 1,
      pageSize: 8,
      keyword: ''
    })
    expect(wrapper.text()).toContain('修改菜单')
    expect(wrapper.text()).toContain('secadmin')
  })
})
