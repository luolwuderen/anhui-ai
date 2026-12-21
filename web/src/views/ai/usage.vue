<template>
  <div class="card">
    <div class="ai-hd">
      <div>
        <div class="sec-title">模型用量与成本看板</div>
      </div>
      <div class="ai-ctrl">
        <select v-model.number="days" @change="load">
          <option :value="7">近 7 天</option>
          <option :value="14">近 14 天</option>
          <option :value="30">近 30 天</option>
          <option :value="60">近 60 天</option>
        </select>
        <button class="btn ghost small" :disabled="loading" @click="load">刷新</button>
        <button class="btn primary small" @click="exportCsv">导出 CSV</button>
      </div>
    </div>

    <div class="stat-row" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ fmtToken(summary?.today?.totalTokens) }}</div>
        <div class="lbl">今日 token</div>
      </div>
      <div class="stat">
        <div class="num">{{ fmtToken(summary?.month?.totalTokens) }}</div>
        <div class="lbl">本月 token</div>
      </div>
      <div class="stat">
        <div class="num">{{ fmtToken(summary?.total?.totalTokens) }}</div>
        <div class="lbl">累计 token</div>
      </div>
      <div class="stat green">
        <div class="num">{{ summary?.month?.successRate ?? 0 }}%</div>
        <div class="lbl">本月成功率</div>
      </div>
      <div class="stat" :class="{ amber: (summary?.month?.rateLimitedCalls || 0) > 0 }">
        <div class="num">{{ fmt(summary?.month?.rateLimitedCalls) }}</div>
        <div class="lbl">本月 429 次数</div>
      </div>
    </div>

    <div class="ai-grid">
      <div class="ai-panel">
        <div class="sec-title">配额余量</div>
        <div class="ai-quota">
          <div class="ai-quota-row">
            <span class="k">日配额</span>
            <div class="bar">
              <i
                :class="{ warn: (summary?.quota?.dailyPercent || 0) >= 80, danger: (summary?.quota?.dailyPercent || 0) >= 100 }"
                :style="{ width: barWidth(summary?.quota?.dailyPercent) }"
              ></i>
            </div>
            <span class="v">{{ fmt(summary?.quota?.dailyUsed) }} / {{ fmt(summary?.quota?.dailyLimit) }}</span>
          </div>
          <div class="ai-quota-row">
            <span class="k">月配额</span>
            <div class="bar">
              <i
                :class="{ warn: (summary?.quota?.monthlyPercent || 0) >= 80, danger: (summary?.quota?.monthlyPercent || 0) >= 100 }"
                :style="{ width: barWidth(summary?.quota?.monthlyPercent) }"
              ></i>
            </div>
            <span class="v">{{ fmt(summary?.quota?.monthlyUsed) }} / {{ fmt(summary?.quota?.monthlyLimit) }}</span>
          </div>
        </div>
        <div class="ai-quota-meta">
          剩余可承载约 <b>{{ fmt(summary?.quota?.remainingProjects) }}</b> 个项目（单项目
          {{ fmtToken(summary?.quota?.perProjectTokens) }} token）· 并发 {{ summary?.quota?.maxConcurrency ?? '—' }} 路 · TPM
          {{ fmt(summary?.quota?.tpm) }} · RPM {{ summary?.quota?.rpm ?? '—' }}
        </div>
      </div>

      <div class="ai-panel">
        <div class="sec-title">成本与链路</div>
        <div class="ai-mini">
          <div class="ai-mini-item">
            <span class="k">本月成本估算</span>
            <b>{{ costText(summary?.month?.estimatedCost) }}</b>
          </div>
          <div class="ai-mini-item">
            <span class="k">累计成本估算</span>
            <b>{{ costText(summary?.total?.estimatedCost) }}</b>
          </div>
          <div class="ai-mini-item">
            <span class="k">本月降级调用</span>
            <b>{{ fmt(summary?.month?.degradedCalls) }} 次</b>
          </div>
          <div class="ai-mini-item">
            <span class="k">本月平均耗时</span>
            <b>{{ fmt(summary?.month?.avgLatencyMs) }} ms</b>
          </div>
        </div>
        <div class="ai-quota-meta">
          降级链：235B → DeepSeek-v4 → Qwen3.5 → 纯规则兜底；429 时按剩余配额反推可跑项目数并自动降速。
          <template v-if="!(summary?.quota?.costPerMillionTokens > 0)">成本单价未配置（app.ai.quota.cost-per-million-tokens）。</template>
        </div>
      </div>
    </div>

    <div class="ai-panel" style="margin-top: 14px">
      <div class="ai-panel-hd">
        <span class="sec-title">资源队列（隔离）</span>
      </div>
      <table class="ai-tb">
        <thead>
          <tr>
            <th>队列</th>
            <th class="num">并发上限</th>
            <th class="num">排队上限</th>
            <th class="num">运行中</th>
            <th class="num">排队中</th>
            <th class="num">累计拒绝</th>
            <th class="num">累计完成</th>
            <th class="num">最长等待</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in queues" :key="row.type">
            <td>
              <span class="tag blue">{{ row.typeName }}</span>
              <span v-if="!row.enabled" class="ai-hint">（隔离已关闭）</span>
            </td>
            <td class="num">{{ row.concurrency }}</td>
            <td class="num">{{ row.capacity }}</td>
            <td class="num" :class="{ amber: row.active >= row.concurrency }">{{ row.active }}</td>
            <td class="num" :class="{ amber: row.waiting > 0 }">{{ row.waiting }}</td>
            <td class="num" :class="{ danger: row.rejected > 0 }">{{ fmt(row.rejected) }}</td>
            <td class="num">{{ fmt(row.completed) }}</td>
            <td class="num">{{ fmt(row.waitMs) }} ms</td>
          </tr>
          <tr v-if="!queues.length">
            <td colspan="8" class="ai-empty">暂无队列数据</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="ai-panel" style="margin-top: 14px">
      <div class="ai-panel-hd">
        <span class="sec-title">token 消耗趋势</span>
      </div>
      <div v-if="trend.length" class="ai-trend">
        <div
          v-for="point in trend"
          :key="point.date"
          class="ai-trend-col"
          :title="`${point.date}：${fmt(point.totalTokens)} token · ${fmt(point.calls)} 次调用 · 429 ${fmt(point.rateLimitedCalls)} 次`"
        >
          <div class="ai-trend-bar-wrap">
            <div class="ai-trend-bar" :style="{ height: barHeight(point.totalTokens) }"></div>
            <span v-if="point.rateLimitedCalls > 0" class="ai-trend-dot"></span>
          </div>
          <div class="ai-trend-x">{{ shortDate(point.date) }}</div>
        </div>
      </div>
      <div v-else class="ai-empty">暂无用量数据</div>
    </div>

    <div class="ai-cols">
      <div class="ai-panel">
        <div class="ai-panel-hd">
          <span class="sec-title">场景分布（本月）</span>
        </div>
        <table class="ai-tb">
          <thead>
            <tr>
              <th>场景</th>
              <th class="num">调用次数</th>
              <th class="num">token</th>
              <th class="num">平均耗时</th>
              <th class="num">降级</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in summary?.scenes || []" :key="row.code">
              <td>
                <span class="tag blue">{{ sceneLabel(row.code) }}</span>
              </td>
              <td class="num">{{ fmt(row.calls) }}</td>
              <td class="num">{{ fmt(row.totalTokens) }}</td>
              <td class="num">{{ fmt(row.avgLatencyMs) }} ms</td>
              <td class="num" :class="{ danger: row.degradedCalls > 0 }">{{ fmt(row.degradedCalls) }}</td>
            </tr>
            <tr v-if="!(summary?.scenes || []).length">
              <td colspan="5" class="ai-empty">本月暂无调用</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="ai-panel">
        <div class="ai-panel-hd">
          <span class="sec-title">模型分布（本月）</span>
        </div>
        <table class="ai-tb">
          <thead>
            <tr>
              <th>模型</th>
              <th class="num">调用次数</th>
              <th class="num">token</th>
              <th class="num">平均耗时</th>
              <th class="num">429</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in summary?.models || []" :key="row.code">
              <td>{{ row.code }}</td>
              <td class="num">{{ fmt(row.calls) }}</td>
              <td class="num">{{ fmt(row.totalTokens) }}</td>
              <td class="num">{{ fmt(row.avgLatencyMs) }} ms</td>
              <td class="num" :class="{ danger: row.rateLimitedCalls > 0 }">{{ fmt(row.rateLimitedCalls) }}</td>
            </tr>
            <tr v-if="!(summary?.models || []).length">
              <td colspan="5" class="ai-empty">本月暂无调用</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="ai-panel" style="margin-top: 14px">
      <div class="ai-panel-hd">
        <span class="sec-title">项目分布 TOP10（本月）</span>
      </div>
      <table class="ai-tb">
        <thead>
          <tr>
            <th>项目</th>
            <th class="num">调用次数</th>
            <th class="num">token</th>
            <th class="num">占本月</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in summary?.projects || []" :key="row.projectId ?? 'none'">
            <td>{{ row.projectName }}</td>
            <td class="num">{{ fmt(row.calls) }}</td>
            <td class="num">{{ fmt(row.totalTokens) }}</td>
            <td class="num">{{ share(row.totalTokens) }}</td>
          </tr>
          <tr v-if="!(summary?.projects || []).length">
            <td colspan="4" class="ai-empty">暂无项目维度用量</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchDicts } from '@/api/system'
import { fetchAiUsageSummary, fetchResourceQueues, exportAiUsage } from '@/api/ai'
import type { DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const days = ref(14)
const loading = ref(false)
const summary = ref<any>(null)
const queues = ref<any[]>([])
const dicts = ref<DictMap>({})

const trend = computed<any[]>(() => summary.value?.trend || [])
const trendMax = computed(() => Math.max(1, ...trend.value.map((item) => Number(item.totalTokens) || 0)))

function fmt(value?: number | null) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function fmtToken(value?: number | null) {
  const num = Number(value || 0)
  if (num >= 100_000_000) {
    return `${(num / 100_000_000).toFixed(2)} 亿`
  }
  if (num >= 10_000) {
    return `${(num / 10_000).toFixed(1)} 万`
  }
  return num.toLocaleString('zh-CN')
}

function shortDate(date?: string) {
  return date ? date.slice(5) : ''
}

function barWidth(percent?: number) {
  return `${Math.min(100, Math.max(0, Number(percent) || 0))}%`
}

function barHeight(tokens?: number) {
  const ratio = (Number(tokens) || 0) / trendMax.value
  return `${Math.max(2, Math.round(ratio * 100))}%`
}

function sceneLabel(code?: string | null) {
  if (!code) {
    return '—'
  }
  const hit = (dicts.value.ai_scene || []).find((item) => item.code === code)
  return hit ? hit.name : code
}

function costText(value?: number | string | null) {
  if (!(summary.value?.quota?.costPerMillionTokens > 0)) {
    return '未配置单价'
  }
  return `¥ ${Number(value || 0).toFixed(2)}`
}

function share(tokens?: number) {
  const monthTokens = Number(summary.value?.month?.totalTokens) || 0
  if (!monthTokens) {
    return '—'
  }
  return `${((Number(tokens || 0) / monthTokens) * 100).toFixed(1)}%`
}

async function load() {
  loading.value = true
  try {
    const [summaryData, queueData] = await Promise.all([fetchAiUsageSummary(days.value), fetchResourceQueues()])
    summary.value = summaryData
    queues.value = queueData || []
  } finally {
    loading.value = false
  }
}

async function exportCsv() {
  const blob = await exportAiUsage(days.value)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `模型用量看板-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
  toast('用量明细已导出')
}

onMounted(async () => {
  dicts.value = await fetchDicts(['ai_scene'])
  await load()
})
</script>

<style scoped>
.ai-hd {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.ai-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #9aa8bb;
}

.ai-ctrl {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.ai-ctrl select {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  background: #fff;
  color: #374151;
  font-family: inherit;
}

.ai-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 12px;
}

.ai-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-top: 14px;
}

.ai-panel {
  border: 1px solid #e8e6dc;
  border-radius: 10px;
  background: #fbfbf8;
  padding: 14px 16px;
}

.ai-panel-hd {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
}

.ai-hint {
  font-size: 11.5px;
  color: #9aa8bb;
}

.ai-quota {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 12px 0;
}

.ai-quota-row {
  display: grid;
  grid-template-columns: 52px 1fr 160px;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  color: #6b7280;
}

.ai-quota-row .bar {
  height: 8px;
  border-radius: 6px;
  background: #eeece3;
  overflow: hidden;
}

.ai-quota-row .bar i {
  display: block;
  height: 100%;
  border-radius: 6px;
  background: #0f6e56;
}

.ai-quota-row .bar i.warn {
  background: #b87810;
}

.ai-quota-row .bar i.danger {
  background: #a32d2d;
}

.ai-quota-row .v {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.ai-quota-meta {
  font-size: 11.5px;
  line-height: 1.7;
  color: #6b7280;
}

.ai-mini {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin: 4px 0 10px;
}

.ai-mini-item {
  padding: 10px 12px;
  border: 1px solid #eceae0;
  border-radius: 8px;
  background: #fff;
}

.ai-mini-item .k {
  display: block;
  font-size: 11.5px;
  color: #6b7280;
  margin-bottom: 4px;
}

.ai-mini-item b {
  font-size: 16px;
  color: #1f2937;
  font-variant-numeric: tabular-nums;
}

.ai-trend {
  display: flex;
  align-items: flex-end;
  gap: 6px;
  height: 168px;
  padding-top: 8px;
}

.ai-trend-col {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
}

.ai-trend-bar-wrap {
  position: relative;
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
}

.ai-trend-bar {
  width: 100%;
  border-radius: 4px 4px 0 0;
  background: linear-gradient(180deg, #2f7d6a, #79b8a6);
  transition: height 0.2s ease;
}

.ai-trend-dot {
  position: absolute;
  top: 0;
  right: 2px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #a32d2d;
}

.ai-trend-x {
  margin-top: 6px;
  font-size: 10.5px;
  color: #9aa8bb;
  white-space: nowrap;
}

.ai-tb {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.ai-tb th,
.ai-tb td {
  padding: 8px 10px;
  border-bottom: 1px solid #f0ede3;
  text-align: left;
  color: #374151;
}

.ai-tb th {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}

.ai-tb .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.ai-tb td.danger {
  color: #a32d2d;
}

.ai-empty {
  padding: 18px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
}

@media (max-width: 1280px) {
  .ai-grid,
  .ai-cols {
    grid-template-columns: 1fr;
  }
}
</style>

<style scoped>
@media (max-width: 900px) {
  .ai-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
