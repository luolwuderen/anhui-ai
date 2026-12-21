<template>
  <div class="modal-mask">
    <div class="modal" style="width: 1000px">
      <div class="modal-head">
        <span>{{ title }} · {{ projectName }}</span>
        <span class="x" @click="$emit('close')">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="loading" class="pi-state">加载中…</div>
        <div v-else-if="error" class="pi-state pi-err">{{ error }}</div>
        <template v-else>
          <table v-if="mode === 'rules'" class="pi-tb">
            <thead>
              <tr>
                <th style="width: 17%">审核维度</th>
                <th style="width: 10%">规则编号</th>
                <th style="width: 8%">风险</th>
                <th style="width: 10%">AI 结论</th>
                <th style="width: 33%">判定依据</th>
                <th style="width: 12%">人工确认</th>
                <th style="width: 10%">依据定位</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in list" :key="row.id">
                <td>
                  <b>{{ row.dim || '—' }}</b>
                  <div v-if="row.ruleDesc" class="sub" :title="row.ruleDesc">{{ row.ruleDesc }}</div>
                </td>
                <td class="mono">{{ row.ruleCode || '—' }}</td>
                <td>
                  <span class="tag" :class="riskColor(row.riskLevel)">{{ riskLabel(row.riskLevel) }}</span>
                </td>
                <td>
                  <span class="tag" :class="conclusionColor(row.conclusion)">{{ conclusionLabel(row.conclusion) }}</span>
                </td>
                <td class="basis" :title="row.basis || ''">{{ row.basis || row.summary || '—' }}</td>
                <td>
                  <template v-if="row.confirmed === 1">
                    <span class="tag" :class="conclusionColor(row.confirmResult)">{{ conclusionLabel(row.confirmResult) }}</span>
                    <div v-if="row.confirmOpinion" class="sub" :title="row.confirmOpinion">{{ row.confirmOpinion }}</div>
                  </template>
                  <span v-else class="muted">待确认</span>
                </td>
                <td class="sub" :title="row.locationField || ''">{{ row.locationFile || row.locationField || '—' }}</td>
              </tr>
              <tr v-if="!list.length">
                <td colspan="7" class="pi-empty">该任务最新一轮执行尚未生成此项目的规则命中记录</td>
              </tr>
            </tbody>
          </table>

          <table v-else-if="mode === 'indicators'" class="pi-tb">
            <thead>
              <tr>
                <th style="width: 24%">指标</th>
                <th style="width: 14%">提取值</th>
                <th style="width: 26%">来源文档</th>
                <th style="width: 10%">置信度</th>
                <th style="width: 12%">状态</th>
                <th style="width: 14%">轮次</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in list" :key="row.indicatorCode">
                <td>
                  <b>{{ row.indicatorName || row.indicatorCode }}</b>
                  <div class="sub mono">{{ row.indicatorCode }}</div>
                </td>
                <td class="mono">
                  <template v-if="row.valueText">{{ row.valueText }}<span class="unit">{{ row.unit || '' }}</span></template>
                  <span v-else class="muted">未提取</span>
                </td>
                <td class="sub" :title="row.sourceFragment || ''">
                  {{ row.sourceDoc || '—' }}<span v-if="row.sourcePage"> · 第 {{ row.sourcePage }} 页</span>
                </td>
                <td>
                  <span v-if="row.confidence !== null && row.confidence !== undefined">
                    {{ Math.round(Number(row.confidence) * 100) }}%
                  </span>
                  <span v-else class="muted">—</span>
                </td>
                <td>
                  <span v-if="row.valueText" class="tag green">已提取</span>
                  <span v-else class="tag gray" :title="row.missingReason || ''">未取到</span>
                  <span v-if="row.corrected === 1" class="tag amber" style="margin-left: 4px">人工修正</span>
                </td>
                <td class="sub">第 {{ row.roundNo || 1 }} 轮</td>
              </tr>
              <tr v-if="!list.length">
                <td colspan="6" class="pi-empty">该项目尚未提取指标值</td>
              </tr>
            </tbody>
          </table>

          <div v-else class="pi-kb">
            <div v-for="(row, index) in list" :key="index" class="pi-kb-item">
              <div class="pi-kb-h">
                <b>{{ row.docName || '未命名文档' }}</b>
                <span class="sub">{{ row.libName || '知识库' }} · 第 {{ row.pageNo || 1 }} 页</span>
                <span class="pi-kb-score">得分 {{ scoreText(row.score) }}</span>
              </div>
              <p>{{ row.content }}</p>
            </div>
            <div v-if="!list.length" class="pi-state">
              {{ knowledgeEmptyText }}
            </div>
          </div>
        </template>
      </div>
      <div class="modal-foot">
        <span class="pi-hint">{{ hint }}</span>
        <button class="btn ghost small" @click="$emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchProjectIndicators, fetchProjectKnowledge, fetchProjectRuleHits } from '@/api/exec'

type Mode = 'rules' | 'indicators' | 'knowledge'

const props = defineProps<{
  mode: Mode
  taskId: number
  projectId: number
  projectName: string
}>()

defineEmits<{ (e: 'close'): void }>()

const loading = ref(true)
const error = ref('')
const list = ref<any[]>([])
const knowledgeScope = ref('')
const knowledgeLibName = ref('')

const title = computed(() => {
  if (props.mode === 'rules') {
    return '规则命中明细'
  }
  return props.mode === 'indicators' ? '指标提取值' : '项目知识库'
})

const hint = computed(() => {
  if (props.mode === 'rules') {
    return '数据来源：任务最近一轮执行的规则审核项（含 AI 结论与人工确认）'
  }
  if (props.mode === 'indicators') {
    return '数据来源：指标提取结果，人工修正值优先，其次取最新轮次'
  }
  return knowledgeScope.value === 'PROJECT'
    ? `检索范围：项目知识库「${knowledgeLibName.value || '—'}」，以项目名称检索相关片段`
    : '检索范围：该项目暂无项目级知识库，已回落到全库检索'
})

const knowledgeEmptyText = computed(() => {
  return knowledgeScope.value === 'PROJECT'
    ? `项目知识库「${knowledgeLibName.value || '—'}」未检索到与「${props.projectName}」相关的片段`
    : `知识库未检索到与「${props.projectName}」相关的片段（可能尚未入库相关制度或项目材料）`
})

function riskLabel(level?: string) {
  return { HIGH: '高风险', MID: '中风险', LOW: '低风险' }[level || ''] || level || '—'
}

function riskColor(level?: string) {
  return { HIGH: 'red', MID: 'amber', LOW: 'gray' }[level || ''] || 'gray'
}

function conclusionLabel(conclusion?: string) {
  return (
    { PASS: '通过', FAIL: '不通过', INSUFFICIENT: '材料不足' }[conclusion || ''] || conclusion || '—'
  )
}

function conclusionColor(conclusion?: string) {
  return { PASS: 'green', FAIL: 'red', INSUFFICIENT: 'amber' }[conclusion || ''] || 'gray'
}

function scoreText(score?: number) {
  if (score === null || score === undefined) {
    return '—'
  }
  return `${Math.round(Number(score) * 1000) / 10}%`
}

onMounted(async () => {
  try {
    if (props.mode === 'rules') {
      list.value = (await fetchProjectRuleHits(props.taskId, props.projectId)) || []
    } else if (props.mode === 'indicators') {
      list.value = (await fetchProjectIndicators(props.taskId, props.projectId)) || []
    } else {
      const res = await fetchProjectKnowledge(props.taskId, props.projectId)
      list.value = res?.results || []
      knowledgeScope.value = res?.scope || ''
      knowledgeLibName.value = res?.libName || ''
    }
  } catch (e: any) {
    error.value = e?.message || '数据加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.pi-state {
  padding: 26px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}

.pi-err {
  color: #b42318;
}

.pi-tb {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

.pi-tb th,
.pi-tb td {
  padding: 8px 9px;
  border-bottom: 1px solid #f1f4f8;
  text-align: left;
  vertical-align: top;
}

.pi-tb th {
  background: #f7f9fc;
  color: #64748b;
  font-weight: 500;
  white-space: nowrap;
}

.pi-tb td {
  color: #374151;
  line-height: 1.55;
}

.pi-tb .mono {
  font-family: Consolas, monospace;
  font-size: 11.5px;
}

.pi-tb .basis {
  max-width: 320px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
}

.pi-tb .sub {
  font-size: 11px;
  color: #9ca3af;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 260px;
}

.pi-tb .muted {
  color: #9ca3af;
}

.pi-tb .unit {
  margin-left: 2px;
  color: #6b7280;
}

.pi-empty {
  text-align: center;
  color: #9ca3af;
  padding: 22px 0;
}

.pi-kb {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 460px;
  overflow: auto;
}

.pi-kb-item {
  border: 1px solid #e9eef4;
  border-radius: 10px;
  padding: 10px 12px;
  background: #fbfcfe;
}

.pi-kb-h {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
  color: #1f2937;
}

.pi-kb-h .sub {
  font-size: 11px;
  color: #9ca3af;
}

.pi-kb-score {
  margin-left: auto;
  font-size: 11px;
  color: #185fa5;
  background: #eaf2fc;
  border-radius: 999px;
  padding: 1px 8px;
}

.pi-kb-item p {
  margin: 7px 0 0;
  font-size: 12px;
  color: #4b5563;
  line-height: 1.7;
}

.pi-hint {
  margin-right: auto;
  font-size: 11px;
  color: #9ca3af;
}
</style>
