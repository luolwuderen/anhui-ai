<template>
  <div class="card">
    <h3>租户管理</h3>
    <div class="um-note">
      业务数据按租户隔离：项目、任务、知识库、规则、报告与参数均只在本租户内可见。
      默认租户承载平台存量数据，不可停用；平台管理员可在顶栏切换当前租户。
    </div>

    <div class="rpt-filters">
      <select v-model="status" @change="load">
        <option value="">全部状态</option>
        <option value="1">启用</option>
        <option value="0">停用</option>
      </select>
      <input v-model="keyword" class="search" placeholder="按租户编码 / 名称检索" />
      <button class="btn primary small" @click="load">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button class="btn primary small" v-perm="'system:tenant:create'" @click="openCreate">新建租户</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 16%">租户编码</th>
          <th style="width: 22%">租户名称</th>
          <th style="width: 10%">状态</th>
          <th style="width: 26%">备注</th>
          <th style="width: 14%">创建时间</th>
          <th style="width: 12%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>
            {{ row.tenantCode }}
            <span v-if="row.id === 1" class="tag blue" style="margin-left: 6px">默认</span>
          </td>
          <td>{{ row.tenantName }}</td>
          <td>
            <span class="tag" :class="row.status === 1 ? 'green' : 'gray'">
              {{ row.status === 1 ? '启用' : '停用' }}
            </span>
          </td>
          <td>{{ row.remark || '—' }}</td>
          <td>{{ row.createTime || '—' }}</td>
          <td>
            <button class="btn ghost small" v-perm="'system:tenant:update'" @click="openEdit(row)">编辑</button>
            <button
              v-if="row.id !== 1"
              class="btn ghost small"
              v-perm="'system:tenant:update'"
              @click="toggleStatus(row)"
            >
              {{ row.status === 1 ? '停用' : '启用' }}
            </button>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="6" class="empty-cell">暂无租户</td></tr>
      </tbody>
    </table>
  </div>

  <div v-if="formVisible" class="modal-mask">
    <div class="modal" style="width: 480px">
      <div class="modal-head">
        <span>{{ current ? '编辑租户' : '新建租户' }}</span>
        <span class="x" @click="formVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>租户编码</label>
          <input v-model="form.tenantCode" placeholder="字母、数字与下划线，创建后用于识别租户" />
        </div>
        <div class="field">
          <label>租户名称</label>
          <input v-model="form.tenantName" placeholder="请输入租户名称" />
        </div>
        <div class="field">
          <label>状态</label>
          <select v-model.number="form.status" :disabled="current?.id === 1">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="field">
          <label>备注</label>
          <input v-model="form.remark" placeholder="选填，如归属单位或用途" />
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="formVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { changeTenantStatus, createTenant, fetchTenants, updateTenant } from '@/api/tenant'

const rows = ref<any[]>([])
const keyword = ref('')
const status = ref('')
const formVisible = ref(false)
const saving = ref(false)
const current = ref<any>(null)
const form = reactive({ tenantCode: '', tenantName: '', status: 1, remark: '' })

async function load() {
  const params: Record<string, unknown> = {}
  if (keyword.value.trim()) {
    params.keyword = keyword.value.trim()
  }
  if (status.value !== '') {
    params.status = Number(status.value)
  }
  rows.value = (await fetchTenants(params)) || []
}

function resetQuery() {
  keyword.value = ''
  status.value = ''
  load()
}

function openCreate() {
  current.value = null
  form.tenantCode = ''
  form.tenantName = ''
  form.status = 1
  form.remark = ''
  formVisible.value = true
}

function openEdit(row: any) {
  current.value = row
  form.tenantCode = row.tenantCode
  form.tenantName = row.tenantName
  form.status = row.status
  form.remark = row.remark || ''
  formVisible.value = true
}

async function submit() {
  if (!form.tenantCode.trim()) {
    ElMessage.warning('请填写租户编码')
    return
  }
  if (!form.tenantName.trim()) {
    ElMessage.warning('请填写租户名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      tenantCode: form.tenantCode.trim(),
      tenantName: form.tenantName.trim(),
      status: form.status,
      remark: form.remark.trim()
    }
    if (current.value) {
      await updateTenant(current.value.id, payload)
      ElMessage.success('租户已更新')
    } else {
      await createTenant(payload)
      ElMessage.success('租户已创建')
    }
    formVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: any) {
  const next = row.status === 1 ? 0 : 1
  await ElMessageBox.confirm(
    `确认${next === 0 ? '停用' : '启用'}租户「${row.tenantName}」？`,
    '提示'
  )
  try {
    await changeTenantStatus(row.id, next)
    ElMessage.success(next === 0 ? '租户已停用' : '租户已启用')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

onMounted(load)
</script>

<style scoped>
.um-note {
  font-size: 12.5px;
  color: #6b7280;
  background: #f7f9fc;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 12px;
  line-height: 1.7;
}

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}
</style>
