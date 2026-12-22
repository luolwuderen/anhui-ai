<template>
  <div class="page">
    <div class="card">
      <h3>
        中间库数据交换与结果回传
        <button v-perm="'sync:config'" class="btn ghost small" style="margin-left: auto" @click="openConfig">
          对接配置
        </button>
        <button v-perm="'sync:pull'" class="btn primary small" :disabled="pulling" @click="doPull">
          {{ pulling ? '同步中…' : '从中间库同步' }}
        </button>
        <button v-perm="'sync:push'" class="btn ghost small" :disabled="pushing" @click="doPush">
          {{ pushing ? '回传中…' : '立即回传' }}
        </button>
        <button
          v-perm="'sync:push'"
          class="btn ghost small"
          :disabled="retrying || !overview?.retryableResults"
          @click="doRetry"
        >
          {{ retrying ? '重推中…' : '重推失败' }}
        </button>
      </h3>

      <div class="sync-line">
        <div class="sync-box" style="background: #8a6d3b">
          一体化系统<span>区县申报 / 上报地市</span>
        </div>
        <div class="sync-arrow">➜</div>
        <div class="sync-box" style="background: #1f7a8c">
          中间库<span>归集上报项目数据</span>
        </div>
        <div class="sync-arrow">➜</div>
        <div class="sync-box" style="background: #1b7fb8">
          智能审核系统<span>地市审核 / 省厅审核</span>
        </div>
        <div class="sync-arrow">➜</div>
        <div class="sync-box" style="background: #993556">
          结果回传<span>中间库 → 一体化系统</span>
        </div>
      </div>

      <div class="sync-meta">
        <span>抽取水位：{{ cursorText('PROJECT_REVIEW') }}</span>
        <span>待抽取候选：<b>{{ overview?.pendingProjects ?? 0 }}</b> 个</span>
        <span>回传水位：{{ cursorText('REVIEW_RESULT') }}</span>
        <span>待回传结果：<b>{{ overview?.pendingResults ?? 0 }}</b> 个</span>
        <span>失败待重推：<b>{{ overview?.retryableResults ?? 0 }}</b> 个</span>
      </div>

      <div class="toolbar">
        <input
          v-model="query.keyword"
          class="search"
          placeholder="项目名称 / 项目编码"
          @keydown.enter="search"
        />
        <select v-model="query.batch" class="sync-select" @change="search">
          <option value="">全部申报批次</option>
          <option v-for="item in batches" :key="item" :value="item">{{ item }}</option>
        </select>
        <select v-model="query.direction" class="sync-select" style="width: 146px" @change="search">
          <option value="">全部方向</option>
          <option value="INBOUND">中间库 → 智能审核（获取上报项目）</option>
          <option value="OUTBOUND">智能审核 → 回传（上报 / 回传一体化）</option>
        </select>
        <select v-model="query.status" class="sync-select" style="width: 120px" @change="search">
          <option value="">全部状态</option>
          <option value="SUCCESS">成功</option>
          <option value="PARTIAL">部分成功</option>
          <option value="FAILED">失败</option>
        </select>
        <button class="btn ghost small" @click="search">查询</button>
        <button class="btn ghost small" @click="reset">重置</button>
      </div>

      <table>
        <thead>
          <tr>
            <th style="width: 150px">同步时间</th>
            <th>项目</th>
            <th style="width: 150px">申报批次</th>
            <th style="width: 132px">方向</th>
            <th style="width: 120px">状态</th>
            <th style="width: 74px">日志</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>{{ formatTime(row.createTime) }}</td>
            <td>
              <template v-if="row.projectCode || row.projectName">
                <span class="proj-code">{{ row.projectCode || '—' }}</span>
                <span class="proj-name">{{ row.projectName || '—' }}</span>
              </template>
              <span v-else class="muted">批次汇总</span>
            </td>
            <td>{{ row.projectBatch || '—' }}</td>
            <td>
              <span class="tag" :class="row.direction === 'INBOUND' ? 'blue' : 'purple'">
                {{ directionText(row.direction) }}
              </span>
            </td>
            <td>
              <span class="tag" :class="statusColor(row.status)">{{ statusText(row.status) }}</span>
            </td>
            <td><a @click="openLog(row)">查看</a></td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="6" style="text-align: center; color: #9ca3af; padding: 28px">暂无符合条件的同步记录</td>
          </tr>
          <tr v-if="loading">
            <td colspan="6" style="text-align: center; color: #9ca3af; padding: 28px">加载中…</td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span class="pg-t">共 {{ total }} 条</span>
        <span class="pg-s"
          >每页
          <select v-model.number="query.pageSize" @change="search">
            <option :value="10">10</option>
            <option :value="20">20</option>
            <option :value="50">50</option>
          </select>
          条</span
        >
        <button class="pg-b" :disabled="query.pageNum <= 1" @click="onPage(query.pageNum - 1)">‹</button>
        <button
          v-for="page in pageList"
          :key="page"
          class="pg-b"
          :class="{ on: page === query.pageNum }"
          @click="onPage(page)"
        >
          {{ page }}
        </button>
        <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="onPage(query.pageNum + 1)">›</button>
      </div>
    </div>

    <div v-if="logState.show" class="modal-mask" @click.self="logState.show = false">
      <div class="modal" style="width: 600px">
        <div class="modal-head">
          同步日志 — {{ logState.row?.projectCode || logState.row?.batchNo }}
          <span class="x" @click="logState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <table class="yh-tb">
            <tbody>
              <tr>
                <td style="width: 110px; color: #6b7280">同步项目</td>
                <td>
                  <template v-if="logState.row?.projectName">
                    {{ logState.row?.projectCode }} · {{ logState.row?.projectName }}
                  </template>
                  <span v-else class="muted">批次汇总（未关联具体项目）</span>
                </td>
              </tr>
              <tr><td style="color: #6b7280">申报批次</td><td>{{ logState.row?.projectBatch || '—' }}</td></tr>
              <tr><td style="color: #6b7280">批次号</td><td>{{ logState.row?.batchNo }}</td></tr>
              <tr><td style="color: #6b7280">业务类型</td><td>{{ bizTypeText(logState.row?.bizType) }}</td></tr>
              <tr><td style="color: #6b7280">同步方向</td><td>{{ directionText(logState.row?.direction) }}</td></tr>
              <tr><td style="color: #6b7280">触发方式</td><td>{{ triggerText(logState.row?.triggerType) }}</td></tr>
              <tr>
                <td style="color: #6b7280">同步结果</td>
                <td>
                  <span class="tag" :class="statusColor(logState.row?.status)">{{ statusText(logState.row?.status) }}</span>
                  <span v-if="logState.row?.reviewResult" style="margin-left: 8px">
                    评审结论 {{ resultText(logState.row?.reviewResult) }}
                  </span>
                </td>
              </tr>
              <tr><td style="color: #6b7280">开始时间</td><td>{{ formatTime(logState.row?.startTime) }}</td></tr>
              <tr><td style="color: #6b7280">结束时间</td><td>{{ formatTime(logState.row?.endTime) }}</td></tr>
              <tr><td style="color: #6b7280">说明</td><td>{{ logState.row?.message || '—' }}</td></tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="logState.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="configState.show" class="modal-mask" @click.self="configState.show = false">
      <div class="modal" style="width: 560px">
        <div class="modal-head">
          一体化对接配置
          <span class="x" @click="configState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cfg-row">
            <label>接入地址</label>
            <input v-model="configState.form.baseUrl" class="cfg-input" placeholder="https://" />
          </div>
          <div class="cfg-row">
            <label>鉴权方式</label>
            <select v-model="configState.form.authType" class="cfg-input">
              <option value="HMAC">AK/SK 签名（SM3-HMAC）</option>
              <option value="BEARER">Bearer Token</option>
              <option value="NONE">不鉴权</option>
            </select>
          </div>
          <div class="cfg-row">
            <label>应用标识</label>
            <input v-model="configState.form.appKey" class="cfg-input" />
          </div>
          <div class="cfg-row">
            <label>应用密钥</label>
            <input
              v-model="configState.form.appSecret"
              class="cfg-input"
              type="password"
              :placeholder="configState.masked"
            />
          </div>
          <div class="cfg-row">
            <label>超时（毫秒）</label>
            <input v-model.number="configState.form.timeoutMs" class="cfg-input" type="number" min="1000" max="120000" />
          </div>
          <div class="cfg-row">
            <label>回传批量</label>
            <input v-model.number="configState.form.batchSize" class="cfg-input" type="number" min="1" max="500" />
          </div>
          <div class="cfg-row">
            <label>启用对接</label>
            <input v-model="configState.form.enabled" type="checkbox" />
          </div>
          <div class="cfg-row">
            <label>备注</label>
            <input v-model="configState.form.remark" class="cfg-input" />
          </div>
          <div v-if="configState.testResult" class="cfg-result" :class="configState.testOk ? 'ok' : 'bad'">
            {{ configState.testResult }}
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" :disabled="configState.testing" @click="testConfig">
            {{ configState.testing ? '测试中…' : '连通性测试' }}
          </button>
          <button class="btn primary" :disabled="configState.saving" @click="saveConfig">
            {{ configState.saving ? '保存中…' : '保存' }}
          </button>
          <button class="btn ghost" @click="configState.show = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  fetchSyncBatches,
  fetchSyncConfig,
  fetchSyncLogs,
  fetchSyncOverview,
  pullSync,
  pushSync,
  retrySyncPush,
  saveSyncConfig,
  testSyncConfig,
} from '@/api/sync'
import { toast } from '@/utils/feedback'

const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const pulling = ref(false)
const pushing = ref(false)
const retrying = ref(false)
const overview = ref<any>(null)
const batches = ref<string[]>([])
const query = reactive({ keyword: '', batch: '', direction: '', status: '', pageNum: 1, pageSize: 10 })
const logState = reactive<{ show: boolean; row: any }>({ show: false, row: null })
const configState = reactive({
  show: false,
  saving: false,
  testing: false,
  masked: '',
  testOk: false,
  testResult: '',
  form: {
    baseUrl: '',
    authType: 'HMAC',
    appKey: '',
    appSecret: '',
    timeoutMs: 10000,
    batchSize: 50,
    enabled: false,
    remark: '',
  },
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})

function formatTime(value?: string) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 16)
}

function cursorText(bizType: string) {
  return overview.value?.cursors?.find((item: any) => item.bizType === bizType)?.cursorValue || '—'
}

function directionText(value?: string) {
  return value === 'INBOUND' ? '中间库 → 智能审核' : value === 'OUTBOUND' ? '审核结果回传' : '—'
}

function bizTypeText(value?: string) {
  return value === 'PROJECT_REVIEW' ? '上报项目获取' : value === 'REVIEW_RESULT' ? '审核结果回传' : '—'
}

function triggerText(value?: string) {
  return value === 'AUTO' ? '自动' : value === 'MANUAL' ? '手动' : value === 'RETRY' ? '重试' : '—'
}

function statusText(value?: string) {
  return value === 'SUCCESS' ? '成功' : value === 'PARTIAL' ? '部分成功' : value === 'FAILED' ? '失败' : '—'
}

function statusColor(value?: string) {
  return value === 'SUCCESS' ? 'green' : value === 'PARTIAL' ? 'amber' : 'red'
}

function resultText(value?: string) {
  return value === 'PASS' ? '通过' : value === 'FAIL' ? '不通过' : value === 'INSUFFICIENT' ? '材料不足' : '—'
}

async function loadOverview() {
  overview.value = await fetchSyncOverview()
}

async function loadBatches() {
  try {
    batches.value = (await fetchSyncBatches()) || []
  } catch {
    batches.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const data = await fetchSyncLogs({ ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  load()
}

function onPage(page: number) {
  query.pageNum = page
  load()
}

function reset() {
  query.keyword = ''
  query.batch = ''
  query.direction = ''
  query.status = ''
  search()
}

function openLog(row: any) {
  logState.row = row
  logState.show = true
}

async function doPull() {
  pulling.value = true
  try {
    const log = await pullSync()
    toast(log.message || '抽取完成')
    await Promise.all([loadOverview(), loadBatches(), load()])
  } finally {
    pulling.value = false
  }
}

async function doPush() {
  pushing.value = true
  try {
    const log = await pushSync()
    toast(log.message || '回传完成')
    await Promise.all([loadOverview(), loadBatches(), load()])
  } finally {
    pushing.value = false
  }
}

async function doRetry() {
  retrying.value = true
  try {
    const log = await retrySyncPush()
    toast(log.message || '重推完成')
    await Promise.all([loadOverview(), loadBatches(), load()])
  } finally {
    retrying.value = false
  }
}

async function openConfig() {
  configState.show = true
  configState.testResult = ''
  const data = await fetchSyncConfig()
  Object.assign(configState.form, {
    baseUrl: data.baseUrl || '',
    authType: data.authType || 'HMAC',
    appKey: data.appKey || '',
    appSecret: '',
    timeoutMs: data.timeoutMs || 10000,
    batchSize: data.batchSize || 50,
    enabled: !!data.enabled,
    remark: data.remark || '',
  })
  configState.masked = data.appSecretMasked || ''
}

async function saveConfig() {
  configState.saving = true
  try {
    const data = await saveSyncConfig({ ...configState.form })
    configState.masked = data.appSecretMasked || ''
    configState.form.appSecret = ''
    toast('对接配置已保存')
  } finally {
    configState.saving = false
  }
}

async function testConfig() {
  configState.testing = true
  try {
    const data = await testSyncConfig()
    configState.testOk = !!data.success
    configState.testResult = data.message || ''
    toast(data.message || '连通性测试完成')
  } finally {
    configState.testing = false
  }
}

onMounted(() => {
  loadOverview()
  loadBatches()
  load()
})
</script>

<style scoped>
.sync-box span {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  opacity: 0.88;
}

.sync-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  margin: 10px 0 4px;
  font-size: 12.5px;
  color: #6b7280;
}

.sync-meta b {
  color: #185fa5;
  font-weight: 600;
}

.sync-select {
  width: 150px;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  font-family: inherit;
}

.proj-code {
  font-weight: 600;
  color: #374151;
  margin-right: 6px;
}

.proj-name {
  color: #4b5563;
}

.muted {
  color: #9ca3af;
}

.cfg-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: #4b5563;
}

.cfg-row label {
  width: 96px;
  text-align: right;
  color: #6b7280;
}

.cfg-input {
  flex: 1;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  font-family: inherit;
}

.cfg-result {
  margin-top: 6px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12.5px;
  line-height: 1.6;
}

.cfg-result.ok {
  background: #ecfdf5;
  color: #0f6e56;
}

.cfg-result.bad {
  background: #fef2f2;
  color: #b91c1c;
}
</style>
