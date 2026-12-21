<template>
  <div class="card">
    <h3>
      安全策略
      <span class="pol-head-actions">
        <button class="btn ghost small" @click="openHistory">历史版本</button>
      </span>
    </h3>
    <div class="um-note">
      策略变更即时生效，并记入审计日志（含变更前后值）。安全策略配置权归安全管理员，系统管理员无此权限。
    </div>

    <div class="pol-grid">
      <div class="pol-block">
        <h4><i></i>口令策略</h4>
        <div class="pol-row">
          <span class="k">最小长度</span>
          <span class="v"><input v-model.number="form.passwordMinLength" type="number" min="6" max="32" /></span>
          <span class="unit">位</span>
        </div>
        <div class="pol-row">
          <span class="k">复杂度</span>
          <span class="v">
            <select v-model="form.passwordComplexity">
              <option v-for="item in options('password_complexity')" :key="item.code" :value="item.code">
                {{ item.name }}
              </option>
            </select>
          </span>
        </div>
        <div class="pol-row">
          <span class="k">有效期</span>
          <span class="v"><input v-model.number="form.passwordExpireDays" type="number" min="0" /></span>
          <span class="unit">天</span>
        </div>
        <div class="pol-row">
          <span class="k">历史口令</span>
          <span class="v"><input v-model.number="form.passwordHistoryCount" type="number" min="0" /></span>
          <span class="unit">次内不得重</span>
        </div>
        <div class="pol-row">
          <span class="k">首次登录改密</span>
          <span class="v">
            <select v-model.number="form.forceChangeFirstLogin">
              <option :value="1">开启</option>
              <option :value="0">关闭</option>
            </select>
          </span>
        </div>
      </div>

      <div class="pol-block">
        <h4><i></i>登录与锁定策略</h4>
        <div class="pol-row">
          <span class="k">失败锁定阈值</span>
          <span class="v"><input v-model.number="form.loginFailThreshold" type="number" min="1" /></span>
          <span class="unit">次</span>
        </div>
        <div class="pol-row">
          <span class="k">锁定时长</span>
          <span class="v"><input v-model.number="form.lockMinutes" type="number" min="1" /></span>
          <span class="unit">分钟</span>
        </div>
        <div class="pol-row">
          <span class="k">失败计数清零</span>
          <span class="v"><input v-model.number="failResetHours" type="number" min="0.5" step="0.5" /></span>
          <span class="unit">小时</span>
        </div>
        <div class="pol-row">
          <span class="k">解锁须填原因</span>
          <span class="v">
            <select v-model.number="form.unlockReasonRequired">
              <option :value="1">开启</option>
              <option :value="0">关闭</option>
            </select>
          </span>
        </div>
        <div class="pol-row">
          <span class="k">验证码</span>
          <span class="v">
            <select v-model.number="form.captchaEnabled">
              <option :value="1">开启</option>
              <option :value="0">关闭</option>
            </select>
          </span>
        </div>
      </div>
    </div>

    <div class="pol-block pol-wide">
      <h4><i></i>会话与登录方式</h4>
      <div class="pol-rows-2">
        <div class="pol-row">
          <span class="k">空闲超时</span>
          <span class="v"><input v-model.number="form.sessionIdleMinutes" type="number" min="1" /></span>
          <span class="unit">分钟</span>
        </div>
        <div class="pol-row">
          <span class="k">并发会话</span>
          <span class="v"><input v-model.number="form.concurrentSessionLimit" type="number" min="1" /></span>
          <span class="unit">个</span>
        </div>
        <div class="pol-row">
          <span class="k">登录方式</span>
          <span class="v">
            <select v-model="form.loginMode">
              <option v-for="item in options('login_mode')" :key="item.code" :value="item.code">
                {{ item.name }}
              </option>
            </select>
          </span>
        </div>
        <div class="pol-row">
          <span class="k">登录审计</span>
          <span class="v">
            <select v-model="form.loginAuditScope">
              <option v-for="item in options('login_audit_scope')" :key="item.code" :value="item.code">
                {{ item.name }}
              </option>
            </select>
          </span>
        </div>
      </div>
    </div>

    <div class="pol-actions">
      <button class="btn primary small" :disabled="saving" @click="save">
        {{ saving ? '保存中…' : '保存策略' }}
      </button>
      <button class="btn ghost small" @click="restoreLast">恢复上次保存</button>
    </div>
  </div>

  <div v-if="historyVisible" class="modal-mask">
    <div class="modal" style="width: 720px">
      <div class="modal-head">
        <span>安全策略历史版本</span>
        <span class="x" @click="historyVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="um-note">每次保存均生成新版本；恢复历史版本会以该版本内容生成新的当前版本，并记入审计日志。</div>
        <table class="pol-tb">
          <thead>
            <tr>
              <th style="width: 12%">版本</th>
              <th style="width: 20%">保存时间</th>
              <th style="width: 14%">操作人</th>
              <th style="width: 34%">变更说明</th>
              <th style="width: 10%">状态</th>
              <th style="width: 10%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in versions" :key="item.id">
              <td>V{{ item.version }}</td>
              <td>{{ item.createTime }}</td>
              <td>{{ item.operator || '—' }}</td>
              <td>{{ item.changeReason || '—' }}</td>
              <td>
                <span class="tag" :class="item.currentFlag === 1 ? 'green' : 'gray'">
                  {{ item.currentFlag === 1 ? '当前生效' : '历史' }}
                </span>
              </td>
              <td>
                <a v-if="item.currentFlag !== 1" @click="restore(item.version)">恢复</a>
                <span v-else>—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="historyVisible = false">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchDicts } from '@/api/system'
import {
  fetchPolicyVersions,
  fetchSecurityPolicy,
  restorePolicyVersion,
  saveSecurityPolicy
} from '@/api/security'

const dicts = ref<Record<string, any[]>>({})
const form = reactive<any>({
  passwordMinLength: 8,
  passwordComplexity: 'THREE_OF_FOUR',
  passwordExpireDays: 90,
  passwordHistoryCount: 2,
  forceChangeFirstLogin: 1,
  loginFailThreshold: 5,
  lockMinutes: 30,
  failResetMinutes: 1440,
  unlockReasonRequired: 1,
  captchaEnabled: 1,
  sessionIdleMinutes: 30,
  concurrentSessionLimit: 1,
  loginMode: 'SSO_AND_LOCAL',
  loginAuditScope: 'ALL'
})
const savedPolicy = ref<any>({})
const versions = ref<any[]>([])
const historyVisible = ref(false)
const saving = ref(false)

// 失败计数清零周期后端按分钟存储，页面按小时展示（与原型口径一致）
const failResetHours = computed({
  get: () => {
    const minutes = Number(form.failResetMinutes)
    return Number.isFinite(minutes) ? Math.round((minutes / 60) * 100) / 100 : 0
  },
  set: (hours: number) => {
    const value = Number(hours)
    form.failResetMinutes = Number.isFinite(value) ? Math.max(1, Math.round(value * 60)) : 0
  }
})

function options(type: string) {
  return dicts.value[type] || []
}

async function load() {
  const policy = await fetchSecurityPolicy()
  Object.assign(form, policy)
  savedPolicy.value = { ...policy }
}

function restoreLast() {
  Object.assign(form, savedPolicy.value)
  ElMessage.info('已恢复为上次保存的策略')
}

async function save() {
  saving.value = true
  try {
    await saveSecurityPolicy({ ...form, changeReason: '安全策略页面保存' })
    ElMessage.success('安全策略已保存并即时生效')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function openHistory() {
  versions.value = await fetchPolicyVersions()
  historyVisible.value = true
}

async function restore(version: number) {
  try {
    await ElMessageBox.confirm(`确认将 V${version} 的内容恢复为新的当前策略？`, '恢复历史版本', {
      confirmButtonText: '确认恢复',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  await restorePolicyVersion(version)
  ElMessage.success(`已恢复 V${version}，并生成新的当前版本`)
  historyVisible.value = false
  await load()
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts([
      'password_complexity',
      'login_mode',
      'login_audit_scope'
    ])
  } catch {
    dicts.value = {}
  }
  await load()
})
</script>

<style scoped>
.um-note {
  font-size: 12.5px;
  color: #6b7280;
  background: #f7f9fc;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 12px;
  line-height: 1.7;
}
</style>
