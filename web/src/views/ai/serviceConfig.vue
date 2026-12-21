<template>
  <div class="card">
    <div class="ma-hd">
      <div class="sec-title">AI 服务配置</div>
    </div>

    <div class="ma-grid">
      <div v-for="item in services" :key="item.code" class="ma-card">
        <div class="ma-card-hd">
          <span class="ma-name">{{ item.name }}</span>
          <span class="ma-tag" :class="item.usable ? 'ok' : 'off'">{{ statusText(item) }}</span>
        </div>

        <label class="ma-field">
          <span>接入地址</span>
          <input v-model="item.baseUrl" class="ma-input" placeholder="http://host:port" />
        </label>

        <div v-if="item.code === 'small-model'" class="ma-models">
          <label class="ma-field">
            <span>分类模型</span>
            <input v-model="item.classifyModel" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>敏感词模型</span>
            <input v-model="item.sensitiveModel" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>多模态模型</span>
            <input v-model="item.multimodalModel" class="ma-input" />
          </label>
        </div>

        <div v-else-if="item.code === 'similarity'" class="ma-models ma-models-2">
          <label class="ma-field">
            <span>向量模型</span>
            <input v-model="item.model" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>一致判定阈值</span>
            <input v-model.number="item.threshold" type="number" step="0.01" min="0.01" max="1" class="ma-input" />
          </label>
        </div>

        <div v-else-if="item.code === 'milvus'" class="ma-models ma-models-2">
          <label class="ma-field">
            <span>集合名</span>
            <input v-model="item.collection" class="ma-input" />
          </label>
          <label class="ma-field">
            <span>向量维度</span>
            <input v-model.number="item.dimension" type="number" step="1" min="1" class="ma-input" />
          </label>
        </div>

        <label v-else class="ma-field">
          <span>引擎标识</span>
          <input v-model="item.model" class="ma-input" placeholder="可选，留空由解析服务自选" />
        </label>

        <label class="ma-field">
          <span>API Key</span>
          <input
            v-model="item.newKey"
            type="password"
            class="ma-input"
            autocomplete="new-password"
            :placeholder="item.apiKeyConfigured ? `已配置 ${item.apiKeyMasked}，留空不修改` : '可选，服务无需鉴权可留空'"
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
          {{ item.testResult.success ? '连通正常' : '测试未通过' }} · 耗时
          {{ item.testResult.latencyMs || 0 }} ms · {{ item.testResult.message }}
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { fetchAiServices, saveAiService, testAiService } from '@/api/ai'
import { toast } from '@/utils/feedback'

const services = ref<any[]>([])
const saving = ref('')
const testing = ref('')

function statusText(item: any) {
  if (!item.enabled) {
    return '已停用'
  }
  return item.usable ? '已接入' : '待配置地址'
}

async function load() {
  const data = await fetchAiServices()
  services.value = (data || []).map((item: any) => ({ ...item, newKey: '', testResult: null }))
}

async function save(item: any) {
  saving.value = item.code
  try {
    await saveAiService(item.code, {
      baseUrl: item.baseUrl,
      apiKey: item.newKey || undefined,
      enabled: item.enabled,
      model: item.model,
      classifyModel: item.classifyModel,
      sensitiveModel: item.sensitiveModel,
      multimodalModel: item.multimodalModel,
      threshold: item.threshold,
      collection: item.collection,
      dimension: item.dimension
    })
    toast(`${item.name}配置已保存`)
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
    item.testResult = await testAiService(item.code)
    if (!item.testResult?.success) {
      toast(item.testResult?.message || '连通性测试未通过', 'warn')
    }
  } catch (e: any) {
    toast(e?.message || '连通性测试失败', 'err')
  } finally {
    testing.value = ''
  }
}

onMounted(() => {
  load().catch((e: any) => toast(e?.message || '加载失败', 'err'))
})
</script>

<style scoped>
.ma-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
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
.ma-field .ma-input {
  width: 100%;
  box-sizing: border-box;
}
.ma-models {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.ma-models-2 {
  grid-template-columns: repeat(2, 1fr);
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
</style>

<style scoped>
@media (max-width: 900px) {
  .ma-models {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
