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
  ssoCallback: vi.fn(),
  ssoOAuth2Callback: vi.fn(),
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
  ssoCallback: mocks.ssoCallback,
  ssoOAuth2Callback: mocks.ssoOAuth2Callback,
  changePassword: mocks.changePassword
}))
const REMEMBER_ACCOUNTS_KEY = 'login:accounts'
const LEGACY_REMEMBER_KEY = 'login:username'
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

async function submit(wrapper: VueWrapper, keepAccountEmpty = false) {
  // 大多数用例默认填好账号，单独测账号为空时通过参数跳过
  const accountInput = wrapper.find('input[placeholder="请输入账号"]')
  if (!keepAccountEmpty && accountInput.exists() && !(accountInput.element as HTMLInputElement).value) {
    await accountInput.setValue('admin')
  }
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
  mocks.ssoCallback.mockResolvedValue({ ...LOGIN_DATA, token: 'sso-token' })
  mocks.loadMenus.mockResolvedValue(undefined)
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('登录页', () => {
  it('渲染品牌区、登录卡插画、记住账号与底部建设单位，不展示已移除入口', async () => {
    const wrapper = await mountLogin()
    const text = wrapper.text()

    expect(text).toContain('专项债券项目')
    expect(text).toContain('AI 智能审核')
    expect(text).toContain('用户登录')
    expect(text).toContain('验证码')
    expect(text).toContain('记住账号')
    expect(text).toContain('建设单位')
    expect(text).toContain('安徽省财政厅')

    expect(wrapper.find('.lg-scenery').exists()).toBe(true)
    expect(wrapper.find('.lg-emblem').exists()).toBe(true)
    expect(wrapper.find('.lg-illu img').exists()).toBe(true)
    expect(wrapper.find('.lg-sub').exists()).toBe(false)
    expect(wrapper.find('.lg-sso').exists()).toBe(false)
    expect(wrapper.find('.lg-util').exists()).toBe(false)
    expect(text).not.toContain('SECURE ACCESS')
    expect(text).not.toContain('统一身份认证登录')
    expect(text).not.toContain('插件下载')
    expect(text).not.toContain('操作说明')
  })

  it('账号默认不写死演示账号，支持手动输入，未记住账号时下拉提示为空', async () => {
    const wrapper = await mountLogin()
    const input = wrapper.find('input[placeholder="请输入账号"]')

    expect((input.element as HTMLInputElement).value).toBe('')
    await input.setValue('lichenxia')
    expect((input.element as HTMLInputElement).value).toBe('lichenxia')

    await wrapper.find('.lg-account-toggle').trigger('click')
    await flushPromises()
    expect(wrapper.find('.lg-account-menu').text()).toContain('暂无记住的账号')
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
    await wrapper.find('input[placeholder="请输入账号"]').setValue('admin')

    await wrapper.find('.lg-btn').trigger('click')
    await flushPromises()

    expect(wrapper.find('.lg-err').text()).toContain('请输入图形验证码')
    expect(mocks.login).not.toHaveBeenCalled()
  })

  it('账号为空时提示且不发起登录', async () => {
    const wrapper = await mountLogin()

    await submit(wrapper, true)

    expect(wrapper.find('.lg-err').text()).toContain('请输入账号')
    expect(mocks.login).not.toHaveBeenCalled()
  })

  it('密码为空时提示且不发起登录', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('input[placeholder="请输入账号"]').setValue('admin')
    await wrapper.find('input[placeholder="请输入密码"]').setValue('')

    await submit(wrapper)

    expect(wrapper.find('.lg-err').text()).toContain('请输入登录密码')
    expect(mocks.login).not.toHaveBeenCalled()
  })

  it('登录成功后携带验证码参数、加载菜单、跳转首页并记住账号', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('input[placeholder="请输入账号"]').setValue('secadmin')

    await submit(wrapper)

    expect(mocks.login).toHaveBeenCalledWith('secadmin', 'Admin@123', 'captcha-key', 'ABCD')
    expect(mocks.loadMenus).toHaveBeenCalledTimes(1)
    expect(mocks.replace).toHaveBeenCalledWith('/home')
    expect(JSON.parse(localStorage.getItem(REMEMBER_ACCOUNTS_KEY) || '[]')).toEqual(['secadmin'])
  })

  it('取消“记住账号”后不写入本地缓存', async () => {
    const wrapper = await mountLogin()
    await wrapper.find('input[placeholder="请输入账号"]').setValue('admin')
    await wrapper.find('.lg-foot input[type="checkbox"]').setValue(false)

    await submit(wrapper)

    expect(mocks.replace).toHaveBeenCalledWith('/home')
    expect(localStorage.getItem(REMEMBER_ACCOUNTS_KEY)).toBeNull()
    expect(localStorage.getItem(LEGACY_REMEMBER_KEY)).toBeNull()
  })

  it('挂载时从本地缓存回填账号并可从下拉选择历史账号', async () => {
    localStorage.setItem(REMEMBER_ACCOUNTS_KEY, JSON.stringify(['auditadmin', 'secadmin']))

    const wrapper = await mountLogin()

    expect((wrapper.find('input[placeholder="请输入账号"]').element as HTMLInputElement).value).toBe('auditadmin')
    await wrapper.find('.lg-account-toggle').trigger('click')
    await flushPromises()
    const options = wrapper.findAll('.lg-account-menu li').map((item) => item.text())
    expect(options).toEqual(['auditadmin', 'secadmin'])
    await wrapper.findAll('.lg-account-menu li')[1].trigger('click')
    await flushPromises()
    expect((wrapper.find('input[placeholder="请输入账号"]').element as HTMLInputElement).value).toBe('secadmin')
  })

  it('兼容旧版本单账号本地缓存', async () => {
    localStorage.setItem(LEGACY_REMEMBER_KEY, 'secadmin')

    const wrapper = await mountLogin()

    expect((wrapper.find('input[placeholder="请输入账号"]').element as HTMLInputElement).value).toBe('secadmin')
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

  it('忘记密码提示联系管理员', async () => {
    const wrapper = await mountLogin()

    await wrapper.find('.lg-foot a').trigger('click')

    expect(mocks.alert).toHaveBeenCalled()
  })
})
