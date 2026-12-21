<template>
  <div class="step-trace">
    <div class="st-head">
      <div>
        <div class="st-title">步骤执行轨迹</div>
        <div class="st-sub">
          每次运行的逐步骤状态、耗时与输入输出摘要；图形编排运行没有步骤轨迹时展示为空。
        </div>
      </div>
      <button class="btn ghost small" @click="load">刷新</button>
    </div>
    <table class="st-table">
      <thead>
        <tr>
          <th style="width: 56px">顺序</th>
          <th style="width: 150px">节点</th>
          <th style="width: 80px">状态</th>
          <th style="width: 80px">耗时</th>
          <th style="width: 150px">开始时间</th>
          <th>错误 / 跳过原因</th>
          <th style="width: 90px">明细</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ row.stepOrder }}</td>
          <td>
            <b>{{ row.nodeName || row.nodeCode }}</b>
            <div class="st-code">{{ row.nodeCode }}</div>
          </td>
          <td>
            <span class="st-status" :class="row.status.toLowerCase()">{{ statusLabel(row.status) }}</span>
          </td>
          <td>{{ row.durationMs == null ? '—' : `${row.durationMs} ms` }}</td>
          <td>{{ row.startTime || '—' }}</td>
          <td class="st-error">{{ row.errorMessage || '—' }}</td>
          <td><a @click="toggle(row.id)">{{ expanded === row.id ? '收起' : '查看' }}</a></td>
        </tr>
        <tr v-if="!rows.length">
          <td colspan="7" class="st-empty">
            {{ runId ? '该运行没有步骤轨迹（图形编排或尚未产生步骤日志）' : '请选择右侧「节点追踪」查看运行' }}
          </td>
        </tr>
      </tbody>
    </table>
    <div v-if="expandedRow" class="st-detail">
      <div class="st-detail-hd">
        <b>{{ expandedRow.nodeName || expandedRow.nodeCode }}</b>
        <span class="st-code">{{ expandedRow.traceId || '' }}</span>
      </div>
      <div class="st-cols">
        <div>
          <div class="st-label">入参摘要</div>
          <pre>{{ pretty(expandedRow.inputSummary) }}</pre>
        </div>
        <div>
          <div class="st-label">出参摘要</div>
          <pre>{{ pretty(expandedRow.outputSummary) }}</pre>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { fetchRunNodeLogs, type WorkflowNodeLog } from '@/api/workflow'

const props = defineProps<{
  runId?: number | null
}>()

const rows = ref<WorkflowNodeLog[]>([])
const expanded = ref<number | null>(null)

const expandedRow = computed(() => rows.value.find((row) => row.id === expanded.value) || null)

async function load() {
  expanded.value = null
  if (!props.runId) {
    rows.value = []
    return
  }
  try {
    rows.value = await fetchRunNodeLogs(props.runId)
  } catch {
    rows.value = []
  }
}

function toggle(id: number) {
  expanded.value = expanded.value === id ? null : id
}

function statusLabel(status: string) {
  if (status === 'SUCCESS') {
    return '成功'
  }
  if (status === 'FAILED') {
    return '失败'
  }
  if (status === 'SKIPPED') {
    return '跳过'
  }
  return status
}

function pretty(raw?: string | null) {
  if (!raw) {
    return '—'
  }
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

watch(
  () => props.runId,
  () => load(),
  { immediate: true }
)
</script>

<style scoped>
.step-trace {
  margin-top: 18px;
  border-top: 1px solid #eef0f3;
  padding-top: 14px;
}
.st-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 10px;
}
.st-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}
.st-sub {
  margin-top: 3px;
  font-size: 12px;
  color: #9aa1ab;
}
.st-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.st-table th,
.st-table td {
  border-bottom: 1px solid #eef0f3;
  padding: 7px 10px;
  text-align: left;
  vertical-align: top;
}
.st-table th {
  background: #fafbfc;
  color: #6b7280;
  font-weight: 500;
}
.st-code {
  font-size: 11px;
  color: #9aa1ab;
}
.st-status {
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 11px;
}
.st-status.success {
  background: #e8f5ee;
  color: #1f7a4d;
}
.st-status.failed {
  background: #fdecec;
  color: #a32d2d;
}
.st-status.skipped {
  background: #f3f4f6;
  color: #6b7280;
}
.st-error {
  color: #a32d2d;
  word-break: break-all;
}
.st-table a {
  color: #2f5bd3;
  cursor: pointer;
}
.st-empty {
  padding: 18px;
  text-align: center;
  color: #9aa1ab;
}
.st-detail {
  margin-top: 12px;
  padding: 12px;
  background: #fafbfc;
  border-radius: 6px;
}
.st-detail-hd {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.st-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.st-label {
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 4px;
}
.st-cols pre {
  margin: 0;
  max-height: 260px;
  overflow: auto;
  background: #fff;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  padding: 10px;
  font-size: 11px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
