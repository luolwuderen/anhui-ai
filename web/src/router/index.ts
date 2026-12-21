import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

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
          meta: { title: '新建任务' }
        },
        {
          path: 'task/edit/:id',
          name: 'task-edit',
          component: () => import('@/views/task/form.vue'),
          meta: { title: '编辑任务' }
        },
        {
          path: 'exec/run/:id',
          name: 'exec-run',
          component: () => import('@/views/exec/run.vue'),
          meta: { title: '执行工作台' }
        }
      ]
    },
    // 兜底路由不直接重定向：动态菜单路由需先经守卫注册，再按原地址重新解析
    { path: '/:pathMatch(.*)*', name: 'not-found', component: Placeholder }
  ]
})

function registerMenus(menus: any[]) {
  const walk = (nodes: any[]) => {
    nodes.forEach((node) => {
      if (node.type === 'C' && node.path) {
        const name = `menu-${node.id}`
        if (!router.hasRoute(name)) {
          router.addRoute('layout', {
            path: node.path.replace(/^\//, ''),
            name,
            component: resolveComponent(node.component),
            meta: { title: node.name, perm: node.perm }
          })
        }
      }
      if (node.children?.length) {
        walk(node.children)
      }
    })
  }
  walk(menus)
}

router.beforeEach(async (to) => {
  const store = useUserStore()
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
  // 动态路由注册与菜单加载解耦：登录页会先预加载菜单再跳转，这里每次导航都补齐（addRoute 幂等）
  registerMenus(store.menus)
  // 授权可能已在其他会话中被调整：按节流频率刷新权限与菜单，变化后重新解析当前地址
  try {
    const changed = await store.refreshAuthority()
    if (changed) {
      registerMenus(store.menus)
      return { path: to.fullPath, replace: true }
    }
  } catch {
    // 刷新失败不阻塞导航，继续使用本地缓存的权限
  }
  // 注册动态路由后仍无匹配：能解析则按原地址重试一次，否则说明是无效地址，回到首页
  if (to.name === 'not-found') {
    const resolved = router.resolve(to.fullPath)
    if (resolved.name && resolved.name !== 'not-found') {
      return { path: to.fullPath, replace: true }
    }
    return { path: '/home', replace: true }
  }
  return true
})

export default router
