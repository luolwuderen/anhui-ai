<template>
  <div class="card">
    <h3>
      用户授权管理
    </h3>

    <div class="um-tabs">
      <div class="um-tab" :class="{ on: tab === 1 }" @click="switchTab(1)">
        待授权账号
        <span v-if="pendingTotal" class="tag amber badge">{{ pendingTotal }}</span>
      </div>
      <div class="um-tab" :class="{ on: tab === 2 }" @click="switchTab(2)">已授权账号</div>
    </div>

    <template v-if="tab === 1">
      <div class="um-bar">
        <input
          v-model="pendingQuery.keyword"
          class="search"
          placeholder="搜索账号 / 姓名 / 部门"
          @keyup.enter="searchPending"
        />
        <button class="btn primary small" @click="searchPending">查询</button>
        <span class="um-cnt">共 {{ pendingTotal }} 个待授权账号</span>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 12%">账号</th>
            <th style="width: 9%">姓名</th>
            <th style="width: 19%">所属部门</th>
            <th style="width: 10%">数据范围</th>
            <th style="width: 13%">建户时间</th>
            <th style="width: 11%">建户人</th>
            <th style="width: 26%">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in pendingRows" :key="row.id">
            <td><b class="acc">{{ row.username }}</b></td>
            <td>{{ row.realName || '—' }}</td>
            <td>{{ row.deptName || '—' }}</td>
            <td>{{ dictName('data_scope', row.dataScope) }}</td>
            <td class="muted">{{ fmt(row.createTime) || '—' }}</td>
            <td class="muted">{{ row.grantor || '—' }}</td>
            <td>
              <span class="op-cell">
                <button class="btn ghost small" v-perm="'system:grant:save'" @click="openGrant(row)">授予角色</button>
                <button class="btn danger small" v-perm="'system:user:delete'" @click="removePending(row)">注销</button>
              </span>
            </td>
          </tr>
          <tr v-if="!pendingRows.length">
            <td colspan="7" class="empty-cell">
              暂无待授权账号。系统管理员在「用户管理」新建账号后将出现在此处。
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="pg-t">共 {{ pendingTotal }} 条</span>
        <span class="pg-s">
          <button class="btn ghost small" :disabled="pendingQuery.pageNum <= 1" @click="pendingPrev">上一页</button>
          <span class="pg-cur">{{ pendingQuery.pageNum }} / {{ pendingPages }}</span>
          <button class="btn ghost small" :disabled="pendingQuery.pageNum >= pendingPages" @click="pendingNext">
            下一页
          </button>
        </span>
      </div>
    </template>

    <template v-else>
      <div class="um-bar">
        <input
          v-model="grantedQuery.keyword"
          class="search"
          placeholder="搜索账号 / 姓名"
          @keyup.enter="searchGranted"
        />
        <select v-model="grantedQuery.roleId" class="filter-select" @change="searchGranted">
          <option :value="undefined">全部角色</option>
          <option v-for="role in usableRoles" :key="role.id" :value="role.id">{{ role.name }}</option>
        </select>
        <button class="btn primary small" @click="searchGranted">查询</button>
        <span class="um-cnt">共 {{ grantedTotal }} 个已授权账号</span>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 12%">账号</th>
            <th style="width: 9%">姓名</th>
            <th style="width: 18%">所属部门</th>
            <th style="width: 17%">角色</th>
            <th style="width: 10%">数据范围</th>
            <th style="width: 11%">授权人</th>
            <th style="width: 11%">授权时间</th>
            <th style="width: 12%">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in grantedRows" :key="row.id">
            <td>
              <b class="acc">{{ row.username }}</b>
              <span v-if="row.protectedFlag === 1" class="tag gray badge">受保护</span>
            </td>
            <td>{{ row.realName || '—' }}</td>
            <td>{{ row.deptName || '—' }}</td>
            <td>{{ row.roleNames || '—' }}</td>
            <td>{{ dictName('data_scope', row.dataScope) }}</td>
            <td class="muted">{{ row.grantor || '—' }}</td>
            <td class="muted">{{ fmt(row.grantTime) || '—' }}</td>
            <td>
              <span class="op-cell">
                <template v-if="row.protectedFlag === 1">
                  <button class="btn ghost small" @click="openGrant(row)">查看</button>
                </template>
                <template v-else>
                  <button class="btn ghost small" v-perm="'system:grant:save'" @click="openGrant(row)">调整</button>
                  <button class="btn danger small" v-perm="'system:grant:revoke'" @click="revoke(row)">回收</button>
                </template>
              </span>
            </td>
          </tr>
          <tr v-if="!grantedRows.length">
            <td colspan="8" class="empty-cell">没有匹配的已授权账号</td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="pg-t">共 {{ grantedTotal }} 条</span>
        <span class="pg-s">
          <button class="btn ghost small" :disabled="grantedQuery.pageNum <= 1" @click="grantedPrev">上一页</button>
          <span class="pg-cur">{{ grantedQuery.pageNum }} / {{ grantedPages }}</span>
          <button class="btn ghost small" :disabled="grantedQuery.pageNum >= grantedPages" @click="grantedNext">
            下一页
          </button>
        </span>
      </div>
    </template>
  </div>

  <div v-if="grantVisible" class="modal-mask">
    <div class="modal" style="width: 600px">
      <div class="modal-head">
        <span>{{ grantTarget?.roleNames ? '调整授权' : '授予角色' }}</span>
        <span class="x" @click="grantVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="um-note" style="margin: 0 0 14px">
          账号 <b>{{ grantTarget?.username }}</b>（{{ grantTarget?.realName || '—' }} · {{ grantTarget?.deptName || '—' }}）
        </div>
        <div class="grant-grid">
          <div class="field">
            <label>授予角色<em>*</em></label>
            <select v-model="grantRoleId" :disabled="readonlyTarget">
              <option :value="undefined">请选择角色</option>
              <option v-for="role in usableRoles" :key="role.id" :value="role.id">
                {{ role.name }}（{{ dictName('data_scope', role.dataScope) }}）
              </option>
            </select>
          </div>
          <div class="field">
            <label>有效期</label>
            <select v-model="grantExpire" :disabled="readonlyTarget">
              <option value="PERMANENT">长期有效</option>
              <option value="ONE_YEAR">1 年</option>
              <option value="HALF_YEAR">6 个月</option>
              <option value="QUARTER">3 个月</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>数据范围</label>
          <div class="dp-scopes">
            <div
              v-for="item in options('data_scope')"
              :key="item.code"
              class="dp-scope"
              :class="{ on: item.code === currentScope }"
            >
              <b>{{ item.name }}</b>
              <span>{{ item.code }}</span>
            </div>
          </div>
          <div class="form-tip">数据范围由所选角色决定，如需调整请在「角色授权管理」中修改角色配置。</div>
        </div>
        <div class="field">
          <label>授权事由<em>*</em></label>
          <input v-model="grantReason" :disabled="readonlyTarget" placeholder="如：新任项目审核岗，工单号 XXX" />
        </div>
        <div class="grant-tip">
          授权后按所选角色的菜单与数据权限即时生效，并记入审计日志（含授权人、事由、变更前后值）。三员角色为受保护角色，不在可选范围。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="grantVisible = false">取消</button>
        <button
          v-if="!readonlyTarget"
          class="btn primary small"
          :disabled="saving"
          @click="submitGrant"
        >
          {{ saving ? '保存中…' : '确认授权' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  authorizeUser,
  deleteUser,
  fetchDicts,
  fetchRoles,
  fetchUserAuthorizations,
  revokeUserGrant
} from '@/api/system'

const dicts = ref<Record<string, any[]>>({})
const roles = ref<any[]>([])
const tab = ref(1)

const pendingRows = ref<any[]>([])
const pendingTotal = ref(0)
const pendingQuery = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

const grantedRows = ref<any[]>([])
const grantedTotal = ref(0)
const grantedQuery = reactive({ pageNum: 1, pageSize: 10, keyword: '', roleId: undefined as any })

const grantVisible = ref(false)
const grantTarget = ref<any>(null)
const grantRoleId = ref<number>()
const grantExpire = ref('PERMANENT')
const grantReason = ref('')
const saving = ref(false)

const usableRoles = computed(() => roles.value.filter((role) => role.protectedFlag !== 1 && role.status === 1))
const readonlyTarget = computed(() => grantTarget.value?.protectedFlag === 1)
const currentScope = computed(
  () => roles.value.find((role) => role.id === grantRoleId.value)?.dataScope || grantTarget.value?.dataScope || ''
)
const pendingPages = computed(() => Math.max(Math.ceil(pendingTotal.value / pendingQuery.pageSize), 1))
const grantedPages = computed(() => Math.max(Math.ceil(grantedTotal.value / grantedQuery.pageSize), 1))

function options(type: string) {
  return dicts.value[type] || []
}

function dictName(type: string, code?: string) {
  if (!code) {
    return '—'
  }
  return options(type).find((item) => item.code === code)?.name || code
}

function fmt(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : value
}

async function loadPending() {
  const data = await fetchUserAuthorizations({
    pageNum: pendingQuery.pageNum,
    pageSize: pendingQuery.pageSize,
    keyword: pendingQuery.keyword || undefined,
    status: 9
  })
  pendingRows.value = data.records || []
  pendingTotal.value = data.total || 0
}

async function loadPendingBadge() {
  const data = await fetchUserAuthorizations({ pageNum: 1, pageSize: 1, status: 9 })
  pendingTotal.value = data.total || 0
}

async function loadGranted() {
  const data = await fetchUserAuthorizations({
    pageNum: grantedQuery.pageNum,
    pageSize: grantedQuery.pageSize,
    keyword: grantedQuery.keyword || undefined,
    roleId: grantedQuery.roleId || undefined,
    onlyGranted: true
  })
  grantedRows.value = data.records || []
  grantedTotal.value = data.total || 0
}

async function loadRoles() {
  roles.value = (await fetchRoles()) || []
}

function switchTab(value: number) {
  tab.value = value
  if (value === 1) {
    loadPending()
  } else {
    loadGranted()
  }
}

function searchPending() {
  pendingQuery.pageNum = 1
  loadPending()
}

function searchGranted() {
  grantedQuery.pageNum = 1
  loadGranted()
}

function pendingPrev() {
  if (pendingQuery.pageNum > 1) {
    pendingQuery.pageNum -= 1
    loadPending()
  }
}

function pendingNext() {
  if (pendingQuery.pageNum < pendingPages.value) {
    pendingQuery.pageNum += 1
    loadPending()
  }
}

function grantedPrev() {
  if (grantedQuery.pageNum > 1) {
    grantedQuery.pageNum -= 1
    loadGranted()
  }
}

function grantedNext() {
  if (grantedQuery.pageNum < grantedPages.value) {
    grantedQuery.pageNum += 1
    loadGranted()
  }
}

function openGrant(row: any) {
  grantTarget.value = row
  const current = roles.value.find((role) => row.roleNames && row.roleNames.includes(role.name))
  grantRoleId.value = current?.id || usableRoles.value[0]?.id
  grantExpire.value = 'PERMANENT'
  grantReason.value = ''
  grantVisible.value = true
}

async function submitGrant() {
  if (!grantTarget.value) {
    return
  }
  if (!grantRoleId.value) {
    ElMessage.warning('请选择要授予的角色')
    return
  }
  if (!grantReason.value.trim()) {
    ElMessage.warning('请填写授权事由（审计留痕要求）')
    return
  }
  saving.value = true
  try {
    await authorizeUser(grantTarget.value.id, {
      roleId: grantRoleId.value,
      expireType: grantExpire.value,
      reason: grantReason.value.trim()
    })
    ElMessage.success(`已为 ${grantTarget.value.username} 授予所选角色，事由已留痕`)
    grantVisible.value = false
    await Promise.all([loadPending(), loadPendingBadge(), tab.value === 2 ? loadGranted() : Promise.resolve()])
  } finally {
    saving.value = false
  }
}

async function revoke(row: any) {
  await ElMessageBox.confirm(
    `回收后账号「${row.realName || row.username}」（${row.username}）将立即失去全部菜单与数据权限、回到待授权，在线会话强制下线。确定回收吗？`,
    '确认回收授权？',
    { type: 'warning', confirmButtonText: '确认回收', cancelButtonText: '取消' }
  )
  await revokeUserGrant(row.id)
  ElMessage.success(`已回收 ${row.username} 的角色授权，账号回到待授权状态`)
  await Promise.all([loadGranted(), loadPendingBadge()])
}

async function removePending(row: any) {
  await ElMessageBox.confirm(
    `注销后账号「${row.realName || row.username}」不可再登录，历史操作日志保留。确定注销吗？`,
    '确认注销账号？',
    { type: 'warning', confirmButtonText: '确认注销', cancelButtonText: '取消' }
  )
  await deleteUser(row.id)
  ElMessage.success('账号已注销，凭据与权限同步回收')
  await Promise.all([loadPending(), loadPendingBadge()])
}

onMounted(async () => {
  dicts.value = (await fetchDicts(['data_scope', 'user_status'])) || {}
  await loadRoles()
  await Promise.all([loadPendingBadge(), loadPending()])
})
</script>

<style scoped>
.h3-tip {
  margin-left: auto;
  font-size: 12px;
  color: #9ca3af;
  font-weight: 400;
}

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

.op-cell {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
}

.form-tip {
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.7;
}

.um-tabs {
  display: flex;
  gap: 6px;
  border-bottom: 1px solid #e9eef4;
  margin-bottom: 14px;
}

.um-tab {
  padding: 8px 14px;
  font-size: 13px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  transition: all 0.15s;
}

.um-tab.on {
  color: #185fa5;
  border-bottom-color: #185fa5;
  font-weight: 500;
}

.badge {
  margin-left: 4px;
}

.um-bar {
  display: flex;
  gap: 8px;
  align-items: center;
  margin: 2px 0 12px;
}

.um-cnt {
  margin-left: auto;
  font-size: 12px;
  color: #9ca3af;
}

.filter-select {
  height: 32px;
  min-width: 150px;
  padding: 0 10px;
  border: 1px solid #e2e8f2;
  border-radius: 8px;
  font-size: 12.5px;
  color: #374151;
  background: #fff;
}

.acc {
  font-weight: 500;
}

.muted {
  color: #6b7280;
}

.grant-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.field em {
  color: #dc2626;
  font-style: normal;
  margin-left: 2px;
}

.dp-scopes {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.dp-scope {
  border: 1px solid #e7edf4;
  border-radius: 9px;
  padding: 8px 10px;
  background: #fbfcfe;
}

.dp-scope b {
  display: block;
  font-size: 12.5px;
  font-weight: 500;
  color: #374151;
}

.dp-scope span {
  font-size: 10.5px;
  color: #9ca3af;
}

.dp-scope.on {
  border-color: #185fa5;
  background: #eef5fc;
}

.dp-scope.on b {
  color: #185fa5;
}

.grant-tip {
  margin-top: 12px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px dashed #e2e8f2;
  border-radius: 8px;
  padding: 9px 11px;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .dp-scopes {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
