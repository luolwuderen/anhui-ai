<template>
  <div class="card benchmark-page">
    <div class="bm-head">
      <div>
        <h3>收入基准维护</h3>
        <div class="um-note">
          覆盖 23 类收入的定价上限、费率、使用率、历史均值和审批依据。状态为“待采集/停用”的基准不会作为规则通过依据。
        </div>
      </div>
      <button v-perm="'benchmark:edit'" class="btn primary small" @click="openEditor()">新增地区/维度基准</button>
    </div>

    <div class="bm-filters">
      <select v-model="filters.incomeType" @change="reloadFirst">
        <option value="">全部收入类型</option>
        <option v-for="item in incomeTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <select v-model="filters.status" @change="reloadFirst">
        <option value="">全部状态</option>
        <option v-for="item in statusTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <input v-model.trim="filters.keyword" class="search" placeholder="搜索地区、来源或类型编码" @keyup.enter="reloadFirst" />
      <button class="btn ghost small" @click="reloadFirst">查询</button>
    </div>

    <div class="bm-table-wrap">
      <table class="bm-table">
        <thead>
          <tr>
            <th>收入类型</th>
            <th>地区/维度</th>
            <th>关键阈值</th>
            <th>权威来源</th>
            <th>生效日期</th>
            <th>状态</th>
            <th class="bm-actions-col">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>
              <div class="bm-type">{{ incomeTypeLabel(row.incomeType) }}</div>
              <div class="bm-code">{{ row.incomeType }}</div>
            </td>
            <td>
              <div>{{ row.regionName || row.regionCode || '通用' }}</div>
              <div class="bm-code">{{ row.regionCode || 'ALL' }}<template v-if="row.dimensionCode"> · {{ row.dimensionCode }}</template></div>
            </td>
            <td>
              <div class="bm-thresholds">{{ thresholdSummary(row) }}</div>
              <div v-if="row.priceUnit" class="bm-code">单位：{{ row.priceUnit }}</div>
            </td>
            <td>
              <div>{{ row.sourceName || '—' }}</div>
              <a v-if="row.sourceUrl" :href="row.sourceUrl" target="_blank" rel="noreferrer" class="bm-link">来源链接</a>
            </td>
            <td>{{ row.effectiveDate || '—' }}</td>
            <td><span class="tag" :class="statusTag(row.status)">{{ statusLabel(row.status) }}</span></td>
            <td class="bm-actions">
              <a v-perm="'benchmark:edit'" @click="openEditor(row)">编辑</a>
              <a v-perm="'benchmark:edit'" class="danger" @click="remove(row)">删除</a>
            </td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="7" class="empty-cell">暂无收入基准，可新增地区或细分维度基准</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="bm-pager">
      <span>共 {{ total }} 条</span>
      <button class="btn ghost small" :disabled="pageNum <= 1 || loading" @click="changePage(-1)">上一页</button>
      <span>{{ pageNum }} / {{ totalPages }}</span>
      <button class="btn ghost small" :disabled="pageNum >= totalPages || loading" @click="changePage(1)">下一页</button>
    </div>

    <div v-if="editor.open" class="bm-mask" @click.self="closeEditor">
      <div class="bm-modal" role="dialog" aria-modal="true" aria-label="收入基准编辑">
        <div class="bm-modal-hd">
          <b>{{ form.id ? '编辑收入基准' : '新增收入基准' }}</b>
          <span class="bm-x" @click="closeEditor">✕</span>
        </div>
        <div class="bm-modal-bd">
          <div class="bm-grid">
            <label class="required">收入类型
              <select v-model="form.incomeType">
                <option value="" disabled>请选择</option>
                <option v-for="item in incomeTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label>地区编码<input v-model.trim="form.regionCode" placeholder="ALL / 340100" /></label>
            <label>地区名称<input v-model.trim="form.regionName" placeholder="通用基准 / 合肥市" /></label>
            <label>细分维度编码<input v-model.trim="form.dimensionCode" placeholder="如 LAND、BED；可空" /></label>
            <label>计价单位<input v-model.trim="form.priceUnit" placeholder="元/车次、元/床位·年" /></label>
            <label>状态
              <select v-model="form.status">
                <option v-for="item in statusTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label>单价上限<input v-model.number="form.priceUpperLimit" type="number" step="0.0001" min="0" /></label>
            <label>基础车次费<input v-model.number="form.baseFee" type="number" step="0.0001" min="0" /></label>
            <label>单位费率<input v-model.number="form.ratePerUnit" type="number" step="0.0001" min="0" /></label>
            <label>使用率上限（%或系数）<input v-model.number="form.rateUpperLimit" type="number" step="0.01" min="0" /></label>
            <label>数量/规模上限<input v-model.number="form.quantityUpperLimit" type="number" step="0.0001" min="0" /></label>
            <label>计费月份上限<input v-model.number="form.monthsMax" type="number" step="0.1" min="0" /></label>
            <label>增长上限<input v-model.number="form.growthLimit" type="number" step="0.01" min="0" /></label>
            <label>历史平均收入（万元）<input v-model.number="form.historicalAvgIncome" type="number" step="0.01" min="0" /></label>
            <label>年收入上限（万元）<input v-model.number="form.incomeUpperLimit" type="number" step="0.01" min="0" /></label>
            <label>生效日期<input v-model="form.effectiveDate" type="date" /></label>
            <label class="bm-grid-full">权威来源名称<input v-model.trim="form.sourceName" maxlength="200" placeholder="收费目录、统计公报、主管部门文件等" /></label>
            <label class="bm-grid-full">来源链接/文号<input v-model.trim="form.sourceUrl" maxlength="500" placeholder="https://... 或文件文号" /></label>
            <label class="bm-grid-full">备注<textarea v-model.trim="form.remark" rows="3" maxlength="500"></textarea></label>
          </div>
          <p class="bm-tip">启用前必须填写来源名称、生效日期，并至少维护一项大于 0 的阈值或均值；空阈值表示尚未采集，规则不会据此判定通过。</p>
        </div>
        <div class="bm-modal-ft">
          <button class="btn ghost" @click="closeEditor">取消</button>
          <button class="btn primary" :disabled="saving" @click="submit">保存</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import {
  deleteRevenueBenchmark,
  fetchRevenueBenchmarks,
  saveRevenueBenchmark
} from '@/api/revenueBenchmark'
import { fetchDicts } from '@/api/system'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const loading = ref(false)
const saving = ref(false)
const rows = ref<any[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 20
const dicts = ref<DictMap>({})

const filters = reactive({ incomeType: '', status: '', keyword: '' })
const editor = reactive({ open: false })
const form = reactive<Record<string, any>>(emptyForm())

const incomeTypes = computed(() => dicts.value.revenue_income_type || [])
const statusTypes = computed(() => dicts.value.revenue_benchmark_status || [])
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

onMounted(async () => {
  dicts.value = await fetchDicts(['revenue_income_type', 'revenue_benchmark_status']).catch(() => ({}))
  await load()
})

function emptyForm() {
  return {
    id: null,
    incomeType: '',
    dimensionCode: '',
    regionCode: 'ALL',
    regionName: '',
    priceUnit: '',
    priceUpperLimit: null,
    baseFee: null,
    ratePerUnit: null,
    rateUpperLimit: null,
    quantityUpperLimit: null,
    monthsMax: null,
    growthLimit: null,
    historicalAvgIncome: null,
    incomeUpperLimit: null,
    sourceName: '',
    sourceUrl: '',
    effectiveDate: '',
    status: 'PENDING_DATA',
    remark: ''
  }
}

async function load() {
  loading.value = true
  try {
    const data = await fetchRevenueBenchmarks({
      pageNum: pageNum.value,
      pageSize,
      incomeType: filters.incomeType || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword || undefined
    })
    rows.value = data?.records || []
    total.value = Number(data?.total || 0)
  } finally {
    loading.value = false
  }
}

function reloadFirst() {
  pageNum.value = 1
  load()
}

function changePage(delta: number) {
  pageNum.value += delta
  load()
}

function openEditor(row?: any) {
  Object.assign(form, emptyForm(), row || {})
  editor.open = true
}

function closeEditor() {
  if (saving.value) return
  editor.open = false
}

async function submit() {
  if (!form.incomeType) {
    toast('请选择收入类型', 'warn')
    return
  }
  const payload = normalizeForm(form)
  saving.value = true
  try {
    await saveRevenueBenchmark(payload)
    toast('收入基准已保存')
    editor.open = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: any) {
  try {
    await ElMessageBox.confirm(
      `确认删除「${incomeTypeLabel(row.incomeType)} · ${row.regionName || row.regionCode}」基准？`,
      '删除确认',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await deleteRevenueBenchmark(row.id)
  toast('收入基准已删除')
  if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
  await load()
}

function incomeTypeLabel(code: string) {
  return dictLabel(dicts.value, 'revenue_income_type', code) || code
}

function statusLabel(status: string) {
  return dictLabel(dicts.value, 'revenue_benchmark_status', status) || status
}

function statusTag(status: string) {
  if (status === 'ENABLED') return 'green'
  if (status === 'DISABLED') return 'gray'
  return 'amber'
}

function thresholdSummary(row: any) {
  const items = [
    ['单价上限', row.priceUpperLimit],
    ['费率', row.ratePerUnit],
    ['使用率上限', row.rateUpperLimit],
    ['历史均值', row.historicalAvgIncome],
    ['年收入上限', row.incomeUpperLimit]
  ].filter(([, value]) => value !== null && value !== undefined && value !== '')
  if (!items.length) return '待采集'
  return items.map(([label, value]) => `${label} ${formatNum(value)}`).join('；')
}

function formatNum(value: any) {
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 4 })
}

function normalizeForm(source: Record<string, any>) {
  const result: Record<string, any> = { ...source }
  for (const [key, value] of Object.entries(result)) {
    if (value === '') result[key] = null
  }
  return result
}
</script>

<style scoped>
.benchmark-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.bm-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.bm-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}
.bm-filters select,
.bm-filters .search {
  height: 34px;
  min-width: 180px;
  padding: 0 10px;
  border: 1px solid #d9dde3;
  border-radius: 7px;
  background: #fff;
}
.bm-table-wrap {
  overflow-x: auto;
  border: 1px solid #eef0f3;
  border-radius: 8px;
}
.bm-table {
  min-width: 980px;
}
.bm-type {
  font-weight: 500;
  color: #111827;
}
.bm-code {
  margin-top: 3px;
  color: #9ca3af;
  font-size: 12px;
}
.bm-thresholds {
  max-width: 310px;
  color: #374151;
  line-height: 1.55;
}
.bm-link {
  cursor: pointer;
}
.bm-actions-col {
  width: 100px;
}
.bm-actions {
  white-space: nowrap;
}
.bm-actions a {
  margin-right: 10px;
  cursor: pointer;
}
.bm-actions .danger {
  color: #dc2626;
}
.bm-pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  color: #6b7280;
  font-size: 12.5px;
}
.bm-mask {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(15, 23, 42, 0.42);
}
.bm-modal {
  display: flex;
  flex-direction: column;
  width: min(980px, 97vw);
  max-height: 88vh;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 24px 70px rgba(15, 23, 42, 0.24);
}
.bm-modal-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 15px 18px;
  border-bottom: 1px solid #eef0f3;
  font-size: 15px;
}
.bm-x {
  color: #9ca3af;
  cursor: pointer;
}
.bm-modal-bd {
  overflow-y: auto;
  padding: 18px;
}
.bm-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 12px 18px;
  border-top: 1px solid #eef0f3;
}
.bm-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.bm-grid label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #4b5563;
  font-size: 12.5px;
}
.bm-grid label.required::after {
  content: ' *';
  color: #dc2626;
}
.bm-grid-full {
  grid-column: 1 / -1;
}
.bm-grid input,
.bm-grid select,
.bm-grid textarea {
  width: 100%;
  padding: 8px 10px;
  border: 1px solid #d9dde3;
  border-radius: 7px;
  font-size: 13px;
  background: #fff;
}
.bm-grid input,
.bm-grid select {
  height: 34px;
}
.bm-grid textarea {
  resize: vertical;
}
.bm-tip {
  margin: 14px 0 0;
  padding: 9px 12px;
  border-radius: 7px;
  background: #f8fafc;
  color: #6b7280;
  font-size: 12px;
  line-height: 1.6;
}
@media (max-width: 860px) {
  .bm-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
