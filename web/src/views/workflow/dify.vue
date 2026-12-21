<template>
  <div class="dify" :class="{ immersive }">
    <div v-if="!config.ready || !immersive" class="card dify-bar">
      <div class="dify-hd">
        <div class="dify-hd-left">
          <span class="dify-title">流程编排（Dify）</span>
          <span class="tag" :class="readyTag.cls">{{ readyTag.text }}</span>
          <span v-if="config.proxyEnabled" class="tag blue">同源代理</span>
          <span v-if="workflowId" class="tag gray">流程 {{ workflowId }}</span>
        </div>
        <div class="dify-ops">
          <button class="btn ghost small" @click="reloadFrame">刷新编排页</button>
          <button class="btn ghost small" :disabled="checking" @click="checkConnectivity">
            {{ checking ? '检测中…' : '连通性检测' }}
          </button>
          <button class="btn ghost small" :disabled="!config.embedUrl" @click="openExternal">
            新窗口打开
          </button>
          <button class="btn ghost small" :disabled="!config.ready" @click="toggleImmersive">沉浸模式</button>
          <button v-perm="'workflow:run'" class="btn primary small" @click="openRun">▶ 试运行</button>
          <button class="btn ghost small" @click="toggleRuns">
            {{ showRuns ? '收起运行记录' : '运行记录' }}
          </button>
        </div>
      </div>
      <div v-if="config.notice" class="dify-notice">{{ config.notice }}</div>
      <div v-if="connectivity" class="dify-notice" :class="{ ok: connectivity.ok }">
        连通性：{{ connectivity.message }}（{{ connectivity.elapsedMs }}ms）
      </div>
    </div>

    <div v-if="config.ready" class="card dify-frame-card">
      <button v-if="immersive" class="btn ghost small dify-exit-immersive" @click="toggleImmersive">
        退出沉浸模式（Esc）
      </button>
      <div v-if="frameLoading" class="dify-mask">正在加载 Dify 编排页…</div>
      <iframe
        :key="frameKey"
        ref="frameRef"
        class="dify-frame"
        :src="config.embedUrl"
        title="Dify 工作流编排"
        allow="clipboard-read; clipboard-write"
        @load="onFrameLoad"
      ></iframe>
    </div>

    <div v-else class="card dify-guide">
      <h3>Dify 编排未就绪</h3>
      <p class="dify-guide-line">当前流程编排回落到本地引擎。按下面步骤接入 Dify 后，本页直接嵌入 Dify 编排界面。</p>
      <ol class="dify-steps">
        <li>
          <b>部署 Dify 社区版</b>（源码已内置在 <code>third-party/dify</code>）：
          <code>bash deploy/dify/start-dify.sh</code>，脚本会启动容器并初始化管理员与工作流应用。
        </li>
        <li>
          <b>填写参数</b>（系统管理 / 参数配置，分类「工作流编排」）：
          <ul class="dify-params">
            <li v-for="item in requiredParams" :key="item.key">
              <code>{{ item.key }}</code> — {{ item.label }}
            </li>
          </ul>
        </li>
        <li><b>打开 dify.enabled</b> 并保存，参数即时生效，回到本页刷新即可。</li>
        <li>
          <b>建议开启同源代理</b>：<code>dify.proxy.enabled=true</code> +
          <code>dify.proxy.target</code>（如 <code>http://127.0.0.1:8088</code>），编排页改为嵌入本站
          <code>/dify/app/{应用ID}/workflow</code>，静态资源与 Cookie 同源，避免跨域 iframe 被拦。
          该方式要求 Dify Web 按子路径 <code>/dify</code> 构建（构建前设置
          <code>DIFY_WEB_BASE_PATH=/dify</code>）。
        </li>
      </ol>
      <div class="dify-guide-ops">
        <button class="btn primary small" :disabled="checking" @click="checkConnectivity">
          {{ checking ? '检测中…' : '连通性检测' }}
        </button>
        <button class="btn ghost small" @click="goParam">去参数配置</button>
      </div>
    </div>

    <div v-if="showRuns" class="card dify-runs">
      <div class="dify-runs-hd">
        <span class="dify-sec">运行记录</span>
        <button class="btn ghost small" @click="loadRuns">刷新</button>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 170px">运行编号</th>
            <th style="width: 80px">状态</th>
            <th style="width: 70px">流程ID</th>
            <th style="width: 70px">节点数</th>
            <th style="width: 80px">耗时</th>
            <th style="width: 80px">Token</th>
            <th style="width: 90px">发起人</th>
            <th style="width: 140px">时间</th>
            <th style="width: 70px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="run in runs" :key="run.id">
            <td>{{ run.runNo }}</td>
            <td>
              <span class="tag" :class="statusOf(run.status).cls">{{ statusOf(run.status).text }}</span>
            </td>
            <td>{{ run.workflowId ?? '—' }}</td>
            <td>{{ run.totalSteps ?? run.steps.length ?? 0 }}</td>
            <td>{{ formatDuration(run.elapsedMs) }}</td>
            <td>{{ run.totalTokens ?? '—' }}</td>
            <td>{{ run.operator || '—' }}</td>
            <td>{{ shortTime(run.createTime) }}</td>
            <td><a @click="showRunDetail(run)">详情</a></td>
          </tr>
          <tr v-if="!runs.length">
            <td colspan="9" class="dify-empty">暂无运行记录，点击右上角「试运行」发起一次</td>
          </tr>
        </tbody>
      </table>

      <div v-if="activeRun" class="dify-run-detail">
        <div class="dify-runs-hd">
          <span class="dify-sec">
            {{ activeRun.runNo }}
            <span class="tag" :class="statusOf(activeRun.status).cls">{{ statusOf(activeRun.status).text }}</span>
          </span>
          <a @click="activeRun = null">收起</a>
        </div>
        <div v-if="activeRun.errorMessage" class="dify-error">{{ activeRun.errorMessage }}</div>
        <div class="dify-kv">
          <span>Dify 运行：{{ activeRun.difyRunId || '—' }}</span>
          <span>task：{{ activeRun.taskId || '—' }}</span>
          <span>应用：{{ activeRun.appId || '—' }}</span>
          <span>耗时：{{ formatDuration(activeRun.elapsedMs) }}</span>
        </div>
        <div class="dify-sec">输出</div>
        <pre class="dify-pre">{{ pretty(activeRun.outputs) }}</pre>
        <div class="dify-sec">节点结果（{{ activeRun.steps.length }}）</div>
        <table v-if="activeRun.steps.length">
          <thead>
            <tr>
              <th style="width: 46px">序号</th>
              <th style="width: 220px">节点</th>
              <th style="width: 80px">状态</th>
              <th style="width: 80px">耗时</th>
              <th>错误</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(step, index) in activeRun.steps" :key="step.id || index">
              <td>{{ step.index ?? index + 1 }}</td>
              <td>{{ step.title || step.node_id || '—' }}</td>
              <td>{{ step.status || '—' }}</td>
              <td>{{ step.elapsed_time != null ? `${step.elapsed_time}s` : '—' }}</td>
              <td class="dify-step-error">{{ step.error || '—' }}</td>
            </tr>
          </tbody>
        </table>
        <div v-else class="dify-guide-line">本次运行未返回节点结果</div>
      </div>
    </div>

    <div v-if="runOpen" class="dify-mask-layer" @click.self="runOpen = false">
      <div class="dify-drawer">
        <div class="dify-runs-hd">
          <span class="dify-sec">Dify 试运行</span>
          <a @click="runOpen = false">关闭</a>
        </div>
        <p class="dify-guide-line">入参需与 Dify 工作流「开始」节点的输入字段一致；提交后同步等待运行结果并落库。</p>
        <textarea v-model="runInput" class="dify-textarea" spellcheck="false"></textarea>
        <div class="dify-guide-ops">
          <button class="btn primary small" :disabled="running" @click="submitRun">
            {{ running ? '运行中…' : '提交运行' }}
          </button>
          <button class="btn ghost small" @click="runInput = '{}'">重置</button>
        </div>
        <div v-if="lastRun" class="dify-run-detail">
          <div class="dify-kv">
            <span>运行编号：{{ lastRun.runNo }}</span>
            <span>
              <span class="tag" :class="statusOf(lastRun.status).cls">{{ statusOf(lastRun.status).text }}</span>
            </span>
            <span>耗时：{{ formatDuration(lastRun.elapsedMs) }}</span>
            <span>Token：{{ lastRun.totalTokens ?? '—' }}</span>
          </div>
          <div v-if="lastRun.errorMessage" class="dify-error">{{ lastRun.errorMessage }}</div>
          <div class="dify-sec">输出</div>
          <pre class="dify-pre">{{ pretty(lastRun.outputs) }}</pre>
          <div class="dify-sec">节点结果（{{ lastRun.steps.length }}）</div>
          <table v-if="lastRun.steps.length">
            <thead>
              <tr>
                <th style="width: 46px">序号</th>
                <th style="width: 180px">节点</th>
                <th style="width: 80px">状态</th>
                <th style="width: 70px">耗时</th>
                <th>错误</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(step, index) in lastRun.steps" :key="step.id || index">
                <td>{{ step.index ?? index + 1 }}</td>
                <td>{{ step.title || step.node_id || '—' }}</td>
                <td>{{ step.status || '—' }}</td>
                <td>{{ step.elapsed_time != null ? `${step.elapsed_time}s` : '—' }}</td>
                <td class="dify-step-error">{{ step.error || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  fetchDifyConfig,
  fetchDifyRuns,
  runDifyWorkflow,
  testDifyConnectivity,
  type DifyConfig,
  type DifyConnectivity,
  type DifyRun
} from '@/api/dify'
import { toast } from '@/utils/feedback'

const ROUTE_QUERY_WORKFLOW = 'workflowId'
const RUN_STATUS: Record<string, { text: string; cls: string }> = {
  SUCCEEDED: { text: '成功', cls: 'green' },
  FAILED: { text: '失败', cls: 'red' },
  STOPPED: { text: '已停止', cls: 'gray' },
  RUNNING: { text: '执行中', cls: 'blue' }
}
const REQUIRED_PARAMS = [
  { key: 'dify.console.base-url', label: '浏览器访问的 Dify 地址，如 http://127.0.0.1:8088' },
  { key: 'dify.api.base-url', label: '后端调用地址，含 /v1，如 http://127.0.0.1:8088/v1' },
  { key: 'dify.app.id', label: 'Dify 工作流应用ID' },
  { key: 'dify.api.key', label: 'Dify 应用 API Key（app- 开头）' }
]

const route = useRoute()
const router = useRouter()
const config = reactive<DifyConfig>({
  enabled: false,
  consoleBaseUrl: '',
  apiBaseUrl: '',
  appId: '',
  apiKeyConfigured: false,
  user: '',
  timeoutSeconds: 120,
  embedUrl: '',
  ready: false,
  proxyEnabled: false,
  proxyTarget: '',
  proxyStripPrefix: false,
  toolTokenConfigured: false,
  notice: ''
})
const workflowId = ref<number | null>(null)
const requiredParams = ref(REQUIRED_PARAMS)
const checking = ref(false)
const connectivity = ref<DifyConnectivity | null>(null)
const frameKey = ref(0)
const frameLoading = ref(true)
const frameRef = ref<HTMLIFrameElement | null>(null)
let frameObserver: MutationObserver | null = null

/** 沉浸模式：收起本页标题条，画布占满内容区；选择记在 localStorage，刷新后保持 */
const IMMERSIVE_KEY = 'dify.immersive'
const immersive = ref(localStorage.getItem(IMMERSIVE_KEY) === '1')

function toggleImmersive() {
  immersive.value = !immersive.value
  localStorage.setItem(IMMERSIVE_KEY, immersive.value ? '1' : '0')
  // 容器尺寸变了，通知 iframe 里的画布重新计算可视区域
  nextTick(() => {
    window.dispatchEvent(new Event('resize'))
    try {
      frameRef.value?.contentWindow?.dispatchEvent(new Event('resize'))
    } catch {
      // 跨域或未加载完成时忽略
    }
  })
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && immersive.value) toggleImmersive()
}

/**
 * 隐藏 Dify 自带的账号入口。
 * 身份由本系统提供（后端代理注入 Dify 会话），页面里不该再出现「账户 / 登出」这类与使用者无关的入口。
 * 通过同源 iframe 的 DOM 处理：Dify 的账号按钮里带一个隐藏的 sr-only「Account」标记，据此定位。
 */
function hideDifyAccountChrome() {
  const doc = frameRef.value?.contentDocument
  if (!doc) return
  hideDifyAppSidebar(doc)
  doc.querySelectorAll('button[title]').forEach((button) => {
    // 账号入口是带 title 的按钮，内部隐藏文本随界面语言为「系统管理员 账户」或「... Account」
    const marker = button.querySelector('span.sr-only')?.textContent?.trim() ?? ''
    if (marker.endsWith('账户') || marker.endsWith('Account')) hideElement(button)
  })
  // 下拉若已展开，连同「登出」等账号项一起隐藏，避免误登出代理会话
  doc.querySelectorAll('[role="menuitem"], button, a').forEach((item) => {
    const text = (item.textContent ?? '').trim()
    if (['登出', '退出登录', 'Log out', 'Sign out'].includes(text)) hideElement(item)
  })
}

/**
 * 隐藏 Dify 编排页自带的应用侧栏（「编排 / 访问入口 / 日志 / 监测」那一列）。
 * 本系统已有自己的二级菜单，两层导航叠在一起不像一个整体页面；隐藏后画布铺满内容区。
 * 侧栏外面还有三层布局 div，需连续上溯到第 4 层父节点再隐藏，画布才会自动撑开。
 */
function hideDifyAppSidebar(doc: Document) {
  doc.querySelectorAll('nav').forEach((nav) => {
    const text = (nav.textContent ?? '').trim()
    if (!text.includes('访问入口') && !(text.includes('日志') && text.includes('监测'))) return
    let target: Element | null = nav
    for (let level = 0; level < 4 && target?.parentElement; level += 1) {
      target = target.parentElement
    }
    if (target && target !== doc.body) hideElement(target)
  })
}

function hideElement(element: Element) {
  const html = element as HTMLElement
  if (html.style.display !== 'none') html.style.display = 'none'
}

function onFrameLoad() {
  frameLoading.value = false
  hideDifyAccountChrome()
  frameObserver?.disconnect()
  const doc = frameRef.value?.contentDocument
  if (!doc) return
  // Dify 是客户端渲染，账号区随时可能重建，这里持续兜住
  frameObserver = new MutationObserver(() => hideDifyAccountChrome())
  frameObserver.observe(doc.documentElement, { childList: true, subtree: true })
}

function stopFrameObserver() {
  frameObserver?.disconnect()
  frameObserver = null
}
const showRuns = ref(false)
const runs = ref<DifyRun[]>([])
const activeRun = ref<DifyRun | null>(null)
const runOpen = ref(false)
const running = ref(false)
const runInput = ref('{}')
const lastRun = ref<DifyRun | null>(null)

const readyTag = computed(() => {
  if (config.ready) {
    return { text: '已接入 Dify', cls: 'green' }
  }
  if (config.enabled) {
    return { text: '参数待补齐', cls: 'amber' }
  }
  return { text: '本地引擎', cls: 'gray' }
})

function statusOf(status?: string) {
  return RUN_STATUS[status || ''] || { text: status || '—', cls: 'gray' }
}

function formatDuration(ms?: number | null) {
  if (ms == null) {
    return '—'
  }
  return ms >= 1000 ? `${(ms / 1000).toFixed(1)}s` : `${ms}ms`
}

function shortTime(value?: string | null) {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(0, 16)
}

function pretty(value?: Record<string, any> | null) {
  if (!value || !Object.keys(value).length) {
    return '—'
  }
  return JSON.stringify(value, null, 2)
}

async function loadConfig() {
  try {
    const data = await fetchDifyConfig()
    Object.assign(config, data)
    if (config.ready) {
      frameLoading.value = true
    }
  } catch {
    // 请求层已提示失败原因
  }
}

async function checkConnectivity() {
  checking.value = true
  try {
    connectivity.value = await testDifyConnectivity()
    if (connectivity.value.ok) {
      toast('Dify 连接正常')
      await loadConfig()
    } else {
      toast(connectivity.value.message, 'warn')
    }
  } catch {
    // 请求层已提示失败原因
  } finally {
    checking.value = false
  }
}

function reloadFrame() {
  stopFrameObserver()
  frameLoading.value = true
  frameKey.value += 1
}

function openExternal() {
  if (!config.embedUrl) {
    toast('未配置嵌入地址，无法打开 Dify 编排页', 'warn')
    return
  }
  window.open(config.embedUrl, '_blank', 'noopener')
}

function goParam() {
  router.push('/system/param')
}

async function toggleRuns() {
  showRuns.value = !showRuns.value
  if (showRuns.value) {
    await loadRuns()
  }
}

async function loadRuns() {
  try {
    runs.value = await fetchDifyRuns(workflowId.value || undefined, 20)
  } catch {
    // 请求层已提示失败原因
  }
}

function showRunDetail(run: DifyRun) {
  activeRun.value = run
}

function openRun() {
  runOpen.value = true
  lastRun.value = null
  runInput.value = '{}'
}

async function submitRun() {
  let inputs: Record<string, any>
  try {
    inputs = runInput.value.trim() ? JSON.parse(runInput.value) : {}
  } catch {
    toast('入参必须是合法 JSON', 'warn')
    return
  }
  if (inputs === null || typeof inputs !== 'object' || Array.isArray(inputs)) {
    toast('入参必须是 JSON 对象', 'warn')
    return
  }
  running.value = true
  try {
    lastRun.value = await runDifyWorkflow({
      workflowId: workflowId.value || undefined,
      inputs
    })
    const label = statusOf(lastRun.value.status).text
    toast(`Dify 运行${label === '成功' ? '完成' : '结束'}：${label} · ${formatDuration(lastRun.value.elapsedMs)}`,
      lastRun.value.status === 'SUCCEEDED' ? undefined : 'warn')
    if (showRuns.value) {
      await loadRuns()
    }
  } catch {
    // 请求层已提示失败原因
  } finally {
    running.value = false
  }
}

onMounted(async () => {
  const queryId = Number(route.query[ROUTE_QUERY_WORKFLOW])
  workflowId.value = Number.isFinite(queryId) && queryId > 0 ? queryId : null
  window.addEventListener('keydown', onKeydown)
  await loadConfig()
})

onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown)
  stopFrameObserver()
})
</script>

<style scoped>
.dify {
  display: flex;
  flex-direction: column;
  gap: 12px;
  /* 占满内容区：由嵌入卡片吃掉标题条之外的全部高度 */
  height: 100%;
  min-height: 0;
}

.dify-bar {
  padding: 14px 18px;
}

.dify-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.dify-hd-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.dify-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2d3d;
}

.dify-ops {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.dify-notice {
  margin-top: 10px;
  font-size: 12px;
  color: #8a6d3b;
}

.dify-notice.ok {
  color: #1f7a4d;
}

.dify-frame-card {
  position: relative;
  padding: 0;
  overflow: hidden;
  /* 自适应剩余空间，而不是写死视口高度 */
  flex: 1 1 auto;
  min-height: 320px;
}

/* 沉浸模式：去掉间距与圆角，画布铺满内容区 */
.dify.immersive {
  gap: 0;
}

.dify.immersive .dify-frame-card {
  border-radius: 0;
  min-height: 0;
}

.dify-exit-immersive {
  position: absolute;
  top: 10px;
  right: 12px;
  z-index: 3;
  background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.12);
  backdrop-filter: blur(6px);
}

.dify-frame {
  width: 100%;
  height: 100%;
  border: 0;
  display: block;
}

.dify-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #6b7785;
  background: rgba(255, 255, 255, 0.9);
  pointer-events: none;
  z-index: 1;
}

.dify-guide h3 {
  margin-bottom: 8px;
}

.dify-guide-line {
  font-size: 13px;
  color: #5b6773;
  line-height: 1.7;
}

.dify-steps {
  margin: 12px 0 16px 18px;
  font-size: 13px;
  color: #3d4a57;
  line-height: 2;
}

.dify-params {
  margin: 6px 0 0 18px;
}

.dify-guide-ops {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}

.dify-runs-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.dify-sec {
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.dify-empty {
  text-align: center;
  color: #8b96a2;
}

.dify-run-detail {
  margin-top: 14px;
  border-top: 1px dashed #e3e8ee;
  padding-top: 12px;
}

.dify-kv {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
  font-size: 12px;
  color: #5b6773;
  margin-bottom: 10px;
}

.dify-pre {
  margin: 8px 0 12px;
  padding: 10px 12px;
  background: #f6f8fa;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.6;
  max-height: 260px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.dify-error {
  margin: 8px 0;
  padding: 8px 12px;
  background: #fdf1f0;
  color: #a32d2d;
  border-radius: 6px;
  font-size: 12px;
}

.dify-step-error {
  color: #a32d2d;
}

.dify-mask-layer {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 32, 0.35);
  display: flex;
  justify-content: flex-end;
  z-index: 2000;
}

.dify-drawer {
  width: 620px;
  max-width: 92vw;
  height: 100%;
  background: #fff;
  padding: 18px 20px;
  overflow-y: auto;
  box-shadow: -6px 0 24px rgba(15, 23, 32, 0.12);
}

.dify-textarea {
  width: 100%;
  min-height: 180px;
  border: 1px solid #dfe5ec;
  border-radius: 6px;
  padding: 10px 12px;
  font-family: 'SFMono-Regular', Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  resize: vertical;
}
</style>
