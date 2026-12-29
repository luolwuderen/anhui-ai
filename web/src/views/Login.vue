<template>
  <div id="login-screen">
    <img class="lg-scenery" :src="sceneryUrl" alt="" aria-hidden="true" />

    <!-- 品牌、登录卡片和页脚跟随 2K 宽屏等比放大；松树背景保持按视口铺底，不参与缩放 -->
    <div class="lg-brand" :style="{ zoom: screenScale }">
      <img class="lg-emblem" :src="emblemUrl" alt="安徽省财政厅徽标" />
      <!-- 仅 AI 使用高亮色，智能审核与专项债券项目保持同一主色 -->
      <h1>专项债券项目 <em>AI</em> 智能审核</h1>
    </div>

    <div class="lg-card" :style="{ zoom: screenScale * CARD_SCALE }">
      <div class="lg-illu">
        <img :src="illustrationUrl" alt="" aria-hidden="true" />
      </div>
      <div class="lg-card-in">
        <div class="lg-head">
          <div class="lg-title-row">
            <span class="lg-title-mark" aria-hidden="true"></span>
            <h2>用户登录</h2>
          </div>
        </div>
        <div class="lg-err" :class="{ show: !!errMsg }">{{ errMsg }}</div>
        <div class="lg-field">
          <label>账号</label>
          <div class="lg-input lg-account">
            <svg class="lg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="8.2" r="3.2" /><path d="M4.8 19.6c1.3-3.3 4-4.9 7.2-4.9s5.9 1.6 7.2 4.9" /></svg>
            <!-- 账号支持直接输入，也可从本地记住的账号下拉中选择 -->
            <input
              v-model.trim="form.username"
              type="text"
              placeholder="请输入账号"
              autocomplete="username"
              @focus="onAccountFocus"
              @input="onAccountInput"
              @blur="closeAccountMenu"
              @keyup.enter="submit"
            />
            <button
              class="lg-account-toggle"
              type="button"
              title="展开或收起记住的账号"
              :aria-expanded="accountMenuOpen"
              @mousedown.prevent
              @click="toggleAccountMenu"
            >
              <svg :class="{ open: accountMenuOpen }" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6" /></svg>
            </button>
            <transition name="account-menu">
              <ul v-if="accountMenuOpen" class="lg-account-menu">
                <li v-if="!filteredAccounts.length" class="lg-account-empty">暂无记住的账号</li>
                <li
                  v-for="account in filteredAccounts"
                  :key="account"
                  :class="{ active: account === form.username }"
                  @mousedown.prevent
                  @click="pickAccount(account)"
                >
                  {{ account }}
                </li>
              </ul>
            </transition>
          </div>
        </div>
        <div class="lg-field">
          <label>密码</label>
          <div class="lg-input">
            <svg class="lg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><rect x="4.6" y="10.2" width="14.8" height="9.6" rx="2.2" /><path d="M8.2 10.2V7.6a3.8 3.8 0 0 1 7.6 0v2.6" /></svg>
            <input v-model="form.password" :type="pwdVisible ? 'text' : 'password'" placeholder="请输入密码" @keyup.enter="submit" />
            <span class="lg-eye" @click="pwdVisible = !pwdVisible">{{ pwdVisible ? '隐藏' : '显示' }}</span>
          </div>
        </div>
        <div v-if="loginConfig.captchaEnabled" class="lg-field">
          <label>验证码</label>
          <div class="lg-row">
            <div class="lg-input" style="flex: 1">
              <svg class="lg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3.6 5.2 6.2v5.4c0 4 2.8 6.8 6.8 8.4 4-1.6 6.8-4.4 6.8-8.4V6.2z" /><path d="M9.2 11.9l2.1 2.1 3.6-3.7" /></svg>
              <input v-model="form.captcha" maxlength="4" placeholder="请输入右侧验证码" @keyup.enter="submit" />
            </div>
            <img class="lg-code-img" :src="captcha.image" title="点击刷新" @click="refreshCaptcha" />
          </div>
        </div>
        <button class="lg-btn" :disabled="loading" @click="submit">{{ loading ? '登录中…' : '登 录' }}</button>
        <div class="lg-foot">
          <label><input v-model="remember" type="checkbox" />记住账号</label>
          <a @click="forgetPassword">忘记密码？</a>
        </div>
      </div>
    </div>

    <div class="lg-copy" :style="{ zoom: screenScale }">
      <i class="lg-copy-line"></i>
      <span>建设单位<i class="lg-copy-sep"></i><b>安徽省财政厅</b></span>
      <i class="lg-copy-line"></i>
    </div>

    <ChangePasswordDialog ref="pwdDialog" @changed="afterPasswordChanged" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import ChangePasswordDialog from './login/ChangePasswordDialog.vue'
import sceneryUrl from '@/assets/login/login-scenery-wide.jpg'
import illustrationUrl from '@/assets/login/login-illustration.jpg'
import emblemUrl from '@/assets/login/emblem.png'
import { useUserStore } from '@/stores/user'
import {
  fetchCaptcha,
  fetchLoginConfig,
  ssoCallback,
  ssoOAuth2Callback,
  type LoginConfig
} from '@/api/auth'

// 记住账号列表存入本地缓存；保留旧版单账号 key 用于兼容历史缓存
const REMEMBER_ACCOUNTS_KEY = 'login:accounts'
const LEGACY_REMEMBER_KEY = 'login:username'
const MAX_REMEMBERED_ACCOUNTS = 8
// 登录页以 1920 宽度为设计基准，2K 等宽屏按比例放大，避免卡片和插画显得过小
const DESIGN_VIEWPORT_WIDTH = 1920
const MAX_LOGIN_SCALE = 1.5
// 登录卡片在自适应缩放基础上整体再缩小为 0.9 倍
const CARD_SCALE = 0.9
const screenScale = ref(1)

function updateScreenScale() {
  // 以页面可视宽度相对设计稿的比例计算缩放值，小屏保持原尺寸，宽屏最多放大到 1.5 倍
  const widthScale = window.innerWidth / DESIGN_VIEWPORT_WIDTH
  screenScale.value = Math.min(MAX_LOGIN_SCALE, Math.max(1, Number(widthScale.toFixed(4))))
}

const router = useRouter()
const route = useRoute()
const store = useUserStore()

const form = reactive({ username: '', password: 'Admin@123', captcha: '' })
const captcha = reactive({ key: '', image: '' })
const loginConfig = ref<LoginConfig>({
  captchaEnabled: true,
  loginMode: 'SSO_AND_LOCAL',
  ssoEnabled: true,
  ssoMock: true,
  passwordMinLength: 8,
  passwordComplexity: 'THREE_OF_FOUR'
})
const pwdVisible = ref(false)
const loading = ref(false)
const remember = ref(true)
const errMsg = ref('')
const pwdDialog = ref<any>()
const rememberedAccounts = ref<string[]>([])
const accountMenuOpen = ref(false)
const accountFilter = ref('')
let accountBlurTimer: ReturnType<typeof setTimeout> | undefined
let pendingRedirect = '/home'

const filteredAccounts = computed(() => {
  // 输入时按关键字过滤本地账号；展开下拉时展示全部已记住账号
  const keyword = accountFilter.value.trim().toLowerCase()
  if (!keyword) {
    return rememberedAccounts.value
  }
  return rememberedAccounts.value.filter((account) => account.toLowerCase().includes(keyword))
})

function normalizeAccount(value: unknown) {
  // 统一去除账号首尾空格，兼容旧缓存和异常数据
  return typeof value === 'string' ? value.trim() : ''
}

function loadRememberedAccounts() {
  // 从本地缓存读取记住的账号列表，同时兼容旧版本单账号缓存
  const result: string[] = []
  const pushAccount = (value: unknown) => {
    const account = normalizeAccount(value)
    if (account && !result.includes(account)) {
      result.push(account)
    }
  }
  try {
    const raw = localStorage.getItem(REMEMBER_ACCOUNTS_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed)) {
        parsed.forEach(pushAccount)
      }
    }
  } catch {
    // 本地缓存格式非法时忽略，后续登录成功会重新写入
  }
  pushAccount(localStorage.getItem(LEGACY_REMEMBER_KEY))
  return result.slice(0, MAX_REMEMBERED_ACCOUNTS)
}

function storeRememberedAccount(username: string) {
  // 登录成功后把当前账号插入列表首位并去重，只保留最近记住的若干账号
  const account = normalizeAccount(username)
  if (!account) {
    return
  }
  const next = [account, ...rememberedAccounts.value.filter((item) => item !== account)].slice(
    0,
    MAX_REMEMBERED_ACCOUNTS
  )
  rememberedAccounts.value = next
  localStorage.setItem(REMEMBER_ACCOUNTS_KEY, JSON.stringify(next))
}

async function refreshCaptcha() {
  if (!loginConfig.value.captchaEnabled) {
    return
  }
  try {
    const data = await fetchCaptcha()
    captcha.key = data.key
    captcha.image = data.image
    form.captcha = ''
  } catch {
    // 验证码加载失败时保持空白，登录时由服务端提示刷新
  }
}

function onAccountFocus() {
  // 聚焦时展示全部已记住账号，关闭输入过滤
  errMsg.value = ''
  accountFilter.value = ''
  accountMenuOpen.value = rememberedAccounts.value.length > 0
}

function onAccountInput() {
  // 手动输入时清除错误提示，并按输入内容过滤本地记住的账号
  errMsg.value = ''
  accountFilter.value = form.username
  accountMenuOpen.value = rememberedAccounts.value.length > 0
}

function toggleAccountMenu() {
  // 点击箭头展开/收起账号下拉
  if (accountMenuOpen.value) {
    accountMenuOpen.value = false
    return
  }
  accountFilter.value = ''
  accountMenuOpen.value = true
}

function pickAccount(account: string) {
  // 选择下拉账号后回填输入框并收起菜单
  form.username = account
  errMsg.value = ''
  accountFilter.value = ''
  accountMenuOpen.value = false
}

function closeAccountMenu() {
  // 延迟收起，保证点击下拉项时 click 事件能正常触发
  if (accountBlurTimer) {
    clearTimeout(accountBlurTimer)
  }
  accountBlurTimer = setTimeout(() => {
    accountMenuOpen.value = false
  }, 120)
}

async function submit() {
  errMsg.value = ''
  if (!form.username.trim()) {
    errMsg.value = '请输入账号'
    return
  }
  if (!form.password.trim()) {
    errMsg.value = '请输入登录密码'
    return
  }
  if (loginConfig.value.captchaEnabled && !form.captcha.trim()) {
    errMsg.value = '请输入图形验证码'
    return
  }
  loading.value = true
  try {
    const data = await store.login(
      form.username,
      form.password,
      loginConfig.value.captchaEnabled ? captcha.key : undefined,
      form.captcha
    )
    await afterLogin(data)
  } catch (e: any) {
    errMsg.value = e?.message || '登录失败，请稍后重试'
    await refreshCaptcha()
  } finally {
    loading.value = false
  }
}

async function afterLogin(data: any) {
  await store.loadMenus()
  // 登录成功后仅在勾选“记住账号”时写入本地缓存，未勾选则保持本地记录不变
  if (remember.value) {
    storeRememberedAccount(form.username || data?.user?.username || '')
  }
  pendingRedirect = (route.query.redirect as string) || '/home'
  if (data?.mustChangePassword) {
    pwdDialog.value?.open({
      forced: true,
      minLength: loginConfig.value.passwordMinLength,
      complexity: loginConfig.value.passwordComplexity
    })
    return
  }
  router.replace(pendingRedirect)
}

async function afterPasswordChanged() {
  await store.loadMenus()
  router.replace(pendingRedirect || '/home')
}

function forgetPassword() {
  ElMessageBox.alert(
    '请联系系统管理员重置登录密码，或致电技术支持 0551-12345678（工作日 8:30–17:30）。',
    '忘记密码',
    { confirmButtonText: '知道了' }
  )
}

async function consumeTicket() {
  const error = route.query.error as string
  if (error) {
    errMsg.value = (route.query.error_description as string) || '统一身份认证未通过'
    return
  }
  const ticket = route.query.ticket as string
  const code = route.query.code as string
  if (!ticket && !code) {
    return
  }
  try {
    const data = ticket
      ? await ssoCallback(ticket)
      : await ssoOAuth2Callback(code, (route.query.state as string) || '')
    store.applyLogin(data)
    await afterLogin(data)
  } catch (e: any) {
    errMsg.value = e?.message || '统一身份认证登录失败'
  }
}

onMounted(async () => {
  // 初始化 2K 宽屏缩放并监听窗口尺寸变化
  updateScreenScale()
  window.addEventListener('resize', updateScreenScale)
  // 从本地缓存加载记住的账号，并默认回填最近一次成功登录的账号
  rememberedAccounts.value = loadRememberedAccounts()
  if (!form.username.trim() && rememberedAccounts.value.length > 0) {
    form.username = rememberedAccounts.value[0]
  }
  try {
    loginConfig.value = await fetchLoginConfig()
  } catch {
    // 使用默认策略渲染登录页
  }
  await refreshCaptcha()
  await consumeTicket()
})

onBeforeUnmount(() => {
  // 离开登录页时移除缩放监听并清理下拉收起定时器
  window.removeEventListener('resize', updateScreenScale)
  if (accountBlurTimer) {
    clearTimeout(accountBlurTimer)
  }
})
</script>

<style scoped>
#login-screen {
  --lg-blue: #1680c2;
  --lg-blue-deep: #0d3d6b;
  --lg-text: #243445;
  --lg-muted: #748494;
  position: fixed;
  inset: 0;
  z-index: 900;
  overflow: auto;
  background:
    radial-gradient(1100px 700px at 78% 46%, rgba(255, 255, 255, 0.5), transparent 68%),
    linear-gradient(180deg, #9ccde5 0%, #c4dfed 17%, #e2eff5 36%, #f1f7fa 62%, #f6fafb 100%);
  font-family: "PingFang SC", "Microsoft YaHei", "Helvetica Neue", Arial, sans-serif;
}

/* ===== 整屏松树山水背景 ===== */
.lg-scenery {
  position: absolute;
  inset: 0;
  /* 宽屏延展图铺满视口：松树高度约占屏幕下方 3/4，右下延展远山承接登录卡片底部 */
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: left bottom;
  z-index: 0;
  pointer-events: none;
  user-select: none;
}

/* ===== 顶部品牌 ===== */
.lg-brand {
  position: absolute;
  left: clamp(30px, 2vw, 44px);
  top: clamp(20px, 2.7vh, 30px);
  z-index: 3;
  display: flex;
  align-items: center;
  gap: 16px;
  user-select: none;
}
.lg-emblem {
  width: 48px;
  height: 53px;
  object-fit: contain;
  flex: none;
  filter: drop-shadow(0 3px 8px rgba(21, 84, 120, 0.18));
}
.lg-brand h1 {
  margin: 0;
  font-size: clamp(22px, 1.79vw, 34px);
  line-height: 1.2;
  font-weight: 800;
  letter-spacing: 1.5px;
  color: var(--lg-blue-deep);
  white-space: nowrap;
  text-shadow: 0 1px 0 rgba(255, 255, 255, 0.35);
}
.lg-brand h1 em {
  font-style: normal;
  color: #176fa9;
}

/* ===== 登录卡 ===== */
.lg-card {
  position: absolute;
  right: 5.2%;
  top: 50%;
  transform: translateY(-50%);
  z-index: 2;
  display: flex;
  /* 收窄卡片总宽并加大纵向留白，让整体比例更修长、右侧表单区域保持紧凑 */
  width: 640px;
  border-radius: 18px;
  overflow: hidden;
  background: #fff;
  border: 1px solid rgba(255, 255, 255, 0.7);
  box-shadow: 0 22px 54px rgba(31, 84, 120, 0.19);
}

/* 左侧插画：适度收窄蓝色插画区，保持与右侧表单的均衡比例 */
.lg-illu {
  position: relative;
  flex: 0 0 256px;
  width: 256px;
  overflow: hidden;
  /* 背景色贴近插画上下边缘底色，减少等比缩放留白处的色差 */
  background: linear-gradient(180deg, #4db1e2 0%, #3a9cd3 52%, #308fc3 100%);
}
.lg-illu img {
  width: 100%;
  height: 100%;
  /* 按比例完整缩放插画，不裁剪内容，上下留白由蓝色背景衔接 */
  object-fit: contain;
  object-position: center;
  display: block;
  /* 上下边缘轻微渐隐，让插画底色与蓝色面板自然过渡 */
  -webkit-mask-image: linear-gradient(180deg, transparent 0%, #000 9%, #000 91%, transparent 100%);
  mask-image: linear-gradient(180deg, transparent 0%, #000 9%, #000 91%, transparent 100%);
}

/* 右侧表单 */
.lg-card-in {
  flex: 1;
  min-width: 0;
  /* 收窄表单区左右内边距，同时加大上下内边距拉高卡片整体高度 */
  padding: 34px 34px 30px;
  display: flex;
  flex-direction: column;
}
.lg-head {
  margin-bottom: 2px;
}
.lg-title-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.lg-title-mark {
  width: 6px;
  height: 26px;
  border-radius: 3px;
  background: linear-gradient(180deg, #2fa0d8, #127cbb);
}
.lg-title-row h2 {
  margin: 0;
  font-size: 27px;
  line-height: 1.25;
  font-weight: 800;
  letter-spacing: 2px;
  color: #0e3f6c;
}

.lg-err {
  min-height: 20px;
  margin-top: 2px;
  font-size: 13px;
  line-height: 20px;
  color: #d94848;
  opacity: 0;
  transition: opacity 0.15s;
}
.lg-err.show {
  opacity: 1;
}

.lg-field {
  margin-top: 16px;
}
.lg-field label {
  display: block;
  margin-bottom: 9px;
  font-size: 14px;
  line-height: 1.2;
  color: #6a7c8e;
  letter-spacing: 1px;
}
.lg-input {
  position: relative;
  display: flex;
  align-items: center;
}
.lg-ic {
  position: absolute;
  left: 16px;
  width: 20px;
  height: 20px;
  color: #9aaabe;
  pointer-events: none;
}
.lg-input input {
  width: 100%;
  height: 52px;
  padding: 0 44px 0 44px;
  border: 1px solid #dce7f0;
  border-radius: 10px;
  background: #f2f9ff;
  color: #1f2d3d;
  font-size: 17px;
  outline: none;
  transition: border-color 0.18s, background 0.18s, box-shadow 0.18s;
  box-sizing: border-box;
}
.lg-input input::placeholder {
  color: #a9b8c6;
  font-size: 15.5px;
}
.lg-input input:focus {
  border-color: #2b97d4;
  background: #fff;
  box-shadow: 0 0 0 3px rgba(43, 151, 212, 0.13);
}
/* 账号输入框右侧下拉按钮与历史账号列表 */
.lg-account-toggle {
  position: absolute;
  top: 0;
  right: 4px;
  width: 34px;
  height: 100%;
  padding: 0;
  border: none;
  background: transparent;
  color: #8497ab;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.lg-account-toggle:hover {
  color: var(--lg-blue);
}
.lg-account-toggle svg {
  width: 16px;
  height: 16px;
  transition: transform 0.18s ease;
}
.lg-account-toggle svg.open {
  transform: rotate(180deg);
}
.lg-account-menu {
  position: absolute;
  top: calc(100% + 6px);
  left: 0;
  right: 0;
  z-index: 20;
  margin: 0;
  padding: 5px;
  list-style: none;
  max-height: 178px;
  overflow-y: auto;
  border: 1px solid #dce7f0;
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 10px 24px rgba(31, 84, 120, 0.16);
}
.lg-account-menu li {
  padding: 9px 12px;
  border-radius: 7px;
  font-size: 14px;
  color: #33475b;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}
.lg-account-menu li:hover,
.lg-account-menu li.active {
  background: #eaf5fd;
  color: #1479b8;
}
.lg-account-menu li.lg-account-empty {
  color: #9aa9b7;
  cursor: default;
}
.lg-account-menu li.lg-account-empty:hover {
  background: transparent;
  color: #9aa9b7;
}
.account-menu-enter-active,
.account-menu-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.account-menu-enter-from,
.account-menu-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}
.lg-eye {
  position: absolute;
  right: 18px;
  font-size: 15px;
  color: #8497a8;
  cursor: pointer;
  user-select: none;
  padding: 4px 2px;
}
.lg-eye:hover {
  color: var(--lg-blue);
}

.lg-row {
  display: flex;
  gap: 16px;
  align-items: stretch;
}
.lg-row .lg-input input {
  padding-right: 14px;
}
.lg-code-img {
  width: 124px;
  height: 52px;
  flex: none;
  border-radius: 10px;
  border: 1px solid #dce7f0;
  cursor: pointer;
  object-fit: contain;
  padding: 3px 6px;
  box-sizing: border-box;
  background: #f2f9ff;
  transition: border-color 0.18s, box-shadow 0.18s;
}
.lg-code-img:hover {
  border-color: #2b97d4;
  box-shadow: 0 0 0 3px rgba(43, 151, 212, 0.12);
}

.lg-btn {
  margin-top: 22px;
  width: 100%;
  height: 61px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(90deg, #2f9fd7 0%, #1a8ccb 52%, #127cbb 100%);
  color: #fff;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 12px;
  text-indent: 12px;
  cursor: pointer;
  box-shadow: 0 12px 24px rgba(18, 124, 187, 0.28);
  transition: transform 0.15s, box-shadow 0.15s, filter 0.15s;
}
.lg-btn:hover:not(:disabled) {
  filter: brightness(1.04);
  box-shadow: 0 14px 28px rgba(18, 124, 187, 0.34);
  transform: translateY(-1px);
}
.lg-btn:active:not(:disabled) {
  transform: translateY(0);
}
.lg-btn:disabled {
  opacity: 0.7;
  cursor: not-allowed;
}

.lg-foot {
  margin-top: 36px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 15.5px;
  color: #758696;
}
.lg-foot label {
  display: flex;
  align-items: center;
  gap: 9px;
  cursor: pointer;
  user-select: none;
}
.lg-foot input[type="checkbox"] {
  width: 17px;
  height: 17px;
  margin: 0;
  accent-color: var(--lg-blue);
  cursor: pointer;
}
.lg-foot a {
  color: #2c7da9;
  cursor: pointer;
  text-decoration: none;
}
.lg-foot a:hover {
  color: #166895;
  text-decoration: underline;
}

/* ===== 底部建设单位 ===== */
.lg-copy {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 16px;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 20px;
  font-size: 19px;
  letter-spacing: 3px;
  color: #6e8496;
  pointer-events: none;
}
.lg-copy-sep {
  display: inline-block;
  width: 1px;
  height: 16px;
  margin: 0 14px;
  vertical-align: -2px;
  background: rgba(110, 132, 150, 0.45);
}
.lg-copy b {
  margin-left: 0;
  font-weight: 700;
  color: #33556e;
}
.lg-copy-line {
  display: block;
  width: 52px;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(110, 132, 150, 0.45));
}
.lg-copy-line:last-child {
  background: linear-gradient(90deg, rgba(110, 132, 150, 0.45), transparent);
}

/* ===== 响应式 ===== */
@media (max-width: 1180px) {
  .lg-card {
    width: 400px;
    right: 4%;
    min-height: 0;
  }
  .lg-illu {
    display: none;
  }
  .lg-card-in {
    padding: 28px 30px 24px;
  }
}

@media (max-height: 720px) and (min-width: 861px) {
  .lg-card {
    height: auto;
    min-height: 0;
    max-height: calc(100vh - 32px);
    overflow-y: auto;
  }
  .lg-card-in {
    padding: 24px 32px 20px;
  }
  .lg-title-row h2 {
    font-size: 24px;
  }
  .lg-title-mark {
    height: 22px;
  }
  .lg-field {
    margin-top: 10px;
  }
  .lg-input input {
    height: 46px;
  }
  .lg-code-img {
    height: 43px;
    width: 108px;
  }
  .lg-btn {
    height: 46px;
    margin-top: 13px;
    font-size: 17px;
    letter-spacing: 8px;
    text-indent: 8px;
  }
  .lg-foot {
    margin-top: 16px;
    padding-top: 0;
    font-size: 13.5px;
  }
  .lg-foot input[type="checkbox"] {
    width: 15px;
    height: 15px;
  }
}

/* 窄屏：纵向文档流，品牌在上、卡片居中、页脚在下 */
@media (max-width: 860px) {
  #login-screen {
    display: flex;
    flex-direction: column;
    align-items: center;
    overflow-y: auto;
  }
  .lg-scenery {
    display: none;
  }
  .lg-brand {
    position: relative;
    left: auto;
    top: auto;
    margin: 34px 20px 22px;
    justify-content: center;
    text-align: center;
  }
  .lg-emblem {
    width: 40px;
    height: 44px;
  }
  .lg-brand h1 {
    font-size: 24px;
    letter-spacing: 1px;
    white-space: normal;
  }
  .lg-card {
    position: relative;
    top: auto;
    right: auto;
    transform: none;
    width: min(440px, calc(100vw - 32px));
    height: auto;
    min-height: 0;
    margin: 0 0 24px;
  }
  .lg-card-in {
    padding: 28px 26px 24px;
  }
  .lg-title-row h2 {
    font-size: 24px;
  }
  .lg-copy {
    position: relative;
    left: auto;
    right: auto;
    bottom: auto;
    margin-top: auto;
    padding: 6px 16px 26px;
  }
}

@media (max-width: 420px) {
  .lg-brand {
    gap: 10px;
  }
  .lg-brand h1 {
    font-size: 20px;
  }
  .lg-card-in {
    padding: 24px 20px 20px;
  }
  .lg-row {
    gap: 10px;
  }
  .lg-code-img {
    width: 104px;
  }
  .lg-copy-line {
    width: 28px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .lg-btn,
  .lg-input input,
  .lg-code-img {
    transition: none;
  }
}
</style>
