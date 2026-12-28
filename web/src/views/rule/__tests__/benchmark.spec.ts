import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import BenchmarkPage from '../benchmark.vue'

const mocks = vi.hoisted(() => ({
  fetchPage: vi.fn(),
  save: vi.fn(),
  remove: vi.fn(),
  fetchDicts: vi.fn(),
  confirm: vi.fn().mockResolvedValue(true)
}))

vi.mock('@/api/revenueBenchmark', () => ({
  fetchRevenueBenchmarks: mocks.fetchPage,
  saveRevenueBenchmark: mocks.save,
  deleteRevenueBenchmark: mocks.remove
}))

vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: mocks.confirm }
}))

const directive = { mounted() {}, updated() {} }

describe('收入基准维护页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.fetchDicts.mockResolvedValue({
      revenue_income_type: [{ code: 'TUITION', name: '学费收入' }],
      revenue_benchmark_status: [
        { code: 'PENDING_DATA', name: '待采集' },
        { code: 'ENABLED', name: '已启用' }
      ]
    })
    mocks.fetchPage.mockResolvedValue({
      records: [
        {
          id: 1,
          incomeType: 'TUITION',
          regionCode: 'ALL',
          regionName: '通用基准',
          priceUpperLimit: 600,
          status: 'ENABLED',
          sourceName: '省收费目录',
          effectiveDate: '2026-01-01'
        }
      ],
      total: 1
    })
    mocks.save.mockResolvedValue({ id: 1 })
  })

  it('展示收入类型中文名、阈值、来源和状态', async () => {
    const wrapper = mount(BenchmarkPage, {
      global: { directives: { perm: directive } }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('学费收入')
    expect(wrapper.text()).toContain('单价上限 600')
    expect(wrapper.text()).toContain('省收费目录')
    expect(wrapper.text()).toContain('已启用')
  })

  it('编辑基准并保存', async () => {
    const wrapper = mount(BenchmarkPage, {
      global: { directives: { perm: directive } }
    })
    await flushPromises()

    await wrapper.findAll('a').find((a) => a.text() === '编辑')!.trigger('click')
    const sourceInput = wrapper.find('.bm-modal input[placeholder*="收费目录"]')
    await sourceInput.setValue('最新收费目录')
    await wrapper.findAll('.bm-modal-ft button').find((b) => b.text() === '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.save).toHaveBeenCalledWith(expect.objectContaining({
      id: 1,
      incomeType: 'TUITION',
      sourceName: '最新收费目录'
    }))
    expect(mocks.fetchPage).toHaveBeenCalledTimes(2)
  })

  it('新增时未选择收入类型会拦截保存', async () => {
    const wrapper = mount(BenchmarkPage, {
      global: { directives: { perm: directive } }
    })
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text().includes('新增地区/维度基准'))!.trigger('click')
    await wrapper.findAll('.bm-modal-ft button').find((b) => b.text() === '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.save).not.toHaveBeenCalled()
  })
})
