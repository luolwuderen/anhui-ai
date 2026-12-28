import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ElementPlus from 'element-plus'

const mocks = vi.hoisted(() => ({
  fetchUsers: vi.fn(),
  fetchDicts: vi.fn(),
  fetchDeptOverview: vi.fn(),
  fetchDeptSeal: vi.fn(),
  fetchDeptSealLogs: vi.fn(),
  uploadDeptSeal: vi.fn(),
  deleteDeptSeal: vi.fn(),
  changeUserStatus: vi.fn(),
  changeDeptStatus: vi.fn(),
  createUser: vi.fn(),
  updateUser: vi.fn(),
  deleteUser: vi.fn(),
  resetPassword: vi.fn(),
  unlockUser: vi.fn(),
  exportUserCsv: vi.fn(),
  createDept: vi.fn(),
  updateDept: vi.fn(),
  deleteDept: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  info: vi.fn(),
  confirm: vi.fn(),
  prompt: vi.fn()
}))

vi.mock('@/api/system', () => mocks)

vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal<typeof import('element-plus')>()
  return {
    ...actual,
    ElMessage: {
      success: feedback.success,
      warning: feedback.warning,
      error: feedback.error,
      info: feedback.info
    },
    ElMessageBox: { confirm: feedback.confirm, alert: vi.fn(), prompt: feedback.prompt }
  }
})

import UserPage from '@/views/system/user.vue'

class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}

const users = [
  {
    id: 1,
    username: 'admin',
    realName: '张伟',
    deptId: 3,
    deptName: '评审中心',
    phone: '13800000001',
    roleNames: '系统管理员',
    status: 1,
    protectedFlag: 1,
    lastLoginTime: '2026-12-11 09:00:00'
  },
  {
    id: 2,
    username: 'liqiang',
    realName: '李强',
    deptId: 3,
    deptName: '业务一处',
    phone: '13800000002',
    roleNames: '业务经办',
    dataScope: 'DEPT_AND_CHILD',
    status: 0,
    protectedFlag: 0,
    lastLoginTime: '2026-12-10 18:20:00'
  },
  {
    id: 3,
    username: 'bizuser',
    realName: '王敏',
    deptId: 3,
    deptName: '评审中心',
    phone: '13800000003',
    roleNames: '',
    dataScope: null,
    status: 9,
    protectedFlag: 0,
    lastLoginTime: null
  }
]

const deptNode = {
  id: 3,
  parentId: 0,
  name: '评审中心',
  deptType: 'DEPT',
  level: 1,
  hasChild: false,
  totalUserCount: 3,
  userCount: 3,
  status: 1,
  code: '340100-01',
  leader: '张伟'
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.stubGlobal('ResizeObserver', ResizeObserverStub)
  globalThis.URL.createObjectURL = vi.fn(() => 'blob:seal')
  globalThis.URL.revokeObjectURL = vi.fn()
  localStorage.clear()
  mocks.fetchUsers.mockResolvedValue({ records: users, total: 3 })
  mocks.fetchDeptOverview.mockResolvedValue([{ ...deptNode }])
  mocks.fetchDicts.mockResolvedValue({
    user_status: [
      { code: '1', name: '启用', remark: 'green' },
      { code: '0', name: '停用', remark: 'gray' },
      { code: '2', name: '冻结', remark: 'red' },
      { code: '9', name: '待授权', remark: 'amber' }
    ],
    data_scope: [
      { code: 'ALL', name: '全部数据', remark: 'blue' },
      { code: 'DEPT_AND_CHILD', name: '本部门及下级', remark: 'green' }
    ],
    dept_seal_action: [
      { code: 'UPLOAD', name: '上传' },
      { code: 'REPLACE', name: '更换' },
      { code: 'REMOVE', name: '移除' }
    ]
  })
  mocks.fetchDeptSeal.mockResolvedValue(new Blob(['seal'], { type: 'image/png' }))
  mocks.fetchDeptSealLogs.mockResolvedValue([])
  mocks.uploadDeptSeal.mockResolvedValue('dept-seal/202612/seal.png')
  mocks.deleteDeptSeal.mockResolvedValue({})
  mocks.changeUserStatus.mockResolvedValue({})
  mocks.changeDeptStatus.mockResolvedValue({})
  mocks.createUser.mockResolvedValue({})
  mocks.updateUser.mockResolvedValue({})
  mocks.deleteUser.mockResolvedValue({})
  mocks.resetPassword.mockResolvedValue({})
  mocks.unlockUser.mockResolvedValue({})
  mocks.exportUserCsv.mockResolvedValue(new Blob(['账号']))
  mocks.createDept.mockResolvedValue({})
  mocks.updateDept.mockResolvedValue({})
  mocks.deleteDept.mockResolvedValue({})
  feedback.confirm.mockResolvedValue('confirm')
  feedback.prompt.mockResolvedValue({ value: '本人申请' })
})

function mountPage(): VueWrapper {
  return mount(UserPage, {
    global: {
      plugins: [ElementPlus],
      directives: { perm: () => undefined }
    },
    attachTo: document.body
  })
}

function findButton(wrapper: VueWrapper, text: string) {
  return wrapper.findAll('button').find((button) => button.text().includes(text))
}

/** 按账号名定位账号清单中的行 */
function rowOf(wrapper: VueWrapper, username: string) {
  return wrapper.findAll('tbody tr').find((row) => row.text().includes(username))
}

function buttonIn(row: any, text: string) {
  return row.findAll('button').find((button: any) => button.text() === text)
}

describe('用户管理页', () => {
  it('加载用户列表并展示状态、角色与受保护标记', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchDicts).toHaveBeenCalledWith(['user_status', 'data_scope', 'dept_seal_action'])
    expect(mocks.fetchDeptOverview).toHaveBeenCalledTimes(1)
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(1)
    expect(mocks.fetchUsers).toHaveBeenCalledWith({
      pageNum: 1,
      pageSize: 200,
      keyword: undefined,
      status: undefined,
      deptId: 3
    })

    const text = wrapper.text()
    expect(text).toContain('admin')
    expect(text).toContain('张伟')
    expect(text).toContain('评审中心')
    expect(text).toContain('系统管理员')
    expect(text).toContain('启用')
    expect(text).toContain('停用')
    expect(text).toContain('待授权')
    expect(text).toContain('未授权')
    expect(text).toContain('受保护')
    expect(wrapper.find('.um-cnt').text()).toBe('共 3 个账号')
  })

  it('关键字查询携带条件重新加载', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.um-bar input').setValue('李')
    await findButton(wrapper, '查询')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
    expect(mocks.fetchUsers.mock.calls[1][0]).toMatchObject({
      keyword: '李',
      pageNum: 1,
      deptId: 3
    })
  })

  it('停用账号需确认后调用状态接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'liqiang'), '启用')!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.changeUserStatus).toHaveBeenCalledWith(2, 1)
    expect(feedback.success).toHaveBeenCalled()
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('编辑用户资料仅对非保护账号开放', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const protectedRow = rowOf(wrapper, 'admin')!
    expect(protectedRow.findAll('button').map((button) => button.text())).toEqual(['查看'])
    expect(rowOf(wrapper, 'bizuser')!.text()).toContain('编辑')

    await buttonIn(rowOf(wrapper, 'liqiang'), '编辑')!.trigger('click')
    await flushPromises()

    expect(wrapper.find('.modal-mask').exists()).toBe(true)
    expect(wrapper.find('.modal-head').text()).toContain('编辑账号')
    const usernameInput = wrapper.find('.modal input[placeholder="如 zhaolei"]')
    expect((usernameInput.element as HTMLInputElement).value).toBe('liqiang')
    expect(usernameInput.attributes('disabled')).toBeDefined()
  })

  it('账号弹窗以禁用下拉展示角色数据范围，且不展示审核区划', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'liqiang'), '编辑')!.trigger('click')
    await flushPromises()

    const scopeSelect = wrapper.find('.modal select[disabled]')
    expect((scopeSelect.element as HTMLSelectElement).value).toBe('DEPT_AND_CHILD')
    expect(scopeSelect.text()).toContain('本部门及下级')
    expect(wrapper.find('.modal').text()).not.toContain('审核区划')
    expect(wrapper.findComponent({ name: 'RegionMultiSelect' }).exists()).toBe(false)

    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateUser).toHaveBeenCalledWith(2, {
      realName: '李强',
      deptId: 3,
      phone: '13800000002'
    })
  })

  it('删除按钮仅对待授权账号开放', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(rowOf(wrapper, 'admin')!.text()).not.toContain('注销')
    expect(rowOf(wrapper, 'liqiang')!.text()).not.toContain('注销')
    expect(rowOf(wrapper, 'bizuser')!.findAll('button').map((button) => button.text())).toEqual([
      '编辑',
      '注销'
    ])
    expect(
      wrapper.findAll('tbody button').filter((button) => button.text() === '注销')
    ).toHaveLength(1)
  })

  it('冻结账号需确认后调用状态接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'liqiang'), '冻结')!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.changeUserStatus).toHaveBeenCalledWith(2, 2)
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('删除待授权账号需确认后调用接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'bizuser'), '注销')!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.deleteUser).toHaveBeenCalledWith(3)
    expect(mocks.fetchDeptOverview).toHaveBeenCalledTimes(2)
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('受保护账号只提供查看并提示三员维护规则', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'admin'), '查看')!.trigger('click')
    await flushPromises()

    expect(feedback.info).toHaveBeenCalledTimes(1)
    const message = feedback.info.mock.calls[0][0] as unknown as string
    expect(message).toContain('admin')
    expect(message).toContain('系统管理员')
    expect(message).toContain('由系统初始化维护')
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
  })

  it('重置口令需确认后调用接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'liqiang'), '重置口令')!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.resetPassword).toHaveBeenCalledWith(2)
    expect(feedback.success).toHaveBeenCalled()
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('状态筛选携带 status 重新查询', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.um-bar select').setValue('2')
    await flushPromises()

    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
    expect(mocks.fetchUsers.mock.calls[1][0]).toMatchObject({
      status: 2,
      pageNum: 1,
      deptId: 3
    })
  })

  it('组织树按父子层级缩进展示机关与账号数', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: true,
        totalUserCount: 6,
        status: 1
      },
      {
        id: 2,
        parentId: 1,
        name: '债务管理处',
        deptType: 'ORG',
        level: 2,
        hasChild: false,
        totalUserCount: 2,
        status: 1
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    const nodes = wrapper.findAll('.org-node')
    expect(nodes).toHaveLength(2)
    expect(nodes[0].find('.nm').text()).toBe('省财政厅')
    expect(nodes[0].find('.ct').text()).toBe('6')
    expect(nodes[0].text()).toContain('▾')
    expect(nodes[1].find('.nm').text()).toBe('债务管理处')
    expect(nodes[1].classes()).toContain('lv2')
    expect(nodes[0].attributes('style')).toContain('padding-left: 8px')
    expect(nodes[1].attributes('style')).toContain('padding-left: 26px')
    expect(mocks.fetchUsers).not.toHaveBeenCalled()
  })

  it('解锁冻结账号需填写原因并调用解锁接口', async () => {
    mocks.fetchUsers.mockResolvedValue({
      records: [
        {
          id: 4,
          username: 'frozen',
          realName: '冻结用户',
          deptId: 3,
          deptName: '评审中心',
          roleNames: '业务经办',
          status: 2,
          protectedFlag: 0,
          lastLoginTime: null
        }
      ],
      total: 1
    })
    feedback.prompt.mockResolvedValue({ value: '本人申请解锁' })
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'frozen'), '解锁')!.trigger('click')
    await flushPromises()

    expect(feedback.prompt).toHaveBeenCalled()
    expect(mocks.unlockUser).toHaveBeenCalledWith(4, '本人申请解锁')
    expect(feedback.success).toHaveBeenCalled()
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('导出清单按当前部门调用导出接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '导出清单')!.trigger('click')
    await flushPromises()

    expect(mocks.exportUserCsv).toHaveBeenCalledWith({ deptId: 3 })
    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
  })

  it('部门停用后禁止新增账号并给出提示', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([{ ...deptNode, status: 0 }])
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.stop-tip').text()).toContain('已停用')
    expect(findButton(wrapper, '新增用户')!.attributes('disabled')).toBeDefined()
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(1)
  })

  it('新建用户时校验必填项并阻止提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增用户')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.modal-head').text()).toContain('新增用户')

    await wrapper.find('.modal input[placeholder="如 赵磊"]').setValue('测试用户')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(feedback.warning).toHaveBeenCalledWith('账号、姓名、所属部门为必填项')
    expect(mocks.createUser).not.toHaveBeenCalled()
  })

  it('新增用户提交携带所属部门并刷新列表', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增用户')!.trigger('click')
    await flushPromises()

    await wrapper.find('.modal input[placeholder="如 zhaolei"]').setValue('zhaolei')
    await wrapper.find('.modal input[placeholder="如 赵磊"]').setValue('赵磊')
    await wrapper.find('.modal input[placeholder="11 位手机号"]').setValue('13900000000')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.createUser).toHaveBeenCalledWith({
      username: 'zhaolei',
      realName: '赵磊',
      deptId: 3,
      phone: '13900000000'
    })
    expect(feedback.success).toHaveBeenCalled()
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('编辑账号提交只更新资料字段', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(rowOf(wrapper, 'bizuser'), '编辑')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.modal-head').text()).toContain('编辑账号')

    await wrapper.find('.modal input[placeholder="如 赵磊"]').setValue('王敏敏')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateUser).toHaveBeenCalledWith(3, {
      realName: '王敏敏',
      deptId: 3,
      phone: '13800000003'
    })
    expect(mocks.createUser).not.toHaveBeenCalled()
    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
  })

  it('选中机关时展示下级部门清单', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: false,
        totalUserCount: 5,
        status: 1
      },
      {
        id: 3,
        parentId: 1,
        name: '评审中心',
        deptType: 'DEPT',
        level: 2,
        hasChild: false,
        totalUserCount: 3,
        status: 1,
        code: '340100-01',
        leader: '张伟',
        userCount: 3
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchUsers).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('下级部门')
    expect(wrapper.text()).toContain('共 1 个部门')
    expect(wrapper.text()).toContain('340100-01')
    expect(wrapper.text()).toContain('张伟')

    const deptRow = wrapper.findAll('tbody tr')[0]
    expect(deptRow.find('.dept-name').text()).toBe('评审中心')
    expect(deptRow.find('.op-cell').findAll('button').map((button) => button.text())).toEqual([
      '维护用户',
      '编辑',
      '停用',
      '删除'
    ])
  })

  it('机关视图「维护用户」进入部门并加载账号清单', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: false,
        totalUserCount: 5,
        status: 1
      },
      {
        id: 3,
        parentId: 1,
        name: '评审中心',
        deptType: 'DEPT',
        level: 2,
        hasChild: false,
        totalUserCount: 3,
        status: 1,
        code: '340100-01',
        leader: '张伟',
        userCount: 3
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    const deptRow = wrapper.findAll('tbody tr')[0]
    await buttonIn(deptRow, '维护用户')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchUsers).toHaveBeenCalledTimes(1)
    expect(mocks.fetchUsers.mock.calls[0][0]).toMatchObject({ deptId: 3, pageNum: 1 })
    expect(wrapper.text()).toContain('账号清单')
    expect(wrapper.text()).toContain('admin')
    expect(wrapper.find('.stop-tip').exists()).toBe(false)
  })

  it('新增部门校验必填并提交到当前机关', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: false,
        totalUserCount: 5,
        status: 1
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增部门')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.modal-head').text()).toContain('新增部门')

    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()
    expect(feedback.warning).toHaveBeenCalledWith('名称与编码为必填项')
    expect(mocks.createDept).not.toHaveBeenCalled()

    await wrapper.find('.modal input[placeholder="如 蚌埠市财政局"]').setValue('监督局')
    await wrapper.find('.modal input[placeholder="如 340300"]').setValue('340100-03')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.createDept).toHaveBeenCalledWith({
      parentId: 1,
      name: '监督局',
      code: '340100-03',
      leader: '',
      deptType: 'DEPT'
    })
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
    expect(mocks.fetchDeptOverview).toHaveBeenCalledTimes(2)
  })

  it('编辑部门回填原值并提交更新', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: false,
        totalUserCount: 5,
        status: 1
      },
      {
        id: 3,
        parentId: 1,
        name: '评审中心',
        deptType: 'DEPT',
        level: 2,
        hasChild: false,
        totalUserCount: 3,
        status: 1,
        code: '340100-01',
        leader: '张伟',
        userCount: 3
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(wrapper.findAll('tbody tr')[0], '编辑')!.trigger('click')
    await flushPromises()

    expect(wrapper.find('.modal-head').text()).toContain('编辑部门')
    const nameInput = wrapper.find('.modal input[placeholder="如 蚌埠市财政局"]')
    expect((nameInput.element as HTMLInputElement).value).toBe('评审中心')

    await wrapper.find('.modal input[placeholder="如 债务科 张××"]').setValue('王敏')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateDept).toHaveBeenCalledWith(3, {
      parentId: 1,
      name: '评审中心',
      code: '340100-01',
      leader: '王敏',
      deptType: 'DEPT'
    })
  })

  it('删除部门需确认后调用接口并刷新', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        level: 1,
        hasChild: false,
        totalUserCount: 5,
        status: 1
      },
      {
        id: 3,
        parentId: 1,
        name: '评审中心',
        deptType: 'DEPT',
        level: 2,
        hasChild: false,
        totalUserCount: 3,
        status: 1,
        code: '340100-01',
        leader: '张伟',
        userCount: 3
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    await buttonIn(wrapper.findAll('tbody tr')[0], '删除')!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.deleteDept).toHaveBeenCalledWith(3)
    expect(feedback.success).toHaveBeenCalled()
    expect(mocks.fetchDeptOverview).toHaveBeenCalledTimes(2)
  })

  it('部门印章在编辑弹窗中选择图片，保存部门后上传', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      { id: 1, parentId: 0, name: '省财政厅', deptType: 'ORG', status: 1 },
      { ...deptNode, parentId: 1 }
    ])
    const wrapper = mountPage()
    await flushPromises()
    await buttonIn(wrapper.findAll('tbody tr')[0], '维护用户')!.trigger('click')
    await flushPromises()

    const sealItem = wrapper.findAll('.oi-i').find((item) => item.text().includes('印章'))!
    expect(sealItem.text()).toContain('未上传')
    expect(sealItem.find('.seal-text-link').exists()).toBe(false)

    await wrapper.find('.org-info .oi-r button').trigger('click')
    await flushPromises()

    expect(wrapper.find('.dept-seal-section .seal-empty').exists()).toBe(true)
    const fileInput = wrapper.find('.dept-seal-section input[type="file"]')
    const file = new File(['seal'], 'seal.png', { type: 'image/png' })
    Object.defineProperty(fileInput.element, 'files', { value: [file] })
    await fileInput.trigger('change')
    await flushPromises()

    expect(wrapper.find('.seal-st').text()).toContain('待保存')
    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateDept).toHaveBeenCalledWith(3, expect.objectContaining({ name: '评审中心' }))
    expect(mocks.uploadDeptSeal).toHaveBeenCalledWith(3, file)
  })

  it('已上传印章可在查看弹窗预览、查看变更记录并进入维护移除', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      { id: 1, parentId: 0, name: '省财政厅', deptType: 'ORG', status: 1 },
      { ...deptNode, parentId: 1, sealUrl: 'dept-seal/2026/seal.png' }
    ])
    mocks.fetchDeptSealLogs.mockResolvedValue([
      {
        id: 1,
        action: 'UPLOAD',
        operatorName: '张伟',
        createTime: '2026-12-22T10:08:00'
      }
    ])
    const wrapper = mountPage()
    await flushPromises()
    await buttonIn(wrapper.findAll('tbody tr')[0], '维护用户')!.trigger('click')
    await flushPromises()

    const sealItem = wrapper.findAll('.oi-i').find((item) => item.text().includes('印章'))!
    await sealItem.find('.seal-text-link').trigger('click')
    await flushPromises()

    expect(wrapper.find('.seal-view-modal .modal-head').text()).toContain('单位印章 · 评审中心')
    expect(mocks.fetchDeptSeal).toHaveBeenCalledWith(3)
    expect(mocks.fetchDeptSealLogs).toHaveBeenCalledWith(3)
    const preview = wrapper.find('.seal-view-main img')
    expect(preview.exists()).toBe(true)
    expect(preview.attributes('src')).toBe('blob:seal')
    expect(wrapper.find('.seal-log-row').text()).toContain('12-22 10:08 · 张伟 · 上传')

    await findButton(wrapper, '维护印章')!.trigger('click')
    await flushPromises()

    expect(wrapper.find('.dept-seal-section').exists()).toBe(true)
    await findButton(wrapper, '移除')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.seal-st').text()).toContain('待移除')

    await findButton(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.deleteDeptSeal).toHaveBeenCalledWith(3)
  })

  it('机关部门表展示印章缩略图和查看入口', async () => {
    mocks.fetchDeptOverview.mockResolvedValue([
      {
        id: 1,
        parentId: 0,
        name: '省财政厅',
        deptType: 'ORG',
        status: 1,
        userCount: 0,
        totalUserCount: 1
      },
      {
        ...deptNode,
        parentId: 1,
        sealUrl: 'dept-seal/2026/seal.png'
      }
    ])
    const wrapper = mountPage()
    await flushPromises()

    const thumb = wrapper.find('.seal-thbox .seal-thumb img')
    expect(thumb.exists()).toBe(true)
    expect(thumb.attributes('src')).toBe('blob:seal')
    expect(wrapper.find('.seal-thbox').text()).toContain('查看')

    await wrapper.find('.seal-thbox .seal-text-link').trigger('click')
    await flushPromises()

    expect(wrapper.find('.seal-view-modal').exists()).toBe(true)
    expect(wrapper.find('.seal-meta').text()).toContain('340100-01')
  })

  it('账号总数超出每页条数时展示分页并可翻页', async () => {
    mocks.fetchUsers.mockResolvedValue({ records: users, total: 401 })
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.pager').exists()).toBe(true)
    expect(wrapper.find('.pager').text()).toContain('共 401 条')
    expect(wrapper.find('.pg-cur').text()).toBe('1 / 3')

    await findButton(wrapper, '下一页')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchUsers).toHaveBeenCalledTimes(2)
    expect(mocks.fetchUsers.mock.calls[1][0]).toMatchObject({ pageNum: 2, pageSize: 200 })
  })
})
