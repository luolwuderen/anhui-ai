import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, type Pinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  fetchReviewTasks: vi.fn(),
  fetchReviewProjects: vi.fn(),
  fetchReviewDetail: vi.fn(),
  fetchReviewReport: vi.fn(),
  confirmReviewItem: vi.fn(),
  submitReview: vi.fn(),
  batchReview: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/review', () => ({
  fetchReviewTasks: mocks.fetchReviewTasks,
  fetchReviewProjects: mocks.fetchReviewProjects,
  fetchReviewDetail: mocks.fetchReviewDetail,
  fetchReviewReport: mocks.fetchReviewReport,
  confirmReviewItem: mocks.confirmReviewItem,
  submitReview: mocks.submitReview,
  batchReview: mocks.batchReview
}))
vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))
vi.mock('@/utils/feedback', () => ({
  toast: mocks.toast
}))

import ReviewWorkbench from '@/views/review/workbench.vue'
import { permission } from '@/directives/permission'
import { useUserStore } from '@/stores/user'

const tasks = [
  {
    taskId: 2,
    taskName: '2026年首批自审自发试点项目评审',
    runId: 7,
    roundNo: 2,
    totalCount: 4,
    pendingCount: 2,
    doingCount: 1,
    doneCount: 1
  }
]

const projectRows = [
  {
    runProjectId: 31,
    runId: 7,
    taskId: 2,
    taskName: '2026年首批自审自发试点项目评审',
    projectId: 4,
    projectCode: '3401002026004',
    projectName: '城东产业园区基础设施建设项目',
    unit: '城东开发区管委会',
    applyAmount: 28500,
    status: 'PASS',
    riskLevel: 'LOW',
    reviewStatus: 'PENDING',
    itemTotal: 4,
    confirmedCount: 0,
    reviewResult: null,
    reviewerName: null,
    reviewTime: null
  },
  {
    runProjectId: 32,
    runId: 7,
    taskId: 2,
    taskName: '2026年首批自审自发试点项目评审',
    projectId: 5,
    projectCode: '3401002026005',
    projectName: '第二污水处理厂扩容工程',
    unit: '城西水务集团',
    applyAmount: 31500,
    status: 'FAIL',
    riskLevel: 'HIGH',
    reviewStatus: 'PENDING',
    itemTotal: 4,
    confirmedCount: 0,
    reviewResult: null,
    reviewerName: null,
    reviewTime: null
  }
]

const detail = {
  project: {
    runProjectId: 31,
    runId: 7,
    taskId: 2,
    taskName: '2026年首批自审自发试点项目评审',
    projectId: 4,
    projectCode: '3401002026004',
    projectName: '城东产业园区基础设施建设项目',
    unit: '城东开发区管委会',
    applyAmount: 28500,
    status: 'PASS',
    riskLevel: 'LOW',
    reviewStatus: 'PENDING',
    itemTotal: 2,
    confirmedCount: 0,
    reviewResult: null,
    reviewerName: null,
    reviewTime: null
  },
  items: [
    {
      id: 101,
      dim: '文本内一致性：一案两书关键要素同文一致性',
      ruleCode: 'R-2026-062',
      ruleDesc: '一案两书关键要素在两个及以上文本中取值一致。',
      riskLevel: 'LOW',
      conclusion: 'PASS',
      basis: '经比对三处关键要素取值一致。',
      hint: 'AI 仅输出规则执行结果与依据摘要。',
      summary: '规则 R-2026-062 执行完成，结论为「PASS」。',
      locationFile: '项目实施方案.pdf',
      locationField: '第 3 页 · 项目概况',
      confirmResult: null,
      confirmOpinion: null,
      confirmed: false,
      sort: 1
    },
    {
      id: 102,
      dim: '财务合理性：本息覆盖倍数测算',
      ruleCode: 'R-2026-071',
      ruleDesc: '本息覆盖倍数不低于 1.2。',
      riskLevel: 'HIGH',
      conclusion: 'FAIL',
      basis: '覆盖倍数低于阈值。',
      hint: '需人工核验收益测算口径。',
      summary: '规则 R-2026-071 执行完成，结论为「FAIL」。',
      locationFile: '财务评价报告.pdf',
      locationField: '第 12 页 · 覆盖倍数',
      confirmResult: null,
      confirmOpinion: null,
      confirmed: false,
      sort: 2
    }
  ],
  conclusionElems: [
    { code: 'BASIS', name: '判定依据', elemType: 'TEXT' },
    { code: 'LOC', name: '问题定位', elemType: 'TEXT' },
    { code: 'HINT', name: '规则提示信息', elemType: 'TEXT' },
    { code: 'SUMMARY', name: 'AI 分析摘要', elemType: 'TEXT' }
  ],
  trail: [{ time: '2026-12-10 14:03:00', text: 'AI 辅审完成：建议通过 1 项 / 建议不通过 1 项' }]
}

let pinia: Pinia

async function mountWorkbench(): Promise<VueWrapper> {
  const wrapper = mount(ReviewWorkbench, {
    global: { plugins: [pinia], directives: { perm: permission } }
  })
  await flushPromises()
  return wrapper
}

function tabTexts(wrapper: VueWrapper) {
  return wrapper.findAll('.tabs .tab').map((item) => item.text())
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().perms = ['review:workbench', 'review:handle', 'review:batch']
  mocks.fetchReviewTasks.mockResolvedValue(tasks)
  mocks.fetchReviewProjects.mockResolvedValue({ records: projectRows, total: projectRows.length })
  mocks.fetchReviewDetail.mockResolvedValue(detail)
  mocks.fetchReviewReport.mockResolvedValue({
    report: {
      id: 21,
      reportNo: 'RPT-3401002026011',
      status: 'DRAFT',
      generatedTime: '2026-12-23T10:20:00'
    },
    contentHtml: '<section class="report-paper"><h1>审核报告正文</h1></section>',
    generatedTime: '2026-12-23T10:20:00'
  })
  mocks.confirmReviewItem.mockResolvedValue(detail)
  mocks.submitReview.mockResolvedValue(undefined)
  mocks.batchReview.mockResolvedValue(2)
  mocks.fetchDicts.mockResolvedValue({
    task_review_status: [
      { code: 'PENDING', name: '未复核' },
      { code: 'DOING', name: '复核中' },
      { code: 'DONE', name: '已复核' }
    ],
    task_audit_result: [
      { code: 'PASS', name: '建议通过' },
      { code: 'FAIL', name: '建议不通过' },
      { code: 'INSUFFICIENT', name: '依据不足' }
    ],
    task_review_result: [
      { code: 'PASS', name: '通过' },
      { code: 'FAIL', name: '不通过' },
      { code: 'INSUFFICIENT', name: '依据不足' }
    ],
    review_risk_level: [
      { code: 'LOW', name: '低风险' },
      { code: 'MID', name: '中风险' },
      { code: 'HIGH', name: '高风险' }
    ],
    alloc_flow_status: [
      { code: 'PROVINCE_REPORTED', name: '已上报省厅' },
      { code: 'RETURNED', name: '已退回' }
    ],
    alloc_flow_node: [
      { code: 'PROVINCE_REPORTED', name: '已上报省厅' },
      { code: 'RETURN_COUNTY', name: '退回区县（同步中间库）' },
      { code: 'RETURN_CITY', name: '退回地市' },
      { code: 'REVIEW_DONE', name: '审核完成' }
    ],
    report_status: [
      { code: 'DRAFT', name: '初稿' },
      { code: 'FINAL', name: '终稿' },
      { code: 'ARCHIVED', name: '已归档' }
    ]
  })
})

describe('人工复核工作台（原型布局）', () => {
  it('任务下拉与页签数量来自复核进度与字典', async () => {
    const wrapper = await mountWorkbench()

    expect(mocks.fetchDicts).toHaveBeenCalledWith([
      'task_review_status',
      'task_audit_result',
      'task_review_result',
      'review_risk_level',
      'alloc_flow_status',
      'alloc_flow_node',
      'report_status'
    ])
    expect(wrapper.find('.rv-tb-t').text()).toBe('项目清单')
    expect(wrapper.find('.rv-task-sel').findAll('option').map((item) => item.text())).toEqual([
      '2026年首批自审自发试点项目评审'
    ])
    expect(tabTexts(wrapper)).toEqual(['未复核（2）', '复核中（1）', '已复核（1）'])
    expect(wrapper.find('.rv-tb-c').text()).toBe('共 2 个项目')
  })

  it('项目清单按原型列渲染，结论与风险等级使用字典', async () => {
    const wrapper = await mountWorkbench()

    const headers = wrapper.findAll('thead th').map((item) => item.text())
    expect(headers).toContain('项目名称')
    expect(headers).toContain('AI 建议结论')
    expect(headers).toContain('风险等级')
    expect(headers).toContain('申请金额（万元）')

    const first = wrapper.findAll('tbody tr')[0]
    expect(first.text()).toContain('城东产业园区基础设施建设项目')
    expect(first.text()).toContain('3401002026004')
    expect(first.text()).toContain('建议通过')
    expect(first.text()).toContain('低风险')
    expect(first.text()).toContain('28,500')
  })

  it('切换页签以复核阶段请求项目清单', async () => {
    const wrapper = await mountWorkbench()

    await wrapper.findAll('.tabs .tab')[2].trigger('click')
    await flushPromises()

    expect(mocks.fetchReviewProjects).toHaveBeenLastCalledWith(
      expect.objectContaining({ runId: 7, stage: 'DONE', pageNum: 1 })
    )
  })

  it('勾选项目后可发起一键复核并回传整体结论', async () => {
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].find('input[type="checkbox"]').trigger('click')
    expect(wrapper.find('.rv-bulk').text()).toContain('已选 1 项')

    await wrapper.find('.rv-bulk button').trigger('click')
    expect(wrapper.find('.modal.wide .modal-head').text()).toContain('一键复核 · 已选 1 个项目')
    expect(wrapper.find('.rbb-tb tbody').text()).toContain('城东产业园区基础设施建设项目')

    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()

    expect(mocks.batchReview).toHaveBeenCalledWith({
      items: [{ runProjectId: 31, result: 'PASS', opinion: '' }],
      opinion: ''
    })
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('一键复核完成'))
  })

  it('复核弹框展示审核项规则、依据与确认进度', async () => {
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    expect(mocks.fetchReviewDetail).toHaveBeenCalledWith(31)
    expect(wrapper.find('.rvd-hd').text()).toContain('人工复核确认')
    expect(wrapper.find('.rv-h1').text()).toContain('城东产业园区基础设施建设项目')
    expect(wrapper.find('.rv-frac').text()).toBe('0/2')
    expect(wrapper.find('.review-item').text()).toContain('⚖ 评审规则：')
    expect(wrapper.findAll('.review-item')).toHaveLength(2)
    expect(wrapper.findAll('.review-item')[1].text()).toContain('本息覆盖倍数')
    const labels = wrapper.findAll('.review-item')[0].findAll('.ce-grid .ce-lb').map((node) => node.text())
    expect(labels).toEqual(['评审结论', '风险等级', '判定依据', '问题定位', '规则提示信息', 'AI 分析摘要'])
  })

  it('停用的结论要素不在复核详情中渲染，名称取配置', async () => {
    mocks.fetchReviewDetail.mockResolvedValueOnce({
      ...detail,
      conclusionElems: [
        { code: 'BASIS', name: '自定义判定依据', elemType: 'TEXT' },
        { code: 'LOC', name: '问题定位', elemType: 'TEXT' }
      ]
    })
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    const firstItem = wrapper.findAll('.review-item')[0]
    const labels = firstItem.findAll('.ce-grid .ce-lb').map((node) => node.text())
    expect(labels).toEqual(['评审结论', '风险等级', '自定义判定依据', '问题定位'])
    expect(firstItem.text()).toContain('经比对三处关键要素取值一致。')
    expect(firstItem.text()).not.toContain('AI 仅输出规则执行结果与依据摘要。')
    expect(firstItem.text()).not.toContain('规则 R-2026-062 执行完成')
  })

  it('复核弹框内可预览该项目的真实审核报告', async () => {
    const wrapper = await mountWorkbench()
    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    await wrapper.find('.rv-report-preview-btn').trigger('click')
    await flushPromises()

    expect(mocks.fetchReviewReport).toHaveBeenCalledWith(31)
    expect(wrapper.find('.rv-report-drawer').exists()).toBe(true)
    expect(wrapper.find('.rv-report-sub').text()).toContain('RPT-3401002026011')
    expect(wrapper.find('.rv-report-sub').text()).toContain('初稿')
    expect(wrapper.find('.rv-report-content').html()).toContain('审核报告正文')
  })

  it('报告尚不存在时关闭预览遮罩，错误提示交由请求拦截器', async () => {
    mocks.fetchReviewReport.mockRejectedValueOnce(new Error('该复核项目尚未生成审核报告'))
    const wrapper = await mountWorkbench()
    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    await wrapper.find('.rv-report-preview-btn').trigger('click')
    await flushPromises()

    expect(wrapper.find('.rv-report-drawer').exists()).toBe(false)
  })

  it('确认审核项后调用接口并沉淀确认意见', async () => {
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    await wrapper.find('.rv-rule-ops .btn').trigger('click')
    const textarea = wrapper.find('.opinion-box textarea')
    expect(textarea.exists()).toBe(true)
    await textarea.setValue('核对底稿一致，确认 AI 结论')

    await wrapper.find('.opinion-box .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.confirmReviewItem).toHaveBeenCalledWith(31, 101, {
      result: 'PASS',
      opinion: '核对底稿一致，确认 AI 结论'
    })
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('审核项已确认'))
  })

  it('全部审核项确认后录入整体结论并提交归档', async () => {
    mocks.fetchReviewDetail.mockResolvedValue({
      ...detail,
      project: { ...detail.project, reviewStatus: 'DOING' },
      items: detail.items.map((item) => ({
        ...item,
        confirmed: true,
        confirmResult: item.conclusion,
        confirmOpinion: '同意 AI 结论'
      }))
    })
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()

    const primary = wrapper.findAll('.rv-prog .btn.primary')[0]
    expect(primary.text()).toBe('提交整体结论')
    await primary.trigger('click')

    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.submitReview).toHaveBeenCalledWith(31, { result: 'PASS', opinion: '' })
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('已转入「已复核」归档'))
  })

  it('AI 结论为依据不足时整体结论默认选择依据不足并提交', async () => {
    mocks.fetchReviewDetail.mockResolvedValue({
      ...detail,
      project: {
        ...detail.project,
        status: 'INSUFFICIENT',
        reviewStatus: 'DOING'
      },
      items: detail.items.map((item) => ({
        ...item,
        conclusion: 'INSUFFICIENT',
        confirmed: true,
        confirmResult: 'INSUFFICIENT',
        confirmOpinion: '同意 AI 结论'
      }))
    })
    const wrapper = await mountWorkbench()

    await wrapper.findAll('tbody tr')[0].trigger('click')
    await flushPromises()
    await wrapper.findAll('.rv-prog .btn.primary')[0].trigger('click')
    await flushPromises()

    const finalModal = wrapper
      .findAll('.modal')
      .find((modal) => modal.text().includes('录入项目整体结论'))
    expect(finalModal).toBeTruthy()
    expect(finalModal!.text()).toContain('退回区县')
    const insufficientChip = finalModal!
      .findAll('.op-chip')
      .find((chip) => chip.text().includes('依据不足'))
    expect(insufficientChip?.exists()).toBe(true)
    expect(insufficientChip?.classes()).toContain('active')

    const opinion = finalModal!.find('textarea')
    await opinion.setValue('收益依据不足，退回补充')
    await finalModal!.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.submitReview).toHaveBeenCalledWith(31, {
      result: 'INSUFFICIENT',
      opinion: '收益依据不足，退回补充'
    })
  })

  it('未勾选项目时一键复核按钮不可用', async () => {
    const wrapper = await mountWorkbench()

    expect(wrapper.find('.rv-bulk button').attributes('disabled')).toBeDefined()
  })
})
