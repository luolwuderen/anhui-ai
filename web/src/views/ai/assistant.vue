<template>
  <div class="card ask">
    <div class="ask-hd">
      <div>
        <h3>AI 助手问答</h3>
      </div>
      <div class="ask-filter">
        <select v-model="libId">
          <option value="">全部知识库</option>
          <option v-for="lib in libs" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
        </select>
        <select v-model.number="topK">
          <option :value="3">Top 3</option>
          <option :value="5">Top 5</option>
          <option :value="10">Top 10</option>
        </select>
      </div>
    </div>

    <div class="ask-input">
      <textarea
        v-model="query"
        rows="3"
        placeholder="就专项债券政策、测算口径或已归档材料提问，如：项目本息覆盖倍数的监管参考线是多少？"
        @keydown.ctrl.enter="ask"
      ></textarea>
      <div class="ask-actions">
        <div class="ask-samples">
          示例：
          <a @click="fill('项目本息覆盖倍数的监管参考线是多少？')">覆盖倍数参考线</a>
          <a @click="fill('专项债券资金不得用于哪些支出？')">资金使用禁止项</a>
          <a @click="fill('项目收益测算应当遵循哪些原则？')">收益测算原则</a>
        </div>
        <button class="btn primary" :disabled="loading || !query.trim()" @click="ask">
          {{ loading ? '思考中…' : '提 问' }}
        </button>
      </div>
    </div>

    <div v-if="result" class="ask-result">
      <div class="ask-meta">
        <span class="tag" :class="result.method === 'RAG_MODEL' ? 'green' : 'amber'">
          {{ result.method === 'RAG_MODEL' ? '检索增强生成' : '仅检索片段' }}
        </span>
        <span v-if="result.model" class="tag blue">{{ result.model }}</span>
        <span>耗时 {{ result.elapsedMs ?? 0 }} ms</span>
        <span v-if="result.citations?.length">最高相似度 {{ pct(result.topScore) }}</span>
      </div>

      <div v-if="result.notice" class="ask-notice">{{ result.notice }}</div>

      <div v-if="result.answer" class="ask-answer">{{ result.answer }}</div>
      <div v-else class="ask-empty">本次未生成模型答案，以下为知识库召回片段，可据此人工判断。</div>

      <div v-if="result.citations?.length" class="ask-cites">
        <div class="ask-cites-hd">引用片段（{{ result.citations.length }}）</div>
        <div v-for="(hit, index) in result.citations" :key="index" class="ask-hit">
          <div class="hm">
            <b>[{{ index + 1 }}] {{ hit.docName }}</b>
            <span class="tag blue">{{ hit.libName }}</span>
            <span>{{ hit.pageNo ? `第 ${hit.pageNo} 页` : '页码未标注' }} · {{ hit.section || '—' }}</span>
            <span class="score">相似度 {{ pct(hit.score) }}</span>
          </div>
          <div class="hc">{{ hit.content }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { askAiAssistant } from '@/api/ai'
import { fetchKbLibs } from '@/api/kb'
import { toast } from '@/utils/feedback'

const libs = ref<any[]>([])
const libId = ref<number | ''>('')
const topK = ref(5)
const query = ref('')
const loading = ref(false)
const result = ref<any>(null)

onMounted(async () => {
  try {
    libs.value = await fetchKbLibs()
  } catch {
    libs.value = []
  }
})

function fill(text: string) {
  query.value = text
}

function pct(value?: number) {
  return value == null ? '—' : `${(value * 100).toFixed(1)}%`
}

async function ask() {
  const text = query.value.trim()
  if (!text || loading.value) {
    return
  }
  loading.value = true
  try {
    result.value = await askAiAssistant({
      query: text,
      libId: libId.value === '' ? undefined : Number(libId.value),
      topK: topK.value
    })
  } catch (e: any) {
    toast(e?.message || 'AI 助手问答失败，请稍后重试')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.ask-hd {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.ask-sub {
  font-size: 12px;
  color: #8a94a6;
  margin-top: 6px;
  line-height: 1.6;
}

.ask-filter {
  display: flex;
  gap: 12px;
  flex: none;
}

.ask-filter select {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  background: #fff;
  font-size: 12.5px;
  padding: 0 12px;
  color: #374151;
  font-family: inherit;
}

.ask-input textarea {
  width: 100%;
  border: 1px solid #dfe3ea;
  border-radius: 8px;
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.7;
  resize: vertical;
  color: #2b3242;
}

.ask-input textarea:focus {
  outline: none;
  border-color: #2f6fb3;
}

.ask-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
}

.ask-samples {
  font-size: 11.5px;
  color: #8a94a6;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.ask-samples a {
  color: #2f6fb3;
  cursor: pointer;
}

.ask-result {
  margin-top: 16px;
  border-top: 1px dashed #e8ebf0;
  padding-top: 14px;
}

.ask-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 11.5px;
  color: #8a94a6;
}

.ask-notice {
  margin-top: 10px;
  padding: 9px 12px;
  border-radius: 6px;
  background: #fff8e6;
  border: 1px solid #f5e0a3;
  color: #8a6d1f;
  font-size: 12px;
  line-height: 1.6;
}

.ask-answer {
  margin-top: 10px;
  padding: 12px 14px;
  border-radius: 8px;
  background: #f6f9fd;
  border: 1px solid #e2ebf7;
  font-size: 13px;
  line-height: 1.8;
  color: #2b3242;
  white-space: pre-wrap;
}

.ask-empty {
  margin-top: 10px;
  font-size: 12px;
  color: #8a94a6;
}

.ask-cites {
  margin-top: 14px;
}

.ask-cites-hd {
  font-size: 12px;
  font-weight: 600;
  color: #3f4859;
  margin-bottom: 8px;
}

.ask-hit {
  border: 1px solid #eceff4;
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 8px;
  background: #fff;
}

.ask-hit .hm {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11.5px;
  color: #8a94a6;
  flex-wrap: wrap;
}

.ask-hit .hm b {
  font-size: 12.5px;
  color: #2b3242;
}

.ask-hit .score {
  margin-left: auto;
  color: #0f6e56;
}

.ask-hit .hc {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.8;
  color: #4a5364;
  white-space: pre-wrap;
}
</style>
