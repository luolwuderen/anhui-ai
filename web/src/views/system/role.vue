<template>
  <div class="card">
    <h3>角色管理</h3>
    <div class="um-note">
      三员角色（系统管理员、安全管理员、审计管理员）由系统内置，编码、状态与权限固定；其余角色可自定义、配置菜单权限并管理成员。
    </div>

    <div class="rpt-filters">
      <input v-model="query.keyword" class="search" placeholder="按角色编码 / 名称检索" @keyup.enter="search" />
      <select v-model="query.status" @change="search">
        <option value="">全部状态</option>
        <option v-for="item in options('role_status')" :key="item.code" :value="Number(item.code)">
          {{ item.name }}
        </option>
      </select>
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button class="btn ghost small" v-perm="'system:role:create'" @click="openCreate">新建角色</button>
      <button class="btn ghost small" v-perm="'system:role:export'" @click="exportRoles">导出</button>
      <button class="btn ghost small" v-perm="'system:role:import'" @click="pickImport">导入</button>
      <input ref="fileInput" type="file" accept=".json" class="hidden-file" @change="onFileChange" />
    </div>

    <div v-if="selectedRoleIds.length" class="batch-bar">
      <span class="batch-count">已选 {{ selectedRoleIds.length }} 个角色</span>
      <button class="btn ghost small" v-perm="'system:role:batch'" @click="batchStatus(1)">批量启用</button>
      <button class="btn ghost small" v-perm="'system:role:batch'" @click="batchStatus(0)">批量停用</button>
      <button class="btn ghost small" @click="selectedRoleIds = []">清空选择</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 4%">
            <input type="checkbox" :checked="allRolesSelected" :indeterminate="someRolesSelected" @change="toggleAllRoles" />
          </th>
          <th style="width: 13%">角色编码</th>
          <th style="width: 13%">角色名称</th>
          <th style="width: 11%">数据范围</th>
          <th style="width: 8%">状态</th>
          <th style="width: 17%">说明</th>
          <th style="width: 34%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>
            <input
              type="checkbox"
              :checked="selectedRoleIds.includes(row.id)"
              :disabled="row.protectedFlag === 1"
              @change="toggleRoleSelect(row, $event)"
            />
          </td>
          <td>
            {{ row.code }}
            <span v-if="row.protectedFlag === 1" class="tag gray" style="margin-left: 6px">内置</span>
          </td>
          <td>{{ row.name }}</td>
          <td>{{ dictName('data_scope', row.dataScope) }}</td>
          <td>
            <span class="tag" :class="dictColor('role_status', String(row.status))">
              {{ dictName('role_status', String(row.status)) }}
            </span>
          </td>
          <td>{{ row.remark || '—' }}</td>
          <td>
            <span class="op-cell">
              <button class="btn ghost small" v-perm="'system:role:list'" @click="openDetail(row)">详情</button>
              <button class="btn ghost small" v-perm="'system:role:list'" @click="openMembers(row)">成员</button>
              <button
                class="btn ghost small"
                v-perm="'system:role:menu'"
                :disabled="row.protectedFlag === 1"
                @click="openMenus(row)"
              >
                配置菜单
              </button>
              <button class="btn ghost small" v-perm="'system:role:update'" @click="openEdit(row)">编辑</button>
              <button
                class="btn danger small"
                v-perm="'system:role:delete'"
                :disabled="row.protectedFlag === 1"
                @click="remove(row)"
              >
                删除
              </button>
            </span>
          </td>
        </tr>
        <tr v-if="!rows.length"><td colspan="7" class="empty-cell">暂无角色数据</td></tr>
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

  <div v-if="formVisible" class="modal-mask">
    <div class="modal" style="width: 520px">
      <div class="modal-head">
        <span>{{ current ? '编辑角色' : '新建角色' }}</span>
        <span class="x" @click="formVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>角色编码</label>
          <input
            v-model="form.code"
            :disabled="current?.protectedFlag === 1"
            placeholder="大写字母、数字与下划线"
          />
        </div>
        <div class="field">
          <label>角色名称</label>
          <input v-model="form.name" placeholder="请输入角色名称" />
        </div>
        <div class="field">
          <label>数据范围</label>
          <select v-model="form.dataScope" :disabled="current?.protectedFlag === 1">
            <option v-for="item in options('data_scope')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>状态</label>
          <select v-model.number="form.status" :disabled="current?.protectedFlag === 1">
            <option v-for="item in options('role_status')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>说明</label>
          <textarea v-model="form.remark" rows="2" placeholder="角色职责说明"></textarea>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="formVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitForm">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="memberVisible" class="modal-mask">
    <div class="modal" style="width: 680px">
      <div class="modal-head">
        <span>角色成员 · {{ memberRole?.name }}</span>
        <span class="x" @click="memberVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="um-note" v-if="memberRole?.protectedFlag === 1">
          三员角色成员由系统内置，不可移除。
        </div>
        <div class="member-toolbar">
          <input v-model="memberQuery.keyword" class="search" placeholder="账号 / 姓名" @keyup.enter="searchMembers" />
          <button class="btn primary small" @click="searchMembers">查询</button>
          <button class="btn ghost small" @click="resetMemberQuery">重置</button>
          <button
            class="btn ghost small"
            v-perm="'system:role:user:add'"
            :disabled="memberRole?.protectedFlag === 1"
            @click="openCandidates"
          >
            添加成员
          </button>
        </div>
        <table>
          <thead>
            <tr>
              <th style="width: 20%">账号</th>
              <th style="width: 20%">姓名</th>
              <th style="width: 24%">部门</th>
              <th style="width: 16%">状态</th>
              <th style="width: 20%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="member in members" :key="member.id">
              <td>{{ member.username }}</td>
              <td>{{ member.realName }}</td>
              <td>{{ member.deptName || '—' }}</td>
              <td>
                <span class="tag" :class="userStatusColor(member.status)">
                  {{ userStatusText(member.status) }}
                </span>
              </td>
              <td>
                <button
                  class="btn danger small"
                  v-perm="'system:role:user:remove'"
                  :disabled="memberRole?.protectedFlag === 1"
                  @click="removeMember(member)"
                >
                  移除
                </button>
              </td>
            </tr>
            <tr v-if="!members.length"><td colspan="5" class="empty-cell">该角色下暂无成员</td></tr>
          </tbody>
        </table>
        <div class="pager">
          <span class="pg-t">共 {{ memberTotal }} 条</span>
          <span class="pg-s">
            <button class="btn ghost small" :disabled="memberQuery.pageNum <= 1" @click="memberPrev">上一页</button>
            <span class="pg-cur">{{ memberQuery.pageNum }} / {{ memberTotalPages }}</span>
            <button class="btn ghost small" :disabled="memberQuery.pageNum >= memberTotalPages" @click="memberNext">
              下一页
            </button>
          </span>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="memberVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="menuVisible" class="modal-mask">
    <div class="modal" style="width: 640px">
      <div class="modal-head">
        <span>配置菜单权限 · {{ current?.name }}</span>
        <span class="x" @click="menuVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="menu-toolbar">
          <input v-model="menuKeyword" class="search" placeholder="菜单名称 / 权限标识" />
          <select v-model="menuTypeFilter" class="filter-select" style="width: 130px">
            <option value="">全部类型</option>
            <option v-for="item in options('menu_type')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
          <button class="btn ghost small" v-perm="'system:role:menu'" @click="openCopy">复制权限</button>
          <button class="btn ghost small" @click="selectAllVisible">全选</button>
          <button class="btn ghost small" @click="clearAllMenus">清空</button>
          <span class="menu-count">已选 {{ menuChecked.length }} 项</span>
        </div>
        <div class="menu-tree">
          <div
            v-for="node in filteredFlatMenus"
            :key="node.id"
            class="menu-node"
            :style="{ paddingLeft: node.level * 20 + 'px' }"
          >
            <label>
              <input
                type="checkbox"
                :checked="menuChecked.includes(node.id)"
                :indeterminate="isIndeterminate(node)"
                @change="toggleMenu(node, $event)"
              />
              <span>{{ node.name }}</span>
              <span class="tag" :class="typeColor(node.type)">{{ dictName('menu_type', node.type) }}</span>
              <em v-if="node.perm">{{ node.perm }}</em>
            </label>
          </div>
          <div v-if="!filteredFlatMenus.length" class="empty-cell">没有匹配的菜单</div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="menuVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitMenus">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="copyVisible" class="modal-mask">
    <div class="modal" style="width: 420px">
      <div class="modal-head">
        <span>复制角色权限</span>
        <span class="x" @click="copyVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>来源角色</label>
          <select v-model="copyRoleId" class="copy-select">
            <option :value="undefined">请选择角色</option>
            <option
              v-for="role in allRoles.filter((item) => item.id !== current?.id)"
              :key="role.id"
              :value="role.id"
            >
              {{ role.name }}（{{ role.code }}）
            </option>
          </select>
        </div>
        <div class="form-tip">复制后将覆盖当前勾选，需点击“保存”才会生效。</div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="copyVisible = false">取消</button>
        <button class="btn primary small" @click="confirmCopy">复制</button>
      </div>
    </div>
  </div>

  <div v-if="candidateVisible" class="modal-mask">
    <div class="modal" style="width: 680px">
      <div class="modal-head">
        <span>添加成员 · {{ memberRole?.name }}</span>
        <span class="x" @click="candidateVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="member-toolbar">
          <input v-model="candidateQuery.keyword" class="search" placeholder="账号 / 姓名" @keyup.enter="searchCandidates" />
          <button class="btn primary small" @click="searchCandidates">查询</button>
          <span class="form-tip">加入后将替换该用户原有角色</span>
        </div>
        <table>
          <thead>
            <tr>
              <th style="width: 20%">账号</th>
              <th style="width: 20%">姓名</th>
              <th style="width: 22%">部门</th>
              <th style="width: 22%">当前角色</th>
              <th style="width: 16%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in candidates" :key="user.id">
              <td>{{ user.username }}</td>
              <td>{{ user.realName }}</td>
              <td>{{ user.deptName || '—' }}</td>
              <td>{{ user.roleNames || '未授权' }}</td>
              <td>
                <button class="btn primary small" @click="addMember(user)">加入</button>
              </td>
            </tr>
            <tr v-if="!candidates.length"><td colspan="5" class="empty-cell">没有可加入的用户</td></tr>
          </tbody>
        </table>
        <div class="pager">
          <span class="pg-t">共 {{ candidateTotal }} 条</span>
          <span class="pg-s">
            <button class="btn ghost small" :disabled="candidateQuery.pageNum <= 1" @click="candidatePrev">
              上一页
            </button>
            <span class="pg-cur">{{ candidateQuery.pageNum }} / {{ candidateTotalPages }}</span>
            <button
              class="btn ghost small"
              :disabled="candidateQuery.pageNum >= candidateTotalPages"
              @click="candidateNext"
            >
              下一页
            </button>
          </span>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="candidateVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="detailVisible" class="modal-mask">
    <div class="modal" style="width: 640px">
      <div class="modal-head">
        <span>角色详情 · {{ detailData.role?.name }}</span>
        <span class="x" @click="detailVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="detailLoading" class="detail-loading">加载中…</div>
        <template v-else-if="detailData.role">
          <div class="detail-grid">
            <div><label>角色编码</label><span>{{ detailData.role.code }}</span></div>
            <div><label>角色名称</label><span>{{ detailData.role.name }}</span></div>
            <div><label>数据范围</label><span>{{ dictName('data_scope', detailData.role.dataScope) }}</span></div>
            <div>
              <label>状态</label>
              <span class="tag" :class="dictColor('role_status', String(detailData.role.status))">
                {{ dictName('role_status', String(detailData.role.status)) }}
              </span>
            </div>
            <div><label>成员数</label><span>{{ detailData.memberCount }}</span></div>
            <div><label>菜单权限</label><span>{{ detailData.menuCount }} 项</span></div>
          </div>
          <div class="detail-remark">说明：{{ detailData.role.remark || '—' }}</div>

          <h4 class="detail-sub">最近授权台账</h4>
          <table class="detail-table">
            <thead>
              <tr>
                <th style="width: 28%">时间</th>
                <th style="width: 18%">用户</th>
                <th style="width: 22%">授予角色</th>
                <th style="width: 32%">操作人</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="log in detailData.grants" :key="log.id">
                <td>{{ log.createTime || '—' }}</td>
                <td>用户 #{{ log.userId }}</td>
                <td>{{ log.afterValue || '—' }}</td>
                <td>{{ log.operator || '—' }}</td>
              </tr>
              <tr v-if="!detailData.grants?.length"><td colspan="4" class="empty-cell">暂无授权记录</td></tr>
            </tbody>
          </table>
        </template>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="detailVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="importVisible" class="modal-mask">
    <div class="modal" style="width: 520px">
      <div class="modal-head">
        <span>导入结果</span>
        <span class="x" @click="importVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="import-summary">
          <span class="tag green">导入 {{ importResult.imported }}</span>
          <span class="tag gray">跳过 {{ importResult.skipped }}</span>
        </div>
        <ul v-if="importResult.errors?.length" class="import-errors">
          <li v-for="(err, idx) in importResult.errors" :key="idx">{{ err }}</li>
        </ul>
        <div class="form-tip">编码已存在的角色会自动跳过，菜单权限按导出文件恢复。</div>
      </div>
      <div class="modal-foot">
        <button class="btn primary small" @click="importVisible = false">知道了</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addRoleMember,
  batchRoleStatus,
  createRole,
  deleteRole,
  exportRoleJson,
  fetchDicts,
  fetchMenuTree,
  fetchRoleCandidates,
  fetchRoleDetail,
  fetchRoleMembers,
  fetchRoleMenus,
  fetchRolePage,
  fetchRoles,
  importRoleJson,
  removeRoleMember,
  saveRoleMenus,
  updateRole
} from '@/api/system'

interface FlatMenu {
  id: number
  parentId: number
  name: string
  type: string
  perm?: string
  level: number
}

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', status: '' as '' | number })
const saving = ref(false)
const formVisible = ref(false)
const menuVisible = ref(false)
const memberVisible = ref(false)
const current = ref<any>(null)
const memberRole = ref<any>(null)
const flatMenus = ref<FlatMenu[]>([])
const menuChecked = ref<number[]>([])
const menuKeyword = ref('')
const menuTypeFilter = ref('')
const copyVisible = ref(false)
const copyRoleId = ref<number>()
const allRoles = ref<any[]>([])
const members = ref<any[]>([])
const memberTotal = ref(0)
const memberQuery = reactive({ pageNum: 1, pageSize: 5, keyword: '' })
const selectedRoleIds = ref<number[]>([])
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref<any>({})
const candidateVisible = ref(false)
const candidates = ref<any[]>([])
const candidateTotal = ref(0)
const candidateQuery = reactive({ pageNum: 1, pageSize: 5, keyword: '' })
const importVisible = ref(false)
const importResult = ref<any>({ imported: 0, skipped: 0, errors: [] })
const fileInput = ref<HTMLInputElement>()
const form = reactive({ code: '', name: '', dataScope: 'DEPT', status: 1, remark: '' })

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const memberTotalPages = computed(() => Math.max(1, Math.ceil(memberTotal.value / memberQuery.pageSize)))
const candidateTotalPages = computed(() => Math.max(1, Math.ceil(candidateTotal.value / candidateQuery.pageSize)))
const selectableRoles = computed(() => rows.value.filter((row) => row.protectedFlag !== 1))
const allRolesSelected = computed(
  () =>
    selectableRoles.value.length > 0 &&
    selectableRoles.value.every((row) => selectedRoleIds.value.includes(row.id))
)
const someRolesSelected = computed(() => selectedRoleIds.value.length > 0 && !allRolesSelected.value)

const filteredFlatMenus = computed(() => {
  const kw = menuKeyword.value.trim().toLowerCase()
  const type = menuTypeFilter.value
  if (!kw && !type) {
    return flatMenus.value
  }
  const matched = flatMenus.value.filter((node) => {
    const kwOk =
      !kw ||
      node.name.toLowerCase().includes(kw) ||
      String(node.perm || '').toLowerCase().includes(kw)
    const typeOk = !type || node.type === type
    return kwOk && typeOk
  })
  const visible = new Set<number>()
  matched.forEach((node) => {
    visible.add(node.id)
    ancestors(node.id).forEach((id) => visible.add(id))
  })
  return flatMenus.value.filter((node) => visible.has(node.id))
})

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

function typeColor(type: string) {
  return type === 'M' ? 'blue' : type === 'C' ? 'green' : 'gray'
}

const userStatusMap: Record<number, string> = { 0: '停用', 1: '启用', 2: '冻结', 9: '待授权' }
function userStatusText(status: number) {
  return userStatusMap[status] || '未知'
}

function userStatusColor(status: number) {
  return status === 1 ? 'green' : status === 9 ? 'amber' : status === 2 ? 'red' : 'gray'
}

async function load() {
  const params: Record<string, unknown> = { ...query }
  if (params.status === '') {
    delete params.status
  }
  const data = await fetchRolePage(params)
  rows.value = data.records || []
  total.value = data.total || 0
  selectedRoleIds.value = []
}

function search() {
  query.pageNum = 1
  load()
}

function resetQuery() {
  query.keyword = ''
  query.status = ''
  search()
}

function prev() {
  if (query.pageNum > 1) {
    query.pageNum -= 1
    load()
  }
}

function next() {
  if (query.pageNum < totalPages.value) {
    query.pageNum += 1
    load()
  }
}

function toggleAllRoles(event: Event) {
  selectedRoleIds.value = (event.target as HTMLInputElement).checked
    ? selectableRoles.value.map((row) => row.id)
    : []
}

function toggleRoleSelect(row: any, event: Event) {
  if ((event.target as HTMLInputElement).checked) {
    selectedRoleIds.value = Array.from(new Set([...selectedRoleIds.value, row.id]))
  } else {
    selectedRoleIds.value = selectedRoleIds.value.filter((id) => id !== row.id)
  }
}

async function batchStatus(status: number) {
  const label = status === 1 ? '启用' : '停用'
  await ElMessageBox.confirm(`确认批量${label}选中的 ${selectedRoleIds.value.length} 个角色？`, '提示')
  try {
    await batchRoleStatus(selectedRoleIds.value, status)
    ElMessage.success(`已批量${label}`)
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || `批量${label}失败`)
  }
}

function openCreate() {
  current.value = null
  Object.assign(form, { code: '', name: '', dataScope: 'DEPT', status: 1, remark: '' })
  formVisible.value = true
}

function openEdit(row: any) {
  current.value = row
  Object.assign(form, {
    code: row.code,
    name: row.name,
    dataScope: row.dataScope || 'DEPT',
    status: row.status,
    remark: row.remark || ''
  })
  formVisible.value = true
}

async function submitForm() {
  if (!form.code.trim() || !form.name.trim()) {
    ElMessage.warning('请填写角色编码与名称')
    return
  }
  saving.value = true
  try {
    if (current.value) {
      await updateRole(current.value.id, { ...form })
    } else {
      await createRole({ ...form })
      query.pageNum = 1
    }
    ElMessage.success('保存成功')
    formVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除角色 ${row.name}？`, '提示')
  try {
    await deleteRole(row.id)
    ElMessage.success('角色已删除')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

function flatten(nodes: any[], level = 0): FlatMenu[] {
  const result: FlatMenu[] = []
  nodes.forEach((node) => {
    result.push({ ...node, level })
    if (node.children?.length) {
      result.push(...flatten(node.children, level + 1))
    }
  })
  return result
}

async function openMenus(row: any) {
  current.value = row
  menuKeyword.value = ''
  menuTypeFilter.value = ''
  flatMenus.value = flatten((await fetchMenuTree()) || [])
  menuChecked.value = (await fetchRoleMenus(row.id)) || []
  menuVisible.value = true
}

function descendants(id: number): number[] {
  const result: number[] = []
  const walk = (parentId: number) => {
    flatMenus.value
      .filter((node) => node.parentId === parentId)
      .forEach((node) => {
        result.push(node.id)
        walk(node.id)
      })
  }
  walk(id)
  return result
}

function ancestors(id: number): number[] {
  const result: number[] = []
  let currentId: number | undefined = id
  while (currentId) {
    const node = flatMenus.value.find((item) => item.id === currentId)
    if (!node || !node.parentId) {
      break
    }
    result.push(node.parentId)
    currentId = node.parentId
  }
  return result
}

function isIndeterminate(node: FlatMenu) {
  if (menuChecked.value.includes(node.id)) {
    return false
  }
  return descendants(node.id).some((id) => menuChecked.value.includes(id))
}

function pruneAncestors(selected: Set<number>) {
  let changed = true
  while (changed) {
    changed = false
    for (const id of Array.from(selected)) {
      const hasChildren = flatMenus.value.some((node) => node.parentId === id)
      if (!hasChildren) {
        continue
      }
      const hasSelectedChild = flatMenus.value.some(
        (node) => node.parentId === id && selected.has(node.id)
      )
      if (!hasSelectedChild) {
        selected.delete(id)
        changed = true
      }
    }
  }
}

function toggleMenu(node: FlatMenu, event: Event) {
  const checked = (event.target as HTMLInputElement).checked
  const selected = new Set(menuChecked.value)
  if (checked) {
    selected.add(node.id)
    ancestors(node.id).forEach((id) => selected.add(id))
    descendants(node.id).forEach((id) => selected.add(id))
  } else {
    selected.delete(node.id)
    descendants(node.id).forEach((id) => selected.delete(id))
    pruneAncestors(selected)
  }
  menuChecked.value = Array.from(selected)
}

function selectAllVisible() {
  const selected = new Set(menuChecked.value)
  filteredFlatMenus.value.forEach((node) => {
    selected.add(node.id)
    ancestors(node.id).forEach((id) => selected.add(id))
    descendants(node.id).forEach((id) => selected.add(id))
  })
  menuChecked.value = Array.from(selected)
}

function clearAllMenus() {
  menuChecked.value = []
}

async function openCopy() {
  if (!allRoles.value.length) {
    allRoles.value = (await fetchRoles({ all: true })) || []
  }
  copyRoleId.value = undefined
  copyVisible.value = true
}

async function confirmCopy() {
  if (!copyRoleId.value) {
    ElMessage.warning('请选择来源角色')
    return
  }
  try {
    const ids = await fetchRoleMenus(copyRoleId.value)
    menuChecked.value = ids || []
    copyVisible.value = false
    ElMessage.success(`已复制 ${menuChecked.value.length} 项权限，保存后生效`)
  } catch (e: any) {
    ElMessage.error(e?.message || '复制失败')
  }
}

async function submitMenus() {
  saving.value = true
  try {
    await saveRoleMenus(current.value.id, menuChecked.value.slice().sort((a, b) => a - b))
    ElMessage.success('菜单权限已保存')
    menuVisible.value = false
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function loadMembers() {
  const data = await fetchRoleMembers(memberRole.value.id, { ...memberQuery })
  members.value = data.records || []
  memberTotal.value = data.total || 0
}

async function openMembers(row: any) {
  memberRole.value = row
  memberQuery.pageNum = 1
  memberQuery.keyword = ''
  memberVisible.value = true
  await loadMembers()
}

function searchMembers() {
  memberQuery.pageNum = 1
  loadMembers()
}

function resetMemberQuery() {
  memberQuery.keyword = ''
  searchMembers()
}

function memberPrev() {
  if (memberQuery.pageNum > 1) {
    memberQuery.pageNum -= 1
    loadMembers()
  }
}

function memberNext() {
  if (memberQuery.pageNum < memberTotalPages.value) {
    memberQuery.pageNum += 1
    loadMembers()
  }
}

async function removeMember(member: any) {
  await ElMessageBox.confirm(`确认将 ${member.username} 从角色 ${memberRole.value.name} 中移除？`, '提示')
  try {
    await removeRoleMember(memberRole.value.id, member.id)
    ElMessage.success('成员已移除')
    await loadMembers()
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '移除失败')
  }
}

async function loadCandidates() {
  const data = await fetchRoleCandidates(memberRole.value.id, { ...candidateQuery })
  candidates.value = data.records || []
  candidateTotal.value = data.total || 0
}

function openCandidates() {
  candidateQuery.pageNum = 1
  candidateQuery.keyword = ''
  candidateVisible.value = true
  loadCandidates()
}

function searchCandidates() {
  candidateQuery.pageNum = 1
  loadCandidates()
}

function candidatePrev() {
  if (candidateQuery.pageNum > 1) {
    candidateQuery.pageNum -= 1
    loadCandidates()
  }
}

function candidateNext() {
  if (candidateQuery.pageNum < candidateTotalPages.value) {
    candidateQuery.pageNum += 1
    loadCandidates()
  }
}

async function addMember(user: any) {
  await ElMessageBox.confirm(
    `确认将 ${user.username} 加入角色 ${memberRole.value.name}？其原有角色将被替换。`,
    '提示'
  )
  try {
    await addRoleMember(memberRole.value.id, user.id)
    ElMessage.success('成员已加入')
    await loadCandidates()
    await loadMembers()
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '添加失败')
  }
}

async function openDetail(row: any) {
  detailVisible.value = true
  detailLoading.value = true
  detailData.value = {}
  try {
    detailData.value = await fetchRoleDetail(row.id)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载详情失败')
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

async function exportRoles() {
  try {
    downloadBlob(await exportRoleJson(), '角色配置.json')
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败')
  }
}

function pickImport() {
  fileInput.value?.click()
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) {
    return
  }
  try {
    const result = await importRoleJson(file!)
    importResult.value = result
    importVisible.value = true
    ElMessage.success(`导入完成：新增 ${result.imported} 个，跳过 ${result.skipped} 个`)
    query.pageNum = 1
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '导入失败')
  } finally {
    input.value = ''
  }
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts(['data_scope', 'role_status', 'menu_type'])
  } catch {
    dicts.value = {}
  }
  await load()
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

.member-toolbar,
.menu-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.member-toolbar .search,
.menu-toolbar .search {
  width: 200px;
}

.menu-count {
  margin-left: auto;
  font-size: 12px;
  color: #6b7280;
}

.menu-tree {
  max-height: 48vh;
  overflow-y: auto;
  border: 1px solid #eef0f3;
  border-radius: 8px;
  padding: 8px 10px;
}

.menu-node {
  padding-top: 5px;
  padding-bottom: 5px;
}

.menu-node label {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: #374151;
  cursor: pointer;
}

.menu-node em {
  font-style: normal;
  font-size: 11px;
  color: #9ca3af;
}

.batch-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  padding: 8px 12px;
  background: #fdf7e8;
  border: 1px solid #f1e3bf;
  border-radius: 8px;
  font-size: 12.5px;
  color: #8a6d3b;
}

.batch-count {
  font-weight: 600;
}

.hidden-file {
  display: none;
}

.detail-loading {
  padding: 30px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 18px;
  background: #f9fafc;
  border-radius: 8px;
  padding: 12px 14px;
  font-size: 12.5px;
  color: #374151;
}

.detail-grid label {
  display: inline-block;
  width: 68px;
  color: #94a3b8;
}

.detail-remark {
  margin-top: 8px;
  font-size: 12.5px;
  color: #6b7280;
}

.detail-sub {
  margin: 16px 0 8px;
  font-size: 13px;
  color: #374151;
}

.detail-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

.detail-table th {
  text-align: left;
  color: #64748b;
  font-weight: 600;
  background: #f7f9fc;
  padding: 7px 8px;
  border-bottom: 1px solid #e6ebf2;
}

.detail-table td {
  padding: 7px 8px;
  border-bottom: 1px solid #f2f4f7;
  color: #4b5563;
}

.import-summary {
  display: flex;
  gap: 10px;
  margin-bottom: 10px;
}

.import-errors {
  max-height: 180px;
  overflow-y: auto;
  margin: 0 0 10px;
  padding: 8px 12px 8px 26px;
  background: #fef2f2;
  border-radius: 8px;
  font-size: 12px;
  color: #b91c1c;
  line-height: 1.8;
}
</style>
