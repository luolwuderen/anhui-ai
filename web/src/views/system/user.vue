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
              <span class="oi-i"><em>印章</em>
                <a v-if="currentDept?.sealUrl" class="seal-text-link" @click="openSeal(currentDept)">已上传</a>
                <b v-else class="muted">未上传</b>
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
                <span class="seal-thbox">
                  <a
                    v-if="dept.sealUrl"
                    class="seal-thumb"
                    title="查看 / 更换单位印章"
                    @click="openSeal(dept)"
                  >
                    <img v-if="sealThumbUrls[dept.id]" :src="sealThumbUrls[dept.id]" alt="单位印章缩略图" />
                    <span v-else class="seal-thumb-placeholder">印</span>
                  </a>
                  <a
                    class="seal-text-link"
                    :class="{ muted: !dept.sealUrl }"
                    :title="dept.sealUrl ? '查看 / 更换单位印章' : '上传单位印章'"
                    @click="openSeal(dept)"
                  >{{ dept.sealUrl ? '查看' : '上传' }}</a>
                </span>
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
        <span>
          {{ deptForm.id ? `编辑${deptForm.deptType === 'ORG' ? '机关' : '部门'} · ${deptForm.name}` : `新增${deptForm.deptType === 'ORG' ? '机关' : '部门'}` }}
        </span>
        <span class="x" @click="closeDeptForm">✕</span>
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

        <div class="dept-seal-section">
          <label class="um-lb">单位印章</label>
          <div class="seal-wrap">
            <div class="seal-pv" :class="{ has: !!deptSealPreviewUrl }">
              <img v-if="deptSealPreviewUrl" :src="deptSealPreviewUrl" alt="单位印章预览" />
              <div v-else class="seal-empty">未上传<br />单位印章</div>
            </div>
            <div class="seal-side">
              <div class="seal-st">
                <template v-if="deptSealFile">
                  <b>待保存</b>新印章
                </template>
                <template v-else-if="deptSealRemoved">
                  <b class="danger-text">待移除</b>原印章
                </template>
                <template v-else-if="deptForm.sealUrl">
                  <b>已上传</b>单位印章
                </template>
                <template v-else>尚未上传单位印章</template>
              </div>
              <div class="seal-actions">
                <button
                  type="button"
                  class="btn ghost small"
                  v-perm="'system:dept:update'"
                  :disabled="deptSealBusy"
                  @click="triggerDeptSealPicker"
                >
                  {{ deptForm.sealUrl || deptSealFile ? '更换印章' : '上传印章' }}
                </button>
                <button
                  v-if="(deptForm.sealUrl || deptSealFile) && !deptSealRemoved"
                  type="button"
                  class="btn ghost small danger-text"
                  v-perm="'system:dept:update'"
                  :disabled="deptSealBusy"
                  @click="stageRemoveDeptSeal"
                >
                  移除
                </button>
                <button
                  v-if="deptSealRemoved"
                  type="button"
                  class="btn ghost small"
                  @click="undoRemoveDeptSeal"
                >
                  撤销移除
                </button>
              </div>
              <div class="seal-tip">JPG / PNG，正方形白底，≤2MB。选择或移除后随部门信息一并保存。</div>
              <input
                ref="deptSealInput"
                type="file"
                accept="image/png,image/jpeg"
                class="seal-file-input"
                @change="onDeptSealChange"
              />
            </div>
          </div>
        </div>

        <div class="um-note" style="margin: 14px 0 0">
          部门编码用于<b>项目归属匹配</b>，创建后不可修改；新增部门默认数据范围「本部门」。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="closeDeptForm">取消</button>
        <button class="btn primary small" :disabled="saving || deptSealBusy" @click="submitDept">
          {{ saving || deptSealBusy ? '保存中…' : '保存' }}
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
            <select v-model="userForm.dataScope" disabled>
              <option value="">{{ userForm.id ? '未分配角色' : '授权后按角色数据范围生效' }}</option>
              <option v-for="item in options('data_scope')" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>状态</label>
            <div class="readonly-box">{{ userForm.id ? statusText(userForm.status) : '待授权（建户后待授予角色）' }}</div>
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
    <div class="modal seal-view-modal">
      <div class="modal-head">
        <span>单位印章 · {{ sealTarget?.name }}</span>
        <span class="x" @click="closeSeal">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="sealTarget?.sealUrl" class="seal-view-main">
          <div class="seal-pv big has">
            <img v-if="sealPreviewUrl" :src="sealPreviewUrl" alt="部门印章" />
            <span v-else class="seal-thumb-placeholder big">印</span>
          </div>
          <div class="seal-meta">
            <div class="seal-dept-name">{{ sealTarget.name }}</div>
            <div>部门编码：<span class="code">{{ sealTarget.code || '—' }}</span></div>
            <div>
              印章状态：
              <span class="tag green">已上传</span>
            </div>
          </div>
        </div>
        <div v-else class="seal-view-empty">
          「{{ sealTarget?.name }}」尚未上传单位印章。
        </div>

        <div class="seal-log-section">
          <div class="seal-log-title">印章变更记录</div>
          <template v-if="sealLogs.length">
            <div v-for="log in sealLogs" :key="log.id" class="seal-log-row">
              {{ formatSealTime(log.createTime) }} · {{ log.operatorName || '系统' }} · {{ sealActionText(log.action) }}
            </div>
          </template>
          <div v-else class="seal-log-empty">暂无变更记录</div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="closeSeal">关闭</button>
        <button class="btn primary small" v-perm="'system:dept:update'" @click="maintainSeal">
          维护印章
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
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
  fetchDeptSealLogs,
  fetchDicts,
  fetchUsers,
  resetPassword,
  unlockUser,
  updateDept,
  updateUser,
  uploadDeptSeal
} from '@/api/system'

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
  deptType: 'DEPT',
  sealUrl: '' as string
})

const userVisible = ref(false)
const userForm = reactive({
  id: undefined as number | undefined,
  username: '',
  realName: '',
  deptId: undefined as any,
  phone: '',
  status: 9,
  protectedFlag: 0,
  dataScope: ''
})
const saving = ref(false)

const sealVisible = ref(false)
const sealTarget = ref<any>(null)
const sealPreviewUrl = ref('')
const sealLogs = ref<Array<Record<string, any>>>([])
const sealThumbUrls = reactive<Record<number, string>>({})

const deptSealInput = ref<HTMLInputElement>()
const deptSealPreviewUrl = ref('')
const deptSealFile = ref<File | null>(null)
const deptSealRemoved = ref(false)
const deptSealBusy = computed(() => saving.value)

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
  await loadSealThumbnails()
}

function revokeSealThumbnails() {
  Object.values(sealThumbUrls).forEach((url) => URL.revokeObjectURL(url))
  Object.keys(sealThumbUrls).forEach((key) => delete sealThumbUrls[Number(key)])
}

async function loadSealThumbnails() {
  revokeSealThumbnails()
  await Promise.all(depts.value
    .filter((dept) => dept.sealUrl)
    .map(async (dept) => {
      try {
        const blob = await fetchDeptSeal(dept.id)
        sealThumbUrls[dept.id] = URL.createObjectURL(blob)
      } catch {
        // 缩略图失败时展示占位，查看弹窗仍会再次尝试拉取原图。
      }
    }))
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
  deptForm.sealUrl = ''
  resetDeptSealState()
  deptVisible.value = true
}

function openDeptCreate() {
  deptForm.id = undefined
  deptForm.deptType = 'DEPT'
  deptForm.name = ''
  deptForm.code = ''
  deptForm.leader = ''
  deptForm.parentId = activeOrgId.value || 0
  deptForm.sealUrl = ''
  resetDeptSealState()
  deptVisible.value = true
}

async function openDeptForm(dept: any) {
  if (!dept) {
    return
  }
  deptForm.id = dept.id
  deptForm.deptType = dept.deptType
  deptForm.name = dept.name
  deptForm.code = dept.code
  deptForm.leader = dept.leader || ''
  deptForm.parentId = dept.parentId
  deptForm.sealUrl = dept.sealUrl || ''
  resetDeptSealState()
  deptVisible.value = true
  if (deptForm.sealUrl) {
    try {
      const blob = await fetchDeptSeal(dept.id)
      deptSealPreviewUrl.value = URL.createObjectURL(blob)
    } catch {
      // 鉴权失败或文件缺失时保持空态，错误提示由请求拦截器统一给出。
    }
  }
}

function closeDeptForm() {
  deptVisible.value = false
  resetDeptSealState()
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
    let deptId = deptForm.id
    if (deptId) {
      await updateDept(deptId, payload)
    } else {
      deptId = (await createDept(payload)) as unknown as number
      deptForm.id = deptId
    }

    if (deptSealFile.value) {
      await uploadDeptSeal(deptId, deptSealFile.value)
      deptForm.sealUrl = 'pending-upload'
    } else if (deptSealRemoved.value && deptForm.sealUrl) {
      await deleteDeptSeal(deptId)
      deptForm.sealUrl = ''
    }

    ElMessage.success('保存成功')
    closeDeptForm()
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
  userForm.dataScope = row?.dataScope || ''
  userVisible.value = true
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

function revokeDeptSealPreview() {
  if (deptSealPreviewUrl.value) {
    URL.revokeObjectURL(deptSealPreviewUrl.value)
    deptSealPreviewUrl.value = ''
  }
}

function resetDeptSealState() {
  deptSealFile.value = null
  deptSealRemoved.value = false
  if (deptSealInput.value) {
    deptSealInput.value.value = ''
  }
  revokeDeptSealPreview()
}

function triggerDeptSealPicker() {
  deptSealInput.value?.click()
}

function onDeptSealChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) {
    return
  }
  const validType = file.type === 'image/png' || file.type === 'image/jpeg'
    || /\.(png|jpe?g)$/i.test(file.name)
  if (!validType) {
    ElMessage.warning('印章图片仅支持 JPG / PNG 格式')
    input.value = ''
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('印章图片不能超过 2MB')
    input.value = ''
    return
  }
  revokeDeptSealPreview()
  deptSealFile.value = file
  deptSealRemoved.value = false
  deptSealPreviewUrl.value = URL.createObjectURL(file)
}

async function loadDeptFormSealPreview(deptId: number) {
  revokeDeptSealPreview()
  try {
    const blob = await fetchDeptSeal(deptId)
    deptSealPreviewUrl.value = URL.createObjectURL(blob)
  } catch {
    // 预览失败时保留状态文案，不阻断部门信息编辑。
  }
}

async function stageRemoveDeptSeal() {
  if (deptSealFile.value) {
    deptSealFile.value = null
    if (deptSealInput.value) {
      deptSealInput.value.value = ''
    }
    revokeDeptSealPreview()
    if (deptForm.id && deptForm.sealUrl) {
      await loadDeptFormSealPreview(deptForm.id)
    }
    return
  }
  if (deptForm.sealUrl) {
    deptSealRemoved.value = true
    revokeDeptSealPreview()
  }
}

async function undoRemoveDeptSeal() {
  deptSealRemoved.value = false
  if (deptForm.id && deptForm.sealUrl) {
    await loadDeptFormSealPreview(deptForm.id)
  }
}

async function openSeal(dept: any) {
  if (!dept?.id) {
    return
  }
  const fresh = depts.value.find((item) => item.id === dept.id) || dept
  sealTarget.value = fresh
  sealLogs.value = []
  revokeSealPreview()
  sealVisible.value = true
  const [sealResult, logsResult] = await Promise.allSettled([
    fresh.sealUrl ? fetchDeptSeal(fresh.id) : Promise.reject(new Error('no-seal')),
    fetchDeptSealLogs(fresh.id)
  ])
  if (sealResult.status === 'fulfilled') {
    sealPreviewUrl.value = URL.createObjectURL(sealResult.value)
  }
  if (logsResult.status === 'fulfilled') {
    sealLogs.value = logsResult.value || []
  }
}

function closeSeal() {
  sealVisible.value = false
  sealLogs.value = []
  revokeSealPreview()
}

function maintainSeal() {
  const target = sealTarget.value
  closeSeal()
  if (target) {
    void openDeptForm(target)
  }
}

function sealActionText(action: string) {
  const hit = options('dept_seal_action').find((item) => item.code === action)
  return hit?.name || { UPLOAD: '上传', REPLACE: '更换', REMOVE: '移除' }[action] || action
}

function formatSealTime(value?: string) {
  if (!value) {
    return '—'
  }
  const text = value.replace('T', ' ')
  return text.length >= 16 ? text.slice(5, 16) : text
}

onUnmounted(() => {
  revokeSealPreview()
  revokeDeptSealPreview()
  revokeSealThumbnails()
})

onMounted(async () => {
  dicts.value = (await fetchDicts(['user_status', 'data_scope', 'dept_seal_action'])) || {}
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

.dept-seal-section {
  margin-top: 16px;
}

.um-lb {
  display: block;
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 500;
  color: #374151;
}

.seal-wrap {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.seal-pv {
  width: 104px;
  height: 104px;
  border-radius: 10px;
  border: 1px dashed #c9d8e8;
  background: #fafcfe;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
  overflow: hidden;
}

.seal-pv.has {
  border-style: solid;
  border-color: #e3edf8;
  background: #fff;
}

.seal-pv.big {
  width: 156px;
  height: 156px;
}

.seal-pv img {
  width: 94px;
  height: 94px;
  object-fit: contain;
}

.seal-pv.big img {
  width: 146px;
  height: 146px;
}

.seal-empty {
  padding: 0 8px;
  color: #9ca3af;
  font-size: 11.5px;
  line-height: 1.7;
  text-align: center;
}

.seal-side {
  flex: 1;
  min-width: 0;
  padding-top: 2px;
}

.seal-st {
  margin-bottom: 8px;
  color: #4b5563;
  font-size: 12.5px;
}

.seal-st b {
  color: #1b7fb8;
  font-weight: 500;
}

.seal-actions {
  display: flex;
  gap: 8px;
}

.seal-tip {
  margin-top: 8px;
  color: #9ca3af;
  font-size: 11px;
  line-height: 1.65;
}

.seal-file-input {
  display: none;
}

.seal-thbox {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.seal-thumb {
  display: block;
  width: 24px;
  height: 24px;
  line-height: 0;
  cursor: pointer;
}

.seal-thumb img {
  width: 24px;
  height: 24px;
  object-fit: contain;
}

.seal-thumb-placeholder {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1px solid #f0d3cf;
  border-radius: 50%;
  color: #c8342b;
  font-size: 11px;
}

.seal-thumb-placeholder.big {
  width: 84px;
  height: 84px;
  font-size: 28px;
  border-width: 2px;
}

.seal-text-link {
  color: #1b7fb8;
  font-size: 11.5px;
  cursor: pointer;
  white-space: nowrap;
}

.seal-text-link:hover {
  text-decoration: underline;
}

.seal-text-link.muted {
  color: #6b7280;
}

.seal-view-modal {
  width: 660px;
}

.seal-view-main {
  display: flex;
  gap: 20px;
  align-items: center;
}

.seal-meta {
  color: #4b5563;
  font-size: 12.5px;
  line-height: 2.1;
}

.seal-dept-name {
  margin-bottom: 2px;
  color: #1f2937;
  font-size: 13.5px;
  font-weight: 600;
}

.seal-meta .code {
  font-family: Consolas, monospace;
}

.seal-view-empty {
  color: #6b7280;
  font-size: 12.5px;
  line-height: 2;
}

.seal-log-section {
  margin-top: 14px;
  padding-top: 10px;
  border-top: 1px dashed #edf1f6;
}

.seal-log-title {
  margin-bottom: 6px;
  color: #9ca3af;
  font-size: 11.5px;
}

.seal-log-row,
.seal-log-empty {
  color: #6b7280;
  font-size: 11.5px;
  line-height: 1.9;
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
