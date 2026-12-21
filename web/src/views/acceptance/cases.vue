<template>
  <div class="card">
    <h3>
      验收用例
      <span class="pol-head-actions">
        <button class="btn ghost small" v-perm="'acceptance:export'" @click="exportCsv">导出验收报告</button>
      </span>
    </h3>
    <div class="um-note">
      一期验收用例覆盖登录认证、权限安全、任务执行、人工复核、报告管理、试点质量与运维保障；执行结果与统计实时联动，验收报告按当前清单导出。
    </div>

    <div class="stat-row ac-stats" style="margin-bottom: 14px">
      <div class="stat">
        <div class="num">{{ stats.total || 0 }}</div>
        <div class="lbl">用例总数</div>
      </div>
      <div class="stat green">
        <div class="num">{{ stats.pass || 0 }}</div>
        <div class="lbl">通过</div>
      </div>
      <div class="stat red">
        <div class="num">{{ stats.fail || 0 }}</div>
        <div class="lbl">未通过</div>
      </div>
      <div class="stat amber">
        <div class="num">{{ stats.blocked || 0 }}</div>
        <div class="lbl">阻塞</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.pending || 0 }}</div>
        <div class="lbl">待执行</div>
      </div>
      <div class="stat">
        <div class="num">{{ stats.passRate ?? 0 }}%</div>
        <div class="lbl">通过率</div>
      </div>
    </div>

    <div class="rpt-filters">
      <select v-model="query.module" @change="search">
        <option value="">全部所属模块</option>
        <option v-for="item in options('acceptance_module')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <select v-model="query.result" @change="search">
        <option value="">全部执行结果</option>
        <option v-for="item in options('acceptance_result')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <input v-model="query.keyword" class="search" style="width: 220px" placeholder="按用例编号 / 名称检索" @keyup.enter="search" />
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
    </div>

    <table class="ac-tb">
      <thead>
        <tr>
          <th style="width: 9%">用例编号</th>
          <th style="width: 9%">所属模块</th>
          <th style="width: 22%">用例名称</th>
          <th style="width: 8%">执行结果</th>
          <th style="width: 8%">执行人</th>
          <th style="width: 12%">执行时间</th>
          <th style="width: 8%">缺陷级别</th>
          <th style="width: 14%">备注</th>
          <th style="width: 10%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ row.caseNo }}</td>
          <td>{{ dictName('acceptance_module', row.module) }}</td>
          <td class="ac-req" :title="row.name">{{ row.name }}</td>
          <td>
            <span class="tag" :class="dictColor('acceptance_result', row.result)">
              {{ dictName('acceptance_result', row.result) }}
            </span>
          </td>
          <td>{{ row.executor || '—' }}</td>
          <td>{{ row.executeTime || '—' }}</td>
          <td>
            <span v-if="row.defectLevel" class="tag" :class="dictColor('defect_level', row.defectLevel)">
              {{ dictName('defect_level', row.defectLevel) }}
            </span>
            <span v-else>—</span>
          </td>
          <td class="ac-req" :title="row.remark">{{ row.remark || '—' }}</td>
          <td>
            <a v-perm="'acceptance:execute'" @click="openEdit(row)">执行登记</a>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="9" class="ac-empty">暂无验收用例</td></tr>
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
    <div class="modal" style="width: 620px">
      <div class="modal-head">
        <span>执行验收用例 · {{ current?.caseNo }}</span>
        <span class="x" @click="editVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="ac-detail">
          <b>{{ current?.name }}</b>
          <div class="ac-detail-line">执行步骤：{{ current?.steps }}</div>
          <div class="ac-detail-line">预期结果：{{ current?.expected }}</div>
        </div>
        <div class="ac-field">
          <label>执行结果</label>
          <select v-model="editForm.result">
            <option v-for="item in options('acceptance_result')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="ac-field">
          <label>执行人</label>
          <input v-model="editForm.executor" placeholder="请输入执行人" />
        </div>
        <div class="ac-field">
          <label>缺陷级别</label>
          <select v-model="editForm.defectLevel">
            <option value="">无缺陷</option>
            <option v-for="item in options('defect_level')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="ac-field">
          <label>备注</label>
          <textarea v-model="editForm.remark" rows="3" placeholder="填写执行情况、缺陷描述或遗留问题"></textarea>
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
import { fetchMe } from '@/api/auth'
import {
  downloadAcceptanceCsv,
  fetchAcceptancePage,
  fetchAcceptanceStats,
  updateAcceptanceCase
} from '@/api/acceptance'

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const total = ref(0)
const stats = ref<any>({})
const query = reactive({ pageNum: 1, pageSize: 10, module: '', result: '', keyword: '' })
const editVisible = ref(false)
const saving = ref(false)
const current = ref<any>(null)
const editForm = reactive({ result: 'PASS', executor: '', defectLevel: '', remark: '' })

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
  stats.value = await fetchAcceptanceStats()
}

async function loadPage() {
  const data = await fetchAcceptancePage({ ...query })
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
  query.module = ''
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

async function openEdit(row: any) {
  current.value = row
  editForm.result = row.result === 'PENDING' ? 'PASS' : row.result
  editForm.executor = row.executor || ''
  editForm.defectLevel = row.defectLevel || ''
  editForm.remark = row.remark || ''
  if (!editForm.executor) {
    try {
      const me = await fetchMe()
      editForm.executor = me?.user?.realName || me?.user?.username || ''
    } catch {
      // 忽略用户信息加载失败
    }
  }
  editVisible.value = true
}

async function submitEdit() {
  saving.value = true
  try {
    await updateAcceptanceCase(current.value.id, { ...editForm })
    ElMessage.success('验收用例执行结果已登记')
    editVisible.value = false
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function exportCsv() {
  const blob = await downloadAcceptanceCsv()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = '验收报告.csv'
  link.click()
  URL.revokeObjectURL(url)
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts([
      'acceptance_module',
      'acceptance_result',
      'defect_level'
    ])
  } catch {
    dicts.value = {}
  }
  await loadAll()
})
</script>
