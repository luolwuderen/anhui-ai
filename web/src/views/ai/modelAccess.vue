<template>
  <div class="card">
    <div class="ma-hd">
      <div>
        <div class="sec-title">模型接入</div>
      </div>
      <div class="ma-ctrl">
        <span class="ma-label">默认供应商</span>
        <select v-model="active" class="ma-select">
          <option v-for="item in providers" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <button class="btn small" :disabled="switching" @click="changeActive">切换</button>
      </div>
    </div>

    <div class="ma-grid">
      <div v-for="item in providers" :key="item.code" class="ma-card">
        <div class="ma-card-hd">
          <span class="ma-name">{{ item.name }}</span>
          <span class="ma-tag" :class="item.usable ? 'ok' : 'off'">
            {{ item.usable ? '可用' : item.apiKeyConfigured ? '已停用' : '待配置密钥' }}
          </span>
          <span v-if="item.code === active" class="ma-tag default">默认</span>
        </div>

        <label class="ma-field">
          <span>接入地址</span>
          <input v-model="item.baseUrl" class="ma-input" placeholder="https://host/v1" />
        </label>
        <div class="ma-models">
          <label class="ma-field">
            <span>快通道</span>
            <input v-model="item.fastModel" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>主力研判</span>
            <input v-model="item.mainModel" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>高风险复核</span>
            <input v-model="item.reviewModel" class="ma-input" />
          </label>
        </div>
        <label class="ma-field">
          <span>API Key</span>
          <input
            v-model="item.newKey"
            type="password"
            class="ma-input"
            autocomplete="new-password"
            :placeholder="item.apiKeyConfigured ? `已配置 ${item.apiKeyMasked}，留空不修改` : '尚未配置'"
          />
        </label>

        <div class="ma-actions">
          <label class="ma-switch">
            <input v-model="item.enabled" type="checkbox" />
            <span>启用</span>
          </label>
          <div class="ma-btns">
            <button class="btn small" :disabled="saving === item.code" @click="save(item)">保存</button>
            <button class="btn ghost small" :disabled="testing === item.code" @click="test(item)">
              {{ testing === item.code ? '测试中…' : '连通性测试' }}
            </button>
          </div>
        </div>
        <div v-if="item.testResult" class="ma-test" :class="item.testResult.success ? 'ok' : 'fail'">
          {{ item.testResult.success ? '连通正常' : '测试失败' }} · 模型 {{ item.testResult.model || '—' }} ·
          耗时 {{ item.testResult.latencyMs || 0 }} ms<template v-if="!item.testResult.success"> · {{ item.testResult.message }}</template>
        </div>
      </div>
    </div>

    <div class="ma-panel">
      <div class="ma-panel-hd">
        <span class="sec-title">场景路由</span>
      </div>
      <table class="ma-table">
        <thead>
          <tr>
            <th>场景</th>
            <th>供应商</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in scenes" :key="item.scene">
            <td>{{ sceneName(item.scene) }}</td>
            <td>
              <select v-model="item.providerCode" class="ma-select">
                <option value="">跟随全局</option>
                <option v-for="provider in providers" :key="provider.code" :value="provider.code">
                  {{ provider.name }}
                </option>
              </select>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="ma-panel-ft">
        <button class="btn small" :disabled="savingRoute" @click="saveRoutes">保存场景路由</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import {
  fetchAiProviders,
  saveAiProvider,
  saveAiSceneRoutes,
  switchAiProvider,
  testAiProvider
} from '@/api/ai'
import { toast } from '@/utils/feedback'

const sceneNames: Record<string, string> = {
  fragment: '文档片段',
  indicator: '指标提取',
  rule: '规则研判',
  rule_review: '高风险复核',
  report: '报告生成',
  qa: '知识问答',
  similarity: '文本相似度'
}

const providers = ref<any[]>([])
const scenes = ref<any[]>([])
const active = ref('')
const switching = ref(false)
const saving = ref('')
const testing = ref('')
const savingRoute = ref(false)

function sceneName(code: string) {
  return sceneNames[code] || code
}

async function load() {
  const data = await fetchAiProviders()
  providers.value = (data?.providers || []).map((item: any) => ({ ...item, newKey: '', testResult: null }))
  scenes.value = data?.scenes || []
  active.value = data?.active || ''
}

async function changeActive() {
  switching.value = true
  try {
    await switchAiProvider(active.value)
    toast('默认供应商已切换')
    await load()
  } catch (e: any) {
    toast(e?.message || '切换失败', 'err')
  } finally {
    switching.value = false
  }
}

async function save(item: any) {
  saving.value = item.code
  try {
    await saveAiProvider(item.code, {
      baseUrl: item.baseUrl,
      apiKey: item.newKey || undefined,
      fastModel: item.fastModel,
      mainModel: item.mainModel,
      reviewModel: item.reviewModel,
      enabled: item.enabled
    })
    toast(`${item.name} 配置已保存`)
    await load()
  } catch (e: any) {
    toast(e?.message || '保存失败', 'err')
  } finally {
    saving.value = ''
  }
}

async function test(item: any) {
  testing.value = item.code
  item.testResult = null
  try {
    item.testResult = await testAiProvider(item.code)
    if (!item.testResult?.success) {
      toast(item.testResult?.message || '连通性测试未通过', 'warn')
    }
  } catch (e: any) {
    toast(e?.message || '连通性测试失败', 'err')
  } finally {
    testing.value = ''
  }
}

async function saveRoutes() {
  savingRoute.value = true
  try {
    await saveAiSceneRoutes(
      scenes.value.map((item: any) => ({ scene: item.scene, providerCode: item.providerCode || '' }))
    )
    toast('场景路由已保存')
    await load()
  } catch (e: any) {
    toast(e?.message || '保存失败', 'err')
  } finally {
    savingRoute.value = false
  }
}

onMounted(() => {
  load().catch((e: any) => toast(e?.message || '加载失败', 'err'))
})
</script>

<style scoped>
.ma-hd {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.ma-sub {
  margin-top: 6px;
  color: var(--text-2, #667085);
  font-size: 13px;
  line-height: 1.6;
}
.ma-ctrl {
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}
.ma-label {
  color: var(--text-2, #667085);
  font-size: 13px;
}
.ma-select,
.ma-input {
  height: 32px;
  padding: 0 12px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  background: #fff;
  color: inherit;
  font-size: 12.5px;
}
.ma-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(360px, 1fr));
  gap: 14px;
}
.ma-card {
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
  padding: 16px;
  background: #fff;
}
.ma-card-hd {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.ma-name {
  font-weight: 600;
}
.ma-tag {
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 12px;
  background: #f2f4f7;
  color: #667085;
}
.ma-tag.ok {
  background: #ecfdf3;
  color: #067647;
}
.ma-tag.off {
  background: #fef3f2;
  color: #b42318;
}
.ma-tag.default {
  background: #eff8ff;
  color: #175cd3;
}
.ma-field {
  display: block;
  margin-bottom: 10px;
}
.ma-field span {
  display: block;
  margin-bottom: 4px;
  color: var(--text-2, #667085);
  font-size: 12px;
}
.ma-field .ma-input {
  width: 100%;
  box-sizing: border-box;
}
.ma-models {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.ma-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 4px;
}
.ma-switch {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-2, #667085);
}
.ma-switch input {
  width: 16px;
  height: 16px;
}
.ma-btns {
  display: flex;
  gap: 8px;
}
.ma-test {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.5;
  background: #f9fafb;
  color: #475467;
}
.ma-test.ok {
  background: #ecfdf3;
  color: #067647;
}
.ma-test.fail {
  background: #fef3f2;
  color: #b42318;
}
.ma-panel {
  margin-top: 16px;
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
  padding: 16px;
  background: #fff;
}
.ma-panel-hd {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 12px;
}
.ma-hint {
  color: var(--text-2, #667085);
  font-size: 12px;
}
.ma-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.ma-table th,
.ma-table td {
  padding: 8px 10px;
  border-bottom: 1px solid var(--line, #eaecf0);
  text-align: left;
}
.ma-table th {
  color: #64748b;
  font-weight: 500;
  background: #f7f9fc;
  border-bottom: 1px solid #e6ebf2;
}
.ma-panel-ft {
  margin-top: 12px;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .ma-models {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
