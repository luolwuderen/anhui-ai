<template>
  <section class="fin-panel">
    <div class="fin-head">
      <div>
        <h4>结构化收支与收入明细</h4>
        <p>供预算覆盖、23 类收入合理性规则直接取数；金额单位以字段说明为准。</p>
      </div>
      <button v-perm="'project:finance'" class="btn ghost small" @click="openBudget()">新增预算年度</button>
    </div>

    <div v-if="loading" class="fin-empty">财务明细加载中…</div>
    <template v-else>
      <div class="fin-table-wrap">
        <table class="yh-tb fin-table">
          <thead>
            <tr>
              <th>年度</th>
              <th>运营收入</th>
              <th>运营成本</th>
              <th>债券融资</th>
              <th>债券还本</th>
              <th>债券利息</th>
              <th>累计余额</th>
              <th>覆盖倍数</th>
              <th class="fin-actions-col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in budgets" :key="row.id">
              <td>{{ row.budgetYear }}</td>
              <td>{{ num(row.operatingIncome) }}</td>
              <td>{{ num(row.operatingCost) }}</td>
              <td>{{ num(row.bondFinancingAmount) }}</td>
              <td>{{ num(row.bondRepayAmount) }}</td>
              <td>{{ num(row.bondInterestAmount) }}</td>
              <td>{{ num(row.cumulativeBalance) }}</td>
              <td>{{ num(row.coverageRatio) }}</td>
              <td class="fin-actions">
                <a v-perm="'project:finance'" @click="openBudget(row)">编辑</a>
                <a v-perm="'project:finance'" class="danger" @click="removeBudget(row)">删除</a>
              </td>
            </tr>
            <tr v-if="!budgets.length">
              <td colspan="9" class="fin-empty">暂无结构化预算明细，可点击“新增预算年度”录入</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="fin-head fin-head-revenue">
        <div>
          <h4>分类型收入测算明细</h4>
          <p>收入类型来自 23 类收入目录；定价依据和专项证明将参与规则判定。</p>
        </div>
        <button v-perm="'project:finance'" class="btn ghost small" @click="openRevenue()">新增收入明细</button>
      </div>

      <div class="fin-table-wrap">
        <table class="yh-tb fin-table">
          <thead>
            <tr>
              <th>年度</th>
              <th>收入类型</th>
              <th>细分维度</th>
              <th>年收入</th>
              <th>单价</th>
              <th>数量/规模</th>
              <th>定价依据</th>
              <th>专项证明</th>
              <th class="fin-actions-col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in revenues" :key="row.id">
              <td>{{ row.incomeYear }}</td>
              <td>{{ incomeTypeLabel(row.incomeType) }}</td>
              <td>{{ row.dimensionCode || '—' }}</td>
              <td>{{ num(row.annualIncome) }}</td>
              <td>{{ num(row.unitPrice) }} {{ row.priceUnit || '' }}</td>
              <td>{{ quantityText(row) }}</td>
              <td>{{ dictLabel(dicts, 'revenue_pricing_basis', row.pricingBasisType) || '—' }}</td>
              <td>
                <span class="tag" :class="approvalTag(row.specialApprovalStatus)">
                  {{ approvalText(row.specialApprovalStatus) }}
                </span>
              </td>
              <td class="fin-actions">
                <a v-perm="'project:finance'" @click="openRevenue(row)">编辑</a>
                <a v-perm="'project:finance'" class="danger" @click="removeRevenue(row)">删除</a>
              </td>
            </tr>
            <tr v-if="!revenues.length">
              <td colspan="9" class="fin-empty">暂无分类型收入明细，可点击“新增收入明细”录入</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <!-- 预算编辑弹层 -->
    <div v-if="budgetEditor.open" class="fin-mask" @click.self="closeBudget">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="预算年度明细">
        <div class="fin-modal-hd">
          <b>{{ budgetEditor.form.id ? '编辑预算年度' : '新增预算年度' }}</b>
          <span class="fin-x" @click="closeBudget">✕</span>
        </div>
        <div class="fin-modal-bd">
          <div class="fin-grid">
            <label class="required">预算年度<input v-model.trim="budgetEditor.form.budgetYear" placeholder="2026" /></label>
            <label>运营收入（万元）<input v-model.number="budgetEditor.form.operatingIncome" type="number" step="0.01" min="0" /></label>
            <label>运营成本（万元）<input v-model.number="budgetEditor.form.operatingCost" type="number" step="0.01" min="0" /></label>
            <label>债券融资（万元）<input v-model.number="budgetEditor.form.bondFinancingAmount" type="number" step="0.01" min="0" /></label>
            <label>市场化融资（万元）<input v-model.number="budgetEditor.form.marketFinancingAmount" type="number" step="0.01" min="0" /></label>
            <label>债券还本（万元）<input v-model.number="budgetEditor.form.bondRepayAmount" type="number" step="0.01" min="0" /></label>
            <label>债券利息（万元）<input v-model.number="budgetEditor.form.bondInterestAmount" type="number" step="0.01" min="0" /></label>
            <label>市场化融资本息偿还（万元）<input v-model.number="budgetEditor.form.marketRepayAmount" type="number" step="0.01" min="0" /></label>
            <label>累计结余/余额（万元）<input v-model.number="budgetEditor.form.cumulativeBalance" type="number" step="0.01" /></label>
            <label>本息覆盖倍数<input v-model.number="budgetEditor.form.coverageRatio" type="number" step="0.01" min="0" /></label>
            <label class="fin-grid-full">备注<input v-model.trim="budgetEditor.form.remark" maxlength="500" /></label>
          </div>
        </div>
        <div class="fin-modal-ft">
          <button class="btn ghost" @click="closeBudget">取消</button>
          <button class="btn primary" :disabled="saving" @click="submitBudget">保存</button>
        </div>
      </div>
    </div>

    <!-- 收入编辑弹层 -->
    <div v-if="revenueEditor.open" class="fin-mask" @click.self="closeRevenue">
      <div class="fin-modal fin-modal-wide" role="dialog" aria-modal="true" aria-label="收入明细">
        <div class="fin-modal-hd">
          <b>{{ revenueEditor.form.id ? '编辑收入明细' : '新增收入明细' }}</b>
          <span class="fin-x" @click="closeRevenue">✕</span>
        </div>
        <div class="fin-modal-bd">
          <div class="fin-grid">
            <label class="required">收入类型
              <select v-model="revenueEditor.form.incomeType">
                <option value="" disabled>请选择 23 类收入之一</option>
                <option v-for="item in incomeTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label>细分维度编码<input v-model.trim="revenueEditor.form.dimensionCode" placeholder="如 LAND / BED / TOLL_TYPE" /></label>
            <label class="required">测算年度<input v-model.trim="revenueEditor.form.incomeYear" placeholder="2026" /></label>
            <label>计费单位<input v-model.trim="revenueEditor.form.priceUnit" placeholder="元/车次、元/床位·年" /></label>
            <label>单价<input v-model.number="revenueEditor.form.unitPrice" type="number" step="0.0001" min="0" /></label>
            <label>数量<input v-model.number="revenueEditor.form.quantity" type="number" step="0.0001" min="0" /></label>
            <label>规模金额（万元）<input v-model.number="revenueEditor.form.scaleAmount" type="number" step="0.01" min="0" /></label>
            <label>使用率/达产率<input v-model.number="revenueEditor.form.usageRate" type="number" step="0.01" min="0" /></label>
            <label>周转次数<input v-model.number="revenueEditor.form.turnoverCount" type="number" step="0.01" min="0" /></label>
            <label>计费月份<input v-model.number="revenueEditor.form.serviceMonths" type="number" min="1" max="12" /></label>
            <label>运营天数<input v-model.number="revenueEditor.form.operatingDays" type="number" min="1" max="366" /></label>
            <label>单位能耗<input v-model.number="revenueEditor.form.unitConsumption" type="number" step="0.0001" min="0" /></label>
            <label>年收入（万元）<input v-model.number="revenueEditor.form.annualIncome" type="number" step="0.01" min="0" /></label>
            <label>历史收入（万元）<input v-model.number="revenueEditor.form.historyIncome" type="number" step="0.01" min="0" /></label>
            <label>审批金额（万元）<input v-model.number="revenueEditor.form.approvedAmount" type="number" step="0.01" min="0" /></label>
            <label>定价依据
              <select v-model="revenueEditor.form.pricingBasisType">
                <option value="">未填写</option>
                <option v-for="item in pricingBasisTypes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </label>
            <label>权威依据
              <select v-model="revenueEditor.form.authoritativeRef">
                <option :value="null">未知</option>
                <option :value="1">是</option>
                <option :value="0">否</option>
              </select>
            </label>
            <label>专项证明状态
              <select v-model="revenueEditor.form.specialApprovalStatus">
                <option :value="null">未知</option>
                <option :value="1">已取得且相符</option>
                <option :value="0">缺失或不符</option>
              </select>
            </label>
            <label>审批/证明文号<input v-model.trim="revenueEditor.form.approvalRef" /></label>
            <label class="fin-grid-full">定价依据说明<input v-model.trim="revenueEditor.form.pricingBasisDesc" maxlength="500" /></label>
            <label class="fin-grid-full">测算说明<input v-model.trim="revenueEditor.form.calcNote" maxlength="1000" /></label>
          </div>
        </div>
        <div class="fin-modal-ft">
          <button class="btn ghost" @click="closeRevenue">取消</button>
          <button class="btn primary" :disabled="saving" @click="submitRevenue">保存</button>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import {
  deleteProjectBudget,
  deleteProjectRevenue,
  fetchProjectFinance,
  saveProjectBudget,
  saveProjectRevenue
} from '@/api/projectFinance'
import { fetchDicts } from '@/api/system'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const props = defineProps<{ projectId: number | string }>()

const loading = ref(true)
const saving = ref(false)
const budgets = ref<any[]>([])
const revenues = ref<any[]>([])
const dicts = ref<DictMap>({})

const incomeTypes = computed(() => dicts.value.revenue_income_type || [])
const pricingBasisTypes = computed(() => dicts.value.revenue_pricing_basis || [])

const emptyBudget = () => ({
  id: null,
  budgetYear: '',
  operatingIncome: null,
  operatingCost: null,
  bondFinancingAmount: null,
  marketFinancingAmount: null,
  bondRepayAmount: null,
  bondInterestAmount: null,
  marketRepayAmount: null,
  cumulativeBalance: null,
  coverageRatio: null,
  remark: ''
})

const emptyRevenue = () => ({
  id: null,
  incomeType: '',
  dimensionCode: '',
  incomeYear: '',
  priceUnit: '',
  unitPrice: null,
  quantity: null,
  scaleAmount: null,
  usageRate: null,
  turnoverCount: null,
  serviceMonths: null,
  operatingDays: null,
  unitConsumption: null,
  annualIncome: null,
  historyIncome: null,
  approvedAmount: null,
  pricingBasisType: '',
  pricingBasisDesc: '',
  authoritativeRef: null,
  specialApprovalStatus: null,
  approvalRef: '',
  calcNote: ''
})

const budgetEditor = reactive({ open: false, form: emptyBudget() })
const revenueEditor = reactive({ open: false, form: emptyRevenue() })

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  try {
    const [data, dictData] = await Promise.all([
      fetchProjectFinance(props.projectId),
      fetchDicts([
        'revenue_income_type',
        'revenue_pricing_basis',
        'revenue_special_status'
      ]).catch(() => ({}))
    ])
    budgets.value = data?.budgets || []
    revenues.value = data?.revenues || []
    dicts.value = dictData || {}
  } finally {
    loading.value = false
  }
}

function openBudget(row?: any) {
  budgetEditor.form = row ? { ...emptyBudget(), ...row } : emptyBudget()
  budgetEditor.open = true
}

function closeBudget() {
  if (saving.value) return
  budgetEditor.open = false
}

async function submitBudget() {
  const form = normalizeForm(budgetEditor.form)
  if (!form.budgetYear) {
    toast('请填写预算年度', 'warn')
    return
  }
  saving.value = true
  try {
    await saveProjectBudget(props.projectId, form)
    toast('预算明细已保存')
    budgetEditor.open = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

async function removeBudget(row: any) {
  try {
    await ElMessageBox.confirm(`确认删除 ${row.budgetYear} 年度预算明细？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteProjectBudget(props.projectId, row.id)
  toast('预算明细已删除')
  await loadAll()
}

function openRevenue(row?: any) {
  revenueEditor.form = row ? { ...emptyRevenue(), ...row } : emptyRevenue()
  revenueEditor.open = true
}

function closeRevenue() {
  if (saving.value) return
  revenueEditor.open = false
}

async function submitRevenue() {
  const form = normalizeForm(revenueEditor.form)
  if (!form.incomeType || !form.incomeYear) {
    toast('请选择收入类型并填写测算年度', 'warn')
    return
  }
  saving.value = true
  try {
    await saveProjectRevenue(props.projectId, form)
    toast('收入明细已保存')
    revenueEditor.open = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

async function removeRevenue(row: any) {
  const label = `${row.incomeYear} ${incomeTypeLabel(row.incomeType)}`
  try {
    await ElMessageBox.confirm(`确认删除「${label}」收入明细？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteProjectRevenue(props.projectId, row.id)
  toast('收入明细已删除')
  await loadAll()
}

function incomeTypeLabel(code: string) {
  return dictLabel(dicts.value, 'revenue_income_type', code) || code || '—'
}

function approvalText(value: number | null | undefined) {
  if (value === 1) return '已取得且相符'
  if (value === 0) return '缺失或不符'
  return '未知'
}

function approvalTag(value: number | null | undefined) {
  if (value === 1) return 'green'
  if (value === 0) return 'red'
  return 'gray'
}

function quantityText(row: any) {
  const parts = []
  if (row.quantity !== null && row.quantity !== undefined) parts.push(`数量 ${num(row.quantity)}`)
  if (row.scaleAmount !== null && row.scaleAmount !== undefined) parts.push(`规模 ${num(row.scaleAmount)}`)
  return parts.length ? parts.join(' / ') : '—'
}

function num(value: number | string | null | undefined) {
  if (value === null || value === undefined || value === '') return '—'
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 4 })
}

function normalizeForm(form: Record<string, any>) {
  const result: Record<string, any> = { ...form }
  for (const [key, value] of Object.entries(result)) {
    if (value === '') result[key] = null
  }
  return result
}
</script>

<style scoped>
.fin-panel {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed #e5e7eb;
}
.fin-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}
.fin-head h4 {
  margin: 0;
  font-size: 13.5px;
  font-weight: 600;
}
.fin-head p {
  margin: 4px 0 0;
  color: #9ca3af;
  font-size: 12px;
}
.fin-head-revenue {
  margin-top: 18px;
}
.fin-table-wrap {
  overflow-x: auto;
  border: 1px solid #eef0f3;
  border-radius: 8px;
}
.fin-table {
  min-width: 860px;
}
.fin-actions-col {
  width: 110px;
}
.fin-actions {
  white-space: nowrap;
}
.fin-actions a {
  margin-right: 10px;
  cursor: pointer;
}
.fin-actions a:last-child {
  margin-right: 0;
}
.fin-actions .danger {
  color: #dc2626;
}
.fin-empty {
  padding: 22px 12px !important;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}
.fin-mask {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(15, 23, 42, 0.42);
}
.fin-modal {
  display: flex;
  flex-direction: column;
  width: min(760px, 96vw);
  max-height: 88vh;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 24px 70px rgba(15, 23, 42, 0.24);
}
.fin-modal-wide {
  width: min(980px, 97vw);
}
.fin-modal-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 15px 18px;
  border-bottom: 1px solid #eef0f3;
  font-size: 15px;
}
.fin-x {
  color: #9ca3af;
  cursor: pointer;
}
.fin-modal-bd {
  overflow-y: auto;
  padding: 18px;
}
.fin-modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 12px 18px;
  border-top: 1px solid #eef0f3;
}
.fin-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.fin-grid label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #4b5563;
  font-size: 12.5px;
}
.fin-grid label.required::after {
  content: ' *';
  color: #dc2626;
}
.fin-grid-full {
  grid-column: 1 / -1;
}
.fin-grid input,
.fin-grid select {
  width: 100%;
  height: 34px;
  padding: 0 10px;
  border: 1px solid #d9dde3;
  border-radius: 7px;
  font-size: 13px;
  background: #fff;
}
.fin-grid input:focus,
.fin-grid select:focus {
  outline: none;
  border-color: #2563eb;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.1);
}
@media (max-width: 820px) {
  .fin-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
