import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { toast } from '@/utils/feedback'

const views = import.meta.glob('../views/**/*.vue')

const Placeholder = () => import('@/views/Placeholder.vue')

function resolveComponent(component?: string) {
  if (!component) {
    return Placeholder
  }
  const key = `../views/${component}.vue`
  return (views[key] as any) || Placeholder
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/Login.vue') },
    { path: '/sso/callback', name: 'sso-callback', component: () => import('@/views/Login.vue') },
    {
      path: '/',
      name: 'layout',
      component: () => import('@/layouts/BasicLayout.vue'),
      redirect: '/home',
      children: [
        {
          path: 'home',
          name: 'home',
          component: () => import('@/views/home/index.vue'),
          meta: { title: '首页' }
        },
        {
          path: 'task/create',
          name: 'task-create',
          component: () => import('@/views/task/form.vue'),
          meta: { title: '新建任务', perm: 'task:create' }
        },
        {
          path: 'task/edit/:id',
          name: 'task-edit',
          component: () => import('@/views/task/form.vue'),
          meta: { title: '编辑任务', perm: 'task:update' }
        },
        {
          path: 'exec/run/:id',
          name: 'exec-run',
          component: () => import('@/views/exec/run.vue'),
          meta: { title: '执行工作台', perm: 'exec:list' }
        },
        {
          // 菜单只保留“流程编排”列表入口；流程详情（内嵌画布）作为列表跳转页保留静态路由，避免隐藏菜单后动态路由被注销。
          path: 'workflow/dify',
          name: 'workflow-dify',
          component: () => import('@/views/workflow/dify.vue'),
          meta: { title: '流程详情', perm: 'workflow:design' }
        }
      ]
    },
    // 兜底路由不直接重定向：动态菜单路由需先经守卫注册，再按原地址重新解析
    { path: '/:pathMatch(.*)*', name: 'not-found', component: Placeholder }
  ]
})

const registeredMenuNames = new Set<string>()

function collectMenuRoutes(menus: any[]): RouteRecordRaw[] {
  const routes: RouteRecordRaw[] = []
  const walk = (nodes: any[]) => {
    nodes.forEach((node) => {
      if (node.type === 'C' && node.path) {
        routes.push({
          path: node.path.replace(/^\//, ''),
          name: `menu-${node.id}`,
          component: resolveComponent(node.component),
          meta: { title: node.name, perm: node.perm }
        })
      }
      if (node.children?.length) {
        walk(node.children)
      }
    })
  }
  walk(menus)
  return routes
}

/**
 * 按最新菜单全量对账动态路由：新增/更新权限元信息，并移除权限回收或菜单删除后失效的旧路由。
 */
function syncMenuRoutes(menus: any[]) {
  const activeNames = new Set<string>()
  for (const route of collectMenuRoutes(menus)) {
    const name = String(route.name)
    activeNames.add(name)
    // 同名路由再次 addRoute 会整体替换旧记录，确保 meta.perm/组件更新即时生效。
    router.addRoute('layout', route)
    registeredMenuNames.add(name)
  }
  for (const name of registeredMenuNames) {
    if (!activeNames.has(name)) {
      if (router.hasRoute(name)) {
        router.removeRoute(name)
      }
      registeredMenuNames.delete(name)
    }
  }
}

function hasRoutePermission(perm: unknown, perms: string[]) {
  if (perm === undefined || perm === null || perm === '') {
    return true
  }
  const required = Array.isArray(perm) ? perm.map(String) : [String(perm)]
  return required.some((code) => perms.includes(code))
}

router.beforeEach(async (to) => {
  const store = useUserStore()
  if (!store.token) {
    // 退出或登录态失效后清掉上一身份注册的菜单路由，避免浏览器后退仍保留路由记录。
    syncMenuRoutes([])
  }
  if (to.path === '/login' || to.path === '/sso/callback') {
    return true
  }
  if (!store.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!store.menusLoaded) {
    try {
      await Promise.all([store.loadProfile(), store.loadMenus()])
    } catch (e) {
      store.reset()
      return { path: '/login' }
    }
  }
  // 动态路由注册与菜单加载解耦：登录页会先预加载菜单再跳转，这里每次导航都按最新菜单对账。
  syncMenuRoutes(store.menus)
  // 授权可能已在其他会话中被调整：按节流频率刷新权限与菜单，变化后重建路由并重新解析当前地址。
  try {
    const changed = await store.refreshAuthority()
    if (changed) {
      syncMenuRoutes(store.menus)
      return { path: to.path, query: to.query, hash: to.hash, replace: true }
    }
  } catch {
    // 刷新失败不阻塞导航，继续使用本地缓存的权限
  }
  if (!hasRoutePermission(to.meta.perm, store.perms)) {
    toast('当前账号无权访问该页面', 'err')
    return { path: '/home', replace: true }
  }
  // 注册动态路由后仍无匹配：能解析则按原地址重试一次，否则说明是无效地址，回到首页
  if (to.name === 'not-found') {
    const resolved = router.resolve(to.fullPath)
    if (resolved.name && resolved.name !== 'not-found') {
      return { path: to.path, query: to.query, hash: to.hash, replace: true }
    }
    return { path: '/home', replace: true }
  }
  return true
})

export default router
