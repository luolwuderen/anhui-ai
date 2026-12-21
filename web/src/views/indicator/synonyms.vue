<template>
  <div class="page">
    <div class="card">
      <h3>
        指标同义词组
        <span style="font-weight: 400; font-size: 12px; color: #6b7280; margin-left: 6px">共 {{ stats.total }} 组</span>
        <span style="font-weight: 400; font-size: 12px; color: #9ca3af; margin-left: 8px">
          启用 {{ stats.enabled }} 组 · 同义词 {{ stats.words }} 条
        </span>
      </h3>
      <div class="toolbar" style="margin-bottom: 16px">
        <input
          v-model="query.keyword"
          class="search"
          placeholder="指标名称 / 编码 / 同义词搜索"
          @input="onSearch"
        />
        <select v-model="query.status" class="filter-select" style="width: 112px" @change="onSearch">
          <option value="">全部状态</option>
          <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <button v-perm="'indicator:syn:test'" class="btn ghost small" style="margin-left: auto" @click="openTrial">
          同义词试算
        </button>
        <button v-perm="'indicator:syn:create'" class="btn primary small" @click="openCreate">＋ 新增词组</button>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 20%">指标名称</th>
            <th style="width: 108px; white-space: nowrap">编码</th>
            <th>同义词</th>
            <th style="width: 46px">数量</th>
            <th style="width: 66px">状态</th>
            <th style="width: 76px">操作人</th>
            <th style="width: 132px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="group in records" :key="group.id" class="syn-row">
            <td><b class="syn-nm">{{ group.indicatorName }}</b></td>
            <td>{{ group.indicatorCode }}</td>
            <td>
              <div v-if="group.words?.length" class="syn-words">
                <span v-for="word in group.words.slice(0, 4)" :key="word" class="syn-chip">{{ word }}</span>
                <span v-if="group.words.length > 4" class="syn-more">＋{{ group.words.length - 4 }}</span>
              </div>
              <span v-else style="font-size: 12px; color: #9ca3af">未配置同义词</span>
            </td>
            <td style="text-align: center">{{ group.words?.length || 0 }}</td>
            <td>
              <span class="tag" :class="group.status === 'ENABLED' ? 'green' : 'gray'">
                {{ statusLabel(group.status) }}
              </span>
            </td>
            <td>{{ group.operator || '—' }}</td>
            <td class="syn-ops">
              <a v-perm="'indicator:syn:update'" @click="openEdit(group)">编辑</a>
              <i style="font-style: normal; color: #d1d5db"> · </i>
              <a v-perm="'indicator:syn:status'" @click="toggle(group)">{{ group.status === 'ENABLED' ? '停用' : '启用' }}</a>
              <i style="font-style: normal; color: #d1d5db"> · </i>
              <a v-perm="'indicator:syn:delete'" style="color: #a32d2d" @click="askDelete(group)">删除</a>
            </td>
          </tr>
          <tr v-if="!records.length">
            <td colspan="7" class="syn-empty">没有匹配的词组，可点击「新增词组」</td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="pg-t">共 {{ total }} 条</span>
        <span class="pg-s">
          每页
          <select v-model.number="query.pageSize" @change="onPageSize">
            <option :value="10">10</option>
            <option :value="20">20</option>
            <option :value="50">50</option>
          </select>
          条
        </span>
        <button class="pg-b" :disabled="query.pageNum <= 1" @click="go(query.pageNum - 1)">‹</button>
        <button
          v-for="page in pageList"
          :key="page"
          class="pg-b"
          :class="{ on: page === query.pageNum }"
          @click="go(page)"
        >
          {{ page }}
        </button>
        <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="go(query.pageNum + 1)">›</button>
      </div>
    </div>

    <div v-if="formState.show" class="modal-mask" @click.self="formState.show = false">
      <div class="modal" style="width: 560px">
        <div class="modal-head">
          {{ editingId ? '编辑同义词组' : '新增同义词组' }}
          <span class="x" @click="formState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="form-grid">
            <div class="field">
              <label>指标名称 <em>*</em></label>
              <select v-model.number="formState.indicatorId">
                <option v-for="item in options" :key="item.id" :value="item.id">
                  {{ item.name }}（{{ item.code }}）
                </option>
              </select>
            </div>
            <div class="field">
              <label>状态 <em>*</em></label>
              <select v-model="formState.status">
                <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
          </div>
          <div class="field">
            <label>同义词 <em>*</em><span class="req-tip">（含指标本名）</span></label>
            <div class="syn-chipbox">
              <span v-for="(word, index) in formState.words" :key="`${word}-${index}`" class="syn-chip">
                {{ word }}<i @click="removeWord(index)">✕</i>
              </span>
              <span v-if="!formState.words.length" class="syn-ph">尚未录入同义词</span>
            </div>
            <div style="display: flex; gap: 8px; margin-top: 6px">
              <input
                v-model="formState.wordInput"
                placeholder="输入同义词，回车添加"
                style="flex: 1"
                @keydown.enter.prevent="addWord"
              />
              <button class="btn ghost small" @click="addWord">添加</button>
            </div>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>备注</label>
            <textarea v-model="formState.remark" rows="2"></textarea>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="formState.show = false">取消</button>
          <button class="btn primary" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存配置' }}</button>
        </div>
      </div>
    </div>

    <div v-if="trialState.show" class="modal-mask" @click.self="trialState.show = false">
      <div class="modal" style="width: 640px">
        <div class="modal-head">
          同义词匹配试算
          <span class="x" @click="trialState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>原文片段</label>
            <textarea
              v-model="trialState.text"
              rows="3"
              placeholder="粘贴材料原文，如：本项目概算总投资 401,328.44 万元，本息覆盖倍数 1.61"
              style="width: 100%; padding: 8px 10px; border: 1px solid #d1d5db; border-radius: 6px; font-size: 12.5px; font-family: inherit; line-height: 1.7; resize: vertical"
            ></textarea>
          </div>
          <div style="margin-top: 8px">
            <button class="btn primary small" :disabled="trialState.loading" @click="runTrial">
              {{ trialState.loading ? '试算中…' : '开始试算' }}
            </button>
          </div>
          <div v-if="trialState.result" style="margin-top: 12px">
            <div style="font-size: 11.5px; color: #6b7280; margin-bottom: 6px">归一化文本：</div>
            <div class="syn-mono">{{ trialState.result.normalized }}</div>
            <div v-if="!trialState.result.matched" style="margin-top: 10px; font-size: 12.5px; color: #a32d2d">
              {{ trialState.result.message }}
            </div>
            <template v-else>
              <table style="margin-top: 10px">
                <thead>
                  <tr>
                    <th style="width: 26%">命中原文</th>
                    <th style="width: 30%">归一到指标</th>
                    <th style="width: 104px">编码</th>
                    <th style="width: 92px">位置</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="hit in trialState.result.hits" :key="`${hit.indicatorCode}-${hit.word}`">
                    <td><b style="font-weight: 500">{{ hit.word }}</b></td>
                    <td>{{ hit.indicatorName }}</td>
                    <td style="white-space: nowrap">{{ hit.indicatorCode }}</td>
                    <td style="text-align: center; color: #6b7280; white-space: nowrap">第 {{ hit.position }} 字符</td>
                  </tr>
                </tbody>
              </table>
              <div style="margin-top: 8px; font-size: 12px; color: #0f6e56">{{ trialState.result.message }}</div>
            </template>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="trialState.show = false">关 闭</button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal" style="width: 440px">
        <div class="modal-head">
          删除同义词组
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d">
                删除词组「{{ deleteState.target?.indicatorName }}」后，其 {{ deleteState.target?.words?.length || 0 }}
                条同义词一并移除；历史审核结果不受影响。
              </div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="confirmDelete">{{ deleting ? '删除中…' : '确认删除' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  createSynonym,
  deleteSynonym,
  fetchIndicatorOptions,
  fetchSynonymPage,
  fetchSynonymStats,
  trialSynonym,
  updateSynonym,
  updateSynonymStatus
} from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const records = ref<any[]>([])
const total = ref(0)
const options = ref<any[]>([])
const dicts = ref<DictMap>({})
const stats = reactive({ total: 0, enabled: 0, words: 0 })
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', status: '' })
const saving = ref(false)
const deleting = ref(false)
const editingId = ref<number | null>(null)

const formState = reactive({
  show: false,
  indicatorId: undefined as number | undefined,
  status: 'ENABLED',
  remark: '',
  words: [] as string[],
  wordInput: ''
})
const trialState = reactive({ show: false, text: '', loading: false, result: null as any })
const deleteState = reactive<{ show: boolean; target: any }>({ show: false, target: null })

const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_synonym_status'))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, query.pageNum - 2)
  const end = Math.min(totalPages.value, start + 4)
  for (let page = start; page <= end; page++) {
    pages.push(page)
  }
  return pages
})

onMounted(async () => {
  await Promise.all([loadDicts(), loadOptions(), load(), loadStats()])
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['indicator_synonym_status'])
  } catch {
    dicts.value = {}
  }
}

async function loadOptions() {
  options.value = await fetchIndicatorOptions()
}

async function load() {
  const result = await fetchSynonymPage({
    pageNum: query.pageNum,
    pageSize: query.pageSize,
    keyword: query.keyword.trim() || undefined,
    status: query.status || undefined
  })
  records.value = result.records || []
  total.value = result.total || 0
}

async function loadStats() {
  const result = await fetchSynonymStats()
  stats.total = Number(result.total || 0)
  stats.enabled = Number(result.enabled || 0)
  stats.words = Number(result.words || 0)
}

function statusLabel(code?: string) {
  const items = statusOptions.value
  if (!items.length) {
    return code === 'DISABLED' ? '停用' : '启用'
  }
  return items.find((item) => item.code === code)?.name || (code === 'DISABLED' ? '停用' : '启用')
}

function onSearch() {
  query.pageNum = 1
  load()
}

function onPageSize() {
  query.pageNum = 1
  load()
}

function go(page: number) {
  if (page < 1 || page > totalPages.value) {
    return
  }
  query.pageNum = page
  load()
}

function openCreate() {
  const used = new Set(records.value.map((group) => group.indicatorId))
  const target = options.value.find((item) => !used.has(item.id)) || options.value[0]
  if (!target) {
    toast('指标库中暂无可关联的指标', 'warn')
    return
  }
  editingId.value = null
  formState.indicatorId = target.id
  formState.status = 'ENABLED'
  formState.remark = ''
  formState.words = []
  formState.wordInput = ''
  formState.show = true
}

function openEdit(group: any) {
  editingId.value = group.id
  formState.indicatorId = group.indicatorId
  formState.status = group.status
  formState.remark = group.remark || ''
  formState.words = [...(group.words || [])]
  formState.wordInput = ''
  formState.show = true
}

function normalize(word: string) {
  return word.replace(/[\s\u3000]/g, '').replace(/（/g, '(').replace(/）/g, ')').toLowerCase()
}

function addWord() {
  const word = formState.wordInput.trim()
  if (!word) {
    toast('请输入同义词', 'warn')
    return
  }
  if (formState.words.some((item) => normalize(item) === normalize(word))) {
    toast(`同义词「${word}」已存在`, 'warn')
    formState.wordInput = ''
    return
  }
  formState.words.push(word)
  formState.wordInput = ''
}

function removeWord(index: number) {
  formState.words.splice(index, 1)
}

async function save() {
  if (!formState.indicatorId) {
    toast('请选择指标名称', 'err')
    return
  }
  if (!formState.words.length) {
    toast('请至少录入一个同义词', 'err')
    return
  }
  saving.value = true
  try {
    const payload = {
      indicatorId: formState.indicatorId,
      status: formState.status,
      scope: '指标提取,规则判定',
      remark: formState.remark,
      words: formState.words
    }
    if (editingId.value) {
      await updateSynonym(editingId.value, payload)
    } else {
      await createSynonym(payload)
    }
    formState.show = false
    toast('同义词组已保存，指标提取与规则判定即时生效')
    await Promise.all([load(), loadStats()])
  } finally {
    saving.value = false
  }
}

async function toggle(group: any) {
  const target = group.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  await updateSynonymStatus(group.id, target)
  await Promise.all([load(), loadStats()])
  toast(`词组「${group.indicatorName}」已${target === 'ENABLED' ? '启用' : '停用'}`)
}

function askDelete(group: any) {
  deleteState.target = group
  deleteState.show = true
}

async function confirmDelete() {
  deleting.value = true
  try {
    await deleteSynonym(deleteState.target.id)
    deleteState.show = false
    toast(`词组「${deleteState.target.indicatorName}」已删除`)
    await Promise.all([load(), loadStats()])
  } finally {
    deleting.value = false
  }
}

function openTrial() {
  trialState.result = null
  trialState.show = true
}

async function runTrial() {
  if (!trialState.text.trim()) {
    toast('请输入原文片段', 'warn')
    return
  }
  trialState.loading = true
  try {
    trialState.result = await trialSynonym(trialState.text.trim())
  } finally {
    trialState.loading = false
  }
}
</script>
