import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchSecurityPolicy: vi.fn(),
  fetchPolicyVersions: vi.fn(),
  saveSecurityPolicy: vi.fn(),
  restorePolicyVersion: vi.fn(),
  fetchComplianceStats: vi.fn(),
  fetchCompliancePage: vi.fn(),
  updateCompliance: vi.fn(),
  downloadComplianceCsv: vi.fn(),
  fetchAcceptanceStats: vi.fn(),
  fetchAcceptancePage: vi.fn(),
  updateAcceptanceCase: vi.fn(),
  downloadAcceptanceCsv: vi.fn(),
  fetchMe: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
  info: vi.fn(),
  warning: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/security', () => ({
  fetchSecurityPolicy: mocks.fetchSecurityPolicy,
  fetchPolicyVersions: mocks.fetchPolicyVersions,
  saveSecurityPolicy: mocks.saveSecurityPolicy,
  restorePolicyVersion: mocks.restorePolicyVersion
}))

vi.mock('@/api/acceptance', () => ({
  fetchComplianceStats: mocks.fetchComplianceStats,
  fetchCompliancePage: mocks.fetchCompliancePage,
  updateCompliance: mocks.updateCompliance,
  downloadComplianceCsv: mocks.downloadComplianceCsv,
  fetchAcceptanceStats: mocks.fetchAcceptanceStats,
  fetchAcceptancePage: mocks.fetchAcceptancePage,
  updateAcceptanceCase: mocks.updateAcceptanceCase,
  downloadAcceptanceCsv: mocks.downloadAcceptanceCsv
}))

vi.mock('@/api/system', () => ({
  fetchDicts: vi.fn().mockResolvedValue({
    password_complexity: [{ code: 'THREE_OF_FOUR', name: '四类取三类', remark: '' }],
    login_mode: [{ code: 'SSO_AND_LOCAL', name: '统一身份认证 + 本地账号', remark: '' }],
    login_audit_scope: [{ code: 'ALL', name: '全部记录', remark: '' }],
    compliance_category: [{ code: 'BACKUP', name: '备份恢复', remark: '' }],
    compliance_result: [
      { code: 'PASS', name: '符合', remark: 'green' },
      { code: 'RISK', name: '存在风险', remark: 'amber' }
    ],
    compliance_level: [{ code: 'HIGH', name: '高', remark: 'red' }],
    rectify_status: [{ code: 'OPEN', name: '待整改', remark: 'red' }],
    acceptance_module: [{ code: 'ACCEPTANCE', name: '验收管理', remark: '' }],
    acceptance_result: [
      { code: 'PASS', name: '通过', remark: 'green' },
      { code: 'PENDING', name: '待执行', remark: 'gray' }
    ],
    defect_level: [{ code: 'P3', name: 'P3 中', remark: 'blue' }]
  }),
  fetchMe: mocks.fetchMe
}))

vi.mock('@/api/auth', () => ({
  fetchMe: mocks.fetchMe
}))

vi.mock('element-plus', () => ({
  ElMessage: {
    success: mocks.success,
    error: mocks.error,
    info: mocks.info,
    warning: mocks.warning
  },
  ElMessageBox: { confirm: mocks.confirm }
}))

import SecurityPolicy from '@/views/system/policy.vue'
import Compliance from '@/views/acceptance/compliance.vue'
import AcceptanceCases from '@/views/acceptance/cases.vue'

const policy = {
  id: 1,
  version: 1,
  passwordMinLength: 8,
  passwordComplexity: 'THREE_OF_FOUR',
  passwordExpireDays: 90,
  passwordHistoryCount: 2,
  forceChangeFirstLogin: 1,
  loginFailThreshold: 5,
  lockMinutes: 30,
  failResetMinutes: 1440,
  unlockReasonRequired: 1,
  captchaEnabled: 1,
  sessionIdleMinutes: 30,
  concurrentSessionLimit: 1,
  loginMode: 'SSO_AND_LOCAL',
  loginAuditScope: 'ALL',
  currentFlag: 1
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchSecurityPolicy.mockResolvedValue({ ...policy })
  mocks.saveSecurityPolicy.mockResolvedValue({ ...policy, version: 2 })
  mocks.fetchPolicyVersions.mockResolvedValue([
    { ...policy, version: 2, createTime: '2026-12-11 18:00:00', operator: 'secadmin', changeReason: '调整策略' },
    { ...policy, version: 1, createTime: '2026-12-01 09:00:00', operator: 'init', changeReason: '初始化默认策略', currentFlag: 0 }
  ])
  mocks.restorePolicyVersion.mockResolvedValue({ ...policy, version: 3 })
  mocks.confirm.mockResolvedValue('confirm')
  mocks.fetchComplianceStats.mockResolvedValue({
    total: 20, pass: 18, fail: 0, risk: 1, pending: 1, na: 0, rectified: 18, rate: 90
  })
  mocks.fetchCompliancePage.mockResolvedValue({
    total: 1,
    records: [
      {
        id: 8,
        clauseNo: 'BACKUP-01',
        category: 'BACKUP',
        requirement: '数据库每日备份并异地存放',
        result: 'RISK',
        level: 'HIGH',
        rectifyStatus: 'OPEN',
        owner: '运维管理员',
        evidence: '',
        updateTime: '2026-12-10 10:00:00'
      }
    ]
  })
  mocks.updateCompliance.mockResolvedValue({})
  mocks.fetchAcceptanceStats.mockResolvedValue({
    total: 18, pass: 15, fail: 0, blocked: 0, pending: 3, executed: 15, passRate: 100
  })
  mocks.fetchAcceptancePage.mockResolvedValue({
    total: 1,
    records: [
      {
        id: 16,
        caseNo: 'AC-016',
        module: 'ACCEPTANCE',
        name: '等保自查结论更新与导出',
        steps: '更新结论并导出',
        expected: '统计联动正确',
        result: 'PENDING',
        executor: '',
        executeTime: null,
        defectLevel: null,
        remark: '待验收演练执行'
      }
    ]
  })
  mocks.updateAcceptanceCase.mockResolvedValue({})
  mocks.fetchMe.mockResolvedValue({ user: { realName: '测试组' } })
})

function buttonByText(wrapper: any, text: string) {
  return wrapper.findAll('button').find((btn: any) => btn.text().includes(text))
}

describe('安全策略页', () => {
  it('加载当前策略并展示口令与登录锁定配置', async () => {
    const wrapper = mount(SecurityPolicy)
    await flushPromises()

    expect(mocks.fetchSecurityPolicy).toHaveBeenCalled()
    expect(wrapper.text()).toContain('口令策略')
    expect(wrapper.text()).toContain('登录与锁定策略')
    expect(wrapper.text()).toContain('会话与登录方式')
    expect((wrapper.find('input[type="number"]').element as HTMLInputElement).value).toBe('8')
  })

  it('保存策略时提交当前表单值并提示即时生效', async () => {
    const wrapper = mount(SecurityPolicy)
    await flushPromises()
    await wrapper.find('input[type="number"]').setValue('10')

    await buttonByText(wrapper, '保存策略')!.trigger('click')
    await flushPromises()

    expect(mocks.saveSecurityPolicy).toHaveBeenCalled()
    const payload = mocks.saveSecurityPolicy.mock.calls[0][0]
    expect(payload.passwordMinLength).toBe(10)
    expect(payload.changeReason).toContain('安全策略页面保存')
    expect(mocks.success).toHaveBeenCalledWith('安全策略已保存并即时生效')
  })

  it('历史版本弹窗展示版本并可恢复旧版本', async () => {
    const wrapper = mount(SecurityPolicy)
    await flushPromises()

    await buttonByText(wrapper, '历史版本')!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('V2')
    expect(wrapper.text()).toContain('初始化默认策略')

    await wrapper.findAll('.pol-tb a').find((link: any) => link.text() === '恢复')!.trigger('click')
    await flushPromises()

    expect(mocks.confirm).toHaveBeenCalled()
    expect(mocks.restorePolicyVersion).toHaveBeenCalledWith(1)
    expect(mocks.success).toHaveBeenCalled()
  })
})

describe('等保自查页', () => {
  it('展示统计、条款列表与分类结论标签', async () => {
    const wrapper = mount(Compliance)
    await flushPromises()

    expect(wrapper.text()).toContain('条款总数')
    expect(wrapper.text()).toContain('BACKUP-01')
    expect(wrapper.text()).toContain('备份恢复')
    expect(wrapper.text()).toContain('存在风险')
    expect(wrapper.text()).toContain('90%')
  })

  it('更新自查结论后刷新列表并提示成功', async () => {
    const wrapper = mount(Compliance)
    await flushPromises()

    await wrapper.find('.ac-tb a').trigger('click')
    await flushPromises()
    await wrapper.find('.modal-body select').setValue('PASS')
    await buttonByText(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateCompliance).toHaveBeenCalledWith(8, expect.objectContaining({ result: 'PASS' }))
    expect(mocks.success).toHaveBeenCalledWith('自查结论已更新')
    expect(mocks.fetchComplianceStats).toHaveBeenCalledTimes(2)
  })

  it('导出自查表调用下载接口', async () => {
    const blob = new Blob(['csv'])
    mocks.downloadComplianceCsv.mockResolvedValue(blob)
    const createObjectURL = vi.fn(() => 'blob:mock')
    const revokeObjectURL = vi.fn()
    vi.stubGlobal('URL', { ...URL, createObjectURL, revokeObjectURL })
    const wrapper = mount(Compliance)
    await flushPromises()

    await buttonByText(wrapper, '导出自查表')!.trigger('click')
    await flushPromises()

    expect(mocks.downloadComplianceCsv).toHaveBeenCalled()
    vi.unstubAllGlobals()
  })
})

describe('验收用例页', () => {
  it('展示统计与用例列表，登记执行结果后刷新', async () => {
    const wrapper = mount(AcceptanceCases)
    await flushPromises()

    expect(wrapper.text()).toContain('用例总数')
    expect(wrapper.text()).toContain('AC-016')
    expect(wrapper.text()).toContain('待执行')

    await wrapper.find('.ac-tb a').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('执行验收用例')
    expect(wrapper.find('input[placeholder="请输入执行人"]').exists()).toBe(true)

    await buttonByText(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.updateAcceptanceCase).toHaveBeenCalledWith(
      16,
      expect.objectContaining({ result: 'PASS', executor: '测试组' })
    )
    expect(mocks.success).toHaveBeenCalledWith('验收用例执行结果已登记')
  })
})
