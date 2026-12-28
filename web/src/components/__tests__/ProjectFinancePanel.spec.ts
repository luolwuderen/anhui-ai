import { describe, expect, it, vi, beforeEach } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ProjectFinancePanel from '../ProjectFinancePanel.vue'

const mocks = vi.hoisted(() => ({
  fetchFinance: vi.fn(),
  saveBudget: vi.fn(),
  deleteBudget: vi.fn(),
  saveRevenue: vi.fn(),
  deleteRevenue: vi.fn(),
  fetchDicts: vi.fn()
}))

vi.mock('@/api/projectFinance', () => ({
  fetchProjectFinance: mocks.fetchFinance,
  saveProjectBudget: mocks.saveBudget,
  deleteProjectBudget: mocks.deleteBudget,
  saveProjectRevenue: mocks.saveRevenue,
  deleteProjectRevenue: mocks.deleteRevenue
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: vi.fn().mockResolvedValue(true) }
}))

const globalDirectives = {
  perm: { mounted() {}, updated() {} }
}

describe('ProjectFinancePanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchDicts.mockResolvedValue({
      revenue_income_type: [{ code: 'TUITION', name: '学费收入' }],
      revenue_pricing_basis: [{ code: 'OFFICIAL_PRICE', name: '官方定价/收费目录' }],
      revenue_special_status: [
        { code: '1', name: '已取得且相符' },
        { code: '0', name: '缺失或不符' }
      ]
    })
    mocks.fetchFinance.mockResolvedValue({
      budgets: [
        { id: 11, budgetYear: '2026', operatingIncome: 1200, coverageRatio: 1.35 }
      ],
      revenues: [
        {
          id: 21,
          incomeType: 'TUITION',
          incomeYear: '2026',
          annualIncome: 800,
          pricingBasisType: 'OFFICIAL_PRICE',
          specialApprovalStatus: 1
        }
      ]
    })
    mocks.saveBudget.mockResolvedValue({ id: 12 })
    mocks.saveRevenue.mockResolvedValue({ id: 22 })
  })

  it('渲染预算、23 类收入字典名称和专项证明状态', async () => {
    const wrapper = mount(ProjectFinancePanel, {
      props: { projectId: 7 },
      global: { directives: globalDirectives }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('2026')
    expect(wrapper.text()).toContain('1,200')
    expect(wrapper.text()).toContain('学费收入')
    expect(wrapper.text()).toContain('官方定价/收费目录')
    expect(wrapper.text()).toContain('已取得且相符')
  })

  it('可新增预算年度并保存结构化字段', async () => {
    const wrapper = mount(ProjectFinancePanel, {
      props: { projectId: 7 },
      global: { directives: globalDirectives }
    })
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text().includes('新增预算年度'))!.trigger('click')
    const yearInput = wrapper.find('.fin-modal input[placeholder="2026"]')
    await yearInput.setValue('2027')
    const incomeInputs = wrapper.findAll('.fin-grid input[type="number"]')
    await incomeInputs[0].setValue('1350.5')

    await wrapper.findAll('.fin-modal-ft button').find((b) => b.text() === '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.saveBudget).toHaveBeenCalledWith(7, expect.objectContaining({
      budgetYear: '2027',
      operatingIncome: 1350.5
    }))
    expect(mocks.fetchFinance).toHaveBeenCalledTimes(2)
  })

  it('可新增收入明细并提交收入类型、年度和定价依据', async () => {
    const wrapper = mount(ProjectFinancePanel, {
      props: { projectId: 7 },
      global: { directives: globalDirectives }
    })
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text().includes('新增收入明细'))!.trigger('click')
    const yearInput = wrapper.find('.fin-modal input[placeholder="2026"]')
    await yearInput.setValue('2027')
    await wrapper.find('.fin-modal select').setValue('TUITION')

    await wrapper.findAll('.fin-modal-ft button').find((b) => b.text() === '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.saveRevenue).toHaveBeenCalledWith(7, expect.objectContaining({
      incomeType: 'TUITION',
      incomeYear: '2027'
    }))
  })
})
