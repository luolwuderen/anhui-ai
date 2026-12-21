import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

const mocks = vi.hoisted(() => ({
  login: vi.fn(),
  fetchMe: vi.fn(),
  fetchMenus: vi.fn(),
  logout: vi.fn()
}))

vi.mock('@/api/auth', () => ({
  login: mocks.login,
  fetchMe: mocks.fetchMe,
  fetchMenus: mocks.fetchMenus,
  logout: mocks.logout
}))

import { useUserStore } from '@/stores/user'

const menus = [{ id: 10, parentId: 0, name: '任务管理', type: 'M', children: [] }]

function profile(perms: string[] = ['task:list'], roles: string[] = ['BIZ_USER']) {
  return {
    user: { id: 4, username: 'bizuser', realName: '张伟', deptId: 3, deptName: '预算处' },
    roles,
    roleNames: ['业务用户'],
    perms
  }
}

beforeEach(() => {
  localStorage.clear()
  setActivePinia(createPinia())
  vi.clearAllMocks()
  mocks.fetchMe.mockResolvedValue(profile())
  mocks.fetchMenus.mockResolvedValue(menus)
})

describe('用户态权限刷新', () => {
  it('登录后写入 token、角色与权限点', async () => {
    mocks.login.mockResolvedValue({
      token: 'token-1',
      user: { id: 1, username: 'admin', realName: '张伟' },
      roles: ['SYS_ADMIN'],
      roleNames: ['系统管理员'],
      perms: ['task:list', 'task:create']
    })
    const store = useUserStore()

    await store.login('admin', 'Admin@123')

    expect(store.token).toBe('token-1')
    expect(store.perms).toEqual(['task:list', 'task:create'])
    expect(localStorage.getItem('token')).toBe('token-1')
  })

  it('未登录时直接跳过刷新', async () => {
    const store = useUserStore()

    const changed = await store.refreshAuthority()

    expect(changed).toBe(false)
    expect(mocks.fetchMe).not.toHaveBeenCalled()
    expect(mocks.fetchMenus).not.toHaveBeenCalled()
  })

  it('刷新会拉取最新授权，并在节流窗口内不重复请求', async () => {
    localStorage.setItem('token', 'token-2')
    const store = useUserStore()

    const first = await store.refreshAuthority()
    const second = await store.refreshAuthority()

    expect(first).toBe(true)
    expect(second).toBe(false)
    expect(mocks.fetchMe).toHaveBeenCalledTimes(1)
    expect(mocks.fetchMenus).toHaveBeenCalledTimes(1)
    expect(store.perms).toEqual(['task:list'])
    expect(store.roles).toEqual(['BIZ_USER'])
    expect(store.menusLoaded).toBe(true)
  })

  it('权限点变化时返回 true，未变化时返回 false', async () => {
    localStorage.setItem('token', 'token-3')
    const store = useUserStore()
    await store.refreshAuthority()

    store.lastRefreshAt = 0
    expect(await store.refreshAuthority()).toBe(false)

    store.lastRefreshAt = 0
    mocks.fetchMe.mockResolvedValue(profile(['task:list', 'task:create']))
    expect(await store.refreshAuthority()).toBe(true)
    expect(store.perms).toContain('task:create')
    expect(store.lastRefreshAt).toBeGreaterThan(0)
  })

  it('菜单变化同样视为授权变化，便于重新注册路由', async () => {
    localStorage.setItem('token', 'token-4')
    const store = useUserStore()
    await store.refreshAuthority()

    store.lastRefreshAt = 0
    mocks.fetchMenus.mockResolvedValue([
      ...menus,
      { id: 11, parentId: 10, name: '任务列表', type: 'C', path: '/task/list', component: 'task/list' }
    ])

    expect(await store.refreshAuthority()).toBe(true)
    expect(store.menus).toHaveLength(2)
  })

  it('reset 会清空 token、授权与节流时间', async () => {
    localStorage.setItem('token', 'token-5')
    const store = useUserStore()
    await store.refreshAuthority()

    store.reset()

    expect(store.token).toBe('')
    expect(store.perms).toEqual([])
    expect(store.menus).toEqual([])
    expect(store.lastRefreshAt).toBe(0)
    expect(localStorage.getItem('token')).toBeNull()

    expect(await store.refreshAuthority()).toBe(false)
  })
})
