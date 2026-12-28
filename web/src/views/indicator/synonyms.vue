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
      <div class="syn-filter-bar">
        <div class="syn-filters">
          <div class="syn-filter-item">
            <label>指标名称</label>
            <input
              v-model="query.indicatorName"
              class="syn-filter-control"
              placeholder="请输入指标名称"
              @keyup.enter="onSearch"
            />
          </div>
          <div class="syn-filter-item">
            <label>指标编码</label>
            <input
              v-model="query.indicatorCode"
              class="syn-filter-control syn-filter-code"
              placeholder="请输入编码"
              @keyup.enter="onSearch"
            />
          </div>
          <div class="syn-filter-item">
            <label>同义词</label>
            <input
              v-model="query.word"
              class="syn-filter-control"
              placeholder="请输入同义词"
              @keyup.enter="onSearch"
            />
          </div>
          <div class="syn-filter-item">
            <label>状态</label>
            <select v-model="query.status" class="filter-select syn-filter-status" @change="onSearch">
              <option value="">全部状态</option>
              <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="syn-filter-actions">
            <button class="btn primary small" @click="onSearch">查询</button>
            <button class="btn ghost small" @click="resetSearch">重置</button>
          </div>
        </div>
        <button v-perm="'indicator:syn:create'" class="btn primary small syn-create-btn" @click="openCreate">
          ＋ 新增词组
        </button>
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
            <td>{{ operatorName(group.operator) }}</td>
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
                <option v-for="item in selectOptions" :key="item.id" :value="item.id">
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
  fetchAvailableIndicatorOptions,
  fetchSynonymPage,
  fetchSynonymStats,
  updateSynonym,
  updateSynonymStatus
} from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const records = ref<any[]>([])
const total = ref(0)
const options = ref<any[]>([])
const editingOption = ref<any | null>(null)
const selectOptions = computed(() => {
  const current = editingOption.value
  if (current && !options.value.some((item) => item.id === current.id)) {
    return [current, ...options.value]
  }
  return options.value
})
const dicts = ref<DictMap>({})
const stats = reactive({ total: 0, enabled: 0, words: 0 })
const query = reactive({
  pageNum: 1,
  pageSize: 10,
  indicatorName: '',
  indicatorCode: '',
  word: '',
  status: ''
})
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
  options.value = await fetchAvailableIndicatorOptions()
}

async function load() {
  const result = await fetchSynonymPage({
    pageNum: query.pageNum,
    pageSize: query.pageSize,
    indicatorName: query.indicatorName.trim() || undefined,
    indicatorCode: query.indicatorCode.trim() || undefined,
    word: query.word.trim() || undefined,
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

/** 历史操作人快照可能把岗位/角色拼在姓名后的括号中，列表只展示姓名。 */
function operatorName(operator?: string | null) {
  if (!operator) return '—'
  const name = operator.replace(/\s*[（(][^（）()]*[）)]\s*$/g, '').trim()
  return name || '—'
}

function onSearch() {
  query.pageNum = 1
  load()
}

function resetSearch() {
  query.indicatorName = ''
  query.indicatorCode = ''
  query.word = ''
  query.status = ''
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

async function openCreate() {
  editingId.value = null
  editingOption.value = null
  await loadOptions()
  const target = options.value[0]
  if (!target) {
    toast('所有指标均已配置同义词组', 'warn')
    return
  }
  formState.indicatorId = target.id
  formState.status = 'ENABLED'
  formState.remark = ''
  formState.words = []
  formState.wordInput = ''
  formState.show = true
}

async function openEdit(group: any) {
  editingId.value = group.id
  editingOption.value = {
    id: group.indicatorId,
    code: group.indicatorCode,
    name: group.indicatorName,
    category: group.category
  }
  await loadOptions()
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
    editingOption.value = null
    await Promise.all([load(), loadStats(), loadOptions()])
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
    await Promise.all([load(), loadStats(), loadOptions()])
  } finally {
    deleting.value = false
  }
}

</script>

<style scoped>
.syn-filter-bar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.syn-filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px 16px;
  min-width: 0;
}

.syn-filter-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.syn-filter-item label {
  flex: none;
  font-size: 12.5px;
  color: #5b6675;
  white-space: nowrap;
}

.syn-filter-control {
  width: 168px;
  height: 32px;
  padding: 0 11px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  background: #fff;
  font-size: 12.5px;
  font-family: inherit;
  color: #374151;
  box-sizing: border-box;
}

.syn-filter-code {
  width: 132px;
}

.syn-filter-control:focus {
  outline: none;
  border-color: #185fa5;
  box-shadow: 0 0 0 2px rgba(24, 95, 165, 0.1);
}

.syn-filter-status {
  width: 112px;
}

.syn-filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.syn-create-btn {
  flex: none;
}

@media (max-width: 1280px) {
  .syn-create-btn {
    margin-left: 0;
  }
}
</style>
