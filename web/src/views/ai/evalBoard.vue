<template>
  <div class="card">
    <div class="eb-hd">
      <div>
        <div class="sec-title">RAG 评测看板</div>
      </div>
      <div class="eb-ctrl">
        <select v-model="libId" @change="loadBoard">
          <option value="">全部知识库</option>
          <option v-for="lib in libs" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
        </select>
        <select v-model.number="limit" @change="loadBoard">
          <option :value="10">最近 10 批次</option>
          <option :value="20">最近 20 批次</option>
          <option :value="50">最近 50 批次</option>
        </select>
        <button class="btn ghost small" :disabled="loading" @click="loadBoard">刷新</button>
      </div>
    </div>

    <div class="stat-row" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ pct(board?.latest?.hitRate) }}</div>
        <div class="lbl">最近命中率</div>
      </div>
      <div class="stat green">
        <div class="num">{{ pct(board?.latest?.recallRate) }}</div>
        <div class="lbl">最近要点召回率</div>
      </div>
      <div class="stat" :class="{ amber: board?.latest && board.latest.citationCaseCount === 0 }">
        <div class="num">{{ pct(board?.latest?.citationAccuracy) }}</div>
        <div class="lbl">最近引用准确率</div>
      </div>
      <div class="stat">
        <div class="num">{{ fmt(board?.latest?.avgLatencyMs) }} ms</div>
        <div class="lbl">最近平均耗时</div>
      </div>
      <div class="stat">
        <div class="num">{{ fmt(board?.latest?.caseTotal) }}</div>
        <div class="lbl">最近参与题数</div>
      </div>
    </div>

    <div class="eb-panel">
      <div class="eb-panel-hd">
        <span class="sec-title">指标趋势</span>
        <div class="eb-legend">
          <span><i class="hit"></i>命中率</span>
          <span><i class="recall"></i>召回率</span>
          <span><i class="citation"></i>引用准确率</span>
        </div>
      </div>
      <div v-if="trend.length" class="eb-chart">
        <div v-for="point in trend" :key="point.id" class="eb-group">
          <div class="eb-bars">
            <div
              class="eb-bar hit"
              :style="{ height: barHeight(point.hitRate) }"
              :title="`${point.batchNo} 命中率 ${pct(point.hitRate)}`"
            ></div>
            <div
              class="eb-bar recall"
              :style="{ height: barHeight(point.recallRate) }"
              :title="`${point.batchNo} 召回率 ${pct(point.recallRate)}`"
            ></div>
            <div
              v-if="point.citationAccuracy !== null && point.citationAccuracy !== undefined"
              class="eb-bar citation"
              :style="{ height: barHeight(point.citationAccuracy) }"
              :title="`${point.batchNo} 引用准确率 ${pct(point.citationAccuracy)}`"
            ></div>
          </div>
          <div class="eb-x" :title="`${point.batchNo} ${formatTime(point.createTime)}`">
            {{ shortTime(point.createTime) }}
          </div>
        </div>
      </div>
      <div v-else class="eb-empty">暂无评测批次，请先在「RAG 评测」执行一次评测</div>
    </div>

    <div class="eb-panel" style="margin-top: 14px">
      <div class="eb-panel-hd">
        <span class="sec-title">批次明细</span>
      </div>
      <table class="eb-tb">
        <thead>
          <tr>
            <th>批次号</th>
            <th style="width: 150px">评测时间</th>
            <th style="width: 130px">检索范围</th>
            <th class="num" style="width: 60px">TopK</th>
            <th class="num" style="width: 60px">题数</th>
            <th class="num" style="width: 80px">命中率</th>
            <th class="num" style="width: 90px">召回率</th>
            <th class="num" style="width: 100px">引用准确率</th>
            <th style="width: 100px">检索方式</th>
            <th class="num" style="width: 90px">平均耗时</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="batch in recentBatches" :key="batch.id">
            <td>{{ batch.batchNo }}</td>
            <td>{{ formatTime(batch.createTime) }}</td>
            <td>{{ batch.libName }}</td>
            <td class="num">{{ batch.topK }}</td>
            <td class="num">{{ batch.caseTotal }}</td>
            <td class="num">{{ pct(batch.hitRate) }}</td>
            <td class="num">{{ pct(batch.recallRate) }}</td>
            <td class="num">{{ pct(batch.citationAccuracy) }}</td>
            <td>{{ batch.retrievalMethodName }}</td>
            <td class="num">{{ fmt(batch.avgLatencyMs) }} ms</td>
          </tr>
          <tr v-if="!recentBatches.length">
            <td colspan="10" class="eb-empty">暂无评测批次</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="eb-cols">
      <div class="eb-panel">
        <div class="eb-panel-hd">
          <span class="sec-title">按知识库聚合</span>
        </div>
        <table class="eb-tb">
          <thead>
            <tr>
              <th>检索范围</th>
              <th class="num">批次数</th>
              <th class="num">题数合计</th>
              <th class="num">命中率</th>
              <th class="num">召回率</th>
              <th class="num">引用准确率</th>
              <th class="num">平均耗时</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in board?.byLib || []" :key="row.key">
              <td>{{ row.name }}</td>
              <td class="num">{{ fmt(row.batchCount) }}</td>
              <td class="num">{{ fmt(row.caseTotal) }}</td>
              <td class="num">{{ pct(row.hitRate) }}</td>
              <td class="num">{{ pct(row.recallRate) }}</td>
              <td class="num">{{ pct(row.citationAccuracy) }}</td>
              <td class="num">{{ fmt(row.avgLatencyMs) }} ms</td>
            </tr>
            <tr v-if="!(board?.byLib || []).length">
              <td colspan="7" class="eb-empty">暂无可聚合批次</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="eb-panel">
        <div class="eb-panel-hd">
          <span class="sec-title">按检索方式聚合</span>
        </div>
        <table class="eb-tb">
          <thead>
            <tr>
              <th>检索方式</th>
              <th class="num">批次数</th>
              <th class="num">题数合计</th>
              <th class="num">命中率</th>
              <th class="num">召回率</th>
              <th class="num">引用准确率</th>
              <th class="num">平均耗时</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in board?.byMethod || []" :key="row.key">
              <td>{{ row.name }}</td>
              <td class="num">{{ fmt(row.batchCount) }}</td>
              <td class="num">{{ fmt(row.caseTotal) }}</td>
              <td class="num">{{ pct(row.hitRate) }}</td>
              <td class="num">{{ pct(row.recallRate) }}</td>
              <td class="num">{{ pct(row.citationAccuracy) }}</td>
              <td class="num">{{ fmt(row.avgLatencyMs) }} ms</td>
            </tr>
            <tr v-if="!(board?.byMethod || []).length">
              <td colspan="7" class="eb-empty">暂无可聚合批次</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="eb-panel" style="margin-top: 14px">
      <div class="eb-panel-hd">
        <span class="sec-title">批次对比</span>
      </div>
      <div class="eb-compare-ctrl">
        <span class="k">基准批次</span>
        <select v-model="baseId">
          <option value="">请选择</option>
          <option v-for="batch in recentBatches" :key="batch.id" :value="batch.id">
            {{ batch.batchNo }} · {{ formatTime(batch.createTime) }}
          </option>
        </select>
        <span class="k">对比批次</span>
        <select v-model="targetId">
          <option value="">请选择</option>
          <option v-for="batch in recentBatches" :key="batch.id" :value="batch.id">
            {{ batch.batchNo }} · {{ formatTime(batch.createTime) }}
          </option>
        </select>
        <button class="btn primary small" :disabled="compareLoading" @click="runCompare">
          {{ compareLoading ? '对比中…' : '开始对比' }}
        </button>
      </div>

      <template v-if="compare">
        <div v-if="compare.warnings?.length" class="eb-warn">
          <div v-for="item in compare.warnings" :key="item">{{ item }}</div>
        </div>
        <table class="eb-tb">
          <thead>
            <tr>
              <th>指标</th>
              <th class="num">基准</th>
              <th class="num">对比</th>
              <th class="num">变化</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>命中率</td>
              <td class="num">{{ pct(compare.base?.hitRate) }}</td>
              <td class="num">{{ pct(compare.target?.hitRate) }}</td>
              <td class="num" :class="diffClass(compare.delta?.hitRate)">{{ pp(compare.delta?.hitRate) }}</td>
            </tr>
            <tr>
              <td>要点召回率</td>
              <td class="num">{{ pct(compare.base?.recallRate) }}</td>
              <td class="num">{{ pct(compare.target?.recallRate) }}</td>
              <td class="num" :class="diffClass(compare.delta?.recallRate)">{{ pp(compare.delta?.recallRate) }}</td>
            </tr>
            <tr>
              <td>引用准确率</td>
              <td class="num">{{ pct(compare.base?.citationAccuracy) }}</td>
              <td class="num">{{ pct(compare.target?.citationAccuracy) }}</td>
              <td class="num" :class="diffClass(compare.delta?.citationAccuracy)">
                {{ pp(compare.delta?.citationAccuracy) }}
              </td>
            </tr>
            <tr>
              <td>平均耗时</td>
              <td class="num">{{ fmt(compare.base?.avgLatencyMs) }} ms</td>
              <td class="num">{{ fmt(compare.target?.avgLatencyMs) }} ms</td>
              <td class="num" :class="diffClass(compare.delta?.avgLatencyMs, true)">
                {{ signed(compare.delta?.avgLatencyMs, ' ms') }}
              </td>
            </tr>
            <tr>
              <td>参与题数</td>
              <td class="num">{{ fmt(compare.base?.caseTotal) }}</td>
              <td class="num">{{ fmt(compare.target?.caseTotal) }}</td>
              <td class="num">{{ signed(compare.delta?.caseTotal) }}</td>
            </tr>
          </tbody>
        </table>

        <div class="eb-chips">
          <span class="eb-chip red">新增未命中 {{ fmt(counts.newlyMiss) }}</span>
          <span class="eb-chip red">要点下降 {{ fmt(counts.declined) }}</span>
          <span class="eb-chip amber">仍未命中 {{ fmt(counts.stillMiss) }}</span>
          <span class="eb-chip green">新增命中 {{ fmt(counts.newlyHit) }}</span>
          <span class="eb-chip green">要点提升 {{ fmt(counts.improved) }}</span>
          <span class="eb-chip">持平 {{ fmt(counts.same) }}</span>
          <span class="eb-chip">仅基准批次 {{ fmt(counts.onlyInBase) }}</span>
          <span class="eb-chip">仅对比批次 {{ fmt(counts.onlyInTarget) }}</span>
        </div>

        <div class="eb-filter">
          <select v-model="changeFilter">
            <option value="">全部变化</option>
            <option v-for="item in changeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
        </div>
        <table class="eb-tb">
          <thead>
            <tr>
              <th>问题</th>
              <th style="width: 190px">基准批次</th>
              <th style="width: 190px">对比批次</th>
              <th style="width: 110px">变化</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(item, index) in filteredItems" :key="`${item.question}-${index}`">
              <td>{{ item.question }}</td>
              <td>{{ sideText(item.baseHit, item.baseRecall) }}</td>
              <td>{{ sideText(item.targetHit, item.targetRecall) }}</td>
              <td>
                <span class="tag" :class="changeTag(item.change)">{{ changeLabel(item.change) }}</span>
              </td>
            </tr>
            <tr v-if="!filteredItems.length">
              <td colspan="4" class="eb-empty">该变化分类下暂无题目</td>
            </tr>
          </tbody>
        </table>
      </template>
      <div v-else class="eb-empty">选择两个批次后可查看指标差与逐题变化</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchKbLibs } from '@/api/kb'
import { fetchRagEvalBoard, fetchRagEvalCompare } from '@/api/ai'
import { toast } from '@/utils/feedback'

const changeOptions = [
  { code: 'NEWLY_MISS', name: '新增未命中' },
  { code: 'DECLINED', name: '要点下降' },
  { code: 'STILL_MISS', name: '仍未命中' },
  { code: 'NEWLY_HIT', name: '新增命中' },
  { code: 'IMPROVED', name: '要点提升' },
  { code: 'SAME', name: '持平' },
  { code: 'ADDED', name: '仅对比批次' },
  { code: 'REMOVED', name: '仅基准批次' }
]

const libs = ref<any[]>([])
const libId = ref<number | ''>('')
const limit = ref(20)
const loading = ref(false)
const board = ref<any>(null)
const compare = ref<any>(null)
const compareLoading = ref(false)
const baseId = ref<number | ''>('')
const targetId = ref<number | ''>('')
const changeFilter = ref('')

const trend = computed<any[]>(() => board.value?.trend || [])
const recentBatches = computed<any[]>(() => [...trend.value].reverse())
const counts = computed(() => compare.value?.counts || {})
const filteredItems = computed<any[]>(() =>
  (compare.value?.items || []).filter((item: any) => !changeFilter.value || item.change === changeFilter.value)
)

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
  const num = Number(value) * 100
  return `${num > 0 ? '+' : ''}${num.toFixed(1)}pp`
}

function signed(value?: number | null, unit = '') {
  if (value === null || value === undefined) {
    return '—'
  }
  const num = Number(value)
  return `${num > 0 ? '+' : ''}${num.toLocaleString('zh-CN')}${unit}`
}

function diffClass(value?: number | null, inverse = false) {
  if (value === null || value === undefined || Number(value) === 0) {
    return ''
  }
  const positive = Number(value) > 0
  return positive === !inverse ? 'up' : 'down'
}

function barHeight(value?: number | null) {
  const ratio = Math.min(1, Math.max(0, Number(value) || 0))
  return `${Math.max(2, Math.round(ratio * 100))}%`
}

function shortTime(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(11, 16) : '—'
}

function formatTime(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function sideText(hit?: number | null, recall?: number | null) {
  if (hit === null || hit === undefined) {
    return '未参与'
  }
  return `${hit === 1 ? '命中' : '未命中'} · 召回 ${pct(recall)}`
}

function changeLabel(code?: string | null) {
  return changeOptions.find((item) => item.code === code)?.name || code || '—'
}

function changeTag(code?: string | null) {
  if (code === 'NEWLY_MISS' || code === 'DECLINED') {
    return 'red'
  }
  if (code === 'STILL_MISS') {
    return 'amber'
  }
  if (code === 'NEWLY_HIT' || code === 'IMPROVED') {
    return 'green'
  }
  return 'gray'
}

async function loadBoard() {
  loading.value = true
  try {
    board.value = await fetchRagEvalBoard({
      limit: limit.value,
      libId: libId.value === '' ? undefined : Number(libId.value)
    })
    compare.value = null
    changeFilter.value = ''
  } finally {
    loading.value = false
  }
}

async function runCompare() {
  if (baseId.value === '' || targetId.value === '') {
    toast('请选择两个评测批次', 'warn')
    return
  }
  if (baseId.value === targetId.value) {
    toast('请选择不同的批次进行对比', 'warn')
    return
  }
  compareLoading.value = true
  try {
    compare.value = await fetchRagEvalCompare({
      baseId: Number(baseId.value),
      targetId: Number(targetId.value)
    })
    changeFilter.value = ''
  } finally {
    compareLoading.value = false
  }
}

onMounted(async () => {
  libs.value = await fetchKbLibs()
  await loadBoard()
})
</script>

<style scoped>
.eb-hd {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.eb-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #9aa8bb;
}

.eb-ctrl {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.eb-ctrl select,
.eb-compare-ctrl select,
.eb-filter select {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  background: #fff;
  color: #374151;
  font-family: inherit;
}

.eb-panel {
  border: 1px solid #e8e6dc;
  border-radius: 10px;
  background: #fbfbf8;
  padding: 14px 16px;
}

.eb-panel-hd {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
}

.eb-hint {
  font-size: 11.5px;
  color: #9aa8bb;
}

.eb-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-top: 14px;
}

.eb-legend {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 11.5px;
  color: #6b7280;
}

.eb-legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.eb-legend i {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  display: inline-block;
}

.eb-legend i.hit {
  background: #2f7d6a;
}

.eb-legend i.recall {
  background: #3f6fa8;
}

.eb-legend i.citation {
  background: #b87810;
}

.eb-chart {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  height: 190px;
  padding-top: 8px;
  overflow-x: auto;
}

.eb-group {
  flex: 1;
  min-width: 52px;
  height: 100%;
  display: flex;
  flex-direction: column;
}

.eb-bars {
  flex: 1;
  display: flex;
  align-items: flex-end;
  gap: 3px;
}

.eb-bar {
  flex: 1;
  min-height: 2px;
  border-radius: 3px 3px 0 0;
  transition: height 0.2s ease;
}

.eb-bar.hit {
  background: linear-gradient(180deg, #2f7d6a, #79b8a6);
}

.eb-bar.recall {
  background: linear-gradient(180deg, #3f6fa8, #8fb4d9);
}

.eb-bar.citation {
  background: linear-gradient(180deg, #b87810, #e2b76a);
}

.eb-x {
  margin-top: 6px;
  font-size: 10.5px;
  color: #9aa8bb;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.eb-tb {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.eb-tb th,
.eb-tb td {
  padding: 8px 10px;
  border-bottom: 1px solid #f0ede3;
  text-align: left;
  color: #374151;
}

.eb-tb th {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}

.eb-tb .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.eb-tb .up {
  color: #0f6e56;
  font-weight: 600;
}

.eb-tb .down {
  color: #a32d2d;
  font-weight: 600;
}

.eb-compare-ctrl {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.eb-compare-ctrl .k {
  font-size: 12px;
  color: #6b7280;
}

.eb-warn {
  margin-bottom: 10px;
  padding: 8px 12px;
  border: 1px solid #e8d5a8;
  border-radius: 8px;
  background: #fdf6e3;
  font-size: 12px;
  color: #8a5a00;
  line-height: 1.7;
}

.eb-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 12px 0;
}

.eb-chip {
  padding: 4px 10px;
  border: 1px solid #e8e6dc;
  border-radius: 999px;
  background: #fff;
  font-size: 11.5px;
  color: #6b7280;
  font-variant-numeric: tabular-nums;
}

.eb-chip.red {
  border-color: #eec9c9;
  color: #a32d2d;
  background: #fdf3f3;
}

.eb-chip.amber {
  border-color: #e8d5a8;
  color: #8a5a00;
  background: #fdf6e3;
}

.eb-chip.green {
  border-color: #c9e2d8;
  color: #0f6e56;
  background: #f2faf7;
}

.eb-filter {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 8px;
}

.eb-empty {
  padding: 18px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
}

@media (max-width: 1280px) {
  .eb-cols {
    grid-template-columns: 1fr;
  }
}
</style>

<style scoped>
@media (max-width: 900px) {
  .eb-cols {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
