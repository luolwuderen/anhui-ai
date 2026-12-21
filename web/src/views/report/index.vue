<template>
  <div class="card">
    <div class="stat-row" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ stats.total }}</div>
        <div class="lbl">报告总数</div>
      </div>
      <div class="stat amber">
        <div class="num">{{ stats.draft }}</div>
        <div class="lbl">初稿</div>
      </div>
      <div class="stat green">
        <div class="num">{{ stats.finalized }}</div>
        <div class="lbl">终稿</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.archived }}</div>
        <div class="lbl">已归档</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.caseCount }}</div>
        <div class="lbl">典型案例</div>
      </div>
    </div>

    <div class="sec-title" style="margin: 16px 0 10px">报告列表</div>
    <div class="rpt-filters">
      <input
        v-model="query.keyword"
        class="search"
        style="width: 200px"
        placeholder="按项目名称 / 编码 / 报告编号检索"
        @keyup.enter="search"
      />
      <select v-model="query.conclusion" @change="search">
        <option value="">全部结论</option>
        <option v-for="item in conclusionOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <select v-model="query.status" @change="search">
        <option value="">全部状态</option>
        <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <select v-model="query.caseFlag" @change="search">
        <option value="">典型案例（全部）</option>
        <option value="yes">已标记典型案例</option>
        <option value="no">未标记</option>
      </select>
      <input v-model="query.dateFrom" type="date" title="生成时间起" />
      <span style="color: #9ca3af; font-size: 12px">—</span>
      <input v-model="query.dateTo" type="date" title="生成时间止" />
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
    </div>

    <table class="rpt-tb">
      <thead>
        <tr>
          <th style="width: 140px">报告编号</th>
          <th>项目名称</th>
          <th style="width: 100px">审核结论</th>
          <th style="width: 96px">报告状态</th>
          <th style="width: 110px">典型案例</th>
          <th style="width: 108px">生成时间</th>
          <th style="width: 170px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td class="rpt-no">{{ row.reportNo }}</td>
          <td class="rpt-proj">
            <b>{{ row.projectName }}</b>
            <span>{{ row.projectCode }}</span>
          </td>
          <td>
            <span class="tag" :class="dictTag('report_conclusion', row.conclusion)">
              {{ dictLabelOf('report_conclusion', row.conclusion) }}
            </span>
          </td>
          <td>
            <span class="tag" :class="dictTag('report_status', row.status)">
              {{ dictLabelOf('report_status', row.status) }}
            </span>
          </td>
          <td>
            <span v-if="row.caseFlag" class="tag purple" style="cursor: pointer" @click="showCase(row)">已标记</span>
            <span v-else style="color: #b6bcc6">—</span>
          </td>
          <td>{{ shortTime(row.generatedTime) }}</td>
          <td class="op">
            <a @click="openViewer(row)">查看</a>
            <a @click="download(row)">下载</a>
            <a v-if="row.status === 'FINAL'" @click="archive(row)">归档</a>
            <a v-else-if="row.status !== 'ARCHIVED'" class="disabled" @click="caseHint(row)">标记案例</a>
            <a v-else-if="!row.caseFlag" @click="openCase(row)">标记案例</a>
          </td>
        </tr>
        <tr v-if="!rows.length">
          <td colspan="7" class="rpt-empty">暂无符合条件的审核报告</td>
        </tr>
      </tbody>
    </table>

    <div class="pager" style="margin-top: 10px">
      <span class="pg-t">共 {{ total }} 条 · 第 {{ query.pageNum }}/{{ pages }} 页</span>
      <span class="pg-s">
        每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条
      </span>
      <span style="display: inline-flex; align-items: center; gap: 4px">
        <button class="pg-b" :disabled="query.pageNum <= 1" @click="go(query.pageNum - 1)">‹</button>
        <button
          v-for="p in pageButtons"
          :key="p"
          class="pg-b"
          :class="{ on: p === query.pageNum }"
          @click="go(p)"
        >
          {{ p }}
        </button>
        <button class="pg-b" :disabled="query.pageNum >= pages" @click="go(query.pageNum + 1)">›</button>
      </span>
      <span class="pg-s" style="display: inline-flex; align-items: center; gap: 4px; margin-left: 6px">
        跳至
        <input v-model="jump" class="pg-j" style="width: 42px" @keyup.enter="jumpTo" />
        页
      </span>
    </div>
  </div>

  <!-- 报告预览灯箱 -->
  <div v-if="viewer.open" class="rpt-mask" @click.self="closeViewer">
    <div class="rpt-drawer">
      <div class="rpt-drawer-hd">
        <div>
          <div class="t">审核报告预览 — {{ viewer.report?.projectName }}</div>
          <div class="s">{{ viewerSub }}</div>
        </div>
        <div class="rpt-x" title="关闭" @click="closeViewer">✕</div>
      </div>
      <div class="rpt-drawer-bd" @mouseup="captureQuote">
        <div v-if="viewer.loading" style="text-align: center; color: #6b7280; padding: 60px 0">报告加载中…</div>
        <div v-else v-html="viewer.contentHtml"></div>
      </div>
      <div class="rpt-drawer-ft">
        <span class="hint">
          制式报告 · 按模板配置动态生成
          <template v-if="viewer.report?.signMode">
            · 签章方式：{{ dictLabelOf('report_sign_mode', viewer.report.signMode) }}
            <template v-if="viewer.report.signNo"> · 流水号 {{ viewer.report.signNo }}</template>
            <template v-if="viewer.report.pdfSm3"> · PDF 摘要 {{ shortDigest(viewer.report.pdfSm3) }}</template>
          </template>
          <template v-if="viewer.annotations.length">
            · <span style="color: #b45309">本人批注 {{ viewer.annotations.length }} 处 · 仅本人可见</span>
          </template>
        </span>
        <span style="margin-left: auto; display: flex; gap: 8px">
          <button class="dbtn primary" @click="download(viewer.report)">⬇ 下载 PDF</button>
          <button class="dbtn" @click="printReport">🖨 打印</button>
          <button class="dbtn" @click="openAnno">✎ 批注</button>
        </span>
      </div>
    </div>
  </div>

  <!-- 批注面板 -->
  <div v-if="anno.open" class="rpt-anno-mask" @click.self="anno.open = false">
    <div class="rpt-anno">
      <div class="rpt-anno-hd">
        <span>报告批注 · 仅本人可见</span>
        <span class="rpt-x" style="margin-left: auto" @click="anno.open = false">✕</span>
      </div>
      <div class="rpt-anno-bd">
        <div v-for="item in viewer.annotations" :key="item.id" class="rpt-anno-item">
          <div v-if="item.quote" class="q">「{{ item.quote }}」</div>
          <div>{{ item.note }}</div>
          <div class="m">
            <span>{{ item.chapter || '报告正文' }} · {{ item.userName }} · {{ shortTime(item.createTime) }}</span>
            <a @click="removeAnno(item.id)">删除</a>
          </div>
        </div>
        <div v-if="!viewer.annotations.length" style="color: #9ca3af; font-size: 12.5px; padding: 20px 0; text-align: center">
          暂无批注，选中报告正文后填写批注内容
        </div>
      </div>
      <div class="rpt-anno-ft">
        <div v-if="anno.quote" style="font-size: 11.5px; color: #6b7280; margin-bottom: 6px">
          引用：「{{ anno.quote }}」 <a style="color: #b45309; cursor: pointer" @click="anno.quote = ''">清除</a>
        </div>
        <textarea v-model="anno.note" placeholder="填写批注内容…"></textarea>
        <div style="display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px">
          <button class="btn ghost small" @click="anno.open = false">关闭</button>
          <button class="btn primary small" @click="saveAnno">保存批注</button>
        </div>
      </div>
    </div>
  </div>

  <!-- 标记典型案例 -->
  <div v-if="caseState.open" class="rpt-mask" @click.self="caseState.open = false">
    <div class="rpt-modal">
      <div class="rpt-modal-hd">
        <span class="t">标记典型案例 · {{ caseState.report?.reportNo }}</span>
        <span class="rpt-x" style="margin-left: auto" @click="caseState.open = false">✕</span>
      </div>
      <div class="rpt-modal-bd">
        <div class="cms-title-row">
          <span class="cms-title-lb">案例标题 <em>*</em></span>
          <input
            v-model="caseState.title"
            placeholder="如：投资口径偏差的人工复核路径（补正后维持通过）"
            maxlength="200"
          />
        </div>
        <div class="cms-kb-box">
          <div class="cms-sec-t">知识库</div>
          <div class="cms-kb-ctl">
            <input class="cms-ro" :value="caseLib?.name || '典型案例库'" readonly />
            <span class="cms-kb-code">库编号 <b>{{ caseLibCode }}</b></span>
          </div>
          <div class="cms-kb-meta">
            类型：{{ caseLib?.type || '案例' }} · 说明：{{ caseLib?.description || '已归档典型案例，供 AI 研判参考' }} ·
            现有片段 {{ caseLib?.chunkCount ?? 0 }} 个
          </div>
        </div>
        <div class="cms-form">
          <div class="cms-sec">
            <span class="cms-sec-t">脱敏配置</span>
            <span class="cms-sec-n">已选 <b>{{ maskCount }}</b> / {{ maskOptions.length }}</span>
          </div>
          <div class="cms-mask-grid">
            <label v-for="item in maskOptions" :key="item.code" class="cms-mask" :class="{ on: caseState.masks[item.code] }">
              <input v-model="caseState.masks[item.code]" type="checkbox" />
              <span>{{ item.name }}</span>
            </label>
          </div>
        </div>
      </div>
      <div class="rpt-modal-ft">
        <button class="btn ghost small" @click="caseState.open = false">取消</button>
        <button class="btn primary small" @click="submitCase">提交</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { fetchDicts } from '@/api/system'
import { fetchKbLibs } from '@/api/kb'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import {
  addReportAnnotation,
  archiveReport,
  deleteReportAnnotation,
  downloadReport,
  fetchReportAnnotations,
  fetchReportDetail,
  fetchReportStats,
  fetchReports,
  markReportCase
} from '@/api/report'

const stats = reactive({ total: 0, draft: 0, finalized: 0, archived: 0, caseCount: 0 })
const rows = ref<any[]>([])
const total = ref(0)
const jump = ref('')
const dicts = ref<DictMap>({})
const kbLibs = ref<any[]>([])

const query = reactive({
  keyword: '',
  conclusion: '',
  status: '',
  caseFlag: '',
  dateFrom: '',
  dateTo: '',
  pageNum: 1,
  pageSize: 10
})

const viewer = reactive({
  open: false,
  loading: false,
  report: null as any,
  contentHtml: '',
  annotations: [] as any[]
})

const anno = reactive({ open: false, quote: '', note: '' })

const caseState = reactive({
  open: false,
  report: null as any,
  title: '',
  masks: {} as Record<string, boolean>
})

const conclusionOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'report_conclusion'))
const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'report_status'))
const maskOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'report_case_mask'))
const maskCount = computed(() => maskOptions.value.filter((item) => caseState.masks[item.code]).length)
const caseLib = computed(() => kbLibs.value.find((lib) => lib.type === '案例') || null)
const caseLibCode = computed(() => (caseLib.value ? `KB-${String(caseLib.value.id).padStart(4, '0')}` : '—'))
const pages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageButtons = computed(() => {
  const list: number[] = []
  const start = Math.max(1, query.pageNum - 2)
  const end = Math.min(pages.value, start + 4)
  for (let i = start; i <= end; i++) {
    list.push(i)
  }
  return list
})
const viewerSub = computed(() => {
  const report = viewer.report
  if (!report) {
    return ''
  }
  return `报告编号 ${report.reportNo} · ${dictLabelOf('report_status', report.status)} · 模板 ${report.templateName || '—'} ${report.templateVersion || ''}`
})

function dictLabelOf(typeCode: string, code?: string | null) {
  if (!code) {
    return '—'
  }
  const hit = dictItems(dicts.value, typeCode).find((item) => item.code === code)
  return hit ? hit.name : code
}

function dictTag(typeCode: string, code?: string | null) {
  const hit = dictItems(dicts.value, typeCode).find((item) => item.code === code)
  const color = hit?.remark || ''
  return ['green', 'red', 'amber', 'gray', 'blue', 'purple'].includes(color) ? color : ''
}

function shortTime(value?: string | null) {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(5, 16)
}

function shortDigest(value?: string | null) {
  if (!value) {
    return '—'
  }
  return `${value.slice(0, 8)}…${value.slice(-6)}`
}

async function loadStats() {
  const data = await fetchReportStats()
  Object.assign(stats, {
    total: data.total || 0,
    draft: data.draft || 0,
    finalized: data.finalized || 0,
    archived: data.archived || 0,
    caseCount: data.caseCount || 0
  })
}

async function loadList() {
  const data = await fetchReports({
    keyword: query.keyword || undefined,
    conclusion: query.conclusion || undefined,
    status: query.status || undefined,
    caseFlag: query.caseFlag || undefined,
    dateFrom: query.dateFrom || undefined,
    dateTo: query.dateTo || undefined,
    pageNum: query.pageNum,
    pageSize: query.pageSize
  })
  rows.value = data.records || []
  total.value = data.total || 0
}

async function load() {
  await Promise.all([loadStats(), loadList()])
}

function search() {
  query.pageNum = 1
  loadList()
}

function resetQuery() {
  Object.assign(query, { keyword: '', conclusion: '', status: '', caseFlag: '', dateFrom: '', dateTo: '', pageNum: 1 })
  loadList()
}

function go(page: number) {
  const target = Math.min(pages.value, Math.max(1, page))
  if (target === query.pageNum) {
    return
  }
  query.pageNum = target
  loadList()
}

function jumpTo() {
  const page = Number(jump.value)
  if (!page || page < 1) {
    toast('请输入有效页码', 'err')
    return
  }
  go(page)
  jump.value = ''
}

async function openViewer(row: any) {
  viewer.open = true
  viewer.loading = true
  viewer.report = row
  viewer.contentHtml = ''
  viewer.annotations = []
  try {
    const detail = await fetchReportDetail(row.id)
    viewer.report = { ...row, ...detail.report }
    viewer.contentHtml = detail.contentHtml || ''
    viewer.annotations = detail.annotations || []
  } finally {
    viewer.loading = false
  }
}

function closeViewer() {
  viewer.open = false
  anno.open = false
}

async function download(row: any) {
  if (!row) {
    return
  }
  const blob = await downloadReport(row.id)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${row.reportNo}-${row.projectName}-项目审核报告.pdf`
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
  toast('报告 PDF 已开始下载（含防伪水印、页码与签章留痕）')
}

function printReport() {
  if (!viewer.contentHtml) {
    toast('请先打开报告预览', 'warn')
    return
  }
  const styles = Array.from(document.styleSheets)
    .map((sheet) => {
      try {
        return Array.from(sheet.cssRules).map((rule) => rule.cssText).join('')
      } catch {
        return ''
      }
    })
    .join('')
  const frame = document.createElement('iframe')
  frame.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0'
  document.body.appendChild(frame)
  const doc = frame.contentWindow?.document
  if (!doc) {
    return
  }
  doc.open()
  doc.write(
    `<!DOCTYPE html><html><head><meta charset="utf-8"><style>${styles}@page{margin:16mm}body{background:#fff;margin:0}</style></head><body>${viewer.contentHtml}</body></html>`
  )
  doc.close()
  frame.contentWindow?.focus()
  frame.contentWindow?.print()
  setTimeout(() => frame.parentNode && frame.parentNode.removeChild(frame), 1500)
}

function captureQuote() {
  const text = window.getSelection()?.toString().trim()
  if (text) {
    anno.quote = text.slice(0, 200)
  }
}

async function openAnno() {
  anno.open = true
  if (!viewer.report) {
    return
  }
  viewer.annotations = await fetchReportAnnotations(viewer.report.id)
}

async function saveAnno() {
  if (!anno.note.trim()) {
    toast('请填写批注内容', 'err')
    return
  }
  await addReportAnnotation(viewer.report.id, {
    quote: anno.quote || undefined,
    note: anno.note.trim(),
    type: 'NOTE',
    chapter: '报告正文'
  })
  anno.note = ''
  anno.quote = ''
  viewer.annotations = await fetchReportAnnotations(viewer.report.id)
  toast('批注已保存（仅本人可见）')
}

async function removeAnno(id: number) {
  await deleteReportAnnotation(viewer.report.id, id)
  viewer.annotations = await fetchReportAnnotations(viewer.report.id)
  toast('批注已删除')
}

async function archive(row: any) {
  try {
    await ElMessageBox.confirm('归档后报告固化，仅支持调阅与下载，不可撤回。', '确认归档？', {
      confirmButtonText: '确认归档',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await archiveReport(row.id)
  toast('报告已归档 · 状态锁定不可更改')
  await load()
}

function caseHint(row: any) {
  toast(
    row.status === 'DRAFT'
      ? '初稿报告不可标记典型案例：需完成人工复核确认并生成终稿'
      : '终稿报告需归档后才可标记典型案例',
    'warn'
  )
}

async function openCase(row: any) {
  if (row.status !== 'ARCHIVED') {
    caseHint(row)
    return
  }
  if (row.caseFlag) {
    toast('该报告已标记为典型案例')
    return
  }
  caseState.report = row
  caseState.title = `${row.projectName}审核研判案例`
  caseState.masks = {}
  maskOptions.value.forEach((item) => {
    caseState.masks[item.code] = true
  })
  caseState.open = true
  if (!kbLibs.value.length) {
    kbLibs.value = await fetchKbLibs()
  }
}

async function submitCase() {
  if (!caseState.title.trim()) {
    toast('请填写案例标题', 'err')
    return
  }
  const codes = Object.keys(caseState.masks).filter((code) => caseState.masks[code])
  if (!codes.length) {
    toast('请至少选择一项脱敏配置', 'err')
    return
  }
  await markReportCase(caseState.report.id, {
    caseTitle: caseState.title.trim(),
    kbId: caseLib.value?.id,
    maskCodes: codes
  })
  caseState.open = false
  toast('已按脱敏配置沉淀至典型案例库')
  await load()
}

function showCase(row: any) {
  ElMessageBox.alert(
    `<div style="font-size:12.5px;line-height:1.9;color:#374151">
      <p><b>案例标题：</b>${row.caseTitle || '—'}</p>
      <p><b>目标知识库：</b>${row.caseKbName || '典型案例库'}（${row.caseKbCode || '—'}）</p>
      <p><b>脱敏配置：</b>${(row.caseMaskJson || '[]').replace(/["\[\]]/g, ' ').trim() || '—'}</p>
      <p><b>报告状态：</b>已归档 · 仅支持在线调阅与下载</p>
    </div>`,
    `典型案例 · ${row.reportNo}`,
    { dangerouslyUseHTMLString: true, confirmButtonText: '关闭' }
  )
}

onMounted(async () => {
  dicts.value = await fetchDicts([
    'report_status',
    'report_conclusion',
    'report_case_mask'
  ])
  kbLibs.value = await fetchKbLibs()
  await load()
})
</script>
