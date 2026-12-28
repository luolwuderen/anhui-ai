import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchMe: vi.fn(),
  fetchMenus: vi.fn(),
  login: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/auth', () => mocks)
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import router from '@/router'
import { useUserStore } from '@/stores/user'

/** 含二级子菜单的最小菜单树：系统管理（开放应用 / 审计工作台）、AI 运营（RAG 评测） */
const menus = [
  {
    id: 50,
    parentId: 0,
    name: '系统管理',
    type: 'M',
    children: [
      {
        id: 5020,
        parentId: 50,
        name: '开放应用',
        type: 'C',
        path: '/system/open-app',
        component: 'system/openApp'
      },
      {
        id: 5810,
        parentId: 50,
        name: '审计工作台',
        type: 'C',
        path: '/system/audit/workbench',
        component: 'system/auditworkbench'
      }
    ]
  },
  {
    id: 90,
    parentId: 0,
    name: 'AI 运营',
    type: 'M',
    children: [
      {
        id: 93,
        parentId: 90,
        name: 'RAG 评测',
        type: 'C',
        path: '/ai/rag-eval',
        component: 'ai/ragEval'
      },
      {
        id: 9999,
        parentId: 90,
        name: '暂未接入页面',
        type: 'C',
        path: '/ai/not-ready',
        component: 'ai/notReady'
      }
    ]
  }
]

beforeEach(async () => {
  setActivePinia(createPinia())
  localStorage.clear()
  mocks.fetchMenus.mockResolvedValue(menus)
  mocks.fetchMe.mockResolvedValue({
    user: { username: 'admin', realName: '系统管理员' },
    roles: ['SYS_ADMIN'],
    roleNames: ['系统管理员'],
    perms: [],
    tenantId: 1
  })
  await router.replace('/home')
})

describe('路由守卫', () => {
  it('登录页预加载菜单后，首次点击二级菜单即可进入而不是落回首页', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    // 模拟登录页：先调 loadMenus（menusLoaded 置 true），再跳转
    await store.loadMenus()

    // 覆盖二级菜单的多种路径形态（单段 / 多段），逐个首次点击都应命中
    const targets: Array<[string, string]> = [
      ['/system/open-app', 'menu-5020'],
      ['/system/audit/workbench', 'menu-5810'],
      ['/ai/rag-eval', 'menu-93']
    ]
    for (const [path, routeName] of targets) {
      await router.push(path)
      expect(store.menusLoaded).toBe(true)
      expect(router.currentRoute.value.path).toBe(path)
      expect(router.currentRoute.value.name).toBe(routeName)
    }
  })

  it('组件文件缺失的菜单仍能进入（回落占位页），不会点击无响应', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()

    await router.push('/ai/not-ready')

    expect(router.currentRoute.value.path).toBe('/ai/not-ready')
    expect(router.currentRoute.value.name).toBe('menu-9999')
  })

  it('Dify 画布保留为不依赖菜单可见性的静态路由', () => {
    expect(router.hasRoute('workflow-dify')).toBe(true)
    expect(router.resolve('/workflow/dify').name).toBe('workflow-dify')
  })

  it('无法解析的地址回到首页', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()

    await router.push('/not-exist-path')

    expect(router.currentRoute.value.path).toBe('/home')
  })

  it('动态路由声明 perm 后，缺少权限会被拦回首页', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    store.menusLoaded = true
    store.menus = [
      {
        id: 7101,
        parentId: 0,
        name: '受限报告',
        type: 'C',
        path: '/secret/report',
        component: 'report/index',
        perm: 'secret:report:view'
      }
    ]
    store.perms = []
    store.lastRefreshAt = Date.now()

    await router.push('/secret/report')

    expect(router.currentRoute.value.path).toBe('/home')
    expect(mocks.toast).toHaveBeenCalledWith('当前账号无权访问该页面', 'err')
    expect(router.hasRoute('menu-7101')).toBe(true)
  })

  it('meta.perm 支持数组且满足任一权限即可进入', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    store.menusLoaded = true
    store.menus = [
      {
        id: 7102,
        parentId: 0,
        name: '复核报告',
        type: 'C',
        path: '/review/report-preview',
        component: 'report/index',
        perm: ['report:view', 'review:workbench']
      }
    ]
    store.perms = ['review:workbench']
    store.lastRefreshAt = Date.now()

    await router.push('/review/report-preview')

    expect(router.currentRoute.value.path).toBe('/review/report-preview')
    expect(router.currentRoute.value.name).toBe('menu-7102')
    expect(router.currentRoute.value.meta.perm).toEqual(['report:view', 'review:workbench'])
  })

  it('权限刷新后菜单被收回时删除失效动态路由，原地址回到首页', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()
    store.lastRefreshAt = Date.now()

    await router.push('/system/open-app')
    expect(router.currentRoute.value.name).toBe('menu-5020')

    store.lastRefreshAt = 0
    mocks.fetchMenus.mockResolvedValueOnce([])

    await router.push('/system/open-app')

    expect(router.currentRoute.value.path).toBe('/home')
    expect(router.hasRoute('menu-5020')).toBe(false)
  })

  it('退出登录进入登录页时清理上一身份的动态路由', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()

    await router.push('/system/open-app')
    expect(router.hasRoute('menu-5020')).toBe(true)

    store.token = ''
    localStorage.clear()
    await router.push('/login')

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.hasRoute('menu-5020')).toBe(false)
  })

  it('权限刷新后同一菜单的 perm 变更会重建路由并按新权限放行', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()
    store.lastRefreshAt = Date.now()

    await router.push('/system/open-app')
    expect(router.currentRoute.value.meta.perm).toBeUndefined()

    store.lastRefreshAt = 0
    mocks.fetchMe.mockResolvedValueOnce({
      user: { username: 'reviewer', realName: '复核员' },
      roles: ['CITY_REVIEWER'],
      roleNames: ['市级复核员'],
      perms: ['app:open'],
      tenantId: 1
    })
    mocks.fetchMenus.mockResolvedValueOnce([
      {
        id: 50,
        parentId: 0,
        name: '系统管理',
        type: 'M',
        children: [
          {
            id: 5020,
            parentId: 50,
            name: '开放应用',
            type: 'C',
            path: '/system/open-app',
            component: 'system/openApp',
            perm: 'app:open'
          }
        ]
      }
    ])

    await router.push('/system/open-app')

    expect(router.currentRoute.value.path).toBe('/system/open-app')
    expect(router.currentRoute.value.meta.perm).toBe('app:open')
  })
})
