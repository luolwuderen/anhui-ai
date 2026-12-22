import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchSyncOverview: vi.fn(),
  fetchSyncLogs: vi.fn(),
  fetchSyncBatches: vi.fn(),
  pullSync: vi.fn(),
  pushSync: vi.fn(),
  retrySyncPush: vi.fn(),
  fetchSyncConfig: vi.fn(),
  saveSyncConfig: vi.fn(),
  testSyncConfig: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/sync', () => ({
  fetchSyncOverview: mocks.fetchSyncOverview,
  fetchSyncLogs: mocks.fetchSyncLogs,
  fetchSyncBatches: mocks.fetchSyncBatches,
  pullSync: mocks.pullSync,
  pushSync: mocks.pushSync,
  retrySyncPush: mocks.retrySyncPush,
  fetchSyncConfig: mocks.fetchSyncConfig,
  saveSyncConfig: mocks.saveSyncConfig,
  testSyncConfig: mocks.testSyncConfig
}))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import SyncLogPage from '@/views/sync/log.vue'

const overview = {
  cursors: [
    { bizType: 'PROJECT_REVIEW', cursorValue: '2026-11-12 16:30:00' },
    { bizType: 'REVIEW_RESULT', cursorValue: '2026-11-12 15:00:00' }
  ],
  pendingProjects: 3,
  pendingResults: 1,
  retryableResults: 2,
  lastInbound: { direction: 'INBOUND' },
  lastOutbound: { direction: 'OUTBOUND' }
}

const logs = [
  {
    id: 1,
    direction: 'INBOUND',
    bizType: 'PROJECT_REVIEW',
    triggerType: 'MANUAL',
    batchNo: 'IN-20261112-160000',
    status: 'SUCCESS',
    totalCount: 3,
    successCount: 3,
    failCount: 0,
    message: '抽取待评审项目 3 个',
    createTime: '2026-11-12T16:00:08',
    startTime: '2026-11-12T16:00:00',
    endTime: '2026-11-12T16:00:08'
  },
  {
    id: 2,
    direction: 'OUTBOUND',
    bizType: 'REVIEW_RESULT',
    triggerType: 'RETRY',
    batchNo: 'OUT-20261111-174500',
    status: 'PARTIAL',
    totalCount: 3,
    successCount: 2,
    failCount: 1,
    message: '1 个项目回传失败：上游接口超时',
    createTime: '2026-11-11T17:45:12'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchSyncOverview.mockResolvedValue(overview)
  mocks.fetchSyncLogs.mockResolvedValue({ records: logs, total: 2 })
  mocks.fetchSyncBatches.mockResolvedValue(['2026 年第三批次'])
  mocks.pullSync.mockResolvedValue({ message: '抽取待评审项目 3 个' })
  mocks.pushSync.mockResolvedValue({ message: '回传评审结果 1 个项目' })
  mocks.retrySyncPush.mockResolvedValue({ message: '重推失败评审结果 2 个，成功 2，失败 0' })
  mocks.fetchSyncConfig.mockResolvedValue({
    baseUrl: 'https://debt.example.com',
    authType: 'HMAC',
    appKey: 'ak-1',
    appSecretMasked: 'sk-****-1',
    appSecretConfigured: true,
    timeoutMs: 10000,
    batchSize: 50,
    enabled: true,
    remark: ''
  })
  mocks.saveSyncConfig.mockResolvedValue({ appSecretMasked: 'sk-****-2' })
  mocks.testSyncConfig.mockResolvedValue({ success: true, message: '连通正常，上游返回 3 条待评审项目' })
})

const mountPage = () =>
  mount(SyncLogPage, {
    global: {
      directives: { perm: () => undefined }
    }
  })

const buttonWithText = (wrapper: ReturnType<typeof mountPage>, text: string) =>
  wrapper.findAll('h3 .btn').find((button) => button.text() === text)!

describe('数据对接同步日志页', () => {
  it('展示水位、待同步数量与同步日志', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('中间库数据交换与结果回传')
    expect(wrapper.text()).toContain('一体化系统')
    expect(wrapper.text()).toContain('2026-11-12 16:30:00')
    expect(wrapper.text()).toContain('待抽取候选：3')
    expect(wrapper.text()).toContain('待回传结果：1')
    expect(wrapper.text()).toContain('失败待重推：2')
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.text()).toContain('中间库 → 智能审核')
    expect(wrapper.text()).toContain('部分成功')
  })

  it('从中间库同步后刷新概览与日志', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonWithText(wrapper, '从中间库同步').trigger('click')
    await flushPromises()

    expect(mocks.pullSync).toHaveBeenCalledTimes(1)
    expect(mocks.fetchSyncOverview).toHaveBeenCalledTimes(2)
    expect(mocks.fetchSyncLogs).toHaveBeenCalledTimes(2)
  })

  it('存在失败明细时可重推并刷新概览', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonWithText(wrapper, '重推失败').trigger('click')
    await flushPromises()

    expect(mocks.retrySyncPush).toHaveBeenCalledTimes(1)
    expect(mocks.fetchSyncOverview).toHaveBeenCalledTimes(2)
  })

  it('对接配置抽屉加载配置并可保存与测试连通性', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonWithText(wrapper, '对接配置').trigger('click')
    await flushPromises()

    expect(mocks.fetchSyncConfig).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('一体化对接配置')
    expect((wrapper.find('.cfg-input').element as HTMLInputElement).value).toBe('https://debt.example.com')

    await wrapper.findAll('.modal-foot .btn')[0].trigger('click')
    await flushPromises()
    expect(mocks.testSyncConfig).toHaveBeenCalledTimes(1)

    await wrapper.findAll('.modal-foot .btn')[1].trigger('click')
    await flushPromises()
    expect(mocks.saveSyncConfig).toHaveBeenCalledTimes(1)
  })

  it('查看日志打开明细弹窗', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('tbody tr')[1].find('a').trigger('click')

    expect(wrapper.find('.modal-mask').text()).toContain('OUT-20261111-174500')
    expect(wrapper.find('.modal-mask').text()).toContain('上游接口超时')
  })
})
