<template>
  <div class="org-wrap">
    <div class="card org-left">
      <h3>
        组织机构
        <span class="org-h3-btns">
          <button class="btn ghost small" v-perm="'system:dept:create'" @click="openOrg('same')">
            ＋ 同级机关
          </button>
          <button class="btn ghost small" v-perm="'system:dept:create'" @click="openOrg('child')">
            ＋ 下级机关
          </button>
        </span>
      </h3>
      <input v-model="orgKeyword" class="um-inp tree-search" placeholder="搜索机关 / 部门 / 账号" />
      <div class="org-tree">
        <div
          v-for="node in orgNodes"
          :key="node.id"
          class="org-node"
          :class="[`lv${node.level}`, { on: node.id === activeOrgId }]"
          :style="{ paddingLeft: 8 + (node.level - 1) * 18 + 'px' }"
          @click="selectOrg(node)"
        >
          <span
            v-if="node.hasChild"
            class="cr"
            @click.stop="toggleOrg(node.id)"
          >{{ orgClosed[node.id] ? '▸' : '▾' }}</span>
          <span v-else class="cr ph">·</span>
          <span class="oi"></span>
          <span class="nm">{{ node.name }}</span>
          <span class="ct">{{ node.totalUserCount }}</span>
        </div>
        <div v-if="!orgNodes.length" class="tree-empty">没有匹配的机关或部门</div>
      </div>
    </div>

    <div class="card org-right">
      <div class="org-info">
        <div class="oi-inner">
          <div class="oi-l">
            <div class="oi-nm">
              {{ currentDept?.name || '—' }}
              <span class="tag" :class="currentDept?.deptType === 'ORG' ? 'blue' : 'green'">
                {{ currentDept?.deptType === 'ORG' ? '机关' : '部门' }}
              </span>
              <span class="tag" :class="currentDept?.status === 1 ? 'green' : 'gray'">
                {{ currentDept?.status === 1 ? '启用' : '停用' }}
              </span>
            </div>
            <div v-if="currentDept?.deptType !== 'ORG'" class="oi-meta">
              <span class="oi-i"><em>编码</em><b>{{ currentDept?.code || '—' }}</b></span>
              <span class="oi-i"><em>负责人</em><b>{{ currentDept?.leader || '—' }}</b></span>
              <span class="oi-i"><em>上级</em><b>{{ parentName || '—' }}</b></span>
              <span class="oi-i"><em>账号</em><b>{{ currentDept?.userCount || 0 }} 个</b></span>
              <span class="oi-i"><em>印章</em><b>{{ currentDept?.sealUrl ? '已上传' : '未上传' }}</b>
                <button class="link-btn" v-perm="'system:dept:update'" @click="openSeal(currentDept)">
                  {{ currentDept?.sealUrl ? '查看' : '上传' }}
                </button>
              </span>
            </div>
          </div>
          <div class="oi-r">
            <button class="btn ghost small" v-perm="'system:dept:update'" @click="openDeptForm(currentDept)">
              编辑
            </button>
            <button
              class="btn ghost small"
              v-perm="'system:dept:update'"
              :disabled="currentDept?.parentId === 0"
              @click="toggleDeptStatus"
            >
              {{ currentDept?.status === 1 ? '停用' : '启用' }}
            </button>
            <button
              class="btn ghost small danger-text"
              v-perm="'system:dept:delete'"
              :disabled="currentDept?.parentId === 0"
              @click="removeDept"
            >
              删除
            </button>
          </div>
        </div>
      </div>

      <div v-if="currentDept?.deptType === 'ORG'">
        <h3>
          下级部门
          <span class="org-sub">共 {{ childDepts.length }} 个部门 · {{ currentDept?.totalUserCount || 0 }} 个账号</span>
          <span class="org-h3-btns">
            <button class="btn ghost small" v-perm="'system:dept:create'" @click="openDeptCreate">
              ＋ 新增部门
            </button>
            <button class="btn ghost small" @click="exportDeptCsv">导出</button>
          </span>
        </h3>
        <table class="um-tb">
          <thead>
            <tr>
              <th style="width: 24%">部门名称</th>
              <th style="width: 12%">部门编码</th>
              <th style="width: 15%">负责人</th>
              <th style="width: 8%">账号数</th>
              <th style="width: 8%">状态</th>
              <th style="width: 10%">印章</th>
              <th style="width: 23%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="dept in childDepts" :key="dept.id">
              <td>
                <b class="dept-name">{{ dept.name }}</b>
              </td>
              <td class="code">{{ dept.code }}</td>
              <td>{{ dept.leader || '—' }}</td>
              <td>{{ dept.userCount }}</td>
              <td>
                <span class="tag" :class="dept.status === 1 ? 'green' : 'gray'">
                  {{ dept.status === 1 ? '启用' : '停用' }}
                </span>
              </td>
              <td>
                <span v-if="dept.sealUrl" class="tag blue">已上传</span>
                <span v-else class="muted">未上传</span>
                <button class="link-btn" v-perm="'system:dept:update'" @click="openSeal(dept)">
                  {{ dept.sealUrl ? '查看' : '上传' }}
                </button>
              </td>
              <td>
                <span class="op-cell">
                  <button class="btn ghost small" @click="enterDept(dept)">维护用户</button>
                  <button class="btn ghost small" v-perm="'system:dept:update'" @click="openDeptForm(dept)">
                    编辑
                  </button>
                  <button class="btn ghost small" v-perm="'system:dept:update'" @click="toggleDept(dept)">
                    {{ dept.status === 1 ? '停用' : '启用' }}
                  </button>
                  <button class="btn danger small" v-perm="'system:dept:delete'" @click="removeDeptRow(dept)">
                    删除
                  </button>
                </span>
              </td>
            </tr>
            <tr v-if="!childDepts.length">
              <td colspan="7" class="empty-cell">
                该机关下暂无部门 · 点右上「＋ 新增部门」在本机关下建部门，再到部门里维护用户
              </td>
            </tr>
          </tbody>
        </table>
        <div class="um-note">
          部门是<b>数据权限的落地单位</b>：部门编码用于项目归属匹配，创建后不可修改。点行内「维护用户」即可进入该部门，在其下新增与维护账号。
        </div>
      </div>

      <div v-else>
        <h3>
          <a class="org-back" @click="goParent">← 上级</a>账号清单
          <span class="org-sub">共 {{ userTotal }} 个账号</span>
          <span class="org-h3-btns">
            <button
              class="btn primary small"
              v-perm="'system:user:create'"
              :disabled="currentDept?.status !== 1"
              :title="currentDept?.status !== 1 ? '部门已停用，暂停新增用户' : ''"
              @click="openUserForm()"
            >
              ＋ 新增用户
            </button>
            <button class="btn ghost small" @click="exportUserList">导出清单</button>
          </span>
        </h3>
        <div v-if="currentDept?.status !== 1" class="stop-tip">
          该部门<b>已停用</b>：仍可查看与维护已有账号（编辑、停用、冻结、解锁、重置口令），但不能新增用户，也不能把其他账号调入本部门。
        </div>
        <div class="um-bar">
          <input v-model="userQuery.keyword" class="um-inp" style="width: 210px" placeholder="搜索账号 / 姓名" @keyup.enter="searchUsers" />
          <select v-model="userQuery.status" class="um-inp" style="width: 126px" @change="searchUsers">
            <option value="">全部状态</option>
            <option v-for="item in options('user_status')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
          <button class="btn ghost small" @click="searchUsers">查询</button>
          <span class="um-cnt">共 {{ userTotal }} 个账号</span>
        </div>
        <table class="um-tb">
          <thead>
            <tr>
              <th style="width: 12%">账号</th>
              <th style="width: 9%">姓名</th>
              <th style="width: 19%">所属部门</th>
              <th style="width: 17%">角色</th>
              <th style="width: 9%">状态</th>
              <th style="width: 12%">最近登录</th>
              <th style="width: 22%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in userRows" :key="row.id">
              <td>
                <b class="acc">{{ row.username }}</b>
                <span v-if="row.protectedFlag === 1" class="tag blue mini">受保护</span>
              </td>
              <td>{{ row.realName || '—' }}</td>
              <td :title="row.deptName">{{ row.deptName || '—' }}</td>
              <td>{{ row.roleNames || '未授权' }}</td>
              <td>
                <span class="tag" :class="statusColor(row.status)">{{ statusText(row.status) }}</span>
              </td>
              <td class="muted">{{ fmt(row.lastLoginTime) || '—' }}</td>
              <td>
                <span class="op-cell">
                  <template v-if="row.protectedFlag === 1">
                    <button class="btn ghost small" @click="viewProtected(row)">查看</button>
                  </template>
                  <template v-else-if="row.status === 9">
                    <button class="btn ghost small" v-perm="'system:user:update'" @click="openUserForm(row)">编辑</button>
                    <button class="btn danger small" v-perm="'system:user:delete'" @click="removeUser(row)">注销</button>
                  </template>
                  <template v-else-if="row.status === 2">
                    <button class="btn ghost small" v-perm="'system:user:unlock'" @click="unlock(row)">解锁</button>
                    <button class="btn ghost small" v-perm="'system:user:reset'" @click="resetPasswordRow(row)">
                      重置口令
                    </button>
                  </template>
                  <template v-else-if="row.status === 0">
                    <button class="btn ghost small" v-perm="'system:user:update'" @click="openUserForm(row)">编辑</button>
                    <button class="btn ghost small" v-perm="'system:user:status'" @click="changeStatus(row, 1)">启用</button>
                    <button class="btn ghost small" v-perm="'system:user:status'" @click="changeStatus(row, 2)">冻结</button>
                    <button class="btn ghost small" v-perm="'system:user:reset'" @click="resetPasswordRow(row)">
                      重置口令
                    </button>
                  </template>
                  <template v-else>
                    <button class="btn ghost small" v-perm="'system:user:update'" @click="openUserForm(row)">编辑</button>
                    <button class="btn ghost small" v-perm="'system:user:status'" @click="changeStatus(row, 0)">停用</button>
                    <button class="btn ghost small" v-perm="'system:user:status'" @click="changeStatus(row, 2)">冻结</button>
                    <button class="btn ghost small" v-perm="'system:user:reset'" @click="resetPasswordRow(row)">
                      重置口令
                    </button>
                  </template>
                </span>
              </td>
            </tr>
            <tr v-if="!userRows.length">
              <td colspan="7" class="empty-cell">没有匹配的账号</td>
            </tr>
          </tbody>
        </table>
        <div v-if="userTotal > userQuery.pageSize" class="pager">
          <span class="pg-t">共 {{ userTotal }} 条</span>
          <span class="pg-s">
            <button class="btn ghost small" :disabled="userQuery.pageNum <= 1" @click="userPrev">上一页</button>
            <span class="pg-cur">{{ userQuery.pageNum }} / {{ userPages }}</span>
            <button class="btn ghost small" :disabled="userQuery.pageNum >= userPages" @click="userNext">下一页</button>
          </span>
        </div>
        <div class="um-note">
          建户与授权<b>分属两人</b>：本页只管账户（建户 / 停用 / 冻结 / 解锁 / 重置口令 / 注销），新建账号为「待授权」，须安全管理员在「用户授权管理」授予角色后方可登录；<b>三员账号受保护</b>，不可由任何管理员重置或停用。
        </div>
      </div>
    </div>
  </div>

  <div v-if="deptVisible" class="modal-mask">
    <div class="modal" style="width: 580px">
      <div class="modal-head">
        <span>{{ deptForm.id ? '编辑' : '新增' }}{{ deptForm.deptType === 'ORG' ? '机关' : '部门' }}</span>
        <span class="x" @click="deptVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="form-grid">
          <div class="field">
            <label>名称<em>*</em></label>
            <input v-model="deptForm.name" placeholder="如 蚌埠市财政局" />
          </div>
          <div class="field">
            <label>编码<em>*</em></label>
            <input v-model="deptForm.code" placeholder="如 340300" />
          </div>
          <div class="field">
            <label>上级<em>*</em></label>
            <select v-model="deptForm.parentId">
              <option :value="0">（根节点）</option>
              <option v-for="item in parentOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>负责人</label>
            <input v-model="deptForm.leader" placeholder="如 债务科 张××" />
          </div>
        </div>
        <div class="um-note" style="margin: 14px 0 0">
          部门编码用于<b>项目归属匹配</b>，创建后不可修改；新增部门默认数据范围「本部门」。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="deptVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitDept">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="userVisible" class="modal-mask">
    <div class="modal" style="width: 620px">
      <div class="modal-head">
        <span>{{ userForm.id ? '编辑账号' : '新增用户' }}</span>
        <span class="x" @click="userVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="form-grid">
          <div class="field">
            <label>账号<em>*</em></label>
            <input v-model="userForm.username" :disabled="!!userForm.id" placeholder="如 zhaolei" />
          </div>
          <div class="field">
            <label>姓名<em>*</em></label>
            <input v-model="userForm.realName" placeholder="如 赵磊" />
          </div>
          <div class="field">
            <label>所属部门<em>*</em></label>
            <select v-model="userForm.deptId">
              <option :value="undefined">请选择部门</option>
              <option
                v-for="dept in deptOptions"
                :key="dept.id"
                :value="dept.id"
                :disabled="dept.status !== 1"
              >
                {{ dept.name }}{{ dept.status === 1 ? '' : '（已停用）' }}
              </option>
            </select>
          </div>
          <div class="field">
            <label>手机号</label>
            <input v-model="userForm.phone" placeholder="11 位手机号" />
          </div>
          <div class="field">
            <label>数据范围</label>
            <div class="readonly-box">随所授角色的数据范围生效</div>
          </div>
          <div class="field">
            <label>状态</label>
            <div class="readonly-box">{{ userForm.id ? statusText(userForm.status) : '待授权（建户后待授予角色）' }}</div>
          </div>
          <div v-if="userForm.id && !userForm.protectedFlag" class="field region-field">
            <label>审核区划</label>
            <RegionMultiSelect v-model="reviewerRegions" />
          </div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="userVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitUser">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="sealVisible" class="modal-mask">
    <div class="modal" style="width: 540px">
      <div class="modal-head">
        <span>部门印章 · {{ sealTarget?.name }}</span>
        <span class="x" @click="closeSeal">✕</span>
      </div>
      <div class="modal-body">
        <div class="seal-box">
          <img v-if="sealPreviewUrl" :src="sealPreviewUrl" alt="部门印章" />
          <div v-else class="seal-empty">尚未上传印章</div>
        </div>
        <div class="field">
          <label>选择印章图片</label>
          <input
            ref="sealInput"
            type="file"
            accept="image/png,image/jpeg,image/webp"
            class="seal-input"
            @change="onSealChange"
          />
        </div>
        <div class="um-note" style="margin-top: 14px">
          支持 <b>PNG / JPG / WEBP</b>，单文件不超过 3MB。上传后文件保存到服务端<b>文件系统</b>（dept-seal 目录），
          库中仅记录相对路径；查看印章需经鉴权接口读取，不暴露物理路径。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="closeSeal">关闭</button>
        <button
          v-if="sealTarget?.sealUrl"
          class="btn danger small"
          v-perm="'system:dept:update'"
          :disabled="sealUploading"
          @click="removeSeal"
        >
          删除印章
        </button>
        <button
          class="btn primary small"
          v-perm="'system:dept:update'"
          :disabled="!sealFile || sealUploading"
          @click="submitSeal"
        >
          {{ sealUploading ? '上传中…' : sealTarget?.sealUrl ? '替换印章' : '上传印章' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  changeDeptStatus,
  changeUserStatus,
  createDept,
  createUser,
  deleteDept,
  deleteDeptSeal,
  deleteUser,
  exportUserCsv,
  fetchDeptOverview,
  fetchDeptSeal,
  fetchDicts,
  fetchUsers,
  resetPassword,
  unlockUser,
  updateDept,
  updateUser,
  uploadDeptSeal
} from '@/api/system'
import RegionMultiSelect from '@/components/RegionMultiSelect.vue'
import {
  fetchReviewerRegions,
  saveReviewerRegions,
  type ReviewerRegion
} from '@/api/alloc'

interface OrgNode {
  id: number
  parentId: number
  name: string
  deptType: string
  level: number
  hasChild: boolean
  totalUserCount: number
}

const depts = ref<any[]>([])
const activeOrgId = ref<number>()
const orgKeyword = ref('')
const orgClosed = reactive<Record<number, boolean>>({})
const dicts = ref<Record<string, any[]>>({})

const userRows = ref<any[]>([])
const userTotal = ref(0)
const userQuery = reactive({ pageNum: 1, pageSize: 200, keyword: '', status: '' as '' | number })

const deptVisible = ref(false)
const deptForm = reactive({
  id: undefined as number | undefined,
  parentId: 0 as number,
  name: '',
  code: '',
  leader: '',
  deptType: 'DEPT'
})

const userVisible = ref(false)
const userForm = reactive({
  id: undefined as number | undefined,
  username: '',
  realName: '',
  deptId: undefined as any,
  phone: '',
  status: 9,
  protectedFlag: 0
})
const reviewerRegions = ref<ReviewerRegion[]>([])
const reviewerRegionsLoaded = ref(false)
const saving = ref(false)

const sealVisible = ref(false)
const sealTarget = ref<any>(null)
const sealPreviewUrl = ref('')
const sealFile = ref<File | null>(null)
const sealInput = ref<HTMLInputElement>()
const sealUploading = ref(false)

const currentDept = computed(() => depts.value.find((dept) => dept.id === activeOrgId.value))
const parentName = computed(
  () => depts.value.find((dept) => dept.id === currentDept.value?.parentId)?.name || ''
)
const childDepts = computed(() =>
  depts.value
    .filter((dept) => dept.parentId === activeOrgId.value && dept.deptType !== 'ORG')
    .sort((a, b) => String(a.code).localeCompare(String(b.code)))
)
const deptOptions = computed(() => depts.value.filter((dept) => dept.deptType !== 'ORG'))
const userPages = computed(() => Math.max(1, Math.ceil(userTotal.value / userQuery.pageSize)))

const orgNodes = computed<OrgNode[]>(() => {
  const orgs = depts.value.filter((dept) => dept.deptType === 'ORG')
  const keyword = orgKeyword.value.trim()
  const matched = new Set<number>()
  if (keyword) {
    depts.value.forEach((dept) => {
      const hit = dept.name.includes(keyword) || String(dept.code || '').includes(keyword)
      if (hit) {
        matched.add(dept.id)
        let parentId = dept.parentId
        while (parentId) {
          matched.add(parentId)
          parentId = depts.value.find((item) => item.id === parentId)?.parentId || 0
        }
      }
    })
  }
  const result: OrgNode[] = []
  const walk = (parentId: number, level: number) => {
    orgs
      .filter((dept) => (dept.parentId || 0) === parentId)
      .forEach((dept) => {
        const hasChild = orgs.some((item) => (item.parentId || 0) === dept.id)
        const visible = !keyword || matched.has(dept.id)
        if (visible) {
          result.push({
            id: dept.id,
            parentId: dept.parentId,
            name: dept.name,
            deptType: dept.deptType,
            level,
            hasChild,
            totalUserCount: dept.totalUserCount || 0
          })
        }
        if (hasChild && (!orgClosed[dept.id] || keyword)) {
          walk(dept.id, level + 1)
        }
      })
  }
  walk(0, 1)
  return result
})

const parentOptions = computed(() =>
  depts.value.filter((dept) => {
    if (dept.deptType !== 'ORG') {
      return false
    }
    if (!deptForm.id) {
      return true
    }
    return dept.id !== deptForm.id && !isDescendant(dept.id, deptForm.id)
  })
)

function options(type: string) {
  return dicts.value[type] || []
}

function statusText(status: number) {
  const hit = options('user_status').find((item) => item.code === String(status))
  if (hit) {
    return hit.name
  }
  return { 0: '停用', 1: '启用', 2: '冻结', 9: '待授权' }[status] || '未知'
}

function statusColor(status: number) {
  return { 0: 'gray', 1: 'green', 2: 'amber', 9: 'blue' }[status] || 'gray'
}

function fmt(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : value
}

function isDescendant(candidateId: number, rootId: number): boolean {
  let currentId: number | undefined = candidateId
  while (currentId) {
    const node = depts.value.find((item) => item.id === currentId)
    if (!node) {
      return false
    }
    if (node.parentId === rootId) {
      return true
    }
    currentId = node.parentId
  }
  return false
}

async function loadDepts() {
  depts.value = (await fetchDeptOverview()) || []
  if (!activeOrgId.value) {
    const root = depts.value.find((dept) => (dept.parentId || 0) === 0)
    activeOrgId.value = root?.id
  }
}

async function loadUsers() {
  if (!activeOrgId.value) {
    return
  }
  const data = await fetchUsers({
    pageNum: userQuery.pageNum,
    pageSize: userQuery.pageSize,
    keyword: userQuery.keyword || undefined,
    status: userQuery.status === '' ? undefined : userQuery.status,
    deptId: activeOrgId.value
  })
  userRows.value = data.records || []
  userTotal.value = data.total || 0
}

async function refreshAll() {
  await loadDepts()
  if (currentDept.value?.deptType !== 'ORG') {
    await loadUsers()
  }
}

function selectOrg(node: OrgNode) {
  activeOrgId.value = node.id
  userQuery.pageNum = 1
  userQuery.keyword = ''
  userQuery.status = ''
  userRows.value = []
  userTotal.value = 0
  if (currentDept.value?.deptType !== 'ORG') {
    loadUsers()
  }
}

function toggleOrg(id: number) {
  orgClosed[id] = !orgClosed[id]
}

function enterDept(dept: any) {
  activeOrgId.value = dept.id
  userQuery.pageNum = 1
  userQuery.keyword = ''
  userQuery.status = ''
  loadUsers()
}

function goParent() {
  const parentId = currentDept.value?.parentId
  if (parentId) {
    activeOrgId.value = parentId
    userRows.value = []
    userTotal.value = 0
  }
}

function searchUsers() {
  userQuery.pageNum = 1
  loadUsers()
}

function userPrev() {
  if (userQuery.pageNum > 1) {
    userQuery.pageNum -= 1
    loadUsers()
  }
}

function userNext() {
  if (userQuery.pageNum < userPages.value) {
    userQuery.pageNum += 1
    loadUsers()
  }
}

function openOrg(mode: 'same' | 'child') {
  const current = currentDept.value
  if (!current || current.deptType !== 'ORG') {
    ElMessage.warning('当前选中的是部门：部门下不再设下级，请直接「新增用户」')
    return
  }
  if (mode === 'same' && current.parentId === 0) {
    ElMessage.warning(`顶级机关（${current.name}）没有同级机关，可用「＋下级机关」新增`)
    return
  }
  deptForm.id = undefined
  deptForm.deptType = 'ORG'
  deptForm.name = ''
  deptForm.code = ''
  deptForm.leader = ''
  deptForm.parentId = mode === 'same' ? current.parentId : current.id
  deptVisible.value = true
}

function openDeptCreate() {
  deptForm.id = undefined
  deptForm.deptType = 'DEPT'
  deptForm.name = ''
  deptForm.code = ''
  deptForm.leader = ''
  deptForm.parentId = activeOrgId.value || 0
  deptVisible.value = true
}

function openDeptForm(dept: any) {
  if (!dept) {
    return
  }
  deptForm.id = dept.id
  deptForm.deptType = dept.deptType
  deptForm.name = dept.name
  deptForm.code = dept.code
  deptForm.leader = dept.leader || ''
  deptForm.parentId = dept.parentId
  deptVisible.value = true
}

async function submitDept() {
  if (!deptForm.name.trim() || !deptForm.code.trim()) {
    ElMessage.warning('名称与编码为必填项')
    return
  }
  if (deptForm.deptType === 'DEPT' && !deptForm.parentId) {
    ElMessage.warning('部门必须挂在机关下')
    return
  }
  saving.value = true
  try {
    const payload = {
      parentId: deptForm.parentId,
      name: deptForm.name.trim(),
      code: deptForm.code.trim(),
      leader: deptForm.leader.trim(),
      deptType: deptForm.deptType
    }
    if (deptForm.id) {
      await updateDept(deptForm.id, payload)
    } else {
      await createDept(payload)
    }
    ElMessage.success('保存成功')
    deptVisible.value = false
    await refreshAll()
  } finally {
    saving.value = false
  }
}

async function toggleDept(dept: any) {
  await changeDeptStatus(dept.id, dept.status === 1 ? 0 : 1)
  ElMessage.success(`已${dept.status === 1 ? '停用' : '启用'}「${dept.name}」`)
  await refreshAll()
}

async function toggleDeptStatus() {
  if (currentDept.value) {
    await toggleDept(currentDept.value)
  }
}

async function removeDeptRow(dept: any) {
  await ElMessageBox.confirm(
    `删除后部门不可恢复，且仅当部门下无下级、无账号时允许删除。确定删除「${dept.name}」吗？`,
    '确认删除部门？',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  await deleteDept(dept.id)
  ElMessage.success('部门已删除')
  await refreshAll()
}

async function removeDept() {
  if (currentDept.value) {
    await removeDeptRow(currentDept.value)
  }
}

async function openUserForm(row?: any) {
  userForm.id = row?.id
  userForm.username = row?.username || ''
  userForm.realName = row?.realName || ''
  userForm.deptId = row?.deptId || activeOrgId.value
  userForm.phone = row?.phone || ''
  userForm.status = row?.status ?? 9
  userForm.protectedFlag = Number(row?.protectedFlag || 0)
  reviewerRegions.value = []
  reviewerRegionsLoaded.value = false
  userVisible.value = true
  if (userForm.id && !userForm.protectedFlag) {
    try {
      reviewerRegions.value = await fetchReviewerRegions(userForm.id)
      reviewerRegionsLoaded.value = true
    } catch {
      reviewerRegionsLoaded.value = false
    }
  }
}

async function submitUser() {
  if (!userForm.username.trim() || !userForm.realName.trim() || !userForm.deptId) {
    ElMessage.warning('账号、姓名、所属部门为必填项')
    return
  }
  saving.value = true
  try {
    if (userForm.id) {
      await updateUser(userForm.id, {
        realName: userForm.realName.trim(),
        deptId: userForm.deptId,
        phone: userForm.phone.trim()
      })
      if (!userForm.protectedFlag && reviewerRegionsLoaded.value) {
        await saveReviewerRegions(
          userForm.id,
          reviewerRegions.value.map(({ regionCode, reviewerTier }) => ({
            regionCode,
            reviewerTier
          }))
        )
      }
      ElMessage.success('账号资料已更新')
    } else {
      await createUser({
        username: userForm.username.trim(),
        realName: userForm.realName.trim(),
        deptId: userForm.deptId,
        phone: userForm.phone.trim()
      })
      ElMessage.success('账号已创建（待授权）· 请通知安全管理员完成角色授权')
    }
    userVisible.value = false
    await refreshAll()
  } finally {
    saving.value = false
  }
}

function viewProtected(row: any) {
  ElMessage.info(
    `三员账号 ${row.username}（${row.realName}）· 角色 ${row.roleNames || '—'} · 由系统初始化维护，常规流程不可变更`
  )
}

async function changeStatus(row: any, status: number) {
  const label = { 0: '停用', 1: '启用', 2: '冻结' }[status] || '变更'
  await ElMessageBox.confirm(`确定${label}账号「${row.username}」吗？操作将记入审计日志。`, `确认${label}？`, {
    type: 'warning',
    confirmButtonText: `确认${label}`,
    cancelButtonText: '取消'
  })
  await changeUserStatus(row.id, status)
  ElMessage.success(`账号 ${row.username} 已${label}`)
  await loadUsers()
}

async function unlock(row: any) {
  const { value } = await ElMessageBox.prompt('解锁须填写原因（如：本人申请，工单号 XXX）', '解锁账号', {
    confirmButtonText: '确认解锁',
    cancelButtonText: '取消',
    inputPlaceholder: '解锁原因',
    inputValidator: (input: string) => (input && input.trim() ? true : '解锁原因不能为空')
  })
  await unlockUser(row.id, value.trim())
  ElMessage.success(`账号 ${row.username} 已解锁，原因已记入审计日志`)
  await loadUsers()
}

async function resetPasswordRow(row: any) {
  await ElMessageBox.confirm(
    `将为账号「${row.realName || row.username}」生成一次性随机口令，界面不显示明文，本人首次登录须强制修改。确定重置吗？`,
    '确认重置口令？',
    { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' }
  )
  await resetPassword(row.id)
  ElMessage.success('已重置，请通知本人')
  await loadUsers()
}

async function removeUser(row: any) {
  await ElMessageBox.confirm(
    `注销后账号「${row.realName || row.username}」不可再登录，历史操作日志保留。仅待授权且未登录过的账号允许注销。确定注销吗？`,
    '确认注销账号？',
    { type: 'warning', confirmButtonText: '确认注销', cancelButtonText: '取消' }
  )
  await deleteUser(row.id)
  ElMessage.success('账号已注销，凭据与权限同步回收')
  await refreshAll()
}

function exportDeptCsv() {
  const header = '部门名称,部门编码,负责人,账号数,状态\n'
  const body = childDepts.value
    .map(
      (dept) =>
        `${dept.name},${dept.code},${dept.leader || ''},${dept.userCount},${dept.status === 1 ? '启用' : '停用'}`
    )
    .join('\n')
  downloadCsv(`${currentDept.value?.name || '机关'}-部门清单.csv`, header + body)
}

async function exportUserList() {
  const blob = await exportUserCsv({ deptId: activeOrgId.value })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${currentDept.value?.name || '部门'}-账号清单.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function downloadCsv(fileName: string, content: string) {
  const blob = new Blob(['\ufeff' + content], { type: 'text/csv;charset=UTF-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

function revokeSealPreview() {
  if (sealPreviewUrl.value) {
    URL.revokeObjectURL(sealPreviewUrl.value)
    sealPreviewUrl.value = ''
  }
}

async function openSeal(dept: any) {
  if (!dept) {
    return
  }
  sealTarget.value = dept
  sealFile.value = null
  revokeSealPreview()
  sealVisible.value = true
  await nextTick()
  if (sealInput.value) {
    sealInput.value.value = ''
  }
  if (dept.sealUrl) {
    try {
      const blob = await fetchDeptSeal(dept.id)
      sealPreviewUrl.value = URL.createObjectURL(blob)
    } catch {
      // 鉴权失败或文件缺失时保持空态，错误提示由请求拦截器统一给出
    }
  }
}

function closeSeal() {
  sealVisible.value = false
  sealFile.value = null
  revokeSealPreview()
}

function onSealChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) {
    return
  }
  if (!/\.(png|jpe?g|webp)$/i.test(file.name)) {
    ElMessage.warning('仅支持 PNG / JPG / WEBP 图片')
    input.value = ''
    return
  }
  if (file.size > 3 * 1024 * 1024) {
    ElMessage.warning('印章图片不能超过 3MB')
    input.value = ''
    return
  }
  sealFile.value = file
  revokeSealPreview()
  sealPreviewUrl.value = URL.createObjectURL(file)
}

async function submitSeal() {
  if (!sealTarget.value || !sealFile.value) {
    return
  }
  sealUploading.value = true
  try {
    const deptId = sealTarget.value.id
    await uploadDeptSeal(deptId, sealFile.value)
    ElMessage.success(`已上传「${sealTarget.value.name}」印章，文件已保存至文件系统`)
    sealFile.value = null
    if (sealInput.value) {
      sealInput.value.value = ''
    }
    await loadDepts()
    const fresh = depts.value.find((dept) => dept.id === deptId)
    if (fresh) {
      sealTarget.value = fresh
      await openSeal(fresh)
    }
  } finally {
    sealUploading.value = false
  }
}

async function removeSeal() {
  if (!sealTarget.value) {
    return
  }
  const deptId = sealTarget.value.id
  await ElMessageBox.confirm(
    `删除后「${sealTarget.value.name}」的印章文件将从文件系统移除且不可恢复。确定删除吗？`,
    '确认删除印章？',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  await deleteDeptSeal(deptId)
  ElMessage.success('印章已删除')
  sealFile.value = null
  if (sealInput.value) {
    sealInput.value.value = ''
  }
  await loadDepts()
  sealTarget.value = depts.value.find((dept) => dept.id === deptId) || sealTarget.value
  revokeSealPreview()
}

onUnmounted(revokeSealPreview)

onMounted(async () => {
  dicts.value = (await fetchDicts(['user_status', 'data_scope'])) || {}
  await loadDepts()
  if (currentDept.value?.deptType !== 'ORG') {
    await loadUsers()
  }
})
</script>

<style scoped>
.org-wrap {
  display: grid;
  grid-template-columns: 292px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.org-left {
  width: 292px;
}

.org-right {
  min-width: 0;
}

.tree-search {
  width: 100%;
  margin: 2px 0 10px;
}

.org-tree {
  max-height: calc(100vh - 296px);
  overflow: auto;
  padding-right: 2px;
}

.org-node {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 9px;
  border-radius: 7px;
  cursor: pointer;
  font-size: 12.5px;
  color: #374151;
  transition: background 0.12s;
}

.org-node:hover {
  background: #f2f7fc;
}

.org-node.on {
  background: #eaf2fc;
  color: #185fa5;
  font-weight: 600;
}

.org-node .cr {
  width: 14px;
  text-align: center;
  font-size: 10px;
  color: #9ca3af;
  flex: none;
}

.org-node .cr.ph {
  visibility: hidden;
}

.org-node .oi {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex: none;
  background: #185fa5;
}

.org-node.lv2 .oi {
  background: #2e9bd4;
}

.org-node.lv3 .oi {
  background: #9cc4e4;
}

.org-node .nm {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.org-node .ct {
  font-size: 11px;
  color: #9ca3af;
}

.org-node.on .ct {
  color: #185fa5;
}

.tree-empty {
  padding: 12px;
  font-size: 12px;
  color: #9ca3af;
}

.org-legend {
  display: flex;
  gap: 14px;
  margin-top: 10px;
  font-size: 11px;
  color: #9ca3af;
  align-items: center;
}

.org-legend i {
  width: 7px;
  height: 7px;
  border-radius: 2px;
  display: inline-block;
  margin-right: 5px;
  background: #185fa5;
}

.org-legend span:last-child {
  margin-left: auto;
}

.org-info {
  background: #f7fafe;
  border: 1px solid #e3edf8;
  border-radius: 10px;
  padding: 12px 14px;
  margin-bottom: 14px;
}

.oi-inner {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  flex-wrap: wrap;
}

.oi-l {
  flex: 1;
  min-width: 0;
}

.oi-nm {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
  flex-wrap: wrap;
}

.oi-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 22px;
  margin-top: 8px;
}

.oi-i {
  font-size: 12px;
  color: #6b7280;
  white-space: nowrap;
}

.oi-i em {
  font-style: normal;
  color: #9ca3af;
  margin-right: 6px;
}

.oi-i b {
  font-weight: 500;
  color: #374151;
}

.oi-r {
  display: flex;
  gap: 8px;
  flex: none;
  align-items: center;
}

.org-h3-btns {
  margin-left: auto;
  display: flex;
  gap: 6px;
}

.org-sub {
  font-size: 12px;
  font-weight: 400;
  color: #9ca3af;
  margin-left: 2px;
}

.org-back {
  font-size: 12px;
  color: #185fa5;
  cursor: pointer;
  font-weight: 400;
  margin-right: 10px;
}

.um-tb th,
.um-tb td {
  padding: 9px 10px;
}

.dept-name {
  font-weight: 500;
}

.code {
  font-family: Consolas, monospace;
  font-size: 11.5px;
  color: #6b7280;
}

.muted {
  color: #6b7280;
}

.danger-text {
  color: #a32d2d;
  border-color: #f0d3cf;
}

.um-inp {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  color: #1f2937;
  background: #fff;
  outline: none;
}

.um-inp:focus {
  border-color: #185fa5;
  box-shadow: 0 0 0 3px rgba(24, 95, 165, 0.1);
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

.um-note {
  background: #f7fafe;
  border: 1px solid #ddeaf7;
  border-left: 3px solid #185fa5;
  border-radius: 8px;
  padding: 11px 14px;
  font-size: 12px;
  color: #40566b;
  line-height: 1.75;
  margin-top: 12px;
}

.um-note b {
  color: #185fa5;
}

.stop-tip {
  background: #fffbf3;
  border: 1px solid #f2e3c8;
  border-left: 3px solid #d9a441;
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 12px;
  color: #8a6414;
  line-height: 1.7;
  margin-bottom: 12px;
}

.stop-tip b {
  color: #b7791f;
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

.mini {
  font-size: 10px;
  margin-left: 4px;
}

.acc {
  font-weight: 500;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.field em {
  color: #dc2626;
  font-style: normal;
  margin-left: 2px;
}

.region-field {
  grid-column: 1 / -1;
}

.readonly-box {
  height: 34px;
  line-height: 34px;
  padding: 0 10px;
  border: 1px dashed #d8dfe8;
  border-radius: 8px;
  font-size: 12px;
  color: #6b7280;
  background: #fafbfd;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 文字保持一行：标题栏、按钮、标签、信息条与表格单元格均不折行 */
.card h3,
.org-h3-btns,
.org-sub,
.org-back,
.org-node,
.org-legend,
.oi-nm,
.oi-i,
.um-tb th,
.um-tb td,
.btn,
.tag,
.link-btn,
.readonly-box {
  white-space: nowrap;
}

.org-left h3 {
  gap: 6px;
  overflow: hidden;
}

.org-left h3 .btn {
  padding: 0 7px;
  font-size: 11px;
}

.um-tb td {
  overflow: hidden;
  text-overflow: ellipsis;
}

.link-btn {
  margin-left: 6px;
  border: none;
  background: none;
  padding: 0;
  color: #185fa5;
  font-size: 11.5px;
  cursor: pointer;
}

.link-btn:hover {
  text-decoration: underline;
}

.seal-box {
  height: 190px;
  border: 1px dashed #d8dfe8;
  border-radius: 10px;
  background: #fafbfd;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.seal-box img {
  max-width: 100%;
  max-height: 180px;
  object-fit: contain;
}

.seal-empty {
  color: #9ca3af;
  font-size: 12.5px;
}

.seal-input {
  font-size: 12.5px;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .org-wrap {
    grid-template-columns: minmax(0, 1fr);
  }
  .org-left {
    width: auto;
  }
}
</style>
