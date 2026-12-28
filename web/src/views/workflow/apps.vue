<template>
  <div class="agentwork-page">
    <div v-if="loading" class="agentwork-state">
      <span class="agentwork-spinner" />
      <span>正在打开工作流应用…</span>
    </div>

    <div v-else-if="loadError || !session?.ready" class="agentwork-state is-error">
      <div class="agentwork-state-card">
        <div class="agentwork-state-title">工作流应用暂不可用</div>
        <div class="agentwork-state-message">{{ loadError || session?.message || '嵌入会话未就绪' }}</div>
        <div class="agentwork-state-actions">
          <button class="btn primary" @click="retrySession">重试</button>
          <button v-if="session?.baseUrl" class="btn ghost" @click="openPortal">新窗口打开</button>
        </div>
      </div>
    </div>

    <template v-else>
      <div v-if="!iframeLoaded" class="agentwork-state agentwork-loading-mask">
        <span class="agentwork-spinner" />
        <span>工作流应用加载中…</span>
      </div>
      <iframe
        ref="iframeRef"
        :key="frameNonce"
        class="agentwork-frame"
        :src="session.embedUrl"
        title="工作流应用"
        allow="clipboard-read; clipboard-write; fullscreen"
        @load="handleFrameLoad"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import {
  createAgentWorkEmbedSession,
  type AgentWorkEmbedSession
} from '@/api/agentwork'

const EMBED_AUTH_REQUEST_MESSAGE = 'AGENTWORK_EMBED_AUTH_REQUIRED'
const EMBED_READY_MESSAGE = 'AGENTWORK_EMBED_READY'
const MAX_RENEWALS = 3
const RENEWAL_WINDOW_MS = 60_000
/** 旧版 AgentWork 未发送 ready 消息时，iframe load 后兜底显示页面。 */
const READY_FALLBACK_MS = 3_000

const loading = ref(true)
const iframeLoaded = ref(false)
const loadError = ref('')
const session = ref<AgentWorkEmbedSession | null>(null)
const iframeRef = ref<HTMLIFrameElement | null>(null)
const frameNonce = ref(0)

let renewing = false
let readyFallbackTimer: ReturnType<typeof setTimeout> | undefined
const renewalTimes: number[] = []

function clearReadyFallback() {
  if (readyFallbackTimer) {
    clearTimeout(readyFallbackTimer)
    readyFallbackTimer = undefined
  }
}

function allowedOrigin(): string | null {
  if (!session.value?.baseUrl) return null
  try {
    return new URL(session.value.baseUrl).origin
  } catch {
    return null
  }
}

async function loadSession() {
  loading.value = true
  iframeLoaded.value = false
  clearReadyFallback()
  loadError.value = ''
  try {
    session.value = await createAgentWorkEmbedSession()
    frameNonce.value += 1
  } catch (error) {
    session.value = null
    loadError.value = error instanceof Error ? error.message : '嵌入会话申请失败'
  } finally {
    loading.value = false
  }
}

async function renewSession() {
  if (renewing || loading.value) return
  if (!session.value?.ready) return

  const now = Date.now()
  while (renewalTimes.length > 0 && now - renewalTimes[0] > RENEWAL_WINDOW_MS) {
    renewalTimes.shift()
  }
  if (renewalTimes.length >= MAX_RENEWALS) {
    loadError.value = '嵌入登录状态连续失效，请刷新本页或联系管理员检查 AgentWork 会话配置'
    iframeLoaded.value = false
    return
  }

  renewalTimes.push(now)
  renewing = true
  try {
    await loadSession()
  } finally {
    renewing = false
  }
}

function retrySession() {
  renewalTimes.length = 0
  void loadSession()
}

function handleFrameLoad() {
  clearReadyFallback()
  // 新版源站会在票据兑换成功后发送 READY；这里仅作为静态资源/旧版本兜底。
  readyFallbackTimer = setTimeout(() => {
    iframeLoaded.value = true
  }, READY_FALLBACK_MS)
}

function handleEmbedMessage(event: MessageEvent) {
  if (
    event.data?.type !== EMBED_AUTH_REQUEST_MESSAGE &&
    event.data?.type !== EMBED_READY_MESSAGE
  ) {
    return
  }

  const origin = allowedOrigin()
  if (!origin || event.origin !== origin) return
  if (!iframeRef.value || event.source !== iframeRef.value.contentWindow) return

  if (event.data.type === EMBED_READY_MESSAGE) {
    clearReadyFallback()
    iframeLoaded.value = true
    return
  }

  iframeLoaded.value = false
  clearReadyFallback()
  void renewSession()
}

function openPortal() {
  const url = session.value?.baseUrl
  if (url) {
    window.open(url, '_blank', 'noopener,noreferrer')
  }
}

onMounted(() => {
  window.addEventListener('message', handleEmbedMessage)
  void loadSession()
})

onBeforeUnmount(() => {
  window.removeEventListener('message', handleEmbedMessage)
  clearReadyFallback()
})
</script>

<style scoped>
.agentwork-page {
  width: calc(100% + 48px);
  height: calc(100vh - 55px);
  min-height: 520px;
  margin: -20px -24px;
  background: #fff;
}

.agentwork-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  background: #fff;
}

.agentwork-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  width: 100%;
  height: 100%;
  color: #5b6472;
  font-size: 14px;
  background: #f7f9fc;
}

.agentwork-loading-mask {
  position: absolute;
  inset: 0;
  z-index: 1;
  background: #fff;
}

.agentwork-page {
  position: relative;
}

.agentwork-state.is-error {
  padding: 24px;
}

.agentwork-state-card {
  width: min(460px, 100%);
  padding: 28px;
  border: 1px solid #e3e8ef;
  border-radius: 14px;
  background: #fff;
  text-align: center;
  box-shadow: 0 12px 30px rgba(15, 23, 42, 0.08);
}

.agentwork-state-title {
  color: #1f2937;
  font-size: 17px;
  font-weight: 600;
}

.agentwork-state-message {
  margin: 12px 0 20px;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.7;
  word-break: break-word;
}

.agentwork-state-actions {
  display: flex;
  justify-content: center;
  gap: 12px;
}

.agentwork-spinner {
  width: 18px;
  height: 18px;
  border: 2px solid #cfe4f2;
  border-top-color: #2d9ed7;
  border-radius: 50%;
  animation: agentwork-spin 0.8s linear infinite;
}

@keyframes agentwork-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
