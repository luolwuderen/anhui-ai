import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchRolePage: vi.fn(),
  fetchRoles: vi.fn(),
  fetchDicts: vi.fn(),
  fetchMenuTree: vi.fn(),
  fetchRoleMenus: vi.fn(),
  fetchRoleMembers: vi.fn(),
  fetchRoleCandidates: vi.fn(),
  fetchRoleDetail: vi.fn(),
  addRoleMember: vi.fn(),
  removeRoleMember: vi.fn(),
  batchRoleStatus: vi.fn(),
  exportRoleJson: vi.fn(),
  importRoleJson: vi.fn(),
  createRole: vi.fn(),
  updateRole: vi.fn(),
  deleteRole: vi.fn(),
  saveRoleMenus: vi.fn()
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

import RolePage from '@/views/system/role.vue'

const roles = [
  {
    id: 1,
    code: 'SYS_ADMIN',
    name: '系统管理员',
    dataScope: 'ALL',
    status: 1,
    protectedFlag: 1,
    remark: '流程与数据对接'
  },
  {
    id: 4,
    code: 'BIZ_USER',
    name: '业务经办',
    dataScope: 'DEPT',
    status: 0,
    protectedFlag: 0,
    remark: ''
  }
]

const menuTree = [
  {
    id: 50,
    parentId: 0,
    name: '系统管理',
    type: 'M',
    sort: 1,
    children: [
      {
        id: 52,
        parentId: 50,
        name: '角色管理',
        type: 'C',
        sort: 1,
        perm: 'system:role:list',
        children: []
      },
      {
        id: 53,
        parentId: 50,
        name: '菜单管理',
        type: 'C',
        sort: 2,
        perm: 'system:menu:list',
        children: []
      }
    ]
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchRolePage.mockResolvedValue({ records: roles, total: 2 })
  mocks.fetchRoles.mockResolvedValue(roles)
  mocks.fetchDicts.mockResolvedValue({
    data_scope: [
      { code: 'ALL', name: '全部数据', remark: 'blue' },
      { code: 'DEPT', name: '本部门', remark: 'amber' }
    ],
    role_status: [
      { code: '1', name: '启用', remark: 'green' },
      { code: '0', name: '停用', remark: 'gray' }
    ],
    menu_type: [
      { code: 'M', name: '模块', remark: 'blue' },
      { code: 'C', name: '菜单', remark: 'green' }
    ]
  })
  mocks.fetchMenuTree.mockResolvedValue(menuTree)
  mocks.fetchRoleMenus.mockResolvedValue([])
  mocks.fetchRoleMembers.mockResolvedValue({
    records: [
      {
        id: 9,
        username: 'bizuser',
        realName: '财政人员',
        deptName: '评审中心',
        status: 1
      }
    ],
    total: 1
  })
  feedback.confirm.mockResolvedValue('confirm')
  mocks.fetchRoleDetail.mockResolvedValue({
    role: { ...roles[1] },
    memberCount: 1,
    menuCount: 2,
    grants: []
  })
  mocks.fetchRoleCandidates.mockResolvedValue({
    records: [{ id: 10, username: 'newuser', realName: '新人', deptName: '评审中心', roleNames: '' }],
    total: 1
  })
})

function mountPage() {
  return mount(RolePage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('角色管理页', () => {
  it('加载角色分页并按字典展示状态', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchRolePage).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10, keyword: '' })
    expect(wrapper.text()).toContain('SYS_ADMIN')
    expect(wrapper.text()).toContain('系统管理员')
    expect(wrapper.text()).toContain('全部数据')
    expect(wrapper.text()).toContain('内置')
    expect(wrapper.text()).toContain('启用')
    expect(wrapper.text()).toContain('停用')
    expect(wrapper.text()).toContain('共 2 条')
  })

  it('关键字查询回到第一页并携带条件', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.rpt-filters input').setValue('业务')
    await wrapper.findAll('button').find((item) => item.text().includes('查询'))!.trigger('click')
    await flushPromises()

    expect(mocks.fetchRolePage).toHaveBeenCalledTimes(2)
    expect(mocks.fetchRolePage.mock.calls[1][0]).toMatchObject({ keyword: '业务', pageNum: 1 })
  })

  it('三员角色的删除按钮不可用', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const deleteButtons = wrapper.findAll('button').filter((button) => button.text().includes('删除'))
    expect(deleteButtons).toHaveLength(2)
    expect(deleteButtons[0].attributes('disabled')).toBeDefined()
    expect(deleteButtons[1].attributes('disabled')).toBeUndefined()
  })

  it('点击新建角色打开表单弹窗', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const createButton = wrapper.findAll('button').find((button) => button.text().includes('新建角色'))
    await createButton!.trigger('click')

    expect(wrapper.find('.modal-mask').exists()).toBe(true)
    expect(wrapper.text()).toContain('角色编码')
  })

  it('查看角色成员并展示分页信息', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const memberButton = wrapper.findAll('button').filter((item) => item.text() === '成员')[1]
    await memberButton.trigger('click')
    await flushPromises()

    expect(mocks.fetchRoleMembers).toHaveBeenCalledWith(4, {
      pageNum: 1,
      pageSize: 5,
      keyword: ''
    })
    expect(wrapper.text()).toContain('角色成员 · 业务经办')
    expect(wrapper.text()).toContain('bizuser')
    expect(wrapper.text()).toContain('共 1 条')
  })

  it('移除成员需确认后调用接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const memberButton = wrapper.findAll('button').filter((item) => item.text() === '成员')[1]
    await memberButton.trigger('click')
    await flushPromises()

    const removeButton = wrapper.findAll('button').find((item) => item.text() === '移除')
    await removeButton!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.removeRoleMember).toHaveBeenCalledWith(4, 9)
    expect(mocks.fetchRoleMembers).toHaveBeenCalledTimes(2)
    expect(mocks.fetchRolePage).toHaveBeenCalledTimes(2)
  })

  it('勾选子菜单会级联选中祖先并保存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const configButton = wrapper.findAll('button').filter((item) => item.text().includes('配置菜单'))[1]
    await configButton.trigger('click')
    await flushPromises()

    const checkbox = wrapper.findAll('.menu-node input[type="checkbox"]')[1]
    await checkbox.setValue(true)

    const saveButton = wrapper.findAll('button').find((item) => item.text().includes('保存'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.saveRoleMenus).toHaveBeenCalledWith(4, [50, 52])
  })

  it('菜单搜索仅保留匹配节点及其上级', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const configButton = wrapper.findAll('button').filter((item) => item.text().includes('配置菜单'))[1]
    await configButton.trigger('click')
    await flushPromises()

    await wrapper.find('.menu-toolbar input').setValue('角色')
    await flushPromises()

    const treeText = wrapper.find('.menu-tree').text()
    expect(treeText).toContain('系统管理')
    expect(treeText).toContain('角色管理')
    expect(treeText).not.toContain('菜单管理')
  })

  it('从其他角色复制菜单权限', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const configButton = wrapper.findAll('button').filter((item) => item.text().includes('配置菜单'))[1]
    await configButton.trigger('click')
    await flushPromises()

    mocks.fetchRoleMenus.mockResolvedValue([50, 52])
    const copyEntry = wrapper.findAll('button').find((button) => button.text() === '复制权限')
    await copyEntry!.trigger('click')
    await flushPromises()

    await wrapper.find('.copy-select').setValue('1')
    const copyButton = wrapper.findAll('button').find((button) => button.text() === '复制')
    await copyButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchRoleMenus).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('已选 2 项')
    expect(mocks.saveRoleMenus).not.toHaveBeenCalled()
  })

  it('查看角色详情展示成员数与授权台账', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const detailButtons = wrapper.findAll('button').filter((button) => button.text() === '详情')
    await detailButtons[1].trigger('click')
    await flushPromises()

    expect(mocks.fetchRoleDetail).toHaveBeenCalledWith(4)
    expect(wrapper.text()).toContain('角色详情 · 业务经办')
    expect(wrapper.text()).toContain('最近授权台账')
    expect(wrapper.text()).toContain('菜单权限')
  })

  it('勾选非保护角色后批量停用', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const rowCheckboxes = wrapper.findAll('tbody input[type="checkbox"]')
    await rowCheckboxes[1].setValue(true)

    expect(wrapper.text()).toContain('已选 1 个角色')
    const batchButton = wrapper.findAll('button').find((button) => button.text() === '批量停用')
    await batchButton!.trigger('click')
    await flushPromises()

    expect(mocks.batchRoleStatus).toHaveBeenCalledWith([4], 0)
    expect(mocks.fetchRolePage).toHaveBeenCalledTimes(2)
  })

  it('从候选用户中添加角色成员', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const memberButton = wrapper.findAll('button').filter((item) => item.text() === '成员')[1]
    await memberButton.trigger('click')
    await flushPromises()

    const addButton = wrapper.findAll('button').find((button) => button.text() === '添加成员')
    await addButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchRoleCandidates).toHaveBeenCalledWith(4, {
      pageNum: 1,
      pageSize: 5,
      keyword: ''
    })
    expect(wrapper.text()).toContain('newuser')

    const joinButton = wrapper.findAll('button').find((button) => button.text() === '加入')
    await joinButton!.trigger('click')
    await flushPromises()

    expect(mocks.addRoleMember).toHaveBeenCalledWith(4, 10)
  })
})
