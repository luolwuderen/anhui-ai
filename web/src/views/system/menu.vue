<template>
  <div class="card">
    <h3>菜单管理</h3>
    <div class="um-note">
      菜单树同时承载模块、页面与按钮权限点；按钮权限点（类型为 B）不显示在导航中，仅用于接口与页面按钮鉴权。系统管理菜单为内置菜单，不可批量停用。
    </div>

    <div class="rpt-filters">
      <input v-model="keyword" class="search" placeholder="按菜单名称 / 权限标识检索" />
      <select v-model="typeFilter">
        <option value="">全部类型</option>
        <option v-for="item in options('menu_type')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <select v-model="statusFilter">
        <option value="">全部状态</option>
        <option v-for="item in options('menu_status')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <button class="btn ghost small" @click="resetQuery">重置</button>
      <button class="btn ghost small" @click="expandAll">展开</button>
      <button class="btn ghost small" @click="collapseAll">折叠</button>
      <button class="btn ghost small" v-perm="'system:menu:audit'" @click="openAudit">权限点扫描</button>
      <button class="btn ghost small" v-perm="'system:menu:list'" @click="openRolePreview">角色预览</button>
      <button class="btn ghost small" v-perm="'system:menu:history'" @click="openHistory">变更历史</button>
      <button class="btn ghost small" v-perm="'system:menu:export'" @click="exportMenus">导出</button>
      <button class="btn ghost small" v-perm="'system:menu:import'" @click="pickImport">导入</button>
      <button class="btn ghost small" v-perm="'system:menu:create'" @click="openCreate()">新建菜单</button>
      <input ref="fileInput" type="file" accept=".json" class="hidden-file" @change="onFileChange" />
    </div>

    <div v-if="selectedIds.length" class="batch-bar">
      <span class="batch-count">已选 {{ selectedIds.length }} 个菜单</span>
      <button class="btn ghost small" v-perm="'system:menu:batch'" @click="batchStatus(1)">批量启用</button>
      <button class="btn ghost small" v-perm="'system:menu:batch'" @click="batchStatus(0)">批量停用</button>
      <button class="btn danger small" v-perm="'system:menu:delete'" @click="batchDelete">批量删除</button>
      <button class="btn ghost small" @click="selectedIds = []">清空选择</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 4%">
            <input type="checkbox" :checked="allSelected" :indeterminate="someSelected" @change="toggleAll" />
          </th>
          <th style="width: 22%">菜单名称</th>
          <th style="width: 7%">类型</th>
          <th style="width: 18%">路由 / 组件</th>
          <th style="width: 16%">权限标识</th>
          <th style="width: 6%">排序</th>
          <th style="width: 7%">可见</th>
          <th style="width: 7%">状态</th>
          <th style="width: 19%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="row in visibleRows"
          :key="row.id"
          draggable="true"
          :class="{ 'row-dragging': draggingId === row.id }"
          @dragstart="onDragStart(row)"
          @dragover.prevent
          @drop="onDrop(row)"
        >
          <td>
            <input
              type="checkbox"
              :checked="selectedIds.includes(row.id)"
              :disabled="protectedIds.has(row.id)"
              @change="toggleSelect(row, $event)"
            />
          </td>
          <td>
            <span class="menu-name" :style="{ paddingLeft: row.level * 18 + 'px' }">
              <button v-if="hasChildren(row)" class="caret" @click="toggleCollapse(row)">
                {{ collapsedIds.includes(row.id) ? '▸' : '▾' }}
              </button>
              <span v-else class="caret-placeholder"></span>
              <el-icon v-if="row.icon" class="menu-icon"><component :is="row.icon" /></el-icon>
              <span>{{ row.name }}</span>
            </span>
          </td>
          <td>
            <span class="tag" :class="typeColor(row.type)">{{ dictName('menu_type', row.type) }}</span>
          </td>
          <td>{{ row.path || row.component || '—' }}</td>
          <td>{{ row.perm || '—' }}</td>
          <td>{{ row.sort }}</td>
          <td>
            <span class="tag" :class="dictColor('menu_visible', String(row.visible))">
              {{ dictName('menu_visible', String(row.visible)) }}
            </span>
          </td>
          <td>
            <span class="tag" :class="dictColor('menu_status', String(row.status))">
              {{ dictName('menu_status', String(row.status)) }}
            </span>
          </td>
          <td>
            <span class="op-cell">
              <button
                class="btn ghost small"
                v-perm="'system:menu:sort'"
                :disabled="isFirst(row)"
                title="上移"
                @click="move(row, -1)"
              >
                ↑
              </button>
              <button
                class="btn ghost small"
                v-perm="'system:menu:sort'"
                :disabled="isLast(row)"
                title="下移"
                @click="move(row, 1)"
              >
                ↓
              </button>
              <button class="btn ghost small" v-perm="'system:menu:create'" @click="openCreate(row)">新增子项</button>
              <button class="btn ghost small" v-perm="'system:menu:copy'" @click="copyRow(row)">复制</button>
              <button class="btn ghost small" v-perm="'system:menu:list'" @click="openDetail(row)">详情</button>
              <button class="btn ghost small" v-perm="'system:menu:update'" @click="openEdit(row)">编辑</button>
              <button class="btn danger small" v-perm="'system:menu:delete'" @click="remove(row)">删除</button>
            </span>
          </td>
        </tr>
        <tr v-if="!visibleRows.length"><td colspan="9" class="empty-cell">暂无菜单数据</td></tr>
      </tbody>
    </table>
  </div>

  <div v-if="formVisible" class="modal-mask">
    <div class="modal" style="width: 560px">
      <div class="modal-head">
        <span>{{ current ? '编辑菜单' : '新建菜单' }}</span>
        <span class="x" @click="formVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>上级菜单</label>
          <select v-model.number="form.parentId">
            <option :value="0">顶级菜单</option>
            <option v-for="item in parentOptions" :key="item.id" :value="item.id">
              {{ '　'.repeat(item.level) + item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>菜单类型</label>
          <select v-model="form.type">
            <option v-for="item in options('menu_type')" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>菜单名称</label>
          <input v-model="form.name" placeholder="请输入菜单名称" />
        </div>
        <div class="field" v-if="form.type !== 'B'">
          <label>路由地址</label>
          <input v-model="form.path" placeholder="例如 /system/role" />
        </div>
        <div class="field" v-if="form.type === 'C'">
          <label>组件路径</label>
          <input v-model="form.component" placeholder="例如 system/role" />
        </div>
        <div class="field" v-if="form.type !== 'M'">
          <label>权限标识</label>
          <input v-model="form.perm" placeholder="例如 system:role:list" />
        </div>
        <div class="field">
          <label>图标</label>
          <div class="icon-field">
            <span class="icon-preview">
              <el-icon v-if="form.icon"><component :is="form.icon" /></el-icon>
              <span v-else class="form-tip">未选择</span>
            </span>
            <input v-model="form.icon" placeholder="点击右侧选择图标" readonly />
            <button class="btn ghost small" type="button" @click="openIconPicker">选择图标</button>
          </div>
        </div>
        <div class="field">
          <label>排序</label>
          <input v-model.number="form.sort" type="number" min="0" />
        </div>
        <div class="field">
          <label>可见性</label>
          <select v-model.number="form.visible">
            <option v-for="item in options('menu_visible')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>状态</label>
          <select v-model.number="form.status">
            <option v-for="item in options('menu_status')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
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

  <div v-if="importPreviewVisible" class="modal-mask">
    <div class="modal" style="width: 560px">
      <div class="modal-head">
        <span>导入预检</span>
        <span class="x" @click="cancelImport">✕</span>
      </div>
      <div class="modal-body">
        <div class="import-summary">
          <span class="tag gray">共 {{ importPreview.total }} 个节点</span>
          <span class="tag green">将新增 {{ importPreview.toCreate }}</span>
          <span class="tag gray">将跳过 {{ importPreview.skipped }}</span>
          <span class="tag" :class="importPreview.conflict ? 'red' : 'gray'">
            冲突 {{ importPreview.conflict }}
          </span>
        </div>
        <ul v-if="importPreview.details?.length" class="import-errors preview-details">
          <li v-for="(detail, idx) in importPreview.details" :key="idx">{{ detail }}</li>
        </ul>
        <div class="form-tip">
          预检不会写入数据；权限标识已存在的节点会跳过，其子节点挂到已有节点下。确认后才会真正导入。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="cancelImport">取消</button>
        <button class="btn primary small" :disabled="saving" @click="confirmImport">
          {{ saving ? '导入中…' : '确认导入' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="detailVisible" class="modal-mask">
    <div class="modal" style="width: 640px">
      <div class="modal-head">
        <span>菜单详情 · {{ detailData.name }}</span>
        <span class="x" @click="detailVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="detailLoading" class="detail-loading">加载中…</div>
        <template v-else>
          <div class="detail-grid">
            <div><label>菜单类型</label><span>{{ dictName('menu_type', detailData.type) }}</span></div>
            <div><label>上级路径</label><span>{{ detailData.parentPath || '顶级菜单' }}</span></div>
            <div><label>路由地址</label><span>{{ detailData.path || '—' }}</span></div>
            <div><label>组件路径</label><span>{{ detailData.component || '—' }}</span></div>
            <div><label>权限标识</label><span>{{ detailData.perm || '—' }}</span></div>
            <div><label>图标</label><span>{{ detailData.icon || '—' }}</span></div>
            <div><label>排序号</label><span>{{ detailData.sort ?? '—' }}</span></div>
            <div>
              <label>可见性</label>
              <span>{{ dictName('menu_visible', String(detailData.visible)) }}</span>
            </div>
            <div>
              <label>状态</label>
              <span class="tag" :class="dictColor('menu_status', String(detailData.status))">
                {{ dictName('menu_status', String(detailData.status)) }}
              </span>
            </div>
            <div><label>影响账号</label><span>{{ detailData.userCount ?? 0 }} 个</span></div>
          </div>

          <h4 class="detail-sub">引用角色</h4>
          <div class="audit-tags">
            <span v-for="role in detailData.roles || []" :key="role.id" class="tag blue">
              {{ role.name }}
            </span>
            <span v-if="!(detailData.roles || []).length" class="form-tip">
              暂无角色授权该菜单，删除或停用不会影响现有用户。
            </span>
          </div>
          <div class="form-tip">
            停用父菜单会级联停用其子菜单；删除前需先解除子节点与角色引用。
          </div>
        </template>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="detailVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="rolePreviewVisible" class="modal-mask">
    <div class="modal" style="width: 560px">
      <div class="modal-head">
        <span>角色菜单预览</span>
        <span class="x" @click="rolePreviewVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="preview-filter">
          <select v-model="previewRoleId" @change="loadRolePreview">
            <option :value="undefined">请选择角色</option>
            <option v-for="role in roles" :key="role.id" :value="role.id">{{ role.name }}</option>
          </select>
          <span class="form-tip">仅展示启用且可见的菜单，等同于该角色登录后看到的菜单树。</span>
        </div>
        <div v-if="rolePreviewLoading" class="detail-loading">加载中…</div>
        <ul v-else class="preview-tree">
          <li v-for="node in roleTreeRows" :key="node.id" :style="{ paddingLeft: `${node.level * 18}px` }">
            <span class="tag gray">{{ dictName('menu_type', node.type) }}</span>
            {{ node.name }}
            <span v-if="node.path" class="preview-path">{{ node.path }}</span>
          </li>
          <li v-if="!roleTreeRows.length" class="form-tip">
            {{ previewRoleId ? '该角色暂无可见菜单' : '请选择角色后查看' }}
          </li>
        </ul>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="rolePreviewVisible = false">关闭</button>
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
        <div class="form-tip">权限标识已存在的菜单会自动跳过，子节点会挂到已有节点下。</div>
      </div>
      <div class="modal-foot">
        <button class="btn primary small" @click="importVisible = false">知道了</button>
      </div>
    </div>
  </div>

  <div v-if="auditVisible" class="modal-mask">
    <div class="modal" style="width: 640px">
      <div class="modal-head">
        <span>权限点扫描</span>
        <span class="x" @click="auditVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="auditLoading" class="detail-loading">扫描中…</div>
        <template v-else>
          <div class="audit-section">
            <h4>
              接口已声明、菜单未配置
              <span class="tag red">{{ auditData.missingInMenu?.length || 0 }}</span>
            </h4>
            <div class="audit-tags">
              <span v-for="perm in auditData.missingInMenu" :key="perm" class="tag red">{{ perm }}</span>
              <span v-if="!auditData.missingInMenu?.length" class="form-tip">无缺失权限点</span>
            </div>
          </div>
          <div class="audit-section">
            <h4>
              菜单已配置、接口未使用
              <span class="tag gray">{{ auditData.unusedInMenu?.length || 0 }}</span>
            </h4>
            <div class="audit-tags">
              <span v-for="perm in auditData.unusedInMenu" :key="perm" class="tag gray">{{ perm }}</span>
              <span v-if="!auditData.unusedInMenu?.length" class="form-tip">无冗余权限点</span>
            </div>
          </div>
          <div class="form-tip">
            “接口已声明、菜单未配置”会导致对应角色无法授权该操作，请补充菜单按钮项；“接口未使用”多为页面级或预留权限点，可按需清理。
          </div>
        </template>
      </div>
      <div class="modal-foot">
        <button class="btn primary small" @click="auditVisible = false">知道了</button>
      </div>
    </div>
  </div>

  <div v-if="iconVisible" class="modal-mask">
    <div class="modal" style="width: 640px">
      <div class="modal-head">
        <span>选择图标</span>
        <span class="x" @click="iconVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <input v-model="iconKeyword" class="search" style="width: 100%; margin-bottom: 10px" placeholder="按图标名称检索" />
        <div class="icon-grid">
          <button v-for="name in filteredIcons" :key="name" class="icon-item" type="button" @click="pickIcon(name)">
            <el-icon><component :is="name" /></el-icon>
            <span>{{ name }}</span>
          </button>
          <div v-if="!filteredIcons.length" class="form-tip">没有匹配的图标</div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="form.icon = ''; iconVisible = false">清除图标</button>
        <button class="btn ghost small" @click="iconVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="historyVisible" class="modal-mask">
    <div class="modal" style="width: 720px">
      <div class="modal-head">
        <span>菜单变更历史</span>
        <span class="x" @click="historyVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="member-toolbar">
          <input v-model="historyQuery.keyword" class="search" placeholder="按动作 / 操作人检索" @keyup.enter="searchHistory" />
          <button class="btn primary small" @click="searchHistory">查询</button>
        </div>
        <table class="detail-table">
          <thead>
            <tr>
              <th style="width: 24%">时间</th>
              <th style="width: 16%">操作人</th>
              <th style="width: 26%">动作</th>
              <th style="width: 12%">结果</th>
              <th style="width: 22%">详情</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="log in historyRows" :key="log.id">
              <td>{{ log.createTime || '—' }}</td>
              <td>{{ log.username }}</td>
              <td>{{ log.action }}</td>
              <td>
                <span class="tag" :class="log.result === 'SUCCESS' || log.result === '1' ? 'green' : 'red'">
                  {{ log.result || '—' }}
                </span>
              </td>
              <td>{{ log.detail || '—' }}</td>
            </tr>
            <tr v-if="!historyRows.length"><td colspan="5" class="empty-cell">暂无变更记录</td></tr>
          </tbody>
        </table>
        <div class="pager">
          <span class="pg-t">共 {{ historyTotal }} 条</span>
          <span class="pg-s">
            <button class="btn ghost small" :disabled="historyQuery.pageNum <= 1" @click="historyPrev">上一页</button>
            <span class="pg-cur">{{ historyQuery.pageNum }} / {{ historyPages }}</span>
            <button class="btn ghost small" :disabled="historyQuery.pageNum >= historyPages" @click="historyNext">
              下一页
            </button>
          </span>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="historyVisible = false">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  batchDeleteMenus,
  batchMenuStatus,
  copyMenu,
  createMenu,
  deleteMenu,
  exportMenuJson,
  fetchDicts,
  fetchMenuDetail,
  fetchMenuHistory,
  fetchMenuPermAudit,
  fetchMenuTree,
  fetchRoles,
  importMenuJson,
  previewMenuImport,
  previewRoleMenus,
  updateMenu
} from '@/api/system'

interface FlatMenu {
  id: number
  parentId: number
  name: string
  type: string
  path?: string
  component?: string
  perm?: string
  icon?: string
  sort: number
  visible: number
  status: number
  level: number
}

const dicts = ref<Record<string, any[]>>({})
const rows = ref<FlatMenu[]>([])
const keyword = ref('')
const typeFilter = ref('')
const statusFilter = ref('')
const collapsedIds = ref<number[]>([])
const selectedIds = ref<number[]>([])
const saving = ref(false)
const formVisible = ref(false)
const importVisible = ref(false)
const importResult = ref<any>({ imported: 0, skipped: 0, errors: [] })
const auditVisible = ref(false)
const auditLoading = ref(false)
const auditData = ref<any>({})
const iconVisible = ref(false)
const iconKeyword = ref('')
const historyVisible = ref(false)
const historyRows = ref<any[]>([])
const historyTotal = ref(0)
const historyQuery = reactive({ pageNum: 1, pageSize: 8, keyword: '' })
const draggingId = ref<number | null>(null)
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref<any>({})
const rolePreviewVisible = ref(false)
const rolePreviewLoading = ref(false)
const previewRoleId = ref<number>()
const roleTreeRows = ref<any[]>([])
const roles = ref<any[]>([])
const importPreviewVisible = ref(false)
const importPreview = ref<any>({ total: 0, toCreate: 0, skipped: 0, conflict: 0, details: [] })
const pendingImportFile = ref<File | null>(null)

const ICONS = [
  'HomeFilled', 'House', 'Menu', 'Setting', 'Tools', 'Operation', 'Management',
  'User', 'UserFilled', 'Avatar', 'Lock', 'Key', 'Postcard', 'Reading',
  'Files', 'Folder', 'Document', 'DocumentAdd', 'Notebook', 'Collection',
  'Edit', 'EditPen', 'Delete', 'Search', 'Refresh', 'Upload', 'Download', 'Printer',
  'DataAnalysis', 'DataBoard', 'TrendCharts', 'PieChart', 'Histogram', 'Odometer',
  'Coin', 'Money', 'Wallet', 'CreditCard', 'Tickets', 'List', 'Grid',
  'Monitor', 'Cpu', 'Connection', 'Link', 'Share', 'Promotion', 'Guide',
  'Star', 'Flag', 'Bell', 'Calendar', 'Clock', 'Check', 'Close',
  'Warning', 'InfoFilled', 'QuestionFilled', 'OfficeBuilding', 'School',
  'Briefcase', 'Suitcase', 'Compass', 'MapLocation', 'Location', 'Aim'
]
const fileInput = ref<HTMLInputElement>()
const current = ref<FlatMenu | null>(null)
const form = reactive({
  parentId: 0,
  type: 'C',
  name: '',
  path: '',
  component: '',
  perm: '',
  icon: '',
  sort: 0,
  visible: 1,
  status: 1
})

const parentMap = computed(() => {
  const map = new Map<number, number>()
  rows.value.forEach((row) => map.set(row.id, row.parentId || 0))
  return map
})

const filteredRows = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const type = typeFilter.value
  const status = statusFilter.value
  if (!kw && !type && status === '') {
    return rows.value
  }
  const matched = rows.value.filter((row) => {
    const kwOk =
      !kw ||
      String(row.name).toLowerCase().includes(kw) ||
      String(row.perm || '').toLowerCase().includes(kw)
    const typeOk = !type || row.type === type
    const statusOk = status === '' || row.status === Number(status)
    return kwOk && typeOk && statusOk
  })
  const visible = new Set<number>()
  matched.forEach((row) => {
    visible.add(row.id)
    ancestorsOf(row.id).forEach((id) => visible.add(id))
  })
  return rows.value.filter((row) => visible.has(row.id))
})

const visibleRows = computed(() =>
  filteredRows.value.filter((row) => {
    let parentId = row.parentId
    while (parentId) {
      if (collapsedIds.value.includes(parentId)) {
        return false
      }
      parentId = parentMap.value.get(parentId) || 0
    }
    return true
  })
)

const protectedIds = computed(() => {
  const result = new Set<number>()
  rows.value.forEach((row) => {
    if (isProtected(row.id)) {
      result.add(row.id)
    }
  })
  return result
})

const selectableRows = computed(() => visibleRows.value.filter((row) => !protectedIds.value.has(row.id)))
const allSelected = computed(
  () => selectableRows.value.length > 0 && selectableRows.value.every((row) => selectedIds.value.includes(row.id))
)
const someSelected = computed(() => selectedIds.value.length > 0 && !allSelected.value)
const filteredIcons = computed(() => {
  const kw = iconKeyword.value.trim().toLowerCase()
  return kw ? ICONS.filter((name) => name.toLowerCase().includes(kw)) : ICONS
})
const historyPages = computed(() => Math.max(1, Math.ceil(historyTotal.value / historyQuery.pageSize)))

const descendants = computed(() => {
  const result = new Set<number>()
  if (!current.value) {
    return result
  }
  const walk = (parentId: number) => {
    rows.value
      .filter((node) => node.parentId === parentId)
      .forEach((node) => {
        result.add(node.id)
        walk(node.id)
      })
  }
  walk(current.value.id)
  return result
})

const parentOptions = computed(() =>
  rows.value.filter(
    (node) => node.type !== 'B' && node.id !== current.value?.id && !descendants.value.has(node.id)
  )
)

function options(type: string) {
  return dicts.value[type] || []
}

function dictName(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.name || code || '—'
}

function dictColor(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.remark || 'gray'
}

function typeColor(type: string) {
  return type === 'M' ? 'blue' : type === 'C' ? 'green' : 'gray'
}

function ancestorsOf(id: number): number[] {
  const result: number[] = []
  let parentId = parentMap.value.get(id) || 0
  while (parentId) {
    result.push(parentId)
    parentId = parentMap.value.get(parentId) || 0
  }
  return result
}

function isProtected(id: number): boolean {
  let cursor: number | undefined = id
  while (cursor) {
    if (cursor === 50) {
      return true
    }
    cursor = parentMap.value.get(cursor)
  }
  return false
}

function hasChildren(row: FlatMenu) {
  return rows.value.some((node) => node.parentId === row.id)
}

function siblingsOf(row: FlatMenu) {
  return rows.value
    .filter((node) => node.parentId === row.parentId)
    .sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0) || a.id - b.id)
}

function isFirst(row: FlatMenu) {
  return siblingsOf(row)[0]?.id === row.id
}

function isLast(row: FlatMenu) {
  const siblings = siblingsOf(row)
  return siblings[siblings.length - 1]?.id === row.id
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

async function load() {
  rows.value = flatten((await fetchMenuTree()) || [])
  selectedIds.value = []
}

function resetQuery() {
  keyword.value = ''
  typeFilter.value = ''
  statusFilter.value = ''
}

function expandAll() {
  collapsedIds.value = []
}

function collapseAll() {
  collapsedIds.value = rows.value.filter((row) => hasChildren(row)).map((row) => row.id)
}

function toggleCollapse(row: FlatMenu) {
  if (collapsedIds.value.includes(row.id)) {
    collapsedIds.value = collapsedIds.value.filter((id) => id !== row.id)
  } else {
    collapsedIds.value = [...collapsedIds.value, row.id]
  }
}

function toggleAll(event: Event) {
  selectedIds.value = (event.target as HTMLInputElement).checked
    ? selectableRows.value.map((row) => row.id)
    : []
}

function toggleSelect(row: FlatMenu, event: Event) {
  if ((event.target as HTMLInputElement).checked) {
    selectedIds.value = Array.from(new Set([...selectedIds.value, row.id]))
  } else {
    selectedIds.value = selectedIds.value.filter((id) => id !== row.id)
  }
}

async function batchStatus(status: number) {
  const label = status === 1 ? '启用' : '停用'
  await ElMessageBox.confirm(`确认批量${label}选中的 ${selectedIds.value.length} 个菜单？`, '提示')
  try {
    await batchMenuStatus(selectedIds.value, status)
    ElMessage.success(`已批量${label}`)
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || `批量${label}失败`)
  }
}

async function batchDelete() {
  await ElMessageBox.confirm(
    `确认删除选中的 ${selectedIds.value.length} 个菜单？存在子节点或属于系统内置的菜单会被拒绝。`,
    '提示'
  )
  try {
    await batchDeleteMenus(selectedIds.value)
    ElMessage.success('菜单已批量删除')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '批量删除失败')
  }
}

async function move(row: FlatMenu, direction: number) {
  const siblings = siblingsOf(row)
  const index = siblings.findIndex((item) => item.id === row.id)
  const target = index + direction
  if (target < 0 || target >= siblings.length) {
    return
  }
  const reordered = [...siblings]
  ;[reordered[index], reordered[target]] = [reordered[target], reordered[index]]
  try {
    await Promise.all(
      reordered.map((item, idx) => {
        if ((item.sort ?? 0) === idx + 1) {
          return Promise.resolve()
        }
        return updateMenu(item.id, {
          parentId: item.parentId,
          type: item.type,
          name: item.name,
          path: item.path,
          component: item.component,
          perm: item.perm,
          icon: item.icon,
          sort: idx + 1,
          visible: item.visible,
          status: item.status
        })
      })
    )
    ElMessage.success('排序已更新')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '排序调整失败')
  }
}

function onDragStart(row: FlatMenu) {
  draggingId.value = row.id
}

async function onDrop(target: FlatMenu) {
  const draggedId = draggingId.value
  draggingId.value = null
  if (!draggedId || draggedId === target.id) {
    return
  }
  const dragged = rows.value.find((row) => row.id === draggedId)
  if (!dragged) {
    return
  }
  if (target.type === 'B') {
    ElMessage.warning('按钮节点不能作为上级菜单')
    return
  }
  if (ancestorsOf(target.id).includes(draggedId)) {
    ElMessage.warning('不能移动到自身下级节点中')
    return
  }
  const siblings = rows.value
    .filter((row) => row.parentId === target.parentId && row.id !== draggedId)
    .sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0) || a.id - b.id)
  const targetIndex = siblings.findIndex((row) => row.id === target.id)
  siblings.splice(targetIndex, 0, { ...dragged, parentId: target.parentId })
  try {
    await Promise.all(
      siblings.map((item, index) => {
        const moveParent = item.id === draggedId && dragged.parentId !== target.parentId
        if (!moveParent && (item.sort ?? 0) === index + 1) {
          return Promise.resolve()
        }
        return updateMenu(item.id, {
          parentId: target.parentId,
          type: item.type,
          name: item.name,
          path: item.path,
          component: item.component,
          perm: item.perm,
          icon: item.icon,
          sort: index + 1,
          visible: item.visible,
          status: item.status
        })
      })
    )
    ElMessage.success('菜单顺序已更新')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '调整失败')
    await load()
  }
}

function openIconPicker() {
  iconKeyword.value = ''
  iconVisible.value = true
}

function pickIcon(name: string) {
  form.icon = name
  iconVisible.value = false
}

async function loadHistory() {
  const data = await fetchMenuHistory({ ...historyQuery })
  historyRows.value = data.records || []
  historyTotal.value = data.total || 0
}

function openHistory() {
  historyQuery.pageNum = 1
  historyQuery.keyword = ''
  historyVisible.value = true
  loadHistory()
}

function searchHistory() {
  historyQuery.pageNum = 1
  loadHistory()
}

function historyPrev() {
  if (historyQuery.pageNum > 1) {
    historyQuery.pageNum -= 1
    loadHistory()
  }
}

function historyNext() {
  if (historyQuery.pageNum < historyPages.value) {
    historyQuery.pageNum += 1
    loadHistory()
  }
}

function resetForm() {  Object.assign(form, {
    parentId: 0,
    type: 'C',
    name: '',
    path: '',
    component: '',
    perm: '',
    icon: '',
    sort: 0,
    visible: 1,
    status: 1
  })
}

function openCreate(parent?: FlatMenu) {
  current.value = null
  resetForm()
  if (parent) {
    form.parentId = parent.id
    form.type = parent.type === 'M' ? 'C' : 'B'
    form.sort = rows.value.filter((node) => node.parentId === parent.id).length + 1
  }
  formVisible.value = true
}

function openEdit(row: FlatMenu) {
  current.value = row
  Object.assign(form, {
    parentId: row.parentId || 0,
    type: row.type,
    name: row.name,
    path: row.path || '',
    component: row.component || '',
    perm: row.perm || '',
    icon: row.icon || '',
    sort: row.sort ?? 0,
    visible: row.visible ?? 1,
    status: row.status ?? 1
  })
  formVisible.value = true
}

async function submitForm() {
  if (!form.name.trim()) {
    ElMessage.warning('请填写菜单名称')
    return
  }
  saving.value = true
  try {
    if (current.value) {
      await updateMenu(current.value.id, { ...form })
    } else {
      await createMenu({ ...form })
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

async function remove(row: FlatMenu) {
  await ElMessageBox.confirm(`确认删除菜单 ${row.name}？删除后将同步清理角色授权。`, '提示')
  try {
    await deleteMenu(row.id)
    ElMessage.success('菜单已删除')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

async function copyRow(row: FlatMenu) {
  await ElMessageBox.confirm(`确认复制菜单 ${row.name} 及其子节点？副本默认停用、隐藏。`, '提示')
  try {
    await copyMenu(row.id)
    ElMessage.success('菜单已复制，请按需调整后启用')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '复制失败')
  }
}

async function openAudit() {
  auditVisible.value = true
  auditLoading.value = true
  auditData.value = {}
  try {
    auditData.value = await fetchMenuPermAudit()
  } catch (e: any) {
    ElMessage.error(e?.message || '扫描失败')
    auditVisible.value = false
  } finally {
    auditLoading.value = false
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

async function exportMenus() {
  try {
    downloadBlob(await exportMenuJson(), '菜单配置.json')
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
    importPreview.value = await previewMenuImport(file)
    pendingImportFile.value = file
    importPreviewVisible.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '预检失败')
  } finally {
    input.value = ''
  }
}

function cancelImport() {
  importPreviewVisible.value = false
  pendingImportFile.value = null
}

async function confirmImport() {
  if (!pendingImportFile.value) {
    return
  }
  saving.value = true
  try {
    const result = await importMenuJson(pendingImportFile.value)
    importResult.value = result
    importPreviewVisible.value = false
    pendingImportFile.value = null
    importVisible.value = true
    ElMessage.success(`导入完成：新增 ${result.imported} 个，跳过 ${result.skipped} 个`)
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '导入失败')
  } finally {
    saving.value = false
  }
}

async function openDetail(row: FlatMenu) {
  detailVisible.value = true
  detailLoading.value = true
  detailData.value = {}
  try {
    detailData.value = await fetchMenuDetail(row.id)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载菜单详情失败')
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function openRolePreview() {
  rolePreviewVisible.value = true
  previewRoleId.value = undefined
  roleTreeRows.value = []
}

async function loadRolePreview() {
  if (!previewRoleId.value) {
    roleTreeRows.value = []
    return
  }
  rolePreviewLoading.value = true
  try {
    roleTreeRows.value = flatten((await previewRoleMenus(previewRoleId.value)) || [])
  } catch (e: any) {
    ElMessage.error(e?.message || '加载角色菜单失败')
    roleTreeRows.value = []
  } finally {
    rolePreviewLoading.value = false
  }
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts(['menu_type', 'menu_visible', 'menu_status'])
  } catch {
    dicts.value = {}
  }
  try {
    roles.value = (await fetchRoles()) || []
  } catch {
    roles.value = []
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

.menu-name {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.caret {
  width: 16px;
  height: 16px;
  padding: 0;
  border: none;
  background: transparent;
  color: #6b7280;
  cursor: pointer;
  font-size: 12px;
}

.caret-placeholder {
  display: inline-block;
  width: 16px;
}

.menu-icon {
  font-size: 13px;
  color: #6b7280;
}

.op-cell {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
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

.form-tip {
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.7;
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

.detail-loading {
  padding: 30px 0;
  text-align: center;
  color: #9ca3af;
  font-size: 12.5px;
}

.audit-section {
  margin-bottom: 14px;
}

.audit-section h4 {
  margin: 0 0 8px;
  font-size: 13px;
  color: #374151;
}

.audit-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  max-height: 160px;
  overflow-y: auto;
  padding: 8px 10px;
  background: #f9fafc;
  border-radius: 8px;
}

.icon-field {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
}

.icon-preview {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: 1px solid #e2e6ee;
  border-radius: 6px;
  color: #4b5563;
  background: #f9fafc;
  flex-shrink: 0;
}

.icon-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 8px;
  max-height: 300px;
  overflow-y: auto;
}

.icon-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 4px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  font-size: 11px;
  color: #6b7280;
}

.icon-item:hover {
  border-color: #c7d2fe;
  color: #2563eb;
  background: #f5f8ff;
}

.row-dragging {
  opacity: 0.45;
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

.detail-sub {
  margin: 14px 0 8px;
  font-size: 13px;
  color: #374151;
}

.preview-filter {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 12px;
}

.preview-filter select {
  height: 32px;
  border: 1px solid #e2e6ee;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12.5px;
  background: #fff;
}

.preview-tree {
  list-style: none;
  margin: 0;
  padding: 8px 12px;
  background: #f9fafc;
  border-radius: 8px;
  font-size: 12.5px;
  color: #374151;
  max-height: 320px;
  overflow-y: auto;
}

.preview-tree li {
  padding: 4px 0;
}

.preview-path {
  margin-left: 6px;
  color: #94a3b8;
  font-size: 12px;
}

.preview-details {
  background: #f7f9fc;
  color: #4b5563;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .icon-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
