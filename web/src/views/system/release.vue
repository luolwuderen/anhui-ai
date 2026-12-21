<template>
  <div class="rel-card">
    <div>
      <div class="v">{{ overview.currentVersion || '—' }}</div>
      <div class="m">
        {{ fmt(overview.publishTime) || '暂无发布' }} · {{ overview.publisher || '—' }} · {{ overview.currentEnv || '生产环境' }}
      </div>
    </div>
    <div class="kv">
      <div>
        <b>{{ overview.releaseCount || 0 }}</b>
        <span>发布记录</span>
      </div>
      <div>
        <b>{{ overview.rollbackableCount || 0 }}</b>
        <span>可回滚版本</span>
      </div>
      <div>
        <b>{{ overview.backupCount || 0 }}</b>
        <span>保留备份</span>
      </div>
      <div>
        <b>{{ overview.successRate || 0 }}%</b>
        <span>发布成功率</span>
      </div>
    </div>
  </div>

  <div class="card">
    <h3>
      版本发布记录
      <span class="h3-acts">
        <button class="btn primary small" v-perm="'system:release:publish'" @click="openPublish">发起发布</button>
        <button
          class="btn ghost small"
          v-perm="'system:release:rollback'"
          :disabled="!previousVersion"
          @click="rollback(previousVersion)"
        >
          回滚上一版本
        </button>
      </span>
    </h3>
    <div class="um-note">
      发布流程：<b>提交发布申请 → 安全管理员复核 → 备份当前库 → 停机窗口灰度 → 全量升级 → 验证回滚点</b>。每次发布自动生成数据库与配置快照。
    </div>
    <table>
      <thead>
        <tr>
          <th style="width: 12%">版本号</th>
          <th style="width: 15%">发布时间</th>
          <th style="width: 11%">发布人</th>
          <th style="width: 36%">变更内容</th>
          <th style="width: 9%">环境</th>
          <th style="width: 9%">结果</th>
          <th style="width: 8%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in releaseRows" :key="row.id">
          <td><b class="ver">{{ row.version }}</b></td>
          <td class="muted">{{ fmt(row.publishTime) || '待发布' }}</td>
          <td>{{ row.publisher || '—' }}</td>
          <td class="content-cell">{{ row.content || '—' }}</td>
          <td>{{ row.env || '生产' }}</td>
          <td>
            <span class="tag" :class="statusColor(row.status)">{{ statusLabel(row.status) }}</span>
          </td>
          <td>
            <span class="op-cell">
              <button class="btn ghost small" @click="openDetail(row)">详情</button>
              <button
                v-if="row.status === 'SUCCESS'"
                class="btn ghost small"
                v-perm="'system:release:rollback'"
                @click="rollback(row.version)"
              >
                回滚
              </button>
            </span>
          </td>
        </tr>
        <tr v-if="!releaseRows.length"><td colspan="7" class="empty-cell">暂无发布记录</td></tr>
      </tbody>
    </table>
    <div class="pager">
      <span class="pg-t">共 {{ releaseTotal }} 条</span>
      <span class="pg-s">
        <button class="btn ghost small" :disabled="query.pageNum <= 1" @click="prev">上一页</button>
        <span class="pg-cur">{{ query.pageNum }} / {{ totalPages }}</span>
        <button class="btn ghost small" :disabled="query.pageNum >= totalPages" @click="next">下一页</button>
      </span>
    </div>
  </div>

  <div class="card">
    <h3>
      数据备份
      <span class="h3-acts">
        <button class="btn primary small" v-perm="'system:release:backup'" @click="backupNow">立即备份</button>
        <button class="btn ghost small" @click="policyVisible = true">备份策略</button>
      </span>
    </h3>
    <table>
      <thead>
        <tr>
          <th style="width: 18%">备份时间</th>
          <th style="width: 10%">类型</th>
          <th style="width: 10%">大小</th>
          <th style="width: 10%">耗时</th>
          <th style="width: 11%">状态</th>
          <th style="width: 24%">存储位置</th>
          <th style="width: 17%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in backups" :key="row.id">
          <td>{{ fmt(row.backupTime) }}</td>
          <td>{{ row.type }}</td>
          <td>{{ row.size || '—' }}</td>
          <td class="muted">{{ row.duration || '—' }}</td>
          <td>
            <span class="tag" :class="backupColor(row.status)">{{ backupLabel(row.status) }}</span>
          </td>
          <td class="muted">{{ row.location || '—' }}</td>
          <td>
            <span class="op-cell">
              <button
                v-if="row.status === 'SUCCESS' && row.type === '全量'"
                class="btn ghost small"
                v-perm="'system:release:restore'"
                @click="restore(row)"
              >
                恢复
              </button>
              <button class="btn ghost small" @click="openBackupDetail(row)">说明</button>
            </span>
          </td>
        </tr>
        <tr v-if="!backups.length"><td colspan="7" class="empty-cell">暂无备份记录</td></tr>
      </tbody>
    </table>
    <div class="warn-box">
      备份文件<b>异地存储</b>，恢复操作须由系统管理员发起、安全管理员复核，恢复行为记入审计日志。
    </div>
  </div>

  <div v-if="publishVisible" class="modal-mask">
    <div class="modal" style="width: 560px">
      <div class="modal-head">
        <span>发起发布</span>
        <span class="x" @click="publishVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="form-grid">
          <div class="field">
            <label>版本号<em>*</em></label>
            <input v-model="publishForm.version" placeholder="如 V1.1.1" />
          </div>
          <div class="field">
            <label>目标环境<em>*</em></label>
            <select v-model="publishForm.env">
              <option value="生产">生产</option>
              <option value="预发布">预发布</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>变更内容<em>*</em></label>
          <textarea v-model="publishForm.content" rows="3" placeholder="一句话说明本次变更范围与影响"></textarea>
        </div>
        <div class="field">
          <label>计划窗口</label>
          <input v-model="publishForm.window" placeholder="如 2026-11-20 22:00 - 23:00" />
        </div>
        <div class="form-note">
          提交后进入<b>待复核</b>，须安全管理员复核通过并自动备份当前库后，方可在停机窗口执行升级。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="publishVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitPublish">
          {{ saving ? '提交中…' : '提交申请' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="detailVisible" class="modal-mask">
    <div class="modal" style="width: 680px">
      <div class="modal-head">
        <span>发布详情 · {{ detail?.version }}</span>
        <span class="x" @click="detailVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="detail-grid">
          <div><label>版本号</label><span>{{ detail?.version || '—' }}</span></div>
          <div><label>发布时间</label><span>{{ fmt(detail?.publishTime) || '待发布' }}</span></div>
          <div><label>发布人</label><span>{{ detail?.publisher || '—' }}</span></div>
          <div><label>环境</label><span>{{ detail?.env || '—' }}</span></div>
        </div>
        <div class="detail-content"><b>变更内容：</b>{{ detail?.content || '—' }}</div>
        <table class="detail-table">
          <thead>
            <tr>
              <th style="width: 24%">发布阶段</th>
              <th style="width: 22%">结果</th>
              <th style="width: 54%">说明</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="step in detailSteps" :key="step.name">
              <td>{{ step.name }}</td>
              <td>
                <span class="tag" :class="step.color">{{ step.label }}</span>
              </td>
              <td class="muted">{{ step.note }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="detailVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="policyVisible" class="modal-mask">
    <div class="modal" style="width: 520px">
      <div class="modal-head">
        <span>备份策略</span>
        <span class="x" @click="policyVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="policy-lines">
          <div><b>内网核心库</b>：每日 02:00 全量 + 实时增量（binlog）</div>
          <div><b>外网库</b>：每日 02:30 全量</div>
          <div><b>配置与附件</b>：随全量备份一并快照</div>
          <div><b>存储</b>：政务云内网存储 + 异地灾备（双副本）</div>
          <div><b>保留</b>：保留最近 7 份全量，超期自动清理</div>
          <div><b>恢复演练</b>：每季度 1 次，演练记录归档</div>
        </div>
        <div class="form-note">
          备份策略为系统级配置，如需调整请联系实施方在运维后台修改，变更须记入变更单与审计日志。
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn primary small" @click="policyVisible = false">关闭</button>
      </div>
    </div>
  </div>

  <div v-if="backupDetailVisible" class="modal-mask">
    <div class="modal" style="width: 480px">
      <div class="modal-head">
        <span>备份说明</span>
        <span class="x" @click="backupDetailVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="policy-lines">
          <div><b>备份时间</b>：{{ fmt(backupDetail?.backupTime) }}</div>
          <div><b>类型</b>：{{ backupDetail?.type }}</div>
          <div><b>状态</b>：{{ backupLabel(backupDetail?.status) }}</div>
          <div><b>存储位置</b>：{{ backupDetail?.location || '—' }}</div>
          <div><b>操作人</b>：{{ backupDetail?.operator || '—' }}</div>
          <div><b>说明</b>：{{ backupDetail?.remark || '—' }}</div>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="backupDetailVisible = false">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createBackup,
  fetchBackups,
  fetchReleaseOverview,
  fetchReleaseRecords,
  publishRelease,
  restoreBackup,
  rollbackRelease
} from '@/api/system'

const overview = ref<any>({})
const releaseRows = ref<any[]>([])
const releaseTotal = ref(0)
const backups = ref<any[]>([])
const query = reactive({ pageNum: 1, pageSize: 10 })

const publishVisible = ref(false)
const publishForm = reactive({ version: '', env: '生产', content: '', window: '' })
const detailVisible = ref(false)
const detail = ref<any>(null)
const policyVisible = ref(false)
const backupDetailVisible = ref(false)
const backupDetail = ref<any>(null)
const saving = ref(false)

const totalPages = computed(() => Math.max(1, Math.ceil(releaseTotal.value / query.pageSize)))
const successVersions = computed(() => releaseRows.value.filter((row) => row.status === 'SUCCESS').map((row) => row.version))
const previousVersion = computed(() => successVersions.value[1] || '')

const detailSteps = computed(() => {
  const row = detail.value
  if (!row) {
    return []
  }
  const pending = row.status === 'PENDING'
  return [
    {
      name: '提交发布申请',
      label: '完成',
      color: 'blue',
      note: `${row.publisher || '系统'} 提交 ${row.version}`
    },
    {
      name: '安全管理员复核',
      label: pending ? '待复核' : '通过',
      color: pending ? 'amber' : 'green',
      note: pending ? '等待安全管理员复核变更清单与回滚点' : '复核变更清单与回滚点'
    },
    {
      name: '备份当前库',
      label: pending ? '未开始' : '完成',
      color: pending ? 'gray' : 'blue',
      note: '自动生成数据库与配置快照'
    },
    {
      name: '灰度与全量升级',
      label: pending ? '未开始' : row.status === 'FAILED' ? '失败' : '完成',
      color: pending ? 'gray' : row.status === 'FAILED' ? 'red' : 'green',
      note: row.status === 'FAILED' ? '升级失败，已按回滚点恢复' : '灰度验证后全量升级'
    },
    {
      name: '验证回滚点',
      label: pending ? '未开始' : '通过',
      color: pending ? 'gray' : 'green',
      note: row.rollbackFrom ? `回滚目标 ${row.rollbackFrom}` : '回滚脚本已就绪'
    }
  ]
})

function fmt(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : value
}

function statusLabel(status: string) {
  return { PENDING: '待复核', SUCCESS: '成功', FAILED: '失败' }[status] || status || '—'
}

function statusColor(status: string) {
  return { PENDING: 'amber', SUCCESS: 'green', FAILED: 'red' }[status] || 'gray'
}

function backupLabel(status: string) {
  return { RUNNING: '进行中', SUCCESS: '成功', FAILED: '失败' }[status] || status || '—'
}

function backupColor(status: string) {
  return { RUNNING: 'amber', SUCCESS: 'green', FAILED: 'red' }[status] || 'gray'
}

async function loadOverview() {
  overview.value = (await fetchReleaseOverview()) || {}
}

async function loadReleases() {
  const data = await fetchReleaseRecords({ pageNum: query.pageNum, pageSize: query.pageSize })
  releaseRows.value = data.records || []
  releaseTotal.value = data.total || 0
}

async function loadBackups() {
  backups.value = (await fetchBackups()) || []
}

async function reloadAll() {
  await Promise.all([loadOverview(), loadReleases(), loadBackups()])
}

function prev() {
  if (query.pageNum > 1) {
    query.pageNum -= 1
    loadReleases()
  }
}

function next() {
  if (query.pageNum < totalPages.value) {
    query.pageNum += 1
    loadReleases()
  }
}

function openPublish() {
  publishForm.version = ''
  publishForm.env = '生产'
  publishForm.content = ''
  publishForm.window = ''
  publishVisible.value = true
}

async function submitPublish() {
  if (!publishForm.version.trim() || !publishForm.content.trim()) {
    ElMessage.warning('版本号与变更内容为必填项')
    return
  }
  saving.value = true
  try {
    const content = publishForm.window.trim()
      ? `${publishForm.content.trim()}（计划窗口：${publishForm.window.trim()}）`
      : publishForm.content.trim()
    await publishRelease({ version: publishForm.version.trim(), env: publishForm.env, content })
    ElMessage.success('发布申请已提交，待安全管理员复核')
    publishVisible.value = false
    await reloadAll()
  } finally {
    saving.value = false
  }
}

async function rollback(version: string) {
  if (!version) {
    return
  }
  await ElMessageBox.confirm(
    `将把系统回滚到 ${version}：当前版本停止服务，数据库恢复到该版本发布前的快照，回滚期间系统不可用。该操作须安全管理员复核。`,
    '确认回滚？',
    { type: 'warning', confirmButtonText: '继续', cancelButtonText: '取消' }
  )
  await ElMessageBox.confirm(
    `再次确认：回滚将覆盖当前数据，且当前版本之后的增量变更需人工补偿。确定执行回滚到 ${version} 吗？`,
    '二次确认回滚？',
    { type: 'error', confirmButtonText: '确认回滚', cancelButtonText: '取消' }
  )
  await rollbackRelease(version)
  ElMessage.success(`已提交回滚到 ${version} 的申请，结果由安全管理员复核后回填`)
  await reloadAll()
}

async function backupNow() {
  await ElMessageBox.confirm(
    '将发起一次全量备份（内网核心库 + 配置库），存储至政务云内网存储与异地灾备。建议在业务低峰期（20:00 之后）执行。确定开始备份吗？',
    '立即备份',
    { type: 'warning', confirmButtonText: '开始备份', cancelButtonText: '取消' }
  )
  await createBackup()
  ElMessage.success('已发起手动全量备份，执行结果由运维回填')
  await reloadAll()
}

async function restore(row: any) {
  await ElMessageBox.confirm(
    `将用 ${fmt(row.backupTime)} 的全量备份覆盖当前数据，恢复期间系统不可用，恢复后该时点之后的业务数据将丢失。须系统管理员发起、安全管理员复核。`,
    '确认恢复数据？',
    { type: 'error', confirmButtonText: '提交恢复', cancelButtonText: '取消' }
  )
  await restoreBackup(row.id)
  ElMessage.success('恢复作业已提交，等待安全管理员复核')
  await reloadAll()
}

function openDetail(row: any) {
  detail.value = row
  detailVisible.value = true
}

function openBackupDetail(row: any) {
  backupDetail.value = row
  backupDetailVisible.value = true
}

onMounted(reloadAll)
</script>

<style scoped>
.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

.op-cell {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
}

.rel-card {
  background: linear-gradient(120deg, #0c447c, #185fa5);
  color: #fff;
  border-radius: 12px;
  padding: 18px 22px;
  display: flex;
  align-items: center;
  gap: 26px;
  margin-bottom: 16px;
  box-shadow: 0 6px 18px rgba(12, 68, 124, 0.18);
}

.rel-card .v {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 1px;
}

.rel-card .m {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.78);
  margin-top: 5px;
}

.rel-card .kv {
  display: flex;
  gap: 30px;
  margin-left: auto;
}

.rel-card .kv div {
  text-align: center;
}

.rel-card .kv b {
  display: block;
  font-size: 15px;
  font-weight: 600;
}

.rel-card .kv span {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.7);
}

.h3-acts {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

.um-note {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px dashed #e2e8f2;
  border-radius: 8px;
  padding: 9px 11px;
  margin-bottom: 12px;
}

.ver {
  font-weight: 500;
}

.muted {
  color: #6b7280;
}

.content-cell {
  font-size: 12px;
  color: #4b5563;
}

.warn-box {
  margin-top: 12px;
  font-size: 12px;
  color: #b7791f;
  background: #fffbf3;
  border: 1px solid #f2e3c8;
  border-radius: 8px;
  padding: 9px 11px;
  line-height: 1.8;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.field em {
  color: #dc2626;
  font-style: normal;
  margin-left: 2px;
}

.form-note {
  margin-top: 12px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.8;
  background: #f8fafc;
  border: 1px dashed #e2e8f2;
  border-radius: 8px;
  padding: 9px 11px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}

.detail-grid > div {
  background: #f8fafc;
  border: 1px solid #edf0f5;
  border-radius: 9px;
  padding: 9px 11px;
}

.detail-grid label {
  display: block;
  font-size: 11px;
  color: #9ca3af;
}

.detail-grid span {
  display: block;
  margin-top: 3px;
  font-size: 13px;
  font-weight: 500;
  color: #1f2937;
}

.detail-content {
  font-size: 12.5px;
  color: #4b5563;
  line-height: 1.9;
  margin-bottom: 12px;
}

.detail-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.detail-table th,
.detail-table td {
  padding: 8px 10px;
  border-bottom: 1px solid #f1f4f8;
  text-align: left;
}

.detail-table th {
  background: #f7f9fc;
  color: #64748b;
  font-weight: 500;
}

.policy-lines {
  font-size: 13px;
  color: #374151;
  line-height: 2.05;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .detail-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
