<template>
  <div class="wf-view">
    <div class="card wf-head-card">
      <h3 class="wf-head">
        <span class="wf-head-left">
          <button class="btn ghost small" title="返回流程列表" @click="backToList">←</button>
          <b class="wf-name" :title="flow?.name || ''">{{ headerName }}</b>
          <span v-if="flow" class="tag" :class="statusTagCls">
            {{ statusLabel }} {{ flow.version }}
          </span>
        </span>
        <span class="wf-head-ops">
          <button
            v-if="flow && flow.status !== 'ENABLED'"
            v-perm="'workflow:publish'"
            class="btn primary small"
            :disabled="statusSaving"
            @click="enableFlow"
          >
            启用
          </button>
          <button
            v-else-if="flow"
            v-perm="'workflow:publish'"
            class="btn ghost small wf-disable-btn"
            :disabled="statusSaving"
            @click="disableFlow"
          >
            停用
          </button>
          <button v-perm="'workflow:run'" class="btn ghost small" :disabled="!runReady" @click="openRun">
            ▶ 试运行
          </button>
        </span>
      </h3>
    </div>

    <div class="card wf-body-card">
      <div class="wf-tabs">
        <div class="wf-tab" :class="{ active: tab === 'design' }" @click="tab = 'design'">流程编排</div>
        <div class="wf-tab" :class="{ active: tab === 'runs' }" @click="openRunsTab">执行追踪与审计</div>
        <div class="wf-tab" :class="{ active: tab === 'config' }" @click="tab = 'config'">模型与置信度配置</div>
        <div class="wf-tab-tools">
          <button v-if="frameSrc" class="wf-tool-btn" @click="reloadFrame">刷新画布</button>
          <button v-if="frameSrc" class="wf-tool-btn" @click="openExternal">新窗口打开</button>
        </div>
      </div>

      <div v-show="tab === 'design'">
        <div v-if="workflowId && bindingLoading" class="wf-pane-state">正在加载流程…</div>

        <div v-else-if="workflowId && !binding?.appId" class="wf-bind-wrap">
          <div class="dify-guide dify-bind-card">
      <h3>为「流程 {{ workflowId }}」接入独立 Dify 画布</h3>
      <p class="dify-guide-line">
        每条流程对应一个独立 Dify Workflow App。绑定后可直接使用 Dify 原生节点面板、配置、发布和运行记录。
      </p>
      <div class="field">
        <label>绑定方式</label>
        <select v-model="bindForm.mode" @change="onBindModeChange">
          <option value="auto">自动创建 Dify Workflow 应用和 API Key（推荐）</option>
          <option value="pick">从工作流应用选择已有应用</option>
          <option value="manual">绑定已有应用并填写 API Key</option>
        </select>
      </div>
      <template v-if="bindForm.mode === 'pick'">
        <div class="field">
          <label>工作流应用</label>
          <select v-model="bindForm.pickAppId" :disabled="appsLoading">
            <option value="">
              {{ appsLoading ? '正在读取 Dify 应用…' : (difyApps.length ? '请选择工作流应用' : '未读取到工作流应用') }}
            </option>
            <option
              v-for="app in difyApps"
              :key="app.appId"
              :value="app.appId"
              :disabled="!!app.boundWorkflowId"
            >
              {{ app.name }}{{ app.boundWorkflowId ? `（已绑定流程 ${app.boundWorkflowId}）` : '' }}
            </option>
          </select>
          <p v-if="appsError" class="dify-guide-line">{{ appsError }}</p>
        </div>
      </template>
      <template v-if="bindForm.mode === 'manual'">
        <div class="field">
          <label>Dify 应用 ID</label>
          <input v-model="bindForm.appId" placeholder="Dify App ID（UUID）" />
        </div>
        <div class="field">
          <label>应用 API Key</label>
          <input v-model="bindForm.apiKey" type="password" placeholder="app-..." autocomplete="off" />
        </div>
      </template>
      <div class="dify-guide-ops">
        <button class="btn primary small" :disabled="bindingSaving" @click="submitBinding">
          {{ bindingSaving ? '绑定中…' : bindSubmitText }}
        </button>
        <button class="btn ghost small" @click="backToList">返回列表</button>
      </div>
          </div>
        </div>

        <div v-else-if="config.ready && frameSrc" class="wf-frame-stage">
          <div v-if="frameLoading" class="wf-frame-mask">正在加载流程画布…</div>
          <iframe
            :key="frameKey"
            ref="frameRef"
            class="wf-frame"
            :src="frameSrc"
            title="流程编排画布"
            allow="clipboard-read; clipboard-write"
            @load="onFrameLoad"
          ></iframe>
        </div>

        <div v-else-if="!config.ready && (!workflowId || binding?.appId)" class="wf-guide-wrap">
          <div class="dify-guide">
      <h3>流程编排未就绪</h3>
      <p class="dify-guide-line">请先完成流程引擎服务接入；配置生效后，本页将直接嵌入编排界面。</p>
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
      <div v-if="connectivity" class="dify-notice" :class="{ ok: connectivity.ok }">
        连通性：{{ connectivity.message }}（{{ connectivity.elapsedMs }}ms）
      </div>
      <div class="dify-guide-ops">
        <button class="btn primary small" :disabled="checking" @click="checkConnectivity">
          {{ checking ? '检测中…' : '连通性检测' }}
        </button>
        <button class="btn ghost small" @click="goParam">去参数配置</button>
      </div>
          </div>
        </div>
      </div>

      <div v-show="tab === 'runs'" class="wf-runs-pane">
      <div class="wf-runs-head">
        <div class="ext-title">运行记录</div>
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

      <WorkflowModelConfig :active="tab === 'config'" />
    </div>

    <div v-if="runOpen" class="dify-mask-layer" @click.self="runOpen = false">
      <div class="dify-drawer">
        <div class="dify-runs-hd">
          <span class="dify-sec">试运行</span>
          <a @click="runOpen = false">关闭</a>
        </div>
        <p class="dify-guide-line">入参需与流程「开始」节点的输入字段一致；提交后同步等待运行结果并落库。</p>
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
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import {
  fetchDifyConfig,
  fetchDifyRuns,
  runDifyWorkflow,
  testDifyConnectivity,
  type DifyConfig,
  type DifyConnectivity,
  type DifyRun
} from '@/api/dify'
import {
  bindWorkflowDifyApp,
  disableWorkflow,
  fetchWorkflow,
  fetchWorkflowDifyApps,
  fetchWorkflowDifyBinding,
  publishWorkflow,
  type WorkflowDifyApp,
  type WorkflowDifyBinding,
  type WorkflowItem
} from '@/api/workflow'
import { fetchDicts } from '@/api/system'
import { dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import WorkflowModelConfig from './WorkflowModelConfig.vue'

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
const flow = ref<WorkflowItem | null>(null)
const dicts = ref<DictMap>({})
const tab = ref<'design' | 'runs' | 'config'>('design')
const statusSaving = ref(false)
const binding = ref<WorkflowDifyBinding | null>(null)
const bindingLoading = ref(false)
const bindingSaving = ref(false)
const bindForm = reactive({
  mode: 'auto' as 'auto' | 'pick' | 'manual',
  appId: '',
  apiKey: '',
  pickAppId: ''
})
const difyApps = ref<WorkflowDifyApp[]>([])
const appsLoading = ref(false)
const appsError = ref('')
const requiredParams = ref(REQUIRED_PARAMS)
const checking = ref(false)
const connectivity = ref<DifyConnectivity | null>(null)
const frameKey = ref(0)
const frameLoading = ref(true)
const frameRef = ref<HTMLIFrameElement | null>(null)
let frameObserver: MutationObserver | null = null

const headerName = computed(() => {
  if (flow.value?.name) return flow.value.name
  return workflowId.value ? `流程 ${workflowId.value}` : '流程编排'
})

const statusLabel = computed(() =>
  flow.value ? dictLabel(dicts.value, 'workflow_status', flow.value.status) : ''
)

const STATUS_COLORS: Record<string, string> = {
  ENABLED: 'green',
  DRAFT: 'amber',
  DISABLED: 'gray'
}

const statusTagCls = computed(() => {
  const code = flow.value?.status
  if (!code) return 'gray'
  const dictColor = dicts.value.workflow_status?.find((item) => item.code === code)?.remark
  return dictColor || STATUS_COLORS[code] || 'gray'
})

const bindSubmitText = computed(() => {
  if (bindForm.mode === 'pick') return '绑定所选应用'
  return bindForm.mode === 'manual' ? '确认绑定' : '创建并绑定 Dify 应用'
})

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
const runs = ref<DifyRun[]>([])
const runsLoaded = ref(false)
const activeRun = ref<DifyRun | null>(null)
const runOpen = ref(false)
const running = ref(false)
const runInput = ref('{}')
const lastRun = ref<DifyRun | null>(null)

const frameSrc = computed(() => {
  if (workflowId.value) {
    return binding.value?.embedUrl || ''
  }
  return config.embedUrl || ''
})

const runReady = computed(() => {
  if (!config.ready) return false
  if (!workflowId.value) return true
  return Boolean(binding.value?.appId && binding.value.ready)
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
  if (!frameSrc.value) {
    toast('未配置流程画布地址，无法打开', 'warn')
    return
  }
  window.open(frameSrc.value, '_blank', 'noopener')
}

function backToList() {
  router.push('/workflow/design')
}

async function loadFlow() {
  if (!workflowId.value) {
    flow.value = null
    return
  }
  try {
    flow.value = await fetchWorkflow(workflowId.value)
  } catch {
    flow.value = null
  }
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['workflow_status'])
  } catch {
    dicts.value = {}
  }
}

async function enableFlow() {
  if (!flow.value || statusSaving.value) return
  statusSaving.value = true
  try {
    flow.value = await publishWorkflow(flow.value.id)
    toast(`流程「${flow.value.name}」已启用 ${flow.value.version}`)
  } catch {
    // 请求层已提示失败原因
  } finally {
    statusSaving.value = false
  }
}

async function disableFlow() {
  if (!flow.value || statusSaving.value) return
  try {
    await ElMessageBox.confirm(
      `「${flow.value.name}」${flow.value.version} 停用后不再被新任务选用；运行中任务不受影响，版本与运行记录保留，可随时重新启用。`,
      '停用流程',
      { type: 'warning', confirmButtonText: '停用', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  statusSaving.value = true
  try {
    flow.value = await disableWorkflow(flow.value.id)
    toast(`流程「${flow.value.name}」已停用`)
  } catch {
    // 请求层已提示失败原因
  } finally {
    statusSaving.value = false
  }
}

async function loadBinding() {
  if (!workflowId.value) {
    binding.value = null
    return
  }
  bindingLoading.value = true
  try {
    binding.value = await fetchWorkflowDifyBinding(workflowId.value)
    if (binding.value.appId) {
      frameLoading.value = true
    }
  } catch {
    binding.value = null
  } finally {
    bindingLoading.value = false
  }
}

async function submitBinding() {
  if (!workflowId.value) return
  if (bindForm.mode === 'pick' && !bindForm.pickAppId) {
    toast('请选择要绑定的工作流应用', 'warn')
    return
  }
  if (bindForm.mode === 'manual') {
    if (!bindForm.appId.trim()) {
      toast('请填写 Dify 应用 ID', 'warn')
      return
    }
    if (!bindForm.apiKey.trim()) {
      toast('请填写应用 API Key', 'warn')
      return
    }
  }
  bindingSaving.value = true
  try {
    const payload = bindForm.mode === 'pick'
      ? { appId: bindForm.pickAppId }
      : bindForm.mode === 'manual'
        ? { appId: bindForm.appId.trim(), apiKey: bindForm.apiKey.trim() }
        : {}
    binding.value = await bindWorkflowDifyApp(workflowId.value, payload)
    frameKey.value += 1
    frameLoading.value = true
    toast('流程应用绑定成功')
    runsLoaded.value = false
  } catch {
    // 请求层已提示失败原因
  } finally {
    bindingSaving.value = false
  }
}

function goParam() {
  router.push('/system/param')
}

/** 切到「从工作流应用选择」时才读取控制台应用列表，避免打开绑定卡片就触发外部请求。 */
function onBindModeChange() {
  if (bindForm.mode === 'pick') {
    void loadDifyApps()
  }
}

async function loadDifyApps() {
  if (appsLoading.value) return
  appsLoading.value = true
  appsError.value = ''
  try {
    difyApps.value = await fetchWorkflowDifyApps()
    if (!difyApps.value.length) {
      appsError.value = 'Dify 中没有工作流应用，请先在 Dify 或「工作流应用」里创建，或改用自动创建。'
    }
  } catch {
    difyApps.value = []
    appsError.value = '读取 Dify 应用失败，请检查控制台账号配置或改用手动绑定。'
  } finally {
    appsLoading.value = false
  }
}

async function openRunsTab() {
  tab.value = 'runs'
  if (!runsLoaded.value) {
    await loadRuns()
  }
}

async function loadRuns() {
  try {
    runs.value = await fetchDifyRuns(workflowId.value || undefined, 20)
    runsLoaded.value = true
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
    if (tab.value === 'runs') {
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
  await Promise.all([loadDicts(), loadFlow(), loadConfig(), loadBinding()])
  if (route.query.run === '1' && runReady.value) {
    openRun()
  }
})

onUnmounted(() => {
  stopFrameObserver()
})
</script>

<style scoped>
.wf-view {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.wf-head-card {
  padding-bottom: 0;
}

.wf-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin: 0;
  padding-bottom: 10px;
  border-bottom: 1px solid #eef0f3;
  font-size: 14px;
}

.wf-head-left {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.wf-name {
  max-width: 320px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.wf-head-ops {
  display: flex;
  align-items: center;
  gap: 8px;
}

.wf-disable-btn {
  color: #a32d2d;
}

.wf-body-card {
  padding: 0;
  overflow: hidden;
}

.wf-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0 16px;
  border-bottom: 1px solid #eef0f3;
}

.wf-tab {
  padding: 11px 14px;
  font-size: 12.5px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
}

.wf-tab:hover {
  color: #185fa5;
}

.wf-tab.active {
  color: #185fa5;
  border-bottom-color: #185fa5;
  font-weight: 500;
}

.wf-tab-tools {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.wf-tool-btn {
  border: none;
  background: transparent;
  padding: 4px 0;
  font-size: 12px;
  color: #6b7280;
  cursor: pointer;
  font-family: inherit;
}

.wf-tool-btn:hover {
  color: #185fa5;
}

.wf-pane-state {
  padding: 28px 20px;
  font-size: 13px;
  color: #6b7280;
}

.wf-bind-wrap {
  padding: 24px 20px;
}

.wf-guide-wrap {
  padding: 18px 20px;
}

.wf-frame-stage {
  position: relative;
  height: calc(100vh - 214px);
  min-height: 430px;
  background: #f7f8fa;
}

.wf-frame {
  width: 100%;
  height: 100%;
  border: 0;
  display: block;
}

.wf-frame-mask {
  position: absolute;
  inset: 0;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #6b7785;
  background: rgba(255, 255, 255, 0.9);
  pointer-events: none;
}

.wf-runs-pane {
  padding: 16px;
}

.wf-runs-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.dify-notice {
  margin-top: 10px;
  font-size: 12px;
  color: #8a6d3b;
}

.dify-notice.ok {
  color: #1f7a4d;
}

.dify-bind-card {
  max-width: 720px;
  width: 100%;
  margin: 0 auto;
}

.dify-bind-card .field {
  margin: 12px 0;
}

.dify-bind-card input,
.dify-bind-card select {
  width: 100%;
  box-sizing: border-box;
  margin-top: 6px;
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
