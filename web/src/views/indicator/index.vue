<template>
  <div class="page indicator-page">
    <div
      ref="splitRef"
      class="split indicator-split"
      :class="{ 'is-resizing': treeResizing }"
      :style="{ gridTemplateColumns: `${treeWidth}px minmax(0, 1fr)` }"
    >
      <div class="card indicator-tree-card">
        <div
          class="tree-resizer"
          role="separator"
          aria-orientation="vertical"
          aria-label="拖动调整指标分类树宽度"
          :aria-valuenow="treeWidth"
          :aria-valuemin="TREE_WIDTH_MIN"
          :aria-valuemax="TREE_WIDTH_MAX"
          title="拖动调整分类树宽度"
          tabindex="0"
          @mousedown="startTreeResize"
          @keydown="onTreeResizerKeydown"
        ><span /></div>
        <h3>
          <span>指标分类树</span>
          <a
            v-if="!batchMode"
            class="t-batch-tg"
            @click="enterBatchMode"
          >批量操作</a>
          <span v-else class="batch-actions">
            <button
              v-perm="'indicator:status'"
              type="button"
              class="tb-a"
              :disabled="!canBatchEnable || batchBusy"
              title="启用：停用 / 草稿 → 启用；草稿需已配置提取方式与提示词，否则自动跳过"
              @click="batchEnable"
            >启用</button>
            <button
              v-perm="'indicator:status'"
              type="button"
              class="tb-a"
              :disabled="!canBatchDisable || batchBusy"
              title="停用：仅启用中的指标可停用，其余自动跳过"
              @click="batchDisable"
            >停用</button>
            <button
              v-perm="'indicator:delete'"
              type="button"
              class="tb-a danger"
              :disabled="!canBatchDelete || batchBusy"
              title="删除：仅停用 / 草稿指标可删除，启用中的需先停用"
              @click="batchDelete"
            >删除</button>
            <button
              type="button"
              class="tb-done"
              :disabled="batchBusy"
              @click="exitBatchMode"
            >完成</button>
          </span>
        </h3>
        <div class="toolbar" style="margin-bottom: 8px">
          <select
            v-model="categoryFilter"
            class="filter-select"
            style="flex: 1; min-width: 0; width: auto"
            @change="applyKeywordSearch"
          >
            <option value="">全部分类</option>
            <option v-for="group in categoryOptions" :key="group.category" :value="group.category">
              {{ group.name }}
            </option>
          </select>
          <select
            v-model="statusFilter"
            class="filter-select"
            style="width: 96px; flex: none"
            title="按指标状态筛选"
            aria-label="按指标状态筛选"
            @change="pruneSelection"
          >
            <option value="">全部状态</option>
            <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
        </div>
        <input
          v-model="keywordInput"
          class="search"
          style="width: 100%; margin-bottom: 8px"
          placeholder="模糊查询指标名称，按回车搜索"
          @input="onKeywordInput"
          @keydown.enter="onKeywordEnter"
        />
        <div class="tree indicator-tree-list" :class="{ batch: batchMode }">
          <template v-for="group in visibleGroups" :key="group.id">
            <div
              class="tree-node l1 indicator-cat-node"
              :class="{ picked: batchMode && groupPickedState(group) === 'all' }"
              @click="onGroupRowClick(group)"
            >
              <span class="tree-group-title">
                <span
                  class="tree-arrow"
                  :class="{ 'is-collapsed': collapsed[group.id] && !filtering }"
                  @click="onGroupArrowClick(group, $event)"
                >
                  <svg viewBox="0 0 12 12" width="12" height="12" aria-hidden="true">
                    <path
                      d="M3 4.5 6 7.5 9 4.5"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                    />
                  </svg>
                </span>
                <span
                  v-if="batchMode"
                  class="t-chk"
                  :class="groupCheckClass(group)"
                  aria-hidden="true"
                ></span>
                <span class="tree-group-name">{{ group.name }}</span>
              </span>
              <span class="cat-node-tools">
                <span class="count">{{ group.items.length }}</span>
              </span>
            </div>
            <template v-if="!collapsed[group.id] || filtering">
              <div
                v-for="(item, itemIndex) in group.items"
                :key="item.id"
                class="tree-node l2 indicator-leaf-node indicator-tree-child"
                :class="{
                  sel: !batchMode && form.id === item.id,
                  picked: batchMode && selectedIds.has(item.id),
                  'is-off': item.status === 'DISABLED',
                  'is-last-child': itemIndex === group.items.length - 1
                }"
                @click="onLeafRowClick(item)"
              >
                <span
                  v-if="batchMode"
                  class="t-chk"
                  :class="{ on: selectedIds.has(item.id) }"
                  aria-hidden="true"
                ></span>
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
          <div v-if="!visibleGroups.length" style="font-size: 12px; color: #9ca3af; padding: 10px 8px">
            未检索到匹配指标，请调整关键字、分类或状态条件。
          </div>
        </div>
        <div class="indicator-tree-foot">
          <button v-perm="'indicator:create'" class="btn primary" style="flex: 1.5; justify-content: center; white-space: nowrap" @click="openCreate">
            ＋ 新增指标
          </button>
          <a
            class="toggle-all-link"
            style="font-size: 12.5px; white-space: nowrap; cursor: pointer"
            @click="toggleAll"
          >{{ allGroupsCollapsed ? '展开' : '收起' }}</a>
        </div>
      </div>

      <div class="card indicator-config-card">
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
            <!-- 草稿不提供启用/停用；启用中显示停用，停用中显示启用 -->
            <button
              v-if="form.id && form.status === INDICATOR_STATUS.ENABLED"
              v-perm="'indicator:status'"
              class="btn ghost small"
              @click="toggleStatus"
            >停用</button>
            <button
              v-if="form.id && form.status === INDICATOR_STATUS.DISABLED"
              v-perm="'indicator:status'"
              class="btn ghost small"
              @click="toggleStatus"
            >启用</button>
            <!-- 试提取仅大模型提取方式可用 -->
            <button
              v-if="form.id && form.extractMode === EXTRACT_MODE.LLM"
              v-perm="'indicator:test'"
              class="btn ghost small"
              @click="openTest"
            >试提取</button>
            <button class="btn ghost small" :disabled="!form.id" @click="resetForm">重置</button>
            <button v-perm="'indicator:move'" class="btn ghost small" :disabled="!form.id" @click="openMove">调整归属</button>
            <button v-perm="'indicator:delete'" class="btn danger small" :disabled="!form.id" @click="askDelete">删除</button>
            <button v-perm="'indicator:update'" class="btn ghost small" :disabled="!form.id" @click="saveDraft">保存草稿</button>
            <button v-perm="'indicator:update'" class="btn primary small" :disabled="!form.id" @click="save">保存配置</button>
          </span>
        </div>
        <div class="indicator-config-body">
        <div class="form-grid">
          <div class="field">
            <label>指标编码 <em>*</em></label>
            <input
              v-model="form.code"
              disabled
              title="指标编码由系统按分类流水自动生成，不可修改"
              style="background: #f4f6f9; color: #7a8794; cursor: not-allowed"
            />
          </div>
          <div class="field">
            <label>指标名称 <em>*</em></label>
            <input v-model="form.name" />
          </div>
          <div class="field">
            <label>提取方式 <em>*</em></label>
            <select v-model="form.extractMode" @change="onExtractModeChange">
              <option v-for="item in extractModes" :key="item.code" :value="item.code">{{ item.name }}</option>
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
            <div class="field" style="grid-column: 1 / -1">
              <label>片段提取方式</label>
              <select v-model="form.fragmentMode">
                <option v-for="item in fragmentModes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
          </div>
          <div class="field" style="margin-bottom: 0">
            <div class="field-label-row">
              <label>AI 指标提取提示词</label>
              <div class="prompt-tools">
                <!-- 美化后支持一键撤销，恢复本次美化前的输入内容 -->
                <button
                  v-if="canUndoPrompt"
                  type="button"
                  class="btn ghost small"
                  :disabled="promptPolishState.loading"
                  @click="undoPromptPolish"
                >撤销</button>
                <button
                  v-perm="'indicator:update'"
                  type="button"
                  class="btn ghost small"
                  :disabled="promptPolishState.loading"
                  @click="beautifyPrompt"
                >{{ promptPolishState.loading ? 'AI 美化中…' : 'AI 美化' }}</button>
              </div>
            </div>
            <textarea
              v-model="form.promptExtract"
              rows="3"
              placeholder="可留空，点击 AI 美化根据指标信息自动生成"
            ></textarea>
          </div>
        </div>
        <div v-else-if="form.extractMode === 'SQL'">
          <div class="form-grid" style="margin-bottom: 0">
            <div class="field" style="grid-column: 1 / -1; margin-bottom: 0">
              <label>SQL 取数语句</label>
              <input v-model="form.sqlText" />
            </div>
          </div>
        </div>
        <div v-else class="ind-st-note">请选择提取方式：大模型提取用于非结构化材料抽取，SQL 提取用于项目信息表取数。</div>
        </div>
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

    <div v-if="testState.show" class="modal-mask" @click.self="closeTestUpload">
      <div class="modal" style="width: 560px">
        <div class="modal-head">
          试提取 — {{ form.name }}（{{ form.code }}）
          <span class="x" @click="closeTestUpload">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>AI 指标提取提示词</label>
            <!-- 展示当前配置中的提取词，点击提取时作为模型提取要求 -->
            <div class="trial-prompt-preview">
              {{ form.promptExtract?.trim() || '未填写，请先在指标配置中填写 AI 指标提取提示词' }}
            </div>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>上传本地材料 <em>*</em></label>
            <div
              v-if="!testState.file"
              class="up-drop trial-upload"
              role="button"
              tabindex="0"
              @click="pickTrialFile"
              @keydown.enter="pickTrialFile"
            >
              <div class="up-ico">⇪</div>
              <div class="up-t">点击选择本地文件 <u>上传</u></div>
              <div class="up-s">支持 PDF、Word、Excel、TXT、Markdown 等，单个文件不超过 10MB</div>
            </div>
            <div v-else class="trial-file-card">
              <div style="min-width: 0; flex: 1">
                <div class="trial-file-name">{{ testState.file.name }}</div>
                <div style="font-size: 11.5px; color: #8a94a6; margin-top: 2px">{{ formatFileSize(testState.file.size) }}</div>
              </div>
              <div style="display: flex; gap: 8px; flex-shrink: 0">
                <button type="button" class="btn ghost small" :disabled="testState.loading" @click="pickTrialFile">重新选择</button>
                <button type="button" class="btn ghost small" :disabled="testState.loading" @click="clearTrialFile">移除</button>
              </div>
            </div>
            <input
              ref="trialFileInput"
              type="file"
              accept=".pdf,.docx,.xlsx,.xls,.txt,.md,.csv,.json,.log,.xml,.html,.htm"
              style="display: none"
              @change="onTrialFileChange"
            />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" :disabled="testState.loading" @click="closeTestUpload">关闭</button>
          <button class="btn primary" :disabled="testState.loading" @click="runTest">
            {{ testState.loading ? '提取中…' : '提取' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="testResultState.show" class="modal-mask" @click.self="testResultState.show = false">
      <div class="modal" style="width: 680px">
        <div class="modal-head">
          试提取结果 — {{ form.name }}（{{ form.code }}）
          <span class="x" @click="testResultState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="testResultState.result">
            <div class="trial-result-indicator">
              <div><span>指标名称</span><b>{{ form.name }}</b></div>
              <div><span>指标编码</span><b>{{ form.code }}</b></div>
            </div>
            <div style="border: 1px solid #e5e7eb; border-radius: 10px; overflow: hidden">
              <div style="display: flex; align-items: stretch">
                <!-- 试提取结果仅展示指标值与来源定位，不展示置信度 -->
                <div style="flex: 1; min-width: 0; padding: 12px 14px">
                  <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">指标值</div>
                  <div style="font-size: 15px; font-weight: 700; color: #111827; line-height: 1.5; word-break: break-all">
                    {{ testResultState.result.value }}{{ testResultState.result.unit ? ` ${testResultState.result.unit}` : '' }}
                  </div>
                </div>
                <div style="width: 1px; background: #f0f0ec"></div>
                <div style="flex: 1; min-width: 0; padding: 12px 14px">
                  <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">定位 / 耗时</div>
                  <div style="font-size: 12px; color: #374151; line-height: 1.9">
                    {{ testResultState.result.sourceDoc }}
                    <template v-if="testResultState.result.sourcePage"> P{{ testResultState.result.sourcePage }}</template>
                    <br />耗时 {{ testResultState.result.elapsedMs }} ms
                  </div>
                </div>
              </div>
              <div style="border-top: 1px solid #f0f0ec; background: #fffcf3; padding: 10px 14px; font-size: 12px; line-height: 1.9">
                <b style="color: #92400e">原文片段　</b>
                <span style="background: #fde68a; padding: 1px 4px; border-radius: 3px">{{ testResultState.result.sourceFragment || '—' }}</span>
              </div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn primary" @click="testResultState.show = false">关闭</button>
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
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  createIndicator,
  deleteIndicator,
  fetchIndicator,
  fetchIndicatorTree,
  moveIndicator,
  polishIndicatorPrompt,
  testIndicatorFile,
  updateIndicator,
  updateIndicatorStatus
} from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const TREE_WIDTH_STORAGE_KEY = 'indicator-definition.tree-width'
const TREE_WIDTH_DEFAULT = 312
const TREE_WIDTH_MIN = 260
const TREE_WIDTH_MAX = 560
const CONFIG_PANEL_MIN_WIDTH = 420
// 指标状态与提取方式常量，避免在批量逻辑中散落魔法字符串
const INDICATOR_STATUS = {
  ENABLED: 'ENABLED',
  DISABLED: 'DISABLED',
  DRAFT: 'DRAFT'
} as const
const EXTRACT_MODE = {
  SQL: 'SQL',
  LLM: 'LLM'
} as const
/** 片段提取方式取值：KB=知识库检索（默认）、LONG_TEXT=长文本检索、SEAL=印章识别 */
const FRAGMENT_MODE = {
  KB: 'KB',
  LONG_TEXT: 'LONG_TEXT',
  SEAL: 'SEAL'
} as const
// 历史初始化数据中曾保存中文片段提取方式名称，这里统一映射回字典编码
const FRAGMENT_MODE_ALIASES: Record<string, string> = {
  知识库检索: FRAGMENT_MODE.KB,
  长文本检索: FRAGMENT_MODE.LONG_TEXT,
  印章识别: FRAGMENT_MODE.SEAL
}
const splitRef = ref<HTMLElement | null>(null)

function getMaxTreeWidth() {
  const containerWidth = splitRef.value?.clientWidth || 0
  if (!containerWidth) return TREE_WIDTH_MAX
  return Math.max(
    TREE_WIDTH_MIN,
    Math.min(TREE_WIDTH_MAX, containerWidth - 12 - CONFIG_PANEL_MIN_WIDTH)
  )
}

function clampTreeWidth(width: number) {
  const safeWidth = Number.isFinite(width) ? Math.round(width) : TREE_WIDTH_DEFAULT
  return Math.min(getMaxTreeWidth(), Math.max(TREE_WIDTH_MIN, safeWidth))
}

function readStoredTreeWidth() {
  try {
    const raw = window.localStorage.getItem(TREE_WIDTH_STORAGE_KEY)
    if (raw !== null) {
      const stored = Number(raw)
      if (Number.isFinite(stored)) return clampTreeWidth(stored)
    }
  } catch {
    // 本地存储不可用时使用默认宽度
  }
  return TREE_WIDTH_DEFAULT
}

const treeWidth = ref(readStoredTreeWidth())
const treeResizing = ref(false)
let treeDragState: { startX: number; startWidth: number } | null = null

function persistTreeWidth() {
  try {
    window.localStorage.setItem(TREE_WIDTH_STORAGE_KEY, String(treeWidth.value))
  } catch {
    // 宽度偏好仅在当前会话生效
  }
}

function onTreeResizeMove(event: MouseEvent) {
  if (!treeDragState) return
  treeWidth.value = clampTreeWidth(treeDragState.startWidth + event.clientX - treeDragState.startX)
}

function stopTreeResize() {
  if (!treeResizing.value) return
  treeResizing.value = false
  treeDragState = null
  window.document.body.classList.remove('indicator-tree-resizing')
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  persistTreeWidth()
}

function startTreeResize(event: MouseEvent) {
  event.preventDefault()
  treeDragState = { startX: event.clientX, startWidth: treeWidth.value }
  treeResizing.value = true
  window.document.body.classList.add('indicator-tree-resizing')
  window.addEventListener('mousemove', onTreeResizeMove)
  window.addEventListener('mouseup', stopTreeResize)
}

function onTreeResizerKeydown(event: KeyboardEvent) {
  let nextWidth: number | null = null
  if (event.key === 'ArrowLeft') nextWidth = treeWidth.value - 16
  if (event.key === 'ArrowRight') nextWidth = treeWidth.value + 16
  if (event.key === 'Home') nextWidth = TREE_WIDTH_MIN
  if (event.key === 'End') nextWidth = getMaxTreeWidth()
  if (nextWidth === null) return
  event.preventDefault()
  treeWidth.value = clampTreeWidth(nextWidth)
  persistTreeWidth()
}

const groups = ref<any[]>([])
const categoryOptions = ref<any[]>([])
const categoryFilter = ref('')
const statusFilter = ref('')
// keywordInput 绑定输入框，keyword 仅在按回车或切换分类时更新，避免输入过程中频繁请求
const keywordInput = ref('')
const keyword = ref('')
const collapsed = reactive<Record<number, boolean>>({})
const batchMode = ref(false)
const batchBusy = ref(false)
const selectedIds = reactive(new Set<number>())
const dicts = ref<DictMap>({})

const form = reactive<any>({
  id: null,
  code: '',
  name: '',
  category: '',
  extractMode: '',
  status: INDICATOR_STATUS.DRAFT,
  fragmentMode: FRAGMENT_MODE.KB,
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

const createState = reactive({ show: false, level: 2, parentId: undefined as number | undefined, name: '' })
const moveState = reactive({ show: false, targetParentId: undefined as number | undefined, keepCode: false })
const trialFileInput = ref<HTMLInputElement | null>(null)
// 上传与提取弹窗状态，提取结果在独立的结果弹窗中展示
const testState = reactive({
  show: false,
  file: null as File | null,
  loading: false
})
const testResultState = reactive({
  show: false,
  result: null as any
})
// AI 美化状态：记录请求中的指标与美化前原文，用于跨指标防串写与撤销恢复
const promptPolishState = reactive({
  loading: false,
  targetId: null as number | null,
  undoText: null as string | null
})
const canUndoPrompt = computed(
  () => promptPolishState.targetId === form.id && promptPolishState.undoText !== null
)
// 单个试提取材料大小上限：10MB
const TRIAL_FILE_MAX_SIZE = 10 * 1024 * 1024
const deleteState = reactive({ show: false })

const extractModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_extract_mode'))
const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_status'))
const fragmentModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_fragment_mode'))
const filtering = computed(
  () => !!keyword.value.trim() || !!categoryFilter.value || !!statusFilter.value
)
// 状态筛选在前端对后端返回的分类树做二次过滤，避免隐藏的指标参与展示与批量操作
const visibleGroups = computed(() => {
  const status = statusFilter.value
  const filteringNow = filtering.value
  const result: any[] = []
  for (const group of groups.value) {
    const sourceItems = group.items || []
    const items = status ? sourceItems.filter((item: any) => item.status === status) : sourceItems
    if (filteringNow && !items.length) continue
    result.push({ ...group, items })
  }
  return result
})
// 当前已勾选的指标（按树顺序返回，避免直接依赖 Set 遍历顺序）
const selectedItems = computed(() => {
  const result: any[] = []
  for (const group of groups.value) {
    for (const item of group.items || []) {
      if (selectedIds.has(item.id)) result.push(item)
    }
  }
  return result
})
const canBatchEnable = computed(() =>
  selectedItems.value.some((item: any) => item.status !== INDICATOR_STATUS.ENABLED)
)
const canBatchDisable = computed(() =>
  selectedItems.value.some((item: any) => item.status === INDICATOR_STATUS.ENABLED)
)
const canBatchDelete = computed(() =>
  selectedItems.value.some((item: any) => item.status !== INDICATOR_STATUS.ENABLED)
)
const currentGroupName = computed(() => {
  const group = groups.value.find((item) => item.items?.some((child: any) => child.id === form.id))
  return group?.name || '—'
})
// 所有有指标的分类都收起时才显示「展开」，默认展开时显示「收起」
const allGroupsCollapsed = computed(() => {
  const list = visibleGroups.value.filter((group) => group.items.length > 0)
  return list.length > 0 && list.every((group) => collapsed[group.id])
})
const moveTargets = computed(() => categoryOptions.value.filter((group) => group.category !== form.category))

onBeforeUnmount(() => {
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  window.document.body.classList.remove('indicator-tree-resizing')
})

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

function onKeywordInput(event: Event) {
  const value = (event.target as HTMLInputElement).value
  // 输入过程中不查询；仅当输入被全部清空时立即恢复全部指标
  if (value.trim() || !keyword.value.trim()) return
  keyword.value = ''
  loadTree()
}

function onKeywordEnter(event: KeyboardEvent) {
  // 中文输入法组合输入时的回车用于选词，不触发查询
  if (event.isComposing) return
  applyKeywordSearch()
}

function applyKeywordSearch() {
  keyword.value = keywordInput.value.trim()
  loadTree()
}

// 删除查询结果中的指标后清空筛选条件并回到全部指标，避免停留在空结果页
function resetQueryFiltersIfSearching() {
  if (!keyword.value.trim()) return
  keywordInput.value = ''
  keyword.value = ''
  categoryFilter.value = ''
  statusFilter.value = ''
}

async function loadTree() {
  const tree = await fetchIndicatorTree({
    category: categoryFilter.value || undefined,
    keyword: keyword.value.trim() || undefined
  })
  groups.value = tree.groups || []
  // 树数据变化后移除已不在当前筛选结果中的勾选项，避免对不可见指标执行批量操作
  pruneSelection()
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
  // 当前未全部收起时执行全局收起，已全部收起时执行全局展开
  const nextCollapsed = !allGroupsCollapsed.value
  visibleGroups.value.forEach((group) => {
    collapsed[group.id] = nextCollapsed
  })
}

function pruneSelection() {
  if (!selectedIds.size) return
  const visibleIds = new Set<number>()
  for (const group of visibleGroups.value) {
    for (const item of group.items || []) {
      visibleIds.add(item.id)
    }
  }
  for (const id of Array.from(selectedIds)) {
    if (!visibleIds.has(id)) selectedIds.delete(id)
  }
}

function enterBatchMode() {
  batchMode.value = true
  selectedIds.clear()
  toast('已进入批量模式：点击分类或指标前的复选框选择，再批量启用 / 停用 / 删除')
}

function exitBatchMode() {
  batchMode.value = false
  selectedIds.clear()
}

function onGroupRowClick(group: any) {
  if (batchMode.value) {
    toggleGroupSelection(group)
    return
  }
  toggle(group.id)
}

function onGroupArrowClick(group: any, event: MouseEvent) {
  // 批量模式下点击箭头只展开/收起，不触发整组勾选
  if (!batchMode.value) return
  event.stopPropagation()
  toggle(group.id)
}

function onLeafRowClick(item: any) {
  if (batchMode.value) {
    toggleLeafSelection(item)
    return
  }
  selectItem(item)
}

function toggleLeafSelection(item: any) {
  if (selectedIds.has(item.id)) {
    selectedIds.delete(item.id)
  } else {
    selectedIds.add(item.id)
  }
}

function groupPickedState(group: any): 'none' | 'all' | 'part' {
  const items = group.items || []
  if (!items.length) return 'none'
  let picked = 0
  for (const item of items) {
    if (selectedIds.has(item.id)) picked += 1
  }
  if (picked === 0) return 'none'
  return picked === items.length ? 'all' : 'part'
}

function groupCheckClass(group: any) {
  const state = groupPickedState(group)
  return { on: state === 'all', part: state === 'part' }
}

function toggleGroupSelection(group: any) {
  const items = group.items || []
  if (!items.length) return
  const allPicked = items.every((item: any) => selectedIds.has(item.id))
  for (const item of items) {
    if (allPicked) {
      selectedIds.delete(item.id)
    } else {
      selectedIds.add(item.id)
    }
  }
}

// 启用前校验：提取方式为 SQL 时需要字段与语句，大模型提取时需要提示词
function isEnableReady(item: any) {
  if (!item?.extractMode) return false
  if (item.extractMode === EXTRACT_MODE.SQL) {
    return !!String(item.fieldName || '').trim() && !!String(item.sqlText || '').trim()
  }
  return !!String(item.promptExtract || '').trim()
}

async function batchEnable() {
  if (batchBusy.value) return
  const list = selectedItems.value
  if (!list.length) {
    toast('请先勾选需要操作的指标', 'warn')
    return
  }
  const pending = list.filter((item: any) => item.status !== INDICATOR_STATUS.ENABLED)
  const ready = pending.filter(isEnableReady)
  const blocked = pending.length - ready.length
  const already = list.length - pending.length
  if (!ready.length) {
    toast(
      blocked > 0
        ? `所选指标中有 ${blocked} 项未配置提取方式或提示词，无法启用，请先补全配置`
        : '所选指标均已是启用状态，无需重复启用',
      'warn'
    )
    return
  }
  batchBusy.value = true
  let ok = 0
  let failed = 0
  try {
    // 逐项调用状态接口，单项失败不影响其他指标
    for (const item of ready) {
      try {
        await updateIndicatorStatus(item.id, INDICATOR_STATUS.ENABLED)
        ok += 1
      } catch {
        failed += 1
      }
    }
    selectedIds.clear()
    if (form.id && ready.some((item: any) => item.id === form.id)) {
      await refreshCurrent()
    } else {
      await loadTree()
    }
    const skipped = blocked + failed
    toast(
      `批量启用完成：启用 ${ok} 项` +
        (already ? `，已启用跳过 ${already} 项` : '') +
        (skipped ? `，跳过 ${skipped} 项` : '')
    )
  } finally {
    batchBusy.value = false
  }
}

async function batchDisable() {
  if (batchBusy.value) return
  const list = selectedItems.value
  if (!list.length) {
    toast('请先勾选需要操作的指标', 'warn')
    return
  }
  const targets = list.filter((item: any) => item.status === INDICATOR_STATUS.ENABLED)
  const skippedCount = list.length - targets.length
  if (!targets.length) {
    toast('所选指标中没有启用中的指标，无需停用', 'warn')
    return
  }
  batchBusy.value = true
  let ok = 0
  let failed = 0
  try {
    for (const item of targets) {
      try {
        await updateIndicatorStatus(item.id, INDICATOR_STATUS.DISABLED)
        ok += 1
      } catch {
        failed += 1
      }
    }
    selectedIds.clear()
    if (form.id && targets.some((item: any) => item.id === form.id)) {
      await refreshCurrent()
    } else {
      await loadTree()
    }
    const skipped = skippedCount + failed
    toast(`批量停用完成：停用 ${ok} 项` + (skipped ? `，跳过 ${skipped} 项` : ''))
  } finally {
    batchBusy.value = false
  }
}

async function batchDelete() {
  if (batchBusy.value) return
  const list = selectedItems.value
  if (!list.length) {
    toast('请先勾选需要操作的指标', 'warn')
    return
  }
  const targets = list.filter((item: any) => item.status !== INDICATOR_STATUS.ENABLED)
  const blocked = list.length - targets.length
  if (!targets.length) {
    toast('所选指标均为启用状态，请先停用后再删除', 'warn')
    return
  }
  batchBusy.value = true
  let ok = 0
  let failed = 0
  const currentDeleted = !!form.id && targets.some((item: any) => item.id === form.id)
  try {
    for (const item of targets) {
      try {
        await deleteIndicator(item.id)
        ok += 1
      } catch {
        failed += 1
      }
    }
    selectedIds.clear()
    if (currentDeleted) {
      form.id = null
      snapshot = ''
    }
    // 查询状态下删除成功后清空查询条件，重新拉取全部指标
    if (ok > 0) resetQueryFiltersIfSearching()
    await loadTree()
    toast(
      `批量删除完成：删除 ${ok} 项指标` +
        (blocked ? `，启用中跳过 ${blocked} 项` : '') +
        (failed ? `，失败 ${failed} 项` : '')
    )
  } finally {
    batchBusy.value = false
  }
}

/**
 * 归一化片段提取方式：历史中文名称转字典编码，空值默认知识库检索。
 */
function normalizeFragmentMode(value?: string) {
  const raw = String(value || '').trim()
  if (!raw) return FRAGMENT_MODE.KB
  return FRAGMENT_MODE_ALIASES[raw] || raw
}

/**
 * 清空 AI 美化撤销记录，避免切换指标或保存后把旧提示词恢复到新指标上。
 */
function resetPromptPolishState() {
  promptPolishState.loading = false
  promptPolishState.targetId = null
  promptPolishState.undoText = null
}

/**
 * 选中指标并填充右侧配置表单。
 * 片段提取方式缺省或为历史中文值时统一归一化为字典编码，避免下拉为空。
 */
function selectItem(item: any) {
  resetPromptPolishState()
  Object.assign(form, {
    ...item,
    fragmentMode: normalizeFragmentMode(item.fragmentMode)
  })
  snapshot = JSON.stringify(form)
}

/**
 * 调用模型生成或美化 AI 指标提取提示词。
 * 允许输入为空；成功后直接回填输入框并记录原文用于撤销，失败时保留原文不变。
 */
async function beautifyPrompt() {
  if (!form.id || form.extractMode !== EXTRACT_MODE.LLM || promptPolishState.loading) return
  const targetId = form.id
  const original = form.promptExtract ?? ''
  const targetName = form.name
  const targetFragmentMode = normalizeFragmentMode(form.fragmentMode)
  promptPolishState.loading = true
  try {
    const result = await polishIndicatorPrompt(targetId, {
      promptExtract: original,
      name: targetName,
      fragmentMode: targetFragmentMode
    })
    // 异步返回时若已切换指标则丢弃结果，避免覆盖其他指标的提示词
    if (form.id !== targetId) return
    const polished = typeof result === 'string' ? result.trim() : ''
    if (!polished) {
      toast('AI 美化失败，请稍后重试', 'err')
      return
    }
    promptPolishState.targetId = targetId
    promptPolishState.undoText = original
    form.promptExtract = polished
    toast('AI 美化完成')
  } catch (error: any) {
    // 美化失败时保留原提示词内容，不做本地模板兜底
    toast(error?.response?.data?.message || error?.message || 'AI 美化失败，请稍后重试', 'err')
  } finally {
    promptPolishState.loading = false
  }
}

/**
 * 撤销本次 AI 美化，恢复美化前的提示词原文。
 */
function undoPromptPolish() {
  if (!canUndoPrompt.value || promptPolishState.undoText === null) return
  form.promptExtract = promptPolishState.undoText
  promptPolishState.undoText = null
  promptPolishState.targetId = null
  toast('已撤销 AI 美化')
}

/**
 * 切换提取方式时补齐默认片段提取方式。
 * 大模型提取方式下片段提取方式默认知识库检索。
 */
function onExtractModeChange() {
  if (form.extractMode === EXTRACT_MODE.LLM) {
    form.fragmentMode = normalizeFragmentMode(form.fragmentMode)
  }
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
  return items.find((item) => item.code === code)?.name || (code === 'SQL' ? 'SQL提取' : '大模型提取')
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

/**
 * 保存配置：校验必填项后以启用状态提交，保存成功后刷新指标详情与分类树。
 */
async function save() {
  if (!form.id) {
    toast('请先在左侧选择指标', 'warn')
    return
  }
  // 指标名称与编码是保存配置的基础必填项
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
    // 保存配置后默认启用指标
    status: INDICATOR_STATUS.ENABLED,
    // 片段提取方式未选择时默认知识库检索
    fragmentMode: normalizeFragmentMode(form.fragmentMode),
    promptSegment: form.promptSegment,
    promptExtract: form.promptExtract,
    fieldName: form.fieldName,
    sqlText: form.sqlText,
    remark: form.remark
  })
  await refreshCurrent()
  toast(`指标「${form.name}」配置已保存并启用`)
}

/**
 * 保存草稿：允许配置未完成时暂存为草稿，不校验提取方式，保存后状态为草稿。
 */
async function saveDraft() {
  if (!form.id) {
    toast('请先在左侧选择指标', 'warn')
    return
  }
  // 草稿同样要求指标名称与编码完整，避免产生无法识别的脏数据
  if (!form.name?.trim() || !form.code?.trim()) {
    toast('指标名称与编码不能为空', 'err')
    return
  }
  await updateIndicator(form.id, {
    name: form.name.trim(),
    code: form.code.trim(),
    extractMode: form.extractMode || undefined,
    status: INDICATOR_STATUS.DRAFT,
    fragmentMode: normalizeFragmentMode(form.fragmentMode),
    promptSegment: form.promptSegment,
    promptExtract: form.promptExtract,
    fieldName: form.fieldName,
    sqlText: form.sqlText,
    remark: form.remark
  })
  await refreshCurrent()
  toast(`指标「${form.name}」已保存为草稿`)
}

async function refreshCurrent() {
  const detail = await fetchIndicator(form.id)
  resetPromptPolishState()
  Object.assign(form, detail)
  snapshot = JSON.stringify(form)
  await loadTree()
}

/**
 * 切换当前指标启用/停用状态；仅启用或停用状态展示该操作，草稿不调用。
 */
async function toggleStatus() {
  // 启用中执行停用，停用中执行启用
  const target = form.status === INDICATOR_STATUS.ENABLED
    ? INDICATOR_STATUS.DISABLED
    : INDICATOR_STATUS.ENABLED
  await updateIndicatorStatus(form.id, target)
  await refreshCurrent()
  toast(`指标「${form.name}」已${target === INDICATOR_STATUS.ENABLED ? '启用' : '停用'}`)
}

function resetForm() {
  if (!snapshot) {
    return
  }
  resetPromptPolishState()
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

/**
 * 打开试提取上传弹窗；仅大模型提取方式支持，SQL 方式不提供试提取。
 */
function openTest() {
  if (form.extractMode !== EXTRACT_MODE.LLM) {
    return
  }
  testState.file = null
  testState.loading = false
  testResultState.show = false
  testResultState.result = null
  if (trialFileInput.value) trialFileInput.value.value = ''
  testState.show = true
}

/**
 * 关闭试提取上传弹窗，提取进行中时不允许关闭以免丢失结果。
 */
function closeTestUpload() {
  if (testState.loading) return
  testState.show = false
}

/**
 * 触发隐藏的文件选择框，用于选择或重新选择本地材料。
 */
function pickTrialFile() {
  if (testState.loading) return
  trialFileInput.value?.click()
}

/**
 * 选择本地材料后校验大小并记录待提取文件。
 */
function onTrialFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  // 超过大小上限时拒绝选择，避免解析大文件耗时过长
  if (file.size > TRIAL_FILE_MAX_SIZE) {
    toast('文件超过 10MB 上限', 'warn')
    input.value = ''
    return
  }
  testState.file = file
}

/**
 * 清除已选材料并重置文件输入框，便于重新选择同名文件。
 */
function clearTrialFile() {
  testState.file = null
  if (trialFileInput.value) trialFileInput.value.value = ''
}

/**
 * 格式化文件大小用于上传弹窗展示。
 */
function formatFileSize(bytes: number) {
  // 大于等于 1MB 时按 MB 展示保留一位小数，否则按 KB 展示
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

/**
 * 上传材料并调用大模型试提取。
 * 使用当前表单中的 AI 指标提取提示词作为提取词，成功后关闭上传弹窗并打开结果弹窗。
 */
async function runTest() {
  // 仅大模型提取方式允许试提取
  if (form.extractMode !== EXTRACT_MODE.LLM) return
  if (!testState.file) {
    toast('请上传本地材料', 'warn')
    return
  }
  if (!form.promptExtract?.trim()) {
    toast('请先填写 AI 指标提取提示词', 'warn')
    return
  }
  testState.loading = true
  testResultState.result = null
  try {
    // 传入当前输入的提示词，确保未保存的提取词修改也能即时生效
    const result = await testIndicatorFile(form.id, testState.file, form.promptExtract.trim())
    testResultState.result = result
    testResultState.show = true
    testState.show = false
  } catch (error: any) {
    // 模型未接入或调用失败时提示失败，保留上传弹窗供用户重试
    toast(error?.response?.data?.message || error?.message || '试提取失败，请稍后重试', 'err')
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
    // 查询状态下删除成功后清空查询条件，重新拉取全部指标
    resetQueryFiltersIfSearching()
    await loadTree()
  } finally {
    deleting.value = false
  }
}

</script>

<style scoped>
/* 指标库页面撑满内容区高度，外层不滚动，分类树与配置面板各自在内部滚动 */
.indicator-page {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.indicator-split {
  height: 100%;
  min-height: 0;
  grid-template-rows: minmax(0, 1fr);
  align-items: stretch;
}

.indicator-split > .card {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  margin-bottom: 0;
}

.indicator-tree-card {
  position: relative;
  min-width: 0;
  min-height: 0;
}

.indicator-tree-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.indicator-tree-foot {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid #eceade;
}

.indicator-config-card {
  min-width: 0;
  min-height: 0;
}

.indicator-config-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.t-batch-tg {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: #1b7fb8;
  cursor: pointer;
  user-select: none;
  white-space: nowrap;
  text-decoration: none;
}

.t-batch-tg:hover {
  text-decoration: underline;
}

.batch-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
  flex-wrap: nowrap;
}

.tb-a,
.tb-done {
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 400;
  line-height: 1.4;
  padding: 2px 6px;
  border-radius: 5px;
  cursor: pointer;
  white-space: nowrap;
}

.tb-a {
  border: 1px solid #d5dee8;
  background: #fff;
  color: #374151;
}

.tb-a:hover:not(:disabled) {
  border-color: #9cc3e0;
  color: #1b7fb8;
  background: #f5fafe;
}

.tb-a.danger {
  color: #a32d2d;
}

.tb-a.danger:hover:not(:disabled) {
  border-color: #e8b4b4;
  background: #fdf6f6;
  color: #a32d2d;
}

.tb-a:disabled {
  opacity: 0.38;
  cursor: not-allowed;
}

.tb-done {
  border: none;
  background: transparent;
  color: #1b7fb8;
  padding: 2px 4px;
}

.tb-done:hover:not(:disabled) {
  text-decoration: underline;
}

.tb-done:disabled {
  opacity: 0.38;
  cursor: not-allowed;
}

.tree-group-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.tree-arrow {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 12px;
  height: 12px;
  color: #7c8da6;
  transition: transform 0.15s ease;
}

.tree-arrow.is-collapsed {
  transform: rotate(-90deg);
}

.tree-arrow svg {
  display: block;
}

.tree-group-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.t-chk {
  position: relative;
  flex: none;
  width: 13px;
  height: 13px;
  border: 1px solid #b9c6d6;
  border-radius: 3px;
  background: #fff;
  box-sizing: border-box;
  transition: all 0.12s;
}

.t-chk.on {
  background: #1b7fb8;
  border-color: #1b7fb8;
}

.t-chk.on::after {
  content: '';
  position: absolute;
  left: 3px;
  top: 0.5px;
  width: 4px;
  height: 7px;
  border: solid #fff;
  border-width: 0 1.6px 1.6px 0;
  transform: rotate(42deg);
}

.t-chk.part {
  background: #e7f3fb;
  border-color: #1b7fb8;
}

.t-chk.part::after {
  content: '';
  position: absolute;
  left: 2px;
  top: 4.5px;
  width: 7px;
  height: 1.6px;
  border-radius: 1px;
  background: #1b7fb8;
}

.tree-node.l1.picked,
.tree-node.l2.picked {
  background: #f3f8fc;
}

.tree-node.l2.picked:hover {
  background: #eaf3fa;
}

.tree-resizer {
  position: absolute;
  top: 0;
  right: -7px;
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 100%;
  cursor: col-resize;
}

.tree-resizer span {
  width: 3px;
  height: 52px;
  border-radius: 3px;
  background: transparent;
  transition: background-color 0.15s ease;
  pointer-events: none;
}

.tree-resizer:hover span,
.tree-resizer:focus-visible span,
.indicator-split.is-resizing .tree-resizer span {
  background: #8abce8;
}

.tree-resizer:focus-visible {
  outline: none;
}

.indicator-split.is-resizing {
  user-select: none;
}

.indicator-tree-list .indicator-cat-node {
  font-size: 14px;
}

.indicator-tree-list .indicator-cat-node .count {
  font-size: 13px;
}

.indicator-tree-child {
  position: relative;
}

.indicator-leaf-node {
  padding-top: 9px;
  padding-bottom: 9px;
  padding-left: 30px;
  background-image: linear-gradient(#dbe4ee, #dbe4ee);
  background-repeat: no-repeat;
  background-size: 1px 100%;
  background-position: 15px 0;
}

.indicator-leaf-node.is-last-child {
  background-size: 1px 50%;
}

.indicator-leaf-node::after {
  content: '';
  position: absolute;
  left: 15px;
  top: 50%;
  width: 13px;
  border-top: 1px solid #dbe4ee;
  pointer-events: none;
}

.indicator-tree-list .ind-code {
  min-width: 68px;
  margin-right: 10px;
  font-size: 12px;
  color: #5f9fcb;
  opacity: 1;
}

.indicator-tree-list .tree-node.sel .ind-nm {
  color: #1677b8;
  font-weight: 500;
}

.cat-node-tools {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.field-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 5px;
}

.field-label-row label {
  margin-bottom: 0;
}

.prompt-tools {
  display: flex;
  align-items: center;
  gap: 6px;
}

.trial-prompt-preview {
  padding: 9px 11px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fafafa;
  font-size: 12px;
  line-height: 1.7;
  color: #4b5563;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 110px;
  overflow-y: auto;
}

.trial-upload {
  outline: none;
}

.trial-upload:focus-visible {
  border-color: #185fa5;
  background: #f0f7ff;
}

.trial-file-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid #d9d4c5;
  border-radius: 8px;
  background: #faf8f2;
}

.trial-file-name {
  font-size: 12.5px;
  font-weight: 600;
  color: #1f2937;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.trial-result-indicator {
  display: flex;
  gap: 24px;
  margin-bottom: 12px;
  padding: 9px 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #f8fafc;
  font-size: 12px;
  color: #374151;
}

.trial-result-indicator span {
  color: #9ca3af;
  margin-right: 6px;
}

@media (max-width: 900px) {
  .tree-resizer {
    display: none;
  }
}
</style>

<style>
body.indicator-tree-resizing,
body.indicator-tree-resizing * {
  cursor: col-resize !important;
  user-select: none !important;
}
</style>
