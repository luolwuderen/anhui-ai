import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchProjectArchive: vi.fn(),
  fetchProjectFinance: vi.fn(),
  fetchDicts: vi.fn()
}))

vi.mock('@/api/project', () => ({
  fetchProjectArchive: mocks.fetchProjectArchive
}))

vi.mock('@/api/projectFinance', () => ({
  fetchProjectFinance: mocks.fetchProjectFinance,
  saveProjectBudget: vi.fn(),
  deleteProjectBudget: vi.fn(),
  saveProjectRevenue: vi.fn(),
  deleteProjectRevenue: vi.fn()
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))

import ProjectArchiveModal from '@/components/ProjectArchiveModal.vue'

const archive = {
  id: 1,
  projectName: '城东区产业园区基础设施建设项目',
  projectCode: '3401002026001',
  region: '城东区',
  unit: '城东开发区管委会',
  dept: '市发展和改革委员会',
  projectType: '园区基础设施',
  fundField: '产业园区基础设施领域',
  investAmount: 45300,
  applyAmount: 28500,
  bondTerm: '20 年（含建设期 2 年）',
  buildStatus: '在建',
  startDate: '2025-06',
  annualCost: '年均运营成本 1,680 万元',
  coverage: '1.26（高于监管参考线 1.2）',
  approvals: [
    { id: 1, itemName: '项目立项批复', docNo: '城发改审〔2025〕28 号', itemDate: '2025-03-12', status: '已上传' },
    { id: 2, itemName: '建设用地规划许可证', docNo: '—', itemDate: '—', status: '未上传' }
  ],
  incomes: [{ id: 1, year: '2026', sourceName: '厂房租金', amountText: '3,120 万元' }],
  declares: [{ id: 1, itemLabel: '本次申请金额', itemValue: '28,500 万元' }],
  records: [{ id: 1, occurredAt: '2026-11-05 09:12', content: '申报单位提交申报材料', tagColor: 'green', tagText: '已提交' }],
  files: [{ id: 1, fileName: '项目实施方案.pdf', fileSize: '2.8 MB', requiredFlag: 1 }]
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchProjectArchive.mockResolvedValue(archive)
  mocks.fetchProjectFinance.mockResolvedValue({ budgets: [], revenues: [] })
  mocks.fetchDicts.mockResolvedValue({})
})

const globalDirectives = { perm: { mounted() {}, updated() {} } }

describe('项目一户式弹窗', () => {
  it('按五个页签展示基本信息', async () => {
    const wrapper = mount(ProjectArchiveModal, {
      props: { projectId: 1 },
      global: { directives: globalDirectives }
    })
    await flushPromises()

    expect(mocks.fetchProjectArchive).toHaveBeenCalledWith(1)
    expect(wrapper.find('.modal-head').text()).toContain('城东区产业园区基础设施建设项目')
    expect(wrapper.findAll('.tabs .tab').map((item) => item.text())).toEqual([
      '基本信息',
      '前期准备',
      '收支预算',
      '本次申报',
      '附件（1）'
    ])
    expect(wrapper.find('.yh-pane').text()).toContain('市发展和改革委员会')
    expect(wrapper.find('.yh-pane').text()).toContain('45,300 万元')
  })

  it('切换页签展示手续、收支与附件', async () => {
    const wrapper = mount(ProjectArchiveModal, {
      props: { projectId: 1 },
      global: { directives: globalDirectives }
    })
    await flushPromises()

    await wrapper.findAll('.tabs .tab')[1].trigger('click')
    expect(wrapper.find('.yh-pane').text()).toContain('项目立项批复')
    expect(wrapper.find('.yh-pane').text()).toContain('建设用地规划许可证')

    await wrapper.findAll('.tabs .tab')[2].trigger('click')
    await flushPromises()
    expect(wrapper.find('.yh-pane').text()).toContain('厂房租金')
    expect(wrapper.find('.yh-pane').text()).toContain('1.26')

    await wrapper.findAll('.tabs .tab')[4].trigger('click')
    expect(wrapper.find('.yh-pane').text()).toContain('项目实施方案.pdf')
    expect(wrapper.findAll('.attach')).toHaveLength(1)
  })
})
