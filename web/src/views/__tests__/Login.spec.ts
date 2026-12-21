import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Login from '@/views/Login.vue'

const mocks = vi.hoisted(() => ({
  login: vi.fn(),
  applyLogin: vi.fn(),
  loadMenus: vi.fn(),
  replace: vi.fn(),
  alert: vi.fn(),
  fetchLoginConfig: vi.fn(),
  fetchCaptcha: vi.fn(),
  fetchPlugins: vi.fn(),
  fetchSsoAuthorize: vi.fn(),
  createMockTicket: vi.fn(),
  ssoCallback: vi.fn(),
  changePassword: vi.fn()
}))

vi.mock('@/stores/user', () => ({
  useUserStore: () => ({
    login: mocks.login,
    applyLogin: mocks.applyLogin,
    loadMenus: mocks.loadMenus
  })
}))
vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: mocks.replace }),
  useRoute: () => ({ query: {} })
}))
vi.mock('element-plus', () => ({
  ElMessageBox: { alert: mocks.alert }
}))
vi.mock('@/api/auth', () => ({
  fetchLoginConfig: mocks.fetchLoginConfig,
  fetchCaptcha: mocks.fetchCaptcha,
  fetchPlugins: mocks.fetchPlugins,
  fetchSsoAuthorize: mocks.fetchSsoAuthorize,
  createMockTicket: mocks.createMockTicket,
  ssoCallback: mocks.ssoCallback,
  changePassword: mocks.changePassword
}))
vi.mock('@/views/login/LoginHero.vue', () => ({
  default: { name: 'LoginHero', render: () => null }
}))

const REMEMBER_KEY = 'login:username'
const LOGIN_DATA = {
  token: 'token-1',
  user: { id: 1, username: 'admin', realName: '系统管理员' },
  roles: ['SYS_ADMIN'],
  perms: [],
  mustChangePassword: false
}

async function mountLogin(): Promise<VueWrapper> {
  const wrapper = mount(Login)
  await flushPromises()
  return wrapper
}

async function submit(wrapper: VueWrapper) {
  const input = captchaInput(wrapper)
  if (input.exists()) {
    await input.setValue('ABCD')
  }
  await wrapper.find('.lg-btn').trigger('click')
  await flushPromises()
}

function captchaInput(wrapper: VueWrapper) {
  return wrapper.find('input[placeholder="请输入右侧验证码"]')
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  mocks.login.mockResolvedValue(LOGIN_DATA)
  mocks.fetchLoginConfig.mockResolvedValue({
    captchaEnabled: true,
    loginMode: 'SSO_AND_LOCAL',
    ssoEnabled: true,
    ssoMock: true,
    passwordMinLength: 8,
    passwordComplexity: 'THREE_OF_FOUR'
  })
  mocks.fetchCaptcha.mockResolvedValue({ key: 'captcha-key', image: 'data:image/png;base64,AAAA' })
  mocks.fetchPlugins.mockResolvedValue([
    { code: 'READER', name: '版式文件阅读器', purpose: '在线查看申报材料', version: 'V3.2.1', fileSize: 2048 }
  ])
  mocks.fetchSsoAuthorize.mockResolvedValue({ mode: 'MOCK', authorizeUrl: '', callbackUrl: '/sso/callback' })
  mocks.createMockTicket.mockResolvedValue({ ticket: 'ST-1', expireSeconds: 120 })
  mocks.ssoCallback.mockResolvedValue({ ...LOGIN_DATA, token: 'sso-token' })
  mocks.loadMenus.mockResolvedValue(undefined)
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('登录页', () => {
  it('渲染原型的品牌区、登录卡、统一身份认证入口与底部版权', async () => {
    const wrapper = await mountLogin()
    const text = wrapper.text()

    expect(text).toContain('政府债务 · 智能审核平台')
    expect(text).toContain('专项债券项目')
    expect(text).toContain('AI 智能审核')
    expect(text).toContain('用户登录')
    expect(text).toContain('验证码')
    expect(text).toContain('统一身份认证登录')
    expect(text).toContain('记住账号')
    expect(text).toContain('插件下载')
    expect(text).toContain('安徽省财政厅')
  })

  it('账号下拉使用真实演示账号并默认选中 admin', async () => {
    const wrapper = await mountLogin()

    const options = wrapper.findAll('select option').map((item) => item.text())
    expect(options).toEqual(['admin', 'secadmin', 'auditadmin', 'bizuser'])
    expect((wrapper.find('select').element as HTMLSelectElement).value).toBe('admin')
  })

  it('加载服务端图形验证码，点击图片可刷新', async () => {
    const wrapper = await mountLogin()

    expect(mocks.fetchCaptcha).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.lg-code-img').attributes('src')).toBe('data:image/png;base64,AAAA')

    await wrapper.find('.lg-code-img').trigger('click')
    await flushPromises()
    expect(mocks.fetchCaptcha).toHaveBeenCalledTimes(2)
  })

  it('验证码为空时提示且不发起登录', async () => {
    const wrapper = await mountLogin()

    await wrapper.find('.lg-btn').trigger('click')
    await flushPromises()

    expect(wrapper.find('.lg-err').text()).toContain('请输入图形验证码')
    expect(mocks.login).not.toHaveBeenCalled()
  })

  it('密码为空时提示且不发起登录', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('input[placeholder="请输入密码"]').setValue('')

    await submit(wrapper)

    expect(wrapper.find('.lg-err').text()).toContain('请输入登录密码')
    expect(mocks.login).not.toHaveBeenCalled()
  })

  it('登录成功后携带验证码参数、加载菜单、跳转首页并记住账号', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('select').setValue('secadmin')

    await submit(wrapper)

    expect(mocks.login).toHaveBeenCalledWith('secadmin', 'Admin@123', 'captcha-key', 'ABCD')
    expect(mocks.loadMenus).toHaveBeenCalledTimes(1)
    expect(mocks.replace).toHaveBeenCalledWith('/home')
    expect(localStorage.getItem(REMEMBER_KEY)).toBe('secadmin')
  })

  it('取消“记住账号”后不写入本地缓存', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('.lg-foot input[type="checkbox"]').setValue(false)

    await submit(wrapper)

    expect(mocks.replace).toHaveBeenCalledWith('/home')
    expect(localStorage.getItem(REMEMBER_KEY)).toBeNull()
  })

  it('挂载时回填上次记住的账号', async () => {
    localStorage.setItem(REMEMBER_KEY, 'auditadmin')

    const wrapper = await mountLogin()

    expect((wrapper.find('select').element as HTMLSelectElement).value).toBe('auditadmin')
  })

  it('登录失败时在卡片内展示后端错误信息并刷新验证码', async () => {
    mocks.login.mockRejectedValue(new Error('账号或密码错误'))
    const wrapper = await mountLogin()
    mocks.fetchCaptcha.mockClear()

    await submit(wrapper)

    expect(wrapper.find('.lg-err').text()).toContain('账号或密码错误')
    expect(mocks.replace).not.toHaveBeenCalled()
    expect(mocks.fetchCaptcha).toHaveBeenCalledTimes(1)
  })

  it('首次登录需改密时弹出强制改密对话框且不直接跳转', async () => {
    mocks.login.mockResolvedValue({ ...LOGIN_DATA, mustChangePassword: true })
    const wrapper = await mountLogin()

    await submit(wrapper)

    expect(wrapper.text()).toContain('首次登录或口令已过期')
    expect(mocks.replace).not.toHaveBeenCalled()
  })

  it('插件下载弹窗展示插件清单与安装提示', async () => {
    const wrapper = await mountLogin()
    const utilLinks = wrapper.findAll('.lg-util a')

    await utilLinks[0].trigger('click')
    await flushPromises()

    expect(mocks.fetchPlugins).toHaveBeenCalled()
    expect(wrapper.text()).toContain('版式文件阅读器')
    expect(wrapper.text()).toContain('国密算法签名校验')
  })

  it('操作说明弹窗展示使用步骤与支持信息', async () => {
    const wrapper = await mountLogin()
    const utilLinks = wrapper.findAll('.lg-util a')

    await utilLinks[1].trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('任务配置')
    expect(wrapper.text()).toContain('服务热线')
  })

  it('统一身份认证演示模式可签发票据并完成免密登录', async () => {
    const wrapper = await mountLogin()

    await wrapper.find('.lg-sso a').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('统一身份认证')

    const buttons = wrapper.findAll('.modal-foot .btn.primary')
    await buttons[buttons.length - 1].trigger('click')
    await flushPromises()

    expect(mocks.createMockTicket).toHaveBeenCalledWith('admin')
    expect(mocks.ssoCallback).toHaveBeenCalledWith('ST-1')
    expect(mocks.applyLogin).toHaveBeenCalled()
    expect(mocks.replace).toHaveBeenCalledWith('/home')
  })

  it('忘记密码提示联系管理员', async () => {
    const wrapper = await mountLogin()

    await wrapper.find('.lg-foot a').trigger('click')

    expect(mocks.alert).toHaveBeenCalled()
  })
})
