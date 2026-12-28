import type { DictItem } from '@/utils/dict'
import type { WorkflowDefinition, WorkflowEdge, WorkflowIssue, WorkflowNode } from '@/api/workflow'

export const NODE_WIDTH = 240
export const NODE_HEIGHT = 126
export const CANVAS_WIDTH = 2400
export const CANVAS_HEIGHT = 1000

const START_X = 16
const START_Y = 110
const COL_GAP = 56
const ROW_GAP = 26

/** 节点库分组：分组为界面结构，节点名称与颜色均取自字典 workflow_node_type */
export const NODE_GROUPS: Array<{ name: string; items: string[] }> = [
  { name: '材料接入与解析', items: ['input', 'file', 'fmt', 'ocr', 'parse'] },
  { name: '知识与指标', items: ['kb', 'rag', 'ragq', 'extract', 'expert'] },
  { name: '智能研判', items: ['rule', 'ai'] },
  { name: '通用工具', items: ['http', 'template', 'aggregator', 'assigner', 'listop'] },
  { name: '外部编排', items: ['dify'] },
  { name: '流程控制', items: ['cond', 'fork', 'agg', 'subflow'] },
  { name: '输出', items: ['output'] }
]

export const NODE_ICONS: Record<string, string> = {
  input: '⇥',
  file: '⤓',
  fmt: '⇄',
  ocr: '▦',
  parse: '▤',
  kb: '▥',
  rag: '⌕',
  ragq: '◉',
  extract: '⌗',
  ai: '✦',
  rule: '⚖',
  expert: '◈',
  cond: '◇',
  fork: '⑃',
  agg: '⊕',
  output: '⇤',
  subflow: '⧉',
  dify: '⚡',
  http: '↗',
  template: '❞',
  aggregator: '⫶',
  assigner: '↦',
  listop: '≡'
}

export const NODE_DESCRIPTIONS: Record<string, string> = {
  input: '接入 PDF/Word/Excel/图片材料，对接中间库推送数据',
  file: '按地址读取材料字节与摘要，文本类直接输出正文',
  fmt: '多格式统一归一化，转换标准文档流',
  ocr: '扫描件/图片文字识别，输出文本与坐标',
  parse: '版面分析，还原文本与表格结构',
  kb: '按项目准备项目级知识库，供入库与检索使用',
  rag: '文本切片向量化写入知识库，供 RAG 检索',
  ragq: '向量 + BM25 混合检索，命中政策条文',
  extract: '按指标库配置提取结构化指标',
  rule: '硬性指标判定 · 数值/一致性/存在性/枚举',
  ai: '大模型语义研判 · 软性指标合规推演',
  expert: '检索专家知识与历史案例辅助判断',
  cond: '多条件判断 · 按表达式路由到不同分支',
  fork: '并行处理 · 同时调度多个下游分支执行',
  agg: '汇总各分支结论 · 风险等级判定',
  output: '结构化结论回传中间库 · 审核报告生成',
  subflow: '复用已发布流程 · 支持最多 5 层嵌套',
  dify: '调用 Dify 工作流应用 · 按输入模板传参并回填出参',
  http: '调用 HTTP/HTTPS 接口 · 请求头、JSON/文本 Body 与响应解析',
  template: '用上游变量渲染文本、JSON 或报告片段模板',
  aggregator: '从多个上游变量中选择第一个非空值并统一输出',
  assigner: '把来源字段或默认值写入新的上下文变量',
  listop: '对数组取值、计数、拼接或截取'
}

/** 连线参数映射：上游节点可输出字段（界面词表，非枚举） */
export const OUT_FIELDS: Record<string, string[]> = {
  input: ['项目基础信息', '原始材料文件列表', '批次信息'],
  file: ['已读取文件字节与摘要', '文本类正文'],
  fmt: ['标准化文档流', '格式转换报告'],
  ocr: ['识别文本块', '文字位置坐标', 'OCR 置信度报告'],
  parse: ['文本块', '表格结构', '版面元数据'],
  kb: ['项目知识库标识', '知识库统计'],
  rag: ['向量片段', '知识库引用记录'],
  ragq: ['命中政策条文', '相似度引用列表'],
  extract: ['结构化指标集（35 项）', '材料片段引用'],
  rule: ['规则结论（通过/不通过/依据不足）', '一票否决标记'],
  ai: ['AI 结论（JSON）', '审核依据引用'],
  expert: ['同类案例参考', '专家知识片段'],
  agg: ['项目结论汇总', '风险等级'],
  output: ['回传状态回执', '报告文件'],
  subflow: ['子流程输出'],
  dify: ['Dify 工作流出参', 'Dify 运行编号'],
  http: ['HTTP 状态码', '响应体', 'JSON 响应', '响应头'],
  template: ['渲染文本 text'],
  aggregator: ['聚合值', '来源值映射', '命中来源键'],
  assigner: ['赋值后的变量'],
  listop: ['列表处理结果', '列表数量'],
  _def: ['上游节点输出']
}

/** 连线参数映射：下游节点入参字段 */
export const IN_FIELDS: Record<string, string[]> = {
  file: ['材料文件地址列表'],
  fmt: ['多源格式文件'],
  ocr: ['扫描件/图片队列'],
  parse: ['待解析文件队列'],
  kb: ['项目标识'],
  rag: ['待向量化文本'],
  ragq: ['检索问题', '关键词'],
  extract: ['提取上下文片段'],
  rule: ['规则判定入参 · 指标数据'],
  ai: ['提示词变量', '材料片段'],
  expert: ['检索关键词'],
  agg: ['各分支结论输入'],
  output: ['结论数据', '报告数据'],
  subflow: ['子流程入参'],
  dify: ['项目标识', '正文片段', '检索问题', '输入模板变量'],
  http: ['URL/请求头/Body 中的模板变量'],
  template: ['模板变量'],
  aggregator: ['多个候选来源字段'],
  assigner: ['来源字段与默认值'],
  listop: ['待处理数组字段'],
  _def: ['本节点入参']
}

export interface NodeTypeMeta {
  code: string
  label: string
  color: string
  icon: string
  desc: string
}

export function nodeTypeCatalog(items: DictItem[]): NodeTypeMeta[] {
  return (items || []).map((item) => ({
    code: item.code,
    label: item.name,
    color: item.remark || '#64748B',
    icon: NODE_ICONS[item.code] || '◫',
    desc: NODE_DESCRIPTIONS[item.code] || ''
  }))
}

export function outFields(type: string): string[] {
  return OUT_FIELDS[type] || OUT_FIELDS._def
}

export function inFields(type: string): string[] {
  return IN_FIELDS[type] || IN_FIELDS._def
}

export function defaultMapping(fromType: string, toType: string): Array<{ source: string; target: string }> {
  return [{ source: outFields(fromType)[0], target: inFields(toType)[0] }]
}

/** 按最长路径计算节点执行层级，环路时未收敛节点回落到 0 层 */
export function topoLevels(nodes: WorkflowNode[], edges: WorkflowEdge[]): Map<string, number> {
  const ids = new Set(nodes.map((node) => node.id))
  const links = edges.filter((edge) => ids.has(edge.from) && ids.has(edge.to) && edge.from !== edge.to)
  const levels = new Map<string, number>()
  nodes.forEach((node) => levels.set(node.id, 0))
  for (let round = 0; round < nodes.length; round++) {
    let changed = false
    for (const edge of links) {
      const next = (levels.get(edge.from) || 0) + 1
      if (next > (levels.get(edge.to) || 0)) {
        levels.set(edge.to, next)
        changed = true
      }
    }
    if (!changed) {
      break
    }
  }
  return levels
}

/** 按执行层级自动排版：同层节点按当前纵坐标排序，列宽与行高保持节点不重叠 */
export function autoLayout(nodes: WorkflowNode[], edges: WorkflowEdge[]): WorkflowNode[] {
  const levels = topoLevels(nodes, edges)
  const columns = new Map<number, WorkflowNode[]>()
  nodes.forEach((node) => {
    const level = levels.get(node.id) || 0
    const column = columns.get(level) || []
    column.push(node)
    columns.set(level, column)
  })
  const positions = new Map<string, { x: number; y: number }>()
  ;[...columns.keys()].sort((a, b) => a - b).forEach((level) => {
    const column = (columns.get(level) || []).slice().sort((a, b) => (a.y || 0) - (b.y || 0))
    column.forEach((node, index) => {
      positions.set(node.id, {
        x: START_X + level * (NODE_WIDTH + COL_GAP),
        y: START_Y + index * (NODE_HEIGHT + ROW_GAP)
      })
    })
  })
  return nodes.map((node) => ({ ...node, ...(positions.get(node.id) || {}) }))
}

function hasCycle(nodes: WorkflowNode[], edges: WorkflowEdge[]): boolean {
  const ids = new Set(nodes.map((node) => node.id))
  const inDegree = new Map<string, number>()
  const next = new Map<string, string[]>()
  ids.forEach((id) => {
    inDegree.set(id, 0)
    next.set(id, [])
  })
  edges.forEach((edge) => {
    if (!ids.has(edge.from) || !ids.has(edge.to)) {
      return
    }
    inDegree.set(edge.to, (inDegree.get(edge.to) || 0) + 1)
    next.get(edge.from)?.push(edge.to)
  })
  const queue = [...ids].filter((id) => (inDegree.get(id) || 0) === 0)
  let visited = 0
  while (queue.length) {
    const current = queue.shift() as string
    visited++
    for (const child of next.get(current) || []) {
      const left = (inDegree.get(child) || 0) - 1
      inDegree.set(child, left)
      if (left === 0) {
        queue.push(child)
      }
    }
  }
  return visited < ids.size
}

export function wouldCreateCycle(
  nodes: WorkflowNode[],
  edges: WorkflowEdge[],
  from: string,
  to: string
): boolean {
  if (from === to) {
    return true
  }
  return hasCycle(nodes, [...edges, { from, to }])
}

/** 提交给后端的 DSL：剔除界面临时字段，坐标取整，空映射不落库 */
export function buildDefinition(source: WorkflowDefinition): WorkflowDefinition {
  return {
    name: source.name || '',
    description: source.description || '',
    failStrategy: source.failStrategy || 'ABORT',
    nodes: (source.nodes || []).map((node) => ({
      id: node.id,
      type: node.type,
      name: node.name,
      config: { ...(node.config || {}) },
      x: typeof node.x === 'number' ? Math.round(node.x) : undefined,
      y: typeof node.y === 'number' ? Math.round(node.y) : undefined,
      ...(node.failStrategy ? { failStrategy: node.failStrategy } : {})
    })),
    edges: (source.edges || []).map((edge) => ({
      from: edge.from,
      to: edge.to,
      condition: (edge.condition || '').trim(),
      label: (edge.label || '').trim(),
      ...(edge.mapping && Object.keys(edge.mapping).length ? { mapping: { ...edge.mapping } } : {})
    }))
  }
}

export function normalizeDefinition(source?: WorkflowDefinition): WorkflowDefinition {
  return buildDefinition({
    name: source?.name,
    description: source?.description,
    failStrategy: source?.failStrategy || 'ABORT',
    nodes: source?.nodes || [],
    edges: source?.edges || []
  })
}

/** 空白画布：后端要求唯一 input 入口与唯一 output 出口，故初始化最小可保存链路 */
export function minimalDefinition(name: string, description = ''): WorkflowDefinition {
  return buildDefinition({
    name,
    description,
    failStrategy: 'ABORT',
    nodes: [
      { id: 'n1', type: 'input', name: '数据接入', config: {}, x: 16, y: 110 },
      { id: 'n2', type: 'output', name: '结果输出', config: {}, x: 260, y: 110 }
    ],
    edges: [{ from: 'n1', to: 'n2', condition: '', label: '上游节点输出' }]
  })
}

function error(code: string, message: string, nodeId: string | null): WorkflowIssue {
  return { code, message, nodeId, level: 'ERROR' }
}

function label(node: WorkflowNode): string {
  return node.name || node.id
}

/**
 * 保存前本地预检：覆盖入口/出口、条件分支、并行分支、聚合、子流程与环路。
 * 后端 WorkflowDslValidator 仍是最终口径，这里只做即时提示。
 */
export function localCheck(definition: WorkflowDefinition): WorkflowIssue[] {
  const issues: WorkflowIssue[] = []
  const nodes = definition?.nodes || []
  const edges = definition?.edges || []
  if (!nodes.length) {
    return [error('LOCAL_NODES_EMPTY', '画布为空，请从左侧节点库添加节点', null)]
  }
  const nodeMap = new Map(nodes.map((node) => [node.id, node]))
  const validEdges: WorkflowEdge[] = []
  const seen = new Set<string>()
  edges.forEach((edge) => {
    if (!nodeMap.has(edge.from) || !nodeMap.has(edge.to)) {
      issues.push(error('LOCAL_EDGE_ENDPOINT', `连线 ${edge.from} → ${edge.to} 引用了不存在的节点`, edge.from))
      return
    }
    if (edge.from === edge.to) {
      issues.push(error('LOCAL_EDGE_SELF', `节点「${label(nodeMap.get(edge.from) as WorkflowNode)}」不能连向自身`, edge.from))
      return
    }
    const key = `${edge.from}->${edge.to}`
    if (seen.has(key)) {
      issues.push(error('LOCAL_EDGE_DUPLICATE', `连线 ${edge.from} → ${edge.to} 重复定义`, edge.from))
      return
    }
    seen.add(key)
    validEdges.push(edge)
  })

  const outgoing = new Map<string, WorkflowEdge[]>()
  const incoming = new Map<string, WorkflowEdge[]>()
  nodes.forEach((node) => {
    outgoing.set(node.id, [])
    incoming.set(node.id, [])
  })
  validEdges.forEach((edge) => {
    outgoing.get(edge.from)?.push(edge)
    incoming.get(edge.to)?.push(edge)
  })

  const starts = nodes.filter((node) => (incoming.get(node.id) || []).length === 0)
  const ends = nodes.filter((node) => (outgoing.get(node.id) || []).length === 0)
  if (starts.length !== 1) {
    issues.push(error('LOCAL_START_COUNT', `流程需且仅需一个入口节点（无入线），当前 ${starts.length} 个`, null))
  } else if (starts[0].type !== 'input') {
    issues.push(error('LOCAL_START_TYPE', `入口节点「${label(starts[0])}」类型必须为「数据接入」`, starts[0].id))
  }
  if (ends.length !== 1) {
    issues.push(error('LOCAL_END_COUNT', `流程需且仅需一个出口节点（无出线），当前 ${ends.length} 个`, null))
  } else if (ends[0].type !== 'output') {
    issues.push(error('LOCAL_END_TYPE', `出口节点「${label(ends[0])}」类型必须为「结果输出」`, ends[0].id))
  }

  nodes.forEach((node) => {
    const outs = outgoing.get(node.id) || []
    const ins = incoming.get(node.id) || []
    if (node.type === 'cond') {
      if (outs.length < 2) {
        issues.push(error('LOCAL_COND_OUT', `条件分支「${label(node)}」至少需要 2 条出线，当前 ${outs.length} 条`, node.id))
      }
      const conditions = outs.filter((edge) => (edge.condition || '').trim()).length
      if (conditions === 0) {
        issues.push(error('LOCAL_COND_NO_CONDITION', `条件分支「${label(node)}」至少需要 1 条带条件表达式的出线`, node.id))
      }
      if (outs.length - conditions > 1) {
        issues.push(error('LOCAL_COND_DEFAULT', `条件分支「${label(node)}」最多只能有 1 条默认出线`, node.id))
      }
    } else if (node.type === 'fork') {
      if (outs.length < 2) {
        issues.push(error('LOCAL_FORK_OUT', `并行分支「${label(node)}」至少需要 2 条出线，当前 ${outs.length} 条`, node.id))
      }
      if (outs.some((edge) => (edge.condition || '').trim())) {
        issues.push(error('LOCAL_FORK_CONDITION', `并行分支「${label(node)}」的出线不支持条件表达式`, node.id))
      }
    } else if (node.type === 'agg' && ins.length < 2) {
      issues.push(error('LOCAL_AGG_IN', `结果聚合「${label(node)}」至少需要 2 条入线，当前 ${ins.length} 条`, node.id))
    } else if (node.type === 'subflow' && !node.config?.workflowId) {
      issues.push(error('LOCAL_SUBFLOW', `子流程节点「${label(node)}」缺少流程引用配置`, node.id))
    }
  })

  if (hasCycle(nodes, validEdges)) {
    issues.push(error('LOCAL_CYCLE', '流程存在环路，无法形成有向无环图', null))
  }

  if (starts.length === 1) {
    const reachable = new Set<string>()
    const queue = [starts[0].id]
    while (queue.length) {
      const current = queue.shift() as string
      if (reachable.has(current)) {
        continue
      }
      reachable.add(current)
      ;(outgoing.get(current) || []).forEach((edge) => queue.push(edge.to))
    }
    nodes.filter((node) => !reachable.has(node.id)).forEach((node) => {
      issues.push(error('LOCAL_UNREACHABLE', `节点「${label(node)}」无法从入口到达`, node.id))
    })
  }

  if (ends.length === 1) {
    const reachable = new Set<string>()
    const queue = [ends[0].id]
    while (queue.length) {
      const current = queue.shift() as string
      if (reachable.has(current)) {
        continue
      }
      reachable.add(current)
      ;(incoming.get(current) || []).forEach((edge) => queue.push(edge.from))
    }
    nodes.filter((node) => !reachable.has(node.id)).forEach((node) => {
      issues.push(error('LOCAL_UNREACHABLE_END', `节点「${label(node)}」无法到达出口`, node.id))
    })
  }

  return issues
}
