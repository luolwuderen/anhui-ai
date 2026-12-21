import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchReportStats: vi.fn(),
  fetchReports: vi.fn(),
  fetchReportDetail: vi.fn(),
  downloadReport: vi.fn(),
  archiveReport: vi.fn(),
  markReportCase: vi.fn(),
  fetchReportAnnotations: vi.fn(),
  addReportAnnotation: vi.fn(),
  deleteReportAnnotation: vi.fn(),
  fetchReportTemplates: vi.fn(),
  fetchReportTemplate: vi.fn(),
  createReportTemplate: vi.fn(),
  renameReportTemplate: vi.fn(),
  saveReportTemplate: vi.fn(),
  fetchReportTemplateVersions: vi.fn(),
  rollbackReportTemplate: vi.fn(),
  importReportTemplate: vi.fn(),
  toast: vi.fn(),
  confirm: vi.fn(),
  prompt: vi.fn(),
  alert: vi.fn()
}))

vi.mock('@/api/report', () => ({
  fetchReportStats: mocks.fetchReportStats,
  fetchReports: mocks.fetchReports,
  fetchReportDetail: mocks.fetchReportDetail,
  downloadReport: mocks.downloadReport,
  archiveReport: mocks.archiveReport,
  markReportCase: mocks.markReportCase,
  fetchReportAnnotations: mocks.fetchReportAnnotations,
  addReportAnnotation: mocks.addReportAnnotation,
  deleteReportAnnotation: mocks.deleteReportAnnotation,
  fetchReportTemplates: mocks.fetchReportTemplates,
  fetchReportTemplate: mocks.fetchReportTemplate,
  createReportTemplate: mocks.createReportTemplate,
  renameReportTemplate: mocks.renameReportTemplate,
  saveReportTemplate: mocks.saveReportTemplate,
  fetchReportTemplateVersions: mocks.fetchReportTemplateVersions,
  rollbackReportTemplate: mocks.rollbackReportTemplate,
  importReportTemplate: mocks.importReportTemplate
}))

vi.mock('@/api/system', () => ({
  fetchDicts: vi.fn().mockResolvedValue({
    report_status: [
      { code: 'DRAFT', name: '初稿', remark: 'amber' },
      { code: 'FINAL', name: '终稿', remark: 'green' },
      { code: 'ARCHIVED', name: '已归档', remark: 'gray' }
    ],
    report_conclusion: [
      { code: 'PASS', name: '通过', remark: 'green' },
      { code: 'FAIL', name: '不通过', remark: 'red' }
    ],
    report_case_mask: [
      { code: 'PROJ', name: '项目名称脱敏' },
      { code: 'ORG', name: '单位与统一社会信用代码脱敏' }
    ],
    report_field: [{ code: 'PROJECT_NAME', name: '项目名称' }],
    report_block: [{ code: 'ITEMS_TABLE', name: '审核明细表' }]
  })
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: vi.fn().mockResolvedValue([
    { id: 8, name: '典型案例库', type: '案例', description: '已归档典型案例', chunkCount: 480 }
  ])
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: mocks.confirm, prompt: mocks.prompt, alert: mocks.alert }
}))

import ReportList from '@/views/report/index.vue'
import ReportTemplate from '@/views/report/template.vue'

const reportRows = [
  {
    id: 1,
    reportNo: 'RPT-2026-0301',
    projectName: '城东产业园区基础设施建设项目',
    projectCode: 'CZB-2026-0301',
    conclusion: 'PASS',
    status: 'FINAL',
    caseFlag: 0,
    generatedTime: '2026-11-12T17:00:00',
    templateName: '标准版',
    templateVersion: 'V1.1'
  },
  {
    id: 2,
    reportNo: 'RPT-2026-0303',
    projectName: '第二污水处理厂扩容工程',
    projectCode: 'CZB-2026-0303',
    conclusion: 'FAIL',
    status: 'DRAFT',
    caseFlag: 0,
    generatedTime: '2026-11-12T15:50:00'
  },
  {
    id: 3,
    reportNo: 'RPT-2026-B2-010',
    projectName: '城区供水管网改造工程',
    projectCode: 'CZB-2026-B2-010',
    conclusion: 'PASS',
    status: 'ARCHIVED',
    caseFlag: 1,
    caseTitle: '城区供水管网改造工程审核研判案例',
    caseKbName: '典型案例库',
    generatedTime: '2026-10-30T16:20:00'
  }
]

beforeEach(() => {
  mocks.fetchReportStats.mockResolvedValue({ total: 3, draft: 1, finalized: 1, archived: 1, caseCount: 1 })
  mocks.fetchReports.mockResolvedValue({ total: 3, records: reportRows })
  mocks.fetchReportTemplate.mockResolvedValue({
    id: 1,
    name: '专项债券项目审核报告（标准版）',
    version: 'V1.0',
    contentHtml: '<h2>一、项目基本情况</h2>',
    configJson: '{}'
  })
  mocks.fetchReportTemplates.mockResolvedValue([
    { id: 1, name: '专项债券项目审核报告（标准版）', version: 'V1.0', updatedBy: '系统管理员' }
  ])
  mocks.saveReportTemplate.mockResolvedValue({
    id: 1,
    name: '专项债券项目审核报告（标准版）',
    version: 'V1.1',
    contentHtml: '<h2>一、项目基本情况</h2><p>补充</p>',
    configJson: '{}'
  })
  mocks.toast.mockReset()
  mocks.confirm.mockResolvedValue(true)
})

describe('项目审核报告列表', () => {
  it('加载统计卡与报告列表并按状态渲染标签', async () => {
    const wrapper = mount(ReportList)
    await flushPromises()

    expect(wrapper.text()).toContain('报告总数')
    expect(wrapper.text()).toContain('RPT-2026-0301')
    expect(wrapper.text()).toContain('第二污水处理厂扩容工程')
    expect(wrapper.findAll('.stat')[0].text()).toContain('3')
    expect(wrapper.findAll('tbody tr')).toHaveLength(3)
  })

  it('仅终稿展示归档操作，初稿点击标记案例给出提示', async () => {
    const wrapper = mount(ReportList)
    await flushPromises()

    const archiveLinks = wrapper.findAll('td.op a').filter((link) => link.text() === '归档')
    expect(archiveLinks).toHaveLength(1)

    const draftRow = wrapper.findAll('tbody tr')[1]
    const caseLink = draftRow.findAll('a').find((link) => link.text() === '标记案例')
    expect(caseLink).toBeTruthy()
    await caseLink!.trigger('click')
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('初稿报告不可标记典型案例'), 'warn')
  })

  it('按报告状态筛选后携带条件重新请求列表', async () => {
    const wrapper = mount(ReportList)
    await flushPromises()
    mocks.fetchReports.mockClear()

    const statusSelect = wrapper.findAll('.rpt-filters select')[1]
    await statusSelect.setValue('ARCHIVED')

    expect(mocks.fetchReports).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'ARCHIVED', pageNum: 1 })
    )
  })

  it('下载报告按 PDF 命名并提示水印与签章留痕', async () => {
    const downloaded: string[] = []
    globalThis.URL.createObjectURL = vi.fn(() => 'blob:report')
    globalThis.URL.revokeObjectURL = vi.fn()
    mocks.downloadReport.mockResolvedValue(new Blob(['pdf']))
    HTMLAnchorElement.prototype.click = vi.fn(function (this: HTMLAnchorElement) {
      downloaded.push(this.download)
    })

    const wrapper = mount(ReportList)
    await flushPromises()
    const downloadLink = wrapper.findAll('td.op a').find((link) => link.text() === '下载')
    await downloadLink!.trigger('click')
    await flushPromises()

    expect(mocks.downloadReport).toHaveBeenCalledWith(1)
    expect(downloaded[0]).toBe('RPT-2026-0301-城东产业园区基础设施建设项目-项目审核报告.pdf')
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('防伪水印'))
  })
})

describe('审核报告模板编辑器', () => {
  it('展示当前模板版本并从字典插入占位字段', async () => {
    document.execCommand = vi.fn()
    const wrapper = mount(ReportTemplate)
    await flushPromises()

    expect(wrapper.find('.tpl-cur').text()).toContain('V1.0')
    expect(wrapper.find('.tpl-item').text()).toContain('标准版')

    const fieldSelect = wrapper.find('select[title="插入项目信息字段占位"]')
    await fieldSelect.setValue('PROJECT_NAME')

    expect(document.execCommand).toHaveBeenCalledWith(
      'insertHTML',
      false,
      expect.stringContaining('data-field="PROJECT_NAME"')
    )
  })

  it('保存模板后版本号更新并刷新模板列表', async () => {
    const wrapper = mount(ReportTemplate)
    await flushPromises()

    const saveButton = wrapper.findAll('button').find((button) => button.text() === '保存模板')
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.saveReportTemplate).toHaveBeenCalledWith(
      1,
      expect.objectContaining({ contentHtml: expect.stringContaining('一、项目基本情况') })
    )
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('版本号更新为 V1.1'))
  })
})

describe('报告模板结论逻辑配置', () => {
  it('加载已配置规则并生成伪代码，停用规则不进入伪代码', async () => {
    mocks.fetchReportTemplate.mockResolvedValue({
      id: 1,
      name: '专项债券项目审核报告（标准版）',
      version: 'V1.1',
      contentHtml: '<h2>一、项目基本情况</h2>',
      configJson: JSON.stringify({
        font: 'FangSong',
        logic: [
          { on: 1, txt: '全部二级审核项结论均为「通过」→ 建议通过' },
          { on: 0, txt: '本息覆盖倍数 < 1.0 → 建议不通过' }
        ]
      })
    })
    const wrapper = mount(ReportTemplate)
    await flushPromises()

    const openBtn = wrapper.findAll('button').find((b) => b.text() === '结论逻辑')
    await openBtn!.trigger('click')

    expect(wrapper.find('.logic-drawer').exists()).toBe(true)
    const rows = wrapper.findAll('.logic-rule-row')
    expect(rows).toHaveLength(2)
    // 第二条停用，带 off 样式
    expect(rows[1].classes()).toContain('off')

    const codeText = wrapper.find('.logic-code').text()
    expect(codeText).toContain('IF 全部二级审核项结论均为「通过」')
    expect(codeText).toContain('THEN 总体结论 = "建议通过"')
    expect(codeText).toContain('ELSE 总体结论 = "人工复核评定"')
    // 停用规则不进入伪代码
    expect(codeText).not.toContain('本息覆盖倍数')
  })

  it('新增规则实时更新伪代码，保存时 configJson 携带 logic 数组', async () => {
    const detail = {
      id: 1,
      name: '专项债券项目审核报告（标准版）',
      version: 'V1.1',
      contentHtml: '<h2>一、项目基本情况</h2>',
      configJson: JSON.stringify({
        font: 'FangSong',
        logic: [{ on: 1, txt: '全部通过 → 建议通过' }]
      })
    }
    mocks.fetchReportTemplate.mockResolvedValue(detail)
    mocks.saveReportTemplate.mockResolvedValue({
      ...detail,
      version: 'V1.2',
      configJson: JSON.stringify({
        font: 'FangSong',
        logic: [
          { on: 1, txt: '全部通过 → 建议通过' },
          { on: 1, txt: '存在依据不足 → 依据不足（待复核）' }
        ]
      })
    })
    mocks.saveReportTemplate.mockClear()
    const wrapper = mount(ReportTemplate)
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text() === '结论逻辑')!.trigger('click')

    // 新增一条规则
    const addInput = wrapper.find('.logic-add input.logic-rule-input')
    await addInput.setValue('存在依据不足 → 依据不足（待复核）')
    await wrapper.find('.logic-add button').trigger('click')

    expect(wrapper.findAll('.logic-rule-row')).toHaveLength(2)
    expect(wrapper.find('.logic-code').text()).toContain('ELSE IF 存在依据不足')

    await wrapper.findAll('button').find((b) => b.text() === '保存配置')!.trigger('click')
    await flushPromises()

    expect(mocks.saveReportTemplate).toHaveBeenCalledTimes(1)
    const payload = mocks.saveReportTemplate.mock.calls[0][1] as { configJson: string }
    const saved = JSON.parse(payload.configJson)
    expect(Array.isArray(saved.logic)).toBe(true)
    expect(saved.logic).toHaveLength(2)
    expect(saved.logic[1]).toEqual({ on: 1, txt: '存在依据不足 → 依据不足（待复核）' })
    // 保留原有样式配置不丢失
    expect(saved.font).toBe('FangSong')
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('结论逻辑已保存'))
  })

  it('无规则时伪代码展示兜底分支', async () => {
    mocks.fetchReportTemplate.mockResolvedValue({
      id: 1,
      name: '专项债券项目审核报告（标准版）',
      version: 'V1.1',
      contentHtml: '<h2>一、项目基本情况</h2>',
      configJson: '{}'
    })
    const wrapper = mount(ReportTemplate)
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text() === '结论逻辑')!.trigger('click')

    expect(wrapper.find('.logic-empty').exists()).toBe(true)
    const codeText = wrapper.find('.logic-code').text()
    expect(codeText).toContain('未启用任何规则')
    expect(codeText).toContain('ELSE 总体结论 = "人工复核评定"')
  })
})
