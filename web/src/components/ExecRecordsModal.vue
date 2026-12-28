<template>
  <div class="modal-mask">
    <div class="modal wide">
      <div class="modal-head">
        执行记录 · {{ taskName }}
        <span class="x" @click="$emit('close')">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="loading" class="rp-empty">加载中…</div>
        <div v-else-if="!rounds.length" class="rp-empty">该任务尚未执行，暂无执行记录</div>
        <div v-else class="rec-wrap">
          <div class="rec-side">
            <div class="rec-side-hd">执行轮次<span>建议通过 / 建议不通过 / 依据不足</span></div>
            <div
              v-for="item in rounds"
              :key="item.runId"
              class="rec-round"
              :class="{ on: item.runId === current.runId }"
              @click="pick(item)"
            >
              <div class="rr-t">
                第 {{ item.roundNo }} 轮
                <span class="tag" :class="runTag(item.status)">{{ runLabel(item.status) }}</span>
              </div>
              <div class="rr-s">{{ timeText(item.startTime) }} · {{ item.totalCount }} 个项目</div>
              <div class="rr-n">
                <i class="g">{{ item.passCount }}</i> / <i class="r">{{ item.failCount }}</i> /
                <i class="a">{{ item.insufficientCount }}</i>
              </div>
            </div>
          </div>
          <div class="rec-main">
            <template v-if="detail">
              <div class="rp-back" @click="detail = null">← 返回第 {{ current.roundNo }} 轮项目结果</div>
              <div class="rec-info">
                <span class="nm">{{ detail.projectName }}</span>
                <span class="cd">{{ detail.projectCode }}</span>
                <span class="tag" :class="resultTag(detail.status)">{{ resultLabel(detail.status) }}</span>
              </div>
              <div class="rec-kv">
                <div><span>项目类型</span><b>{{ detail.projectType || '—' }}</b></div>
                <div><span>材料完整度</span><b>{{ completenessText(detail.materialCompleteness) }}</b></div>
                <div><span>审核结果</span><b>{{ resultLabel(detail.status) }}</b></div>
                <div><span>人工复核</span><b>{{ reviewLabel(detail.reviewStatus) }}</b></div>
              </div>
            </template>
            <template v-else>
              <div class="rec-head">
                <div><div class="h-t">第 {{ current.roundNo }} 轮执行结果</div></div>
                <span class="tag" :class="runTag(current.status)" style="margin-left: auto">
                  {{ runLabel(current.status) }}
                </span>
              </div>
              <div class="rec-stats">
                <div class="rec-stat"><b>{{ current.totalCount }}</b><span>项目数</span></div>
                <div class="rec-stat g"><b>{{ current.passCount }}</b><span>建议通过</span></div>
                <div class="rec-stat r"><b>{{ current.failCount }}</b><span>建议不通过</span></div>
                <div class="rec-stat a"><b>{{ current.insufficientCount }}</b><span>依据不足</span></div>
              </div>
              <div class="rec-sec">项目审核结果</div>
              <table class="rec-tb">
                <thead>
                  <tr>
                    <th>项目名称</th>
                    <th style="width: 120px">项目编码</th>
                    <th style="width: 118px">项目类型</th>
                    <th style="width: 100px">审核结果</th>
                    <th style="width: 76px">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(project, index) in current.projects || []" :key="index">
                    <td>{{ project.projectName }}</td>
                    <td style="color: #6b7280">{{ project.projectCode }}</td>
                    <td>
                      <span v-if="project.projectType" class="tag blue">{{ project.projectType }}</span>
                      <span v-else>—</span>
                    </td>
                    <td>
                      <span class="tag" :class="resultTag(project.status)">{{ resultLabel(project.status) }}</span>
                    </td>
                    <td>
                      <a v-if="isResult(project.status)" @click="detail = project">查看明细</a>
                      <span v-else style="color: #9ca3af">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </template>
          </div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost" @click="$emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { fetchExecRecords } from '@/api/exec'
import { dictLabel, type DictMap } from '@/utils/dict'

const props = defineProps<{
  taskId: number
  taskName: string
  dicts: DictMap
}>()

defineEmits<{ (e: 'close'): void }>()

const rounds = ref<any[]>([])
const current = ref<any>({})
const detail = ref<any>(null)
const loading = ref(false)

const runLabel = (status?: string) => dictLabel(props.dicts, 'task_exec_status', status)
const resultLabel = (status?: string) => dictLabel(props.dicts, 'task_audit_result', status)
const reviewLabel = (status?: string) => dictLabel(props.dicts, 'task_review_status', status)

const isResult = (status?: string) => ['PASS', 'FAIL', 'INSUFFICIENT'].includes(status || '')

function completenessText(value?: number | null) {
  return value === null || value === undefined ? '未登记' : `${value}%`
}

function runTag(status?: string) {
  if (status === 'RUNNING') return 'amber'
  if (status === 'INTERRUPTED') return 'red'
  if (status === 'COMPLETED') return 'green'
  return 'gray'
}

function resultTag(status?: string) {
  if (status === 'PASS') return 'green'
  if (status === 'FAIL') return 'red'
  if (status === 'INSUFFICIENT') return 'amber'
  return 'gray'
}

function timeText(value?: string) {
  return value ? value.slice(5, 16) : '—'
}

function pick(item: any) {
  current.value = item
  detail.value = null
}

async function load() {
  loading.value = true
  try {
    rounds.value = (await fetchExecRecords(props.taskId)) || []
    current.value = rounds.value[0] || {}
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
