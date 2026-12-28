<template>
  <div class="studio">
    <div class="studio-main">
    <div
      ref="wrapRef"
      class="studio-viewport"
      @wheel="onWheel"
      @scroll="onViewportScroll"
      @dragover.prevent
      @drop="onDrop"
    >
      <div class="studio-world" :style="worldStyle" @mousedown="onWorldMouseDown" @click="onWorldClick">
        <svg class="wf-svg" :width="CANVAS_WIDTH" :height="CANVAS_HEIGHT">
          <defs>
            <marker id="wf-arrow" markerWidth="9" markerHeight="9" refX="7.5" refY="3" orient="auto">
              <path d="M0,0 L0,6 L8,3 z" fill="#A8B6C8" />
            </marker>
          </defs>
          <g v-for="edge in edgeViews" :key="`path-${edge.key}`">
            <path class="wf-edge" :d="edge.path" marker-end="url(#wf-arrow)" />
            <path
              class="wf-edge-hit"
              :d="edge.path"
              @click.stop="openMapping(edge.from, edge.to)"
              @mouseenter="activeEdgeKey = edge.key"
              @mouseleave="activeEdgeKey = ''"
            />
          </g>
          <path v-if="draft.active" class="wf-edge draft-edge" :d="draftPath" />
        </svg>

        <div class="edge-layer">
          <template v-for="edge in edgeViews" :key="`ui-${edge.key}`">
            <div
              v-if="edge.text"
              class="edge-label"
              :style="{ left: `${edge.midX}px`, top: `${edge.midY - 20}px` }"
              :title="edge.text"
            >
              {{ edge.text }}
            </div>
            <button
              v-if="!readonly"
              type="button"
              class="edge-add"
              :class="{ show: activeEdgeKey === edge.key }"
              :style="{ left: `${edge.midX - 10}px`, top: `${edge.midY + 12}px` }"
              title="在连线中间插入节点"
              @click.stop="openInsertPicker($event, edge.from, edge.to)"
              @mouseenter="activeEdgeKey = edge.key"
              @mouseleave="activeEdgeKey = ''"
              @mousedown.stop
            >
              +
            </button>
          </template>
        </div>

        <div
          v-for="node in nodes"
          :key="node.id"
          :data-node-id="node.id"
          :data-node-type="node.type"
          class="wf-node node-card"
          :class="nodeClass(node)"
          :style="{ left: `${node.x || 0}px`, top: `${node.y || 0}px` }"
          @mousedown="startDrag($event, node)"
          @click.stop="onNodeClick(node)"
        >
          <div class="nc-top">
            <span class="nc-icon" :style="{ background: metaOf(node.type).color }">
              {{ metaOf(node.type).icon }}
            </span>
            <span class="nc-name" :title="node.name">{{ node.name }}</span>
            <span
              v-if="isBreakpoint(node.id)"
              class="bp-dot"
              title="断点：调试运行将在此节点前暂停"
            ></span>
            <span v-if="node.id === pausedNodeId" class="bp-paused" title="调试暂停于此">⏸</span>
          </div>
          <div class="nc-body">
            <div
              v-for="(line, lineIndex) in nodeMetaLines(node)"
              :key="`${node.id}-${lineIndex}`"
              class="nc-line"
              :class="{ 'is-muted': line.muted }"
              :title="line.text"
            >
              <span v-if="line.tag" class="nc-tag">{{ line.tag }}</span>
              <span class="nc-line-text">{{ line.text }}</span>
            </div>
          </div>
          <div class="nc-foot">
            <span class="nc-type">{{ metaOf(node.type).label }}</span>
            <span v-if="retryText(node)" class="nc-retry">{{ retryText(node) }}</span>
            <span
              v-if="traceOf(node.id)"
              class="nc-status"
              :class="`stt-${traceOf(node.id)?.status?.toLowerCase()}`"
            >
              {{ traceText(node.id) }}
            </span>
            <span v-else class="nc-status is-idle">{{ readonly ? '只读' : '待配置' }}</span>
          </div>

          <span class="nc-handle target" title="入站连接点"></span>
          <button
            v-if="!readonly"
            type="button"
            class="nc-handle source"
            title="点击添加下游节点，或拖拽到目标节点"
            @mousedown.stop="onHandleMouseDown($event, node)"
            @click.stop="onHandleClick($event, node)"
          >
            +
          </button>
        </div>
      </div>
    </div>

    <div class="studio-overlay">
      <div class="studio-rail">
        <button
          v-if="!readonly"
          type="button"
          class="rail-btn primary rail-add"
          title="添加节点"
          @click="openAddPicker"
        >
          ＋
        </button>
        <button
          v-if="!readonly"
          type="button"
          class="rail-btn"
          title="按执行层级自动排版"
          @click="runAutoLayout"
        >
          ⌗
        </button>
        <button type="button" class="rail-btn" title="缩放至显示全部节点" @click="fitView()">
          ⤢
        </button>
        <button
          v-if="!readonly"
          type="button"
          class="rail-btn danger"
          title="删除选中节点（Delete）"
          @click="deleteSelected"
        >
          🗑
        </button>
      </div>

      <div v-if="!readonly" class="studio-history">
        <button
          type="button"
          class="rail-btn tb-btn rail-undo"
          :class="{ disabled: !canUndo }"
          title="撤销（Ctrl+Z）"
          @click="undo"
        >
          ↶
        </button>
        <button
          type="button"
          class="rail-btn tb-btn rail-redo"
          :class="{ disabled: !canRedo }"
          title="重做（Ctrl+Shift+Z）"
          @click="redo"
        >
          ↷
        </button>
      </div>

      <div v-if="!nodes.length" class="studio-empty">
        <div class="empty-card">
          <div class="empty-icon">◫</div>
          <b>开始编排审核流程</b>
          <span>添加节点并连接执行顺序，也可以从连线的“+”插入节点</span>
          <button v-if="!readonly" type="button" class="btn primary small" @click="openAddPicker">
            ＋ 添加第一个节点
          </button>
        </div>
      </div>

      <div v-if="minimap" class="studio-minimap" @click="onMinimapClick">
        <svg :width="minimap.width" :height="minimap.height">
          <rect
            v-for="rect in minimap.rects"
            :key="rect.id"
            :x="rect.x"
            :y="rect.y"
            :width="rect.w"
            :height="rect.h"
            :rx="2"
            :fill="rect.color"
            fill-opacity="0.72"
          />
          <rect
            class="mm-view"
            :x="minimap.view.x"
            :y="minimap.view.y"
            :width="minimap.view.w"
            :height="minimap.view.h"
            rx="3"
          />
        </svg>
      </div>

      <div class="studio-zoom">
        <button type="button" class="zoom-btn tb-btn" title="缩小" @click="zoomStep(-0.1)">−</button>
        <button type="button" class="zoom-val" title="恢复 100% 并适应视图" @click="zoomReset">
          {{ Math.round(zoom * 100) }}%
        </button>
        <button type="button" class="zoom-btn tb-btn" title="放大" @click="zoomStep(0.1)">＋</button>
      </div>

      <div class="studio-hint">{{ canvasHint }}</div>
    </div>
    </div>

    <div
      v-if="picker.open"
      class="node-picker"
      :style="{ left: `${picker.x}px`, top: `${picker.y}px` }"
      @click.stop
      @mousedown.stop
    >
      <div class="np-tabs">
        <span class="np-tab active">
          节点
          <em>{{ catalog.length }}</em>
        </span>
        <span v-if="picker.mode !== 'add'" class="np-context" :title="pickerTitle">{{ pickerTitle }}</span>
        <button type="button" class="np-close" title="关闭（Esc）" @click="closePicker">✕</button>
      </div>
      <div class="np-search">
        <span class="np-search-ic">⌕</span>
        <input
          ref="pickerInputRef"
          v-model="pickerQuery"
          type="text"
          placeholder="搜索节点、能力或类型编码"
          @keydown.esc.stop="closePicker"
        />
      </div>
      <div class="np-cats">
        <button
          v-for="category in categoryTabs"
          :key="category"
          type="button"
          class="np-cat"
          :class="{ active: activeCategory === category }"
          @click="activeCategory = category"
        >
          {{ category }}
        </button>
      </div>
      <div class="np-body" @mouseleave="hoveredCode = ''">
        <div v-for="group in visiblePickerGroups" :key="group.name" class="np-group">
          <div class="np-group-name">{{ group.name }}</div>
          <button
            v-for="meta in group.items"
            :key="meta.code"
            type="button"
            class="pal-item"
            :class="{ hover: hoveredCode === meta.code }"
            draggable="true"
            :title="`${meta.label}（${meta.code}）：${meta.desc}`"
            @click="chooseNode(meta.code)"
            @mouseenter="hoveredCode = meta.code"
            @focus="hoveredCode = meta.code"
            @blur="hoveredCode = ''"
            @dragstart="onPaletteDrag($event, meta.code)"
          >
            <span class="pi" :style="{ background: meta.color }">{{ meta.icon }}</span>
            <span class="pal-label">{{ meta.label }}</span>
            <code class="pal-code">{{ meta.code }}</code>
            <span class="pal-add">＋</span>
          </button>
        </div>
        <div v-if="!catalog.length" class="np-empty">节点类型字典未加载</div>
        <div v-else-if="!visiblePickerGroups.length" class="np-empty">未找到匹配节点</div>
      </div>
      <div class="np-foot" :title="hoveredMeta?.desc || ''">
        <template v-if="hoveredMeta">
          <b>{{ hoveredMeta.label }}</b>
          <span>{{ hoveredMeta.desc }}</span>
        </template>
        <span v-else>点击节点添加，也可拖拽到画布</span>
      </div>
    </div>

    <aside v-if="selectedNode" class="studio-drawer wf-insp" @mousedown.stop>
      <header class="dw-header">
        <div class="dw-title-row">
          <span class="dr-icon" :style="{ background: metaOf(selectedNode.type).color }">
            {{ metaOf(selectedNode.type).icon }}
          </span>
          <div class="dw-heading">
            <input
              class="dr-title-input"
              :value="selectedNode.name"
              :disabled="readonly"
              aria-label="节点名称"
              @change="updateNodeName"
            />
            <div class="dw-sub">
              <span class="dw-type-chip">{{ metaOf(selectedNode.type).label }}</span>
              <code :title="selectedNode.id">{{ selectedNode.id }}</code>
            </div>
          </div>
          <button type="button" class="dw-close" title="关闭配置面板" @click="clearSelection">✕</button>
        </div>
        <div class="dw-tabs" role="tablist">
          <button
            type="button"
            class="dw-tab"
            :class="{ active: drawerTab === 'config' }"
            @click="drawerTab = 'config'"
          >
            配置
          </button>
          <button
            type="button"
            class="dw-tab"
            :class="{ active: drawerTab === 'run' }"
            @click="drawerTab = 'run'"
          >
            上次运行
            <i
              v-if="drawerTrace"
              class="dw-tab-dot"
              :class="`stt-${drawerTrace.status.toLowerCase()}`"
            ></i>
          </button>
        </div>
      </header>

      <div v-show="drawerTab === 'config'" class="dr-body dw-config-body">
        <section class="d-card">
          <div class="d-card-hd">
            <b>节点名称与说明</b>
            <span>名称会展示在画布和运行轨迹中</span>
          </div>
          <div class="field">
            <label>节点说明</label>
            <textarea
              rows="2"
              :value="selectedNode.config?.desc || ''"
              placeholder="补充该节点的处理目的、数据来源或业务口径"
              :disabled="readonly"
              @change="onTextConfig('desc', $event)"
            ></textarea>
          </div>
        </section>

        <section class="d-card d-capability-card">
          <div class="d-card-hd">
            <b>{{ capabilityOf(selectedNode.type).title }}</b>
            <span>{{ capabilityOf(selectedNode.type).desc }}</span>
          </div>

        <template v-if="selectedNode.type === 'cond'">
          <div class="field">
            <label>路由模式</label>
            <select :value="condModeCode" :disabled="readonly" @change="onCondMode">
              <option v-for="item in condModeOptions" :key="item.code" :value="item.code">
                {{ item.name }}
              </option>
            </select>
          </div>
          <div class="d-sub-title">条件出线</div>
          <p class="d-help">表达式为空表示默认分支；满足条件后流程进入对应下游节点。</p>
          <div v-if="!outgoingEdges(selectedNode.id).length" class="d-empty-line">
            从节点右侧“+”添加下游节点，或拖拽连接点到已有节点
          </div>
          <div v-for="edge in outgoingEdges(selectedNode.id)" :key="edgeKey(edge)" class="branch-card">
            <div class="branch-target">
              <span class="branch-arrow">→</span>
              <span :title="nodeName(edge.to)">{{ nodeName(edge.to) }}</span>
            </div>
            <input
              :value="edge.condition || ''"
              placeholder="条件表达式，如 indicatorComplete == true"
              :disabled="readonly"
              @change="onEdgeText(edge, 'condition', $event)"
            />
            <input
              :value="edge.label || ''"
              placeholder="分支说明（选填）"
              :disabled="readonly"
              @change="onEdgeText(edge, 'label', $event)"
            />
            <a class="branch-mapping" @click="openMapping(edge.from, edge.to)">
              字段映射 · {{ mappingCount(edge) }} 条
            </a>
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
            <label>系统提示词</label>
            <textarea
              rows="3"
              :value="selectedNode.config?.systemPrompt || ''"
              placeholder="留空使用平台默认财政审核专家提示词"
              :disabled="readonly"
              @change="onTextConfig('systemPrompt', $event)"
            ></textarea>
          </div>
          <div class="field">
            <label>调用模型（记录用，实际按场景路由）</label>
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
              <span>结构化结论数据（回传中间库）</span>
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

        <template v-else-if="selectedNode.type === 'http'">
          <div class="form-grid http-method-url">
            <div class="field method-field">
              <label>方法</label>
              <select
                :value="selectedNode.config?.method || 'GET'"
                :disabled="readonly"
                @change="onTextConfig('method', $event)"
              >
                <option v-for="method in httpMethods" :key="method" :value="method">{{ method }}</option>
              </select>
            </div>
            <div class="field">
              <label>URL</label>
              <input
                :value="selectedNode.config?.url || ''"
                placeholder="https://api.example.com/v1/items，支持 {{key}}"
                :disabled="readonly"
                @change="onTextConfig('url', $event)"
              />
            </div>
          </div>
          <div class="field">
            <label>请求头（JSON 对象）</label>
            <textarea
              rows="3"
              :value="selectedNode.config?.headers || ''"
              placeholder='{"Authorization":"Bearer {{token}}","Content-Type":"application/json"}'
              :disabled="readonly"
              @change="onTextConfig('headers', $event)"
            ></textarea>
          </div>
          <div class="form-grid">
            <div class="field">
              <label>Body 类型</label>
              <select
                :value="selectedNode.config?.bodyType || 'none'"
                :disabled="readonly"
                @change="onTextConfig('bodyType', $event)"
              >
                <option value="none">无请求体</option>
                <option value="json">JSON</option>
                <option value="text">文本</option>
              </select>
            </div>
            <div class="field">
              <label>超时（秒，1-120）</label>
              <input
                type="number"
                min="1"
                max="120"
                :value="selectedNode.config?.timeoutSeconds ?? ''"
                placeholder="30"
                :disabled="readonly"
                @change="onNumberConfig('timeoutSeconds', $event)"
              />
            </div>
          </div>
          <div v-if="(selectedNode.config?.bodyType || 'none') !== 'none'" class="field">
            <label>请求体</label>
            <textarea
              rows="5"
              :value="selectedNode.config?.body || ''"
              :placeholder="bodyPlaceholder"
              :disabled="readonly"
              @change="onTextConfig('body', $event)"
            ></textarea>
          </div>
          <div class="insp-hint">目标主机需加入系统参数「workflow.http.allowed-hosts」白名单；响应输出 httpStatus / httpBody / httpJson。</div>
        </template>

        <template v-else-if="selectedNode.type === 'template'">
          <div class="field">
            <label>模板内容</label>
            <textarea
              rows="8"
              :value="selectedNode.config?.template || ''"
              placeholder="如：项目 {{projectName}}（{{projectCode}}）当前结论：{{content}}"
              :disabled="readonly"
              @change="onTextConfig('template', $event)"
            ></textarea>
          </div>
          <div class="insp-hint">仅做变量替换，不执行表达式；结果写入 text 与 content。</div>
        </template>

        <template v-else-if="selectedNode.type === 'aggregator'">
          <div class="field">
            <label>候选来源变量</label>
            <input
              :value="selectedNode.config?.sources || ''"
              placeholder="多个键用逗号分隔，如 ruleConclusion,aiConclusion"
              :disabled="readonly"
              @change="onTextConfig('sources', $event)"
            />
          </div>
          <div class="field">
            <label>输出变量名</label>
            <input
              :value="selectedNode.config?.targetKey || 'aggregatedValue'"
              placeholder="aggregatedValue"
              :disabled="readonly"
              @change="onTextConfig('targetKey', $event)"
            />
          </div>
          <div class="field">
            <label>全部为空时的默认值（选填）</label>
            <input
              :value="selectedNode.config?.defaultValue || ''"
              :disabled="readonly"
              @change="onTextConfig('defaultValue', $event)"
            />
          </div>
          <div class="insp-hint">按来源顺序选择第一个非空值，并输出 aggregated 来源值映射。</div>
        </template>

        <template v-else-if="selectedNode.type === 'assigner'">
          <div class="binding-list">
            <div v-for="(binding, index) in assignerBindings" :key="'binding-' + index" class="binding-row">
              <input
                class="binding-target"
                :value="binding.target || ''"
                placeholder="目标变量"
                :disabled="readonly"
                @change="onBindingChange(index, 'target', $event)"
              />
              <span class="binding-arrow">←</span>
              <input
                class="binding-source"
                :value="binding.source || ''"
                placeholder="来源键"
                :disabled="readonly"
                @change="onBindingChange(index, 'source', $event)"
              />
              <input
                class="binding-default"
                :value="binding.defaultValue || ''"
                placeholder="默认值"
                :disabled="readonly"
                @change="onBindingChange(index, 'defaultValue', $event)"
              />
              <button
                type="button"
                class="binding-remove"
                title="删除赋值项"
                :disabled="readonly"
                @click="removeBinding(index)"
              >×</button>
            </div>
          </div>
          <button
            type="button"
            class="btn ghost small binding-add"
            :disabled="readonly"
            @click="addBinding"
          >＋ 添加赋值项</button>
          <div class="insp-hint">来源为空时使用默认值；nodeId、depth、branches 为引擎保留键，不能覆盖。</div>
        </template>

        <template v-else-if="selectedNode.type === 'listop'">
          <div class="form-grid">
            <div class="field">
              <label>数组来源字段</label>
              <input
                :value="selectedNode.config?.sourceKey || 'items'"
                placeholder="items"
                :disabled="readonly"
                @change="onTextConfig('sourceKey', $event)"
              />
            </div>
            <div class="field">
              <label>操作</label>
              <select
                :value="selectedNode.config?.operation || 'count'"
                :disabled="readonly"
                @change="onTextConfig('operation', $event)"
              >
                <option value="count">计数</option>
                <option value="first">取首项</option>
                <option value="last">取末项</option>
                <option value="join">拼接文本</option>
                <option value="slice">截取前 N 项</option>
              </select>
            </div>
          </div>
          <div v-if="(selectedNode.config?.operation || 'count') === 'join'" class="field">
            <label>分隔符</label>
            <input
              :value="selectedNode.config?.separator || ','"
              placeholder=","
              :disabled="readonly"
              @change="onTextConfig('separator', $event)"
            />
          </div>
          <div v-if="(selectedNode.config?.operation || 'count') === 'slice'" class="field">
            <label>截取数量</label>
            <input
              type="number"
              min="1"
              max="1000"
              :value="selectedNode.config?.limit ?? 10"
              :disabled="readonly"
              @change="onNumberConfig('limit', $event)"
            />
          </div>
          <div class="insp-hint">结果写入 listResult，数组长度写入 listCount。</div>
        </template>

          <div v-if="!hasCapabilityFields(selectedNode.type)" class="d-empty-line">
            该节点按平台内置能力执行，无需额外参数；可在下方配置输入输出与容错策略。
          </div>
        </section>

        <section class="d-card">
          <div class="d-card-hd">
            <b>变量与连线映射</b>
            <span>节点输入、输出契约及上游字段传递</span>
          </div>

          <div class="var-block">
            <span class="var-label">输入变量</span>
            <div v-if="inputFieldsOf(selectedNode.type).length" class="var-chips">
              <span v-for="field in inputFieldsOf(selectedNode.type)" :key="`in-${field}`" class="var-chip in">
                <i>{ }</i>{{ field }}
              </span>
            </div>
            <span v-else class="var-empty">无固定入参，默认接收上游透传数据</span>
          </div>

          <div
            v-for="edge in incomingEdges(selectedNode.id)"
            :key="edgeKey(edge)"
            class="map-link"
          >
            <span class="map-from">← {{ nodeName(edge.from) }}</span>
            <span class="map-count">{{ mappingCount(edge) ? `${mappingCount(edge)} 条映射` : '全量透传' }}</span>
            <a @click="openMapping(edge.from, edge.to)">配置</a>
          </div>
          <div v-if="!incomingEdges(selectedNode.id).length" class="d-empty-line">
            暂无入站连线；连接上游节点后可配置字段映射。
          </div>

          <div class="var-block output-block">
            <span class="var-label">输出变量</span>
            <div v-if="outputFieldsOf(selectedNode.type).length" class="var-chips">
              <span v-for="field in outputFieldsOf(selectedNode.type)" :key="`out-${field}`" class="var-chip out">
                <i>{ }</i>{{ field }}
              </span>
            </div>
            <span v-else class="var-empty">无固定输出字段，执行结果写入节点输出上下文</span>
          </div>
        </section>

        <section class="d-card">
          <div class="d-card-hd">
            <b>容错与调试</b>
            <span>超时、重试、失败处理和断点</span>
          </div>

          <button
            type="button"
            class="bp-row wf-bp-btn"
            :class="{ active: isBreakpoint(selectedNode.id) }"
            @click="toggleBreakpoint(selectedNode.id)"
          >
            <span class="bp-row-left">
              <i class="bp-flag">●</i>
              <span>
                <b>节点断点</b>
                <small>{{ isBreakpoint(selectedNode.id) ? '已启用，点击取消断点' : '调试运行前暂停，可检查上游输入' }}</small>
              </span>
            </span>
            <span class="switch-ui" :class="{ on: isBreakpoint(selectedNode.id) }">
              <i></i>
            </span>
          </button>

          <div class="form-grid">
            <div class="field">
              <label>超时时间（秒）</label>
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
          <div class="field last-field">
            <label>节点失败策略</label>
            <select
              :value="selectedNode.failStrategy || ''"
              :disabled="readonly"
              @change="onFailStrategyChange"
            >
              <option value="">沿用流程策略</option>
              <option v-for="item in failStrategyOptions" :key="item.code" :value="item.code">
                {{ item.name }}
              </option>
            </select>
          </div>
        </section>
      </div>

      <div v-show="drawerTab === 'run'" class="dr-body dw-run-body">
        <template v-if="drawerTrace">
          <section class="d-card run-summary-card">
            <div class="run-status-row">
              <span class="run-status-tag" :class="`stt-${drawerTrace.status.toLowerCase()}`">
                {{ traceText(selectedNode.id) || drawerTrace.status }}
              </span>
              <span>尝试 {{ drawerTrace.attempts || 1 }} 次</span>
              <span>{{ formatDuration(drawerTrace.durationMs) }}</span>
            </div>
            <div class="run-time">开始时间：{{ formatTraceTime(drawerTrace.startEpochMs) }}</div>
            <div v-if="drawerTrace.error" class="run-error">{{ drawerTrace.error }}</div>
          </section>

          <section class="d-card">
            <div class="d-card-hd"><b>输入</b><span>节点执行时收到的上下文</span></div>
            <pre class="run-json">{{ prettyJson(drawerTrace.input) }}</pre>
          </section>

          <section class="d-card">
            <div class="d-card-hd"><b>输出</b><span>节点返回或写入上下文的数据</span></div>
            <pre class="run-json">{{ prettyJson(drawerTrace.output) }}</pre>
          </section>

          <section v-if="drawerTrace.logs?.length" class="d-card">
            <div class="d-card-hd"><b>执行日志</b><span>{{ drawerTrace.logs.length }} 条</span></div>
            <div class="run-logs">
              <div v-for="(log, index) in drawerTrace.logs" :key="index" class="run-log">
                <span class="run-log-time">{{ formatTraceTime(log.epochMs, true) }}</span>
                <span class="run-log-level">{{ log.level }}</span>
                <span class="run-log-msg">{{ log.message }}</span>
              </div>
            </div>
          </section>
        </template>

        <div v-else class="run-empty">
          <div class="run-empty-icon">◷</div>
          <b>暂无该节点的运行记录</b>
          <span>点击画布右上角“试运行”或“调试”执行流程后，可在这里查看输入、输出和日志。</span>
        </div>
      </div>

      <div class="dr-foot">
        <span class="save-hint">{{ readonly ? '启用流程为只读状态' : '修改已同步到画布，保存草稿后落库' }}</span>
        <button
          v-if="!readonly"
          type="button"
          class="btn ghost small dr-delete"
          @click="deleteSelected"
        >
          删除
        </button>
        <button type="button" class="btn primary small insp-save" :disabled="readonly" @click="saveNodeConfig">
          保存节点配置
        </button>
      </div>
    </aside>

    <div v-if="mapOpen" class="wf-mask" @click.self="closeMapping">
      <div class="wf-modal">
        <div class="wf-modal-hd">
          <span>连线配置 — {{ nodeName(mapFrom) }} → {{ nodeName(mapTo) }}</span>
          <i class="insp-x" @click="closeMapping">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div class="wf-modal-tip">
            连线决定执行顺序；条件分支可在这里维护表达式与分支说明。字段映射用于把上游输出传递到下游入参，未配置时原样透传上游全部输出。
          </div>

          <div class="wf-edge-config">
            <div class="field">
              <label>分支条件表达式（留空表示默认分支）</label>
              <input v-model="mapCondition" :disabled="readonly" placeholder="如：indicatorComplete == true" />
            </div>
            <div class="field">
              <label>分支说明</label>
              <input v-model="mapLabel" :disabled="readonly" placeholder="如：指标齐备，进入规则判定" />
            </div>
          </div>

          <div class="insp-sec map-sec">字段映射</div>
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
            <button type="button" class="btn ghost small" :disabled="readonly" @click="addMapRow">
              ＋ 新增映射
            </button>
            <a class="danger-link" @click="removeEdgeInDialog">删除该连线</a>
          </div>
        </div>
        <div class="wf-modal-ft">
          <button type="button" class="btn ghost small" @click="closeMapping">关闭</button>
          <button type="button" class="btn primary small" :disabled="readonly" @click="saveMapping">
            保存连线配置
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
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

type PickerMode = 'add' | 'source' | 'insert'

const nodes = ref<WorkflowNode[]>([])
const edges = ref<WorkflowEdge[]>([])
const selectedId = ref('')
const zoom = ref(1)
const wrapRef = ref<HTMLElement | null>(null)
const pickerInputRef = ref<HTMLInputElement | null>(null)
const undoStack = ref<string[]>([])
const redoStack = ref<string[]>([])

const pickerQuery = ref('')
const activeCategory = ref('全部')
const hoveredCode = ref('')
const picker = reactive({
  open: false,
  mode: 'add' as PickerMode,
  x: 120,
  y: 120,
  sourceId: '',
  fromId: '',
  toId: ''
})

const draft = reactive({
  active: false,
  from: '',
  x1: 0,
  y1: 0,
  x2: 0,
  y2: 0,
  moved: false
})

const viewport = reactive({ scrollLeft: 0, scrollTop: 0, width: 0, height: 0 })

const activeEdgeKey = ref('')
const mapOpen = ref(false)
const mapFrom = ref('')
const mapTo = ref('')
const mapCondition = ref('')
const mapLabel = ref('')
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
  ensureReadableSpacing()
}

/**
 * 旧流程坐标按较窄节点卡保存，换成紧凑卡片后列间距可能过小，导致连接点和连线点击区重叠。
 * 这里只纠正当前画布坐标，不主动标记脏数据；用户下次新增/拖拽/改配置时随 DSL 一起保存。
 */
function ensureReadableSpacing() {
  const minGap = 52
  const minY = nodes.value.length ? Math.min(...nodes.value.map((node) => node.y || 0)) : 0
  if (minY < 92) {
    const offsetY = 92 - minY
    nodes.value.forEach((node) => {
      node.y = clampPosition(node.x || 0, (node.y || 0) + offsetY).y
    })
  }
  for (let pass = 0; pass < Math.max(1, nodes.value.length); pass += 1) {
    const nodeMap = new Map(nodes.value.map((node) => [node.id, node]))
    let changed = false
    for (const edge of edges.value) {
      const from = nodeMap.get(edge.from)
      const to = nodeMap.get(edge.to)
      if (!from || !to) continue
      const requiredX = (from.x || 0) + NODE_WIDTH + minGap
      const targetX = to.x || 0
      if (targetX >= requiredX) continue
      const delta = requiredX - targetX
      nodes.value.forEach((node) => {
        if ((node.x || 0) >= targetX - 2) {
          node.x = clampPosition((node.x || 0) + delta, node.y || 0).x
        }
      })
      changed = true
    }
    if (!changed) break
  }
}

const catalog = computed(() => nodeTypeCatalog(dictItems(props.dicts, 'workflow_node_type')))
const catalogMap = computed(() => new Map(catalog.value.map((item) => [item.code, item])))

const pickerGroups = computed(() => {
  const keyword = pickerQuery.value.trim().toLowerCase()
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

const categoryTabs = computed(() => [
  '全部',
  ...NODE_GROUPS.filter((group) => group.items.some((code) => catalogMap.value.has(code))).map(
    (group) => group.name
  )
])

const visiblePickerGroups = computed(() => {
  if (activeCategory.value === '全部' || pickerQuery.value.trim()) {
    return pickerGroups.value
  }
  return pickerGroups.value.filter((group) => group.name === activeCategory.value)
})

const hoveredMeta = computed(() =>
  hoveredCode.value ? catalogMap.value.get(hoveredCode.value) : undefined
)

watch(pickerQuery, (value) => {
  if (value.trim()) {
    activeCategory.value = '全部'
  }
})

watch(
  () => picker.open,
  (open) => {
    if (open) {
      activeCategory.value = '全部'
      hoveredCode.value = ''
    }
  }
)

const pickerTitle = computed(() => {
  if (picker.mode === 'source') return `在「${nodeName(picker.sourceId)}」后添加节点`
  if (picker.mode === 'insert') return '在连线中插入节点'
  return '添加节点'
})

const selectedNode = computed(() => nodes.value.find((node) => node.id === selectedId.value) || null)
const drawerTab = ref<'config' | 'run'>('config')
const drawerTrace = computed(() => (selectedId.value ? traceMap.value.get(selectedId.value) : undefined))

watch(selectedId, (id, oldId) => {
  if (id && id !== oldId) {
    drawerTab.value = 'config'
  }
})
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

const worldStyle = computed(() => ({
  width: `${CANVAS_WIDTH}px`,
  height: `${CANVAS_HEIGHT}px`,
  transform: `scale(${zoom.value})`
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

const draftPath = computed(() => {
  if (!draft.active) {
    return ''
  }
  const dx = Math.max(36, Math.abs(draft.x2 - draft.x1) / 2)
  return `M${draft.x1},${draft.y1} C${draft.x1 + dx},${draft.y1} ${draft.x2 - dx},${draft.y2} ${draft.x2},${draft.y2}`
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
const canvasHint = computed(() =>
  props.readonly
    ? '只读查看：停用流程后才可编辑节点与连线 · 点击连线可查看条件与字段映射'
    : '拖拽节点调整位置 · 从节点右侧“+”添加或拖线连接 · 点击连线配置字段映射'
)

interface MiniRect {
  id: string
  x: number
  y: number
  w: number
  h: number
  color: string
}
interface MiniMap {
  width: number
  height: number
  offsetX: number
  offsetY: number
  scale: number
  rects: MiniRect[]
  view: { x: number; y: number; w: number; h: number }
}

const minimap = computed<MiniMap | null>(() => {
  if (!nodes.value.length) {
    return null
  }
  const minX = Math.min(...nodes.value.map((node) => node.x || 0))
  const minY = Math.min(...nodes.value.map((node) => node.y || 0))
  const maxX = Math.max(...nodes.value.map((node) => (node.x || 0) + NODE_WIDTH))
  const maxY = Math.max(...nodes.value.map((node) => (node.y || 0) + NODE_HEIGHT))
  const boundW = Math.max(1, maxX - minX)
  const boundH = Math.max(1, maxY - minY)
  const width = 156
  const height = 96
  const pad = 10
  const scale = Math.min((width - pad * 2) / boundW, (height - pad * 2) / boundH)
  const offsetX = pad + (width - pad * 2 - boundW * scale) / 2 - minX * scale
  const offsetY = pad + (height - pad * 2 - boundH * scale) / 2 - minY * scale
  const rects = nodes.value.map((node) => ({
    id: node.id,
    x: (node.x || 0) * scale + offsetX,
    y: (node.y || 0) * scale + offsetY,
    w: Math.max(3, NODE_WIDTH * scale),
    h: Math.max(2, NODE_HEIGHT * scale),
    color: metaOf(node.type).color
  }))
  const view = {
    x: (viewport.scrollLeft / zoom.value) * scale + offsetX,
    y: (viewport.scrollTop / zoom.value) * scale + offsetY,
    w: Math.max(8, (viewport.width || 600) / zoom.value * scale),
    h: Math.max(6, (viewport.height || 400) / zoom.value * scale)
  }
  return { width, height, offsetX, offsetY, scale, rects, view }
})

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

interface NodeMetaLine {
  text: string
  tag?: string
  muted?: boolean
}

const CAPABILITY_META: Record<string, { title: string; desc: string }> = {
  cond: { title: '条件分支设置', desc: '按表达式选择一条或多条下游分支' },
  fork: { title: '并行分支设置', desc: '同时调度多条出线，并在聚合节点汇合' },
  agg: { title: '结果聚合设置', desc: '汇总多路审核结论与风险等级' },
  ai: { title: '模型与提示词', desc: '选择模型、维护提示词模板和知识上下文' },
  rule: { title: '规则集绑定', desc: '指定本节点执行的审核规则集合' },
  rag: { title: '知识检索设置', desc: '控制知识库召回数量与检索范围' },
  ragq: { title: '知识检索设置', desc: '控制检索问法和召回数量' },
  expert: { title: '专家库检索设置', desc: '匹配专家经验、政策口径和案例' },
  extract: { title: '指标提取范围', desc: '限定需要结构化提取的指标分类' },
  output: { title: '输出内容设置', desc: '选择回传中间库和生成报告的内容' },
  subflow: { title: '子流程引用', desc: '选择需要嵌套执行的已有流程' },
  dify: { title: 'Dify 应用入参', desc: '配置透传给 Dify 工作流的 JSON 模板' },
  http: { title: 'HTTP 请求', desc: '配置方法、地址、请求头、Body 与超时' },
  template: { title: '模板内容', desc: '用上游变量渲染文本片段' },
  aggregator: { title: '变量聚合', desc: '按优先级选择候选变量并统一输出' },
  assigner: { title: '赋值项', desc: '把来源字段或默认值写入目标变量' },
  listop: { title: '列表操作', desc: '选择数组来源和处理方式' }
}

const CAPABILITY_FIELD_TYPES = new Set([
  'cond', 'fork', 'agg', 'ai', 'rule', 'rag', 'ragq', 'expert', 'extract', 'output', 'subflow', 'dify',
  'http', 'template', 'aggregator', 'assigner', 'listop'
])

const httpMethods = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE']

const bodyPlaceholder = computed(() => {
  const type = selectedNode.value?.config?.bodyType || 'json'
  return type === 'json'
    ? 'JSON 请求体，例如 {"projectId":"{{projectId}}"}'
    : '支持 {{key}} 变量替换的文本内容'
})

const assignerBindings = computed<Array<Record<string, string>>>(() => {
  const bindings = selectedNode.value?.config?.bindings
  return Array.isArray(bindings) ? bindings : []
})

function onBindingChange(index: number, field: 'target' | 'source' | 'defaultValue', event: Event) {
  const node = selectedNode.value
  if (!node || !editable()) return
  const current = Array.isArray(node.config?.bindings)
    ? (node.config!.bindings as Array<Record<string, unknown>>).map((item) => ({ ...item }))
    : []
  if (!current[index]) current[index] = {}
  current[index][field] = inputValue(event)
  patchConfig('bindings', current)
}

function addBinding() {
  const node = selectedNode.value
  if (!node || !editable()) return
  const current = Array.isArray(node.config?.bindings)
    ? [...(node.config!.bindings as Array<Record<string, unknown>>)]
    : []
  current.push({ target: '', source: '', defaultValue: '' })
  patchConfig('bindings', current)
}

function removeBinding(index: number) {
  const node = selectedNode.value
  if (!node || !editable()) return
  const current = Array.isArray(node.config?.bindings)
    ? [...(node.config!.bindings as Array<Record<string, unknown>>)]
    : []
  current.splice(index, 1)
  patchConfig('bindings', current)
}

function capabilityOf(type: string) {
  const meta = metaOf(type)
  return CAPABILITY_META[type] || { title: `${meta.label}设置`, desc: meta.desc || '节点内置处理能力' }
}

function hasCapabilityFields(type: string): boolean {
  return CAPABILITY_FIELD_TYPES.has(type)
}

function inputFieldsOf(type: string): string[] {
  return inFields(type)
}

function outputFieldsOf(type: string): string[] {
  return outFields(type)
}

function workflowNameOf(id: unknown): string {
  const workflowId = Number(id)
  if (!Number.isFinite(workflowId) || !workflowId) return ''
  return props.workflows.find((item) => item.id === workflowId)?.name || `流程 #${workflowId}`
}

function nodeMetaLines(node: WorkflowNode): NodeMetaLine[] {
  const config = node.config || {}
  let lines: NodeMetaLine[] = []
  switch (node.type) {
    case 'rule':
      lines = [
        config.ruleSet
          ? { text: String(config.ruleSet), tag: 'RULE' }
          : { text: '未绑定规则集', muted: true },
        ...(config.veto ? [{ text: '命中即一票否决', tag: 'VETO' }] : [])
      ]
      break
    case 'ai':
      lines = [
        config.model
          ? { text: String(config.model), tag: 'MODEL' }
          : { text: '按场景自动路由模型', muted: true },
        ...(config.knowledgeBase ? [{ text: `知识库：${config.knowledgeBase}` }] : [])
      ]
      break
    case 'cond':
      lines = [
        {
          text: `${outDegree(node.id)} 条出线 · ${String(config.mode || 'exclusive').toUpperCase()}`,
          tag: 'IF'
        }
      ]
      break
    case 'fork':
      lines = [{ text: `并行调度 ${outDegree(node.id)} 条分支`, tag: 'FORK' }]
      break
    case 'agg':
      lines = [{ text: `汇聚 ${incomingEdges(node.id).length} 路输入结论`, tag: 'AGG' }]
      break
    case 'subflow':
      lines = [
        config.workflowId
          ? { text: workflowNameOf(config.workflowId), tag: 'FLOW' }
          : { text: '未选择子流程', muted: true }
      ]
      break
    case 'dify':
      lines = [
        config.inputs
          ? { text: '已配置 JSON 输入模板', tag: 'DIFY' }
          : { text: '固定字段透传输入', tag: 'DIFY', muted: true }
      ]
      break
    case 'extract':
      lines = [
        config.indicatorScope
          ? { text: String(config.indicatorScope), tag: 'IND' }
          : { text: '全量指标提取', muted: true }
      ]
      break
    case 'output':
      lines = [
        {
          text: [
            config.outputConclusion === false ? '' : '结论',
            config.outputReport === false ? '' : '报告'
          ].filter(Boolean).join(' · ') || '未选择输出内容',
          tag: 'OUT'
        }
      ]
      break
    case 'rag':
    case 'ragq':
    case 'expert':
      lines = [
        {
          text: config.topK ? `召回 Top ${config.topK}` : '召回条数使用服务端默认值',
          tag: 'RAG'
        }
      ]
      break
    default: {
      const summary = nodeSummary(node)
      lines = [{ text: summary, muted: !config.desc }]
    }
  }
  return lines.filter((line) => line.text).slice(0, 2)
}

function retryText(node: WorkflowNode): string {
  const retries = Number(node.config?.maxRetries)
  if (Number.isFinite(retries) && retries > 0) {
    return `重试 ${retries} 次`
  }
  const timeout = Number(node.config?.timeoutSeconds)
  if (Number.isFinite(timeout) && timeout > 0) {
    return `超时 ${timeout}s`
  }
  return ''
}

function prettyJson(value: unknown): string {
  if (value === null || value === undefined) return '{}'
  if (typeof value === 'string') {
    try {
      return JSON.stringify(JSON.parse(value), null, 2)
    } catch {
      return value
    }
  }
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

function formatDuration(durationMs?: number): string {
  const value = Number(durationMs || 0)
  if (value < 1000) return `${value} ms`
  return `${(value / 1000).toFixed(2)} s`
}

function formatTraceTime(epochMs?: number, timeOnly = false): string {
  if (!epochMs) return '—'
  const date = new Date(epochMs)
  const pad = (num: number) => String(num).padStart(2, '0')
  const time = `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
  return timeOnly
    ? time
    : `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${time}`
}

function nodeSummary(node: WorkflowNode): string {
  const config = node.config || {}
  switch (node.type) {
    case 'rule':
      return config.ruleSet ? `规则集：${config.ruleSet}` : nodeDescription(node)
    case 'ai':
      if (config.model) return `模型：${config.model}`
      return config.prompt ? '已配置提示词模板' : nodeDescription(node)
    case 'subflow':
      return config.workflowId ? `引用流程 #${config.workflowId}` : '未选择子流程'
    case 'cond':
      return config.mode ? `路由模式：${String(config.mode).toUpperCase()}` : nodeDescription(node)
    case 'fork':
      return '并行调度多个下游分支'
    case 'agg':
      return '汇总分支结论并判定风险等级'
    case 'extract':
      return config.indicatorScope ? `指标范围：${config.indicatorScope}` : nodeDescription(node)
    case 'dify':
      return config.inputs ? '已配置输入模板' : nodeDescription(node)
    case 'output':
      return config.outputReport === false ? '仅回传结构化结论' : '结论回传与报告生成'
    case 'http': {
      const method = String(config.method || 'GET').toUpperCase()
      const url = config.url ? String(config.url) : '未配置 URL'
      return `${method} ${url.length > 26 ? url.slice(0, 26) + '…' : url}`
    }
    case 'template':
      return config.template ? '已配置模板内容' : nodeDescription(node)
    case 'aggregator':
      return config.sources ? `聚合：${String(config.sources).split(/[,，;；\s]+/).filter(Boolean).slice(0, 3).join(' / ')}` : nodeDescription(node)
    case 'assigner': {
      const count = Array.isArray(config.bindings) ? config.bindings.length : 0
      return count ? `已配置 ${count} 个赋值项` : nodeDescription(node)
    }
    case 'listop': {
      const operationLabels: Record<string, string> = {
        first: '取首项', last: '取末项', count: '计数', join: '拼接', slice: '截取'
      }
      return operationLabels[String(config.operation || 'count')] || '列表操作'
    }
    default:
      return nodeDescription(node)
  }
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

function clampPosition(x: number, y: number) {
  return {
    x: Math.min(CANVAS_WIDTH - NODE_WIDTH, Math.max(0, Math.round(x))),
    y: Math.min(CANVAS_HEIGHT - NODE_HEIGHT, Math.max(0, Math.round(y)))
  }
}

function cascadePoint() {
  const el = wrapRef.value
  const centerX = ((el?.scrollLeft || 0) + (el?.clientWidth || 720) / 2) / zoom.value - NODE_WIDTH / 2
  const centerY = ((el?.scrollTop || 0) + (el?.clientHeight || 460) / 2) / zoom.value - NODE_HEIGHT / 2
  const cascade = (nodes.value.length % 6) * 26
  return clampPosition(centerX + cascade - 52, centerY + cascade - 30)
}

function createNode(type: string, x: number, y: number): WorkflowNode {
  const meta = metaOf(type)
  const node: WorkflowNode = {
    id: nextId(type),
    type,
    name: meta.label,
    config: {},
    x,
    y,
    failStrategy: undefined
  }
  nodes.value.push(node)
  return node
}

function selectNode(id: string) {
  selectedId.value = id
  emit('select', id)
}

function addNode(type: string, point?: { x: number; y: number }) {
  if (!editable() || !catalogMap.value.has(type)) {
    if (!catalogMap.value.has(type)) toast('未知节点类型', 'warn')
    return
  }
  pushHistory()
  const pos = point || cascadePoint()
  const node = createNode(type, pos.x, pos.y)
  selectNode(node.id)
  commit()
  toast(`已添加节点「${node.name}」`)
}

function onPaletteDrag(event: DragEvent, code: string) {
  event.dataTransfer?.setData('text/plain', code)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
  closePicker()
}

function onDrop(event: DragEvent) {
  const code = event.dataTransfer?.getData('text/plain')
  if (!code) {
    toast('未读取到拖拽的节点类型，请从节点面板拖拽', 'warn')
    return
  }
  if (!catalogMap.value.has(code)) {
    toast('未知节点类型', 'warn')
    return
  }
  const wrap = wrapRef.value
  const rect = wrap?.getBoundingClientRect()
  const x = (event.clientX - (rect?.left || 0) + (wrap?.scrollLeft || 0)) / zoom.value - NODE_WIDTH / 2
  const y = (event.clientY - (rect?.top || 0) + (wrap?.scrollTop || 0)) / zoom.value - NODE_HEIGHT / 2
  addNode(code, clampPosition(x, y))
}

function positionPickerNear(rect: DOMRect) {
  const width = 380
  const height = Math.min(548, window.innerHeight - 96)
  let x = rect.right + 10
  if (x + width > window.innerWidth - 12) {
    x = Math.max(12, rect.left - width - 10)
  }
  let y = rect.top
  if (y + height > window.innerHeight - 12) {
    y = Math.max(70, window.innerHeight - height - 12)
  }
  picker.x = Math.max(12, x)
  picker.y = Math.max(64, y)
}

function openAddPicker(event?: MouseEvent) {
  if (!editable()) return
  pickerQuery.value = ''
  picker.mode = 'add'
  picker.sourceId = ''
  picker.fromId = ''
  picker.toId = ''
  if (event?.currentTarget instanceof HTMLElement) {
    positionPickerNear(event.currentTarget.getBoundingClientRect())
  } else {
    picker.x = 88
    picker.y = 92
  }
  picker.open = true
  focusPickerInput()
}

function openConnectPicker(event: MouseEvent, node: WorkflowNode) {
  if (!editable()) return
  event.stopPropagation()
  pickerQuery.value = ''
  picker.mode = 'source'
  picker.sourceId = node.id
  picker.fromId = ''
  picker.toId = ''
  positionPickerNear((event.currentTarget as HTMLElement).getBoundingClientRect())
  picker.open = true
  selectNode(node.id)
  focusPickerInput()
}

function openInsertPicker(event: MouseEvent, fromId: string, toId: string) {
  if (!editable()) return
  pickerQuery.value = ''
  picker.mode = 'insert'
  picker.sourceId = ''
  picker.fromId = fromId
  picker.toId = toId
  positionPickerNear((event.currentTarget as HTMLElement).getBoundingClientRect())
  picker.open = true
  focusPickerInput()
}

function closePicker() {
  picker.open = false
  picker.sourceId = ''
  picker.fromId = ''
  picker.toId = ''
}

function focusPickerInput() {
  nextTick(() => pickerInputRef.value?.focus())
}

function chooseNode(type: string) {
  if (!catalogMap.value.has(type)) {
    toast('未知节点类型', 'warn')
    return
  }
  if (picker.mode === 'add') {
    addNode(type)
    closePicker()
    return
  }

  if (picker.mode === 'source') {
    const fromNode = nodes.value.find((node) => node.id === picker.sourceId)
    if (!fromNode) {
      closePicker()
      return
    }
    const branchCount = outDegree(fromNode.id)
    const pos = clampPosition(
      (fromNode.x || 0) + NODE_WIDTH + 56,
      (fromNode.y || 0) + branchCount * (NODE_HEIGHT + 22)
    )
    pushHistory()
    const node = createNode(type, pos.x, pos.y)
    const edge: WorkflowEdge = { from: fromNode.id, to: node.id, condition: '', label: '', mapping: undefined }
    edges.value.push(edge)
    commit()
    selectNode(node.id)
    closePicker()
    toast(`已添加并连接「${fromNode.name} → ${node.name}」`)
    if (fromNode.type === 'cond') {
      openMapping(fromNode.id, node.id)
    }
    return
  }

  if (picker.mode === 'insert') {
    insertNodeOnEdge(type, picker.fromId, picker.toId)
    closePicker()
  }
}

function insertNodeOnEdge(type: string, fromId: string, toId: string) {
  const fromNode = nodes.value.find((node) => node.id === fromId)
  const toNode = nodes.value.find((node) => node.id === toId)
  const edgeIndex = edges.value.findIndex((edge) => edge.from === fromId && edge.to === toId)
  if (!fromNode || !toNode || edgeIndex < 0) {
    return
  }
  const original = edges.value[edgeIndex]
  const newX = (fromNode.x || 0) + NODE_WIDTH + 44
  const newY = toNode.y || 0
  const desiredToX = newX + NODE_WIDTH + 44
  const shift = Math.max(0, desiredToX - (toNode.x || 0))

  pushHistory()
  if (shift > 0) {
    nodes.value.forEach((node) => {
      if ((node.x || 0) >= (toNode.x || 0) - 5) {
        node.x = clampPosition((node.x || 0) + shift, node.y || 0).x
      }
    })
  }
  const node = createNode(type, newX, newY)
  edges.value.splice(edgeIndex, 1, {
    from: fromId,
    to: node.id,
    condition: original.condition || '',
    label: original.label || '',
    mapping: original.mapping ? { ...original.mapping } : undefined
  })
  edges.value.push({ from: node.id, to: toId, condition: '', label: '', mapping: undefined })
  commit()
  selectNode(node.id)
  toast(`已在「${nodeName(fromId)} → ${nodeName(toId)}」之间插入「${node.name}」`)
}

let nodeDragCleanup: (() => void) | null = null
let panCleanup: (() => void) | null = null
let connectCleanup: (() => void) | null = null
let handleDragged = false
let suppressWorldClick = false

function startDrag(event: MouseEvent, node: WorkflowNode) {
  if (props.readonly || event.button !== 0) {
    return
  }
  event.preventDefault()
  event.stopPropagation()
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
    const pos = clampPosition(originX + dx, originY + dy)
    node.x = pos.x
    node.y = pos.y
  }
  const up = () => {
    document.removeEventListener('mousemove', move)
    document.removeEventListener('mouseup', up)
    nodeDragCleanup = null
    if (recorded) {
      commit()
    }
  }
  nodeDragCleanup = up
  document.addEventListener('mousemove', move)
  document.addEventListener('mouseup', up)
}

function anchorOf(node: WorkflowNode) {
  return {
    x: (node.x || 0) + NODE_WIDTH,
    y: (node.y || 0) + NODE_HEIGHT / 2
  }
}

function clientToCanvas(clientX: number, clientY: number) {
  const wrap = wrapRef.value
  const rect = wrap?.getBoundingClientRect()
  return {
    x: (clientX - (rect?.left || 0) + (wrap?.scrollLeft || 0)) / zoom.value,
    y: (clientY - (rect?.top || 0) + (wrap?.scrollTop || 0)) / zoom.value
  }
}

function onHandleMouseDown(event: MouseEvent, node: WorkflowNode) {
  if (props.readonly || event.button !== 0) return
  event.preventDefault()
  event.stopPropagation()
  handleDragged = false
  const anchor = anchorOf(node)
  draft.active = true
  draft.from = node.id
  draft.x1 = anchor.x
  draft.y1 = anchor.y
  draft.x2 = anchor.x
  draft.y2 = anchor.y
  draft.moved = false

  const move = (moveEvent: MouseEvent) => {
    const point = clientToCanvas(moveEvent.clientX, moveEvent.clientY)
    draft.x2 = point.x
    draft.y2 = point.y
    if (Math.abs(point.x - anchor.x) + Math.abs(point.y - anchor.y) > 12) {
      draft.moved = true
      handleDragged = true
    }
  }
  const up = (upEvent?: MouseEvent) => {
    document.removeEventListener('mousemove', move)
    document.removeEventListener('mouseup', up)
    connectCleanup = null
    draft.active = false
    if (upEvent) {
      const targetEl = (document.elementFromPoint(upEvent.clientX, upEvent.clientY) as HTMLElement | null)
        ?.closest('.wf-node') as HTMLElement | null
      const targetId = targetEl?.dataset.nodeId || ''
      if (draft.moved && targetId && targetId !== node.id) {
        connect(node.id, targetId)
      }
    }
    draft.from = ''
    // 拖拽结束后的 click 落在画布公共祖先上，不能触发清空选中或打开面板
    if (draft.moved) {
      suppressWorldClick = true
      window.setTimeout(() => {
        suppressWorldClick = false
        handleDragged = false
      }, 0)
    }
  }
  connectCleanup = up
  document.addEventListener('mousemove', move)
  document.addEventListener('mouseup', up)
}

function onHandleClick(event: MouseEvent, node: WorkflowNode) {
  event.stopPropagation()
  if (handleDragged) {
    handleDragged = false
    return
  }
  openConnectPicker(event, node)
}

function onWorldMouseDown(event: MouseEvent) {
  if (event.button !== 0) return
  const target = event.target as HTMLElement | null
  if (target?.closest('.wf-node') || target?.closest('.edge-add')) {
    return
  }
  const wrap = wrapRef.value
  if (!wrap) return
  const startX = event.clientX
  const startY = event.clientY
  const startScrollLeft = wrap.scrollLeft
  const startScrollTop = wrap.scrollTop
  let moved = false

  const move = (moveEvent: MouseEvent) => {
    const dx = moveEvent.clientX - startX
    const dy = moveEvent.clientY - startY
    if (Math.abs(dx) + Math.abs(dy) > 4) moved = true
    if (!moved) return
    wrap.scrollLeft = startScrollLeft - dx
    wrap.scrollTop = startScrollTop - dy
  }
  const up = () => {
    document.removeEventListener('mousemove', move)
    document.removeEventListener('mouseup', up)
    panCleanup = null
    if (moved) {
      suppressWorldClick = true
      window.setTimeout(() => {
        suppressWorldClick = false
      }, 0)
    }
  }
  panCleanup = up
  document.addEventListener('mousemove', move)
  document.addEventListener('mouseup', up)
}

function onWorldClick() {
  if (suppressWorldClick) return
  closePicker()
  clearSelection()
}

function clearSelection() {
  selectedId.value = ''
  emit('select', '')
}

function onNodeClick(node: WorkflowNode) {
  selectNode(node.id)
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
  selectNode(to)
  toast(`已建立连线：${nodeName(from)} → ${nodeName(to)} · 点击连线可配置映射`)
  const fromNode = nodes.value.find((node) => node.id === from)
  if (fromNode?.type === 'cond') {
    openMapping(from, to)
  }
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
  emit('select', '')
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
  nextTick(updateViewport)
}

function zoomStep(delta: number) {
  setZoom(zoom.value + delta)
}

function zoomReset() {
  setZoom(1)
  fitView(false)
}

function updateViewport() {
  const el = wrapRef.value
  if (!el) return
  viewport.scrollLeft = el.scrollLeft
  viewport.scrollTop = el.scrollTop
  viewport.width = el.clientWidth
  viewport.height = el.clientHeight
}

function onViewportScroll() {
  updateViewport()
  if (picker.open) closePicker()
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
  const availableWidth = Math.max(200, wrap.clientWidth - 100)
  const availableHeight = Math.max(160, wrap.clientHeight - 110)
  const zoomValue = Math.min(
    availableWidth / Math.max(1, x2 - x1),
    availableHeight / Math.max(1, y2 - y1),
    1.1
  )
  zoom.value = Math.min(1.1, Math.max(0.3, Math.round(zoomValue * 100) / 100))
  nextTick(() => {
    if (!wrap) {
      return
    }
    const width = (x2 - x1) * zoom.value
    const height = (y2 - y1) * zoom.value
    wrap.scrollLeft = Math.max(0, x1 * zoom.value - (wrap.clientWidth - width) / 2)
    wrap.scrollTop = Math.max(0, y1 * zoom.value - (wrap.clientHeight - height) / 2)
    updateViewport()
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

function onMinimapClick(event: MouseEvent) {
  const mm = minimap.value
  const wrap = wrapRef.value
  if (!mm || !wrap) return
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const worldX = (event.clientX - rect.left - mm.offsetX) / mm.scale
  const worldY = (event.clientY - rect.top - mm.offsetY) / mm.scale
  wrap.scrollLeft = Math.max(0, worldX * zoom.value - wrap.clientWidth / 2)
  wrap.scrollTop = Math.max(0, worldY * zoom.value - wrap.clientHeight / 2)
  updateViewport()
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
  mapCondition.value = edge.condition || ''
  mapLabel.value = edge.label || ''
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
  mapCondition.value = ''
  mapLabel.value = ''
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
  edge.condition = mapCondition.value.trim()
  edge.label = mapLabel.value.trim()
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
  toast(`「${nodeName(mapFrom.value)} → ${nodeName(mapTo.value)}」连线配置已保存`)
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
  const typing =
    target &&
    (target.tagName === 'INPUT' ||
      target.tagName === 'TEXTAREA' ||
      target.tagName === 'SELECT' ||
      target.isContentEditable)
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z' && !typing) {
    event.preventDefault()
    if (event.shiftKey) {
      redo()
    } else {
      undo()
    }
    return
  }
  if (event.key === 'Delete' && selectedNode.value && !typing) {
    event.preventDefault()
    deleteSelected()
    return
  }
  if (event.key === 'Escape') {
    if (picker.open) {
      closePicker()
      return
    }
    clearSelection()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  updateViewport()
  nextTick(() => {
    updateViewport()
    const wrap = wrapRef.value
    if (wrap && nodes.value.length) {
      const minY = Math.min(...nodes.value.map((node) => node.y || 0))
      // 顶部为浮动工具条预留空间，避免首张卡片被遮挡
      wrap.scrollTop = Math.max(0, minY * zoom.value - 78)
      updateViewport()
    }
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  nodeDragCleanup?.()
  panCleanup?.()
  connectCleanup?.()
})

defineExpose({ fitView })
</script>

<style scoped>
.studio {
  position: relative;
  display: flex;
  height: calc(100vh - 300px);
  min-height: 480px;
  background: #f6f8fb;
  border-top: 1px solid #edf0f4;
  overflow: hidden;
}

.studio-main {
  position: relative;
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
}

.studio-viewport {
  position: relative;
  flex: 1 1 auto;
  min-width: 0;
  overflow: auto;
  background-color: #f6f8fb;
  background-image: radial-gradient(#d8dee8 1px, transparent 1px);
  background-size: 20px 20px;
}

.studio-overlay {
  position: absolute;
  inset: 0;
  z-index: 8;
  pointer-events: none;
}

.studio-overlay .studio-rail,
.studio-overlay .studio-history,
.studio-overlay .studio-zoom,
.studio-overlay .studio-minimap {
  pointer-events: auto;
}

.studio-world {
  position: absolute;
  left: 0;
  top: 0;
  transform-origin: 0 0;
}

.wf-svg {
  position: absolute;
  left: 0;
  top: 0;
  z-index: 1;
  overflow: visible;
  pointer-events: none;
}

.wf-edge {
  pointer-events: none;
  stroke: #a8b6c8;
  stroke-width: 1.7;
  fill: none;
}

.wf-edge.draft-edge {
  stroke: #185fa5;
  stroke-dasharray: 5 4;
}

.wf-edge-hit {
  stroke: transparent;
  stroke-width: 16;
  fill: none;
  cursor: pointer;
  pointer-events: stroke;
}

.wf-edge-hit:hover {
  stroke: rgba(24, 95, 165, 0.12);
}

.edge-layer {
  position: absolute;
  inset: 0;
  z-index: 6;
  pointer-events: none;
}

.edge-label {
  position: absolute;
  transform: translate(-50%, -100%);
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid #e2e8f0;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.08);
  color: #667085;
  font-size: 10.5px;
  line-height: 1.5;
  pointer-events: none;
}

.edge-add {
  position: absolute;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 1px solid #c9d5e3;
  background: #fff;
  color: #185fa5;
  font-size: 13px;
  line-height: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 7px rgba(15, 23, 42, 0.12);
  cursor: pointer;
  pointer-events: none;
  opacity: 0;
  transition: opacity 0.14s, border-color 0.14s, background 0.14s;
  padding: 0;
}

.edge-add.show,
.edge-add:focus-visible {
  opacity: 1;
  pointer-events: auto;
}

.edge-add:hover {
  border-color: #185fa5;
  background: #eaf3fb;
}

.node-card {
  position: absolute;
  width: 240px;
  height: 126px;
  box-sizing: border-box;
  padding: 10px 12px 8px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.06), 0 8px 20px -12px rgba(16, 24, 40, 0.18);
  cursor: grab;
  user-select: none;
  z-index: 3;
  transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s;
}

.node-card:hover {
  border-color: #c7d5e4;
  box-shadow: 0 10px 28px -12px rgba(16, 24, 40, 0.25);
}

.node-card.sel {
  border-color: #185fa5;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.12), 0 12px 28px -12px rgba(24, 95, 165, 0.3);
}

.node-card.trace-success {
  border-color: #15805a;
}

.node-card.trace-failed {
  border-color: #c0392b;
}

.node-card.trace-skipped {
  border-color: #98a2b3;
}

.node-card.paused-node {
  border-color: #b7791f;
  box-shadow: 0 0 0 3px rgba(183, 121, 31, 0.14);
}

.nc-top {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.nc-icon {
  flex: none;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 13px;
  line-height: 1;
}

.nc-name {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  font-weight: 650;
  color: #1f2937;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.nc-body {
  margin-top: 8px;
  padding: 6px 8px;
  border-radius: 8px;
  background: #f6f8fa;
  border: 1px solid #f0f3f6;
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-height: 34px;
  justify-content: center;
}

.nc-line {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 10.5px;
  line-height: 1.5;
  color: #475467;
}

.nc-line.is-muted .nc-line-text {
  color: #98a2b3;
}

.nc-tag {
  flex: none;
  padding: 0 4px;
  height: 15px;
  line-height: 15px;
  border-radius: 4px;
  background: #e7eef6;
  color: #185fa5;
  font-size: 8.5px;
  font-weight: 700;
  letter-spacing: 0.2px;
}

.nc-line-text {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.nc-foot {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 7px;
  font-size: 10px;
  color: #98a2b3;
}

.nc-retry {
  color: #667085;
  white-space: nowrap;
}

.nc-retry::before {
  content: '↻ ';
  color: #98a2b3;
}

.nc-type {
  max-width: 92px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nc-out {
  color: #667085;
}

.nc-status {
  margin-left: auto;
  padding: 1px 7px;
  border-radius: 999px;
  background: #f2f4f7;
  color: #667085;
  white-space: nowrap;
}

.nc-status.stt-success {
  background: #e9f7f1;
  color: #15805a;
}

.nc-status.stt-failed {
  background: #fdeceb;
  color: #c0392b;
}

.nc-status.stt-skipped {
  background: #f2f4f7;
  color: #667085;
}

.nc-status.is-idle {
  background: #f7f8fa;
  color: #98a2b3;
}

.nc-handle {
  position: absolute;
  top: 50%;
  width: 12px;
  height: 12px;
  margin-top: -6px;
  border-radius: 50%;
  background: #fff;
  border: 2px solid #9fb3c8;
  box-sizing: border-box;
  z-index: 5;
}

.nc-handle.target {
  left: -7px;
  pointer-events: none;
}

.nc-handle.source {
  right: -7px;
  padding: 0;
  cursor: crosshair;
  border-color: #185fa5;
  background: #185fa5;
  color: #fff;
  font-size: 0;
}

.nc-handle.source::after {
  content: '+';
  font-size: 11px;
  line-height: 8px;
  font-weight: 700;
}

.nc-handle.source:hover {
  transform: scale(1.18);
  box-shadow: 0 0 0 4px rgba(24, 95, 165, 0.12);
}

.bp-dot {
  position: absolute;
  right: -5px;
  top: -5px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #c0392b;
  border: 2px solid #fff;
  z-index: 6;
}

.bp-paused {
  position: absolute;
  right: 8px;
  bottom: 22px;
  color: #b7791f;
  font-size: 11px;
}

.studio-rail {
  position: absolute;
  left: 16px;
  top: 14px;
  z-index: 8;
  display: flex;
  flex-direction: row;
  gap: 4px;
  padding: 5px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid #e3e8ef;
  border-radius: 13px;
  box-shadow: 0 8px 24px -12px rgba(16, 24, 40, 0.22);
  backdrop-filter: blur(8px);
}

.rail-btn {
  width: 32px;
  height: 32px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #475467;
  font-size: 15px;
  cursor: pointer;
  padding: 0;
}

.rail-btn:hover {
  background: #eef5fb;
  color: #185fa5;
}

.rail-btn.primary {
  background: #185fa5;
  color: #fff;
  font-size: 19px;
  line-height: 1;
}

.rail-btn.primary:hover {
  background: #144d86;
  color: #fff;
}

.rail-btn.danger:hover {
  background: #fdeceb;
  color: #c0392b;
}

.rail-btn.disabled {
  color: #c3cad4;
  cursor: not-allowed;
  pointer-events: none;
}

.studio-history {
  position: absolute;
  left: 16px;
  bottom: 16px;
  z-index: 8;
  display: flex;
  gap: 2px;
  padding: 5px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid #e3e8ef;
  border-radius: 12px;
  box-shadow: 0 8px 24px -12px rgba(16, 24, 40, 0.2);
}

.studio-history .rail-btn {
  width: 30px;
  height: 28px;
  font-size: 14px;
}

.studio-zoom {
  position: absolute;
  right: 18px;
  bottom: 16px;
  z-index: 8;
  display: flex;
  align-items: center;
  gap: 2px;
  padding: 4px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid #e3e8ef;
  border-radius: 11px;
  box-shadow: 0 8px 24px -12px rgba(16, 24, 40, 0.2);
}

.zoom-btn {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #475467;
  cursor: pointer;
  font-size: 15px;
}

.zoom-btn:hover {
  background: #eef5fb;
  color: #185fa5;
}

.zoom-val {
  min-width: 46px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #475467;
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
}

.zoom-val:hover {
  background: #eef5fb;
  color: #185fa5;
}

.studio-minimap {
  position: absolute;
  right: 18px;
  bottom: 58px;
  z-index: 7;
  padding: 5px;
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid #e3e8ef;
  border-radius: 10px;
  box-shadow: 0 8px 24px -14px rgba(16, 24, 40, 0.25);
  cursor: pointer;
}

.studio-minimap svg {
  display: block;
}

.mm-view {
  fill: rgba(24, 95, 165, 0.08);
  stroke: #185fa5;
  stroke-width: 1;
}

.studio-hint {
  position: absolute;
  left: 50%;
  bottom: 18px;
  transform: translateX(-50%);
  z-index: 6;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.82);
  border: 1px solid #e8edf3;
  color: #98a2b3;
  font-size: 11px;
  white-space: nowrap;
  pointer-events: none;
}

.studio-empty {
  position: absolute;
  inset: 0;
  z-index: 5;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.empty-card {
  width: 320px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 24px;
  text-align: center;
  background: rgba(255, 255, 255, 0.94);
  border: 1px dashed #cdd7e3;
  border-radius: 16px;
  box-shadow: 0 16px 40px -24px rgba(16, 24, 40, 0.3);
  pointer-events: auto;
}

.empty-icon {
  font-size: 30px;
  color: #9fb3c8;
}

.empty-card b {
  font-size: 14px;
  color: #344054;
}

.empty-card span {
  font-size: 12px;
  line-height: 1.7;
  color: #98a2b3;
  margin-bottom: 6px;
}

.node-picker {
  position: fixed;
  z-index: 2600;
  width: 380px;
  max-height: 548px;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 16px;
  box-shadow:
    0 24px 64px -16px rgba(16, 24, 40, 0.28),
    0 2px 10px rgba(16, 24, 40, 0.06);
  overflow: hidden;
}

.np-tabs {
  flex: none;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px 0 18px;
  border-bottom: 1px solid #f1f3f6;
}

.np-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 2px 10px;
  font-size: 14px;
  font-weight: 650;
  color: #185fa5;
  white-space: nowrap;
}

.np-tab::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: #185fa5;
}

.np-tab em {
  font-style: normal;
  min-width: 18px;
  height: 17px;
  padding: 0 5px;
  border-radius: 9px;
  background: #eef4fa;
  color: #5b7a99;
  font-size: 10.5px;
  line-height: 17px;
  text-align: center;
}

.np-context {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding-bottom: 10px;
  text-align: right;
  font-size: 11.5px;
  color: #98a2b3;
}

.np-close {
  flex: none;
  width: 26px;
  height: 26px;
  margin-bottom: 6px;
  margin-left: 2px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: #98a2b3;
  cursor: pointer;
  font-size: 12px;
  line-height: 1;
}

.np-close:hover {
  background: #f2f4f7;
  color: #475467;
}

.np-search {
  position: relative;
  flex: none;
  margin: 12px 14px 8px;
}

.np-search-ic {
  position: absolute;
  left: 11px;
  top: 50%;
  transform: translateY(-50%);
  color: #98a2b3;
  font-size: 15px;
  pointer-events: none;
}

.np-search input {
  width: 100%;
  height: 36px;
  box-sizing: border-box;
  padding: 0 12px 0 33px;
  border: 1px solid #dce3eb;
  border-radius: 10px;
  outline: none;
  background: #fbfcfd;
  font-size: 12.5px;
  color: #1f2937;
  transition: border-color 0.15s, box-shadow 0.15s, background 0.15s;
}

.np-search input:focus {
  background: #fff;
  border-color: #185fa5;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.1);
}

.np-cats {
  flex: none;
  display: flex;
  gap: 6px;
  padding: 0 14px 8px;
  overflow-x: auto;
  scrollbar-width: none;
}

.np-cats::-webkit-scrollbar {
  display: none;
}

.np-cat {
  flex: none;
  height: 26px;
  padding: 0 10px;
  border: 1px solid #e6eaf0;
  border-radius: 7px;
  background: #fafbfc;
  color: #667085;
  cursor: pointer;
  font-size: 11.5px;
  white-space: nowrap;
}

.np-cat:hover {
  border-color: #c8d8e8;
  color: #185fa5;
}

.np-cat.active {
  border-color: #b9d7ef;
  background: #eaf3fb;
  color: #185fa5;
  font-weight: 600;
}

.np-body {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  padding: 0 8px 6px;
}

.np-group {
  margin-top: 2px;
}

.np-group-name {
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 8px 10px 4px;
  background: #fff;
  font-size: 11px;
  font-weight: 650;
  color: #98a2b3;
}

.pal-item {
  width: 100%;
  height: 38px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.pal-item:hover,
.pal-item.hover {
  background: #f4f7fa;
}

.pal-item .pi,
.dr-icon {
  flex: none;
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
}

.pal-item .pi {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  font-size: 12px;
}

.pal-label {
  flex: none;
  font-size: 13px;
  font-weight: 550;
  color: #1f2937;
  white-space: nowrap;
}

.pal-code {
  flex: 1 1 auto;
  min-width: 0;
  margin-left: 4px;
  overflow: hidden;
  color: #b3bdc9;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
  text-align: right;
  opacity: 0;
  transition: opacity 0.12s;
}

.pal-item:hover .pal-code,
.pal-item:focus-visible .pal-code {
  opacity: 1;
}

.pal-add {
  flex: none;
  width: 18px;
  height: 18px;
  border-radius: 5px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #98a2b3;
  font-size: 13px;
  line-height: 1;
  opacity: 0;
  transition: opacity 0.12s, background 0.12s;
}

.pal-item:hover .pal-add,
.pal-item:focus-visible .pal-add {
  opacity: 1;
}

.pal-add:hover {
  background: #e4edf5;
  color: #185fa5;
}

.np-foot {
  flex: none;
  min-height: 38px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  border-top: 1px solid #f0f2f5;
  background: #fcfdfe;
  color: #98a2b3;
  font-size: 11px;
  line-height: 1.4;
}

.np-foot b {
  flex: none;
  color: #475467;
  font-size: 11.5px;
  font-weight: 600;
}

.np-foot span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.np-empty {
  padding: 30px 12px;
  text-align: center;
  color: #98a2b3;
  font-size: 12px;
}

.studio-drawer {
  width: 404px;
  flex: none;
  height: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  background: #f6f8fb;
  border-left: 1px solid #e4e9f0;
  box-shadow: -12px 0 32px -24px rgba(16, 24, 40, 0.25);
  animation: drawer-in 0.18s ease;
}

@keyframes drawer-in {
  from {
    opacity: 0;
    transform: translateX(10px);
  }
  to {
    opacity: 1;
    transform: translateX(0);
  }
}

.dw-header {
  flex: none;
  background: #fff;
  border-bottom: 1px solid #e9edf3;
  padding: 14px 16px 0;
}

.dw-title-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.dr-icon {
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 16px;
}

.dw-heading {
  min-width: 0;
  flex: 1;
}

.dr-title-input {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  padding: 4px 7px;
  margin-left: -7px;
  font-size: 14.5px;
  font-weight: 650;
  color: #1f2937;
  outline: none;
  text-overflow: ellipsis;
}

.dr-title-input:hover:not(:disabled) {
  border-color: #e2e8f0;
  background: #fbfcfe;
}

.dr-title-input:focus {
  border-color: #185fa5;
  background: #fff;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.09);
}

.dr-title-input:disabled {
  color: #344054;
}

.dw-sub {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 3px 0 10px;
  min-width: 0;
}

.dw-type-chip {
  flex: none;
  padding: 1px 7px;
  border-radius: 5px;
  background: #eef4fa;
  color: #185fa5;
  font-size: 10px;
  font-weight: 600;
}

.dw-sub code {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #98a2b3;
  font-size: 10px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.dw-close {
  flex: none;
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #98a2b3;
  cursor: pointer;
  font-size: 12px;
}

.dw-close:hover {
  background: #f2f5f8;
  color: #344054;
}

.dw-tabs {
  display: flex;
  gap: 22px;
}

.dw-tab {
  position: relative;
  border: 0;
  background: transparent;
  padding: 9px 2px 11px;
  color: #667085;
  font-size: 12.5px;
  font-weight: 550;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.dw-tab.active {
  color: #185fa5;
  font-weight: 650;
}

.dw-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 2px;
  border-radius: 2px;
  background: #185fa5;
}

.dw-tab-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #98a2b3;
}

.dw-tab-dot.stt-success {
  background: #15805a;
}

.dw-tab-dot.stt-failed {
  background: #c0392b;
}

.dw-tab-dot.stt-running {
  background: #b7791f;
}

.dr-body {
  flex: 1;
  overflow-y: auto;
  padding: 12px 14px 18px;
}

.dw-config-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.d-card {
  background: #fff;
  border: 1px solid #e7ecf2;
  border-radius: 12px;
  padding: 13px 14px 4px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.03);
}

.d-card-hd {
  margin-bottom: 11px;
}

.d-card-hd b {
  display: block;
  font-size: 12.5px;
  color: #1f2937;
  font-weight: 650;
}

.d-card-hd span {
  display: block;
  margin-top: 3px;
  font-size: 10.5px;
  line-height: 1.5;
  color: #98a2b3;
}

.d-sub-title {
  margin: 13px 0 4px;
  font-size: 11.5px;
  font-weight: 650;
  color: #344054;
}

.d-help {
  margin: 0 0 9px;
  font-size: 11px;
  line-height: 1.7;
  color: #667085;
}

.d-empty-line {
  margin: 4px 0 10px;
  padding: 9px 10px;
  border: 1px dashed #dbe3ec;
  border-radius: 9px;
  background: #fafbfd;
  color: #98a2b3;
  font-size: 11px;
  line-height: 1.65;
}

.branch-card {
  position: relative;
  padding: 9px;
  margin-bottom: 8px;
  border: 1px solid #e4eaf1;
  border-radius: 10px;
  background: #f8fafc;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.branch-target {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: #344054;
  min-width: 0;
}

.branch-target span:last-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.branch-arrow {
  color: #185fa5;
}

.branch-card input {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d8e0e9;
  border-radius: 8px;
  padding: 7px 9px;
  font-size: 11.5px;
  color: #1f2937;
  background: #fff;
  font-family: inherit;
  outline: none;
}

.branch-card input:focus {
  border-color: #185fa5;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.08);
}

.branch-mapping {
  align-self: flex-end;
  color: #185fa5;
  cursor: pointer;
  font-size: 11px;
}

.var-block {
  padding: 4px 0 10px;
}

.var-label {
  display: block;
  margin-bottom: 7px;
  font-size: 11px;
  font-weight: 600;
  color: #667085;
}

.var-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.var-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  max-width: 100%;
  padding: 3px 8px 3px 5px;
  border-radius: 7px;
  font-size: 10.5px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  border: 1px solid;
}

.var-chip i {
  font-style: normal;
  font-size: 9px;
  font-weight: 700;
  opacity: 0.72;
}

.var-chip.in {
  color: #175c86;
  background: #f0f8fb;
  border-color: #d7ebf2;
}

.var-chip.out {
  color: #5b3f99;
  background: #f6f2fd;
  border-color: #e5dbf6;
}

.var-empty {
  font-size: 11px;
  color: #98a2b3;
  line-height: 1.6;
}

.output-block {
  border-top: 1px dashed #edf1f5;
  padding-top: 10px;
}

.dr-foot {
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 14px;
  border-top: 1px solid #e7ecf2;
  background: #fff;
}

.save-hint {
  flex: 1;
  min-width: 0;
  font-size: 10.5px;
  color: #98a2b3;
  line-height: 1.5;
}

.dr-delete {
  color: #c0392b;
  border-color: #f0d4d1;
  flex: none;
}

.insp-save {
  flex: none;
  min-width: 104px;
}

.insp-x {
  color: #98a2b3;
  cursor: pointer;
  font-style: normal;
  font-size: 12px;
  padding: 4px;
}

.insp-x:hover {
  color: #185fa5;
}

.insp-sec {
  font-size: 11.5px;
  color: #667085;
  font-weight: 650;
  margin: 15px 0 9px;
  display: flex;
  align-items: center;
  gap: 7px;
}

.insp-sec::before {
  content: '';
  width: 3px;
  height: 12px;
  border-radius: 2px;
  background: #185fa5;
}

.insp-hint {
  font-size: 11.5px;
  color: #667085;
  line-height: 1.75;
  background: #f8fafc;
  border: 1px solid #edf1f5;
  border-radius: 8px;
  padding: 8px 10px;
  margin: 0 0 10px;
}

.field {
  margin-bottom: 11px;
}

.field.last-field {
  margin-bottom: 10px;
}

.field label {
  display: block;
  font-size: 11.5px;
  font-weight: 550;
  color: #475467;
  margin-bottom: 6px;
}

.field input,
.field select,
.field textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d5dee8;
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 12px;
  color: #1f2937;
  background: #fff;
  font-family: inherit;
  outline: none;
  transition: border-color 0.14s, box-shadow 0.14s;
}

.field textarea {
  resize: vertical;
  line-height: 1.6;
}

.field input:focus,
.field select:focus,
.field textarea:focus {
  border-color: #185fa5;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.09);
}

.field input:disabled,
.field select:disabled,
.field textarea:disabled {
  background: #f4f6f8;
  color: #98a2b3;
}

.field .chk {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12px;
  color: #344054;
  margin-bottom: 6px;
  cursor: pointer;
}

.field .chk input {
  width: auto;
  flex: none;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 10px;
}

.http-method-url {
  grid-template-columns: 92px 1fr;
}

.binding-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 10px;
}

.binding-row {
  display: grid;
  grid-template-columns: minmax(72px, 1fr) 12px minmax(72px, 1fr) minmax(72px, 1fr) 24px;
  gap: 5px;
  align-items: center;
}

.binding-row input {
  min-width: 0;
  padding: 7px 8px;
  font-size: 12px;
}

.binding-arrow {
  color: #98a2b3;
  text-align: center;
}

.binding-remove {
  width: 24px;
  height: 24px;
  border: 1px solid #e4e7ec;
  border-radius: 6px;
  background: #fff;
  color: #98a2b3;
  cursor: pointer;
  line-height: 1;
}

.binding-remove:hover:not(:disabled) {
  border-color: #f0a9a9;
  background: #fff5f5;
  color: #c0392b;
}

.binding-add {
  width: 100%;
  justify-content: center;
  margin-bottom: 10px;
  border-style: dashed;
}

.map-link {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11.5px;
  color: #344054;
  padding: 7px 9px;
  background: #f8fafc;
  border: 1px solid #edf1f5;
  border-radius: 8px;
  margin-bottom: 6px;
}

.map-from {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.map-count {
  flex: none;
  color: #98a2b3;
  font-size: 10.5px;
}

.map-link a {
  color: #185fa5;
  cursor: pointer;
  flex: none;
}

.bp-row {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px;
  margin: 2px 0 12px;
  border: 1px solid #e4eaf1;
  border-radius: 10px;
  background: #f8fafc;
  cursor: pointer;
  text-align: left;
}

.bp-row:hover {
  border-color: #cfdbe7;
  background: #f4f8fb;
}

.bp-row.active {
  border-color: #efc7c3;
  background: #fdf4f3;
}

.bp-row-left {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
}

.bp-flag {
  color: #c0392b;
  font-size: 9px;
  line-height: 18px;
}

.bp-row-left b {
  display: block;
  font-size: 12px;
  color: #344054;
}

.bp-row-left small {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  line-height: 1.5;
  color: #98a2b3;
}

.switch-ui {
  flex: none;
  width: 32px;
  height: 18px;
  border-radius: 999px;
  background: #d4dce6;
  position: relative;
  transition: background 0.16s;
}

.switch-ui i {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.25);
  transition: left 0.16s;
}

.switch-ui.on {
  background: #c0392b;
}

.switch-ui.on i {
  left: 16px;
}

.dw-run-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.run-summary-card {
  padding-bottom: 13px;
}

.run-status-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 11.5px;
  color: #667085;
}

.run-status-tag {
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11px;
  background: #f2f4f7;
  color: #475467;
}

.run-status-tag.stt-success {
  background: #e9f7f1;
  color: #15805a;
}

.run-status-tag.stt-failed {
  background: #fdeceb;
  color: #c0392b;
}

.run-status-tag.stt-running {
  background: #fdf3e3;
  color: #b7791f;
}

.run-time {
  margin-top: 9px;
  font-size: 10.5px;
  color: #98a2b3;
}

.run-error {
  margin-top: 9px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #fdeceb;
  color: #a52a1e;
  font-size: 11.5px;
  line-height: 1.6;
  word-break: break-word;
}

.run-json {
  margin: 0 0 11px;
  padding: 9px 10px;
  max-height: 260px;
  overflow: auto;
  border-radius: 8px;
  background: #0f172a;
  color: #d7e3f4;
  font-size: 10.5px;
  line-height: 1.6;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  white-space: pre-wrap;
  word-break: break-word;
}

.run-logs {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-bottom: 10px;
}

.run-log {
  display: grid;
  grid-template-columns: 56px 44px 1fr;
  gap: 7px;
  font-size: 10.5px;
  line-height: 1.55;
}

.run-log-time {
  color: #98a2b3;
  font-variant-numeric: tabular-nums;
}

.run-log-level {
  color: #185fa5;
  font-weight: 700;
}

.run-log-msg {
  color: #475467;
  word-break: break-word;
}

.run-empty {
  margin-top: 54px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 24px;
  text-align: center;
}

.run-empty-icon {
  font-size: 34px;
  color: #b5c2d0;
}

.run-empty b {
  font-size: 13px;
  color: #475467;
}

.run-empty span {
  font-size: 11.5px;
  line-height: 1.8;
  color: #98a2b3;
}

.wf-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.34);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 3000;
}

.wf-modal {
  width: min(700px, 92vw);
  max-height: 84vh;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 24px 64px -16px rgba(16, 24, 40, 0.38);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.wf-modal-hd {
  display: flex;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #edf1f5;
  font-size: 14px;
  font-weight: 650;
  color: #1f2937;
}

.wf-modal-bd {
  padding: 16px 20px;
  overflow-y: auto;
}

.wf-modal-tip {
  font-size: 12px;
  color: #667085;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px solid #edf1f5;
  border-radius: 9px;
  padding: 9px 12px;
  margin-bottom: 12px;
}

.wf-edge-config {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 12px;
}

.map-sec {
  margin-top: 6px;
}

.wf-map-tb {
  width: 100%;
  border-collapse: collapse;
}

.wf-map-tb th {
  font-size: 11.5px;
  color: #667085;
  font-weight: 550;
  text-align: left;
  padding: 7px 8px;
  background: #f7f9fc;
  border-bottom: 1px solid #e7ecf2;
}

.wf-map-tb td {
  padding: 7px 8px;
  border-bottom: 1px solid #f1f4f8;
}

.wf-map-tb select {
  width: 100%;
  height: 31px;
  border: 1px solid #d5dee8;
  border-radius: 8px;
  padding: 0 8px;
  font-size: 12px;
  color: #1f2937;
  background: #fff;
}

.wf-map-tb .arrow {
  width: 40px;
  text-align: center;
  color: #98a2b3;
}

.wf-map-tb .op {
  width: 52px;
  text-align: center;
}

.wf-map-tb .op a,
.wf-modal-actions .danger-link {
  color: #c0392b;
  cursor: pointer;
  font-size: 12px;
}

.wf-map-tb .empty {
  text-align: center;
  color: #98a2b3;
  padding: 20px 0;
}

.wf-modal-actions {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-top: 12px;
}

.wf-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 13px 20px;
  border-top: 1px solid #edf1f5;
  background: #fbfcfe;
}

@media (max-width: 1180px) {
  .studio-drawer {
    position: absolute;
    top: 0;
    right: 0;
    bottom: 0;
    z-index: 30;
    box-shadow: -16px 0 40px -20px rgba(16, 24, 40, 0.35);
  }

  .wf-edge-config {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .studio-hint {
    display: none;
  }
}
</style>
