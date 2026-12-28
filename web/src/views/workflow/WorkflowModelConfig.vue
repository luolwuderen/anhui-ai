<template>
  <div v-show="active" class="wf-cfg">
    <div class="wf-cfg-grid">
      <div>
        <div class="ext-head" style="margin-bottom: 12px">
          <div>
            <div class="ext-title">知识库列表</div>
          </div>
        </div>
        <table>
          <thead>
            <tr>
              <th>知识库名称</th>
              <th style="width: 62px">文件数</th>
              <th style="width: 62px">片段数</th>
              <th style="width: 70px">状态</th>
              <th style="width: 108px">更新时间</th>
              <th style="width: 140px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="lib in cfg.kbLibs" :key="lib.id">
              <td>{{ lib.name }}</td>
              <td>{{ lib.fileCount || 0 }}</td>
              <td>{{ (lib.chunkCount || 0).toLocaleString() }}</td>
              <td>
                <span class="tag" :class="lib.status === 'ENABLED' ? 'green' : 'gray'">
                  {{ lib.status === 'ENABLED' ? '启用' : '停用' }}
                </span>
              </td>
              <td>{{ shortTime(lib.updateTime) }}</td>
              <td class="wf-kb-ops">
                <a @click="gotoKb(lib.id)">查看文件</a><i>·</i><a @click="openKbTest(lib)">检索测试</a>
              </td>
            </tr>
            <tr v-if="!cfg.kbLibs.length">
              <td colspan="6" class="wf-empty-row">{{ cfg.kbNote }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div>
        <div class="ext-head" style="margin-bottom: 12px">
          <div>
            <div class="ext-title">模型与检索配置</div>
          </div>
        </div>
        <div class="field">
          <label>文档解析服务</label>
          <input :value="cfg.parseText" readonly style="background: #f7f9fc; color: #4b5563" />
        </div>
        <div class="field">
          <label>小模型（分类 / 敏感词 / 多模态）</label>
          <input :value="cfg.modelText" readonly style="background: #f7f9fc; color: #4b5563" />
        </div>
        <div class="form-grid">
          <div class="field">
            <label>向量模型</label>
            <input :value="cfg.vectorText" readonly style="background: #f7f9fc; color: #4b5563" />
          </div>
          <div class="field">
            <label>检索策略</label>
            <input
              value="语义 + 关键词混合检索（未接入向量服务时回落关键词检索）"
              readonly
              style="background: #f7f9fc; color: #4b5563"
            />
          </div>
        </div>
        <div class="field">
          <label>配置入口</label>
          <a style="font-size: 12.5px" @click="gotoAiConfig">
            前往「AI 服务配置」维护地址、密钥与模型参数
          </a>
        </div>
      </div>
    </div>

    <div class="cw-panel">
      <div class="cw-head">
        <div class="ext-title">置信度策略</div>
        <div class="cw-sum" :class="{ bad: !weightsValid }">权重合计 {{ weightSumText }}</div>
      </div>
      <div class="cw-grid">
        <div v-for="item in weightDefs" :key="item.key" class="cw-card">
          <div class="cw-h"><span class="cw-dot" :class="item.color"></span>{{ item.label }}</div>
          <div class="cw-in">
            <input v-model="weights[item.key]" />
            <span class="cw-unit">0~1</span>
          </div>
          <div class="cw-d">{{ item.desc }}</div>
        </div>
      </div>
      <div class="cw-bar">
        <i v-for="(seg, index) in barSegments" :key="index" :class="seg.color" :style="{ width: seg.width }">
          <b v-if="seg.pct >= 8">{{ seg.pct }}%</b>
        </i>
      </div>
      <div class="cw-foot">
        <span v-if="!weightsValid" class="cw-warn">权重合计须等于 1.00</span>
        <span v-else-if="!weightsReady" class="cw-warn">未找到权重参数，请先在参数配置中初始化 ai.confidence.weight_*</span>
        <button
          v-perm="'system:param:update'"
          class="btn primary small"
          :disabled="!weightsValid || !weightsReady || savingWeights"
          @click="saveWeights"
        >
          {{ savingWeights ? '保存中…' : '保存策略' }}
        </button>
      </div>
    </div>

    <div class="ext-head" style="margin: 20px 0 10px">
      <div>
        <div class="ext-title">置信度阈值</div>
      </div>
    </div>
    <table>
      <thead>
        <tr>
          <th style="width: 240px">参数键</th>
          <th>说明</th>
          <th style="width: 110px">当前值</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in cfg.thresholds" :key="row.key">
          <td>{{ row.key }}</td>
          <td>{{ row.name || '—' }}</td>
          <td>{{ row.value }}</td>
        </tr>
        <tr v-if="!cfg.thresholds.length">
          <td colspan="3" class="wf-empty-row">{{ cfg.paramNote }}</td>
        </tr>
      </tbody>
    </table>

    <div class="ext-head" style="margin: 20px 0 12px">
      <div>
        <div class="ext-title">审核结果输出规范</div>
      </div>
    </div>
    <pre class="wf-schema">{
  "rule_id": "R-2026-025",
  "conclusion": "pass | fail | insufficient",
  "risk_level": "low | medium | high",
  "basis": [{ "type": "policy | material | data", "ref": "文件+页码+段落", "quote": "政策原文" }],
  "analysis": "分析过程简述（≤200 字）",
  "suggestions": ["建议人工复核要点"],
  "confidence": 0.0
}</pre>

    <!-- 知识库检索测试 -->
    <div v-if="kbTest.show" class="modal-mask" @click.self="kbTest.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          检索测试 · {{ kbTest.libName }}
          <span class="x" @click="kbTest.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="kb-test-row">
            <input
              v-model="kbTest.query"
              class="search"
              style="flex: 1"
              placeholder="输入测试问题，如：本息覆盖倍数的监管要求是多少？"
              @keydown.enter="runKbTest"
            />
            <button class="btn primary small" :disabled="kbTest.loading" @click="runKbTest">
              {{ kbTest.loading ? '检索中…' : '检索' }}
            </button>
          </div>
          <table style="margin-top: 12px">
            <thead>
              <tr>
                <th>命中片段</th>
                <th style="width: 210px">来源</th>
                <th style="width: 64px">得分</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in kbTest.rows" :key="index">
                <td class="kb-test-snippet">{{ row.content }}</td>
                <td>
                  {{ row.docName || '—' }}
                  <div class="kb-test-src">
                    {{ [row.section, row.pageNo ? `P${row.pageNo}` : ''].filter(Boolean).join(' · ') || '—' }}
                  </div>
                </td>
                <td>{{ row.score == null ? '—' : Number(row.score).toFixed(2) }}</td>
              </tr>
              <tr v-if="kbTest.loading">
                <td colspan="3" class="wf-empty-row">检索中…</td>
              </tr>
              <tr v-else-if="!kbTest.rows.length">
                <td colspan="3" class="wf-empty-row">
                  {{ kbTest.searched ? '未命中片段，可换关键词或确认知识库已启用并完成索引' : '输入问题后点击检索' }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost small" @click="kbTest.show = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { fetchKbLibs, searchKb } from '@/api/kb'
import { fetchAiServices } from '@/api/ai'
import { fetchParams, updateParam } from '@/api/system'
import { toast } from '@/utils/feedback'

const props = defineProps<{ active: boolean }>()

const router = useRouter()

const CONFIDENCE_PREFIX = 'ai.confidence.'
const cfg = reactive({
  loaded: false,
  loading: false,
  kbLibs: [] as any[],
  kbNote: '读取知识库…',
  thresholds: [] as { key: string; name: string; value: string }[],
  paramNote: '读取系统参数…',
  parseText: '—',
  modelText: '—',
  vectorText: '—'
})

/** 置信度策略三项权重：键与说明对齐原型，值来自 ai.confidence.weight_* 参数 */
const weightDefs = [
  { key: 'model', label: '模型自评权重', desc: 'AI 输出结论时自报的把握程度', color: 'c1' },
  { key: 'consistency', label: '原文一致性权重', desc: '结论与材料原文、政策条款的语义一致性', color: 'c2' },
  { key: 'format', label: '格式与规则校验权重', desc: '格式规范、印章、字段规则等确定性校验通过率', color: 'c3' }
] as const
const weights = reactive<Record<string, string>>({ model: '', consistency: '', format: '' })
const weightParamIds = reactive<Record<string, number | null>>({ model: null, consistency: null, format: null })
const savingWeights = ref(false)

const weightValues = computed(() =>
  weightDefs.map((item) => {
    const value = Number(weights[item.key])
    return Number.isFinite(value) ? value : 0
  })
)
const weightSum = computed(() => weightValues.value.reduce((sum, value) => sum + value, 0))
const weightSumText = computed(() => weightSum.value.toFixed(2))
const weightsValid = computed(
  () => weightValues.value.every((value) => value >= 0 && value <= 1) && Math.abs(weightSum.value - 1) < 0.001
)
const weightsReady = computed(() => weightDefs.every((item) => weightParamIds[item.key]))
const barSegments = computed(() => {
  const total = weightSum.value || 1
  return weightDefs.map((item, index) => ({
    color: item.color,
    pct: Math.round((weightValues.value[index] / total) * 100),
    width: `${(weightValues.value[index] / total) * 100}%`
  }))
})

const kbTest = reactive({
  show: false,
  libId: 0,
  libName: '',
  query: '',
  loading: false,
  searched: false,
  rows: [] as any[]
})

function shortTime(value?: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function openKbTest(lib: any) {
  kbTest.libId = lib.id
  kbTest.libName = lib.name
  kbTest.query = ''
  kbTest.rows = []
  kbTest.searched = false
  kbTest.show = true
}

async function runKbTest() {
  const query = kbTest.query.trim()
  if (!query) {
    toast('请输入测试问题')
    return
  }
  kbTest.loading = true
  try {
    const rows = await searchKb({ query, libId: kbTest.libId, topK: 5 })
    kbTest.rows = Array.isArray(rows) ? rows : []
    kbTest.searched = true
  } catch (e: any) {
    kbTest.rows = []
    kbTest.searched = true
    toast(e?.message || '检索失败，请稍后重试')
  } finally {
    kbTest.loading = false
  }
}

/** 保存置信度策略：逐项写回参数，合计不为 1.00 时不允许保存 */
async function saveWeights() {
  if (!weightsValid.value) {
    toast('权重合计须等于 1.00')
    return
  }
  savingWeights.value = true
  try {
    for (const item of weightDefs) {
      const id = weightParamIds[item.key]
      if (!id) {
        continue
      }
      await updateParam(id, String(Number(weights[item.key]).toFixed(2)))
    }
    toast('置信度策略已保存，后续执行按新权重复算')
    cfg.loaded = false
    await loadConfigTab()
  } catch (e: any) {
    toast(e?.message || '权重保存失败')
  } finally {
    savingWeights.value = false
  }
}

/** 页签数据：知识库、AI 服务配置、置信度阈值均取真实接口，接口不可用时如实提示 */
async function loadConfigTab() {
  if (cfg.loaded || cfg.loading) {
    return
  }
  cfg.loading = true
  try {
    const [libs, services, params] = await Promise.all([
      fetchKbLibs().catch(() => null),
      fetchAiServices().catch(() => null),
      fetchParams().catch(() => null)
    ])
    if (Array.isArray(libs)) {
      cfg.kbLibs = libs
      cfg.kbNote = '暂无可见知识库'
    } else {
      cfg.kbNote = '无权限查看知识库，请联系管理员授权'
    }
    if (Array.isArray(services)) {
      const byCode = (code: string) => services.find((item: any) => item.code === code)
      const text = (item: any) => {
        if (!item) {
          return '未配置'
        }
        if (!item.baseUrl) {
          return `${item.name || ''} 未配置接入地址（运行时按降级规则处理）`
        }
        const model = item.model ? ` · ${item.model}` : ''
        return `${item.name || ''} · ${item.baseUrl}${model}${item.usable ? '' : '（不可用，运行时降级）'}`
      }
      cfg.parseText = text(byCode('parse'))
      const small = byCode('small-model')
      cfg.modelText = small
        ? [small.classifyModel, small.sensitiveModel, small.multimodalModel].filter(Boolean).join(' / ') ||
          small.model ||
          '未配置模型名'
        : '未配置'
      cfg.vectorText = byCode('similarity')?.model || '未配置'
    } else {
      cfg.parseText = '无权限查看，请联系管理员授权'
      cfg.modelText = '无权限查看'
      cfg.vectorText = '无权限查看'
    }
    if (Array.isArray(params)) {
      const confidenceParams = params.filter((item: any) =>
        String(item.paramKey || '').startsWith(CONFIDENCE_PREFIX)
      )
      cfg.thresholds = confidenceParams
        .filter((item: any) => !String(item.paramKey).startsWith(`${CONFIDENCE_PREFIX}weight_`))
        .map((item: any) => ({ key: item.paramKey, name: item.paramName, value: item.paramValue }))
      weightDefs.forEach((def) => {
        const param = confidenceParams.find(
          (item: any) => item.paramKey === `${CONFIDENCE_PREFIX}weight_${def.key}`
        )
        weightParamIds[def.key] = param ? param.id : null
        weights[def.key] = param ? String(param.paramValue ?? '') : ''
      })
      cfg.paramNote = '暂无 ai.confidence.* 参数，运行时按默认阈值处理'
    } else {
      cfg.paramNote = '无权限查看系统参数，请联系管理员授权'
      weightDefs.forEach((def) => {
        weightParamIds[def.key] = null
        weights[def.key] = ''
      })
    }
    cfg.loaded = true
  } finally {
    cfg.loading = false
  }
}

function gotoKb(libId: number) {
  router.push({ path: '/kb', query: { libId: String(libId) } })
}

function gotoAiConfig() {
  router.push('/ai/service-config')
}

watch(
  () => props.active,
  (active) => {
    if (active) {
      loadConfigTab()
    }
  },
  { immediate: true }
)
</script>

<style scoped>
.wf-cfg {
  padding: 16px;
}

.wf-cfg-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.field {
  margin-bottom: 10px;
}

.field label {
  display: block;
  font-size: 11.5px;
  color: #6b7280;
  margin-bottom: 4px;
}

.field input,
.field select,
.field textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 6px 9px;
  font-size: 12.5px;
  color: #1f2937;
  background: #fff;
  font-family: inherit;
  outline: none;
}

.field input:focus,
.field select:focus,
.field textarea:focus {
  border-color: #4c6ef5;
}

.wf-schema {
  margin: 0;
  padding: 14px 16px;
  background: #f7f8fa;
  border: 1px solid #e7eaf0;
  border-radius: 10px;
  font-size: 12px;
  line-height: 1.9;
  color: #374151;
  overflow: auto;
}

.cw-panel {
  margin-top: 20px;
  padding: 14px 16px;
  border: 1px solid #e8eaef;
  border-radius: 12px;
  background: #fbfcfd;
}

.cw-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.cw-sum {
  font-size: 11.5px;
  color: #0f6e56;
  background: #eaf6f1;
  border: 1px solid #cfe9de;
  border-radius: 999px;
  padding: 2px 10px;
}

.cw-sum.bad {
  color: #b42318;
  background: #fdf3f2;
  border-color: #f3d2ce;
}

.cw-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.cw-card {
  background: #fff;
  border: 1px solid #e7eaf0;
  border-radius: 10px;
  padding: 10px 12px;
}

.cw-h {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #374151;
}

.cw-dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  background: #185fa5;
}

.cw-dot.c2 {
  background: #0f6e56;
}

.cw-dot.c3 {
  background: #c98a00;
}

.cw-in {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 8px 0 6px;
}

.cw-in input {
  width: 84px;
  height: 28px;
  border: 1px solid #d5d3c8;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #185fa5;
  font-family: inherit;
}

.cw-unit {
  font-size: 11px;
  color: #9ca3af;
}

.cw-d {
  font-size: 11.5px;
  color: #6b7280;
  line-height: 1.6;
}

.cw-bar {
  display: flex;
  height: 22px;
  border-radius: 6px;
  overflow: hidden;
  margin: 14px 0 10px;
  background: #eef1f5;
}

.cw-bar i {
  display: flex;
  align-items: center;
  justify-content: center;
  font-style: normal;
  color: #fff;
  font-size: 10.5px;
  transition: width 0.2s;
}

.cw-bar i.c1 {
  background: #185fa5;
}

.cw-bar i.c2 {
  background: #0f6e56;
}

.cw-bar i.c3 {
  background: #c98a00;
}

.cw-bar b {
  font-weight: 600;
}

.cw-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.cw-warn {
  margin-right: auto;
  font-size: 11.5px;
  color: #b42318;
}

.kb-test-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.kb-test-snippet {
  color: #374151;
  line-height: 1.7;
}

.kb-test-src {
  margin-top: 2px;
  font-size: 11.5px;
  color: #9ca3af;
}

.wf-kb-ops {
  white-space: nowrap;
}

.wf-kb-ops i {
  margin: 0 4px;
  color: #d0d5dd;
  font-style: normal;
}

@media (max-width: 1200px) {
  .wf-cfg-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
