<template>
  <div id="login-screen">
    <img class="lg-scenery" :src="sceneryUrl" alt="" aria-hidden="true" />

    <div class="lg-brand">
      <img class="lg-emblem" :src="emblemUrl" alt="安徽省财政厅徽标" />
      <h1>专项债券项目 <em>AI 智能审核</em></h1>
    </div>

    <div class="lg-card">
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
          <div class="lg-input">
            <svg class="lg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="8.2" r="3.2" /><path d="M4.8 19.6c1.3-3.3 4-4.9 7.2-4.9s5.9 1.6 7.2 4.9" /></svg>
            <select v-model="form.username" @change="onAccountChange">
              <option v-for="account in accounts" :key="account" :value="account">{{ account }}</option>
            </select>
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

    <div class="lg-copy">
      <i class="lg-copy-line"></i>
      <span>建设单位<b>安徽省财政厅</b></span>
      <i class="lg-copy-line"></i>
    </div>

    <ChangePasswordDialog ref="pwdDialog" @changed="afterPasswordChanged" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import ChangePasswordDialog from './login/ChangePasswordDialog.vue'
import sceneryUrl from '@/assets/login/login-scenery.jpg'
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

const REMEMBER_KEY = 'login:username'
const accounts = ['admin', 'secadmin', 'auditadmin', 'bizuser']

const router = useRouter()
const route = useRoute()
const store = useUserStore()

const form = reactive({ username: 'admin', password: 'Admin@123', captcha: '' })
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
let pendingRedirect = '/home'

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

function onAccountChange() {
  errMsg.value = ''
}

async function submit() {
  errMsg.value = ''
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
  if (remember.value) {
    localStorage.setItem(REMEMBER_KEY, form.username)
  } else {
    localStorage.removeItem(REMEMBER_KEY)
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
  const saved = localStorage.getItem(REMEMBER_KEY)
  if (saved && accounts.includes(saved)) {
    form.username = saved
  }
  try {
    loginConfig.value = await fetchLoginConfig()
  } catch {
    // 使用默认策略渲染登录页
  }
  await refreshCaptcha()
  await consumeTicket()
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

/* ===== 左侧山水背景 ===== */
.lg-scenery {
  position: absolute;
  left: 0;
  bottom: 2.4vh;
  height: 84vh;
  max-height: 800px;
  width: auto;
  z-index: 0;
  pointer-events: none;
  user-select: none;
  -webkit-mask-image: linear-gradient(90deg, #000 52%, rgba(0, 0, 0, 0.55) 78%, transparent 97%);
  mask-image: linear-gradient(90deg, #000 52%, rgba(0, 0, 0, 0.55) 78%, transparent 97%);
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
  font-size: clamp(24px, 2.05vw, 38px);
  line-height: 1.2;
  font-weight: 800;
  letter-spacing: 2px;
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
  right: 5.52%;
  top: 50%;
  transform: translateY(-50%);
  z-index: 2;
  display: flex;
  width: 780px;
  border-radius: 18px;
  overflow: hidden;
  background: #fff;
  border: 1px solid rgba(255, 255, 255, 0.7);
  box-shadow: 0 22px 54px rgba(31, 84, 120, 0.19);
}

/* 左侧插画 */
.lg-illu {
  position: relative;
  flex: 0 0 330px;
  width: 330px;
  overflow: hidden;
  background: linear-gradient(160deg, #43a7da 0%, #2b93cf 55%, #1f83c4 100%);
}
.lg-illu img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

/* 右侧表单 */
.lg-card-in {
  flex: 1;
  min-width: 0;
  padding: 28px 38px 24px;
  display: flex;
  flex-direction: column;
}
.lg-head {
  margin-bottom: 2px;
}
.lg-title-row {
  display: flex;
  align-items: center;
  gap: 11px;
}
.lg-title-mark {
  width: 5px;
  height: 24px;
  border-radius: 4px;
  background: linear-gradient(180deg, #2fa0d8, #127cbb);
}
.lg-title-row h2 {
  margin: 0;
  font-size: 26px;
  line-height: 1.25;
  font-weight: 800;
  letter-spacing: 2px;
  color: #0e3f6c;
}

.lg-err {
  min-height: 20px;
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 20px;
  color: #d94848;
  opacity: 0;
  transition: opacity 0.15s;
}
.lg-err.show {
  opacity: 1;
}

.lg-field {
  margin-top: 12px;
}
.lg-field label {
  display: block;
  margin-bottom: 8px;
  font-size: 14px;
  line-height: 1.2;
  color: #667789;
  letter-spacing: 1px;
}
.lg-input {
  position: relative;
  display: flex;
  align-items: center;
}
.lg-ic {
  position: absolute;
  left: 15px;
  width: 18px;
  height: 18px;
  color: #9aaabe;
  pointer-events: none;
}
.lg-input input,
.lg-input select {
  width: 100%;
  height: 47px;
  padding: 0 42px 0 42px;
  border: 1px solid #dce7f0;
  border-radius: 10px;
  background: #f2f9ff;
  color: #1f2d3d;
  font-size: 15px;
  outline: none;
  transition: border-color 0.18s, background 0.18s, box-shadow 0.18s;
  box-sizing: border-box;
}
.lg-input input::placeholder {
  color: #a9b8c6;
  font-size: 14px;
}
.lg-input input:focus,
.lg-input select:focus {
  border-color: #2b97d4;
  background: #fff;
  box-shadow: 0 0 0 3px rgba(43, 151, 212, 0.13);
}
.lg-input select {
  appearance: none;
  -webkit-appearance: none;
  cursor: pointer;
  padding-right: 40px;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='%238499ab' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 16px center;
}
.lg-eye {
  position: absolute;
  right: 16px;
  font-size: 14px;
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
  gap: 14px;
  align-items: stretch;
}
.lg-row .lg-input input {
  padding-right: 14px;
}
.lg-code-img {
  width: 118px;
  height: 47px;
  flex: none;
  border-radius: 11px;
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
  margin-top: 18px;
  width: 100%;
  height: 50px;
  border: none;
  border-radius: 11px;
  background: linear-gradient(90deg, #2f9fd7 0%, #1a8ccb 52%, #127cbb 100%);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 10px;
  text-indent: 10px;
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
  margin-top: 22px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  color: #758696;
}
.lg-foot label {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  user-select: none;
}
.lg-foot input[type="checkbox"] {
  width: 16px;
  height: 16px;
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
  bottom: 20px;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 18px;
  font-size: 14px;
  letter-spacing: 1px;
  color: #6e8496;
  pointer-events: none;
}
.lg-copy b {
  margin-left: 10px;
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
    width: 420px;
    right: 4%;
  }
  .lg-illu {
    display: none;
  }
  .lg-card-in {
    padding: 26px 34px 22px;
  }
}

@media (max-height: 720px) and (min-width: 861px) {
  .lg-card {
    height: auto;
    max-height: calc(100vh - 32px);
    overflow-y: auto;
  }
  .lg-field {
    margin-top: 10px;
  }
  .lg-input input,
  .lg-input select {
    height: 46px;
  }
  .lg-code-img {
    height: 46px;
  }
  .lg-btn {
    height: 48px;
    margin-top: 14px;
  }
  .lg-foot {
    margin-top: 16px;
  }
  .lg-scenery {
    height: 76vh;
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
  .lg-input select,
  .lg-code-img {
    transition: none;
  }
}
</style>
