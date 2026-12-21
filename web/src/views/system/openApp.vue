<template>
  <div class="card">
    <h3>开放应用</h3>
    <div class="um-note">
      第三方系统用 AppKey / AppSecret 调用
      <code>POST /api/open/v1/auth/token</code> 换取短期 access_token，之后在请求头携带
      <code>Authorization: Bearer &lt;access_token&gt;</code> 调用开放接口。
      数据范围限定应用绑定租户，超限返回 429；接口文档见
      <a href="/swagger-ui/index.html" target="_blank" rel="noopener">/swagger-ui/index.html</a>。
      密钥只在创建与重置时显示一次，平台不保存明文。
    </div>

    <div class="rpt-filters">
      <select v-model="status" @change="load">
        <option value="">全部状态</option>
        <option value="1">启用</option>
        <option value="0">停用</option>
      </select>
      <input v-model="keyword" class="search" placeholder="按应用名称 / AppKey 检索" />
      <button class="btn primary small" @click="load">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button class="btn primary small" v-perm="'system:openapp:create'" @click="openCreate">新建开放应用</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 18%">应用名称</th>
          <th style="width: 22%">AppKey</th>
          <th style="width: 14%">绑定租户</th>
          <th style="width: 8%">状态</th>
          <th style="width: 12%">限流额度</th>
          <th style="width: 14%">最近调用</th>
          <th style="width: 16%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ row.appName }}</td>
          <td><code>{{ row.appKey }}</code></td>
          <td>{{ row.tenantName || row.tenantId }}</td>
          <td>
            <span class="tag" :class="row.status === 1 ? 'green' : 'gray'">
              {{ row.status === 1 ? '启用' : '停用' }}
            </span>
          </td>
          <td>{{ row.effectiveRateLimit }} 次/窗口</td>
          <td>{{ row.lastAccessTime || '—' }}</td>
          <td>
            <button class="btn ghost small" v-perm="'system:openapp:update'" @click="openEdit(row)">编辑</button>
            <button class="btn ghost small" v-perm="'system:openapp:secret'" @click="resetSecret(row)">重置密钥</button>
            <button class="btn ghost small" v-perm="'system:openapp:update'" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </button>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="7" class="empty-cell">暂无开放应用</td></tr>
      </tbody>
    </table>
  </div>

  <div v-if="formVisible" class="modal-mask">
    <div class="modal" style="width: 480px">
      <div class="modal-head">
        <span>{{ current ? '编辑开放应用' : '新建开放应用' }}</span>
        <span class="x" @click="formVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>应用名称</label>
          <input v-model="form.appName" placeholder="如：市财政数据交换平台" />
        </div>
        <div class="field">
          <label>绑定租户</label>
          <select v-model.number="form.tenantId">
            <option v-for="item in tenants" :key="item.id" :value="item.id">{{ item.tenantName }}</option>
          </select>
        </div>
        <div class="field">
          <label>限流额度（次 / 窗口）</label>
          <input v-model.number="form.rateLimitQps" type="number" min="1" placeholder="留空按系统参数默认值" />
        </div>
        <div class="field">
          <label>备注</label>
          <input v-model="form.remark" placeholder="选填，如对接系统与用途" />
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

  <div v-if="secretVisible" class="modal-mask">
    <div class="modal" style="width: 520px">
      <div class="modal-head">
        <span>应用密钥（仅显示一次）</span>
        <span class="x" @click="secretVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="um-note warn">
          关闭后无法再次查看密钥，请立即复制保存。重置密钥后旧密钥立即失效。
        </div>
        <div class="field">
          <label>AppKey</label>
          <input :value="secret.appKey" readonly />
        </div>
        <div class="field">
          <label>AppSecret</label>
          <input :value="secret.appSecret" readonly />
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="copySecret">复制密钥</button>
        <button class="btn primary small" @click="secretVisible = false">我已保存</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  changeOpenAppStatus,
  createOpenApp,
  fetchOpenAppTenants,
  fetchOpenApps,
  resetOpenAppSecret,
  updateOpenApp,
  type OpenApp,
  type OpenAppTenant
} from '@/api/openApp'

const rows = ref<OpenApp[]>([])
const tenants = ref<OpenAppTenant[]>([])
const keyword = ref('')
const status = ref('')
const formVisible = ref(false)
const secretVisible = ref(false)
const saving = ref(false)
const current = ref<OpenApp | null>(null)
const secret = reactive({ appKey: '', appSecret: '' })
const form = reactive({ appName: '', tenantId: 1, rateLimitQps: undefined as number | undefined, remark: '' })

async function load() {
  const params: Record<string, unknown> = {}
  if (keyword.value.trim()) {
    params.keyword = keyword.value.trim()
  }
  if (status.value !== '') {
    params.status = Number(status.value)
  }
  rows.value = (await fetchOpenApps(params)) || []
}

async function loadTenants() {
  try {
    tenants.value = (await fetchOpenAppTenants()) || []
  } catch {
    tenants.value = []
  }
}

function resetQuery() {
  keyword.value = ''
  status.value = ''
  load()
}

function openCreate() {
  current.value = null
  form.appName = ''
  form.tenantId = tenants.value.length ? tenants.value[0].id : 1
  form.rateLimitQps = undefined
  form.remark = ''
  formVisible.value = true
}

function openEdit(row: OpenApp) {
  current.value = row
  form.appName = row.appName
  form.tenantId = row.tenantId
  form.rateLimitQps = row.rateLimitQps ?? undefined
  form.remark = row.remark || ''
  formVisible.value = true
}

function showSecret(result: { appKey: string; appSecret: string }) {
  secret.appKey = result.appKey
  secret.appSecret = result.appSecret
  secretVisible.value = true
}

async function submit() {
  if (!form.appName.trim()) {
    ElMessage.warning('请填写应用名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      appName: form.appName.trim(),
      tenantId: form.tenantId,
      rateLimitQps: form.rateLimitQps || null,
      remark: form.remark.trim()
    }
    if (current.value) {
      await updateOpenApp(current.value.id, payload)
      ElMessage.success('开放应用已更新')
    } else {
      const created = await createOpenApp(payload)
      ElMessage.success('开放应用已创建')
      showSecret(created)
    }
    formVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function resetSecret(row: OpenApp) {
  await ElMessageBox.confirm(
    `确认重置「${row.appName}」的密钥？旧密钥将立即失效。`,
    '提示'
  )
  try {
    const result = await resetOpenAppSecret(row.id)
    showSecret(result)
    ElMessage.success('密钥已重置')
  } catch (e: any) {
    ElMessage.error(e?.message || '重置失败')
  }
}

async function toggleStatus(row: OpenApp) {
  const next = row.status === 1 ? 0 : 1
  await ElMessageBox.confirm(
    `确认${next === 0 ? '停用' : '启用'}应用「${row.appName}」？${next === 0 ? '停用后已签发令牌立即失效。' : ''}`,
    '提示'
  )
  try {
    await changeOpenAppStatus(row.id, next)
    ElMessage.success(next === 0 ? '应用已停用' : '应用已启用')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

async function copySecret() {
  try {
    await navigator.clipboard.writeText(secret.appSecret)
    ElMessage.success('密钥已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选中复制')
  }
}

onMounted(async () => {
  await Promise.all([load(), loadTenants()])
})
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

.um-note.warn {
  color: #b45309;
  background: #fffbeb;
}

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

code {
  font-size: 12px;
  background: #eef2f7;
  border-radius: 4px;
  padding: 1px 4px;
}
</style>
