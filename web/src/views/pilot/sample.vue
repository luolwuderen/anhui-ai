<template>
  <div class="card">
    <div class="stat-row" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ stats.total }}</div>
        <div class="lbl">抽检结论</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.done }}</div>
        <div class="lbl">已判定</div>
      </div>
      <div class="stat green">
        <div class="num">{{ stats.consistent }}</div>
        <div class="lbl">结论一致</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.inconsistent }}</div>
        <div class="lbl">结论不一致</div>
      </div>
      <div class="stat amber">
        <div class="num">{{ rateText(stats.rate) }}</div>
        <div class="lbl">一致率（目标 ≥90%）</div>
      </div>
    </div>

    <div class="sec-title" style="margin: 16px 0 10px">抽检结论清单</div>
    <div class="rpt-filters">
      <input
        v-model="query.keyword"
        class="search"
        style="width: 220px"
        placeholder="按抽检编号 / 项目 / 审核项检索"
        @keyup.enter="search"
      />
      <select v-model.number="query.batchId" @change="onFilterBatch">
        <option :value="0">全部试点批次</option>
        <option v-for="batch in batches" :key="batch.id" :value="batch.id">
          {{ batch.batchNo }} · {{ batch.name }}
        </option>
      </select>
      <select v-model="query.result" @change="search">
        <option value="">全部一致性</option>
        <option v-for="item in resultOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button v-perm="'sample:create'" class="btn primary small" style="margin-left: auto" @click="openCreate">
        ＋ 新增抽检
      </button>
    </div>

    <table class="rpt-tb">
      <thead>
        <tr>
          <th style="width: 128px">抽检编号</th>
          <th>项目</th>
          <th>审核项</th>
          <th style="width: 82px">AI 结论</th>
          <th style="width: 92px">人工结论</th>
          <th style="width: 76px">一致性</th>
          <th style="width: 92px">抽检类型</th>
          <th style="width: 104px">抽检人</th>
          <th style="width: 108px">抽检时间</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td class="rpt-no">{{ row.sampleNo }}</td>
          <td class="rpt-proj">
            <b>{{ row.projectName }}</b>
            <span>{{ row.projectCode }} · {{ row.batchNo }}</span>
          </td>
          <td :title="row.dim">{{ row.dim }}</td>
          <td>{{ conclusionLabel(row.aiConclusion) }}</td>
          <td>{{ conclusionLabel(row.humanConclusion) }}</td>
          <td>
            <span class="tag" :class="resultTag(row)">{{ resultLabel(row) }}</span>
          </td>
          <td>{{ dictLabelOf('sample_type', row.sampleType) }}</td>
          <td>{{ row.sampleBy || '—' }}</td>
          <td>{{ shortTime(row.sampleTime) }}</td>
        </tr>
        <tr v-if="!rows.length">
          <td colspan="9" class="rpt-empty">暂无抽检结论，可从试点批次中抽取 AI 结论进行人工比对</td>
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
    </div>
  </div>

  <!-- 新增抽检 -->
  <div v-if="create.open" class="rpt-mask" @click.self="create.open = false">
    <div class="rpt-modal">
      <div class="rpt-modal-hd">
        <span class="t">新增结论抽检</span>
        <span class="rpt-x" style="margin-left: auto" @click="create.open = false">✕</span>
      </div>
      <div class="rpt-modal-bd">
        <div class="form-grid">
          <div class="field">
            <label>试点批次<em>*</em></label>
            <select v-model.number="form.batchId" @change="onBatchChange">
              <option :value="0">请选择试点批次</option>
              <option v-for="batch in batches" :key="batch.id" :value="batch.id">
                {{ batch.batchNo }} · {{ batch.name }}
              </option>
            </select>
          </div>
          <div class="field">
            <label>抽检项目<em>*</em></label>
            <select v-model.number="form.pilotProjectId" @change="onProjectChange" :disabled="!form.batchId">
              <option :value="0">请选择抽检项目</option>
              <option v-for="project in options" :key="project.pilotProjectId" :value="project.pilotProjectId">
                {{ project.projectName }}
              </option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>审核项<em>*</em></label>
          <select v-model="form.dim" :disabled="!form.pilotProjectId" @change="onDimChange">
            <option value="">请选择审核项</option>
            <option v-for="item in itemOptions" :key="item.dim" :value="item.dim">
              {{ item.dim }}（AI：{{ conclusionLabel(item.aiConclusion) }}）
            </option>
          </select>
        </div>
        <div class="form-grid">
          <div class="field">
            <label>AI 结论</label>
            <input :value="conclusionLabel(form.aiConclusion)" readonly />
          </div>
          <div class="field">
            <label>人工复核结论<em>*</em></label>
            <select v-model="form.humanConclusion">
              <option value="">请选择人工结论</option>
              <option v-for="item in conclusionOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
        </div>
        <div class="form-grid">
          <div class="field">
            <label>抽检类型</label>
            <select v-model="form.sampleType">
              <option v-for="item in sampleTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>一致性判定</label>
            <div class="pilot-consistency" :class="consistency === null ? '' : consistency ? 'ok' : 'bad'">
              <span v-if="consistency === null">待判定</span>
              <span v-else>{{ consistency ? 'AI 结论与人工结论一致' : 'AI 结论与人工结论不一致' }}</span>
            </div>
          </div>
        </div>
        <div class="field">
          <label>差异说明{{ consistency === false ? '（不一致需填写）' : '' }}</label>
          <textarea
            v-model="form.diffReason"
            rows="2"
            placeholder="如：AI 判定材料缺失，人工复核补充说明后调整结论；或政策口径理解差异"
          ></textarea>
        </div>
        <div class="field">
          <label>备注</label>
          <input v-model="form.remark" placeholder="可补充抽检背景或后续处理说明" maxlength="500" />
        </div>
      </div>
      <div class="rpt-modal-ft">
        <button class="btn ghost small" @click="create.open = false">取消</button>
        <button class="btn primary small" :disabled="create.submitting" @click="submitCreate">保存抽检</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import {
  createSample,
  fetchPilotBatches,
  fetchSampleOptions,
  fetchSampleStats,
  fetchSamples
} from '@/api/pilot'

const route = useRoute()
const batches = ref<any[]>([])
const rows = ref<any[]>([])
const total = ref(0)
const dicts = ref<DictMap>({})
const stats = reactive({ total: 0, done: 0, consistent: 0, inconsistent: 0, rate: null as number | null })
const query = reactive({ keyword: '', batchId: 0, result: '', pageNum: 1, pageSize: 10 })

const create = reactive({ open: false, submitting: false })
const options = ref<any[]>([])
const form = reactive({
  batchId: 0,
  pilotProjectId: 0,
  dim: '',
  itemSort: null as number | null,
  aiConclusion: '',
  humanConclusion: '',
  sampleType: '',
  diffReason: '',
  remark: ''
})

const resultOptions = computed(() => dictItems(dicts.value, 'sample_result'))
const sampleTypeOptions = computed(() => dictItems(dicts.value, 'sample_type'))
const conclusionOptions = computed(() => dictItems(dicts.value, 'report_conclusion'))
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
const currentProject = computed(() => options.value.find((item) => item.pilotProjectId === form.pilotProjectId) || null)
const itemOptions = computed(() => currentProject.value?.items || [])
const consistency = computed<boolean | null>(() => {
  if (!form.aiConclusion || !form.humanConclusion) {
    return null
  }
  return form.aiConclusion === form.humanConclusion
})

function dictLabelOf(typeCode: string, code?: string | null) {
  if (!code) {
    return '—'
  }
  const hit = dictItems(dicts.value, typeCode).find((item) => item.code === code)
  return hit ? hit.name : code
}

function conclusionLabel(code?: string | null) {
  return dictLabelOf('report_conclusion', code)
}

function resultLabel(row: any) {
  if (row.status === 'PENDING' || row.consistent === null || row.consistent === undefined) {
    return dictLabelOf('sample_result', 'PENDING')
  }
  return row.consistent === 1 ? dictLabelOf('sample_result', 'CONSISTENT')
    : dictLabelOf('sample_result', 'INCONSISTENT')
}

function resultTag(row: any) {
  if (row.status === 'PENDING' || row.consistent === null || row.consistent === undefined) {
    return 'amber'
  }
  return row.consistent === 1 ? 'green' : 'red'
}

function rateText(value?: number | string | null) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  return `${Number(value)}%`
}

function shortTime(value?: string | null) {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(5, 16)
}

async function loadBatches() {
  const data = await fetchPilotBatches({ pageNum: 1, pageSize: 100 })
  batches.value = data.records || []
  if (!form.sampleType) {
    form.sampleType = sampleTypeOptions.value.length ? sampleTypeOptions.value[0].code : 'RANDOM'
  }
}

async function loadStats() {
  const data = await fetchSampleStats(query.batchId ? { batchId: query.batchId } : undefined)
  Object.assign(stats, {
    total: data.total || 0,
    done: data.done || 0,
    consistent: data.consistent || 0,
    inconsistent: data.inconsistent || 0,
    rate: data.rate ?? null
  })
}

async function loadList() {
  const data = await fetchSamples({
    keyword: query.keyword || undefined,
    batchId: query.batchId || undefined,
    result: query.result || undefined,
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
  load()
}

function onFilterBatch() {
  search()
}

function resetQuery() {
  Object.assign(query, { keyword: '', batchId: 0, result: '', pageNum: 1 })
  load()
}

function go(page: number) {
  const target = Math.min(pages.value, Math.max(1, page))
  if (target === query.pageNum) {
    return
  }
  query.pageNum = target
  loadList()
}

async function openCreate() {
  Object.assign(form, {
    batchId: query.batchId || 0,
    pilotProjectId: 0,
    dim: '',
    itemSort: null,
    aiConclusion: '',
    humanConclusion: '',
    sampleType: sampleTypeOptions.value.length ? sampleTypeOptions.value[0].code : 'RANDOM',
    diffReason: '',
    remark: ''
  })
  options.value = []
  create.open = true
  if (form.batchId) {
    await loadOptions(form.batchId)
  }
}

async function onBatchChange() {
  form.pilotProjectId = 0
  form.dim = ''
  form.aiConclusion = ''
  options.value = []
  if (form.batchId) {
    await loadOptions(form.batchId)
  }
}

async function loadOptions(batchId: number) {
  options.value = await fetchSampleOptions(batchId)
  if (!options.value.some((project) => project.items?.length)) {
    toast('该试点批次尚未产出可抽检的审核结论，请先启动并等待执行完成', 'warn')
  }
}

function onProjectChange() {
  form.dim = ''
  form.itemSort = null
  form.aiConclusion = ''
}

function onDimChange() {
  const item = itemOptions.value.find((row: any) => row.dim === form.dim)
  form.aiConclusion = item?.aiConclusion || ''
  form.itemSort = item?.itemSort ?? null
}

async function submitCreate() {
  if (!form.batchId) {
    toast('请选择试点批次', 'err')
    return
  }
  if (!form.pilotProjectId) {
    toast('请选择抽检项目', 'err')
    return
  }
  if (!form.dim) {
    toast('请选择审核项', 'err')
    return
  }
  if (!form.humanConclusion) {
    toast('请选择人工复核结论', 'err')
    return
  }
  if (consistency.value === false && !form.diffReason.trim()) {
    toast('AI 结论与人工结论不一致，请填写差异说明', 'err')
    return
  }
  create.submitting = true
  try {
    await createSample({
      batchId: form.batchId,
      pilotProjectId: form.pilotProjectId,
      dim: form.dim,
      itemSort: form.itemSort,
      aiConclusion: form.aiConclusion || undefined,
      humanConclusion: form.humanConclusion,
      sampleType: form.sampleType || undefined,
      diffReason: form.diffReason.trim() || undefined,
      remark: form.remark.trim() || undefined
    })
    create.open = false
    toast(consistency.value ? '抽检已保存：结论一致' : '抽检已保存：已记录不一致')
    await loadBatches()
    await load()
  } finally {
    create.submitting = false
  }
}

onMounted(async () => {
  dicts.value = await fetchDicts(['sample_result', 'sample_type', 'report_conclusion'])
  const batchId = Number(route.query.batchId)
  if (batchId) {
    query.batchId = batchId
  }
  await loadBatches()
  await load()
})
</script>
