<template>
  <div class="perm-wrap">
    <div class="card perm-side">
      <h3>角色</h3>
      <div class="perm-roles">
        <div
          v-for="role in roles"
          :key="role.id"
          class="perm-role"
          :class="{ on: role.id === activeRoleId }"
          @click="selectRole(role)"
        >
          <span class="lbl">{{ role.name }}</span>
          <span v-if="role.protectedFlag === 1" class="tag gray mini">内置</span>
          <span v-if="role.status !== 1" class="tag gray mini">停用</span>
        </div>
        <div v-if="!roles.length" class="form-tip">暂无角色，请先在「角色管理」创建。</div>
      </div>
    </div>

    <div class="card perm-main">
      <h3>
        <span>{{ activeRole?.name || '请选择角色' }}</span>
      </h3>

      <div class="perm-sec">
        <h5>
          菜单授权
          <span class="r">{{ menuSummary }}</span>
          <span class="perm-acts">
            <a @click="checkAll(true)">全选</a>
            <a @click="checkAll(false)">清空</a>
            <a @click="openAll(true)">展开</a>
            <a @click="openAll(false)">收起</a>
          </span>
        </h5>
        <div class="perm-tree">
          <div v-for="group in groups" :key="group.id" class="pt-grp">
            <div class="pt-grp-h" @click="toggleGroup(group.id)">
              <span class="cr">{{ closedGroups[group.id] ? '▸' : '▾' }}</span>
              <span>{{ group.name }}</span>
              <span class="cnt">{{ group.menus.length }} 个菜单</span>
            </div>
            <div v-if="!closedGroups[group.id]" class="pt-items">
              <div v-for="menu in group.menus" :key="menu.id">
                <label class="pt-item" :class="{ dis: readonly }">
                  <input
                    type="checkbox"
                    :checked="menuChecked.includes(menu.id)"
                    :indeterminate="isIndeterminate(menu)"
                    :disabled="readonly"
                    @change="toggleMenu(menu, $event)"
                  />
                  {{ menu.name }}
                </label>
                <div v-if="menu.children?.length" class="pt-items pt-3">
                  <label
                    v-for="btn in menu.children"
                    :key="btn.id"
                    class="pt-item pt-3"
                    :class="{ dis: readonly }"
                  >
                    <input
                      type="checkbox"
                      :checked="menuChecked.includes(btn.id)"
                      :disabled="readonly"
                      @change="toggleMenu(btn, $event)"
                    />
                    {{ btn.name }}
                  </label>
                </div>
              </div>
            </div>
          </div>
          <div v-if="!groups.length" class="form-tip">暂无菜单数据</div>
        </div>
      </div>

      <div class="perm-sec">
        <h5>
          数据授权
          <span class="r">数据范围 + 敏感字段</span>
        </h5>
        <div class="dp-scopes">
          <div
            v-for="item in options('data_scope')"
            :key="item.code"
            class="dp-scope"
            :class="{ on: item.code === dataScope, dis: readonly }"
            @click="pickScope(item.code)"
          >
            <b>{{ item.name }}</b>
            <span>{{ item.code }}</span>
          </div>
        </div>
        <div class="mask-row">
          <span class="mask-label">敏感字段：</span>
          <label><input v-model="maskProjectAmount" type="checkbox" :disabled="readonly" /> 项目金额脱敏</label>
          <label><input v-model="maskPhone" type="checkbox" :disabled="readonly" /> 联系人手机号脱敏</label>
        </div>
        <div class="form-tip">敏感字段标记随角色保存，供数据脱敏策略读取；数据范围对该角色下全部账号生效。</div>
      </div>

      <div class="perm-foot">
        <button class="btn primary small" :disabled="readonly || saving || !activeRoleId" @click="save">
          {{ saving ? '保存中…' : '保存权限' }}
        </button>
        <button class="btn ghost small" :disabled="!activeRoleId" @click="reload">重置</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchDicts, fetchMenuTree, fetchRoleAuthorization, fetchRoles, saveRoleAuthorization } from '@/api/system'

interface FlatMenu {
  id: number
  parentId: number
  name: string
  type: string
  perm?: string
  children?: any[]
}

const dicts = ref<Record<string, any[]>>({})
const roles = ref<any[]>([])
const activeRoleId = ref<number>()
const activeRole = computed(() => roles.value.find((role) => role.id === activeRoleId.value))
const readonly = computed(() => activeRole.value?.protectedFlag === 1)

const flatMenus = ref<FlatMenu[]>([])
const menuChecked = ref<number[]>([])
const dataScope = ref('')
const maskProjectAmount = ref(false)
const maskPhone = ref(false)
const closedGroups = reactive<Record<number, boolean>>({})
const saving = ref(false)

const groups = computed(() => {
  const result: { id: number; name: string; menus: any[] }[] = []
  flatMenus.value
    .filter((node) => node.type === 'M' && !node.parentId)
    .forEach((module) => {
      const menus = (module.children || []).filter((item: any) => item.type === 'C')
      if (menus.length) {
        result.push({ id: module.id, name: module.name, menus })
      }
    })
  return result
})

const menuSummary = computed(() => {
  const menus = menuChecked.value.filter((id) => isMenu(id)).length
  const actions = menuChecked.value.filter((id) => isButton(id)).length
  return `已选 ${menus} 个菜单 · ${actions} 个操作`
})

function isMenu(id: number) {
  return flatMenus.value.find((node) => node.id === id)?.type === 'C'
}

function isButton(id: number) {
  return flatMenus.value.find((node) => node.id === id)?.type === 'B'
}

function flatten(nodes: any[], parentId = 0, level = 0): FlatMenu[] {
  const result: FlatMenu[] = []
  nodes.forEach((node) => {
    result.push({ ...node, parentId: node.parentId ?? parentId, level } as FlatMenu)
    if (node.children?.length) {
      result.push(...flatten(node.children, node.id, level + 1))
    }
  })
  return result
}

function options(type: string) {
  return dicts.value[type] || []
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

function toggleMenu(node: FlatMenu, event?: Event) {
  if (readonly.value) {
    return
  }
  const checked = event ? (event.target as HTMLInputElement).checked : !menuChecked.value.includes(node.id)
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

function checkAll(checked: boolean) {
  if (readonly.value) {
    return
  }
  menuChecked.value = checked
    ? flatMenus.value.map((node) => node.id)
    : []
}

function openAll(open: boolean) {
  groups.value.forEach((group) => {
    closedGroups[group.id] = !open
  })
}

function toggleGroup(id: number) {
  closedGroups[id] = !closedGroups[id]
}

function pickScope(code: string) {
  if (readonly.value) {
    return
  }
  dataScope.value = code
}

async function loadRoles() {
  roles.value = (await fetchRoles({ all: true })) || []
}

async function selectRole(role: any) {
  activeRoleId.value = role.id
  await reload()
}

async function reload() {
  if (!activeRoleId.value) {
    return
  }
  const data = await fetchRoleAuthorization(activeRoleId.value)
  menuChecked.value = data.menuIds || []
  dataScope.value = data.dataScope || ''
  maskProjectAmount.value = data.maskProjectAmount === 1
  maskPhone.value = data.maskPhone === 1
}

async function save() {
  if (!activeRoleId.value) {
    return
  }
  saving.value = true
  try {
    await saveRoleAuthorization(activeRoleId.value, {
      menuIds: menuChecked.value.slice().sort((a, b) => a - b),
      dataScope: dataScope.value,
      maskProjectAmount: maskProjectAmount.value ? 1 : 0,
      maskPhone: maskPhone.value ? 1 : 0
    })
    ElMessage.success(`「${activeRole.value?.name}」权限已保存`)
    await loadRoles()
    await reload()
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  dicts.value = (await fetchDicts(['data_scope'])) || {}
  flatMenus.value = flatten((await fetchMenuTree()) || [])
  await loadRoles()
  const first = roles.value.find((role) => role.protectedFlag !== 1) || roles.value[0]
  if (first) {
    await selectRole(first)
  }
})
</script>

<style scoped>
.form-tip {
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.7;
  margin-top: 8px;
}

.perm-wrap {
  display: grid;
  grid-template-columns: 236px minmax(0, 1fr);
  gap: 12px;
  align-items: start;
}

.perm-side h3 {
  margin-bottom: 10px;
}

.perm-roles {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.perm-role {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  font-size: 13px;
  color: #374151;
  border-radius: 8px;
  cursor: pointer;
}

.perm-role:hover {
  background: #f5f8fc;
}

.perm-role.on {
  background: #eef5fc;
  color: #185fa5;
  font-weight: 500;
}

.perm-role .lbl {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mini {
  font-size: 10px;
  padding: 0 4px;
}

.perm-main h3 {
  display: flex;
  align-items: center;
  gap: 8px;
}

.perm-tip {
  font-size: 11.5px;
  color: #9ca3af;
  font-weight: 400;
}

.perm-sec {
  border: 1px solid #e7edf4;
  border-radius: 10px;
  padding: 13px 15px;
  margin-bottom: 12px;
}

.perm-sec h5 {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 10px;
  font-size: 12.5px;
  font-weight: 500;
  color: #0f172a;
}

.perm-sec h5::before {
  content: '';
  width: 3px;
  height: 12px;
  background: #185fa5;
  border-radius: 2px;
}

.perm-sec h5 .r {
  margin-left: auto;
  font-size: 11px;
  color: #9ca3af;
  font-weight: 400;
}

.perm-acts {
  display: flex;
  gap: 10px;
  margin-left: 12px;
}

.perm-acts a {
  font-size: 11.5px;
  color: #185fa5;
  cursor: pointer;
  font-weight: 400;
}

.perm-tree {
  border: 1px solid #edf0f5;
  border-radius: 10px;
  padding: 6px 8px;
  max-height: 300px;
  overflow: auto;
}

.pt-grp + .pt-grp {
  border-top: 1px dashed #eef1f6;
  margin-top: 4px;
  padding-top: 4px;
}

.pt-grp-h {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 4px;
  font-size: 12.5px;
  color: #0f172a;
  font-weight: 500;
  cursor: pointer;
}

.pt-grp-h .cr {
  color: #9ca3af;
  font-size: 11px;
  width: 10px;
}

.pt-grp-h .cnt {
  margin-left: auto;
  font-size: 11px;
  color: #9ca3af;
  font-weight: 400;
}

.pt-items {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  padding: 2px 0 6px 18px;
}

.pt-items.pt-3 {
  padding-left: 18px;
}

.pt-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: #374151;
  cursor: pointer;
}

.pt-item.pt-3 {
  font-size: 12px;
  color: #6b7280;
}

.pt-item.dis {
  color: #9ca3af;
  cursor: not-allowed;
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
  cursor: pointer;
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

.dp-scope.dis {
  cursor: not-allowed;
  opacity: 0.7;
}

.mask-row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-top: 12px;
  font-size: 12px;
  color: #6b7280;
}

.mask-row label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  cursor: pointer;
}

.mask-label {
  color: #0f172a;
  font-weight: 500;
}

.perm-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
}

.perm-hint {
  font-size: 11.5px;
  color: #9ca3af;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .perm-wrap {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
