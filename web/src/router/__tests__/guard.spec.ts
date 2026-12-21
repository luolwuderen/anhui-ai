import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchMe: vi.fn(),
  fetchMenus: vi.fn(),
  login: vi.fn()
}))

vi.mock('@/api/auth', () => mocks)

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

  it('无法解析的地址回到首页', async () => {
    const store = useUserStore()
    store.token = 'mock-token'
    await store.loadMenus()

    await router.push('/not-exist-path')

    expect(router.currentRoute.value.path).toBe('/home')
  })
})
