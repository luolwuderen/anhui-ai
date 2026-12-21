<template>
  <div class="page">
    <div class="card">
      <div class="pi-hd">
        <div>
          <div class="sec-title">提示词迭代</div>
        </div>
        <div class="pi-ctrl">
          <select v-model="sceneFilter">
            <option value="">全部场景</option>
            <option v-for="item in scenes" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
          <button class="btn ghost small" :disabled="loading" @click="loadPrompts">刷新</button>
        </div>
      </div>

      <div class="pi-tabs">
        <div class="pi-tab" :class="{ on: activeTab === 'version' }" @click="activeTab = 'version'">版本管理</div>
        <div class="pi-tab" :class="{ on: activeTab === 'ab' }" @click="openAbTab">A/B 对比</div>
      </div>

      <div v-show="activeTab === 'version'">
        <div class="stat-row" style="margin-bottom: 14px">
          <div class="stat">
            <div class="num">{{ visiblePrompts.length }}</div>
            <div class="lbl">纳管版本</div>
          </div>
          <div class="stat green">
            <div class="num">{{ visibleGroups.length }}</div>
            <div class="lbl">场景单元</div>
          </div>
          <div class="stat">
            <div class="num">{{ publishedCount }}</div>
            <div class="lbl">生效版本</div>
          </div>
          <div class="stat" :class="{ amber: draftCount > 0 }">
            <div class="num">{{ draftCount }}</div>
            <div class="lbl">草稿待发布</div>
          </div>
        </div>

        <div class="pi-ops">
          <button v-perm="'ai:prompt:manage'" class="btn primary small" @click="openCreate">＋ 新建草稿</button>
          <span class="pi-hint">占位符用双花括号包裹变量名，发布前的草稿可反复编辑</span>
        </div>

        <div v-for="group in visibleGroups" :key="group.key" class="pi-panel" style="margin-top: 12px">
          <div class="pi-panel-hd">
            <span class="sec-title">{{ group.title }}</span>
            <span class="tag" :class="group.effective ? 'green' : 'gray'">
              {{ group.effective ? `生效 v${group.effective.version}` : '未发布' }}
            </span>
            <span class="pi-hint">占位符：{{ group.variables || '—' }}</span>
          </div>
          <table class="pi-tb">
            <thead>
              <tr>
                <th style="width: 70px">版本</th>
                <th style="width: 90px">状态</th>
                <th style="width: 100px">来源</th>
                <th style="width: 130px">操作人</th>
                <th style="width: 150px">发布时间</th>
                <th style="width: 150px">更新时间</th>
                <th>备注</th>
                <th style="width: 230px; text-align: center">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in group.versions" :key="item.id">
                <td>v{{ item.version }}</td>
                <td>
                  <span class="tag" :class="statusTag(item.status)">{{ item.statusName || item.status }}</span>
                </td>
                <td>{{ item.builtin ? '内置默认' : '人工维护' }}</td>
                <td>{{ item.operator || '—' }}</td>
                <td>{{ formatTime(item.publishTime) }}</td>
                <td>{{ formatTime(item.updateTime) }}</td>
                <td class="pi-remark">{{ item.remark || '—' }}</td>
                <td class="pi-opc">
                  <a @click="openPreview(item)">查看</a>
                  <template v-if="item.status === 'DRAFT'">
                    <i>·</i>
                    <a v-perm="'ai:prompt:manage'" @click="openEdit(item)">编辑</a>
                    <i>·</i>
                    <a v-perm="'ai:prompt:manage'" @click="publish(item)">发布</a>
                    <i>·</i>
                    <a v-perm="'ai:prompt:manage'" class="danger" @click="askDelete(item)">删除</a>
                  </template>
                  <template v-else>
                    <i>·</i>
                    <a v-perm="'ai:prompt:manage'" @click="copy(item)">复制为新草稿</a>
                  </template>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="!visibleGroups.length" class="pi-empty">暂无纳管提示词版本</div>
      </div>

      <div v-show="activeTab === 'ab'">
        <div class="pi-panel">
          <div class="pi-panel-hd">
            <span class="sec-title">对比配置</span>
          </div>
          <div class="pi-form">
            <label class="pi-field">
              <span>场景</span>
              <select v-model="ab.scene" @change="onAbSceneChange">
                <option v-for="item in scenes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label class="pi-field">
              <span>变体</span>
              <select v-model="ab.variant" @change="onAbVariantChange">
                <option v-for="item in abVariantOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label class="pi-field">
              <span>对比方式</span>
              <select v-model="ab.mode">
                <option value="TRIAL">试跑对比</option>
                <option value="BATCH">问题集批量</option>
              </select>
            </label>
          </div>
          <div class="pi-form">
            <label class="pi-field">
              <span>基准版本</span>
              <select v-model="ab.basePromptId">
                <option value="">请选择</option>
                <option v-for="item in abVersions" :key="item.id" :value="item.id">
                  v{{ item.version }} · {{ item.statusName || item.status }}
                </option>
              </select>
            </label>
            <label class="pi-check">
              <input v-model="ab.baseThinking" type="checkbox" />
              基准开启思考
            </label>
            <label class="pi-field">
              <span>对比版本</span>
              <select v-model="ab.targetPromptId">
                <option value="">请选择</option>
                <option v-for="item in abVersions" :key="item.id" :value="item.id">
                  v{{ item.version }} · {{ item.statusName || item.status }}
                </option>
              </select>
            </label>
            <label class="pi-check">
              <input v-model="ab.targetThinking" type="checkbox" />
              对比开启思考
            </label>
          </div>

          <div v-if="ab.mode === 'TRIAL'" class="pi-form pi-form-col">
            <label v-for="name in abUnitVariables" :key="name" class="pi-field">
              <span>{{ varLabel(name) }}（{{ name }}）</span>
              <textarea v-model="ab.input[name]" rows="2" :placeholder="varPlaceholder(name)"></textarea>
            </label>
            <div v-if="!abUnitVariables.length" class="pi-empty">该单元未声明占位符，无需录入试跑输入</div>
          </div>
          <div v-else class="pi-form">
            <label class="pi-field">
              <span>知识库</span>
              <select v-model="ab.libId">
                <option value="">全部知识库</option>
                <option v-for="lib in libs" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
              </select>
            </label>
            <label class="pi-field">
              <span>召回条数</span>
              <select v-model.number="ab.topK">
                <option :value="3">Top 3</option>
                <option :value="5">Top 5</option>
                <option :value="10">Top 10</option>
              </select>
            </label>
            <label class="pi-field">
              <span>对比题数</span>
              <select v-model.number="ab.limit">
                <option :value="5">5 题</option>
                <option :value="10">10 题</option>
                <option :value="20">20 题</option>
              </select>
            </label>
          </div>

          <div class="pi-run">
            <button v-perm="'ai:prompt:run'" class="btn primary small" :disabled="ab.running" @click="runAb">
              {{ ab.running ? '对比中…' : '执行对比' }}
            </button>
            <span class="pi-hint">{{ abHint }}</span>
          </div>
        </div>

        <div v-if="abResult" class="pi-panel" style="margin-top: 14px">
          <div class="pi-panel-hd">
            <span class="sec-title">对比结果</span>
            <span class="tag">{{ abResult.modeName || abResult.mode }}</span>
            <span class="pi-hint">
              {{ abResult.abNo }} · 基准 v{{ abResult.baseVersion }}{{ abResult.baseThinking ? '（思考开）' : '' }} → 对比
              v{{ abResult.targetVersion }}{{ abResult.targetThinking ? '（思考开）' : '' }} · {{ abResult.operator || '—' }}
            </span>
          </div>
          <div class="stat-row" style="margin-bottom: 12px">
            <div class="stat">
              <div class="num">{{ pct(abResult.baseKeywordRate) }}</div>
              <div class="lbl">基准要点覆盖率</div>
            </div>
            <div class="stat green">
              <div class="num">{{ pct(abResult.targetKeywordRate) }}</div>
              <div class="lbl">对比要点覆盖率</div>
            </div>
            <div class="stat" :class="deltaClass">
              <div class="num">{{ pp(abResult.keywordRateDelta) }}</div>
              <div class="lbl">覆盖率变化</div>
            </div>
            <div class="stat">
              <div class="num">{{ abResult.baseFullHitCount ?? 0 }} / {{ abResult.targetFullHitCount ?? 0 }}</div>
              <div class="lbl">完整命中（基准/对比）</div>
            </div>
            <div class="stat" :class="{ amber: (abResult.targetRefusalCount ?? 0) > 0 }">
              <div class="num">{{ abResult.baseRefusalCount ?? 0 }} / {{ abResult.targetRefusalCount ?? 0 }}</div>
              <div class="lbl">拒答数（基准/对比）</div>
            </div>
            <div class="stat">
              <div class="num">{{ fmt(abResult.baseLatencyMs) }} / {{ fmt(abResult.targetLatencyMs) }} ms</div>
              <div class="lbl">平均耗时（基准/对比）</div>
            </div>
            <div class="stat">
              <div class="num">{{ fmt(abResult.baseTotalTokens) }} / {{ fmt(abResult.targetTotalTokens) }}</div>
              <div class="lbl">平均 token（基准/对比）</div>
            </div>
          </div>
          <div v-if="abResult.notice" class="pi-note">{{ abResult.notice }}</div>
          <table class="pi-tb">
            <thead>
              <tr>
                <th style="width: 220px">问题 / 试跑输入</th>
                <th>基准输出</th>
                <th style="width: 110px" class="num">基准覆盖</th>
                <th>对比输出</th>
                <th style="width: 110px" class="num">对比覆盖</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in abResult.details || []" :key="index">
                <td>
                  <div class="pi-q">{{ item.question }}</div>
                  <div class="pi-q-sub">{{ item.expectedKeywords || '试跑不统计期望要点' }}</div>
                </td>
                <td>
                  <div class="pi-out">{{ item.baseOutput || '—' }}</div>
                  <div class="pi-q-sub">
                    {{ item.baseRefused ? '拒答 · ' : '' }}{{ item.baseLatencyMs ?? 0 }} ms ·
                    {{ item.baseTotalTokens ?? 0 }} token · 思考 {{ item.baseReasoningTokens ?? 0 }}
                  </div>
                </td>
                <td class="num">{{ rateText(item.baseHitKeywords, item.baseKeywordTotal) }}</td>
                <td>
                  <div class="pi-out">{{ item.targetOutput || '—' }}</div>
                  <div class="pi-q-sub">
                    {{ item.targetRefused ? '拒答 · ' : '' }}{{ item.targetLatencyMs ?? 0 }} ms ·
                    {{ item.targetTotalTokens ?? 0 }} token · 思考 {{ item.targetReasoningTokens ?? 0 }}
                  </div>
                </td>
                <td class="num">{{ rateText(item.targetHitKeywords, item.targetKeywordTotal) }}</td>
              </tr>
              <tr v-if="!(abResult.details || []).length">
                <td colspan="5" class="pi-empty">本次对比无逐题明细</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="pi-panel" style="margin-top: 14px">
          <div class="pi-panel-hd">
            <span class="sec-title">历史批次</span>
          </div>
          <table class="pi-tb">
            <thead>
              <tr>
                <th>批次号</th>
                <th style="width: 90px">方式</th>
                <th style="width: 120px">场景</th>
                <th style="width: 150px">版本（基准 → 对比）</th>
                <th class="num" style="width: 60px">题数</th>
                <th class="num" style="width: 110px">覆盖率变化</th>
                <th style="width: 150px">时间</th>
                <th style="width: 70px; text-align: center">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in history" :key="row.id">
                <td>{{ row.abNo }}</td>
                <td>{{ row.modeName || row.mode }}</td>
                <td>{{ row.sceneName || row.scene }} · {{ row.variantName || row.variant }}</td>
                <td>
                  v{{ row.baseVersion }}{{ row.baseThinking ? '（思）' : '' }} → v{{ row.targetVersion
                  }}{{ row.targetThinking ? '（思）' : '' }}
                </td>
                <td class="num">{{ row.caseTotal }}</td>
                <td class="num">{{ pp(row.keywordRateDelta) }}</td>
                <td>{{ formatTime(row.createTime) }}</td>
                <td class="pi-opc"><a @click="openHistory(row)">回看</a></td>
              </tr>
              <tr v-if="!history.length">
                <td colspan="8" class="pi-empty">暂无对比批次</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <div v-if="form.show" class="modal-mask" @click.self="form.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          {{ form.id ? '编辑提示词草稿' : '新建提示词草稿' }}
          <span class="x" @click="form.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="pi-form">
            <label class="pi-field">
              <span>场景</span>
              <select v-model="form.scene" :disabled="!!form.id" @change="onFormSceneChange">
                <option v-for="item in scenes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label class="pi-field">
              <span>变体</span>
              <select v-model="form.variant" :disabled="!!form.id">
                <option v-for="item in formVariantOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
          </div>
          <div class="field">
            <label>系统提示词</label>
            <textarea v-model="form.systemPrompt" rows="4" placeholder="模型角色与输出约束"></textarea>
          </div>
          <div class="field">
            <label>用户提示词模板</label>
            <textarea v-model="form.userTemplate" rows="6" placeholder="用 {{变量}} 占位业务数据"></textarea>
            <div class="pi-field-hint">
              必需占位符：
              <template v-if="formVariables.length">
                <code v-for="name in formVariables" :key="name">{{ varTag(name) }}</code>
              </template>
              <template v-else>该单元未声明占位符</template>
            </div>
          </div>
          <div class="field">
            <label>备注</label>
            <input v-model="form.remark" placeholder="本次调优目的或观察结论（选填）" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="form.show = false">取消</button>
          <button class="btn primary" :disabled="form.saving" @click="submitForm">
            {{ form.saving ? '保存中…' : '保存草稿' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="preview.show" class="modal-mask" @click.self="preview.show = false">
      <div class="modal" style="width: 760px">
        <div class="modal-head">
          版本内容 — v{{ preview.item?.version }}（{{ preview.item?.statusName || preview.item?.status }}）
          <span class="x" @click="preview.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>系统提示词</label>
            <pre class="pi-pre">{{ preview.item?.systemPrompt }}</pre>
          </div>
          <div class="field">
            <label>用户提示词模板</label>
            <pre class="pi-pre">{{ preview.item?.userTemplate }}</pre>
          </div>
          <div class="pi-preview-meta">
            场景 {{ preview.item?.sceneName || preview.item?.scene }} · 变体
            {{ preview.item?.variantName || preview.item?.variant }} · 占位符 {{ preview.item?.variables || '—' }} ·
            发布 {{ formatTime(preview.item?.publishTime) }}
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="preview.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask" @click.self="deleteState.show = false">
      <div class="modal" style="width: 460px">
        <div class="modal-head">
          删除提示词草稿
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d">
                确定删除 <b>v{{ deleteState.item?.version }}</b> 草稿吗？删除后不可恢复，已发布版本不受影响。
              </div>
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
import { fetchKbLibs } from '@/api/kb'
import {
  copyAiPrompt,
  createAiPrompt,
  deleteAiPrompt,
  fetchAiPromptAbDetail,
  fetchAiPromptAbHistory,
  fetchAiPrompts,
  publishAiPrompt,
  runAiPromptAb,
  updateAiPrompt
} from '@/api/ai'
import { toast } from '@/utils/feedback'

const VAR_LABELS: Record<string, string> = {
  query: '问题',
  context: '材料片段',
  docName: '材料名称',
  indicator: '指标名称',
  requirement: '提取要求',
  indicators: '待提取指标',
  code: '规则编号',
  name: '规则名称',
  content: '评审内容',
  text: '待判定文本'
}

const loading = ref(false)
const activeTab = ref<'version' | 'ab'>('version')
const sceneFilter = ref('')
const prompts = ref<any[]>([])
const libs = ref<any[]>([])
const history = ref<any[]>([])

const form = reactive({
  show: false,
  id: null as number | null,
  scene: 'QA',
  variant: 'DEFAULT',
  systemPrompt: '',
  userTemplate: '',
  remark: '',
  saving: false
})

const preview = reactive({ show: false, item: null as any })
const deleteState = reactive({ show: false, item: null as any, saving: false })

const ab = reactive({
  scene: 'QA',
  variant: 'DEFAULT',
  mode: 'TRIAL',
  basePromptId: '' as number | '',
  targetPromptId: '' as number | '',
  baseThinking: false,
  targetThinking: false,
  input: {} as Record<string, string>,
  libId: '' as number | '',
  topK: 5,
  limit: 10,
  running: false
})
const abResult = ref<any>(null)

const visiblePrompts = computed(() =>
  prompts.value.filter((item: any) => !sceneFilter.value || item.scene === sceneFilter.value)
)

const scenes = computed(() => {
  const map = new Map<string, string>()
  for (const item of prompts.value) {
    if (!map.has(item.scene)) {
      map.set(item.scene, item.sceneName || item.scene)
    }
  }
  return [...map.entries()].map(([code, name]) => ({ code, name }))
})

const visibleGroups = computed(() => {
  const map = new Map<string, any>()
  for (const item of visiblePrompts.value) {
    const key = `${item.scene}/${item.variant}`
    if (!map.has(key)) {
      map.set(key, {
        key,
        title: `${item.sceneName || item.scene} · ${item.variantName || item.variant}`,
        variables: item.variables || '',
        versions: [],
        effective: null
      })
    }
    const group = map.get(key)
    group.versions.push(item)
    if (item.status === 'PUBLISHED') {
      group.effective = item
    }
  }
  for (const group of map.values()) {
    group.versions.sort((a: any, b: any) => b.version - a.version)
  }
  return [...map.values()].sort((a: any, b: any) => a.key.localeCompare(b.key))
})

const publishedCount = computed(
  () => visiblePrompts.value.filter((item: any) => item.status === 'PUBLISHED').length
)
const draftCount = computed(
  () => visiblePrompts.value.filter((item: any) => item.status === 'DRAFT').length
)

const abVariantOptions = computed(() => {
  const map = new Map<string, string>()
  for (const item of prompts.value) {
    if (item.scene === ab.scene && !map.has(item.variant)) {
      map.set(item.variant, item.variantName || item.variant)
    }
  }
  return [...map.entries()].map(([code, name]) => ({ code, name }))
})

const abVersions = computed<any[]>(() =>
  prompts.value
    .filter((item: any) => item.scene === ab.scene && item.variant === ab.variant)
    .sort((a: any, b: any) => b.version - a.version)
)

const abUnitVariables = computed<string[]>(() => {
  const hit = prompts.value.find(
    (item: any) => item.scene === ab.scene && item.variant === ab.variant && item.variables
  )
  return hit ? String(hit.variables).split(',').filter(Boolean) : []
})

const abHint = computed(() =>
  ab.mode === 'TRIAL'
    ? '两版各调用一次模型，保留输出、耗时与 token，不做自动评分'
    : '逐题复用知识库检索召回上下文，按 RAG 评测问题集的期望要点统计覆盖率与拒答'
)

const deltaClass = computed(() => {
  const delta = abResult.value?.keywordRateDelta
  if (delta === null || delta === undefined || Number(delta) === 0) {
    return ''
  }
  return Number(delta) > 0 ? 'green' : 'amber'
})

const formVariantOptions = computed(() => {
  const map = new Map<string, string>()
  for (const item of prompts.value) {
    if (item.scene === form.scene && !map.has(item.variant)) {
      map.set(item.variant, item.variantName || item.variant)
    }
  }
  return [...map.entries()].map(([code, name]) => ({ code, name }))
})

const formVariables = computed<string[]>(() => {
  const hit = prompts.value.find(
    (item: any) => item.scene === form.scene && item.variant === form.variant && item.variables
  )
  return hit ? String(hit.variables).split(',').filter(Boolean) : []
})

function statusTag(status?: string) {
  if (status === 'PUBLISHED') {
    return 'green'
  }
  if (status === 'DRAFT') {
    return 'amber'
  }
  return 'gray'
}

function formatTime(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

function fmt(value?: number | null) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function pct(value?: number | null) {
  if (value === null || value === undefined) {
    return '—'
  }
  return `${(Number(value) * 100).toFixed(1)}%`
}

function pp(value?: number | null) {
  if (value === null || value === undefined) {
    return '—'
  }
  const num = Number(value)
  return `${num > 0 ? '+' : ''}${num.toFixed(2)}pp`
}

function rateText(hit?: number | null, total?: number | null) {
  if (!total) {
    return '—'
  }
  return `${hit ?? 0} / ${total}（${pct(Number(hit ?? 0) / Number(total))}）`
}

function varLabel(name: string) {
  return VAR_LABELS[name] || name
}

function varTag(name: string) {
  return '{{' + name + '}}'
}

function varPlaceholder(name: string) {
  if (name === 'context' || name === 'text') {
    return '粘贴一段真实材料文本'
  }
  return `请输入${varLabel(name)}`
}

function placeholders(template: string) {
  const names = new Set<string>()
  const pattern = /\{\{\s*([A-Za-z0-9_]+)\s*\}\}/g
  let match = pattern.exec(template || '')
  while (match) {
    names.add(match[1])
    match = pattern.exec(template || '')
  }
  return [...names]
}

async function loadPrompts() {
  loading.value = true
  try {
    prompts.value = (await fetchAiPrompts()) || []
    syncAbSelection()
  } finally {
    loading.value = false
  }
}

async function loadHistory() {
  history.value = (await fetchAiPromptAbHistory()) || []
}

function openAbTab() {
  activeTab.value = 'ab'
  loadHistory()
}

function syncAbSelection() {
  if (!abVariantOptions.value.some((item) => item.code === ab.variant)) {
    ab.variant = abVariantOptions.value[0]?.code || 'DEFAULT'
  }
  const versions = abVersions.value
  if (!ab.basePromptId) {
    ab.basePromptId = versions.find((item: any) => item.status === 'PUBLISHED')?.id || versions[0]?.id || ''
  }
  if (!ab.targetPromptId) {
    ab.targetPromptId = versions.find((item: any) => item.status === 'DRAFT')?.id || versions[0]?.id || ''
  }
  for (const name of abUnitVariables.value) {
    if (ab.input[name] === undefined) {
      ab.input[name] = ''
    }
  }
}

function onAbSceneChange() {
  ab.variant = ''
  ab.basePromptId = ''
  ab.targetPromptId = ''
  ab.input = {}
  abResult.value = null
  syncAbSelection()
}

function onAbVariantChange() {
  ab.basePromptId = ''
  ab.targetPromptId = ''
  ab.input = {}
  abResult.value = null
  syncAbSelection()
}

function onFormSceneChange() {
  form.variant = formVariantOptions.value[0]?.code || 'DEFAULT'
}

function openCreate() {
  const first = scenes.value[0]
  form.id = null
  form.scene = first?.code || 'QA'
  form.variant = ''
  onFormSceneChange()
  form.systemPrompt = ''
  form.userTemplate = ''
  form.remark = ''
  form.show = true
}

function openEdit(item: any) {
  form.id = item.id
  form.scene = item.scene
  form.variant = item.variant
  form.systemPrompt = item.systemPrompt || ''
  form.userTemplate = item.userTemplate || ''
  form.remark = item.remark || ''
  form.show = true
}

function openPreview(item: any) {
  preview.item = item
  preview.show = true
}

async function submitForm() {
  if (!form.systemPrompt.trim()) {
    toast('请填写系统提示词', 'warn')
    return
  }
  if (!form.userTemplate.trim()) {
    toast('请填写用户提示词模板', 'warn')
    return
  }
  const actual = placeholders(form.userTemplate)
  const required = formVariables.value
  const missing = required.filter((name) => !actual.includes(name))
  if (missing.length) {
    toast(`用户模板缺少必需占位符：${missing.map((name) => `{{${name}}}`).join('、')}`, 'warn')
    return
  }
  const unknown = actual.filter((name) => !required.includes(name))
  if (unknown.length) {
    toast(`用户模板存在未声明占位符：${unknown.map((name) => `{{${name}}}`).join('、')}`, 'warn')
    return
  }
  form.saving = true
  try {
    const payload = {
      scene: form.scene,
      variant: form.variant,
      systemPrompt: form.systemPrompt.trim(),
      userTemplate: form.userTemplate,
      remark: form.remark || null
    }
    if (form.id) {
      await updateAiPrompt(form.id, payload)
      toast('草稿已更新')
    } else {
      await createAiPrompt(payload)
      toast('草稿已创建，发布后生效')
    }
    form.show = false
    await loadPrompts()
  } finally {
    form.saving = false
  }
}

async function publish(item: any) {
  await publishAiPrompt(item.id)
  toast(`v${item.version} 已发布并生效`)
  await loadPrompts()
}

async function copy(item: any) {
  const created = await copyAiPrompt(item.id)
  toast(`已复制为草稿 v${created?.version ?? ''}`)
  await loadPrompts()
}

function askDelete(item: any) {
  deleteState.item = item
  deleteState.show = true
}

async function confirmDelete() {
  deleteState.saving = true
  try {
    await deleteAiPrompt(deleteState.item.id)
    toast('草稿已删除')
    deleteState.show = false
    await loadPrompts()
  } finally {
    deleteState.saving = false
  }
}

async function runAb() {
  if (!ab.basePromptId || !ab.targetPromptId) {
    toast('请选择基准与对比版本', 'warn')
    return
  }
  if (ab.mode === 'BATCH' && (ab.scene !== 'QA' || ab.variant !== 'DEFAULT')) {
    toast('问题集批量对比仅支持 QA 通用提示词', 'warn')
    return
  }
  const payload: any = {
    mode: ab.mode,
    scene: ab.scene,
    variant: ab.variant,
    basePromptId: Number(ab.basePromptId),
    targetPromptId: Number(ab.targetPromptId),
    baseThinking: ab.baseThinking,
    targetThinking: ab.targetThinking
  }
  if (ab.mode === 'TRIAL') {
    const missing = abUnitVariables.value.filter((name) => !String(ab.input[name] ?? '').trim())
    if (missing.length) {
      toast(`请填写试跑输入：${missing.map(varLabel).join('、')}`, 'warn')
      return
    }
    payload.input = { ...ab.input }
  } else {
    payload.libId = ab.libId === '' ? null : Number(ab.libId)
    payload.topK = ab.topK
    payload.limit = ab.limit
  }
  ab.running = true
  try {
    abResult.value = await runAiPromptAb(payload)
    toast('提示词对比完成')
    await loadHistory()
  } finally {
    ab.running = false
  }
}

async function openHistory(row: any) {
  abResult.value = await fetchAiPromptAbDetail(row.id)
  toast(`已回看批次 ${row.abNo}`)
}

onMounted(async () => {
  try {
    libs.value = (await fetchKbLibs()) || []
  } catch {
    libs.value = []
  }
  await loadPrompts()
  await loadHistory()
})
</script>

<style scoped>
.pi-hd {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.pi-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #9aa8bb;
  line-height: 1.7;
}

.pi-ctrl {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.pi-ctrl select,
.pi-field select {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  background: #fff;
  color: #374151;
  font-family: inherit;
}

.pi-tabs {
  display: flex;
  align-items: center;
  gap: 6px;
  border-bottom: 1px solid #eceade;
  margin-bottom: 14px;
}

.pi-tab {
  padding: 8px 14px;
  font-size: 13px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
}

.pi-tab.on {
  color: #1f2937;
  font-weight: 600;
  border-bottom-color: #2f7d6a;
}

.pi-ops {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}

.pi-hint {
  font-size: 11.5px;
  color: #9aa8bb;
}

.pi-panel {
  border: 1px solid #e8e6dc;
  border-radius: 10px;
  background: #fbfbf8;
  padding: 14px 16px;
}

.pi-panel-hd {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 10px;
}

.pi-tb {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.pi-tb th,
.pi-tb td {
  padding: 8px 10px;
  border-bottom: 1px solid #f0ede3;
  text-align: left;
  color: #374151;
  vertical-align: top;
}

.pi-tb th {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}

.pi-tb .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.pi-remark {
  color: #6b7280;
  font-size: 12px;
}

.pi-opc {
  white-space: nowrap;
}

.pi-opc a {
  cursor: pointer;
  color: #2f7d6a;
  font-size: 12px;
}

.pi-opc a.danger {
  color: #a32d2d;
}

.pi-opc i {
  margin: 0 4px;
  color: #d5d3c8;
  font-style: normal;
}

.pi-form {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 14px;
  margin-bottom: 12px;
}

.pi-form-col {
  flex-direction: column;
  align-items: stretch;
}

.pi-field {
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 12px;
  color: #6b7280;
  min-width: 180px;
}

.pi-field textarea {
  width: 100%;
  border: 1px solid #e2e0d6;
  border-radius: 8px;
  padding: 7px 9px;
  font-size: 12.5px;
  font-family: inherit;
  color: #374151;
  resize: vertical;
}

.pi-check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #6b7280;
  padding-bottom: 6px;
}

.pi-run {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 4px;
}

.pi-field-hint {
  margin-top: 6px;
  font-size: 11.5px;
  color: #9aa8bb;
  line-height: 1.8;
}

.pi-field-hint code {
  margin-right: 6px;
  padding: 1px 5px;
  border-radius: 4px;
  background: #f2f1ea;
  color: #8a5a00;
  font-size: 11.5px;
}

.pi-note {
  margin-bottom: 10px;
  padding: 8px 12px;
  border: 1px solid #e8d5a8;
  border-radius: 8px;
  background: #fdf6e3;
  font-size: 12px;
  color: #8a5a00;
}

.pi-q {
  font-size: 12.5px;
  color: #374151;
  line-height: 1.6;
}

.pi-q-sub {
  margin-top: 4px;
  font-size: 11.5px;
  color: #9aa8bb;
}

.pi-out {
  max-height: 120px;
  overflow: auto;
  font-size: 12px;
  line-height: 1.7;
  color: #374151;
  white-space: pre-wrap;
  word-break: break-word;
}

.pi-pre {
  margin: 0;
  padding: 10px 12px;
  border: 1px solid #e8e6dc;
  border-radius: 8px;
  background: #fbfbf8;
  font-size: 12px;
  line-height: 1.7;
  color: #374151;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 240px;
  overflow: auto;
  font-family: inherit;
}

.pi-preview-meta {
  font-size: 11.5px;
  color: #9aa8bb;
}

.pi-empty {
  padding: 18px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
}

@media (max-width: 1280px) {
  .pi-form {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
