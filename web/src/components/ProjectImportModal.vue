<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal" style="width: 720px">
      <div class="modal-head">
        批量导入项目
        <span class="x" @click="$emit('close')">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>数据来源</label>
          <select v-model="source">
            <option value="DEBT">从中间库选取"待评审"项目</option>
            <option value="EXCEL">上传 Excel 项目清单</option>
          </select>
        </div>

        <div v-if="source === 'DEBT'">
          <div v-if="loadingCandidates" class="rp-empty">加载待评审项目…</div>
          <template v-else>
            <label v-for="item in candidates" :key="item.projectCode" class="check-row">
              <input v-model="checkedCodes" type="checkbox" :value="item.projectCode" />
              {{ item.projectCode }} {{ item.projectName }}（{{ item.unit }} · {{ amountText(item.applyAmount) }} 万）
            </label>
            <div v-if="!candidates.length" class="rp-empty">暂无待评审项目，可通过 Excel 清单导入</div>
          </template>
        </div>

        <div v-else>
          <div v-if="!excelRows.length">
            <div
              class="imp-drop"
              @click="fileInput?.click()"
              @dragover.prevent
              @dragleave="dragOver = false"
              @drop.prevent="onDrop"
              :style="{ borderColor: dragOver ? '#185fa5' : '', background: dragOver ? '#f0f6fc' : '' }"
            >
              <div style="font-size: 30px; line-height: 1">📁</div>
              <div style="margin-top: 8px; font-size: 13.5px; color: #1f2937">
                点击选择文件，或将 Excel 文件拖拽到此处
              </div>
              <div style="margin-top: 5px; font-size: 12px; color: #9ca3af">
                支持 .xlsx / .xls / .csv，单文件 ≤ 10MB；可选列「债券期限」
              </div>
              <div style="margin-top: 3px; font-size: 12px; color: #9ca3af">
                材料完整度由系统按必传材料上传情况计算，无需在清单中填写
              </div>
              <input
                ref="fileInput"
                type="file"
                accept=".xlsx,.xls,.csv"
                style="display: none"
                @change="onFilePicked"
              />
            </div>
            <div v-if="parsing" style="margin-top: 12px; padding: 8px 10px; background: #f0f6fc; border-radius: 6px; font-size: 13px; color: #185fa5">
              ⏳ 正在解析 {{ fileName }}…
            </div>
          </div>

          <template v-else>
            <div style="margin-top: 12px; padding: 8px 10px; background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 6px; font-size: 13px; color: #15803d">
              ✓ 解析完成：<b>{{ fileName }}</b> — 共 {{ excelRows.length }} 条记录，
              校验未通过 {{ invalidCount }} 条
            </div>
            <table class="yh-tb" style="margin-top: 8px">
              <thead>
                <tr>
                  <th style="width: 36px"></th>
                  <th>项目编码</th>
                  <th>项目名称</th>
                  <th>申报单位</th>
                  <th style="width: 130px">申请金额（万元）</th>
                  <th style="width: 170px">校验</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in excelRows" :key="index">
                  <td>
                    <input v-model="row.checked" type="checkbox" :disabled="row.valid === false" />
                  </td>
                  <td>{{ row.projectCode }}</td>
                  <td>{{ row.projectName }}</td>
                  <td>{{ row.unit }}</td>
                  <td>{{ amountText(row.applyAmount) }}</td>
                  <td>
                    <span v-if="row.valid !== false" class="tag green">通过</span>
                    <span v-else class="tag red">{{ row.reason || '校验未通过' }}</span>
                  </td>
                </tr>
              </tbody>
            </table>
            <div style="margin-top: 6px; font-size: 12px; color: #9ca3af">
              校验未通过的行默认不导入；如需导入请先在文件中补全字段后重新上传。
            </div>
            <button class="btn ghost small" style="margin-top: 8px" @click="resetExcel">重新选择文件</button>
          </template>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost" @click="$emit('close')">取 消</button>
        <button class="btn primary" :disabled="importing || !selectedCount" @click="confirmImport">
          {{ importing ? '导入中…' : `导 入（${selectedCount}）` }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchProjectCandidates, importProjectRows, parseProjectExcel } from '@/api/project'
import { toast } from '@/utils/feedback'

const emit = defineEmits<{ (e: 'close'): void; (e: 'imported', result: any): void }>()

const source = ref<'DEBT' | 'EXCEL'>('DEBT')
const candidates = ref<any[]>([])
const checkedCodes = ref<string[]>([])
const loadingCandidates = ref(false)

const fileInput = ref<HTMLInputElement | null>(null)
const fileName = ref('')
const parsing = ref(false)
const dragOver = ref(false)
const excelRows = ref<any[]>([])
const importing = ref(false)

const invalidCount = computed(() => excelRows.value.filter((row) => row.valid === false).length)
const selectedCount = computed(() =>
  source.value === 'DEBT'
    ? checkedCodes.value.length
    : excelRows.value.filter((row) => row.checked && row.valid !== false).length
)

function amountText(value: number | null | undefined) {
  if (value === null || value === undefined) {
    return '—'
  }
  return Number(value || 0).toLocaleString('zh-CN')
}

async function loadCandidates() {
  loadingCandidates.value = true
  try {
    candidates.value = await fetchProjectCandidates()
  } catch {
    candidates.value = []
  } finally {
    loadingCandidates.value = false
  }
}

function onFilePicked(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (file) {
    parseFile(file)
  }
}

function onDrop(event: DragEvent) {
  dragOver.value = false
  const file = event.dataTransfer?.files?.[0]
  if (file) {
    parseFile(file)
  }
}

async function parseFile(file: File) {
  if (!/\.(xlsx|xls|csv)$/i.test(file.name)) {
    toast('仅支持 .xlsx / .xls / .csv 格式文件', 'warn')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    toast('文件超过 10MB 上限', 'warn')
    return
  }
  fileName.value = file.name
  parsing.value = true
  try {
    const rows = await parseProjectExcel(file)
    excelRows.value = (rows || []).map((row: any) => ({ ...row, checked: row.valid !== false }))
  } catch {
    resetExcel()
  } finally {
    parsing.value = false
  }
}

function resetExcel() {
  excelRows.value = []
  fileName.value = ''
  if (fileInput.value) {
    fileInput.value.value = ''
  }
}

async function confirmImport() {
  if (!selectedCount.value) {
    toast('请至少勾选 1 个待导入项目', 'warn')
    return
  }
  let rows: any[] = []
  if (source.value === 'DEBT') {
    rows = candidates.value
      .filter((item) => checkedCodes.value.includes(item.projectCode))
      .map((item) => ({
        projectCode: item.projectCode,
        projectName: item.projectName,
        region: item.region,
        regionCode: item.regionCode,
        batch: item.batch,
        unit: item.unit,
        projectType: item.projectType,
        fundField: item.fundField,
        applyAmount: item.applyAmount
      }))
  } else {
    rows = excelRows.value
      .filter((row) => row.checked && row.valid !== false)
      .map((row) => ({ ...row, valid: true }))
  }
  importing.value = true
  try {
    const result = await importProjectRows(source.value, rows)
    toast(`已导入 ${result.imported} 个项目${result.skipped ? `，跳过 ${result.skipped} 个` : ''}`)
    emit('imported', result)
    emit('close')
  } finally {
    importing.value = false
  }
}

onMounted(loadCandidates)
</script>

<style scoped>
.imp-drop {
  border: 2px dashed #c7d6e8;
  border-radius: 8px;
  padding: 28px 16px;
  text-align: center;
  cursor: pointer;
  transition: all 0.15s;
  background: #fafcfe;
}
</style>
