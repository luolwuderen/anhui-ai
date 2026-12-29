<template>
  <div class="layout">
    <header class="topbar">
      <!-- 顶部菜单按钮：控制侧边导航收起/展开 -->
      <button
        class="nav-toggle"
        :class="{ active: sideOpen }"
        type="button"
        title="收起 / 展开导航"
        aria-label="收起 / 展开导航"
        @click="sideOpen = !sideOpen"
      >
        <i></i>
        <i></i>
        <i></i>
      </button>
      <div class="logo">
        <span class="logo-title">专项债券项目AI智能审核</span>
      </div>
      <span class="topbar-sep"></span>
      <nav class="crumb">
        <span v-if="parentTitle" class="crumb-parent">{{ parentTitle }}</span>
        <i v-if="parentTitle" class="crumb-sep">/</i>
        <b>{{ currentTitle }}</b>
      </nav>
      <div class="top-right">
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
      <!-- 窄屏抽屉遮罩带淡入淡出动画 -->
      <transition name="mask-fade">
        <div v-if="isNarrow && sideOpen" class="drawer-mask" @click="sideOpen = false"></div>
      </transition>
      <!-- 侧边菜单始终渲染，通过折叠状态类实现收起/展开动画 -->
      <aside class="sidebar" :class="{ 'is-collapsed': !sideOpen }" :aria-hidden="!sideOpen">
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
              <!-- 分组菜单展开/收起使用 grid 行高过渡，避免内容生硬显隐 -->
              <div class="submenu-wrap" :class="{ open: isGroupOpen(node) }">
                <div class="submenu">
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
import { useUserStore } from '@/stores/user'
import ChangePasswordDialog from '@/views/login/ChangePasswordDialog.vue'

const store = useUserStore()
const route = useRoute()
const router = useRouter()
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
/* 菜单展开时按钮保持高亮反馈，提示当前导航处于展开状态 */
.nav-toggle.active i {
  background: #fff;
}
.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: none;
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
  display: flex;
  flex-direction: column;
  background: #fff;
  border-right: 1px solid #e6ebf2;
  overflow: hidden;
  /* 收起/展开时对宽度和透明度做过渡，形成菜单平滑滑出/收起效果 */
  transition: width 0.26s cubic-bezier(0.4, 0, 0.2, 1), opacity 0.22s ease,
    border-color 0.26s ease;
}
.sidebar.is-collapsed {
  /* 桌面端折叠为 0 宽，同时禁用点击避免隐藏菜单被误触 */
  width: 0;
  opacity: 0;
  border-right-color: transparent;
  pointer-events: none;
}
.menu {
  /* 固定菜单内容宽度，避免收起动画过程中文字换行 */
  width: 236px;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 8px 20px;
  box-sizing: border-box;
  /* 菜单随侧边栏展开/收起做轻微位移与淡入淡出 */
  transition: transform 0.26s cubic-bezier(0.4, 0, 0.2, 1), opacity 0.2s ease;
}
.sidebar.is-collapsed .menu {
  transform: translateX(-16px);
  opacity: 0;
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
/* 子菜单折叠容器：通过 grid 行高 0fr -> 1fr 实现高度过渡动画 */
.submenu-wrap {
  display: grid;
  grid-template-rows: 0fr;
  transition: grid-template-rows 0.22s ease;
}
.submenu-wrap.open {
  grid-template-rows: 1fr;
}
.submenu {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-height: 0;
  overflow: hidden;
  padding: 0;
  transition: padding 0.22s ease;
}
.submenu-wrap.open .submenu {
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
  min-height: 0;
  display: flex;
  flex-direction: column;
  /* 内容区高度固定且自身不滚动，避免整个右侧区域出现外层滚动条 */
  overflow: hidden;
  padding: 20px 24px;
  background: #eff1f5;
}
/* 路由页面组件撑满内容区；页面内容过长时在页面组件内部滚动 */
.content > :deep(*) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.drawer-mask {
  position: fixed;
  inset: 55px 0 0 0;
  background: rgba(15, 23, 42, 0.35);
  z-index: 40;
}
/* 遮罩层淡入淡出动画 */
.mask-fade-enter-active,
.mask-fade-leave-active {
  transition: opacity 0.2s ease;
}
.mask-fade-enter-from,
.mask-fade-leave-to {
  opacity: 0;
}

@media (max-width: 900px) {
  .sidebar {
    position: fixed;
    top: 55px;
    bottom: 0;
    left: 0;
    z-index: 50;
    box-shadow: 0 12px 32px rgba(16, 24, 40, 0.18);
    /* 窄屏以抽屉形式滑入滑出，不参与宽度收缩 */
    width: 236px;
    transition: transform 0.26s cubic-bezier(0.4, 0, 0.2, 1), opacity 0.22s ease;
  }
  .sidebar.is-collapsed {
    width: 236px;
    transform: translateX(-100%);
    border-right-color: #e6ebf2;
  }
  .sidebar.is-collapsed .menu {
    transform: none;
  }
  .content {
    padding: 16px;
  }
  .crumb,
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
