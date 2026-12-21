<template>
  <div class="card">
    <h3>
      等保自查
      <span class="pol-head-actions">
        <button class="btn ghost small" v-perm="'compliance:export'" @click="exportCsv">导出自查表</button>
      </span>
    </h3>
    <div class="um-note">
      依据等级保护要求逐项核对身份鉴别、访问控制、安全审计、数据完整性与保密性等条款；更新结论与整改状态后统计自动联动。
    </div>

    <div class="stat-row ac-stats" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ stats.total || 0 }}</div>
        <div class="lbl">条款总数</div>
      </div>
      <div class="stat green">
        <div class="num">{{ stats.pass || 0 }}</div>
        <div class="lbl">符合</div>
      </div>
      <div class="stat red">
        <div class="num">{{ stats.fail || 0 }}</div>
        <div class="lbl">不符合</div>
      </div>
      <div class="stat amber">
        <div class="num">{{ stats.risk || 0 }}</div>
        <div class="lbl">存在风险</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.rectified || 0 }}</div>
        <div class="lbl">已整改</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.rate ?? 0 }}%</div>
        <div class="lbl">符合率</div>
      </div>
    </div>

    <div class="rpt-filters">
      <select v-model="query.category" @change="search">
        <option value="">全部条款分类</option>
        <option v-for="item in options('compliance_category')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <select v-model="query.result" @change="search">
        <option value="">全部自查结论</option>
        <option v-for="item in options('compliance_result')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <input v-model="query.keyword" class="search" style="width: 220px" placeholder="按条款号 / 条款要求检索" @keyup.enter="search" />
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
    </div>

    <table class="ac-tb">
      <thead>
        <tr>
          <th style="width: 9%">条款号</th>
          <th style="width: 9%">分类</th>
          <th style="width: 30%">条款要求</th>
          <th style="width: 5%">级别</th>
          <th style="width: 8%">自查结论</th>
          <th style="width: 8%">整改状态</th>
          <th style="width: 9%">责任人</th>
          <th style="width: 12%">更新时间</th>
          <th style="width: 10%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ row.clauseNo }}</td>
          <td>{{ dictName('compliance_category', row.category) }}</td>
          <td class="ac-req" :title="row.requirement">{{ row.requirement }}</td>
          <td>
            <span class="tag" :class="dictColor('compliance_level', row.level)">
              {{ dictName('compliance_level', row.level) }}
            </span>
          </td>
          <td>
            <span class="tag" :class="dictColor('compliance_result', row.result)">
              {{ dictName('compliance_result', row.result) }}
            </span>
          </td>
          <td>
            <span class="tag" :class="dictColor('rectify_status', row.rectifyStatus)">
              {{ dictName('rectify_status', row.rectifyStatus) }}
            </span>
          </td>
          <td>{{ row.owner || '—' }}</td>
          <td>{{ row.updateTime || '—' }}</td>
          <td>
            <a v-perm="'compliance:update'" @click="openEdit(row)">更新结论</a>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="9" class="ac-empty">暂无自查条款</td></tr>
      </tbody>
    </table>

    <div class="pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s">
        <button class="btn ghost small" :disabled="query.pageNum <= 1" @click="prev">上一页</button>
        <span class="pg-cur">{{ query.pageNum }} / {{ totalPages }}</span>
        <button class="btn ghost small" :disabled="query.pageNum >= totalPages" @click="next">下一页</button>
      </span>
    </div>
  </div>

  <div v-if="editVisible" class="modal-mask">
    <div class="modal" style="width: 560px">
      <div class="modal-head">
        <span>更新自查结论 · {{ current?.clauseNo }}</span>
        <span class="x" @click="editVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="ac-detail">{{ current?.requirement }}</div>
        <div class="ac-field">
          <label>自查结论</label>
          <select v-model="editForm.result">
            <option v-for="item in options('compliance_result')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="ac-field">
          <label>整改状态</label>
          <select v-model="editForm.rectifyStatus">
            <option v-for="item in options('rectify_status')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="ac-field">
          <label>责任人</label>
          <input v-model="editForm.owner" placeholder="请输入责任人" />
        </div>
        <div class="ac-field">
          <label>证据与说明</label>
          <textarea v-model="editForm.evidence" rows="3" placeholder="填写核查证据、整改说明或风险处置计划"></textarea>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="editVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitEdit">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchDicts } from '@/api/system'
import {
  downloadComplianceCsv,
  fetchCompliancePage,
  fetchComplianceStats,
  updateCompliance
} from '@/api/acceptance'

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const total = ref(0)
const stats = ref<any>({})
const query = reactive({ pageNum: 1, pageSize: 10, category: '', result: '', keyword: '' })
const editVisible = ref(false)
const saving = ref(false)
const current = ref<any>(null)
const editForm = reactive({ result: '', rectifyStatus: '', owner: '', evidence: '' })

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))

function options(type: string) {
  return dicts.value[type] || []
}

function dictItem(type: string, code: string) {
  return options(type).find((item) => item.code === code)
}

function dictName(type: string, code: string) {
  return dictItem(type, code)?.name || code || '—'
}

function dictColor(type: string, code: string) {
  return dictItem(type, code)?.remark || 'gray'
}

async function loadStats() {
  stats.value = await fetchComplianceStats()
}

async function loadPage() {
  const data = await fetchCompliancePage({ ...query })
  rows.value = data.records || []
  total.value = data.total || 0
}

async function loadAll() {
  await Promise.all([loadStats(), loadPage()])
}

function search() {
  query.pageNum = 1
  loadAll()
}

function resetQuery() {
  query.category = ''
  query.result = ''
  query.keyword = ''
  search()
}

function prev() {
  if (query.pageNum > 1) {
    query.pageNum -= 1
    loadPage()
  }
}

function next() {
  if (query.pageNum < totalPages.value) {
    query.pageNum += 1
    loadPage()
  }
}

function openEdit(row: any) {
  current.value = row
  editForm.result = row.result
  editForm.rectifyStatus = row.rectifyStatus
  editForm.owner = row.owner || ''
  editForm.evidence = row.evidence || ''
  editVisible.value = true
}

async function submitEdit() {
  saving.value = true
  try {
    await updateCompliance(current.value.id, { ...editForm })
    ElMessage.success('自查结论已更新')
    editVisible.value = false
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function exportCsv() {
  const blob = await downloadComplianceCsv()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = '等保自查表.csv'
  link.click()
  URL.revokeObjectURL(url)
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts([
      'compliance_category',
      'compliance_result',
      'compliance_level',
      'rectify_status'
    ])
  } catch {
    dicts.value = {}
  }
  await loadAll()
})
</script>
