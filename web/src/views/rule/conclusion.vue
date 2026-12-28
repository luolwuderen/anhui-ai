<template>
  <div class="page">
    <div class="card con-type-card">
      <div class="con-type-lead"><b>结论类型</b></div>
      <div class="con-type-grid">
        <div class="con-type" :class="{ on: mode === 'elem' }" @click="mode = 'elem'">
          <div class="ct-hd"><span class="ct-ico">▤</span><b>审核项结论</b><span class="tag blue">规则级</span><span class="ct-cur">{{ mode === 'elem' ? '配置中' : '' }}</span></div>
        </div>
        <div class="con-type" :class="{ on: mode === 'logic' }" @click="mode = 'logic'">
          <div class="ct-hd"><span class="ct-ico">⚖</span><b>项目结论</b><span class="tag purple">项目级</span><span class="ct-cur">{{ mode === 'logic' ? '配置中' : '' }}</span></div>
        </div>
      </div>
    </div>

    <div class="card" style="padding: 0; margin-top: 12px">
      <div class="con-cfg-hd">
        <div class="con-hd-left" v-if="mode === 'elem'">
          <b>结论要素</b>
          <button v-perm="'rule:conclusion:save'" class="btn ghost small" @click="addElem">＋ 新建要素</button>
        </div>
        <div class="con-cfg-title"><b>{{ mode === 'elem' ? '审核项结论' : '项目结论' }}</b></div>
        <div class="con-cfg-ops">
          <button class="btn ghost small" @click="exportConfig">导出配置</button>
          <button v-perm="'rule:conclusion:save'" class="btn primary small" :disabled="saving" @click="saveConfig">
            {{ saving ? '保存中…' : '保存配置' }}
          </button>
        </div>
      </div>

      <div v-if="mode === 'elem'" class="con-elem-wrap">
        <div class="con-elem-side">
          <div class="con-elem-list">
            <div
              v-for="elem in itemElems"
              :key="elem.code"
              class="con-elem-item"
              :class="{ on: currentElemCode === elem.code, 'is-disabled': !isElemEnabled(elem) }"
              @click="currentElemCode = elem.code"
            >
              <span class="con-elem-name">{{ elem.name }}</span>
              <span class="tag" :class="elemTypeTag(elem.elemType)">{{ elemTypeLabel(elem.elemType) }}</span>
            </div>
          </div>
        </div>
        <div class="con-elem-main">
          <template v-if="currentElem">
            <div class="con-elem-detail-hd">
              <div class="con-elem-title-line">
                <b class="con-elem-title">{{ currentElem.name }}</b>
                <span class="tag" :class="elemTypeTag(currentElem.elemType)">
                  {{ elemTypeLabel(currentElem.elemType) }}
                </span>
                <span class="tag" :class="isElemEnabled(currentElem) ? 'green' : 'gray'">
                  {{ elemStatusLabel(currentElem) }}
                </span>
              </div>
              <div class="con-elem-ops">
                <button
                  v-perm="'rule:conclusion:save'"
                  type="button"
                  class="con-elem-action"
                  @click="toggleElemStatus(currentElem)"
                >
                  {{ isElemEnabled(currentElem) ? '停用' : '启用' }}
                </button>
                <button
                  v-perm="'rule:conclusion:save'"
                  type="button"
                  class="con-elem-action danger"
                  @click="removeElem(currentElem)"
                >
                  删除要素
                </button>
              </div>
            </div>

            <details class="con-elem-meta" :open="!currentElem.id">
              <summary>基础信息</summary>
              <div class="form-grid" style="grid-template-columns: 1fr 1fr 1fr 0.7fr">
                <div class="field">
                  <label>要素名称</label>
                  <input v-model="currentElem.name" />
                </div>
                <div class="field">
                  <label>要素类型</label>
                  <select v-model="currentElem.elemType">
                    <option v-for="item in elemTypeOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
                  </select>
                </div>
                <div class="field">
                  <label>要素编码</label>
                  <input v-model="currentElem.code" :readonly="!!currentElem.id" :style="currentElem.id ? 'background:#F7F8FA;color:#6B7280' : ''" />
                </div>
                <div class="field">
                  <label>是否必填</label>
                  <label class="rule-checkline">
                    <input v-model="currentElem.required" type="checkbox" :true-value="1" :false-value="0" />
                    <span>必填</span>
                  </label>
                </div>
              </div>
              <div class="field">
                <label>要素说明</label>
                <textarea v-model="currentElem.description" rows="2" />
              </div>
              <div v-if="currentElem.elemType === 'TEXT'" class="field">
                <label>文本模板（可选）</label>
                <input v-model="currentElem.textTemplate" placeholder="如 ${rule_code} ${rule_name}：${rule_conclusion}" />
              </div>
            </details>

            <div v-if="currentElem.elemType === 'TEXT'" class="field con-elem-prompt">
              <label>AI 提示词</label>
              <textarea v-model="currentElem.prompt" rows="10" />
            </div>
            <div v-if="currentElem.elemType === 'SWITCH'" class="rule-hint">
              开关要素控制在评审结论页是否展示对应区域；停用后，人工复核页不再展示对应结论信息。
            </div>

            <template v-if="currentElem.elemType === 'ENUM'">
              <div class="rule-seal-head" style="margin-top: 14px">
                <b>结论取值</b>
                <button class="btn ghost small" style="margin-left: auto" @click="addItem()">＋ 新增取值</button>
              </div>
              <table class="rule-tb">
                <thead>
                  <tr>
                    <th style="width: 84px">编码</th>
                    <th style="width: 160px">名称</th>
                    <th style="width: 150px">颜色</th>
                    <th>判定说明</th>
                    <th style="width: 84px">兜底项</th>
                    <th style="width: 72px">状态</th>
                    <th style="width: 54px">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(item, index) in currentElem.items" :key="index">
                    <td><input v-model="item.code" style="width: 100%" /></td>
                    <td><input v-model="item.name" style="width: 100%" /></td>
                    <td>
                      <select v-model="item.color" style="width: 100%">
                        <option v-for="color in colorOptions" :key="color.code" :value="color.code">{{ color.name }}</option>
                      </select>
                    </td>
                    <td><input v-model="item.basis" style="width: 100%" /></td>
                    <td style="text-align: center"><input v-model="item.isBackup" type="checkbox" :true-value="1" :false-value="0" /></td>
                    <td>
                      <select v-model="item.status" style="width: 100%">
                        <option value="EFFECTIVE">启用</option>
                        <option value="DISABLED">停用</option>
                      </select>
                    </td>
                    <td class="rule-ops"><a class="danger" @click="removeItem(index)">删除</a></td>
                  </tr>
                  <tr v-if="!currentElem.items.length"><td colspan="7" class="syn-empty">尚未配置结论取值</td></tr>
                </tbody>
              </table>
            </template>
          </template>
          <div v-else class="syn-empty">请选择左侧结论要素</div>
        </div>
      </div>

      <div v-else style="padding: 12px 16px">
        <div class="con-logic-grid">
          <div class="con-panel">
            <div class="con-panel-hd">
              <b>结论判定规则</b>
              <button class="btn ghost small" style="margin-left: auto" @click="addProjectRule">＋ 新增规则</button>
            </div>
            <div class="con-panel-body">
              <table class="rule-tb con-tb">
                <thead>
                  <tr>
                    <th style="width: 34px">序号</th>
                    <th>判定条件</th>
                    <th style="width: 108px">结论</th>
                    <th style="width: 44px">启用</th>
                    <th style="width: 42px">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(rule, index) in activeProjectRules" :key="index">
                    <td style="text-align: center">{{ index + 1 }}</td>
                    <td>
                      <div v-for="(cond, ci) in rule.conds" :key="ci" class="con-cond-line">
                        <select v-if="ci" v-model="rule.joinType" style="width: 66px; flex: none">
                          <option v-for="join in joinOptions" :key="join.code" :value="join.code">{{ join.name }}</option>
                        </select>
                        <span v-else class="con-cond-lead">如果</span>
                        <select v-model="cond.field" style="flex: 1; min-width: 0">
                          <option v-for="field in countFields" :key="field.value" :value="field.value">{{ field.label }}</option>
                        </select>
                        <select v-model="cond.op" style="width: 50px; flex: none">
                          <option v-for="op in opOptions" :key="op.code" :value="op.code">{{ op.name }}</option>
                        </select>
                        <input v-model.number="cond.value" type="number" min="0" style="width: 50px; flex: none" />
                        <a v-if="rule.conds.length > 1" class="danger" style="flex: none; font-size: 12px" @click="rule.conds.splice(ci, 1)">✕</a>
                      </div>
                      <a v-if="rule.conds.length < 3" class="con-cond-add" @click="rule.conds.push({ field: 'fail_cnt', op: 'GE', value: 1 })">＋ 且/或条件</a>
                    </td>
                    <td>
                      <select v-model="rule.conclusion" style="width: 100%">
                        <option v-for="item in projectItems" :key="item.code" :value="item.code">{{ item.name }}</option>
                      </select>
                    </td>
                    <td style="text-align: center"><input v-model="rule.enabled" type="checkbox" :true-value="1" :false-value="0" /></td>
                    <td class="rule-ops"><a class="danger" @click="removeProjectRule(rule)">✕</a></td>
                  </tr>
                  <tr v-if="!activeProjectRules.length"><td colspan="5" class="syn-empty">至少启用一条判定规则</td></tr>
                </tbody>
              </table>
              <div class="rule-hint" style="margin-top: 8px">
                按序号自上而下判定，取首个满足条件的规则；均不满足时按兜底结论
                「{{ backupConclusionName }}」输出。兜底规则由系统内置，不在此表展示。
              </div>
            </div>
          </div>

          <div class="con-panel">
            <div class="con-panel-hd">
              <b>风险等级判定规则</b>
              <button class="btn ghost small" style="margin-left: auto" @click="addRiskRule">＋ 新增规则</button>
            </div>
            <div class="con-panel-body">
              <table class="rule-tb con-tb">
                <thead>
                  <tr>
                    <th style="width: 30px">序号</th>
                    <th>判定条件</th>
                    <th style="width: 92px">风险等级</th>
                    <th style="width: 72px">启用 · 操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(rule, index) in riskRules" :key="index">
                    <td style="text-align: center">{{ index + 1 }}</td>
                    <td>
                      <div class="con-cond-line">
                        <span class="con-cond-lead" style="width: auto">关键规则不通过数</span>
                        <select v-model="rule.op" style="width: 50px; flex: none">
                          <option v-for="op in opOptions" :key="op.code" :value="op.code">{{ op.name }}</option>
                        </select>
                        <input v-model.number="rule.threshold" type="number" min="0" style="width: 50px; flex: none" />
                      </div>
                    </td>
                    <td>
                      <select v-model="rule.riskLevel" style="width: 100%">
                        <option v-for="item in riskLevelOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
                      </select>
                    </td>
                    <td style="text-align: center; white-space: nowrap">
                      <input v-model="rule.enabled" type="checkbox" :true-value="1" :false-value="0" />
                      <a class="danger" style="margin-left: 7px" @click="riskRules.splice(index, 1)">✕</a>
                    </td>
                  </tr>
                  <tr v-if="!riskRules.length"><td colspan="4" class="syn-empty">至少启用一条风险等级规则</td></tr>
                </tbody>
              </table>
              <div class="rule-hint" style="margin-top: 8px">
                按序号自上而下取首个命中档位，均不命中时按「{{ riskBackupName }}」兜底。关键项共
                <b style="color: #a32d2d">{{ keyRuleCodes.length }}</b> 条{{ keyRuleCodes.length ? `（${keyRuleCodes.join('、')}）` : '' }}。
              </div>
            </div>
          </div>
        </div>

        <div class="con-preview">
          <div class="con-preview-hd">
            <b>结论映射试算</b>
            <span class="rule-hint">不写入业务数据，仅验证配置</span>
            <button class="btn primary small" style="margin-left: auto" :disabled="previewing" @click="doPreview">
              {{ previewing ? '试算中…' : '▶ 试算' }}
            </button>
          </div>
          <div class="con-preview-body">
            <label>建议通过 <input v-model.number="previewForm.passCnt" type="number" min="0" /></label>
            <label>建议不通过 <input v-model.number="previewForm.failCnt" type="number" min="0" /></label>
            <label>依据不足 <input v-model.number="previewForm.naCnt" type="number" min="0" /></label>
            <label>关键规则不通过 <input v-model.number="previewForm.keyFailCnt" type="number" min="0" /></label>
            <template v-if="previewResult">
              <span class="tag" :class="previewResult.riskLevel === 'HIGH' ? 'red' : previewResult.riskLevel === 'MID' ? 'amber' : 'green'">
                项目结论：{{ previewResult.conclusionName }}
              </span>
              <span class="tag" :class="previewResult.riskLevel === 'HIGH' ? 'red' : previewResult.riskLevel === 'MID' ? 'amber' : 'green'">
                风险等级：{{ previewResult.riskLevelName }}
              </span>
              <span class="rule-hint">{{ previewResult.matchedRule }} · {{ previewResult.message }}</span>
            </template>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { fetchConclusionConfig, previewConclusion, saveConclusionConfig } from '@/api/rule'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const dicts = ref<DictMap>({})
const mode = ref<'elem' | 'logic'>('elem')
const saving = ref(false)
const previewing = ref(false)
const elems = ref<any[]>([])
const projectRules = ref<any[]>([])
const riskRules = ref<any[]>([])
const riskBackup = ref('LOW')
const keyRuleCodes = ref<string[]>([])
const currentElemCode = ref('')
const previewResult = ref<any>(null)
const previewForm = reactive({ passCnt: 0, failCnt: 0, naCnt: 0, keyFailCnt: 0 })

const countFields = [
  { value: 'pass_cnt', label: '建议通过数' },
  { value: 'fail_cnt', label: '建议不通过数' },
  { value: 'na_cnt', label: '依据不足数' }
]

const elemTypeOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_conclusion_elem'))
const colorOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_conclusion_color'))
const opOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_condition_op'))
const joinOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'rule_condition_join'))
const riskLevelOptions = computed<DictItem[]>(() => {
  const items = dictItems(dicts.value, 'review_risk_level')
  const order = ['LOW', 'MID', 'HIGH']
  return [...items].sort((a, b) => order.indexOf(a.code) - order.indexOf(b.code))
})

const itemElems = computed(() => elems.value.filter((elem) => elem.scope === 'ITEM'))
const projectElem = computed(() => elems.value.find((elem) => elem.scope === 'PROJECT'))
const projectItems = computed<any[]>(() => projectElem.value?.items || [])
const currentElem = computed(() => itemElems.value.find((elem) => elem.code === currentElemCode.value))
const activeProjectRules = computed(() => projectRules.value.filter((rule) => !rule.isBackup))
const backupRule = computed(() => projectRules.value.find((rule) => rule.isBackup))
const backupConclusionName = computed(() => {
  const code = backupRule.value?.conclusion
  return projectItems.value.find((item) => item.code === code)?.name || '建议通过'
})
const riskBackupName = computed(() => riskLevelOptions.value.find((item) => item.code === riskBackup.value)?.name || '低风险')

onMounted(async () => {
  await loadDicts()
  await loadConfig()
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'rule_conclusion_elem',
      'rule_conclusion_color',
      'rule_condition_op',
      'rule_condition_join',
      'review_risk_level'
    ])
  } catch {
    dicts.value = {}
  }
}

async function loadConfig() {
  const config = await fetchConclusionConfig()
  elems.value = (config.elems || []).map((elem: any) => ({
    ...elem,
    items: (elem.items || []).map((item: any) => ({ ...item }))
  }))
  riskBackup.value = config.riskBackup || 'LOW'
  keyRuleCodes.value = config.keyRuleCodes || []
  projectRules.value = (config.projectRules || []).map((rule: any) => ({
    ...rule,
    conds: parseConds(rule.condsJson)
  }))
  riskRules.value = (config.riskRules || []).map((rule: any) => ({ ...rule }))
  if (!currentElemCode.value || !itemElems.value.some((elem) => elem.code === currentElemCode.value)) {
    currentElemCode.value = itemElems.value[0]?.code || ''
  }
}

function parseConds(json?: string) {
  if (!json) {
    return [{ field: 'fail_cnt', op: 'GE', value: 1 }]
  }
  try {
    const parsed = JSON.parse(json)
    return Array.isArray(parsed) && parsed.length ? parsed : [{ field: 'fail_cnt', op: 'GE', value: 1 }]
  } catch {
    return [{ field: 'fail_cnt', op: 'GE', value: 1 }]
  }
}

function nextElemCode() {
  const codes = new Set(elems.value.map((elem) => elem.code))
  let index = itemElems.value.length + 1
  while (codes.has(`CUSTOM_${index}`)) {
    index += 1
  }
  return `CUSTOM_${index}`
}

function addElem() {
  const code = nextElemCode()
  elems.value.push({
    id: null,
    scope: 'ITEM',
    code,
    name: '新结论要素',
    elemType: 'TEXT',
    required: 0,
    description: '',
    prompt: '',
    textTemplate: '',
    showFlag: 1,
    sortNo: itemElems.value.length + 1,
    status: 'EFFECTIVE',
    items: []
  })
  currentElemCode.value = code
  toast('已新增结论要素，保存配置后生效')
}

function isElemEnabled(elem: any) {
  return elem?.status !== 'DISABLED' && elem?.showFlag === 1
}

function elemStatusLabel(elem: any) {
  return isElemEnabled(elem) ? '启用' : '停用'
}

function toggleElemStatus(elem: any) {
  const enabled = isElemEnabled(elem)
  elem.status = enabled ? 'DISABLED' : 'EFFECTIVE'
  elem.showFlag = enabled ? 0 : 1
  toast(`要素「${elem.name}」已${enabled ? '停用' : '启用'}，保存配置后生效`)
}

async function removeElem(elem: any) {
  try {
    await ElMessageBox.confirm(
      `确认删除要素「${elem.name}」？保存配置后，人工复核页将不再展示该要素及其配置。`,
      '删除结论要素',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  const index = elems.value.findIndex((item) => item === elem)
  if (index >= 0) {
    elems.value.splice(index, 1)
  }
  if (currentElemCode.value === elem.code) {
    currentElemCode.value = itemElems.value[0]?.code || ''
  }
  toast('要素已删除，保存配置后生效')
}

function addItem() {
  if (!currentElem.value) {
    return
  }
  const index = currentElem.value.items.length + 1
  currentElem.value.items.push({
    code: `P-${String(index).padStart(2, '0')}`,
    name: '',
    color: 'GRAY',
    basis: '',
    isBackup: 0,
    status: 'EFFECTIVE',
    sortNo: index
  })
}

function removeItem(index: number) {
  currentElem.value?.items.splice(index, 1)
}

function addProjectRule() {
  const fallback = projectItems.value.find((item) => !item.isBackup && item.code !== 'PC-01')?.code
  projectRules.value.push({
    id: null,
    condsJson: '',
    joinType: 'AND',
    conclusion: fallback || projectItems.value[0]?.code || '',
    isBackup: 0,
    enabled: 1,
    sortNo: projectRules.value.length,
    conds: [{ field: 'fail_cnt', op: 'GE', value: 1 }]
  })
}

function removeProjectRule(rule: any) {
  const index = projectRules.value.indexOf(rule)
  if (index >= 0 && !rule.isBackup) {
    projectRules.value.splice(index, 1)
  }
}

function addRiskRule() {
  const max = riskRules.value.reduce((acc, rule) => Math.max(acc, Number(rule.threshold) || 0), 0)
  riskRules.value.push({
    id: null,
    op: 'GE',
    threshold: max + 1,
    riskLevel: 'MID',
    enabled: 1,
    sortNo: riskRules.value.length + 1
  })
}

async function saveConfig() {
  saving.value = true
  try {
    const payload = {
      elems: elems.value,
      projectRules: projectRules.value.map((rule) => ({
        ...rule,
        condsJson: rule.isBackup ? '[]' : JSON.stringify(rule.conds)
      })),
      riskRules: riskRules.value,
      riskBackup: riskBackup.value
    }
    await saveConclusionConfig(payload)
    toast('结论配置已保存，对新批次生效')
    await loadConfig()
  } finally {
    saving.value = false
  }
}

async function doPreview() {
  previewing.value = true
  try {
    previewResult.value = await previewConclusion(previewForm)
  } finally {
    previewing.value = false
  }
}

function exportConfig() {
  const payload = {
    elems: elems.value,
    projectRules: projectRules.value.map((rule) => ({
      ...rule,
      condsJson: rule.isBackup ? '[]' : JSON.stringify(rule.conds)
    })),
    riskRules: riskRules.value,
    riskBackup: riskBackup.value
  }
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = `rule-conclusion-config-${new Date().toISOString().slice(0, 10)}.json`
  link.click()
  URL.revokeObjectURL(link.href)
  toast('结论配置已导出')
}

function elemTypeLabel(code?: string) {
  return elemTypeOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function elemTypeTag(code?: string) {
  if (code === 'ENUM') return 'blue'
  if (code === 'TEXT') return 'purple'
  if (code === 'SWITCH') return 'amber'
  return 'gray'
}
</script>

<style scoped>
.con-elem-wrap {
  grid-template-columns: 248px minmax(0, 1fr);
  padding-bottom: 16px;
}

.con-elem-wrap .con-elem-side {
  padding: 16px 0 0 16px;
  border-right: 0;
  background: #fff;
}

.con-elem-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-right: 14px;
}

.con-elem-wrap .con-elem-item {
  min-height: 54px;
  padding: 13px 16px;
  border: 1px solid #e4e8ef;
  border-radius: 10px;
  background: #fff;
  font-size: 14px;
}

.con-elem-wrap .con-elem-item.on {
  border-color: #2f97d1;
  background: #eef7fd;
  box-shadow: inset 0 0 0 1px #2f97d1;
}

.con-elem-item.is-disabled .con-elem-name {
  color: #98a2b3;
}

.con-elem-main {
  margin: 16px 16px 0 0;
  padding: 20px 22px;
  border: 1px solid #e1e6ee;
  border-radius: 12px;
  background: #fff;
}

.con-elem-detail-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.con-elem-title-line {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.con-elem-title {
  font-size: 18px;
  color: #1f2937;
}

.con-elem-ops {
  display: flex;
  align-items: center;
  gap: 18px;
  flex: none;
}

.con-elem-action {
  padding: 4px 2px;
  border: 0;
  background: transparent;
  color: #2589c5;
  font-size: 13px;
  cursor: pointer;
}

.con-elem-action.danger {
  color: #c93b32;
}

.con-elem-meta {
  margin: 0 0 14px;
  padding: 10px 14px;
  border: 1px solid #edf1f6;
  border-radius: 8px;
  background: #fbfcfe;
}

.con-elem-meta > summary {
  color: #6b7280;
  font-size: 12.5px;
  cursor: pointer;
  user-select: none;
}

.con-elem-meta[open] > summary {
  margin-bottom: 12px;
}

.con-elem-prompt label {
  color: #6b7280;
  font-size: 13px;
}

.con-elem-prompt textarea {
  min-height: 245px;
  line-height: 1.8;
}
</style>
