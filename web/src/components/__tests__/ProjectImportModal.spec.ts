import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchProjectCandidates: vi.fn(),
  importProjectRows: vi.fn(),
  parseProjectExcel: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/project', () => ({
  fetchProjectCandidates: mocks.fetchProjectCandidates,
  importProjectRows: mocks.importProjectRows,
  parseProjectExcel: mocks.parseProjectExcel
}))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import ProjectImportModal from '@/components/ProjectImportModal.vue'

const candidates = [
  {
    projectCode: '3401002026009',
    projectName: '片区路网改造工程',
    region: '市本级',
    batch: '发行申报·2026年第4批次',
    unit: '市交通局',
    projectType: '市政基础设施',
    fundField: '交通基础设施领域',
    applyAmount: 33000
  },
  {
    projectCode: '3401002026010',
    projectName: '农产品冷链物流园',
    unit: '市农业农村局',
    applyAmount: 19800
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchProjectCandidates.mockResolvedValue(candidates)
  mocks.importProjectRows.mockResolvedValue({ imported: 1, skipped: 0 })
})

describe('批量导入项目弹窗', () => {
  it('展示债务模块待评审项目并按其导入', async () => {
    const wrapper = mount(ProjectImportModal)
    await flushPromises()

    expect(mocks.fetchProjectCandidates).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('.check-row')).toHaveLength(2)
    expect(wrapper.text()).toContain('片区路网改造工程')

    await wrapper.findAll('.check-row input')[0].setValue(true)
    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.importProjectRows).toHaveBeenCalledWith('DEBT', [
      expect.objectContaining({ projectCode: '3401002026009', applyAmount: 33000 })
    ])
    expect(wrapper.emitted('imported')).toHaveLength(1)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('解析 Excel 清单后按勾选行导入并标记校验不通过行', async () => {
    mocks.parseProjectExcel.mockResolvedValue([
      {
        projectCode: '3401002026009',
        projectName: '片区路网改造工程',
        unit: '市交通局',
        applyAmount: 33000,
        valid: true
      },
      {
        projectCode: '3401002026012',
        projectName: '缺少金额项目',
        unit: '市教育局',
        valid: false,
        reason: '缺少必填列：申请金额'
      }
    ])
    const wrapper = mount(ProjectImportModal)
    await flushPromises()

    await wrapper.find('select').setValue('EXCEL')
    const input = wrapper.find('input[type="file"]')
    const file = new File(['demo'], 'projects.csv', { type: 'text/csv' })
    Object.defineProperty(input.element, 'files', { value: [file] })
    await input.trigger('change')
    await flushPromises()

    expect(mocks.parseProjectExcel).toHaveBeenCalledWith(file)
    expect(wrapper.text()).toContain('缺少必填列：申请金额')
    expect(wrapper.findAll('.yh-tb tbody tr')).toHaveLength(2)

    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.importProjectRows).toHaveBeenCalledWith('EXCEL', [
      expect.objectContaining({ projectCode: '3401002026009' })
    ])
  })
})
