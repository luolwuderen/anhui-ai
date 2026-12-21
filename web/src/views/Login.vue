<template>
  <div id="login-screen">
    <LoginHero />
    <div class="lg-veil"></div>

    <div class="lg-brand">
      <div class="lg-brand-hd">
        <div class="lg-mark">
          <svg viewBox="0 0 44 44" fill="none" stroke="#E4F2FF" stroke-width="1.35" stroke-linejoin="round" stroke-linecap="round">
            <path d="M22 4.6 38.2 13.4" />
            <path d="M22 4.6 5.8 13.4" />
            <path d="M7.2 15.4h29.6" />
            <path d="M12.4 18.8v13.6M18.6 18.8v13.6M24.8 18.8v13.6M31 18.8v13.6" />
            <path d="M9.4 33.2h25.2" />
            <path d="M6.2 37.4h31.6" />
          </svg>
        </div>
        <div class="lg-kicker">政府债务 · 智能审核平台</div>
      </div>
      <h1>专项债券项目<em>AI 智能审核</em></h1>
    </div>
    <div id="lg-hint-node"><span class="d"></span>鼠标移入环上图标，查看系统 6 项核心能力</div>

    <div class="lg-card">
      <div class="lg-card-in">
        <div class="lg-head">
          <div class="lg-title-row">
            <span class="lg-title-mark" aria-hidden="true"></span>
            <h2>用户登录</h2>
          </div>
          <div class="lg-sub"><i aria-hidden="true"></i>SECURE ACCESS · 安全认证通道</div>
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
        <div class="lg-sso"><a @click="openSso">统一身份认证登录</a></div>
        <div class="lg-foot">
          <label><input v-model="remember" type="checkbox" />记住账号</label>
          <a @click="forgetPassword">忘记密码？</a>
        </div>
        <div class="lg-util">
          <a @click="openUtil('plugin')"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3.8v10.4" /><path d="M8.2 10.6 12 14.4l3.8-3.8" /><path d="M4.6 17.2v1.6a1.8 1.8 0 0 0 1.8 1.8h11.2a1.8 1.8 0 0 0 1.8-1.8v-1.6" /></svg>插件下载</a>
          <a @click="openUtil('help')"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M5.4 4.2h9.2l4 4v11.6H5.4z" /><path d="M14.2 4.2v4.2h4.2" /><path d="M8.6 12.4h6" /><path d="M8.6 15.8h4.2" /></svg>操作说明</a>
        </div>
      </div>
    </div>

    <div class="lg-copy">© 2026 <b>安徽省财政厅</b>　|　政府债务管理 · 专项债券项目AI智能审核（智能体）　|　技术支持 0551-12345678（工作日 8:30–17:30）　|　建议使用 Chrome / Edge 浏览器</div>

    <div v-if="pluginVisible" class="modal-mask" style="z-index: 930">
      <div class="modal" style="width: 640px">
        <div class="modal-head"><span>插件下载</span><span class="x" @click="pluginVisible = false">✕</span></div>
        <div class="modal-body">
          <div class="dl-tip">首次使用前请安装下列客户端插件；已安装可忽略。下载后双击安装，安装完成后刷新浏览器。</div>
          <table class="dl-table">
            <thead>
              <tr><th style="width: 30%">插件名称</th><th style="width: 38%">用途</th><th style="width: 12%">版本</th><th style="width: 12%">大小</th><th style="width: 8%">操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="plugin in plugins" :key="plugin.code">
                <td><b>{{ plugin.name }}</b></td>
                <td>{{ plugin.purpose }}</td>
                <td>{{ plugin.version }}</td>
                <td>{{ sizeText(plugin.fileSize) }}</td>
                <td><a :href="`/api/auth/plugins/${plugin.code}/download`">下载</a></td>
              </tr>
              <tr v-if="!plugins.length"><td colspan="5" class="dl-empty">插件清单加载中…</td></tr>
            </tbody>
          </table>
          <div class="dl-note">安装包已通过国密算法签名校验；如遇安装失败，请先退出杀毒软件或以管理员身份运行，仍未解决可致电技术支持 0551-12345678。</div>
        </div>
        <div class="modal-foot"><button class="btn ghost small" @click="pluginVisible = false">关闭</button></div>
      </div>
    </div>

    <div v-if="helpVisible" class="modal-mask" style="z-index: 930">
      <div class="modal" style="width: 560px">
        <div class="modal-head"><span>操作说明</span><span class="x" @click="helpVisible = false">✕</span></div>
        <div class="modal-body">
          <ol class="dl-steps">
            <li><b>登录</b>：本地账号登录或统一身份认证登录，首次登录按策略强制修改口令。</li>
            <li><b>任务配置</b>：新建审核任务，导入待审核项目并挂接评审规则。</li>
            <li><b>任务执行</b>：启动任务执行，支持终止、重跑与执行记录查看。</li>
            <li><b>人工复核</b>：对 AI 辅审结果逐项确认，调整结论并填写确认意见。</li>
            <li><b>报告查看</b>：生成、下载、归档项目审核报告，支持典型案例标记。</li>
          </ol>
          <div class="dl-note">
            服务热线 0551-12345678（工作日 8:30–17:30）；服务范围：登录异常、账号锁定、插件安装、权限申请、数据同步异常。<br />
            来电请提供：单位名称、登录账号、联系电话与问题截图。
          </div>
        </div>
        <div class="modal-foot"><button class="btn ghost small" @click="helpVisible = false">关闭</button></div>
      </div>
    </div>

    <div v-if="ssoVisible" class="modal-mask" style="z-index: 940">
      <div class="modal" style="width: 420px">
        <div class="modal-head"><span>统一身份认证</span><span class="x" @click="ssoVisible = false">✕</span></div>
        <div class="modal-body">
          <div class="dl-tip">
            {{ loginConfig.ssoMock ? '当前为演示模式：选择任一统一身份账号，系统将签发一次性票据并免密登录。' : '认证通过后携带票据免密回跳业务系统并自动登录。' }}
          </div>
          <div class="sso-accounts">
            <label v-for="account in ssoAccounts" :key="account.value" :class="{ on: ssoAccount === account.value }">
              <input v-model="ssoAccount" type="radio" :value="account.value" />
              <span>{{ account.label }}</span>
              <em>{{ account.value }}</em>
            </label>
          </div>
          <div class="dl-note">票据采用 SM4 加密、SM3 签名，一次性使用且 120 秒内有效。</div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost small" @click="ssoVisible = false">返回本地登录</button>
          <button class="btn primary small" :disabled="ssoLoading" @click="ssoLogin">
            {{ ssoLoading ? '认证中…' : '登 录' }}
          </button>
        </div>
      </div>
    </div>

    <ChangePasswordDialog ref="pwdDialog" @changed="afterPasswordChanged" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import LoginHero from './login/LoginHero.vue'
import ChangePasswordDialog from './login/ChangePasswordDialog.vue'
import { useUserStore } from '@/stores/user'
import {
  createMockTicket,
  fetchCaptcha,
  fetchLoginConfig,
  fetchPlugins,
  fetchSsoAuthorize,
  ssoCallback,
  ssoOAuth2Callback,
  type LoginConfig
} from '@/api/auth'

const REMEMBER_KEY = 'login:username'
const accounts = ['admin', 'secadmin', 'auditadmin', 'bizuser']
const ssoAccounts = [
  { value: 'admin', label: '系统管理员' },
  { value: 'secadmin', label: '安全管理员' },
  { value: 'auditadmin', label: '审计管理员' },
  { value: 'bizuser', label: '财政业务人员' }
]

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
const pluginVisible = ref(false)
const helpVisible = ref(false)
const ssoVisible = ref(false)
const ssoLoading = ref(false)
const ssoAccount = ref('admin')
const plugins = ref<any[]>([])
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

async function openPlugins() {
  pluginVisible.value = true
  try {
    plugins.value = await fetchPlugins()
  } catch {
    plugins.value = []
  }
}

function openHelp() {
  helpVisible.value = true
}

async function openSso() {
  errMsg.value = ''
  try {
    const info = await fetchSsoAuthorize()
    if (info.mode === 'MOCK') {
      ssoVisible.value = true
    } else if (info.authorizeUrl) {
      window.location.href = info.authorizeUrl
    } else {
      errMsg.value = '未配置统一身份认证地址，请联系管理员'
    }
  } catch (e: any) {
    errMsg.value = e?.message || '统一身份认证不可用'
  }
}

async function ssoLogin() {
  ssoLoading.value = true
  try {
    const { ticket } = await createMockTicket(ssoAccount.value)
    const data = await ssoCallback(ticket)
    store.applyLogin(data)
    ssoVisible.value = false
    await afterLogin(data)
  } catch (e: any) {
    ssoVisible.value = false
    errMsg.value = e?.message || '统一身份认证失败'
  } finally {
    ssoLoading.value = false
  }
}

function openUtil(kind: 'plugin' | 'help') {
  if (kind === 'plugin') {
    openPlugins()
  } else {
    openHelp()
  }
}

function sizeText(size?: number) {
  if (!size) {
    return '—'
  }
  const mb = size / 1024 / 1024
  return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.max(1, Math.round(size / 1024))} KB`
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
  --lg-cyan: #6fd6ff;
  --lg-line: rgba(133, 201, 244, 0.18);
  --lg-text: #e9f6ff;
  --lg-muted: #93b3cd;
  position: fixed;
  inset: 0;
  z-index: 900;
  background:
    radial-gradient(1200px 720px at 76% 42%, rgba(20, 92, 146, 0.34), transparent 62%),
    #04182e;
  overflow: hidden;
}
.lg-bg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  z-index: 0;
  pointer-events: none;
}
.lg-veil {
  position: absolute;
  inset: 0;
  z-index: 1;
  pointer-events: none;
  background:
    linear-gradient(100deg, rgba(4, 24, 42, 0.72) 0%, rgba(4, 24, 42, 0.34) 14%, rgba(4, 24, 42, 0.06) 26%, rgba(4, 24, 42, 0) 36%),
    linear-gradient(180deg, rgba(4, 24, 42, 0.42) 0%, rgba(4, 24, 42, 0) 22%, rgba(4, 24, 42, 0) 76%, rgba(4, 24, 42, 0.4) 100%);
}
/* 科技网格：向登录卡所在的右侧汇聚，缓慢漂移 */
.lg-veil::before {
  content: '';
  position: absolute;
  inset: -80px;
  background-image:
    linear-gradient(rgba(111, 214, 255, 0.055) 1px, transparent 1px),
    linear-gradient(90deg, rgba(111, 214, 255, 0.055) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(ellipse 66% 62% at 72% 48%, #000 0%, rgba(0, 0, 0, 0.5) 46%, transparent 76%);
  mask-image: radial-gradient(ellipse 66% 62% at 72% 48%, #000 0%, rgba(0, 0, 0, 0.5) 46%, transparent 76%);
  animation: lgGridDrift 30s linear infinite;
}
/* 顶部扫描光带，增加屏幕感但不干扰阅读 */
.lg-veil::after {
  content: '';
  position: absolute;
  left: -30%;
  right: -30%;
  top: 0;
  height: 42%;
  background: linear-gradient(180deg, rgba(96, 196, 245, 0.075), transparent);
  transform: skewY(-4deg);
  transform-origin: top left;
  animation: lgSweep 9s ease-in-out infinite;
}
@keyframes lgGridDrift {
  from { background-position: 0 0, 0 0; }
  to { background-position: 46px 46px, 46px 46px; }
}
@keyframes lgSweep {
  0%, 58% { opacity: 0; transform: translateY(-24%) skewY(-4deg); }
  72% { opacity: 1; }
  100% { opacity: 0; transform: translateY(130%) skewY(-4deg); }
}
.lg-brand {
  position: absolute;
  left: 5.6%;
  top: 10.2%;
  z-index: 3;
  width: 330px;
  max-width: 330px;
  animation: lgBrandIn 0.85s cubic-bezier(0.22, 0.8, 0.32, 1) both;
}
@keyframes lgBrandIn {
  from { opacity: 0; transform: translateX(-18px); }
  to { opacity: 1; transform: translateX(0); }
}
.lg-brand::before {
  content: '';
  position: absolute;
  left: -160px;
  top: -150px;
  width: 660px;
  height: 480px;
  z-index: -1;
  pointer-events: none;
  background: radial-gradient(closest-side, rgba(3, 20, 36, 0.6), rgba(3, 20, 36, 0.24) 62%, rgba(3, 20, 36, 0) 100%);
}
.lg-brand-hd {
  display: flex;
  align-items: center;
  gap: 15px;
  margin-bottom: 26px;
}
.lg-mark {
  width: 50px;
  height: 50px;
  flex: none;
}
.lg-mark svg {
  width: 50px;
  height: 50px;
  display: block;
}
.lg-brand h1 {
  margin: 0;
  font-size: 41px;
  line-height: 1.3;
  font-weight: 700;
  letter-spacing: 3px;
  color: #fff;
  text-shadow: 0 6px 28px rgba(0, 30, 60, 0.58);
}
.lg-brand h1 em {
  display: block;
  font-style: normal;
  color: #bfe4ff;
  letter-spacing: 4px;
  text-shadow: 0 0 34px rgba(90, 180, 240, 0.44);
}
.lg-kicker {
  position: relative;
  margin: 0;
  font-size: 13px;
  letter-spacing: 2.6px;
  color: rgba(190, 222, 246, 0.88);
  white-space: nowrap;
}
.lg-kicker::after {
  content: '';
  display: inline-block;
  vertical-align: middle;
  width: 42px;
  height: 1px;
  margin-left: 14px;
  background: linear-gradient(90deg, rgba(111, 214, 255, 0.8), transparent);
}
#lg-hint-node {
  position: absolute;
  left: 0;
  width: 81%;
  bottom: 72px;
  z-index: 3;
  text-align: center;
  font-size: 12px;
  color: rgba(210, 235, 252, 0.8);
  letter-spacing: 1px;
  pointer-events: none;
}
#lg-hint-node .d {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #ffd79e;
  margin-right: 8px;
  vertical-align: 1px;
  box-shadow: 0 0 0 4px rgba(255, 215, 158, 0.16);
  animation: lgHintBlink 2.2s ease-in-out infinite;
}
@keyframes lgHintBlink {
  0%,
  100% {
    opacity: 0.4;
    transform: scale(0.9);
  }
  50% {
    opacity: 1;
    transform: scale(1);
  }
}
.lg-card {
  --card-x: 0%;
  --card-scale: 1;
  position: absolute;
  right: 5%;
  top: 50%;
  transform: translateX(var(--card-x)) translateY(-50%) scale(var(--card-scale));
  z-index: 4;
  width: 414px;
  border-radius: 14px;
  border: 1px solid rgba(126, 203, 247, 0.22);
  background:
    linear-gradient(158deg, rgba(14, 44, 72, 0.86) 0%, rgba(7, 26, 45, 0.92) 54%, rgba(5, 20, 37, 0.95) 100%);
  box-shadow:
    0 36px 90px rgba(1, 10, 22, 0.62),
    0 10px 30px rgba(0, 0, 0, 0.32),
    inset 0 1px 0 rgba(207, 239, 255, 0.1);
  -webkit-backdrop-filter: blur(20px) saturate(145%);
  backdrop-filter: blur(20px) saturate(145%);
  overflow: hidden;
  animation: lgCardIn 0.8s 0.08s cubic-bezier(0.22, 0.8, 0.32, 1) both;
}
@keyframes lgCardIn {
  from {
    opacity: 0;
    transform: translateX(var(--card-x)) translateY(calc(-50% + 22px)) scale(var(--card-scale));
  }
  to {
    opacity: 1;
    transform: translateX(var(--card-x)) translateY(-50%) scale(var(--card-scale));
  }
}
/* 顶部青色高光线 */
.lg-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 14%;
  right: 14%;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(125, 219, 255, 0.9), transparent);
  box-shadow: 0 0 14px rgba(83, 197, 255, 0.75);
  pointer-events: none;
}
/* 角落 HUD 光弧 */
.lg-card::after {
  content: '';
  position: absolute;
  right: -58px;
  top: -58px;
  width: 170px;
  height: 170px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(64, 175, 235, 0.16), transparent 68%);
  pointer-events: none;
}
.lg-card-in {
  position: relative;
  z-index: 1;
  padding: 32px 34px 0;
}
.lg-head {
  padding-bottom: 17px;
  border-bottom: 1px solid rgba(133, 201, 244, 0.15);
}
.lg-title-row {
  display: flex;
  align-items: center;
  gap: 11px;
}
.lg-title-mark {
  width: 4px;
  height: 21px;
  border-radius: 2px;
  background: linear-gradient(180deg, #8fe4ff, #1d80d1);
  box-shadow: 0 0 12px rgba(83, 201, 255, 0.65);
  flex: none;
}
.lg-head h2 {
  font-size: 22px;
  font-weight: 600;
  color: var(--lg-text);
  letter-spacing: 4px;
}
.lg-sub {
  margin-top: 10px;
  padding-left: 15px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-family: ui-monospace, 'SFMono-Regular', Consolas, 'Courier New', monospace;
  font-size: 10px;
  letter-spacing: 1.7px;
  color: rgba(137, 196, 231, 0.62);
}
.lg-sub i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #45e3a4;
  box-shadow: 0 0 0 3px rgba(69, 227, 164, 0.12), 0 0 10px rgba(69, 227, 164, 0.8);
  animation: lgStatusPulse 2.4s ease-in-out infinite;
}
@keyframes lgStatusPulse {
  0%, 100% { opacity: 0.65; }
  50% { opacity: 1; }
}
.lg-err {
  display: none;
  background: rgba(255, 92, 103, 0.1);
  border: 1px solid rgba(255, 120, 128, 0.34);
  color: #ffc1c4;
  border-radius: 7px;
  padding: 8px 11px;
  font-size: 12px;
  margin-top: 14px;
  line-height: 1.6;
}
.lg-err.show {
  display: block;
  animation: lgShake 0.36s ease;
}
@keyframes lgShake {
  0%, 100% { transform: translateX(0); }
  25% { transform: translateX(-4px); }
  75% { transform: translateX(4px); }
}
.lg-field {
  margin-top: 16px;
}
.lg-field label {
  display: block;
  font-size: 12.5px;
  color: #a9c7df;
  margin-bottom: 8px;
  letter-spacing: 0.8px;
}
.lg-input {
  display: flex;
  align-items: center;
  border: 1px solid rgba(143, 196, 235, 0.2);
  border-radius: 8px;
  padding: 0 12px;
  height: 45px;
  background: rgba(226, 244, 255, 0.045);
  transition: border-color 0.18s, box-shadow 0.18s, background 0.18s;
}
.lg-input:hover {
  border-color: rgba(130, 205, 248, 0.38);
  background: rgba(226, 244, 255, 0.06);
}
.lg-input:focus-within {
  border-color: rgba(101, 210, 255, 0.72);
  background: rgba(226, 244, 255, 0.075);
  box-shadow: 0 0 0 3px rgba(34, 158, 224, 0.16), 0 0 20px rgba(45, 160, 230, 0.1);
}
.lg-ic {
  width: 15px;
  height: 15px;
  margin-right: 9px;
  color: #6f93b2;
  flex: none;
  display: block;
  transition: color 0.18s;
}
.lg-input:focus-within .lg-ic {
  color: #7fd8ff;
}
.lg-input input,
.lg-input select {
  border: none;
  outline: none;
  flex: 1;
  font-size: 13.5px;
  font-family: inherit;
  color: var(--lg-text);
  background: transparent;
  height: 100%;
  width: 100%;
}
.lg-input input::placeholder {
  color: rgba(174, 205, 228, 0.42);
}
.lg-input select {
  cursor: pointer;
  appearance: none;
  -webkit-appearance: none;
  padding-right: 24px;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='14' height='14' viewBox='0 0 24 24' fill='none' stroke='%238fc7ef' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 2px center;
  background-size: 14px;
}
.lg-input select option {
  background: #0a243d;
  color: #e9f6ff;
}
.lg-eye {
  font-size: 11.5px;
  color: #83a7c3;
  cursor: pointer;
  flex: none;
  padding-left: 8px;
  letter-spacing: 0.5px;
  user-select: none;
  transition: color 0.15s;
}
.lg-eye:hover {
  color: var(--lg-cyan);
}
.lg-row {
  display: flex;
  align-items: stretch;
  gap: 10px;
}
.lg-code {
  width: 108px;
  border-radius: 4px;
  background: linear-gradient(135deg, #e9f2fb, #d6e7f7);
  color: #185fa5;
  font-weight: 700;
  letter-spacing: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  cursor: pointer;
  flex: none;
  user-select: none;
  border: 1px solid #d3e2f0;
  font-family: 'Times New Roman', Georgia, serif;
  text-indent: 6px;
}
.lg-code:hover {
  border-color: #a9c9e4;
  background: linear-gradient(135deg, #e2eefa, #cce0f4);
}
.lg-btn {
  position: relative;
  width: 100%;
  height: 47px;
  border-radius: 8px;
  border: 1px solid rgba(143, 222, 255, 0.35);
  cursor: pointer;
  margin-top: 21px;
  font-family: inherit;
  background: linear-gradient(180deg, #2ba9e8 0%, #1476c6 48%, #0e5ba7 100%);
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 8px;
  text-indent: 8px;
  overflow: hidden;
  box-shadow:
    0 12px 28px rgba(13, 104, 181, 0.44),
    inset 0 1px 0 rgba(255, 255, 255, 0.28);
  transition: background 0.18s, box-shadow 0.18s, transform 0.1s, border-color 0.18s;
}
.lg-btn::after {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: -65%;
  width: 42%;
  background: linear-gradient(100deg, transparent, rgba(255, 255, 255, 0.24), transparent);
  transform: skewX(-18deg);
  transition: left 0.65s ease;
  pointer-events: none;
}
.lg-btn:hover:not(:disabled) {
  border-color: rgba(174, 235, 255, 0.62);
  background: linear-gradient(180deg, #38b6f3 0%, #1a84d5 48%, #1167b5 100%);
  box-shadow:
    0 14px 34px rgba(17, 122, 205, 0.54),
    0 0 22px rgba(64, 183, 245, 0.2),
    inset 0 1px 0 rgba(255, 255, 255, 0.32);
}
.lg-btn:hover:not(:disabled)::after {
  left: 132%;
}
.lg-btn:active:not(:disabled) {
  transform: translateY(1px);
}
.lg-btn:disabled {
  cursor: default;
  opacity: 0.82;
}
.lg-foot {
  margin-top: 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: #83a3bd;
}
.lg-foot label {
  display: flex;
  align-items: center;
  gap: 7px;
  cursor: pointer;
  user-select: none;
}
.lg-foot input[type='checkbox'] {
  width: 13px;
  height: 13px;
  margin: 0;
  accent-color: #2ea7e6;
  cursor: pointer;
}
.lg-foot a {
  color: #ffc486;
  cursor: pointer;
  transition: color 0.15s, text-shadow 0.15s;
}
.lg-foot a:hover {
  color: #ffd9b0;
  text-shadow: 0 0 12px rgba(255, 183, 112, 0.35);
}
.lg-util {
  position: relative;
  margin: 19px -34px 0;
  display: flex;
  border-top: 1px solid rgba(133, 201, 244, 0.14);
  background: rgba(3, 16, 30, 0.4);
  border-radius: 0 0 14px 14px;
}
.lg-util a {
  flex: 1;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  font-size: 12px;
  color: #9dbdd5;
  cursor: pointer;
  border-right: 1px solid rgba(133, 201, 244, 0.11);
  letter-spacing: 0.6px;
  transition: 0.18s;
}
.lg-util a:last-child {
  border-right: none;
}
.lg-util a:hover {
  color: #c4efff;
  background: linear-gradient(180deg, rgba(53, 160, 224, 0.1), rgba(53, 160, 224, 0.17));
}
.lg-util svg {
  width: 14px;
  height: 14px;
  color: #82acc8;
  transition: color 0.18s;
}
.lg-util a:hover svg {
  color: var(--lg-cyan);
}
.lg-copy {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 18px;
  z-index: 3;
  text-align: center;
  font-size: 11.5px;
  color: rgba(170, 203, 228, 0.52);
  letter-spacing: 0.5px;
}
.lg-copy b {
  font-weight: 400;
  color: rgba(200, 226, 246, 0.72);
}
@media (max-width: 1500px) {
  .lg-brand h1 {
    font-size: 36px;
  }
}
@media (max-width: 1400px) {
  .lg-card {
    width: 392px;
    right: 4%;
  }
  .lg-brand {
    max-width: 330px;
  }
}
@media (max-width: 1200px) {
  .lg-brand h1 {
    font-size: 32px;
    letter-spacing: 2px;
  }
  .lg-card {
    width: 368px;
  }
  .lg-brand {
    left: 4.5%;
    max-width: 300px;
  }
  .lg-kicker {
    font-size: 12px;
    letter-spacing: 2px;
  }
}
@media (max-width: 1024px) {
  .lg-brand {
    top: 7%;
  }
  .lg-brand h1 {
    font-size: 28px;
  }
  .lg-card {
    width: 360px;
    right: 4%;
  }
  #lg-hint-node {
    display: none;
  }
}
/* 窄屏：改为纵向可滚动文档流，避免绝对定位导致品牌与登录卡重叠 */
@media (max-width: 860px) {
  #login-screen {
    display: flex;
    flex-direction: column;
    align-items: center;
    overflow-y: auto;
  }
  .lg-brand {
    position: relative;
    left: auto;
    top: auto;
    width: min(420px, calc(100vw - 40px));
    max-width: none;
    margin: 40px 0 24px;
    text-align: center;
    animation: none;
  }
  .lg-brand-hd {
    justify-content: center;
    margin-bottom: 16px;
  }
  .lg-kicker::after {
    display: none;
  }
  .lg-brand h1 {
    font-size: 27px;
    letter-spacing: 2px;
  }
  .lg-brand h1 em {
    margin-left: 0;
    letter-spacing: 3px;
  }
  .lg-card {
    position: relative;
    top: auto;
    left: auto;
    right: auto;
    --card-x: 0;
    --card-scale: 1;
    width: min(414px, calc(100vw - 32px));
    margin: 0 0 24px;
    transform: none;
    animation: lgCardMobileIn 0.7s 0.05s cubic-bezier(0.22, 0.8, 0.32, 1) both;
  }
  @keyframes lgCardMobileIn {
    from { opacity: 0; transform: translateY(20px); }
    to { opacity: 1; transform: translateY(0); }
  }
  .lg-copy {
    position: relative;
    bottom: auto;
    margin-top: auto;
    padding: 14px 20px 28px;
    line-height: 1.8;
  }
}
@media (max-height: 760px) and (min-width: 861px) {
  .lg-card {
    --card-scale: 0.92;
  }
}
@media (prefers-reduced-motion: reduce) {
  .lg-brand,
  .lg-card,
  .lg-veil::before,
  .lg-veil::after,
  .lg-sub i,
  #lg-hint-node .d {
    animation: none !important;
  }
  .lg-btn::after {
    transition: none;
  }
}

.lg-code-img {
  width: 112px;
  height: 45px;
  border-radius: 8px;
  border: 1px solid rgba(143, 196, 235, 0.28);
  cursor: pointer;
  flex: none;
  object-fit: cover;
  background: #e6f0f8;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.35);
  transition: border-color 0.18s, box-shadow 0.18s;
}
.lg-code-img:hover {
  border-color: rgba(101, 210, 255, 0.65);
  box-shadow: 0 0 16px rgba(45, 160, 230, 0.22);
}
.lg-sso {
  position: relative;
  margin-top: 13px;
  text-align: center;
  font-size: 12px;
}
.lg-sso a {
  position: relative;
  color: #78d4ff;
  cursor: pointer;
  letter-spacing: 0.8px;
  transition: color 0.15s, text-shadow 0.15s;
}
.lg-sso a:hover {
  color: #b6ecff;
  text-shadow: 0 0 14px rgba(95, 205, 255, 0.4);
}
.dl-tip {
  font-size: 12.5px;
  color: #6b7280;
  margin-bottom: 10px;
  line-height: 1.7;
}
.dl-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.dl-table th,
.dl-table td {
  border-bottom: 1px solid #eef2f7;
  padding: 8px 6px;
  text-align: left;
  vertical-align: middle;
}
.dl-table th {
  background: #f7f9fc;
  color: #64748b;
  font-weight: 500;
}
.dl-table td b {
  font-weight: 500;
  color: #17293d;
}
.dl-table a {
  color: #185fa5;
  cursor: pointer;
}
.dl-empty {
  text-align: center;
  color: #93a4b6;
  padding: 16px 0;
}
.dl-note {
  margin-top: 10px;
  padding: 9px 11px;
  background: #f8fafc;
  border: 1px dashed #e2e8f2;
  border-radius: 6px;
  font-size: 11.5px;
  color: #6b7280;
  line-height: 1.8;
}
.dl-steps {
  margin: 0 0 6px;
  padding-left: 20px;
  font-size: 12.5px;
  color: #41546b;
  line-height: 2;
}
.sso-accounts {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 10px 0;
}
.sso-accounts label {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 12px;
  border: 1px solid #e2e8f2;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  color: #17293d;
  background: #fbfcfe;
}
.sso-accounts label.on {
  border-color: #185fa5;
  background: #eff6fd;
}
.sso-accounts label em {
  margin-left: auto;
  font-style: normal;
  color: #93a4b6;
  font-size: 11.5px;
}
</style>
