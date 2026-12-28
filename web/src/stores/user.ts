import { defineStore } from 'pinia'
import { fetchMe, fetchMenus, login as loginApi } from '@/api/auth'

interface MenuNode {
  id: number
  parentId: number
  name: string
  type: string
  path?: string
  component?: string
  perm?: string | string[] | null
  icon?: string
  sort?: number
  children?: MenuNode[]
}

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    userInfo: null as any,
    roles: [] as string[],
    roleNames: [] as string[],
    perms: [] as string[],
    tenantId: 0,
    menus: [] as MenuNode[],
    menusLoaded: false,
    lastRefreshAt: 0
  }),
  actions: {
    async login(username: string, password: string, captchaKey?: string, captchaCode?: string) {
      const data = await loginApi({ username, password, captchaKey, captchaCode })
      this.token = data.token
      this.userInfo = data.user
      this.roles = data.roles || []
      this.roleNames = data.roleNames || []
      this.perms = data.perms || []
      this.tenantId = data.tenantId || 0
      localStorage.setItem('token', data.token)
      return data
    },
    applyLogin(data: any) {
      this.token = data.token
      this.userInfo = data.user
      this.roles = data.roles || []
      this.roleNames = data.roleNames || []
      this.perms = data.perms || []
      this.tenantId = data.tenantId || 0
      localStorage.setItem('token', data.token)
    },
    async loadProfile() {
      const data = await fetchMe()
      this.userInfo = data.user
      this.roles = data.roles || []
      this.roleNames = data.roleNames || []
      this.perms = data.perms || []
      this.tenantId = data.tenantId || 0
    },
    async loadMenus() {
      this.menus = (await fetchMenus()) as MenuNode[]
      this.menusLoaded = true
    },
    /**
     * 节流刷新角色、权限点与菜单：授权变更后无需重新登录即可生效。
     * 返回 true 表示权限或菜单确实发生了变化。
     */
    async refreshAuthority(force = false) {
      if (!this.token) {
        return false
      }
      const now = Date.now()
      if (!force && now - this.lastRefreshAt < 30_000) {
        return false
      }
      this.lastRefreshAt = now
      const prevPerms = JSON.stringify(this.perms)
      const prevMenus = JSON.stringify(this.menus)
      await Promise.all([this.loadProfile(), this.loadMenus()])
      return JSON.stringify(this.perms) !== prevPerms || JSON.stringify(this.menus) !== prevMenus
    },
    reset() {
      this.token = ''
      this.userInfo = null
      this.roles = []
      this.roleNames = []
      this.perms = []
      this.tenantId = 0
      this.menus = []
      this.menusLoaded = false
      this.lastRefreshAt = 0
      localStorage.removeItem('token')
    }
  }
})
