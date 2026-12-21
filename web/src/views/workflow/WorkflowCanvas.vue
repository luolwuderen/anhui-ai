<template>
  <div class="wf-stage">
    <aside class="wf-palette">
      <input v-model="paletteQuery" class="wf-pal-q" placeholder="搜索节点…" />
      <div v-for="group in paletteGroups" :key="group.name" class="wf-pal-group">
        <div class="wf-pal-sec">{{ group.name }}</div>
        <div
          v-for="meta in group.items"
          :key="meta.code"
          class="pal-item"
          draggable="true"
          :title="meta.desc"
          @click="addFromPalette(meta.code)"
          @dragstart="onPaletteDrag($event, meta.code)"
        >
          <span class="pi" :style="{ background: meta.color }">{{ meta.icon }}</span>
          <span class="nm">{{ meta.label }}</span>
        </div>
      </div>
      <div v-if="!catalog.length" class="wf-pal-empty">节点类型字典未加载</div>
      <div v-else-if="!paletteGroups.length" class="wf-pal-empty">未找到匹配的节点</div>
    </aside>

    <section class="wf-main">
      <div class="wf-toolbar">
        <a class="tb-btn" title="缩放至显示全部节点" @click="fitView()">⤢ 适应视图</a>
        <span class="wf-zoomgrp">
          <a class="tb-btn zi" title="缩小" @click="zoomStep(-0.1)">−</a>
          <span class="wf-zoomval" title="恢复 100% 并适应视图" @click="zoomReset">{{ Math.round(zoom * 100) }}%</span>
          <a class="tb-btn zi" title="放大" @click="zoomStep(0.1)">＋</a>
        </span>
        <a
          class="tb-btn"
          :class="{ primary: linkMode }"
          title="连线模式：选中节点后点击，再点击目标节点建立连线"
          @click="toggleLinkMode"
        >
          ⛓ 连线模式
        </a>
        <a class="tb-btn" title="按执行层级自动对齐并适应视图" @click="runAutoLayout">⛶ 自动排版</a>
        <a class="tb-btn" title="删除选中的节点" @click="deleteSelected">🗑 删除节点</a>
        <span class="wf-toolbar-sep"></span>
        <a class="tb-btn" :class="{ disabled: !canUndo }" title="撤销（Ctrl+Z）" @click="undo">↶ 撤销</a>
        <a class="tb-btn" :class="{ disabled: !canRedo }" title="重做（Ctrl+Shift+Z）" @click="redo">↷ 重做</a>
        <span v-if="linkMode" class="wf-link-tip">请点击目标节点完成连线，Esc 取消</span>
        <span v-else class="wf-toolbar-hint">滚轮缩放 · 拖拽节点调整位置 · 点击连线配置参数映射</span>
      </div>

      <div ref="wrapRef" class="wf-cvwrap" @dragover.prevent @drop="onDrop" @wheel="onWheel">
        <div class="wf-zoombox" :style="zoomboxStyle">
          <div class="wf-canvas" :class="{ connecting: linkMode }" :style="canvasStyle" @click="clearSelection">
            <svg class="wf-svg" :width="CANVAS_WIDTH" :height="CANVAS_HEIGHT">
              <defs>
                <marker
                  id="wf-arrow"
                  markerWidth="8"
                  markerHeight="8"
                  refX="7"
                  refY="3"
                  orient="auto"
                >
                  <path d="M0,0 L0,6 L7,3 z" fill="#9FB3D1" />
                </marker>
              </defs>
              <g v-for="edge in edgeViews" :key="edge.key">
                <path class="wf-edge" :d="edge.path" marker-end="url(#wf-arrow)" />
                <path class="wf-edge-hit" :d="edge.path" @click.stop="openMapping(edge.from, edge.to)" />
                <circle
                  v-if="edge.mappingCount"
                  class="wf-edge-dot"
                  :cx="edge.midX"
                  :cy="edge.midY"
                  r="3"
                >
                  <title>已配置 {{ edge.mappingCount }} 组字段映射</title>
                </circle>
                <text v-if="edge.text" class="wf-edge-label" :x="edge.midX" :y="edge.midY - 9">
                  {{ edge.text }}
                </text>
              </g>
            </svg>

            <div v-if="!nodes.length" class="wf-empty">
              <div class="ic">◫</div>
              <b>画布为空</b>
              <span>从左侧「节点库」点击或拖拽添加节点，<br />再开启「连线模式」建立执行链路</span>
            </div>

            <div
              v-for="node in nodes"
              :key="node.id"
              class="wf-node"
              :class="nodeClass(node)"
              :style="{ left: `${node.x || 0}px`, top: `${node.y || 0}px` }"
              @mousedown="startDrag($event, node)"
              @click.stop="onNodeClick(node)"
            >
              <div class="nhead" :style="{ borderLeft: `3px solid ${metaOf(node.type).color}` }">
                <span class="pi" :style="{ background: metaOf(node.type).color }">{{ metaOf(node.type).icon }}</span>
                <b :title="node.name">{{ node.name }}</b>
                <span v-if="metaOf(node.type).label !== node.name" class="nty">{{ metaOf(node.type).label }}</span>
                <span v-if="isBreakpoint(node.id)" class="bp-dot" title="断点：调试运行将在此节点前暂停"></span>
                <span v-if="node.id === pausedNodeId" class="bp-paused" title="调试暂停于此">⏸</span>
              </div>
              <div class="nbody">
                <div class="nsub" :title="nodeDescription(node)">{{ nodeDescription(node) }}</div>
                <div class="nio">
                  <span>出参 <em>{{ outDegree(node.id) }}</em></span>
                  <span class="sep">|</span>
                  <span>{{ node.type }}</span>
                  <span v-if="traceOf(node.id)" class="stt" :class="`stt-${traceOf(node.id)?.status?.toLowerCase()}`">
                    {{ traceText(node.id) }}
                  </span>
                  <span v-else class="stt">待配置</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <aside class="wf-insp">
      <template v-if="selectedNode">
        <div class="insp-hd">
          <span class="pi" :style="{ background: metaOf(selectedNode.type).color }">{{ metaOf(selectedNode.type).icon }}</span>
          <b>{{ selectedNode.name }}</b>
          <span class="tag gray">{{ metaOf(selectedNode.type).label }}</span>
          <i class="insp-x" title="关闭" @click="clearSelection">✕</i>
        </div>

        <div class="insp-sec">基础配置</div>
        <div class="field">
          <label>节点名称</label>
          <input :value="selectedNode.name" :disabled="readonly" @change="updateNodeName" />
        </div>
        <div class="field">
          <label>节点说明</label>
          <input
            :value="selectedNode.config?.desc || ''"
            placeholder="补充该节点的处理说明"
            :disabled="readonly"
            @change="onTextConfig('desc', $event)"
          />
        </div>

        <div class="insp-sec">调试</div>
        <button
          class="btn ghost small wf-bp-btn"
          :class="{ active: isBreakpoint(selectedNode.id) }"
          @click="toggleBreakpoint(selectedNode.id)"
        >
          {{ isBreakpoint(selectedNode.id) ? '● 取消断点' : '○ 设为断点' }}
        </button>
        <div class="insp-hint">调试运行时会在断点节点执行前暂停，可查看已执行节点的输入输出后继续。</div>

        <template v-if="selectedNode.type === 'cond'">
          <div class="field">
            <label>路由模式</label>            <select :value="condModeCode" :disabled="readonly" @change="onCondMode">
              <option v-for="item in condModeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="insp-sec">条件出线（表达式为空表示默认分支）</div>
          <div v-if="!outgoingEdges(selectedNode.id).length" class="insp-hint">
            开启「连线模式」从本节点连出至少 2 条分支
          </div>
          <div v-for="edge in outgoingEdges(selectedNode.id)" :key="edgeKey(edge)" class="cond-row">
            <input
              :value="edge.condition || ''"
              placeholder="如：indicatorComplete == true"
              :disabled="readonly"
              @change="onEdgeText(edge, 'condition', $event)"
            />
            <input
              :value="edge.label || ''"
              placeholder="分支说明"
              :disabled="readonly"
              @change="onEdgeText(edge, 'label', $event)"
            />
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'fork'">
          <div class="insp-hint">
            并行分支从本节点引出的多条连线同时调度，各分支互不阻塞，最终汇聚到同一个结果聚合节点；出线不支持条件表达式。
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'agg'">
          <div class="insp-hint">结果聚合至少需要 2 条入线，用于汇总规则、AI、专家等多路结论并判定风险等级。</div>
        </template>

        <template v-else-if="selectedNode.type === 'ai'">
          <div class="field">
            <label>调用模型</label>
            <input
              :value="selectedNode.config?.model || ''"
              placeholder="填写模型编码，留空按场景路由"
              :disabled="readonly"
              @change="onTextConfig('model', $event)"
            />
          </div>
          <div class="field">
            <label>提示词模板</label>
            <textarea
              rows="4"
              :value="selectedNode.config?.prompt || ''"
              placeholder="如：你是财政评审中心审核专家，请依据政策原文与材料片段判断{rule_name}，强制以 JSON 输出结论"
              :disabled="readonly"
              @change="onTextConfig('prompt', $event)"
            ></textarea>
          </div>
          <div class="field">
            <label>知识库挂载</label>
            <input
              :value="selectedNode.config?.knowledgeBase || ''"
              placeholder="填写知识库名称或编码，留空表示不挂载"
              :disabled="readonly"
              @change="onTextConfig('knowledgeBase', $event)"
            />
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'rule'">
          <div class="field">
            <label>绑定规则集</label>
            <input
              :value="selectedNode.config?.ruleSet || ''"
              placeholder="填写规则集编码，如 R-2026-012"
              :disabled="readonly"
              @change="onTextConfig('ruleSet', $event)"
            />
          </div>
          <div class="field">
            <label class="chk">
              <input
                type="checkbox"
                :checked="!!selectedNode.config?.veto"
                :disabled="readonly"
                @change="onBoolConfig('veto', $event)"
              />
              <span>命中即一票否决</span>
            </label>
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'rag' || selectedNode.type === 'ragq' || selectedNode.type === 'expert'">
          <div class="field">
            <label>召回条数</label>
            <input
              type="number"
              min="1"
              max="50"
              :value="selectedNode.config?.topK ?? ''"
              placeholder="默认由服务端配置"
              :disabled="readonly"
              @change="onNumberConfig('topK', $event)"
            />
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'extract'">
          <div class="field">
            <label>指标范围</label>
            <input
              :value="selectedNode.config?.indicatorScope || ''"
              placeholder="留空表示全量指标，或填写分类编码"
              :disabled="readonly"
              @change="onTextConfig('indicatorScope', $event)"
            />
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'output'">
          <div class="field">
            <label>输出内容</label>
            <label class="chk">
              <input
                type="checkbox"
                :checked="selectedNode.config?.outputConclusion !== false"
                :disabled="readonly"
                @change="onBoolConfig('outputConclusion', $event)"
              />
              <span>结构化结论数据（回传债务模块）</span>
            </label>
            <label class="chk">
              <input
                type="checkbox"
                :checked="selectedNode.config?.outputReport !== false"
                :disabled="readonly"
                @change="onBoolConfig('outputReport', $event)"
              />
              <span>审核报告文件</span>
            </label>
          </div>
        </template>

        <template v-else-if="selectedNode.type === 'subflow'">
          <div class="field">
            <label>引用子流程</label>
            <select
              :value="String(selectedNode.config?.workflowId ?? '')"
              :disabled="readonly"
              @change="onSubflowChange"
            >
              <option value="">请选择流程</option>
              <option v-for="item in workflows" :key="item.id" :value="String(item.id)">
                {{ item.name }}
              </option>
            </select>
          </div>
          <div class="insp-hint">子流程嵌套最多 5 层，且不能循环引用当前流程。</div>
        </template>

        <template v-else-if="selectedNode.type === 'dify'">
          <div class="field">
            <label>输入模板（JSON）</label>
            <textarea
              rows="4"
              :value="selectedNode.config?.inputs || ''"
              placeholder='{"projectId":"{{projectId}}","query":"{{query}}"}'
              :disabled="readonly"
              @change="onTextConfig('inputs', $event)"
            ></textarea>
          </div>
          <div class="insp-hint" v-pre>
            留空时按项目、正文、检索问题等固定字段透传；模板字符串里的 {{key}} 会替换为上游入参。
          </div>
          <div class="insp-hint">调用参数「dify.app.id」配置的工作流应用，结果写入 difyOutput / difyRunId。</div>
        </template>

        <div class="insp-sec">异常处理</div>
        <div class="form-grid">
          <div class="field">
            <label>超时（秒）</label>
            <input
              type="number"
              min="1"
              :value="selectedNode.config?.timeoutSeconds ?? ''"
              placeholder="120"
              :disabled="readonly"
              @change="onNumberConfig('timeoutSeconds', $event)"
            />
          </div>
          <div class="field">
            <label>重试次数</label>
            <input
              type="number"
              min="0"
              max="10"
              :value="selectedNode.config?.maxRetries ?? ''"
              placeholder="0-10"
              :disabled="readonly"
              @change="onNumberConfig('maxRetries', $event)"
            />
          </div>
        </div>
        <div class="field">
          <label>节点失败策略</label>
          <select :value="selectedNode.failStrategy || ''" :disabled="readonly" @change="onFailStrategyChange">
            <option value="">沿用流程策略</option>
            <option v-for="item in failStrategyOptions" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>

        <template v-if="incomingEdges(selectedNode.id).length">
          <div class="insp-sec">输入映射（来自上游连线）</div>
          <div
            v-for="edge in incomingEdges(selectedNode.id)"
            :key="edgeKey(edge)"
            class="map-link"
          >
            <span>← {{ nodeName(edge.from) }} · {{ mappingCount(edge) }} 条映射</span>
            <a @click="openMapping(edge.from, edge.to)">配置</a>
          </div>
        </template>

        <button class="btn primary small insp-save" :disabled="readonly" @click="saveNodeConfig">保存节点配置</button>
      </template>

      <template v-else>
        <div class="insp-hd"><b>节点配置</b></div>
        <div v-if="!nodes.length" class="insp-empty">画布为空，请从左侧节点库添加节点。</div>
        <div v-else class="insp-empty">在画布中点击任一节点查看并编辑配置参数。</div>
        <div class="insp-sec">流程统计</div>
        <div class="insp-stat">
          节点 {{ nodes.length }} 个 · 连线 {{ edges.length }} 条<br />
          AI 节点 {{ countType(['ai', 'expert']) }} 个 · 规则节点 {{ countType(['rule']) }} 个
        </div>
      </template>
    </aside>

    <div v-if="mapOpen" class="wf-mask" @click.self="closeMapping">
      <div class="wf-modal">
        <div class="wf-modal-hd">
          <span>参数映射 — {{ nodeName(mapFrom) }} → {{ nodeName(mapTo) }}</span>
          <i class="insp-x" @click="closeMapping">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div class="wf-modal-tip">
            配置上游节点输出字段如何传递到下游节点入参，实现数据无缝流转。连线同时决定执行顺序：引擎按有向无环图拓扑排序依次调度节点。未配置映射的连线将原样透传上游节点全部输出。
          </div>
          <table class="wf-map-tb">
            <thead>
              <tr>
                <th>源节点输出字段</th>
                <th class="arrow"></th>
                <th>目标节点入参</th>
                <th class="op"></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in mapRows" :key="index">
                <td>
                  <select v-model="row.source" :disabled="readonly">
                    <option v-for="option in withValue(mapSourceOptions, row.source)" :key="option" :value="option">
                      {{ option }}
                    </option>
                  </select>
                </td>
                <td class="arrow">→</td>
                <td>
                  <select v-model="row.target" :disabled="readonly">
                    <option v-for="option in withValue(mapTargetOptions, row.target)" :key="option" :value="option">
                      {{ option }}
                    </option>
                  </select>
                </td>
                <td class="op"><a @click="mapRows.splice(index, 1)">删除</a></td>
              </tr>
              <tr v-if="!mapRows.length">
                <td colspan="4" class="empty">暂未配置映射，未配置时原样透传上游输出</td>
              </tr>
            </tbody>
          </table>
          <div class="wf-modal-actions">
            <button class="btn ghost small" :disabled="readonly" @click="addMapRow">＋ 新增映射</button>
            <a class="danger-link" @click="removeEdgeInDialog">删除该连线</a>
          </div>
        </div>
        <div class="wf-modal-ft">
          <button class="btn ghost small" @click="closeMapping">关闭</button>
          <button class="btn primary small" :disabled="readonly" @click="saveMapping">保存映射</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import type { DictMap, DictItem } from '@/utils/dict'
import { dictItems, dictLabel } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import type { NodeTrace, WorkflowDefinition, WorkflowEdge, WorkflowNode } from '@/api/workflow'
import {
  CANVAS_HEIGHT,
  CANVAS_WIDTH,
  NODE_GROUPS,
  NODE_HEIGHT,
  NODE_ICONS,
  NODE_WIDTH,
  autoLayout,
  buildDefinition,
  defaultMapping,
  inFields,
  nodeTypeCatalog,
  outFields,
  topoLevels,
  wouldCreateCycle,
  type NodeTypeMeta
} from './workflowCanvas'

const props = withDefaults(
  defineProps<{
    modelValue: WorkflowDefinition
    readonly?: boolean
    dicts?: DictMap
    workflows?: Array<{ id: number; name: string }>
    trace?: NodeTrace[]
    breakpoints?: string[]
    pausedNodeId?: string
  }>(),
  {
    readonly: false,
    dicts: () => ({}),
    workflows: () => [],
    trace: () => [],
    breakpoints: () => [],
    pausedNodeId: ''
  }
)

const emit = defineEmits<{
  (event: 'update:modelValue', value: WorkflowDefinition): void
  (event: 'change'): void
  (event: 'select', id: string): void
  (event: 'toggle-breakpoint', id: string): void
}>()

const nodes = ref<WorkflowNode[]>([])
const edges = ref<WorkflowEdge[]>([])
const selectedId = ref('')
const paletteQuery = ref('')
const zoom = ref(1)
const linkMode = ref(false)
const linkFrom = ref('')
const wrapRef = ref<HTMLElement | null>(null)
const undoStack = ref<string[]>([])
const redoStack = ref<string[]>([])

const mapOpen = ref(false)
const mapFrom = ref('')
const mapTo = ref('')
const mapRows = ref<Array<{ source: string; target: string }>>([])

initFromModel()

function initFromModel() {
  nodes.value = (props.modelValue?.nodes || []).map((node) => ({
    ...node,
    config: { ...(node.config || {}) }
  }))
  edges.value = (props.modelValue?.edges || []).map((edge) => ({
    ...edge,
    mapping: edge.mapping ? { ...edge.mapping } : undefined
  }))
}

const catalog = computed(() => nodeTypeCatalog(dictItems(props.dicts, 'workflow_node_type')))
const catalogMap = computed(() => new Map(catalog.value.map((item) => [item.code, item])))

const paletteGroups = computed(() => {
  const keyword = paletteQuery.value.trim().toLowerCase()
  return NODE_GROUPS.map((group) => ({
    name: group.name,
    items: group.items
      .map((code) => catalogMap.value.get(code))
      .filter((meta): meta is NodeTypeMeta => !!meta)
      .filter(
        (meta) =>
          !keyword ||
          meta.label.toLowerCase().includes(keyword) ||
          meta.code.toLowerCase().includes(keyword) ||
          meta.desc.toLowerCase().includes(keyword)
      )
  })).filter((group) => group.items.length)
})

const selectedNode = computed(() => nodes.value.find((node) => node.id === selectedId.value) || null)
const condModeOptions = computed<DictItem[]>(() => {
  const items = dictItems(props.dicts, 'workflow_cond_mode')
  return items.length ? items : [
    { code: 'EXCLUSIVE', name: 'EXCLUSIVE' },
    { code: 'MULTI', name: 'MULTI' }
  ]
})
const failStrategyOptions = computed(() => dictItems(props.dicts, 'workflow_fail_strategy'))
const condModeCode = computed(() => String(selectedNode.value?.config?.mode || 'exclusive').toUpperCase())
const traceMap = computed(() => {
  const map = new Map<string, NodeTrace>()
  ;(props.trace || []).forEach((item) => map.set(item.nodeId, item))
  return map
})

const canvasStyle = computed(() => ({ transform: `scale(${zoom.value})` }))
const zoomboxStyle = computed(() => ({
  width: `${Math.round(CANVAS_WIDTH * zoom.value)}px`,
  height: `${Math.round(CANVAS_HEIGHT * zoom.value)}px`
}))

interface EdgeView {
  key: string
  from: string
  to: string
  path: string
  midX: number
  midY: number
  mappingCount: number
  text: string
}

const edgeViews = computed<EdgeView[]>(() => {
  const nodeMap = new Map(nodes.value.map((node) => [node.id, node]))
  return edges.value.flatMap((edge) => {
    const from = nodeMap.get(edge.from)
    const to = nodeMap.get(edge.to)
    if (!from || !to) {
      return []
    }
    const x1 = (from.x || 0) + NODE_WIDTH
    const y1 = (from.y || 0) + NODE_HEIGHT / 2
    const x2 = to.x || 0
    const y2 = (to.y || 0) + NODE_HEIGHT / 2
    const dx = Math.max(40, Math.abs(x2 - x1) / 2)
    const text = (edge.label || edge.condition || '').trim()
    return [
      {
        key: edgeKey(edge),
        from: edge.from,
        to: edge.to,
        path: `M${x1},${y1} C${x1 + dx},${y1} ${x2 - dx},${y2} ${x2},${y2}`,
        midX: (x1 + x2) / 2,
        midY: (y1 + y2) / 2,
        mappingCount: edge.mapping ? Object.keys(edge.mapping).length : 0,
        text: text.length > 18 ? `${text.slice(0, 18)}…` : text
      }
    ]
  })
})

const mapSourceOptions = computed(() => {
  const node = nodes.value.find((item) => item.id === mapFrom.value)
  return node ? outFields(node.type) : outFields('_def')
})
const mapTargetOptions = computed(() => {
  const node = nodes.value.find((item) => item.id === mapTo.value)
  return node ? inFields(node.type) : inFields('_def')
})

const canUndo = computed(() => undoStack.value.length > 0)
const canRedo = computed(() => redoStack.value.length > 0)

function metaOf(type: string): NodeTypeMeta {
  return (
    catalogMap.value.get(type) || {
      code: type,
      label: type,
      color: '#64748B',
      icon: NODE_ICONS[type] || '◫',
      desc: ''
    }
  )
}

function nodeDescription(node: WorkflowNode): string {
  return node.config?.desc || metaOf(node.type).desc || '待配置'
}

function edgeKey(edge: WorkflowEdge): string {
  return `${edge.from}>${edge.to}`
}

function nodeName(id: string): string {
  return nodes.value.find((node) => node.id === id)?.name || id
}

function outDegree(id: string): number {
  return edges.value.filter((edge) => edge.from === id).length
}

function outgoingEdges(id: string): WorkflowEdge[] {
  return edges.value.filter((edge) => edge.from === id)
}

function incomingEdges(id: string): WorkflowEdge[] {
  return edges.value.filter((edge) => edge.to === id)
}

function countType(types: string[]): number {
  return nodes.value.filter((node) => types.includes(node.type)).length
}

function mappingCount(edge: WorkflowEdge): number {
  return edge.mapping ? Object.keys(edge.mapping).length : 0
}

function traceOf(id: string): NodeTrace | undefined {
  return traceMap.value.get(id)
}

function traceText(id: string): string {
  const trace = traceOf(id)
  return trace ? dictLabel(props.dicts, 'workflow_node_status', trace.status) : ''
}

function nodeClass(node: WorkflowNode) {
  return {
    sel: node.id === selectedId.value,
    'link-source': linkMode.value && node.id === linkFrom.value,
    'has-breakpoint': isBreakpoint(node.id),
    'paused-node': node.id === props.pausedNodeId,
    [`trace-${(traceOf(node.id)?.status || '').toLowerCase()}`]: !!traceOf(node.id)
  }
}

function isBreakpoint(id: string): boolean {
  return (props.breakpoints || []).includes(id)
}

function toggleBreakpoint(id: string) {
  emit('toggle-breakpoint', id)
}

function editable(): boolean {
  if (props.readonly) {
    toast('启用状态流程为只读，如需调整请先「停用」', 'warn')
    return false
  }
  return true
}

function inputValue(event: Event): string {
  return (event.target as HTMLInputElement).value
}

function selectValue(event: Event): string {
  return (event.target as HTMLSelectElement).value
}

function snapshot(): string {
  return JSON.stringify(
    buildDefinition({
      ...props.modelValue,
      nodes: nodes.value,
      edges: edges.value
    })
  )
}

function pushHistory() {
  undoStack.value.push(snapshot())
  if (undoStack.value.length > 60) {
    undoStack.value.shift()
  }
  redoStack.value = []
}

function applySnapshot(json: string) {
  const definition = JSON.parse(json) as WorkflowDefinition
  nodes.value = definition.nodes || []
  edges.value = definition.edges || []
  selectedId.value = ''
  commit()
}

function undo() {
  const previous = undoStack.value.pop()
  if (!previous) {
    toast('没有可撤销的操作', 'warn')
    return
  }
  redoStack.value.push(snapshot())
  applySnapshot(previous)
}

function redo() {
  const next = redoStack.value.pop()
  if (!next) {
    toast('没有可重做的操作', 'warn')
    return
  }
  undoStack.value.push(snapshot())
  applySnapshot(next)
}

function commit() {
  emit(
    'update:modelValue',
    buildDefinition({
      ...props.modelValue,
      nodes: nodes.value,
      edges: edges.value
    })
  )
  emit('change')
}

function nextId(type: string): string {
  return `${type}_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`
}

function addNode(type: string, x?: number, y?: number) {
  if (!editable()) {
    return
  }
  if (!catalogMap.value.has(type)) {
    toast('未知节点类型', 'warn')
    return
  }
  pushHistory()
  const meta = metaOf(type)
  const node: WorkflowNode = {
    id: nextId(type),
    type,
    name: meta.label,
    config: {},
    x: x ?? Math.max(16, Math.round((wrapRef.value?.scrollLeft || 0) / zoom.value) + 120),
    y: y ?? Math.max(40, Math.round((wrapRef.value?.scrollTop || 0) / zoom.value) + 120),
    failStrategy: undefined
  }
  nodes.value.push(node)
  selectedId.value = node.id
  commit()
  toast(`已添加节点「${meta.label}」· 可拖拽调整位置`)
}

function addFromPalette(type: string) {
  addNode(type)
}

function onPaletteDrag(event: DragEvent, code: string) {
  event.dataTransfer?.setData('text/plain', code)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
}

function onDrop(event: DragEvent) {
  const code = event.dataTransfer?.getData('text/plain')
  if (!code) {
    toast('未读取到拖拽的节点类型，请从左侧节点库拖拽', 'warn')
    return
  }
  if (!catalogMap.value.has(code)) {
    toast('未知节点类型', 'warn')
    return
  }
  const wrap = wrapRef.value
  const rect = wrap?.getBoundingClientRect()
  const left = rect?.left || 0
  const top = rect?.top || 0
  const x = (event.clientX - left + (wrap?.scrollLeft || 0)) / zoom.value - NODE_WIDTH / 2
  const y = (event.clientY - top + (wrap?.scrollTop || 0)) / zoom.value - NODE_HEIGHT / 2
  addNode(
    code,
    Math.min(CANVAS_WIDTH - NODE_WIDTH, Math.max(0, Math.round(x))),
    Math.min(CANVAS_HEIGHT - NODE_HEIGHT, Math.max(0, Math.round(y)))
  )
}

let dragCleanup: (() => void) | null = null

function startDrag(event: MouseEvent, node: WorkflowNode) {
  if (props.readonly || linkMode.value || event.button !== 0) {
    return
  }
  event.preventDefault()
  const startX = event.clientX
  const startY = event.clientY
  const originX = node.x || 0
  const originY = node.y || 0
  const before = snapshot()
  let moved = false
  let recorded = false
  const move = (moveEvent: MouseEvent) => {
    const dx = (moveEvent.clientX - startX) / zoom.value
    const dy = (moveEvent.clientY - startY) / zoom.value
    if (Math.abs(dx) + Math.abs(dy) > 3) {
      moved = true
    }
    if (!moved) {
      return
    }
    if (!recorded) {
      undoStack.value.push(before)
      if (undoStack.value.length > 60) {
        undoStack.value.shift()
      }
      redoStack.value = []
      recorded = true
    }
    node.x = Math.min(CANVAS_WIDTH - NODE_WIDTH, Math.max(0, Math.round(originX + dx)))
    node.y = Math.min(CANVAS_HEIGHT - NODE_HEIGHT, Math.max(0, Math.round(originY + dy)))
  }
  const up = () => {
    document.removeEventListener('mousemove', move)
    document.removeEventListener('mouseup', up)
    dragCleanup = null
    if (recorded) {
      commit()
    }
  }
  dragCleanup = up
  document.addEventListener('mousemove', move)
  document.addEventListener('mouseup', up)
}

function clearSelection() {
  if (linkMode.value) {
    cancelLink()
  }
  selectedId.value = ''
  emit('select', '')
}

function onNodeClick(node: WorkflowNode) {
  if (linkMode.value) {
    if (node.id === linkFrom.value) {
      return
    }
    connect(linkFrom.value, node.id)
    cancelLink()
    return
  }
  selectedId.value = node.id
  emit('select', node.id)
}

function toggleLinkMode() {
  if (props.readonly) {
    toast('启用状态流程为只读，如需调整请先「停用」', 'warn')
    return
  }
  if (linkMode.value) {
    cancelLink()
    return
  }
  if (!selectedId.value) {
    toast('请先点击选择一个起始节点', 'warn')
    return
  }
  linkMode.value = true
  linkFrom.value = selectedId.value
  toast('连线模式：请点击目标节点')
}

function cancelLink() {
  linkMode.value = false
  linkFrom.value = ''
}

function connect(from: string, to: string) {
  if (edges.value.some((edge) => edge.from === from && edge.to === to)) {
    toast('该连线已存在', 'warn')
    return
  }
  if (wouldCreateCycle(nodes.value, edges.value, from, to)) {
    toast('不能建立环路连线', 'warn')
    return
  }
  pushHistory()
  edges.value.push({ from, to, condition: '', label: '', mapping: undefined })
  commit()
  toast(`已建立连线：${nodeName(from)} → ${nodeName(to)}`)
  openMapping(from, to)
}

function deleteSelected() {
  const node = selectedNode.value
  if (!node) {
    toast('请先点击选择要删除的节点', 'warn')
    return
  }
  if (!editable()) {
    return
  }
  pushHistory()
  nodes.value = nodes.value.filter((item) => item.id !== node.id)
  edges.value = edges.value.filter((edge) => edge.from !== node.id && edge.to !== node.id)
  selectedId.value = ''
  commit()
  toast(`已删除节点「${node.name}」`)
}

function runAutoLayout() {
  if (!editable()) {
    return
  }
  if (!nodes.value.length) {
    toast('画布为空，无需排版', 'warn')
    return
  }
  pushHistory()
  nodes.value = autoLayout(nodes.value, edges.value)
  commit()
  const levels = new Set(topoLevels(nodes.value, edges.value).values()).size
  toast(`已按执行层级自动排版（${levels} 层 · ${nodes.value.length} 节点）`)
  nextTick(() => fitView(false))
}

function setZoom(value: number) {
  zoom.value = Math.min(1.6, Math.max(0.3, Math.round(value * 100) / 100))
}

function zoomStep(delta: number) {
  setZoom(zoom.value + delta)
}

function zoomReset() {
  setZoom(1)
  fitView(false)
}

function fitView(showToast = true) {
  const wrap = wrapRef.value
  if (!wrap || !nodes.value.length) {
    setZoom(1)
    return
  }
  let x1 = Number.POSITIVE_INFINITY
  let y1 = Number.POSITIVE_INFINITY
  let x2 = 0
  let y2 = 0
  nodes.value.forEach((node) => {
    x1 = Math.min(x1, node.x || 0)
    y1 = Math.min(y1, node.y || 0)
    x2 = Math.max(x2, (node.x || 0) + NODE_WIDTH)
    y2 = Math.max(y2, (node.y || 0) + NODE_HEIGHT)
  })
  const availableWidth = Math.max(200, wrap.clientWidth - 56)
  const availableHeight = Math.max(160, wrap.clientHeight - 64)
  const zoomValue = Math.min(
    availableWidth / Math.max(1, x2 - x1),
    availableHeight / Math.max(1, y2 - y1),
    1.15
  )
  zoom.value = Math.min(1.15, Math.max(0.3, Math.round(zoomValue * 100) / 100))
  nextTick(() => {
    if (!wrap) {
      return
    }
    const width = (x2 - x1) * zoom.value
    const height = (y2 - y1) * zoom.value
    wrap.scrollLeft = Math.max(0, x1 * zoom.value - (wrap.clientWidth - width) / 2)
    wrap.scrollTop = Math.max(0, y1 * zoom.value - (wrap.clientHeight - height) / 2)
  })
  if (showToast) {
    toast(`已适应视图 · ${Math.round(zoom.value * 100)}%（共 ${nodes.value.length} 个节点）`)
  }
}

function onWheel(event: WheelEvent) {
  if (!event.ctrlKey && !event.metaKey) {
    return
  }
  event.preventDefault()
  setZoom(zoom.value + (event.deltaY > 0 ? -0.1 : 0.1))
}

function updateNodeName(event: Event) {
  const node = selectedNode.value
  if (!node || !editable()) {
    return
  }
  const value = inputValue(event).trim() || node.name
  if (value === node.name) {
    return
  }
  pushHistory()
  node.name = value
  commit()
}

function patchConfig(key: string, value: unknown) {
  const node = selectedNode.value
  if (!node || !editable()) {
    return
  }
  pushHistory()
  node.config = { ...(node.config || {}), [key]: value }
  commit()
}

function onTextConfig(key: string, event: Event) {
  patchConfig(key, inputValue(event).trim())
}

function onNumberConfig(key: string, event: Event) {
  const raw = inputValue(event).trim()
  if (raw === '') {
    patchConfig(key, undefined)
    return
  }
  const value = Number(raw)
  if (Number.isNaN(value)) {
    toast('请输入合法数字', 'warn')
    return
  }
  patchConfig(key, value)
}

function onBoolConfig(key: string, event: Event) {
  patchConfig(key, (event.target as HTMLInputElement).checked)
}

function onCondMode(event: Event) {
  patchConfig('mode', selectValue(event).toLowerCase())
}

function onSubflowChange(event: Event) {
  const raw = selectValue(event)
  patchConfig('workflowId', raw ? Number(raw) : undefined)
}

function onFailStrategyChange(event: Event) {
  const node = selectedNode.value
  if (!node || !editable()) {
    return
  }
  pushHistory()
  const value = selectValue(event)
  node.failStrategy = value || undefined
  commit()
}

function onEdgeText(edge: WorkflowEdge, key: 'condition' | 'label', event: Event) {
  if (!editable()) {
    return
  }
  pushHistory()
  edge[key] = inputValue(event).trim()
  commit()
}

function saveNodeConfig() {
  if (!editable()) {
    return
  }
  toast(`节点「${selectedNode.value?.name || ''}」配置已保存`)
}

function openMapping(from: string, to: string) {
  const edge = edges.value.find((item) => item.from === from && item.to === to)
  if (!edge) {
    return
  }
  mapFrom.value = from
  mapTo.value = to
  mapRows.value =
    edge.mapping && Object.keys(edge.mapping).length
      ? Object.entries(edge.mapping).map(([source, target]) => ({ source, target }))
      : defaultMapping(
          nodes.value.find((node) => node.id === from)?.type || '_def',
          nodes.value.find((node) => node.id === to)?.type || '_def'
        )
  mapOpen.value = true
}

function closeMapping() {
  mapOpen.value = false
  mapRows.value = []
}

function addMapRow() {
  mapRows.value.push({
    source: mapSourceOptions.value[0],
    target: mapTargetOptions.value[0]
  })
}

function withValue(options: string[], value: string): string[] {
  return value && !options.includes(value) ? [...options, value] : options
}

function saveMapping() {
  if (!editable()) {
    return
  }
  const edge = edges.value.find((item) => item.from === mapFrom.value && item.to === mapTo.value)
  if (!edge) {
    return
  }
  pushHistory()
  const mapping: Record<string, string> = {}
  mapRows.value.forEach((row) => {
    if (row.source && row.target) {
      mapping[row.source] = row.target
    }
  })
  if (Object.keys(mapping).length) {
    edge.mapping = mapping
  } else {
    delete edge.mapping
  }
  commit()
  toast(`「${nodeName(mapFrom.value)} → ${nodeName(mapTo.value)}」参数映射已保存（${Object.keys(mapping).length} 条）`)
  closeMapping()
}

function removeEdgeInDialog() {
  if (!editable()) {
    return
  }
  pushHistory()
  edges.value = edges.value.filter(
    (item) => !(item.from === mapFrom.value && item.to === mapTo.value)
  )
  commit()
  toast(`已删除连线：${nodeName(mapFrom.value)} → ${nodeName(mapTo.value)}`)
  closeMapping()
}

function onKeydown(event: KeyboardEvent) {
  if (mapOpen.value) {
    return
  }
  const target = event.target as HTMLElement | null
  if (
    target &&
    (target.tagName === 'INPUT' ||
      target.tagName === 'TEXTAREA' ||
      target.tagName === 'SELECT' ||
      target.isContentEditable)
  ) {
    return
  }
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z') {
    event.preventDefault()
    if (event.shiftKey) {
      redo()
    } else {
      undo()
    }
    return
  }
  if (event.key === 'Delete' && selectedNode.value) {
    event.preventDefault()
    deleteSelected()
    return
  }
  if (event.key === 'Escape') {
    cancelLink()
    clearSelection()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  nextTick(() => {
    const wrap = wrapRef.value
    if (wrap && nodes.value.length) {
      const minY = Math.min(...nodes.value.map((node) => node.y || 0))
      wrap.scrollTop = Math.max(0, minY * zoom.value - 24)
    }
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  dragCleanup?.()
})

defineExpose({ fitView })
</script>

<style scoped>
.wf-stage {
  display: flex;
  height: calc(100vh - 300px);
  min-height: 480px;
  background: #f7f8fa;
  border-top: 1px solid #eef0f3;
  overflow-x: auto;
  overflow-y: hidden;
}

.wf-palette {
  width: 186px;
  flex: none;
  height: 100%;
  box-sizing: border-box;
  border-right: 1px solid #e7eaf0;
  padding: 12px;
  background: #fcfcfa;
  overflow-y: auto;
}

.wf-pal-q {
  width: 100%;
  height: 30px;
  border: 1px solid #e7eaf0;
  border-radius: 8px;
  padding: 0 9px;
  font-size: 12px;
  margin-bottom: 8px;
  background: #fff;
  color: #1f2937;
  outline: none;
  box-sizing: border-box;
}

.wf-pal-q:focus {
  border-color: #4c6ef5;
}

.wf-pal-sec {
  font-size: 11px;
  color: #9ca3af;
  margin: 10px 2px 4px;
  font-weight: 500;
}

.pal-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 6px;
  font-size: 12px;
  color: #374151;
  cursor: pointer;
  margin-bottom: 2px;
}

.pal-item:hover {
  background: #e7f3fb;
  color: #185fa5;
}

.pal-item .nm {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pi {
  width: 20px;
  height: 20px;
  border-radius: 5px;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  flex: none;
}

.wf-pal-empty {
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
  padding: 14px 0;
  line-height: 1.8;
}

.wf-main {
  flex: 1 1 360px;
  display: flex;
  flex-direction: column;
  min-width: 360px;
}

.wf-toolbar {
  display: flex;
  gap: 6px;
  align-items: center;
  background: #fff;
  border-bottom: 1px solid #eef2f7;
  padding: 7px 10px;
  flex: none;
  overflow: hidden;
}

.wf-toolbar .tb-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 9px;
  border-radius: 7px;
  font-size: 12px;
  color: #374151;
  cursor: pointer;
  user-select: none;
  border: 1px solid transparent;
  white-space: nowrap;
  flex: none;
}

.wf-toolbar .tb-btn:hover {
  background: #f2f5fa;
  color: #185fa5;
}

.wf-toolbar .tb-btn.primary {
  background: #e7f3fb;
  color: #185fa5;
  border-color: #b7d4ee;
}

.wf-toolbar .tb-btn.zi {
  padding: 0 8px;
  font-size: 14px;
  line-height: 1;
}

.wf-toolbar .tb-btn.disabled {
  color: #b4bcc8;
  cursor: not-allowed;
}

.wf-toolbar .tb-btn.disabled:hover {
  background: transparent;
  color: #b4bcc8;
}

.wf-toolbar .wf-zoomgrp {
  display: inline-flex;
  align-items: center;
  background: #f6f8fb;
  border-radius: 7px;
  padding: 0 1px;
}

.wf-toolbar .wf-zoomval {
  font-size: 11.5px;
  color: #4b5563;
  min-width: 42px;
  text-align: center;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
}

.wf-toolbar .wf-zoomval:hover {
  color: #185fa5;
}

.wf-toolbar-sep {
  width: 1px;
  height: 16px;
  background: #e7eaf0;
  margin: 0 2px;
  flex: none;
}

.wf-toolbar-hint,
.wf-link-tip {
  margin-left: auto;
  font-size: 11.5px;
  color: #9ca3af;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.wf-link-tip {
  color: #185fa5;
}

.wf-cvwrap {
  flex: 1;
  position: relative;
  min-width: 0;
  overflow: auto;
}

.wf-zoombox {
  position: relative;
}

.wf-canvas {
  position: absolute;
  left: 0;
  top: 0;
  width: 2400px;
  height: 1000px;
  transform-origin: 0 0;
  background-color: #f7f8fa;
  background-image: radial-gradient(#dbdfe6 1px, transparent 1px);
  background-size: 20px 20px;
}

.wf-canvas.connecting {
  cursor: crosshair;
}

.wf-svg {
  position: absolute;
  left: 0;
  top: 0;
  z-index: 1;
  overflow: visible;
}

.wf-edge {
  pointer-events: none;
  stroke: #9fb3d1;
  stroke-width: 1.6;
  fill: none;
}

.wf-edge-hit {
  stroke: transparent;
  stroke-width: 14;
  fill: none;
  cursor: pointer;
}

.wf-edge-hit:hover {
  stroke: rgba(46, 155, 212, 0.14);
}

.wf-edge-dot {
  fill: #2e9bd4;
  opacity: 0.9;
}

.wf-edge-label {
  font-size: 10px;
  fill: #6b7280;
  text-anchor: middle;
  pointer-events: none;
}

.wf-node {
  position: absolute;
  width: 204px;
  height: 104px;
  box-sizing: border-box;
  background: #fff;
  border: 1px solid #e4e8ef;
  border-radius: 10px;
  font-size: 12px;
  cursor: grab;
  box-shadow: 0 4px 14px rgba(16, 24, 40, 0.07);
  user-select: none;
  transition: box-shadow 0.15s, border-color 0.15s;
  z-index: 2;
}

.wf-node:hover {
  box-shadow: 0 8px 22px rgba(16, 24, 40, 0.13);
  border-color: #d2dae6;
}

.wf-node.sel {
  border-color: #2e9bd4;
  outline: 2px solid rgba(55, 138, 221, 0.22);
  outline-offset: 1px;
}

.wf-node.link-source {
  border-color: #b7791f;
  outline: 2px solid rgba(183, 121, 31, 0.25);
  outline-offset: 1px;
}

.wf-node.trace-success {
  border-color: #0f6e56;
}

.wf-node.trace-failed {
  border-color: #a32d2d;
}

.wf-node.trace-skipped {
  border-color: #9ca3af;
}

.wf-node .nhead {
  display: flex;
  align-items: center;
  gap: 7px;
  height: 36px;
  padding: 0 9px;
  border-radius: 9px 9px 0 0;
  border-bottom: 1px solid #edf0f5;
  background: #fcfdff;
  overflow: hidden;
  box-sizing: border-box;
}

.wf-node .nhead b {
  flex: 1;
  min-width: 0;
  font-weight: 650;
  font-size: 12.5px;
  color: #1f2937;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.wf-node .nty {
  flex: none;
  font-size: 9.5px;
  color: #8a94a6;
  background: #f1f4f9;
  border-radius: 4px;
  padding: 1px 5px;
  line-height: 1.5;
  font-style: normal;
}

.wf-node .nbody {
  padding: 8px 10px;
  overflow: hidden;
}

.wf-node .nsub {
  font-size: 11px;
  color: #5b6472;
  line-height: 1.55;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  height: 34px;
}

.wf-node .nio {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 5px;
  padding-top: 6px;
  border-top: 1px dashed #eff2f7;
  font-size: 9.5px;
  color: #9ca3af;
}

.wf-node .nio em {
  font-style: normal;
  color: #4b5563;
  font-weight: 600;
}

.wf-node .nio .sep {
  color: #d3d9e2;
}

.wf-node .nio .stt {
  margin-left: auto;
}

.wf-node .nio .stt-success {
  color: #0f6e56;
}

.wf-node .nio .stt-failed {
  color: #a32d2d;
}

.wf-node .nio .stt-skipped {
  color: #6b7280;
}

.wf-node .bp-dot {
  position: absolute;
  right: -5px;
  top: -5px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #a32d2d;
  border: 2px solid #fff;
  z-index: 3;
}

.wf-node .bp-paused {
  position: absolute;
  right: 7px;
  bottom: 5px;
  color: #b7791f;
  font-size: 11px;
}

.wf-node.paused-node {
  border-color: #b7791f;
  outline: 2px dashed rgba(183, 121, 31, 0.45);
  outline-offset: 2px;
}

.wf-bp-btn {
  width: 100%;
}

.wf-bp-btn.active {
  color: #a32d2d;
  border-color: #f0c6c6;
  background: #fdf2f2;
}

.wf-empty {
  position: absolute;
  left: 50%;
  top: 45%;
  transform: translate(-50%, -50%);
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
  line-height: 2;
  pointer-events: none;
  z-index: 2;
}

.wf-empty .ic {
  font-size: 34px;
  opacity: 0.35;
}

.wf-empty b {
  display: block;
  color: #6b7280;
  font-weight: 500;
  font-size: 13.5px;
}

.wf-insp {
  width: 252px;
  flex: none;
  height: 100%;
  box-sizing: border-box;
  background: #fff;
  border-left: 1px solid #e7eaf0;
  padding: 14px;
  overflow-y: auto;
}

.insp-hd {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #1f2937;
  margin-bottom: 4px;
}

.insp-hd b {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
}

.insp-x {
  margin-left: auto;
  color: #9ca3af;
  cursor: pointer;
  font-style: normal;
  font-size: 12px;
}

.insp-x:hover {
  color: #185fa5;
}

.insp-sec {
  font-size: 11.5px;
  color: #6b7280;
  font-weight: 600;
  margin: 12px 0 8px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.insp-sec::before {
  content: '';
  width: 3px;
  height: 11px;
  border-radius: 2px;
  background: #4c6ef5;
}

.insp-empty {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.9;
}

.insp-stat {
  font-size: 12.5px;
  color: #374151;
  line-height: 2;
}

.insp-hint {
  font-size: 11.5px;
  color: #6b7280;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 6px;
}

.field {
  margin-bottom: 9px;
}

.field label {
  display: block;
  font-size: 11.5px;
  color: #6b7280;
  margin-bottom: 4px;
}

.field input,
.field select,
.field textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 5px 8px;
  font-size: 12px;
  color: #1f2937;
  background: #fff;
  font-family: inherit;
  outline: none;
}

.field input:focus,
.field select:focus,
.field textarea:focus {
  border-color: #4c6ef5;
}

.field input:disabled,
.field select:disabled,
.field textarea:disabled {
  background: #f4f5f7;
  color: #8a94a6;
}

.field .chk {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #374151;
  margin-bottom: 4px;
  cursor: pointer;
}

.field .chk input {
  width: auto;
  flex: none;
}

.field .chk span {
  margin: 0;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 10px;
}

.cond-row {
  display: grid;
  grid-template-columns: 1fr;
  gap: 4px;
  margin-bottom: 6px;
}

.cond-row input {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 5px 8px;
  font-size: 11.5px;
  color: #1f2937;
  font-family: inherit;
  outline: none;
}

.cond-row input:focus {
  border-color: #4c6ef5;
}

.map-link {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #374151;
  padding: 5px 8px;
  background: #f8fafc;
  border-radius: 6px;
  margin-bottom: 4px;
}

.map-link a {
  color: #185fa5;
  cursor: pointer;
}

.insp-save {
  width: 100%;
  margin-top: 14px;
}

.wf-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.32);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 3000;
}

.wf-modal {
  width: min(680px, 92vw);
  max-height: 82vh;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 18px 50px rgba(16, 24, 40, 0.25);
  display: flex;
  flex-direction: column;
}

.wf-modal-hd {
  display: flex;
  align-items: center;
  padding: 14px 18px;
  border-bottom: 1px solid #eef0f3;
  font-size: 13.5px;
  font-weight: 600;
  color: #1f2937;
}

.wf-modal-hd .insp-x {
  margin-left: auto;
}

.wf-modal-bd {
  padding: 14px 18px;
  overflow-y: auto;
}

.wf-modal-tip {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px solid #eef0f3;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 12px;
}

.wf-map-tb {
  width: 100%;
  border-collapse: collapse;
}

.wf-map-tb th {
  font-size: 11.5px;
  color: #64748b;
  font-weight: 500;
  text-align: left;
  padding: 6px 8px;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}

.wf-map-tb td {
  padding: 6px 8px;
  border-bottom: 1px solid #f1f4f9;
}

.wf-map-tb select {
  width: 100%;
  height: 30px;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12px;
  color: #1f2937;
  background: #fff;
}

.wf-map-tb .arrow {
  width: 40px;
  text-align: center;
  color: #9ca3af;
}

.wf-map-tb .op {
  width: 56px;
  text-align: center;
}

.wf-map-tb .op a,
.wf-modal-actions .danger-link {
  color: #a32d2d;
  cursor: pointer;
  font-size: 12px;
}

.wf-map-tb .empty {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

.wf-modal-actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 10px;
}

.wf-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 18px;
  border-top: 1px solid #eef0f3;
}
</style>
