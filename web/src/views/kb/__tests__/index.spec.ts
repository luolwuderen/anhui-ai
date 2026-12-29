import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchKbLibs: vi.fn(),
  createKbLib: vi.fn(),
  fetchKbDocs: vi.fn(),
  uploadKbDoc: vi.fn(),
  indexKbDoc: vi.fn(),
  deleteKbDoc: vi.fn(),
  searchKb: vi.fn(),
  fetchSliceStrategy: vi.fn(),
  previewSlice: vi.fn(),
  reindexKbLib: vi.fn(),
  searchKbBatch: vi.fn(),
  fetchSearchCacheStats: vi.fn(),
  clearSearchCache: vi.fn(),
  fetchProjectMembers: vi.fn(),
  saveProjectMembers: vi.fn(),
  fetchMemberCandidates: vi.fn(),
  fetchProjects: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs,
  createKbLib: mocks.createKbLib,
  fetchKbDocs: mocks.fetchKbDocs,
  uploadKbDoc: mocks.uploadKbDoc,
  indexKbDoc: mocks.indexKbDoc,
  deleteKbDoc: mocks.deleteKbDoc,
  searchKb: mocks.searchKb,
  fetchSliceStrategy: mocks.fetchSliceStrategy,
  previewSlice: mocks.previewSlice,
  reindexKbLib: mocks.reindexKbLib,
  searchKbBatch: mocks.searchKbBatch,
  fetchSearchCacheStats: mocks.fetchSearchCacheStats,
  clearSearchCache: mocks.clearSearchCache
}))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))
vi.mock('@/api/project', () => ({
  fetchProjectMembers: mocks.fetchProjectMembers,
  saveProjectMembers: mocks.saveProjectMembers,
  fetchMemberCandidates: mocks.fetchMemberCandidates
}))
vi.mock('@/api/task', () => ({ fetchProjects: mocks.fetchProjects }))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: {} }) }))

import KbPage from '@/views/kb/index.vue'

const libs = [
  {
    id: 1,
    name: '专项债券政策法规库',
    type: '制度',
    status: 'ENABLED',
    description: '专项债券管理办法与监管政策',
    fileCount: 186,
    chunkCount: 8420
  },
  {
    id: 2,
    name: '财政评审标准库',
    type: '标准',
    status: 'ENABLED',
    fileCount: 74,
    chunkCount: 3260
  },
  {
    id: 3,
    name: '项目知识库',
    type: '项目',
    scope: 'GLOBAL',
    parentId: 0,
    status: 'ENABLED',
    fileCount: 54,
    chunkCount: 6600
  },
  {
    id: 4,
    name: '城东产业园区基础设施项目资料库',
    type: '项目',
    scope: 'PROJECT',
    parentId: 3,
    status: 'ENABLED',
    fileCount: 12,
    chunkCount: 1200
  },
  {
    id: 5,
    name: '典型案例库',
    type: '案例',
    scope: 'GLOBAL',
    parentId: 0,
    status: 'ENABLED',
    fileCount: 68,
    chunkCount: 2200
  }
]

const docs = [
  {
    id: 11,
    libId: 1,
    docName: '地方政府专项债券资金管理办法.pdf',
    fileType: 'PDF',
    fileSize: '2.4 MB',
    status: 'INDEXED',
    chunkCount: 318,
    createTime: '2026-11-10T08:01:00'
  },
  {
    id: 12,
    libId: 1,
    docName: '用地预审意见（扫描件）.pdf',
    fileType: 'PDF',
    fileSize: '3.2 MB',
    status: 'PENDING',
    chunkCount: 0,
    createTime: '2026-11-12T15:22:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchKbLibs.mockResolvedValue(libs)
  mocks.fetchKbDocs.mockResolvedValue(docs)
  mocks.searchKb.mockResolvedValue([
    {
      docId: 11,
      docName: '地方政府专项债券资金管理办法.pdf',
      libName: '专项债券政策法规库',
      pageNo: 5,
      section: '第三章 资金使用',
      content: '专项债券资金应当用于有一定收益的公益性项目。',
      score: 0.98
    }
  ])
  mocks.indexKbDoc.mockResolvedValue({})
  mocks.uploadKbDoc.mockResolvedValue({})
  mocks.createKbLib.mockResolvedValue({})
  mocks.fetchProjects.mockResolvedValue({
    records: [{ id: 15, projectName: '合肥新桥机场S1线项目' }]
  })
  mocks.fetchSliceStrategy.mockResolvedValue({
    chunkSize: 500,
    overlap: 80,
    sectionMax: 40,
    tableMax: 1200,
    headingDetect: true,
    paramKeys: ['ai.slice.chunk_size'],
    notice: '参数在「系统管理 / 参数配置」（分类 AI 模型）中修改，保存后下次入库即时生效；试算区填写的参数仅用于预览，不落库。'
  })
  mocks.previewSlice.mockResolvedValue({
    source: 'DOC',
    docName: '地方政府专项债券资金管理办法.pdf',
    chunkSize: 500,
    overlap: 80,
    sectionMax: 40,
    tableMax: 1200,
    headingDetect: true,
    total: 2,
    textCount: 1,
    tableCount: 1,
    sectionCount: 1,
    minChars: 30,
    maxChars: 60,
    avgChars: 45,
    truncated: false,
    notice: '',
    items: [
      {
        chunkNo: 1,
        section: '第三章 资金使用',
        type: 'TEXT',
        typeName: '正文',
        charCount: 60,
        content: '专项债券资金应当用于有一定收益的公益性项目。',
        truncated: false
      },
      {
        chunkNo: 2,
        section: '第三章 资金使用',
        type: 'TABLE',
        typeName: '表格',
        charCount: 30,
        content: '| 项目 | 金额 |',
        truncated: false
      }
    ]
  })
  mocks.reindexKbLib.mockResolvedValue({ success: 1, failed: 0, skipped: 0, chunkCount: 3 })
  mocks.fetchSearchCacheStats.mockResolvedValue({
    enabled: true,
    l1TtlSeconds: 60,
    l2TtlSeconds: 600,
    maxEntries: 500,
    l1Entries: 2,
    l2Entries: 3,
    l1Hits: 4,
    l2Hits: 2,
    misses: 3,
    stores: 5,
    invalidations: 1,
    hitRate: 66.7,
    paramKeys: ['ai.cache.search_enabled', 'ai.cache.l1_ttl_seconds'],
    notice: '检索结果按「知识库 + TopK + 向量模型 + 检索词」缓存，索引重建或文档删除会自动失效。',
    recent: [
      {
        queryText: '专项债券',
        libId: 1,
        topK: 5,
        method: 'KEYWORD',
        hitCount: 2,
        expireTime: '2026-12-14T18:30:00'
      }
    ]
  })
  mocks.clearSearchCache.mockResolvedValue(3)
  mocks.searchKbBatch.mockResolvedValue({ total: 1, unique: 1, computed: 1, items: [] })
})

const mountPage = () =>
  mount(KbPage, { global: { directives: { perm: () => undefined } } })

describe('知识库管理页', () => {
  it('以树形层级展示知识库、统计与文件', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const rows = wrapper.findAll('.kb-sub')
    expect(rows).toHaveLength(6)
    expect(wrapper.text()).toContain('专项债券政策法规库')
    expect(wrapper.text()).toContain('财政评审标准库')
    expect(wrapper.text()).toContain('城东产业园区基础设施项目资料库')
    expect(wrapper.find('.kb-all').text()).toContain('4 个库')

    const names = rows.map((row) => row.find('.t').text())
    expect(names.indexOf('典型案例库')).toBeLessThan(names.indexOf('项目知识库'))

    const parentRow = rows[4]
    expect(parentRow.text()).toContain('项目知识库')
    expect(parentRow.text()).toContain('1 个库')
    expect(parentRow.find('.kb-guides').exists()).toBe(true)
    expect(parentRow.find('.kb-guide-down').exists()).toBe(true)
    expect(parentRow.find('.kb-guide-down').attributes('style')).toContain('left: 26px')

    const childRow = rows[5]
    expect(childRow.text()).toContain('12 文件')
    expect(childRow.findAll('.kb-guide')).toHaveLength(2)
    expect(childRow.find('.kb-guide-h').exists()).toBe(true)
    expect(childRow.find('.kb-guide-v').classes()).toEqual(
      expect.arrayContaining(['first', 'last', 'only', 'nested'])
    )

    await rows[1].trigger('click')
    await flushPromises()
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.text()).toContain('待入库')
  })

  it('隐藏库切片配置、切片策略和检索缓存入口', async () => {
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.findAll('.kb-sub')[1].trigger('click')
    await flushPromises()

    const actions = wrapper.findAll('.kb-mops .btn').map((button) => button.text())
    expect(actions.some((text) => text.includes('库切片配置'))).toBe(false)
    expect(actions.some((text) => text.includes('切片策略'))).toBe(false)
    expect(actions.some((text) => text.includes('检索缓存'))).toBe(false)
  })

  it('检索测试返回文件、页码、章节与高亮片段', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.kb-mops .btn').trigger('click')
    await wrapper.find('.modal input.search').setValue('专项债券')
    await wrapper.find('.modal .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.searchKb).toHaveBeenCalledWith({ query: '专项债券', libId: undefined, topK: 5 })
    expect(wrapper.findAll('.kb-hit')).toHaveLength(1)
    expect(wrapper.find('.kb-hit').text()).toContain('第 5 页')
    expect(wrapper.find('.kb-hit mark').text()).toBe('专项债券')
  })

  it('待入库文件执行入库并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.findAll('.kb-sub')[1].trigger('click')
    await flushPromises()

    const indexLink = wrapper
      .findAll('tbody tr')[1]
      .findAll('.kb-opc a')
      .find((link) => link.text() === '入库')
    const beforeCalls = mocks.fetchKbDocs.mock.calls.length
    await indexLink!.trigger('click')
    await flushPromises()

    expect(mocks.indexKbDoc).toHaveBeenCalledWith(12)
    expect(mocks.fetchKbDocs.mock.calls.length).toBe(beforeCalls + 1)
  })

  it('新建知识库调用创建接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.kb-side-ft .btn').trigger('click')
    await wrapper.find('.modal input').setValue('绩效评价库')
    await wrapper.find('.kb-region-box input').setValue('江苏省')
    await wrapper.find('.kb-region-box input').trigger('keydown.enter')
    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.createKbLib).toHaveBeenCalledWith({
      name: '绩效评价库',
      type: '制度',
      description: '',
      scope: 'GLOBAL',
      projectId: null,
      parentId: 0,
      regionCodes: '江苏省',
      sliceStrategy: 'CLAUSE',
      sliceConfig: null
    })
  })

  it('新建项目知识库时自动归属「项目知识库」分组', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.kb-side-ft .btn').trigger('click')
    await wrapper.find('.modal input').setValue('新桥机场项目库')

    const scopeSelect = wrapper
      .findAll('.modal select')
      .find((select) => (select.element as HTMLSelectElement).value === 'GLOBAL')!
    await scopeSelect.setValue('PROJECT')
    await flushPromises()

    const parentSelect = wrapper
      .findAll('.modal select')
      .find((select) => select.find('option[value="3"]').exists())!
    expect((parentSelect.element as HTMLSelectElement).value).toBe('3')
    expect(parentSelect.attributes('disabled')).toBeDefined()

    const projectSelect = wrapper
      .findAll('.modal select')
      .find((select) => select.find('option[value="15"]').exists())!
    await projectSelect.setValue('15')

    await wrapper.find('.kb-region-box input').setValue('安徽省')
    await wrapper.find('.kb-region-box input').trigger('keydown.enter')
    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.createKbLib).toHaveBeenCalledWith(
      expect.objectContaining({
        name: '新桥机场项目库',
        scope: 'PROJECT',
        projectId: 15,
        parentId: 3
      })
    )
  })

  it('打开切片策略抽屉展示生效参数与提示', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await (wrapper.vm as any).openStrategy()
    await flushPromises()

    expect(mocks.fetchSliceStrategy).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('切片策略与试算')
    expect(wrapper.text()).toContain('片段长度')
    expect(wrapper.text()).toContain('500')
    expect(wrapper.text()).toContain('参数配置')
  })

  it('按文档试算预览返回片段统计与表格标注', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await (wrapper.vm as any).openStrategy()
    await flushPromises()
    await wrapper.find('.slice-source select').setValue('11')
    await wrapper.find('.slice-source .btn').trigger('click')
    await flushPromises()

    expect(mocks.previewSlice).toHaveBeenCalledWith({
      chunkSize: 500,
      overlap: 80,
      sectionMax: 40,
      tableMax: 1200,
      headingDetect: true,
      docId: 11
    })
    expect(wrapper.findAll('.slice-preview .kb-hit')).toHaveLength(2)
    expect(wrapper.find('.slice-preview').text()).toContain('表格')
    expect(wrapper.find('.slice-preview').text()).toContain('第三章 资金使用')
  })

  it('确认后按当前参数重建本库并刷新文档', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.kb-sub')[1].trigger('click')
    await flushPromises()
    await (wrapper.vm as any).openStrategy()
    await flushPromises()

    await wrapper.find('.slice-reindex .btn').trigger('click')
    await wrapper.find('.slice-reindex .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.reindexKbLib).toHaveBeenCalledWith(1)
    expect(mocks.fetchKbDocs).toHaveBeenCalledTimes(3)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('重建完成'))
  })

  it('打开检索缓存抽屉展示命中统计并清理缓存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await (wrapper.vm as any).openCache()
    await flushPromises()

    expect(mocks.fetchSearchCacheStats).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('检索缓存')
    expect(wrapper.text()).toContain('命中率')
    expect(wrapper.text()).toContain('66.7%')
    expect(wrapper.text()).toContain('专项债券')
    expect(wrapper.text()).toContain('关键词')

    await wrapper.find('.cache-clear .btn').trigger('click')
    await wrapper.find('.cache-clear .btn.danger').trigger('click')
    await flushPromises()

    expect(mocks.clearSearchCache).toHaveBeenCalledTimes(1)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('已清理'))
    expect(mocks.fetchSearchCacheStats).toHaveBeenCalledTimes(2)
  })
})
