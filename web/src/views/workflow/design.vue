<template>
  <div>
    <template v-if="!current">
      <div class="wf-stats">
        <div v-for="stat in stats" :key="stat.key" class="wf-stat">
          <div class="si" :style="{ background: stat.bg, color: stat.color }">{{ stat.icon }}</div>
          <div class="sv-wrap">
            <div class="sv">{{ stat.value }}<small>个</small></div>
            <div class="sl">{{ stat.label }}</div>
          </div>
        </div>
      </div>

      <div class="card">
        <div class="ext-head" style="margin-bottom: 14px">
          <div>
            <div class="ext-title">流程列表</div>
          </div>
        </div>
        <div class="row-flex" style="display: flex; align-items: center; gap: 18px; margin-bottom: 14px">
          <button v-perm="'workflow:save'" class="btn primary small" @click="openCreate">＋ 新建流程</button>
          <button class="btn ghost small" title="流程编排已在 Dify 中维护" @click="openDify()">
            Dify 编排
          </button>
          <input v-model="keyword" class="wf-search" placeholder="搜索流程名称…" />
          <span class="wf-list-hint">共 {{ filtered.length }} 个流程</span>
        </div>
        <table>
          <thead>
            <tr>
              <th>流程名称</th>
              <th style="width: 70px">版本</th>
              <th style="width: 80px">状态</th>
              <th style="width: 64px">节点数</th>
              <th style="width: 110px">最近运行</th>
              <th style="width: 130px">更新时间</th>
              <th style="width: 180px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filtered" :key="item.id">
              <td>
                <b class="wf-name" @click="openFlow(item)">{{ item.name }}</b>
                <div class="wf-desc" :title="item.description || ''">{{ item.description || '—' }}</div>
              </td>
              <td>{{ item.version }}</td>
              <td>
                <span class="tag" :class="tagOfDict('workflow_status', item.status)">
                  {{ dictLabel(dicts, 'workflow_status', item.status) }}
                </span>
              </td>
              <td>{{ item.nodeCount }}</td>
              <td class="wf-time">{{ item.lastRunTime ? shortTime(item.lastRunTime) : '—' }}</td>
              <td class="wf-time" :title="item.updatedBy ? `最近更新：${item.updatedBy}` : ''">
                {{ shortTime(item.updateTime) }}
              </td>
              <td class="wf-ops">
                <a @click="openFlow(item)">{{ item.status === 'ENABLED' ? '查看' : '编排' }}</a>
                <template v-if="item.status !== 'ENABLED'">
                  <i>·</i>
                  <a v-perm="'workflow:publish'" @click="quickPublish(item)">启用</a>
                </template>
                <template v-else>
                  <i>·</i>
                  <a v-perm="'workflow:publish'" @click="askDisable(item)">停用</a>
                </template>
                <i>·</i>
                <a v-perm="'workflow:run'" @click="quickRun(item)">试运行</a>
              </td>
            </tr>
            <tr v-if="!filtered.length">
              <td colspan="7" class="wf-empty-row">未找到匹配的流程，点击「新建流程」创建</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <template v-else>
      <div class="card" style="padding-bottom: 0">
        <h3 class="wf-detail-hd">
          <span class="row-flex" style="gap: 8px; flex: 1">
            <button class="btn ghost small" title="返回流程列表" @click="backToList">←</button>
            <input
              v-model="current.name"
              class="wf-flow-name"
              title="流程名称（可编辑，保存草稿后生效）"
              :disabled="readonly"
              @change="dirty = true"
            />
            <span class="wf-save-state" :class="{ dirty }">{{ dirty ? '有未保存变更' : '已保存' }}</span>
            <span class="tag" :class="tagOfDict('workflow_status', current.status)">
              {{ dictLabel(dicts, 'workflow_status', current.status) }} {{ current.version }}
            </span>
            <span v-if="current.pipelineMode === 'STEP'" class="tag green">
              步骤编排 v{{ current.versionNo || 0 }}
            </span>
            <span v-if="readonly" class="tag gray">只读查看</span>
          </span>
          <span class="row-flex" style="gap: 8px">
            <button class="btn ghost small" @click="checkFlow">校验</button>
            <button class="btn ghost small" title="在 Dify 中编排该流程" @click="openDify(current.id)">
              Dify 编排
            </button>
            <button v-perm="'workflow:run'" class="btn ghost small" @click="openRun">▶ 试运行</button>
            <button v-perm="'workflow:run'" class="btn ghost small" @click="openDebug">⛯ 调试</button>
            <button
              v-perm="'workflow:save'"
              class="btn ghost small"
              :disabled="readonly"
              @click="saveDraft()"
            >
              保存草稿
            </button>
            <button
              v-if="current.status !== 'ENABLED'"
              v-perm="'workflow:publish'"
              class="btn primary small"
              @click="publish"
            >
              启用
            </button>
            <button
              v-else
              v-perm="'workflow:publish'"
              class="btn ghost small"
              style="color: #a32d2d"
              @click="askDisable(current)"
            >
              停用
            </button>
          </span>
        </h3>
      </div>

      <div class="card" style="padding: 0">
        <div class="wf-tabs">
          <div class="wf-tab" :class="{ active: tab === 'design' }" @click="tab = 'design'">流程编排</div>
          <div class="wf-tab" :class="{ active: tab === 'steps' }" @click="openStepsTab">
            步骤编排
          </div>
          <div class="wf-tab" :class="{ active: tab === 'trace' }" @click="openTraceTab">
            执行追踪与审计
          </div>
          <div class="wf-tab" :class="{ active: tab === 'config' }" @click="openConfigTab">
            模型与置信度配置
          </div>
        </div>

        <div v-show="tab === 'design'">
          <WorkflowCanvas
            :key="canvasKey"
            v-model="definition"
            :readonly="readonly"
            :dicts="dicts"
            :workflows="workflowOptions"
            :trace="traceNodes"
            :breakpoints="debugBreakpoints"
            :paused-node-id="debugSession?.pendingNodeId || ''"
            @change="dirty = true"
            @select="onCanvasSelect"
            @toggle-breakpoint="toggleBreakpoint"
          />
        </div>

        <div v-show="tab === 'steps'">
          <WorkflowStepEditor
            v-if="current && tab === 'steps'"
            :workflow-id="current.id"
            :readonly="readonly"
            @changed="onStepConfigChanged"
          />
        </div>

        <div v-show="tab === 'trace'" class="wf-trace">
          <div class="wf-trace-head">
            <div>
              <div class="ext-title">运行记录</div>
            </div>
            <button class="btn ghost small" @click="loadRuns">刷新</button>
          </div>

          <table>
            <thead>
              <tr>
                <th style="width: 190px">运行编号</th>
                <th style="width: 64px">版本</th>
                <th style="width: 80px">状态</th>
                <th style="width: 64px">节点数</th>
                <th style="width: 80px">耗时</th>
                <th style="width: 90px">执行人</th>
                <th style="width: 130px">开始时间</th>
                <th style="width: 90px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="run in runs" :key="run.id">
                <td>{{ run.runNo }}</td>
                <td>{{ run.workflowVersion || '—' }}</td>
                <td>
                  <span class="tag" :class="tagOfDict('workflow_run_status', run.status)">
                    {{ dictLabel(dicts, 'workflow_run_status', run.status) }}
                  </span>
                </td>
                <td>{{ run.nodeCount ?? '—' }}</td>
                <td>{{ formatDuration(run.durationMs) }}</td>
                <td>{{ run.operator || '—' }}</td>
                <td>{{ shortTime(run.startTime) }}</td>
                <td>
                  <a v-if="run.paused" @click="resumeFromRun(run)">继续调试</a>
                  <a v-else @click="showTrace(run)">节点追踪</a>
                </td>
              </tr>
              <tr v-if="!runs.length">
                <td colspan="8" class="wf-empty-row">暂无运行记录，点击右上角「试运行」执行一次</td>
              </tr>
            </tbody>
          </table>

          <div v-if="traceRun" class="wf-trace-detail">
            <div class="wf-trace-sum">
              <b>{{ traceRun.runNo }}</b>
              <span class="tag" :class="tagOfDict('workflow_run_status', traceRun.status)">
                {{ dictLabel(dicts, 'workflow_run_status', traceRun.status) }}
              </span>
              <span>耗时 {{ formatDuration(traceRun.durationMs) }}</span>
              <span>触发方式 {{ dictLabel(dicts, 'workflow_trigger_type', traceRun.triggerType) || '—' }}</span>
              <span>开始 {{ shortTime(traceRun.startTime) }}</span>
              <a class="wf-trace-close" @click="traceRun = null">收起</a>
            </div>
            <div v-if="traceRun.error" class="wf-trace-error">{{ traceRun.error }}</div>

            <div class="wf-trace-stats">
              <div class="tstat ok"><i></i>成功 <b>{{ traceSummary.success }}</b></div>
              <div class="tstat fail"><i></i>失败 <b>{{ traceSummary.failed }}</b></div>
              <div class="tstat skip"><i></i>跳过 <b>{{ traceSummary.skipped }}</b></div>
              <div class="tstat total">共 <b>{{ traceSummary.total }}</b> 个节点</div>
              <div class="wf-trace-progress">
                <i class="ok" :style="{ width: percent(traceSummary.success) }"></i>
                <i class="fail" :style="{ width: percent(traceSummary.failed) }"></i>
                <i class="skip" :style="{ width: percent(traceSummary.skipped) }"></i>
              </div>
            </div>

            <div class="wf-trace-sec">状态流</div>
            <div class="wf-flow">
              <template v-for="(node, index) in traceRun.trace" :key="node.nodeId">
                <div
                  class="wf-flow-step"
                  :class="[`st-${(node.status || '').toLowerCase()}`, { active: traceSelectedId === node.nodeId }]"
                  @click="selectTraceNode(node)"
                >
                  <div class="fs-top">
                    <span class="fs-idx">{{ index + 1 }}</span>
                    <b>{{ node.nodeName || node.nodeId }}</b>
                  </div>
                  <div class="fs-meta">
                    {{ dictLabel(dicts, 'workflow_node_status', node.status) }} ·
                    {{ formatDuration(node.durationMs) }}
                  </div>
                </div>
                <span v-if="index < traceRun.trace.length - 1" class="wf-flow-arrow">→</span>
              </template>
              <span v-if="!traceRun.trace.length" class="wf-empty-row">该次运行未产生节点追踪</span>
            </div>

            <div class="wf-trace-sec">节点明细</div>
            <div class="wf-trace-body">
              <div class="wf-trace-list">
                <div
                  v-for="node in traceRun.trace"
                  :key="node.nodeId"
                  class="wf-tl-row"
                  :class="{ active: traceSelectedId === node.nodeId }"
                  @click="selectTraceNode(node)"
                >
                  <span class="wf-tl-dot" :class="`st-${(node.status || '').toLowerCase()}`"></span>
                  <span class="wf-tl-name" :title="node.nodeName || node.nodeId">
                    {{ node.nodeName || node.nodeId }}
                  </span>
                  <span class="tag" :class="tagOfDict('workflow_node_status', node.status)">
                    {{ dictLabel(dicts, 'workflow_node_status', node.status) }}
                  </span>
                  <span class="wf-tl-ms">{{ formatDuration(node.durationMs) }}</span>
                  <span v-if="node.attempts > 1" class="wf-tl-ms">×{{ node.attempts }}</span>
                </div>
                <div v-if="!traceRun.trace.length" class="wf-empty-row">暂无节点</div>
              </div>

              <div class="wf-trace-panel">
                <template v-if="selectedTraceNode">
                  <div class="tn-hd">
                    <b>{{ selectedTraceNode.nodeName || selectedTraceNode.nodeId }}</b>
                    <span class="tag gray">{{ nodeTypeLabel(selectedTraceNode.nodeType) }}</span>
                    <span class="tag" :class="tagOfDict('workflow_node_status', selectedTraceNode.status)">
                      {{ dictLabel(dicts, 'workflow_node_status', selectedTraceNode.status) }}
                    </span>
                    <span class="tn-ms">{{ formatDuration(selectedTraceNode.durationMs) }}</span>
                    <span v-if="selectedTraceNode.attempts > 1" class="tn-ms">
                      尝试 {{ selectedTraceNode.attempts }} 次
                    </span>
                  </div>
                  <div class="wf-trace-meta">
                    开始偏移 {{ traceOffset(selectedTraceNode) }} · 状态码 {{ selectedTraceNode.status }}
                  </div>
                  <div v-if="selectedTraceNode.error" class="wf-trace-error">
                    {{ selectedTraceNode.error }}
                  </div>
                  <div class="wf-trace-tabs">
                    <span
                      v-for="item in traceTabs"
                      :key="item.key"
                      class="wf-trace-tab"
                      :class="{ active: traceTab === item.key }"
                      @click="traceTab = item.key"
                    >
                      {{ item.label }}<em v-if="item.key === 'logs'">{{ selectedTraceNode.logs?.length || 0 }}</em>
                    </span>
                  </div>
                  <div v-if="traceTab === 'input'" class="wf-trace-pane">
                    <pre class="wf-json">{{ pretty(selectedTraceNode.input) }}</pre>
                  </div>
                  <div v-else-if="traceTab === 'output'" class="wf-trace-pane">
                    <pre class="wf-json">{{ pretty(selectedTraceNode.output) }}</pre>
                  </div>
                  <div v-else class="wf-trace-pane wf-logs">
                    <div
                      v-for="(log, index) in selectedTraceNode.logs || []"
                      :key="index"
                      class="wf-log"
                      :class="`lv-${(log.level || 'info').toLowerCase()}`"
                    >
                      <span class="wf-log-time">{{ logTime(log.epochMs, traceStart) }}</span>
                      <span class="wf-log-level">{{ log.level }}</span>
                      <span class="wf-log-msg">{{ log.message }}</span>
                    </div>
                    <div v-if="!selectedTraceNode.logs?.length" class="wf-empty-row">
                      该节点暂无日志（历史运行可能未记录）
                    </div>
                  </div>
                </template>
                <div v-else class="wf-empty-row">点击左侧节点查看输入、输出与执行日志</div>
              </div>
            </div>

            <WorkflowStepTrace :run-id="traceRun.id" />
          </div>
        </div>

        <div v-show="tab === 'config'" class="wf-cfg">
          <div class="wf-cfg-grid">
            <div>
              <div class="ext-head" style="margin-bottom: 12px">
                <div>
                  <div class="ext-title">知识库列表</div>
                </div>
              </div>
              <table>
                <thead>
                  <tr>
                    <th>知识库名称</th>
                    <th style="width: 62px">文件数</th>
                    <th style="width: 62px">片段数</th>
                    <th style="width: 70px">状态</th>
                    <th style="width: 108px">更新时间</th>
                    <th style="width: 118px">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="lib in cfg.kbLibs" :key="lib.id">
                    <td>{{ lib.name }}</td>
                    <td>{{ lib.fileCount || 0 }}</td>
                    <td>{{ (lib.chunkCount || 0).toLocaleString() }}</td>
                    <td>
                      <span class="tag" :class="lib.status === 'ENABLED' ? 'green' : 'gray'">
                        {{ lib.status === 'ENABLED' ? '启用' : '停用' }}
                      </span>
                    </td>
                    <td>{{ shortTime(lib.updateTime) }}</td>
                    <td class="wf-kb-ops">
                      <a @click="gotoKb(lib.id)">查看文件</a><i>·</i><a @click="openKbTest(lib)">检索测试</a>
                    </td>
                  </tr>
                  <tr v-if="!cfg.kbLibs.length">
                    <td colspan="6" class="wf-empty-row">{{ cfg.kbNote }}</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div>
              <div class="ext-head" style="margin-bottom: 12px">
                <div>
                  <div class="ext-title">模型与检索配置</div>
                </div>
              </div>
              <div class="field">
                <label>文档解析服务</label>
                <input :value="cfg.parseText" readonly style="background: #f7f9fc; color: #4b5563" />
              </div>
              <div class="field">
                <label>小模型（分类 / 敏感词 / 多模态）</label>
                <input :value="cfg.modelText" readonly style="background: #f7f9fc; color: #4b5563" />
              </div>
              <div class="form-grid">
                <div class="field">
                  <label>向量模型</label>
                  <input :value="cfg.vectorText" readonly style="background: #f7f9fc; color: #4b5563" />
                </div>
                <div class="field">
                  <label>检索策略</label>
                  <input
                    value="语义 + 关键词混合检索（未接入向量服务时回落关键词检索）"
                    readonly
                    style="background: #f7f9fc; color: #4b5563"
                  />
                </div>
              </div>
              <div class="field">
                <label>配置入口</label>
                <a style="font-size: 12.5px" @click="gotoAiConfig">
                  前往「AI 服务配置」维护地址、密钥与模型参数
                </a>
              </div>
            </div>
          </div>

          <div class="cw-panel">
            <div class="cw-head">
              <div class="ext-title">置信度策略</div>
              <div class="cw-sum" :class="{ bad: !weightsValid }">权重合计 {{ weightSumText }}</div>
            </div>
            <div class="cw-grid">
              <div v-for="item in weightDefs" :key="item.key" class="cw-card">
                <div class="cw-h"><span class="cw-dot" :class="item.color"></span>{{ item.label }}</div>
                <div class="cw-in">
                  <input v-model="weights[item.key]" />
                  <span class="cw-unit">0~1</span>
                </div>
                <div class="cw-d">{{ item.desc }}</div>
              </div>
            </div>
            <div class="cw-bar">
              <i v-for="(seg, index) in barSegments" :key="index" :class="seg.color" :style="{ width: seg.width }">
                <b v-if="seg.pct >= 8">{{ seg.pct }}%</b>
              </i>
            </div>
            <div class="cw-foot">
              <span v-if="!weightsValid" class="cw-warn">权重合计须等于 1.00</span>
              <span v-else-if="!weightsReady" class="cw-warn">未找到权重参数，请先在参数配置中初始化 ai.confidence.weight_*</span>
              <button
                v-perm="'system:param:update'"
                class="btn primary small"
                :disabled="!weightsValid || !weightsReady || savingWeights"
                @click="saveWeights"
              >
                {{ savingWeights ? '保存中…' : '保存策略' }}
              </button>
            </div>
          </div>

          <div class="ext-head" style="margin: 20px 0 10px">
            <div>
              <div class="ext-title">置信度阈值</div>
            </div>
          </div>
          <table>
            <thead>
              <tr>
                <th style="width: 240px">参数键</th>
                <th>说明</th>
                <th style="width: 110px">当前值</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in cfg.thresholds" :key="row.key">
                <td>{{ row.key }}</td>
                <td>{{ row.name || '—' }}</td>
                <td>{{ row.value }}</td>
              </tr>
              <tr v-if="!cfg.thresholds.length">
                <td colspan="3" class="wf-empty-row">{{ cfg.paramNote }}</td>
              </tr>
            </tbody>
          </table>

          <div class="ext-head" style="margin: 20px 0 12px">
            <div>
              <div class="ext-title">审核结果输出规范</div>
            </div>
          </div>
          <pre class="wf-schema">{
  "rule_id": "R-2026-025",
  "conclusion": "pass | fail | insufficient",
  "risk_level": "low | medium | high",
  "basis": [{ "type": "policy | material | data", "ref": "文件+页码+段落", "quote": "政策原文" }],
  "analysis": "分析过程简述（≤200 字）",
  "suggestions": ["建议人工复核要点"],
  "confidence": 0.0
}</pre>
        </div>

        <!-- 知识库检索测试 -->
        <div v-if="kbTest.show" class="modal-mask" @click.self="kbTest.show = false">
          <div class="modal" style="width: 720px">
            <div class="modal-head">
              检索测试 · {{ kbTest.libName }}
              <span class="x" @click="kbTest.show = false">✕</span>
            </div>
            <div class="modal-body">
              <div class="kb-test-row">
                <input
                  v-model="kbTest.query"
                  class="search"
                  style="flex: 1"
                  placeholder="输入测试问题，如：本息覆盖倍数的监管要求是多少？"
                  @keydown.enter="runKbTest"
                />
                <button class="btn primary small" :disabled="kbTest.loading" @click="runKbTest">
                  {{ kbTest.loading ? '检索中…' : '检索' }}
                </button>
              </div>
              <table style="margin-top: 12px">
                <thead>
                  <tr>
                    <th>命中片段</th>
                    <th style="width: 210px">来源</th>
                    <th style="width: 64px">得分</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(row, index) in kbTest.rows" :key="index">
                    <td class="kb-test-snippet">{{ row.content }}</td>
                    <td>
                      {{ row.docName || '—' }}
                      <div class="kb-test-src">
                        {{ [row.section, row.pageNo ? `P${row.pageNo}` : ''].filter(Boolean).join(' · ') || '—' }}
                      </div>
                    </td>
                    <td>{{ row.score == null ? '—' : Number(row.score).toFixed(2) }}</td>
                  </tr>
                  <tr v-if="kbTest.loading">
                    <td colspan="3" class="wf-empty-row">检索中…</td>
                  </tr>
                  <tr v-else-if="!kbTest.rows.length">
                    <td colspan="3" class="wf-empty-row">
                      {{ kbTest.searched ? '未命中片段，可换关键词或确认知识库已启用并完成索引' : '输入问题后点击检索' }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="modal-foot">
              <button class="btn ghost small" @click="kbTest.show = false">关闭</button>
            </div>
          </div>
        </div>
      </div>
    </template>

    <!-- 节点调试抽屉 -->
    <div v-if="debugOpen && current" class="wf-debug-drawer">
      <div class="dbg-hd">
        <b>节点调试</b>
        <span v-if="debugSession" class="tag" :class="tagOfDict('workflow_run_status', debugSession.status)">
          {{ dictLabel(dicts, 'workflow_run_status', debugSession.status) }}
        </span>
        <span v-else class="tag gray">未开始</span>
        <i class="wf-x" @click="debugOpen = false">✕</i>
      </div>
      <div class="dbg-bd">
        <div class="dbg-sec">断点（{{ debugBreakpoints.length }}）</div>
        <div class="dbg-bps">
          <span
            v-for="id in debugBreakpoints"
            :key="id"
            class="dbg-bp"
            title="点击移除断点"
            @click="toggleBreakpoint(id)"
          >
            {{ nodeName(id) }} ✕
          </span>
          <span v-if="!debugBreakpoints.length" class="dbg-empty">
            在画布中选中节点，点击右侧检查器的「设为断点」
          </span>
        </div>

        <div class="dbg-sec">样例入参</div>
        <textarea v-model="debugSample" class="dbg-ta" rows="5" spellcheck="false"></textarea>
        <div class="dbg-actions">
          <button class="btn ghost small" @click="saveSample">保存样例</button>
          <button class="btn ghost small" @click="loadSample">载入样例</button>
          <button class="btn ghost small" @click="fillLastRunInput">用上次入参</button>
        </div>
        <div class="dbg-actions">
          <button class="btn primary small" :disabled="debugRunning" @click="startDebugRun">
            {{ debugRunning ? '执行中…' : '开始调试' }}
          </button>
          <button
            v-if="debugSession?.paused"
            class="btn primary small"
            :disabled="debugRunning"
            @click="resumeDebug"
          >
            继续执行
          </button>
          <button class="btn ghost small" @click="debugSession = null; debugNodeResult = null">清空结果</button>
        </div>
        <div v-if="debugSession?.paused" class="dbg-paused">
          ⏸ 已暂停在「{{ nodeName(debugSession.pendingNodeId) }}」之前，该节点尚未执行；查看追踪后可继续。
        </div>

        <div class="dbg-sec">单节点执行</div>
        <div class="dbg-node-line">
          当前节点：<b>{{ debugSelectedId ? nodeName(debugSelectedId) : '未选择（请在画布中点击节点）' }}</b>
        </div>
        <textarea
          v-model="debugNodeInput"
          class="dbg-ta"
          rows="4"
          spellcheck="false"
          placeholder="节点模拟入参 JSON"
        ></textarea>
        <div class="dbg-actions">
          <button class="btn ghost small" :disabled="debugNodeRunning" @click="runDebugNode">
            {{ debugNodeRunning ? '执行中…' : '执行当前节点' }}
          </button>
        </div>
        <div v-if="debugNodeResult" class="dbg-node-result">
          <div class="tn-hd">
            <b>{{ nodeName(debugNodeResult.trace.nodeId) }}</b>
            <span class="tag" :class="tagOfDict('workflow_node_status', debugNodeResult.trace.status)">
              {{ dictLabel(dicts, 'workflow_node_status', debugNodeResult.trace.status) }}
            </span>
            <span class="tn-ms">{{ formatDuration(debugNodeResult.trace.durationMs) }}</span>
          </div>
          <div v-if="debugNodeResult.trace.error" class="wf-trace-error">{{ debugNodeResult.trace.error }}</div>
          <div v-if="debugNodeResult.routedEdges.length" class="dbg-routes">
            命中出线：{{ debugNodeResult.routedEdges.join('、') }}
          </div>
          <pre>{{ pretty(debugNodeResult.output) }}</pre>
        </div>

        <div class="dbg-sec">运行追踪（{{ debugSession?.trace?.length || 0 }} 个节点）</div>
        <div v-if="!debugSession" class="dbg-empty">尚未开始调试运行</div>
        <div v-for="item in debugSession?.trace || []" :key="item.nodeId" class="dbg-trace">
          <div class="tn-hd">
            <b>{{ item.nodeName || nodeName(item.nodeId) }}</b>
            <span class="tag" :class="tagOfDict('workflow_node_status', item.status)">
              {{ dictLabel(dicts, 'workflow_node_status', item.status) }}
            </span>
            <span class="tn-ms">{{ formatDuration(item.durationMs) }}</span>
          </div>
          <div v-if="item.error" class="wf-trace-error">{{ item.error }}</div>
          <details>
            <summary>输入 / 输出</summary>
            <div class="tn-io">
              <div>
                <span class="tn-lb">输入</span>
                <pre>{{ pretty(item.input) }}</pre>
              </div>
              <div>
                <span class="tn-lb">输出</span>
                <pre>{{ pretty(item.output) }}</pre>
              </div>
            </div>
          </details>
        </div>
      </div>
    </div>

    <!-- 新建流程 -->
    <div v-if="createState.open" class="wf-mask" @click.self="createState.open = false">
      <div class="wf-modal" style="width: 560px">
        <div class="wf-modal-hd">
          <span>新建流程</span>
          <i class="wf-x" @click="createState.open = false">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div class="field">
            <label>流程名称 <span style="color: #a32d2d">*</span></label>
            <input v-model="createState.name" placeholder="例如：第五批专项债合规评审流程" />
          </div>
          <div class="field">
            <label>流程说明</label>
            <textarea v-model="createState.description" rows="2" placeholder="简述该流程的适用场景与评审目标（选填）"></textarea>
          </div>
          <div class="field">
            <label>初始化方式</label>
            <select v-model="createState.mode">
              <option value="blank">空白画布 · 数据接入 → 结果输出</option>
              <option v-for="item in list" :key="item.id" :value="String(item.id)">
                复制现有流程 · {{ item.name }}（{{ item.nodeCount }} 节点）
              </option>
            </select>
          </div>
          <div class="wf-modal-tip">
            创建后进入流程详情：从左侧节点库点击或拖拽添加节点，开启「连线模式」建立执行链路并配置参数映射，最后「保存草稿」或「启用」生效。
          </div>
        </div>
        <div class="wf-modal-ft">
          <button class="btn ghost small" @click="createState.open = false">取消</button>
          <button class="btn primary small" :disabled="creating" @click="submitCreate">
            {{ creating ? '创建中…' : '创建并进入编排' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 试运行 -->
    <div v-if="runState.open" class="wf-mask" @click.self="runState.open = false">
      <div class="wf-modal" style="width: 560px">
        <div class="wf-modal-hd">
          <span>试运行 — {{ current?.name }}</span>
          <i class="wf-x" @click="runState.open = false">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div class="wf-modal-tip">
            试运行使用当前已保存的流程定义执行一次，节点级输入输出与耗时会写入运行记录，可在「执行追踪与审计」查看。
          </div>
          <div class="field">
            <label>运行入参（JSON）</label>
            <textarea v-model="runState.input" rows="6" spellcheck="false" placeholder='{ "projectCode": "CZB-2026-0312" }'></textarea>
          </div>
          <div v-if="runState.running" class="wf-modal-tip">
            已提交后台执行（运行记录 #{{ runState.runId }}），结束后自动展示节点追踪；也可关闭窗口，稍后在运行记录查看结果。
          </div>
        </div>
        <div class="wf-modal-ft">
          <button class="btn ghost small" @click="runState.open = false">关闭</button>
          <button v-if="runState.running" class="btn ghost small" @click="cancelRunExecution">取消执行</button>
          <button v-else class="btn primary small" @click="submitRun">开始试运行</button>
        </div>
      </div>
    </div>

    <!-- 校验问题 -->
    <div v-if="issueState.open" class="wf-mask" @click.self="issueState.open = false">
      <div class="wf-modal" style="width: 640px">
        <div class="wf-modal-hd">
          <span>DSL 校验问题（{{ issueState.list.length }} 项）</span>
          <i class="wf-x" @click="issueState.open = false">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div v-if="!issueState.list.length" class="wf-empty-row">校验通过，未发现问题</div>
          <div v-for="(issue, index) in issueState.list" :key="`${issue.code}-${index}`" class="wf-issue">
            <span class="wf-issue-code">{{ issue.level === 'ERROR' ? '阻断' : '提示' }}</span>
            <div>
              <div class="wf-issue-msg">{{ issue.message }}</div>
              <div class="wf-issue-meta">{{ issue.code }}<template v-if="issue.nodeId"> · 节点 {{ issue.nodeId }}</template></div>
            </div>
          </div>
        </div>
        <div class="wf-modal-ft">
          <button class="btn primary small" @click="issueState.open = false">知道了</button>
        </div>
      </div>
    </div>

    <!-- 确认 -->
    <div v-if="confirmState.open" class="wf-mask" @click.self="confirmState.open = false">
      <div class="wf-modal" style="width: 460px">
        <div class="wf-modal-hd">
          <span>{{ confirmState.title }}</span>
          <i class="wf-x" @click="confirmState.open = false">✕</i>
        </div>
        <div class="wf-modal-bd">
          <div class="wf-confirm-text">{{ confirmState.message }}</div>
        </div>
        <div class="wf-modal-ft">
          <button class="btn ghost small" @click="confirmState.open = false">取消</button>
          <button class="btn primary small" @click="runConfirm">确定</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchDicts, fetchParams, updateParam } from '@/api/system'
import { fetchKbLibs, searchKb } from '@/api/kb'
import { fetchAiServices } from '@/api/ai'
import {
  cancelWorkflowRun,
  createWorkflow,
  debugWorkflowNode,
  debugWorkflowRun,
  disableWorkflow,
  fetchWorkflow,
  fetchWorkflowRun,
  fetchWorkflowRuns,
  fetchWorkflows,
  publishWorkflow,
  resumeWorkflowDebug,
  saveWorkflow,
  submitWorkflowRun,
  validateWorkflow,
  type WorkflowDebugNodeResult,
  type WorkflowDefinition,
  type WorkflowItem,
  type WorkflowIssue,
  type WorkflowRun,
  type WorkflowSaveRequest,
  type WorkflowValidation,
  type NodeTrace
} from '@/api/workflow'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import WorkflowCanvas from './WorkflowCanvas.vue'
import WorkflowStepEditor from './WorkflowStepEditor.vue'
import WorkflowStepTrace from './WorkflowStepTrace.vue'
import { localCheck, minimalDefinition, normalizeDefinition } from './workflowCanvas'

const DICT_TYPES = [
  'workflow_status',
  'workflow_fail_strategy',
  'workflow_run_status',
  'workflow_trigger_type',
  'workflow_node_type',
  'workflow_cond_mode',
  'workflow_node_status'
]

/** 异步试运行轮询间隔（毫秒） */
const RUN_POLL_INTERVAL_MS = 800

const dicts = ref<DictMap>({})
const list = ref<WorkflowItem[]>([])
const keyword = ref('')
const current = ref<WorkflowItem | null>(null)
const definition = ref<WorkflowDefinition>(normalizeDefinition())
const canvasKey = ref(0)
const tab = ref<'design' | 'steps' | 'trace' | 'config'>('design')
const router = useRouter()

const CONFIDENCE_PREFIX = 'ai.confidence.'
const cfg = reactive({
  loaded: false,
  loading: false,
  kbLibs: [] as any[],
  kbNote: '读取知识库…',
  thresholds: [] as { key: string; name: string; value: string }[],
  paramNote: '读取系统参数…',
  parseText: '—',
  modelText: '—',
  vectorText: '—'
})

/** 置信度策略三项权重：键与说明对齐原型，值来自 ai.confidence.weight_* 参数 */
const weightDefs = [
  { key: 'model', label: '模型自评权重', desc: 'AI 输出结论时自报的把握程度', color: 'c1' },
  { key: 'consistency', label: '原文一致性权重', desc: '结论与材料原文、政策条款的语义一致性', color: 'c2' },
  { key: 'format', label: '格式与规则校验权重', desc: '格式规范、印章、字段规则等确定性校验通过率', color: 'c3' }
] as const
const weights = reactive<Record<string, string>>({ model: '', consistency: '', format: '' })
const weightParamIds = reactive<Record<string, number | null>>({ model: null, consistency: null, format: null })
const savingWeights = ref(false)

const weightValues = computed(() =>
  weightDefs.map((item) => {
    const value = Number(weights[item.key])
    return Number.isFinite(value) ? value : 0
  })
)
const weightSum = computed(() => weightValues.value.reduce((sum, value) => sum + value, 0))
const weightSumText = computed(() => weightSum.value.toFixed(2))
const weightsValid = computed(
  () => weightValues.value.every((value) => value >= 0 && value <= 1) && Math.abs(weightSum.value - 1) < 0.001
)
const weightsReady = computed(() => weightDefs.every((item) => weightParamIds[item.key]))
const barSegments = computed(() => {
  const total = weightSum.value || 1
  return weightDefs.map((item, index) => ({
    color: item.color,
    pct: Math.round((weightValues.value[index] / total) * 100),
    width: `${(weightValues.value[index] / total) * 100}%`
  }))
})

const kbTest = reactive({
  show: false,
  libId: 0,
  libName: '',
  query: '',
  loading: false,
  searched: false,
  rows: [] as any[]
})

function openKbTest(lib: any) {
  kbTest.libId = lib.id
  kbTest.libName = lib.name
  kbTest.query = ''
  kbTest.rows = []
  kbTest.searched = false
  kbTest.show = true
}

async function runKbTest() {
  const query = kbTest.query.trim()
  if (!query) {
    toast('请输入测试问题')
    return
  }
  kbTest.loading = true
  try {
    const rows = await searchKb({ query, libId: kbTest.libId, topK: 5 })
    kbTest.rows = Array.isArray(rows) ? rows : []
    kbTest.searched = true
  } catch (e: any) {
    kbTest.rows = []
    kbTest.searched = true
    toast(e?.message || '检索失败，请稍后重试')
  } finally {
    kbTest.loading = false
  }
}

/** 保存置信度策略：逐项写回参数，合计不为 1.00 时不允许保存 */
async function saveWeights() {
  if (!weightsValid.value) {
    toast('权重合计须等于 1.00')
    return
  }
  savingWeights.value = true
  try {
    for (const item of weightDefs) {
      const id = weightParamIds[item.key]
      if (!id) {
        continue
      }
      await updateParam(id, String(Number(weights[item.key]).toFixed(2)))
    }
    toast('置信度策略已保存，后续执行按新权重复算')
    cfg.loaded = false
    await loadConfigTab()
  } catch (e: any) {
    toast(e?.message || '权重保存失败')
  } finally {
    savingWeights.value = false
  }
}

/** 第三页签数据：知识库、AI 服务配置、置信度阈值均取真实接口，接口不可用时如实提示 */
async function loadConfigTab() {
  if (cfg.loaded || cfg.loading) {
    return
  }
  cfg.loading = true
  try {
    const [libs, services, params] = await Promise.all([
      fetchKbLibs().catch(() => null),
      fetchAiServices().catch(() => null),
      fetchParams().catch(() => null)
    ])
    if (Array.isArray(libs)) {
      cfg.kbLibs = libs
      cfg.kbNote = '暂无可见知识库'
    } else {
      cfg.kbNote = '无权限查看知识库，请联系管理员授权'
    }
    if (Array.isArray(services)) {
      const byCode = (code: string) => services.find((item: any) => item.code === code)
      const text = (item: any) => {
        if (!item) {
          return '未配置'
        }
        if (!item.baseUrl) {
          return `${item.name || ''} 未配置接入地址（运行时按降级规则处理）`
        }
        const model = item.model ? ` · ${item.model}` : ''
        return `${item.name || ''} · ${item.baseUrl}${model}${item.usable ? '' : '（不可用，运行时降级）'}`
      }
      cfg.parseText = text(byCode('parse'))
      const small = byCode('small-model')
      cfg.modelText = small
        ? [small.classifyModel, small.sensitiveModel, small.multimodalModel].filter(Boolean).join(' / ') ||
          small.model ||
          '未配置模型名'
        : '未配置'
      cfg.vectorText = byCode('similarity')?.model || '未配置'
    } else {
      cfg.parseText = '无权限查看，请联系管理员授权'
      cfg.modelText = '无权限查看'
      cfg.vectorText = '无权限查看'
    }
    if (Array.isArray(params)) {
      const confidenceParams = params.filter((item: any) =>
        String(item.paramKey || '').startsWith(CONFIDENCE_PREFIX)
      )
      cfg.thresholds = confidenceParams
        .filter((item: any) => !String(item.paramKey).startsWith(`${CONFIDENCE_PREFIX}weight_`))
        .map((item: any) => ({ key: item.paramKey, name: item.paramName, value: item.paramValue }))
      weightDefs.forEach((def) => {
        const param = confidenceParams.find(
          (item: any) => item.paramKey === `${CONFIDENCE_PREFIX}weight_${def.key}`
        )
        weightParamIds[def.key] = param ? param.id : null
        weights[def.key] = param ? String(param.paramValue ?? '') : ''
      })
      cfg.paramNote = '暂无 ai.confidence.* 参数，运行时按默认阈值处理'
    } else {
      cfg.paramNote = '无权限查看系统参数，请联系管理员授权'
      weightDefs.forEach((def) => {
        weightParamIds[def.key] = null
        weights[def.key] = ''
      })
    }
    cfg.loaded = true
  } finally {
    cfg.loading = false
  }
}

function gotoKb(libId: number) {
  router.push({ path: '/kb', query: { libId: String(libId) } })
}

function gotoAiConfig() {
  router.push('/ai/service-config')
}
const dirty = ref(false)
const runs = ref<WorkflowRun[]>([])
const traceRun = ref<WorkflowRun | null>(null)
const traceSelectedId = ref('')
const traceTab = ref<'input' | 'output' | 'logs'>('input')
const traceTabs = [
  { key: 'input' as const, label: '输入' },
  { key: 'output' as const, label: '输出' },
  { key: 'logs' as const, label: '日志' }
]

const debugOpen = ref(false)
const debugBreakpoints = ref<string[]>([])
const debugSample = ref('{}')
const debugRunning = ref(false)
const debugSession = ref<WorkflowRun | null>(null)
const debugSelectedId = ref('')
const debugNodeInput = ref('{}')
const debugNodeResult = ref<WorkflowDebugNodeResult | null>(null)
const debugNodeRunning = ref(false)

const createState = ref({
  open: false,
  name: '',
  description: '',
  mode: 'blank'
})
const creating = ref(false)

const runState = ref({
  open: false,
  running: false,
  runId: 0,
  input: '{}'
})

const issueState = ref<{ open: boolean; list: WorkflowIssue[] }>({ open: false, list: [] })
const confirmState = ref<{
  open: boolean
  title: string
  message: string
  action: null | (() => Promise<void> | void)
}>({ open: false, title: '', message: '', action: null })

const readonly = computed(() => current.value?.status === 'ENABLED')

const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  if (!query) {
    return list.value
  }
  return list.value.filter((item) => item.name.toLowerCase().includes(query))
})

const stats = computed(() => {
  const enabled = list.value.filter((item) => item.status === 'ENABLED').length
  const draft = list.value.filter((item) => item.status === 'DRAFT').length
  const disabled = list.value.filter((item) => item.status === 'DISABLED').length
  return [
    {
      key: 'total',
      icon: '◫',
      bg: '#EAF2FC',
      color: '#1B7FB8',
      value: list.value.length,
      label: '流程总数'
    },
    {
      key: 'enabled',
      icon: '▶',
      bg: '#E8F5EE',
      color: '#0F6E56',
      value: enabled,
      label: '已启用'
    },
    {
      key: 'draft',
      icon: '✎',
      bg: '#FDF3E3',
      color: '#B7791F',
      value: draft,
      label: '草稿'
    },
    {
      key: 'disabled',
      icon: '⏸',
      bg: '#F2F4F8',
      color: '#64748B',
      value: disabled,
      label: '已停用'
    }
  ]
})

const workflowOptions = computed(() =>
  list.value
    .filter((item) => item.id !== current.value?.id)
    .map((item) => ({ id: item.id, name: item.name }))
)

const traceNodes = computed(() => traceRun.value?.trace || [])
const selectedTraceNode = computed(
  () => traceRun.value?.trace.find((node) => node.nodeId === traceSelectedId.value) || null
)
const traceSummary = computed(() => {
  const nodes = traceRun.value?.trace || []
  return {
    success: nodes.filter((node) => node.status === 'SUCCESS').length,
    failed: nodes.filter((node) => node.status === 'FAILED').length,
    skipped: nodes.filter((node) => node.status === 'SKIPPED').length,
    total: nodes.length
  }
})
const traceStart = computed(() => {
  const nodes = traceRun.value?.trace || []
  return nodes.length ? Math.min(...nodes.map((node) => node.startEpochMs || 0)) : 0
})

onMounted(async () => {
  try {
    await Promise.all([loadDicts(), loadList()])
  } catch {
    // 请求层已提示失败原因
  }
})

async function loadDicts() {
  dicts.value = await fetchDicts(DICT_TYPES)
}

async function loadList() {
  list.value = await fetchWorkflows()
}

function tagOfDict(typeCode: string, code?: string | null): string {
  if (!code) {
    return 'gray'
  }
  return dicts.value[typeCode]?.find((item) => item.code === code)?.remark || 'gray'
}

function shortTime(value?: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function formatDuration(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—'
  }
  if (value < 1000) {
    return `${value} ms`
  }
  return `${(value / 1000).toFixed(1)} s`
}

function pretty(value: unknown): string {
  if (value === null || value === undefined) {
    return '—'
  }
  return JSON.stringify(value, null, 2)
}

function buildPayload(changeNote: string): WorkflowSaveRequest {
  const item = current.value as WorkflowItem
  return {
    id: item.id,
    name: item.name.trim(),
    description: definition.value.description || item.description || '',
    failStrategy: definition.value.failStrategy || 'ABORT',
    nodes: definition.value.nodes,
    edges: definition.value.edges,
    changeNote
  }
}

function showIssues(issues: WorkflowIssue[]) {
  issueState.value = { open: true, list: issues }
}

async function openFlow(item: WorkflowItem) {
  const detail = await fetchWorkflow(item.id)
  current.value = detail
  definition.value = normalizeDefinition(detail.definition)
  canvasKey.value += 1
  tab.value = 'design'
  dirty.value = false
  traceRun.value = null
  traceSelectedId.value = ''
  runs.value = []
  debugOpen.value = false
  debugSession.value = null
  debugNodeResult.value = null
  debugSelectedId.value = ''
  debugBreakpoints.value = []
  await loadRuns()
}

function backToList() {
  current.value = null
  dirty.value = false
  traceRun.value = null
  traceSelectedId.value = ''
  runs.value = []
  debugOpen.value = false
  debugSession.value = null
  debugNodeResult.value = null
  debugSelectedId.value = ''
  loadList()
}

async function loadRuns() {
  if (!current.value) {
    return
  }
  try {
    runs.value = await fetchWorkflowRuns(current.value.id)
  } catch {
    runs.value = []
  }
}

function openStepsTab() {
  tab.value = 'steps'
}

/** 步骤保存/切换模式/回滚后：重新拉取详情，画布同步为最新定义 */
async function onStepConfigChanged() {
  if (!current.value) {
    return
  }
  try {
    const detail = await fetchWorkflow(current.value.id)
    current.value = detail
    definition.value = normalizeDefinition(detail.definition)
    canvasKey.value += 1
    dirty.value = false
  } catch {
    // 详情刷新失败不阻断步骤页操作
  }
}

function openTraceTab() {
  tab.value = 'trace'
  loadRuns()
}

function openConfigTab() {
  tab.value = 'config'
  loadConfigTab()
}

async function checkFlow() {
  if (!current.value) {
    return
  }
  const local = localCheck(definition.value)
  if (local.length) {
    showIssues(local)
    return
  }
  let validation: WorkflowValidation
  try {
    validation = await validateWorkflow(buildPayload('画布校验'))
  } catch {
    return
  }
  if (validation.valid) {
    toast(`校验通过 · ${validation.nodeCount} 节点 / ${validation.edgeCount} 连线`)
    return
  }
  showIssues(validation.issues)
}

async function saveDraft(silent = false): Promise<boolean> {
  if (!current.value) {
    return false
  }
  if (readonly.value) {
    toast('启用状态流程为只读，如需调整请先「停用」', 'warn')
    return false
  }
  const local = localCheck(definition.value)
  if (local.length) {
    showIssues(local)
    return false
  }
  try {
    const payload = buildPayload('画布保存')
    const validation = await validateWorkflow(payload)
    if (!validation.valid) {
      showIssues(validation.issues)
      toast('DSL 校验未通过，请先处理问题项', 'warn')
      return false
    }
    const saved = await saveWorkflow(current.value.id, payload)
    current.value = saved
    definition.value = normalizeDefinition(saved.definition)
    dirty.value = false
    await loadList()
    if (!silent) {
      toast(`草稿已保存 · ${saved.version}`)
    }
    return true
  } catch {
    return false
  }
}

async function publish() {
  if (!current.value) {
    return
  }
  if (readonly.value) {
    toast('流程已处于启用状态', 'warn')
    return
  }
  if (dirty.value) {
    const saved = await saveDraft(true)
    if (!saved) {
      return
    }
  } else {
    const local = localCheck(definition.value)
    if (local.length) {
      showIssues(local)
      return
    }
  }
  try {
    const published = await publishWorkflow(current.value.id)
    current.value = published
    definition.value = normalizeDefinition(published.definition)
    dirty.value = false
    await loadList()
    toast(`流程「${published.name}」已启用 ${published.version}`)
  } catch {
    // 请求层已提示失败原因
  }
}

async function quickPublish(item: WorkflowItem) {
  try {
    const published = await publishWorkflow(item.id)
    await loadList()
    toast(`流程「${published.name}」已启用 ${published.version}`)
  } catch {
    // 请求层已提示失败原因
  }
}

function askDisable(item: WorkflowItem) {
  confirmState.value = {
    open: true,
    title: '停用流程',
    message: `「${item.name}」${item.version} 停用后不再被新任务选用；运行中任务不受影响，版本与运行记录保留，可随时重新启用。`,
    action: async () => {
      const saved = await disableWorkflow(item.id)
      if (current.value?.id === item.id) {
        current.value = saved
        definition.value = normalizeDefinition(saved.definition)
        dirty.value = false
      }
      await loadList()
      toast(`流程「${saved.name}」已停用`)
    }
  }
}

function runConfirm() {
  const action = confirmState.value.action
  confirmState.value.open = false
  if (action) {
    Promise.resolve(action()).catch(() => {
      // 请求层已提示失败原因
    })
  }
}

function openCreate() {
  createState.value = { open: true, name: '', description: '', mode: 'blank' }
}

async function submitCreate() {
  const name = createState.value.name.trim()
  if (!name) {
    toast('请填写流程名称', 'warn')
    return
  }
  creating.value = true
  try {
    const description = createState.value.description.trim()
    let draft =
      createState.value.mode === 'blank'
        ? minimalDefinition(name, description)
        : normalizeDefinition()
    if (createState.value.mode !== 'blank') {
      const source = await fetchWorkflow(Number(createState.value.mode))
      draft = normalizeDefinition({
        name,
        description: description || source.description || '',
        failStrategy: source.definition?.failStrategy,
        nodes: source.definition?.nodes || [],
        edges: source.definition?.edges || []
      })
    }
    const created = await createWorkflow({
      name,
      description: draft.description || description,
      failStrategy: draft.failStrategy || 'ABORT',
      nodes: draft.nodes,
      edges: draft.edges,
      changeNote: '新建流程'
    })
    createState.value.open = false
    await loadList()
    await openFlow(created)
    toast(`已创建流程「${created.name}」（${created.version}）`)
  } catch {
    // 请求层已提示失败原因
  } finally {
    creating.value = false
  }
}

function openRun() {
  if (dirty.value) {
    toast('当前画布有未保存变更，试运行将使用已保存的版本', 'warn')
  }
  runState.value = { open: true, running: false, runId: 0, input: '{}' }
}

/** 跳转 Dify 编排页：携带流程编号用于把 Dify 运行记录挂到本地流程上。 */
function openDify(flowId?: number) {
  const id = flowId ?? current.value?.id
  router.push(id ? { path: '/workflow/dify', query: { workflowId: String(id) } } : '/workflow/dify')
}

async function quickRun(item: WorkflowItem) {
  try {
    await openFlow(item)
  } catch {
    return
  }
  openRun()
}

async function submitRun() {
  if (!current.value) {
    return
  }
  let input: Record<string, any>
  try {
    input = runState.value.input.trim() ? JSON.parse(runState.value.input) : {}
  } catch {
    toast('运行入参必须是合法 JSON', 'warn')
    return
  }
  runState.value.running = true
  try {
    // 异步提交：立即拿到运行记录，再轮询直到终态，避免长流程长时间占用请求
    const submitted = await submitWorkflowRun(current.value.id, input)
    runState.value.runId = submitted.id
    runs.value = [submitted, ...runs.value.filter((item) => item.id !== submitted.id)]
    const latest = await waitRunFinished(submitted.id)
    runState.value.open = false
    showTrace(latest)
    tab.value = 'trace'
    const label = dictLabel(dicts.value, 'workflow_run_status', latest.status)
    const finished = latest.status === 'SUCCESS' || latest.status === 'PARTIAL'
    toast(`试运行${finished ? '完成' : '结束'}：${label} · ${formatDuration(latest.durationMs)}`,
      finished ? undefined : 'warn')
  } catch {
    // 请求层已提示失败原因
  } finally {
    runState.value.running = false
  }
}

/** 轮询运行记录，直到不再是运行中（成功/部分成功/失败/已取消/已中断）。 */
async function waitRunFinished(runId: number): Promise<WorkflowRun> {
  let latest = await fetchWorkflowRun(runId)
  while (latest.status === 'RUNNING') {
    await new Promise((resolve) => setTimeout(resolve, RUN_POLL_INTERVAL_MS))
    latest = await fetchWorkflowRun(runId)
    runs.value = runs.value.map((item) => (item.id === latest.id ? latest : item))
  }
  return latest
}

async function cancelRunExecution() {
  const runId = runState.value.runId
  if (!runId) {
    return
  }
  try {
    const cancelled = await cancelWorkflowRun(runId)
    runs.value = runs.value.map((item) => (item.id === cancelled.id ? cancelled : item))
    toast('已取消执行', 'warn')
  } catch {
    // 请求层已提示失败原因
  }
}

function nodeName(id?: string | null): string {
  if (!id) {
    return ''
  }
  return definition.value.nodes.find((node) => node.id === id)?.name || id
}

function showTrace(run: WorkflowRun) {
  traceRun.value = run
  const nodes = run.trace || []
  const target = nodes.find((node) => node.status === 'FAILED') || nodes[0]
  traceSelectedId.value = target?.nodeId || ''
  traceTab.value = 'input'
}

function selectTraceNode(node: NodeTrace) {
  traceSelectedId.value = node.nodeId
  traceTab.value = 'input'
}

function percent(value: number): string {
  const total = traceSummary.value.total
  return total ? `${Math.round((value / total) * 1000) / 10}%` : '0%'
}

function logTime(epochMs: number, start: number): string {
  if (!epochMs) {
    return '—'
  }
  const offset = Math.max(0, epochMs - start)
  return offset >= 1000 ? `+${(offset / 1000).toFixed(2)}s` : `+${offset}ms`
}

function traceOffset(node: NodeTrace): string {
  return logTime(node.startEpochMs, traceStart.value)
}

function nodeTypeLabel(type?: string): string {
  return type ? dictLabel(dicts.value, 'workflow_node_type', type) : ''
}

function parseJson(text: string, label: string): Record<string, any> | null {
  if (!text || !text.trim()) {
    return {}
  }
  try {
    const value = JSON.parse(text)
    if (value === null || typeof value !== 'object' || Array.isArray(value)) {
      toast(`${label}必须是 JSON 对象`, 'warn')
      return null
    }
    return value as Record<string, any>
  } catch {
    toast(`${label}不是合法 JSON`, 'warn')
    return null
  }
}

function sampleKey(): string {
  return current.value ? `workflow-sample:${current.value.id}` : ''
}

function defaultSample(): string {
  return JSON.stringify({ projectCode: '', projectName: '', batchNo: '' }, null, 2)
}

function openDebug() {
  debugOpen.value = true
  const saved = sampleKey() ? localStorage.getItem(sampleKey()) : null
  debugSample.value = saved || defaultSample()
  const trace =
    debugSession.value?.trace.find((item) => item.nodeId === debugSelectedId.value) ||
    traceRun.value?.trace.find((item) => item.nodeId === debugSelectedId.value)
  debugNodeInput.value = trace ? JSON.stringify(trace.input || {}, null, 2) : '{}'
}

function saveSample() {
  const key = sampleKey()
  if (!key) {
    return
  }
  if (!parseJson(debugSample.value, '样例入参')) {
    return
  }
  localStorage.setItem(key, debugSample.value)
  toast('样例入参已保存到本机')
}

function loadSample() {
  const saved = sampleKey() ? localStorage.getItem(sampleKey()) : null
  debugSample.value = saved || defaultSample()
  toast(saved ? '已载入本机保存的样例入参' : '本机暂无样例，已填入默认模板', saved ? 'ok' : 'warn')
}

function fillLastRunInput() {
  const run = runs.value[0]
  if (!run) {
    toast('暂无运行记录可复用', 'warn')
    return
  }
  debugSample.value = JSON.stringify(run.input || {}, null, 2)
  toast(`已载入 ${run.runNo} 的运行入参`)
}

function onCanvasSelect(id: string) {
  debugSelectedId.value = id
  if (!id) {
    return
  }
  const trace =
    debugSession.value?.trace.find((item) => item.nodeId === id) ||
    traceRun.value?.trace.find((item) => item.nodeId === id)
  debugNodeInput.value = trace ? JSON.stringify(trace.input || {}, null, 2) : '{}'
}

function toggleBreakpoint(id: string) {
  if (!id) {
    return
  }
  if (!debugOpen.value) {
    openDebug()
  }
  const index = debugBreakpoints.value.indexOf(id)
  if (index >= 0) {
    debugBreakpoints.value.splice(index, 1)
    toast(`已取消断点：${nodeName(id)}`)
    return
  }
  debugBreakpoints.value.push(id)
  toast(`已设置断点：${nodeName(id)}`)
}

async function startDebugRun() {
  if (!current.value) {
    return
  }
  if (dirty.value) {
    toast('当前画布有未保存变更，调试将使用已保存的版本', 'warn')
  }
  const input = parseJson(debugSample.value, '样例入参')
  if (!input) {
    return
  }
  debugRunning.value = true
  try {
    const result = await debugWorkflowRun(current.value.id, {
      input,
      breakpoints: debugBreakpoints.value
    })
    debugSession.value = result
    showTrace(result)
    await loadRuns()
    if (result.paused) {
      toast(`调试运行已暂停在「${nodeName(result.pendingNodeId)}」，可查看追踪后继续`, 'warn')
    } else {
      toast(
        `调试运行完成：${dictLabel(dicts.value, 'workflow_run_status', result.status)} · ${formatDuration(result.durationMs)}`
      )
    }
  } catch {
    // 请求层已提示失败原因
  } finally {
    debugRunning.value = false
  }
}

async function resumeDebug() {
  const session = debugSession.value
  if (!current.value || !session) {
    return
  }
  debugRunning.value = true
  try {
    const result = await resumeWorkflowDebug(current.value.id, session.id)
    debugSession.value = result
    showTrace(result)
    await loadRuns()
    if (result.paused) {
      toast(`调试运行已暂停在「${nodeName(result.pendingNodeId)}」`, 'warn')
    } else {
      toast(
        `调试运行完成：${dictLabel(dicts.value, 'workflow_run_status', result.status)} · ${formatDuration(result.durationMs)}`
      )
    }
  } catch {
    // 请求层已提示失败原因
  } finally {
    debugRunning.value = false
  }
}

function resumeFromRun(run: WorkflowRun) {
  debugOpen.value = true
  debugSession.value = run
  resumeDebug()
}

async function runDebugNode() {
  if (!current.value) {
    return
  }
  if (dirty.value) {
    toast('当前画布有未保存变更，单节点调试将使用已保存的版本', 'warn')
  }
  if (!debugSelectedId.value) {
    toast('请先在画布中选择要调试的节点', 'warn')
    return
  }
  const input = parseJson(debugNodeInput.value, '节点入参')
  if (!input) {
    return
  }
  debugNodeRunning.value = true
  try {
    const result = await debugWorkflowNode(current.value.id, {
      nodeId: debugSelectedId.value,
      input
    })
    debugNodeResult.value = result
    const status = dictLabel(dicts.value, 'workflow_node_status', result.trace.status)
    toast(
      `节点「${nodeName(result.trace.nodeId)}」执行${status} · ${formatDuration(result.trace.durationMs)}`,
      result.trace.status === 'SUCCESS' ? 'ok' : 'warn'
    )
  } catch {
    // 请求层已提示失败原因
  } finally {
    debugNodeRunning.value = false
  }
}
</script>

<style scoped>
.wf-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.wf-stat {
  background: #fff;
  border: 1px solid #e7eaf0;
  border-radius: 12px;
  padding: 13px 15px;
  display: flex;
  align-items: center;
  gap: 12px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.04);
}

.wf-stat .si {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  flex: none;
}

.wf-stat .sv {
  font-size: 21px;
  font-weight: 700;
  color: #1f2937;
  line-height: 1.1;
  font-family: 'Times New Roman', serif;
}

.wf-stat .sv small {
  font-size: 12px;
  font-weight: 400;
  color: #8a94a6;
  margin-left: 3px;
  font-family: inherit;
}

.wf-stat .sl {
  font-size: 12px;
  color: #8a94a6;
  margin-top: 3px;
}

.wf-stat .sl.hint {
  font-size: 11px;
  color: #b0b7c3;
  margin-top: 1px;
  line-height: 1.5;
}

.wf-search {
  width: 260px;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  background: #fff;
  color: #374151;
  outline: none;
}

.wf-search:focus {
  border-color: #4c6ef5;
}

.wf-list-hint {
  font-size: 12px;
  color: #9ca3af;
}

.wf-name {
  font-weight: 500;
  color: #1f2937;
  cursor: pointer;
}

.wf-name:hover {
  color: #185fa5;
}

.wf-desc {
  font-size: 11.5px;
  color: #9ca3af;
  margin-top: 2px;
  max-width: 420px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wf-time {
  color: #6b7280;
  font-size: 12px;
  line-height: 1.6;
}

.wf-ops {
  white-space: nowrap;
}

.wf-ops a {
  color: #185fa5;
  cursor: pointer;
}

.wf-ops i {
  color: #d3d9e2;
  font-style: normal;
  margin: 0 4px;
}

.wf-empty-row {
  text-align: center;
  color: #9ca3af;
  padding: 24px 0;
  font-size: 12.5px;
}

.wf-detail-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid #eef0f3;
  padding-bottom: 10px;
  flex-wrap: wrap;
}

.wf-flow-name {
  width: 220px;
  height: 32px;
  border: 1px solid transparent;
  border-radius: 8px;
  padding: 0 8px;
  font-size: 14px;
  font-weight: 500;
  background: transparent;
  color: #1f2937;
  outline: none;
  box-sizing: border-box;
}

.wf-flow-name:hover:not(:disabled),
.wf-flow-name:focus {
  border-color: #d5d3c8;
  background: #fff;
}

.wf-flow-name:disabled {
  color: #6b7280;
}

.wf-save-state {
  font-size: 11px;
  color: #9ca3af;
}

.wf-save-state.dirty {
  color: #b7791f;
}

.wf-tabs {
  display: flex;
  gap: 4px;
  padding: 0 16px;
  border-bottom: 1px solid #eef0f3;
}

.wf-tab {
  padding: 11px 14px;
  font-size: 12.5px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
}

.wf-tab:hover {
  color: #185fa5;
}

.wf-tab.active {
  color: #185fa5;
  border-bottom-color: #185fa5;
  font-weight: 500;
}

.wf-trace {
  padding: 16px;
}

.wf-trace-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.wf-trace-detail {
  margin-top: 18px;
  border-top: 1px dashed #e7eaf0;
  padding-top: 14px;
}

.wf-trace-sum {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 10px;
}

.wf-trace-sum b {
  color: #1f2937;
  font-size: 13px;
  font-weight: 600;
}

.wf-trace-close {
  margin-left: auto;
  color: #185fa5;
  cursor: pointer;
}

.wf-trace-error {
  font-size: 12px;
  color: #a32d2d;
  background: #fdf2f2;
  border: 1px solid #f6d5d5;
  border-radius: 8px;
  padding: 7px 10px;
  margin-bottom: 8px;
  line-height: 1.7;
}

.wf-trace-stats {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  font-size: 12px;
  color: #6b7280;
  margin: 10px 0 4px;
}

.wf-trace-stats .tstat {
  display: flex;
  align-items: center;
  gap: 5px;
}

.wf-trace-stats .tstat i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}

.wf-trace-stats .tstat.ok i {
  background: #0f6e56;
}

.wf-trace-stats .tstat.fail i {
  background: #a32d2d;
}

.wf-trace-stats .tstat.skip i {
  background: #c3cad6;
}

.wf-trace-stats .tstat b {
  color: #1f2937;
  font-weight: 600;
}

.wf-trace-stats .tstat.total {
  margin-left: auto;
}

.wf-trace-progress {
  width: 100%;
  height: 6px;
  border-radius: 3px;
  background: #f1f4f9;
  overflow: hidden;
  display: flex;
}

.wf-trace-progress i {
  display: block;
  height: 100%;
}

.wf-trace-progress .ok {
  background: #0f6e56;
}

.wf-trace-progress .fail {
  background: #a32d2d;
}

.wf-trace-progress .skip {
  background: #c3cad6;
}

.wf-trace-sec {
  font-size: 12px;
  color: #6b7280;
  font-weight: 600;
  margin: 14px 0 8px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.wf-trace-sec::before {
  content: '';
  width: 3px;
  height: 11px;
  border-radius: 2px;
  background: #4c6ef5;
}

.wf-flow {
  display: flex;
  align-items: stretch;
  gap: 6px;
  overflow-x: auto;
  padding-bottom: 6px;
}

.wf-flow-step {
  flex: none;
  min-width: 136px;
  max-width: 180px;
  border: 1px solid #e4e8ef;
  border-left: 3px solid #c3cad6;
  border-radius: 9px;
  padding: 8px 10px;
  background: #fff;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.wf-flow-step:hover {
  border-color: #b7d4ee;
}

.wf-flow-step.st-success {
  border-left-color: #0f6e56;
}

.wf-flow-step.st-failed {
  border-left-color: #a32d2d;
}

.wf-flow-step.st-skipped {
  border-left-color: #c3cad6;
  opacity: 0.85;
}

.wf-flow-step.active {
  border-color: #2e9bd4;
  box-shadow: 0 0 0 2px rgba(46, 155, 212, 0.16);
}

.wf-flow-step .fs-top {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #1f2937;
}

.wf-flow-step .fs-idx {
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: #f1f4f9;
  color: #6b7280;
  font-size: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
}

.wf-flow-step b {
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.wf-flow-step .fs-meta {
  font-size: 10.5px;
  color: #9ca3af;
  margin-top: 4px;
}

.wf-flow-arrow {
  display: flex;
  align-items: center;
  color: #c3cad6;
  font-size: 12px;
  flex: none;
}

.wf-trace-body {
  display: grid;
  grid-template-columns: minmax(260px, 320px) 1fr;
  gap: 12px;
  align-items: start;
}

@media (max-width: 1200px) {
  .wf-trace-body {
    grid-template-columns: 1fr;
  }
}

.wf-trace-list {
  border: 1px solid #eef0f3;
  border-radius: 10px;
  overflow: hidden auto;
  max-height: 460px;
}

.wf-tl-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  cursor: pointer;
  border-bottom: 1px solid #f3f5f9;
  font-size: 12px;
  color: #374151;
}

.wf-tl-row:last-child {
  border-bottom: none;
}

.wf-tl-row:hover {
  background: #f8fafc;
}

.wf-tl-row.active {
  background: #eaf4fb;
}

.wf-tl-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
  background: #c3cad6;
}

.wf-tl-dot.st-success {
  background: #0f6e56;
}

.wf-tl-dot.st-failed {
  background: #a32d2d;
}

.wf-tl-dot.st-skipped {
  background: #c3cad6;
}

.wf-tl-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wf-tl-ms {
  font-size: 11px;
  color: #9ca3af;
  flex: none;
}

.wf-trace-panel {
  border: 1px solid #eef0f3;
  border-radius: 10px;
  padding: 12px;
  min-height: 160px;
  min-width: 0;
}

.wf-trace-meta {
  font-size: 11px;
  color: #9ca3af;
  margin: 4px 0 8px;
}

.wf-trace-tabs {
  display: flex;
  gap: 4px;
  border-bottom: 1px solid #eef0f3;
  margin-bottom: 10px;
}

.wf-trace-tab {
  padding: 6px 12px;
  font-size: 12px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
}

.wf-trace-tab:hover {
  color: #185fa5;
}

.wf-trace-tab.active {
  color: #185fa5;
  border-bottom-color: #185fa5;
  font-weight: 500;
}

.wf-trace-tab em {
  font-style: normal;
  margin-left: 4px;
  font-size: 10.5px;
  background: #eef4fb;
  color: #185fa5;
  border-radius: 8px;
  padding: 0 5px;
}

.wf-json {
  margin: 0;
  background: #f8fafc;
  border: 1px solid #eef0f3;
  border-radius: 7px;
  padding: 8px 10px;
  font-size: 11px;
  color: #374151;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.wf-logs {
  display: flex;
  flex-direction: column;
  gap: 5px;
  max-height: 320px;
  overflow: auto;
}

.wf-log {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  font-size: 11.5px;
  line-height: 1.7;
  padding: 4px 8px;
  border-radius: 6px;
  background: #f8fafc;
}

.wf-log-time {
  color: #9ca3af;
  flex: none;
  font-size: 10.5px;
  font-variant-numeric: tabular-nums;
  padding-top: 1px;
}

.wf-log-level {
  flex: none;
  width: 42px;
  text-align: center;
  border-radius: 4px;
  font-size: 10px;
  background: #eef4fb;
  color: #3b6ea5;
}

.wf-log-msg {
  flex: 1;
  color: #374151;
  word-break: break-all;
}

.wf-log.lv-warn {
  background: #fdf8e6;
}

.wf-log.lv-warn .wf-log-level {
  background: #f7e8b5;
  color: #8a6d0b;
}

.wf-log.lv-error {
  background: #fdf2f2;
}

.wf-log.lv-error .wf-log-level {
  background: #f6d5d5;
  color: #a32d2d;
}

.wf-trace-node {
  border: 1px solid #eef0f3;
  border-radius: 10px;
  padding: 10px 12px;
  margin-bottom: 8px;
  background: #fff;
}

.wf-trace-node .tn-hd {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12.5px;
  color: #1f2937;
}

.wf-trace-node .tn-ms {
  font-size: 11.5px;
  color: #9ca3af;
}

.wf-trace-node .tn-io {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.wf-trace-node .tn-lb {
  display: block;
  font-size: 11px;
  color: #6b7280;
  margin-bottom: 3px;
}

.wf-trace-node pre {
  margin: 0;
  background: #f8fafc;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  padding: 7px 9px;
  font-size: 11px;
  color: #374151;
  max-height: 180px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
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
  width: min(560px, 92vw);
  max-height: 84vh;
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

.wf-x {
  margin-left: auto;
  color: #9ca3af;
  cursor: pointer;
  font-style: normal;
  font-size: 12px;
}

.wf-x:hover {
  color: #185fa5;
}

.wf-modal-bd {
  padding: 14px 18px;
  overflow-y: auto;
}

.wf-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 18px;
  border-top: 1px solid #eef0f3;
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

.field {
  margin-bottom: 10px;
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
  padding: 6px 9px;
  font-size: 12.5px;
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

.wf-issue {
  display: flex;
  gap: 10px;
  padding: 9px 0;
  border-bottom: 1px dashed #eef0f3;
}

.wf-issue:last-child {
  border-bottom: none;
}

.wf-issue-code {
  flex: none;
  height: 20px;
  padding: 0 7px;
  border-radius: 5px;
  font-size: 11px;
  line-height: 20px;
  color: #a32d2d;
  background: #fdf2f2;
}

.wf-issue-msg {
  font-size: 12.5px;
  color: #374151;
  line-height: 1.7;
}

.wf-issue-meta {
  font-size: 11px;
  color: #9ca3af;
  margin-top: 2px;
}

.wf-confirm-text {
  font-size: 12.5px;
  color: #374151;
  line-height: 1.9;
}

.wf-debug-drawer {
  position: fixed;
  right: 18px;
  bottom: 18px;
  width: 420px;
  max-height: calc(100vh - 120px);
  background: #fff;
  border: 1px solid #e7eaf0;
  border-radius: 12px;
  box-shadow: 0 18px 50px rgba(16, 24, 40, 0.22);
  z-index: 2600;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.dbg-hd {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 14px;
  border-bottom: 1px solid #eef0f3;
  font-size: 13px;
}

.dbg-hd b {
  color: #1f2937;
  font-weight: 600;
}

.dbg-hd .wf-x {
  margin-left: auto;
}

.dbg-bd {
  padding: 12px 14px;
  overflow-y: auto;
}

.dbg-sec {
  font-size: 11.5px;
  color: #6b7280;
  font-weight: 600;
  margin: 14px 0 7px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.dbg-sec::before {
  content: '';
  width: 3px;
  height: 11px;
  border-radius: 2px;
  background: #4c6ef5;
}

.dbg-sec:first-child {
  margin-top: 0;
}

.dbg-bps {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.dbg-bp {
  font-size: 11.5px;
  color: #a32d2d;
  background: #fdf2f2;
  border: 1px solid #f3d6d6;
  border-radius: 20px;
  padding: 2px 9px;
  cursor: pointer;
}

.dbg-bp:hover {
  background: #fbe7e7;
}

.dbg-empty {
  font-size: 11.5px;
  color: #9ca3af;
  line-height: 1.7;
}

.dbg-ta {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  padding: 7px 9px;
  font-size: 11.5px;
  font-family: 'SFMono-Regular', Consolas, monospace;
  color: #1f2937;
  background: #fff;
  outline: none;
  resize: vertical;
}

.dbg-ta:focus {
  border-color: #4c6ef5;
}

.dbg-actions {
  display: flex;
  gap: 8px;
  margin-top: 7px;
  flex-wrap: wrap;
}

.dbg-paused {
  margin-top: 9px;
  font-size: 11.5px;
  color: #92700f;
  background: #fdf8e6;
  border: 1px solid #f1e2ae;
  border-radius: 8px;
  padding: 7px 10px;
  line-height: 1.7;
}

.dbg-node-line {
  font-size: 11.5px;
  color: #6b7280;
  margin-bottom: 6px;
}

.dbg-node-line b {
  color: #1f2937;
}

.dbg-node-result {
  border: 1px solid #eef0f3;
  border-radius: 8px;
  padding: 8px 10px;
  margin-top: 8px;
}

.dbg-node-result pre,
.dbg-trace pre {
  margin: 0;
  background: #f8fafc;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  padding: 6px 8px;
  font-size: 10.5px;
  color: #374151;
  max-height: 150px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.dbg-routes {
  font-size: 11.5px;
  color: #185fa5;
  margin-bottom: 6px;
}

.dbg-trace {
  border-bottom: 1px dashed #eef0f3;
  padding: 8px 0;
}

.dbg-trace:last-child {
  border-bottom: none;
}

.dbg-trace .tn-hd,
.dbg-node-result .tn-hd {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 6px;
  font-size: 12px;
  color: #1f2937;
}

.dbg-trace .tn-ms,
.dbg-node-result .tn-ms {
  font-size: 11px;
  color: #9ca3af;
}

.dbg-trace .tn-io {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin-top: 6px;
}

.dbg-trace .tn-lb {
  display: block;
  font-size: 10.5px;
  color: #6b7280;
  margin-bottom: 3px;
}

.dbg-trace summary {
  font-size: 11.5px;
  color: #6b7280;
  cursor: pointer;
}

.dbg-trace summary:hover {
  color: #185fa5;
}

.wf-cfg {
  padding: 16px;
}

.wf-cfg-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.wf-schema {
  margin: 0;
  padding: 14px 16px;
  background: #f7f8fa;
  border: 1px solid #e7eaf0;
  border-radius: 10px;
  font-size: 12px;
  line-height: 1.9;
  color: #374151;
  overflow: auto;
}

@media (max-width: 1200px) {
  .wf-cfg-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 置信度策略与知识库检索测试 */
.cw-panel {
  margin-top: 20px;
  padding: 14px 16px;
  border: 1px solid #e8eaef;
  border-radius: 12px;
  background: #fbfcfd;
}

.cw-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.cw-sum {
  font-size: 11.5px;
  color: #0f6e56;
  background: #eaf6f1;
  border: 1px solid #cfe9de;
  border-radius: 999px;
  padding: 2px 10px;
}

.cw-sum.bad {
  color: #b42318;
  background: #fdf3f2;
  border-color: #f3d2ce;
}

.cw-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.cw-card {
  background: #fff;
  border: 1px solid #e7eaf0;
  border-radius: 10px;
  padding: 10px 12px;
}

.cw-h {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #374151;
}

.cw-dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  background: #185fa5;
}

.cw-dot.c2 {
  background: #0f6e56;
}

.cw-dot.c3 {
  background: #c98a00;
}

.cw-in {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 8px 0 6px;
}

.cw-in input {
  width: 84px;
  height: 28px;
  border: 1px solid #d5d3c8;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #185fa5;
  font-family: inherit;
}

.cw-unit {
  font-size: 11px;
  color: #9ca3af;
}

.cw-d {
  font-size: 11.5px;
  color: #6b7280;
  line-height: 1.6;
}

.cw-bar {
  display: flex;
  height: 22px;
  border-radius: 6px;
  overflow: hidden;
  margin: 14px 0 10px;
  background: #eef1f5;
}

.cw-bar i {
  display: flex;
  align-items: center;
  justify-content: center;
  font-style: normal;
  color: #fff;
  font-size: 10.5px;
  transition: width 0.2s;
}

.cw-bar i.c1 {
  background: #185fa5;
}

.cw-bar i.c2 {
  background: #0f6e56;
}

.cw-bar i.c3 {
  background: #c98a00;
}

.cw-bar b {
  font-weight: 600;
}

.cw-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.cw-warn {
  margin-right: auto;
  font-size: 11.5px;
  color: #b42318;
}

.kb-test-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.kb-test-snippet {
  color: #374151;
  line-height: 1.7;
}

.kb-test-src {
  margin-top: 2px;
  font-size: 11.5px;
  color: #9ca3af;
}

.wf-kb-ops i {
  margin: 0 4px;
  color: #d0d5dd;
  font-style: normal;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .wf-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
