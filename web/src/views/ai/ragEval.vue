<template>
  <div class="page">
    <div class="card">
      <div class="rag-hd">
        <div>
          <div class="sec-title">RAG 评测</div>
        </div>
        <div class="rag-ctrl">
          <select v-model="runState.libId">
            <option value="">全部知识库</option>
            <option v-for="lib in libs" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
          </select>
          <select v-model.number="runState.topK">
            <option :value="3">Top 3</option>
            <option :value="5">Top 5</option>
            <option :value="10">Top 10</option>
          </select>
          <button v-perm="'ai:rag:run'" class="btn primary small" :disabled="runState.running" @click="run">
            {{ runState.running ? '评测中…' : '执行评测' }}
          </button>
          <button class="btn ghost small" :disabled="loading" @click="loadAll">刷新</button>
        </div>
      </div>

      <div class="stat-row" style="margin-bottom: 14px">
        <div class="stat">
          <div class="num">{{ pct(latest?.hitRate) }}</div>
          <div class="lbl">最近命中率</div>
        </div>
        <div class="stat green">
          <div class="num">{{ pct(latest?.recallRate) }}</div>
          <div class="lbl">要点召回率</div>
        </div>
        <div class="stat" :class="{ amber: latest?.citationCaseCount === 0 }">
          <div class="num">{{ pct(latest?.citationAccuracy) }}</div>
          <div class="lbl">引用准确率</div>
        </div>
        <div class="stat">
          <div class="num">{{ latest?.caseTotal ?? '—' }}</div>
          <div class="lbl">参与题数</div>
        </div>
      </div>

      <div class="rag-panel">
        <div class="rag-panel-hd">
          <span class="sec-title">问题集</span>
          <div class="rag-panel-ops">
            <select v-model="filterStatus" class="rag-mini-select" @change="loadCases">
              <option value="">全部状态</option>
              <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
            <button v-perm="'ai:rag:manage'" class="btn primary small" @click="openCreate">＋ 新增问题</button>
          </div>
        </div>
        <table class="rag-tb">
          <thead>
            <tr>
              <th>评测问题</th>
              <th style="width: 200px">期望要点</th>
              <th style="width: 110px">检索范围</th>
              <th style="width: 170px">标准出处</th>
              <th style="width: 60px" class="num">TopK</th>
              <th style="width: 70px; text-align: center">状态</th>
              <th style="width: 150px; text-align: center">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in cases" :key="item.id">
              <td>
                <div class="rag-q">{{ item.question }}</div>
                <div v-if="item.remark" class="rag-q-sub">{{ item.remark }}</div>
              </td>
              <td class="rag-kw">{{ item.expectedKeywords }}</td>
              <td>{{ item.libName || '全部知识库' }}</td>
              <td>{{ item.expectedDocName || '未配置' }}</td>
              <td class="num">{{ item.topK }}</td>
              <td style="text-align: center">
                <span class="tag" :class="item.status === 'ENABLED' ? 'green' : 'gray'">
                  {{ statusText(item.status) }}
                </span>
              </td>
              <td class="rag-opc">
                <a v-perm="'ai:rag:manage'" @click="openEdit(item)">编辑</a>
                <i>·</i>
                <a v-perm="'ai:rag:manage'" @click="toggleStatus(item)">
                  {{ item.status === 'ENABLED' ? '停用' : '启用' }}
                </a>
                <i>·</i>
                <a v-perm="'ai:rag:manage'" class="danger" @click="askDelete(item)">删除</a>
              </td>
            </tr>
            <tr v-if="!cases.length">
              <td colspan="7" class="rag-empty">尚未配置评测问题，请先新增问题集后再执行评测</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="rag-panel" style="margin-top: 14px">
        <div class="rag-panel-hd">
          <span class="sec-title">评测批次</span>
        </div>
        <table class="rag-tb">
          <thead>
            <tr>
              <th>批次号</th>
              <th style="width: 150px">评测时间</th>
              <th style="width: 120px">检索范围</th>
              <th class="num" style="width: 60px">题数</th>
              <th class="num" style="width: 80px">命中率</th>
              <th class="num" style="width: 90px">召回率</th>
              <th class="num" style="width: 90px">引用准确率</th>
              <th style="width: 90px">检索方式</th>
              <th class="num" style="width: 90px">平均耗时</th>
              <th style="width: 130px; text-align: center">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="batch in batches" :key="batch.id">
              <td>{{ batch.batchNo }}</td>
              <td>{{ formatTime(batch.createTime) }}</td>
              <td>{{ libLabel(batch.libId) }}</td>
              <td class="num">{{ batch.caseTotal }}</td>
              <td class="num">{{ pct(batch.hitRate) }}</td>
              <td class="num">{{ pct(batch.recallRate) }}</td>
              <td class="num">{{ pct(batch.citationAccuracy) }}</td>
              <td>{{ batch.retrievalMethod || '—' }}</td>
              <td class="num">{{ batch.avgLatencyMs }} ms</td>
              <td class="rag-opc">
                <a @click="openDetail(batch)">明细</a>
                <i>·</i>
                <a v-perm="'ai:rag:export'" @click="doExport(batch)">导出</a>
              </td>
            </tr>
            <tr v-if="!batches.length">
              <td colspan="10" class="rag-empty">暂无评测批次，配置问题集后点击「执行评测」</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div v-if="form.show" class="modal-mask" @click.self="form.show = false">
      <div class="modal" style="width: 560px">
        <div class="modal-head">
          {{ form.id ? '编辑评测问题' : '新增评测问题' }}
          <span class="x" @click="form.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>评测问题</label>
            <textarea v-model="form.question" rows="2" placeholder="如：专项债券资金使用范围包括哪些"></textarea>
          </div>
          <div class="field">
            <label>期望要点</label>
            <input v-model="form.expectedKeywords" placeholder="多个要点用 | 分隔，如：项目资本金|公益性项目" />
            <div class="rag-field-hint">命中 top-k 任一片段包含至少 1 个要点即计命中；召回率按要点覆盖率计算</div>
          </div>
          <div class="field">
            <label>检索范围</label>
            <select v-model="form.libId">
              <option value="">全部知识库</option>
              <option v-for="lib in libs" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>标准出处文档</label>
            <select v-model="form.expectedDocId">
              <option value="">不配置（不参与引用准确率）</option>
              <option v-for="doc in docOptions" :key="doc.id" :value="doc.id">{{ doc.docName }}</option>
            </select>
          </div>
          <div class="field">
            <label>召回条数</label>
            <select v-model.number="form.topK">
              <option :value="3">Top 3</option>
              <option :value="5">Top 5</option>
              <option :value="10">Top 10</option>
            </select>
          </div>
          <div class="field">
            <label>状态</label>
            <select v-model="form.status">
              <option value="ENABLED">启用</option>
              <option value="DISABLED">停用</option>
            </select>
          </div>
          <div class="field">
            <label>备注</label>
            <input v-model="form.remark" placeholder="选题依据或观察结论（选填）" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="form.show = false">取消</button>
          <button class="btn primary" :disabled="form.saving" @click="submitForm">
            {{ form.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="detail.show" class="modal-mask" @click.self="detail.show = false">
      <div class="modal" style="width: 860px">
        <div class="modal-head">
          评测明细 — {{ detail.batch?.batchNo }}
          <span class="x" @click="detail.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="rag-detail-meta">
            参与 {{ detail.batch?.caseTotal ?? 0 }} 题 · 命中率 {{ pct(detail.batch?.hitRate) }} · 召回率
            {{ pct(detail.batch?.recallRate) }} · 引用准确率 {{ pct(detail.batch?.citationAccuracy) }} · 检索方式
            {{ detail.batch?.retrievalMethod || '—' }}
          </div>
          <table class="rag-tb">
            <thead>
              <tr>
                <th>问题</th>
                <th style="width: 160px">期望要点</th>
                <th style="width: 60px; text-align: center">命中</th>
                <th style="width: 90px" class="num">要点覆盖</th>
                <th style="width: 80px" class="num">召回率</th>
                <th style="width: 80px; text-align: center">引用</th>
                <th style="width: 150px">首条来源</th>
                <th style="width: 70px" class="num">耗时</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in detail.rows" :key="row.id">
                <td>
                  <div class="rag-q">{{ row.question }}</div>
                  <div class="rag-q-sub">{{ row.topDocName || '无检索结果' }}{{ row.topSection ? ' · ' + row.topSection : '' }}</div>
                </td>
                <td class="rag-kw">{{ row.expectedKeywords }}</td>
                <td style="text-align: center">
                  <span class="tag" :class="row.hit === 1 ? 'green' : 'gray'">{{ row.hit === 1 ? '命中' : '未命中' }}</span>
                </td>
                <td class="num">{{ row.hitKeywords }} / {{ row.keywordTotal }}</td>
                <td class="num">{{ pct(row.recallRate) }}</td>
                <td style="text-align: center">
                  <span v-if="row.citationOk === null" class="rag-muted">未配置</span>
                  <span v-else class="tag" :class="row.citationOk === 1 ? 'green' : 'gray'">
                    {{ row.citationOk === 1 ? '准确' : '偏离' }}
                  </span>
                </td>
                <td>{{ row.topDocName || '—' }}<div v-if="row.topScore !== null" class="rag-q-sub">得分 {{ Number(row.topScore).toFixed(4) }}</div></td>
                <td class="num">{{ row.latencyMs }} ms</td>
              </tr>
              <tr v-if="!detail.rows.length">
                <td colspan="8" class="rag-empty">{{ detail.loading ? '加载中…' : '暂无明细' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="detail.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask" @click.self="deleteState.show = false">
      <div class="modal" style="width: 460px">
        <div class="modal-head">
          删除评测问题
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d">确定删除 <b>{{ deleteState.item?.question }}</b> 吗？历史评测明细中的问题快照会保留。</div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleteState.saving" @click="confirmDelete">
            {{ deleteState.saving ? '删除中…' : '删除' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { fetchDicts } from '@/api/system'
import { fetchKbDocs, fetchKbLibs } from '@/api/kb'
import {
  deleteRagEvalCase,
  exportRagEvalBatch,
  fetchRagEvalBatches,
  fetchRagEvalCases,
  fetchRagEvalDetails,
  runRagEval,
  saveRagEvalCase
} from '@/api/ai'
import { toast } from '@/utils/feedback'

const libs = ref<any[]>([])
const docs = ref<any[]>([])
const cases = ref<any[]>([])
const batches = ref<any[]>([])
const dicts = ref<any>({})
const loading = ref(false)
const filterStatus = ref('')

const runState = reactive({ libId: '' as number | '', topK: 5, running: false })

const form = reactive({
  show: false,
  id: null as number | null,
  question: '',
  expectedKeywords: '',
  libId: '' as number | '',
  expectedDocId: '' as number | '',
  topK: 5,
  status: 'ENABLED',
  remark: '',
  saving: false
})

const detail = reactive({
  show: false,
  batch: null as any,
  rows: [] as any[],
  loading: false
})

const deleteState = reactive({ show: false, item: null as any, saving: false })

const latest = computed(() => batches.value[0] || null)
const statusOptions = computed<any[]>(() =>
  dicts.value.rag_eval_case_status?.length
    ? dicts.value.rag_eval_case_status
    : [
        { code: 'ENABLED', name: '启用' },
        { code: 'DISABLED', name: '停用' }
      ]
)
const docOptions = computed(() => {
  if (!form.libId) {
    return docs.value
  }
  return docs.value.filter((doc) => doc.libId === form.libId)
})

function pct(value?: number | null) {
  if (value === null || value === undefined) {
    return '—'
  }
  return `${(Number(value) * 100).toFixed(1)}%`
}

function statusText(code?: string) {
  return statusOptions.value.find((item: any) => item.code === code)?.name || code || '—'
}

function libLabel(libId?: number | null) {
  if (!libId) {
    return '全部知识库'
  }
  return libs.value.find((lib) => lib.id === libId)?.name || '—'
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function loadCases() {
  cases.value = (await fetchRagEvalCases({ status: filterStatus.value || undefined })) || []
}

async function loadAll() {
  loading.value = true
  try {
    const [libList, docList, caseList, batchList] = await Promise.all([
      fetchKbLibs(),
      fetchKbDocs({}),
      fetchRagEvalCases({ status: filterStatus.value || undefined }),
      fetchRagEvalBatches()
    ])
    libs.value = libList || []
    docs.value = docList || []
    cases.value = caseList || []
    batches.value = batchList || []
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.id = null
  form.question = ''
  form.expectedKeywords = ''
  form.libId = runState.libId
  form.expectedDocId = ''
  form.topK = runState.topK
  form.status = 'ENABLED'
  form.remark = ''
}

function openCreate() {
  resetForm()
  form.show = true
}

function openEdit(item: any) {
  form.id = item.id
  form.question = item.question
  form.expectedKeywords = item.expectedKeywords
  form.libId = item.libId ?? ''
  form.expectedDocId = item.expectedDocId ?? ''
  form.topK = item.topK || 5
  form.status = item.status || 'ENABLED'
  form.remark = item.remark || ''
  form.show = true
}

async function submitForm() {
  if (!form.question.trim()) {
    toast('请输入评测问题', 'warn')
    return
  }
  if (!form.expectedKeywords.trim()) {
    toast('请填写期望要点', 'warn')
    return
  }
  form.saving = true
  try {
    await saveRagEvalCase(
      {
        question: form.question.trim(),
        expectedKeywords: form.expectedKeywords.trim(),
        libId: form.libId || null,
        expectedDocId: form.expectedDocId || null,
        topK: form.topK,
        status: form.status,
        remark: form.remark || null
      },
      form.id ?? undefined
    )
    toast(form.id ? '评测问题已更新' : '评测问题已新增')
    form.show = false
    await loadCases()
  } finally {
    form.saving = false
  }
}

async function toggleStatus(item: any) {
  await saveRagEvalCase(
    {
      question: item.question,
      expectedKeywords: item.expectedKeywords,
      libId: item.libId,
      expectedDocId: item.expectedDocId,
      topK: item.topK,
      status: item.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
      remark: item.remark
    },
    item.id
  )
  toast(`已${item.status === 'ENABLED' ? '停用' : '启用'}该问题`)
  await loadCases()
}

function askDelete(item: any) {
  deleteState.item = item
  deleteState.show = true
}

async function confirmDelete() {
  deleteState.saving = true
  try {
    await deleteRagEvalCase(deleteState.item.id)
    toast('评测问题已删除')
    deleteState.show = false
    await loadCases()
  } finally {
    deleteState.saving = false
  }
}

async function run() {
  runState.running = true
  try {
    const batch = await runRagEval({ libId: runState.libId || undefined, topK: runState.topK })
    toast(`评测完成：命中率 ${pct(batch.hitRate)} · 召回率 ${pct(batch.recallRate)} · 引用准确率 ${pct(batch.citationAccuracy)}`)
    await loadAll()
  } finally {
    runState.running = false
  }
}

async function openDetail(batch: any) {
  detail.batch = batch
  detail.rows = []
  detail.show = true
  detail.loading = true
  try {
    detail.rows = (await fetchRagEvalDetails(batch.id)) || []
  } finally {
    detail.loading = false
  }
}

async function doExport(batch: any) {
  const blob = await exportRagEvalBatch(batch.id)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `RAG评测明细-${batch.batchNo}.csv`
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
  toast('评测明细已导出')
}

onMounted(async () => {
  dicts.value = await fetchDicts(['rag_eval_case_status'])
  await loadAll()
})
</script>

<style scoped>
.rag-hd {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.rag-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #9aa8bb;
  line-height: 1.6;
}

.rag-ctrl {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.rag-ctrl select,
.rag-mini-select {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  background: #fff;
  color: #374151;
  font-family: inherit;
}

.rag-panel {
  border: 1px solid #e8e6dc;
  border-radius: 10px;
  background: #fbfbf8;
  padding: 14px 16px;
}

.rag-panel-hd {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.rag-panel-ops {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}

.rag-hint {
  font-size: 11.5px;
  color: #9aa8bb;
}

.rag-tb {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.rag-tb th,
.rag-tb td {
  padding: 8px 10px;
  border-bottom: 1px solid #f0ede3;
  text-align: left;
  color: #374151;
  vertical-align: top;
}

.rag-tb th {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}

.rag-tb .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.rag-q {
  font-weight: 600;
  color: #1f2937;
  line-height: 1.5;
}

.rag-q-sub {
  margin-top: 2px;
  font-size: 11px;
  color: #9ca3af;
}

.rag-kw {
  color: #0f6e56;
  word-break: break-all;
}

.rag-opc {
  text-align: center;
  white-space: nowrap;
}

.rag-opc a {
  color: #0f6e56;
  cursor: pointer;
}

.rag-opc a.danger {
  color: #a32d2d;
}

.rag-opc i {
  font-style: normal;
  color: #d1d5db;
  margin: 0 4px;
}

.rag-empty {
  padding: 18px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
}

.rag-muted {
  color: #9ca3af;
  font-size: 11.5px;
}

.rag-field-hint {
  margin-top: 4px;
  font-size: 11px;
  color: #9aa8bb;
}

.rag-detail-meta {
  margin-bottom: 10px;
  font-size: 11.5px;
  color: #6b7280;
}

@media (max-width: 1280px) {
  .rag-hd {
    flex-direction: column;
  }

  .rag-ctrl {
    margin-left: 0;
    flex-wrap: wrap;
  }
}
</style>
