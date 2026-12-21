<template>
  <div class="layout">
    <header class="topbar">
      <button class="nav-toggle" type="button" title="收起 / 展开导航" @click="sideOpen = !sideOpen">
        <i></i>
        <i></i>
        <i></i>
      </button>
      <div class="logo">
        <span class="logo-mark">✓</span>
        <span class="logo-title">专项债券项目AI智能审核</span>
      </div>
      <span class="topbar-sep"></span>
      <nav class="crumb">
        <span v-if="parentTitle" class="crumb-parent">{{ parentTitle }}</span>
        <i v-if="parentTitle" class="crumb-sep">/</i>
        <b>{{ currentTitle }}</b>
      </nav>
      <div class="top-right">
        <el-select
          v-if="canSwitchTenant"
          v-model="currentTenantId"
          size="small"
          class="tenant-select"
          @change="handleTenantChange"
        >
          <el-option
            v-for="tenant in tenantOptions"
            :key="tenant.id"
            :label="tenant.tenantName"
            :value="tenant.id"
          />
        </el-select>
        <span v-for="role in displayRoles" :key="role" class="role-tag">{{ role }}</span>
        <el-dropdown trigger="click" @command="handleUserCommand">
          <span class="user-entry">
            <span class="avatar">{{ avatarText }}</span>
            <span class="user-name">{{ store.userInfo?.realName || store.userInfo?.username }}</span>
            <span class="caret">▾</span>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="password">修改口令</el-dropdown-item>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <div class="body">
      <div v-if="isNarrow && sideOpen" class="drawer-mask" @click="sideOpen = false"></div>
      <aside v-show="sideOpen" class="sidebar">
        <nav class="menu">
          <template v-for="node in store.menus" :key="node.id">
            <div v-if="node.children && node.children.length" class="menu-group">
              <div
                class="menu-item"
                :class="{ active: isGroupActive(node) }"
                @click="toggleGroup(node)"
              >
                <span class="mi-ic">
                  <el-icon v-if="node.icon"><component :is="node.icon" /></el-icon>
                </span>
                <span class="mi-tx">{{ node.name }}</span>
                <i class="mi-arrow" :class="{ open: isGroupOpen(node) }">▸</i>
              </div>
              <div v-show="isGroupOpen(node)" class="submenu">
                <router-link
                  v-for="child in node.children"
                  :key="child.id"
                  :to="child.path || ''"
                  class="sub-item"
                  :class="{ active: route.path === child.path }"
                >
                  <i class="sub-dot"></i>
                  <span class="sub-tx">{{ child.name }}</span>
                </router-link>
              </div>
            </div>
            <router-link
              v-else
              :to="node.path || ''"
              class="menu-item"
              :class="{ active: route.path === node.path }"
            >
              <span class="mi-ic">
                <el-icon v-if="node.icon"><component :is="node.icon" /></el-icon>
              </span>
              <span class="mi-tx">{{ node.name }}</span>
            </router-link>
          </template>
        </nav>
      </aside>
      <main class="content">
        <router-view />
      </main>
    </div>
    <ChangePasswordDialog ref="pwdDialog" @changed="handlePasswordChanged" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { fetchTenantOptions } from '@/api/tenant'
import ChangePasswordDialog from '@/views/login/ChangePasswordDialog.vue'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
const displayRoles = computed(() =>
  store.roleNames.length ? store.roleNames : store.roles
)
const pwdDialog = ref<any>()

const sideOpen = ref(window.innerWidth >= 900)
const isNarrow = ref(window.innerWidth < 900)
const openedGroups = ref<number[]>([])
const currentTitle = computed(() => String(route.meta.title || '首页'))
const parentTitle = computed(() => {
  const hit = store.menus.find((node: any) => isGroupActive(node))
  return hit ? hit.name : ''
})
const avatarText = computed(() => {
  const name = store.userInfo?.realName || store.userInfo?.username || ''
  return name ? String(name).slice(0, 1) : '用'
})

function isGroupActive(node: any) {
  if (node.path && route.path.startsWith(`${node.path}/`)) {
    return true
  }
  return (node.children || []).some(
    (child: any) => child.path && (route.path === child.path || route.path.startsWith(`${child.path}/`))
  )
}

function isGroupOpen(node: any) {
  return openedGroups.value.includes(node.id)
}

function toggleGroup(node: any) {
  const index = openedGroups.value.indexOf(node.id)
  if (index >= 0) {
    openedGroups.value.splice(index, 1)
  } else {
    openedGroups.value.push(node.id)
  }
}

watch(
  () => [route.path, store.menus.length] as const,
  () => {
    store.menus.forEach((node: any) => {
      if (node.children && node.children.length && isGroupActive(node) && !isGroupOpen(node)) {
        openedGroups.value.push(node.id)
      }
    })
  },
  { immediate: true }
)

const tenantOptions = ref<any[]>([])
const canSwitchTenant = computed(() => store.perms.includes('system:tenant:switch'))
const currentTenantId = ref(
  Number(localStorage.getItem('currentTenantId') || store.tenantId || 1)
)

async function loadTenantOptions() {
  if (!canSwitchTenant.value) {
    return
  }
  try {
    tenantOptions.value = (await fetchTenantOptions()) || []
  } catch {
    tenantOptions.value = []
  }
}

/** 切换租户后整页刷新，确保菜单、列表与统计都按新租户重新取数 */
function handleTenantChange(value: number) {
  localStorage.setItem('currentTenantId', String(value))
  ElMessage.success('已切换租户，正在刷新数据')
  window.location.reload()
}

function openPassword() {
  pwdDialog.value?.open()
}

function handlePasswordChanged() {
  store.loadProfile().catch(() => undefined)
}

function onForcePasswordChange() {
  pwdDialog.value?.open({ forced: true })
}

function handleUserCommand(command: string) {
  if (command === 'password') {
    openPassword()
  } else if (command === 'logout') {
    handleLogout()
  }
}

function syncViewport() {
  const narrow = window.innerWidth < 900
  if (narrow !== isNarrow.value) {
    isNarrow.value = narrow
    sideOpen.value = !narrow
  }
}

onMounted(() => {
  window.addEventListener('password-change-required', onForcePasswordChange)
  window.addEventListener('resize', syncViewport)
  loadTenantOptions()
})

onUnmounted(() => {
  window.removeEventListener('password-change-required', onForcePasswordChange)
  window.removeEventListener('resize', syncViewport)
})

function handleLogout() {
  store.reset()
  router.replace('/login')
}
</script>

<style scoped>
.layout {
  height: 100%;
  display: flex;
  flex-direction: column;
}
.topbar {
  height: 55px;
  flex: none;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 0 18px 0 14px;
  background: linear-gradient(180deg, #3ba9de 0%, #2d9ed7 100%);
  color: #fff;
}
.nav-toggle {
  width: 26px;
  height: 26px;
  flex: none;
  padding: 0 3px;
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  cursor: pointer;
}
.nav-toggle i {
  display: block;
  height: 2px;
  border-radius: 2px;
  background: rgba(255, 255, 255, 0.92);
}
.nav-toggle:hover i {
  background: #fff;
}
.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: none;
}
.logo-mark {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #fff;
  color: #2d9ed7;
  font-size: 17px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.logo-title {
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.4px;
  white-space: nowrap;
}
.topbar-sep {
  width: 1px;
  height: 16px;
  flex: none;
  background: rgba(255, 255, 255, 0.45);
}
.crumb {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.82);
}
.crumb-parent {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.crumb-sep {
  font-style: normal;
  color: rgba(255, 255, 255, 0.55);
}
.crumb b {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #fff;
  font-weight: 600;
}
.top-right {
  margin-left: auto;
  flex: none;
  display: flex;
  align-items: center;
  gap: 10px;
}
.tenant-select {
  width: 140px;
}
.tenant-select :deep(.el-select__wrapper) {
  background: rgba(255, 255, 255, 0.16);
  box-shadow: none;
  border-radius: 8px;
  min-height: 28px;
  padding: 0 8px;
}
.tenant-select :deep(.el-select__selected-item) {
  color: #fff;
}
.tenant-select :deep(.el-select__caret) {
  color: rgba(255, 255, 255, 0.85);
}
.role-tag {
  background: rgba(255, 255, 255, 0.18);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  padding: 1px 8px;
  border-radius: 999px;
  white-space: nowrap;
}
.user-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #fff;
  cursor: pointer;
}
.avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
}
.user-name {
  font-size: 13px;
  white-space: nowrap;
}
.caret {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.85);
}
.body {
  flex: 1;
  display: flex;
  min-height: 0;
}
.sidebar {
  width: 236px;
  flex: none;
  background: #fff;
  border-right: 1px solid #e6ebf2;
  overflow-y: auto;
}
.menu {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 8px 20px;
}
.menu-item {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 44px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 8px;
  font-size: 14px;
  color: #3c4c5b;
  text-decoration: none;
  cursor: pointer;
  transition: background 0.15s;
}
.menu-item:hover {
  background: #f2f8fd;
}
.menu-item.active {
  background: #e6f2fc;
  border-color: #d2e7f7;
  color: #145f8c;
  font-weight: 600;
}
.mi-ic {
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 10px;
  background: #ecf5fc;
  color: #1b7fb8;
  font-size: 17px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.menu-item.active .mi-ic {
  background: #fff;
  color: #116a9e;
}
.mi-tx {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.mi-arrow {
  font-style: normal;
  font-size: 11px;
  color: #9aa7b4;
  transition: transform 0.15s;
}
.mi-arrow.open {
  transform: rotate(90deg);
}
.menu-item.active .mi-arrow {
  color: #1b7fb8;
}
.submenu {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 2px 0;
}
.sub-item {
  display: flex;
  align-items: center;
  height: 34px;
  padding: 0 12px 0 26px;
  border: 1px solid transparent;
  border-radius: 8px;
  font-size: 13.5px;
  color: #5b6b7c;
  text-decoration: none;
  transition: background 0.15s;
}
.sub-item:hover {
  background: #f2f8fd;
  color: #3c4c5b;
}
.sub-item.active {
  background: #e6f2fc;
  border-color: #d2e7f7;
  color: #145f8c;
  font-weight: 600;
}
.sub-dot {
  width: 6px;
  height: 6px;
  margin-right: 14px;
  border-radius: 50%;
  background: #c2d4e4;
  flex: none;
}
.sub-item.active .sub-dot {
  background: #2d9ed7;
}
.sub-tx {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.content {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding: 20px 24px;
  background: #eff1f5;
}

.drawer-mask {
  position: fixed;
  inset: 55px 0 0 0;
  background: rgba(15, 23, 42, 0.35);
  z-index: 40;
}

@media (max-width: 900px) {
  .sidebar {
    position: fixed;
    top: 55px;
    bottom: 0;
    left: 0;
    z-index: 50;
    box-shadow: 0 12px 32px rgba(16, 24, 40, 0.18);
  }
  .content {
    padding: 16px;
  }
  .crumb,
  .role-tag,
  .user-name {
    display: none;
  }
  .logo-title {
    font-size: 13px;
  }
  .topbar {
    gap: 10px;
    padding: 0 12px;
  }
}
</style>
