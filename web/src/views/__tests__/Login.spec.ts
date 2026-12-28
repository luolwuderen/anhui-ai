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

  it('忘记密码提示联系管理员', async () => {
    const wrapper = await mountLogin()

    await wrapper.find('.lg-foot a').trigger('click')

    expect(mocks.alert).toHaveBeenCalled()
  })
})
