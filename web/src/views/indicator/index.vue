<template>
  <div class="page">
    <div class="split">
      <div class="card">
        <h3>指标分类树</h3>
        <div class="toolbar" style="margin-bottom: 8px">
          <select
            v-model="categoryFilter"
            class="filter-select"
            style="flex: 1; min-width: 0; width: 100%"
            @change="loadTree"
          >
            <option value="">全部分类</option>
            <option v-for="group in categoryOptions" :key="group.category" :value="group.category">
              {{ group.name }}
            </option>
          </select>
        </div>
        <input
          v-model="keyword"
          class="search"
          style="width: 100%; margin-bottom: 8px"
          placeholder="模糊查询指标名称..."
          @input="loadTree"
        />
        <div class="tree" style="max-height: 470px; overflow-y: auto">
          <template v-for="group in groups" :key="group.id">
            <div class="tree-node l1" @click="toggle(group.id)">
              <span>{{ collapsed[group.id] && !keyword && !categoryFilter ? '▶' : '▾' }} {{ group.name }}</span>
              <span class="count">{{ group.items.length }}</span>
            </div>
            <template v-if="!collapsed[group.id] || keyword || categoryFilter">
              <div
                v-for="item in group.items"
                :key="item.id"
                class="tree-node l2"
                :class="{ sel: form.id === item.id, 'is-off': item.status === 'DISABLED' }"
                @click="selectItem(item)"
              >
                <span class="ind-code">{{ item.code }}</span>
                <span class="ind-nm">{{ item.name }}</span>
                <span
                  v-if="item.status !== 'ENABLED'"
                  class="ind-st"
                  :class="item.status === 'DISABLED' ? 'off' : 'draft'"
                >
                  {{ statusLabel(item.status) }}
                </span>
              </div>
            </template>
          </template>
          <div v-if="!groups.length" style="font-size: 12px; color: #9ca3af; padding: 10px 8px">
            未检索到匹配指标，请调整关键字或分类条件。
          </div>
        </div>
        <div style="border-top: 1px solid #eceade; margin-top: 10px; padding-top: 8px; text-align: right">
          <span id="ind-count" style="font-size: 11.5px; color: #6b7280; white-space: nowrap">
            <template v-if="filtering">
              命中 {{ stats.hit }} 项 · 启用 {{ stats.enabled }} / 停用 {{ stats.disabled }} / 草稿 {{ stats.draft }}
            </template>
            <template v-else>
              共 {{ stats.total }} 个末级指标 ·
              <span style="color: #1a6c5c">启用 {{ stats.enabled }}</span> /
              <span style="color: #6b7280">停用 {{ stats.disabled }}</span> /
              <span style="color: #b97324">草稿 {{ stats.draft }}</span>
            </template>
          </span>
        </div>
        <div style="display: flex; align-items: center; gap: 10px; margin-top: 8px">
          <button v-perm="'indicator:create'" class="btn primary" style="flex: 1.5; justify-content: center; white-space: nowrap" @click="openCreate">
            ＋ 新增指标
          </button>
          <button v-perm="'indicator:import'" class="btn ghost" style="flex: 1; justify-content: center; white-space: nowrap" @click="openImport">
            导入
          </button>
          <a style="font-size: 12.5px; white-space: nowrap; cursor: pointer" @click="openEvaluation">评测报告</a>
          <a style="font-size: 12.5px; white-space: nowrap; cursor: pointer" @click="toggleAll">展开/收起</a>
        </div>
      </div>

      <div class="card">
        <h3 style="margin-bottom: 8px">
          指标配置
          <span style="font-weight: 400; font-size: 13px; color: #4b5563">
            　{{ form.id ? `${form.name}（${currentGroupName}）` : '—' }}
          </span>
          <span v-if="form.id" class="ind-log-inline">
            <span>最近更新 {{ formatTime(form.updateTime) }}　<span class="who">by {{ form.updatedBy || '—' }}</span></span>
          </span>
        </h3>
        <div class="ind-ops">
          <span class="tag" :class="statusTag(form.status)">{{ statusLabel(form.status) }}</span>
          <span style="margin-left: auto" class="row-flex">
            <button v-perm="'indicator:status'" class="btn ghost small" :disabled="!form.id" @click="toggleStatus">
              {{ form.status === 'ENABLED' ? '停用' : '启用' }}
            </button>
            <button v-perm="'indicator:test'" class="btn ghost small" :disabled="!form.id" @click="openTest">试提取</button>
            <button class="btn ghost small" :disabled="!form.id" @click="resetForm">重置</button>
            <button v-perm="'indicator:move'" class="btn ghost small" :disabled="!form.id" @click="openMove">调整归属</button>
            <button v-perm="'indicator:delete'" class="btn danger small" :disabled="!form.id" @click="askDelete">删除</button>
            <button v-perm="'indicator:update'" class="btn primary small" :disabled="!form.id" @click="save">保存配置</button>
          </span>
        </div>
        <div class="form-grid">
          <div class="field">
            <label>指标编码 <em>*</em></label>
            <input v-model="form.code" />
          </div>
          <div class="field">
            <label>指标名称 <em>*</em></label>
            <input v-model="form.name" />
          </div>
          <div class="field">
            <label>提取方式 <em>*</em></label>
            <select v-model="form.extractMode">
              <option value="">未选择</option>
              <option v-for="item in extractModes" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>指标状态 <em>*</em></label>
            <select v-model="form.status">
              <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
        </div>
        <div class="er-sec">
          提取配置
          <span class="tag" :class="form.extractMode === 'SQL' ? 'gray' : form.extractMode === 'LLM' ? 'blue' : 'amber'">
            {{ extractLabel(form.extractMode) }}
          </span>
        </div>
        <div v-if="form.extractMode === 'LLM'">
          <div class="form-grid">
            <div class="field">
              <label>片段提取方式</label>
              <select v-model="form.fragmentMode">
                <option v-for="item in fragmentModes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
            <div class="field">
              <label>API-KEY 类型</label>
              <input :value="form.apiKeyType || '按所选模型服务配置（取值见「模型与检索配置」）'" readonly style="background: #f7f9fc; color: #4b5563" />
            </div>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>AI 指标提取提示词</label>
            <textarea v-model="form.promptExtract" rows="3"></textarea>
          </div>
        </div>
        <div v-else-if="form.extractMode === 'SQL'">
          <div class="form-grid" style="margin-bottom: 0">
            <div class="field">
              <label>指标字段</label>
              <input v-model="form.fieldName" />
            </div>
            <div class="field">
              <label>SQL 取数语句</label>
              <input v-model="form.sqlText" />
            </div>
          </div>
        </div>
        <div v-else class="ind-st-note">请选择提取方式：大模型提取用于非结构化材料抽取，SQL 提取用于项目信息表取数。</div>
      </div>
    </div>

    <div v-if="createState.show" class="modal-mask" @click.self="createState.show = false">
      <div class="modal" style="width: 460px">
        <div class="modal-head">
          新增指标
          <span class="x" @click="createState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>指标级次 <em>*</em></label>
            <select v-model.number="createState.level">
              <option :value="2">二级指标</option>
              <option :value="1">一级指标</option>
            </select>
          </div>
          <div v-if="createState.level === 2" class="field">
            <label>上级指标名称 <em>*</em></label>
            <select v-model.number="createState.parentId">
              <option v-for="group in categoryOptions" :key="group.id" :value="group.id">{{ group.name }}</option>
            </select>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>指标名称 <em>*</em></label>
            <input v-model="createState.name" placeholder="如：绩效目标表规范性" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="createState.show = false">取消</button>
          <button class="btn primary" :disabled="creating" @click="confirmCreate">{{ creating ? '新增中…' : '新 增' }}</button>
        </div>
      </div>
    </div>

    <div v-if="moveState.show" class="modal-mask" @click.self="moveState.show = false">
      <div class="modal" style="width: 480px">
        <div class="modal-head">
          调整层级归属 — {{ form.name }}
          <span class="x" @click="moveState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>当前指标</label>
            <div style="font-size: 12.5px; line-height: 1.8; padding: 8px 10px; background: #f7f5ef; border: 1px solid #e5e2d8; border-radius: 6px">
              <b>{{ form.name }}</b>（{{ form.code }}）　当前归属：<b>{{ currentGroupName }}</b>
            </div>
          </div>
          <div class="field">
            <label>调整后归属一级分类</label>
            <select v-model.number="moveState.targetParentId">
              <option v-for="group in moveTargets" :key="group.id" :value="group.id">
                {{ group.name }}（{{ group.items.length }} 项）
              </option>
            </select>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>编码处理策略</label>
            <select v-model="moveState.keepCode">
              <option :value="false">按目标分类重新编码</option>
              <option :value="true">保留原编码</option>
            </select>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="moveState.show = false">取消</button>
          <button class="btn primary" :disabled="moving" @click="confirmMove">{{ moving ? '调整中…' : '确认调整' }}</button>
        </div>
      </div>
    </div>

    <div v-if="testState.show" class="modal-mask" @click.self="testState.show = false">
      <div class="modal" style="width: 680px">
        <div class="modal-head">
          试提取 — {{ form.name }}（{{ form.code }}）
          <span class="x" @click="testState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="form.extractMode !== 'SQL'" class="field">
            <label>样例材料（数据来源：{{ form.docName || '材料库' }}）</label>
            <select v-model="testState.sample">
              <option v-for="sample in sampleOptions" :key="sample" :value="sample">{{ sample }}</option>
            </select>
          </div>
          <div v-else class="ind-st-note" style="margin-bottom: 10px">
            将执行 SQL 取数：{{ form.sqlText || '—' }}（项目编码 3401002026001）
          </div>
          <div style="display: flex; gap: 8px; margin-bottom: 12px">
            <button class="btn primary small" :disabled="testState.loading" @click="runTest">
              {{ testState.loading ? '提取中…' : '开始试提取' }}
            </button>
            <span style="font-size: 11.5px; color: #8a94a6; align-self: center">试提取结果不写入正式指标值</span>
          </div>
          <div v-if="testState.result" style="border: 1px solid #e5e7eb; border-radius: 10px; overflow: hidden">
            <div style="display: flex; align-items: stretch">
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">指标值</div>
                <div style="font-size: 15px; font-weight: 700; color: #111827; line-height: 1.5; word-break: break-all">
                  {{ testState.result.value }}{{ testState.result.unit ? ` ${testState.result.unit}` : '' }}
                </div>
              </div>
              <div style="width: 1px; background: #f0f0ec"></div>
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">置信度</div>
                <div style="font-size: 15px; font-weight: 700; color: #16a34a">{{ testState.result.confidence }}</div>
              </div>
              <div style="width: 1px; background: #f0f0ec"></div>
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">定位 / 耗时</div>
                <div style="font-size: 12px; color: #374151; line-height: 1.9">
                  {{ testState.result.sourceDoc }}
                  <template v-if="testState.result.sourcePage"> P{{ testState.result.sourcePage }}</template>
                  <br />耗时 {{ testState.result.elapsedMs }} ms
                </div>
              </div>
            </div>
            <div style="border-top: 1px solid #f0f0ec; background: #fffcf3; padding: 10px 14px; font-size: 12px; line-height: 1.9">
              <b style="color: #92400e">原文片段　</b>
              <span style="background: #fde68a; padding: 1px 4px; border-radius: 3px">{{ testState.result.sourceFragment }}</span>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="testState.show = false">关 闭</button>
        </div>
      </div>
    </div>

    <div v-if="importState.show" class="modal-mask" @click.self="importState.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          导入指标
          <span class="x" @click="importState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="imp-line">
            <span class="imp-ix">1</span>
            <div class="imp-tx">
              <b>下载模板</b>
              <span>模板列：一级分类 / 指标名称 / 片段提取方式 / 提取方式 / 说明</span>
            </div>
            <button class="btn ghost small" @click="downloadTemplate">下载模板</button>
          </div>
          <div class="imp-line">
            <span class="imp-ix">2</span>
            <b style="font-size: 12.5px; color: #1f2937; white-space: nowrap">选择文件</b>
            <div class="imp-file">
              <input ref="importInput" type="file" accept=".xlsx,.xls" @change="onImportFile" />
              <button class="btn primary small" style="white-space: nowrap" :disabled="parsing" @click="parseImport">
                {{ parsing ? '解析中…' : '解析预览' }}
              </button>
            </div>
          </div>
          <div v-if="importState.preview">
            <div class="imp-line on" style="margin-bottom: 8px">
              <span class="imp-ix">3</span>
              <div class="imp-tx"><b>解析预览</b></div>
              <a style="font-size: 12px; white-space: nowrap; cursor: pointer" @click="parseImport">重新解析</a>
            </div>
            <div class="imp-sum">
              <span>读取 <b>{{ importState.preview.total }}</b> 行</span>
              <span>可导入 <b>{{ importState.preview.okCount }}</b> 项</span>
              <span>跳过 <b style="color: #b42318">{{ importState.preview.skipCount }}</b> 项</span>
              <span style="margin-left: auto; color: #8a94a6">编码按分类自动预分配</span>
            </div>
            <div style="max-height: 236px; overflow: auto; border: 1px solid #eef2f7; border-radius: 8px">
              <table class="imp-tb">
                <thead>
                  <tr>
                    <th>一级分类</th>
                    <th>指标名称</th>
                    <th style="width: 130px">预分配编码</th>
                    <th style="width: 110px">导入后</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in importState.preview.rows" :key="row.rowNo">
                    <td>{{ row.category }}</td>
                    <td>{{ row.name }}</td>
                    <td>
                      <span v-if="row.status === 'OK'"><span class="tag green">{{ row.preCode }}</span></span>
                      <span v-else class="tag red">{{ row.reason }}</span>
                    </td>
                    <td>
                      <span v-if="row.status === 'OK'" class="tag blue">草稿</span>
                      <span v-else class="tag gray">不导入</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="importState.show = false">取消</button>
          <button class="btn primary" :disabled="!importState.preview || importing" @click="confirmImport">
            {{ importing ? '导入中…' : '确认导入' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="evalState.show" class="modal-mask" @click.self="evalState.show = false">
      <div class="modal" style="width: 760px">
        <div class="modal-head">
          指标评测报告 V1
          <span class="x" @click="evalState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <template v-if="evalState.report && evalState.report.batchNo">
            <div class="imp-sum" style="gap: 22px">
              <span>评测批次 <b>{{ evalState.report.batchNo }}</b></span>
              <span>指标数 <b>{{ evalState.report.indicatorCount }}</b></span>
              <span>平均准确率 <b>{{ percent(evalState.report.accuracy) }}</b></span>
              <span>平均漏取率 <b style="color: #b42318">{{ percent(evalState.report.missRate) }}</b></span>
            </div>
            <div style="max-height: 300px; overflow: auto; border: 1px solid #eef2f7; border-radius: 8px">
              <table class="imp-tb">
                <thead>
                  <tr>
                    <th style="width: 130px">指标编码</th>
                    <th>指标名称</th>
                    <th style="width: 66px">样本数</th>
                    <th style="width: 60px">取到</th>
                    <th style="width: 60px">漏取</th>
                    <th style="width: 88px">准确率</th>
                    <th style="width: 88px">漏取率</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in evalState.report.records" :key="row.id">
                    <td style="white-space: nowrap">{{ row.indicatorCode }}</td>
                    <td>{{ row.indicatorName }}</td>
                    <td style="text-align: center">{{ row.sampleTotal }}</td>
                    <td style="text-align: center">{{ row.hitCount }}</td>
                    <td style="text-align: center; color: #b42318">{{ row.missCount }}</td>
                    <td>{{ percent(row.accuracy) }}</td>
                    <td>{{ percent(row.missRate) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </template>
          <div v-else class="syn-empty">暂无评测数据，点击「重新评测」生成</div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="evalState.show = false">关 闭</button>
          <button class="btn primary" :disabled="evalState.loading" @click="runEval">
            {{ evalState.loading ? '评测中…' : '重新评测' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal" style="width: 440px">
        <div class="modal-head">
          删除指标
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d">确定删除指标「{{ form.name }}」（{{ form.code }}）吗？已被流程引用的指标不可删除。</div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="confirmDelete">{{ deleting ? '删除中…' : '删除' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  confirmIndicatorImport,
  createIndicator,
  deleteIndicator,
  fetchEvaluationReport,
  fetchIndicator,
  fetchIndicatorTree,
  moveIndicator,
  previewIndicatorImport,
  runEvaluation,
  testIndicator,
  updateIndicator,
  updateIndicatorStatus
} from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const groups = ref<any[]>([])
const categoryOptions = ref<any[]>([])
const categoryFilter = ref('')
const keyword = ref('')
const collapsed = reactive<Record<number, boolean>>({})
const stats = reactive({ total: 0, hit: 0, enabled: 0, disabled: 0, draft: 0 })
const dicts = ref<DictMap>({})

const form = reactive<any>({
  id: null,
  code: '',
  name: '',
  category: '',
  extractMode: '',
  status: 'ENABLED',
  fragmentMode: 'KB',
  apiKeyType: '',
  promptExtract: '',
  fieldName: '',
  sqlText: '',
  docName: '',
  updateTime: '',
  updatedBy: ''
})
let snapshot = ''

const creating = ref(false)
const moving = ref(false)
const deleting = ref(false)
const parsing = ref(false)
const importing = ref(false)
const importInput = ref<HTMLInputElement | null>(null)

const createState = reactive({ show: false, level: 2, parentId: undefined as number | undefined, name: '' })
const moveState = reactive({ show: false, targetParentId: undefined as number | undefined, keepCode: false })
const testState = reactive({ show: false, sample: '', loading: false, result: null as any })
const importState = reactive({ show: false, file: null as File | null, preview: null as any })
const evalState = reactive({ show: false, loading: false, report: null as any })
const deleteState = reactive({ show: false })

const sampleOptions = [
  'CZB-2026-0305《XX水库工程项目》实施方案.docx（任务材料库）',
  'CZB-2026-0306《XX道路改造项目》实施方案.docx（任务材料库）'
]

const extractModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_extract_mode'))
const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_status'))
const fragmentModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_fragment_mode'))
const filtering = computed(() => !!keyword.value.trim() || !!categoryFilter.value)
const currentGroupName = computed(() => {
  const group = groups.value.find((item) => item.items?.some((child: any) => child.id === form.id))
  return group?.name || '—'
})
const moveTargets = computed(() => categoryOptions.value.filter((group) => group.category !== form.category))

onMounted(async () => {
  await Promise.all([loadDicts(), loadTree()])
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['indicator_extract_mode', 'indicator_status', 'indicator_fragment_mode'])
  } catch {
    dicts.value = {}
  }
}

async function loadTree() {
  const tree = await fetchIndicatorTree({
    category: categoryFilter.value || undefined,
    keyword: keyword.value.trim() || undefined
  })
  groups.value = tree.groups || []
  stats.total = tree.total || 0
  stats.hit = tree.hit || 0
  stats.enabled = tree.enabled || 0
  stats.disabled = tree.disabled || 0
  stats.draft = tree.draft || 0
  if (!categoryFilter.value && !keyword.value.trim()) {
    categoryOptions.value = groups.value.map((group) => ({
      id: group.id,
      category: group.category,
      name: group.name,
      items: group.items
    }))
  }
  if (!form.id) {
    const first = groups.value.find((group) => group.items?.length)?.items?.[0]
    if (first) {
      selectItem(first)
    }
  }
}

function toggle(id: number) {
  collapsed[id] = !collapsed[id]
}

function toggleAll() {
  const anyOpen = groups.value.some((group) => !collapsed[group.id] && group.items.length)
  groups.value.forEach((group) => {
    collapsed[group.id] = anyOpen
  })
}

function selectItem(item: any) {
  Object.assign(form, item)
  snapshot = JSON.stringify(form)
}

function statusFallback(code?: string) {
  return code === 'ENABLED' ? '启用' : code === 'DISABLED' ? '停用' : code === 'DRAFT' ? '草稿' : '—'
}

function statusLabel(code?: string) {
  const items = statusOptions.value
  if (!items.length) {
    return statusFallback(code)
  }
  return items.find((item) => item.code === code)?.name || statusFallback(code)
}

function statusTag(code?: string) {
  return code === 'ENABLED' ? 'green' : code === 'DISABLED' ? 'gray' : 'amber'
}

function extractLabel(code?: string) {
  const items = extractModes.value
  return items.find((item) => item.code === code)?.name || (code === 'SQL' ? 'SQL提取' : code === 'LLM' ? '大模型提取' : '未选择')
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function save() {
  if (!form.id) {
    toast('请先在左侧选择指标', 'warn')
    return
  }
  if (!form.name?.trim() || !form.code?.trim()) {
    toast('指标名称与编码不能为空', 'err')
    return
  }
  if (!form.extractMode) {
    toast('请先选择提取方式', 'err')
    return
  }
  await updateIndicator(form.id, {
    name: form.name.trim(),
    code: form.code.trim(),
    extractMode: form.extractMode,
    status: form.status,
    fragmentMode: form.fragmentMode,
    promptSegment: form.promptSegment,
    promptExtract: form.promptExtract,
    fieldName: form.fieldName,
    sqlText: form.sqlText,
    remark: form.remark
  })
  await refreshCurrent()
  toast(`指标「${form.name}」配置已保存（状态：${statusLabel(form.status)}）`)
}

async function refreshCurrent() {
  const detail = await fetchIndicator(form.id)
  Object.assign(form, detail)
  snapshot = JSON.stringify(form)
  await loadTree()
}

async function toggleStatus() {
  const target = form.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  await updateIndicatorStatus(form.id, target)
  await refreshCurrent()
  toast(`指标「${form.name}」已${target === 'ENABLED' ? '启用' : '停用'}`)
}

function resetForm() {
  if (!snapshot) {
    return
  }
  Object.assign(form, JSON.parse(snapshot))
  toast('配置已重置为上次保存的版本')
}

function openCreate() {
  createState.level = 2
  createState.parentId = groups.value[0]?.id || categoryOptions.value[0]?.id
  createState.name = ''
  createState.show = true
}

async function confirmCreate() {
  if (!createState.name.trim()) {
    toast('请填写指标名称', 'err')
    return
  }
  creating.value = true
  try {
    const created = await createIndicator({
      level: createState.level,
      parentId: createState.level === 2 ? createState.parentId : undefined,
      name: createState.name.trim(),
      status: 'DRAFT'
    })
    createState.show = false
    if (createState.level === 1) {
      toast(`一级指标分类「${createState.name.trim()}」已新增`)
    } else {
      toast(`指标「${createState.name.trim()}」已新增（草稿）`)
    }
    await loadTree()
    if (created?.level === 2) {
      selectItem(created)
    }
  } finally {
    creating.value = false
  }
}

function openMove() {
  moveState.targetParentId = moveTargets.value[0]?.id
  moveState.keepCode = false
  moveState.show = true
}

async function confirmMove() {
  if (!moveState.targetParentId) {
    toast('请选择目标分类', 'warn')
    return
  }
  moving.value = true
  try {
    const moved = await moveIndicator(form.id, {
      targetParentId: moveState.targetParentId,
      keepCode: moveState.keepCode
    })
    moveState.show = false
    toast(`指标「${moved.name}」层级归属已调整，编码 ${moved.code}`)
    await loadTree()
    selectItem(moved)
  } finally {
    moving.value = false
  }
}

function openTest() {
  if (!form.extractMode) {
    toast('请先选择提取方式', 'warn')
    return
  }
  testState.sample = sampleOptions[0]
  testState.result = null
  testState.show = true
  if (form.extractMode === 'SQL') {
    runTest()
  }
}

async function runTest() {
  testState.loading = true
  try {
    testState.result = await testIndicator(form.id, {
      sample: form.extractMode === 'SQL' ? undefined : testState.sample,
      projectCode: '3401002026001'
    })
  } finally {
    testState.loading = false
  }
}

function askDelete() {
  deleteState.show = true
}

async function confirmDelete() {
  deleting.value = true
  try {
    await deleteIndicator(form.id)
    deleteState.show = false
    toast(`指标「${form.name}」已删除`)
    form.id = null
    snapshot = ''
    await loadTree()
  } finally {
    deleting.value = false
  }
}

function openImport() {
  importState.file = null
  importState.preview = null
  importState.show = true
}

function downloadTemplate() {
  toast('已下载：指标导入模板.xlsx')
}

function onImportFile(event: Event) {
  importState.file = (event.target as HTMLInputElement).files?.[0] || null
  importState.preview = null
}

async function parseImport() {
  if (!importState.file) {
    toast('请先选择 Excel 文件', 'warn')
    return
  }
  parsing.value = true
  try {
    importState.preview = await previewIndicatorImport(importState.file)
  } finally {
    parsing.value = false
  }
}

async function confirmImport() {
  if (!importState.preview) {
    toast('请先点击「解析预览」', 'warn')
    return
  }
  importing.value = true
  try {
    const added = await confirmIndicatorImport(importState.preview.rows || [])
    importState.show = false
    toast(`导入完成：新增 ${added} 项`)
    await loadTree()
  } finally {
    importing.value = false
  }
}

function percent(value: any) {
  return value == null ? '—' : `${(Number(value) * 100).toFixed(2)}%`
}

async function openEvaluation() {
  evalState.show = true
  evalState.report = await fetchEvaluationReport()
}

async function runEval() {
  evalState.loading = true
  try {
    evalState.report = await runEvaluation()
    toast(`指标评测完成：${evalState.report.indicatorCount} 项指标，平均准确率 ${percent(evalState.report.accuracy)}`)
  } finally {
    evalState.loading = false
  }
}
</script>
