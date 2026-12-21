<template>
  <div class="card">
    <div class="tpl-head-row">
      <b style="font-size: 12.5px; font-weight: 600; color: #374151; white-space: nowrap">模板列表</b>
      <button class="btn ghost small" style="flex: none" @click="createTemplate">＋ 新建模板</button>
      <div class="tpl-cur">
        <b>{{ current?.name || '—' }}</b>
        <span class="tag blue" style="font-size: 11px">版本 {{ current?.version || '—' }}</span>
      </div>
      <div style="display: flex; gap: 8px; flex: none; margin-left: auto">
        <button class="btn ghost small" @click="openLogic">结论逻辑</button>
        <button class="btn ghost small" @click="openVersions">版本记录</button>
        <button class="btn ghost small" @click="renameTemplate">重命名</button>
        <button class="btn primary small" @click="saveTemplate">保存模板</button>
      </div>
    </div>

    <div class="tpl-body">
      <aside class="tpl-side">
        <div class="tpl-side-list">
          <div
            v-for="item in templates"
            :key="item.id"
            class="tpl-item"
            :class="{ active: item.id === currentId }"
            @click="selectTemplate(item.id)"
          >
            <b>{{ item.name }}</b>
            <span>{{ item.version }} · {{ item.updatedBy || '—' }}</span>
          </div>
          <div v-if="!templates.length" style="color: #9ca3af; font-size: 12px; padding: 10px 2px">暂无模板</div>
        </div>
      </aside>

      <div class="te-wrap">
        <div class="te-tb">
          <div class="te-tr">
            <select class="te-sel" title="段落样式" @change="onBlockChange">
              <option value="">正文</option>
              <option value="h1">标题 1</option>
              <option value="h2">标题 2</option>
              <option value="h3">标题 3</option>
              <option value="blockquote">引文</option>
            </select>
            <span class="te-sp"></span>
            <button class="te-b" title="加粗" @mousedown.prevent @click="cmd('bold')"><b>B</b></button>
            <button class="te-b" title="斜体" @mousedown.prevent @click="cmd('italic')"><i>I</i></button>
            <button class="te-b" title="下划线" @mousedown.prevent @click="cmd('underline')"><u>U</u></button>
            <button class="te-b" title="清除选中文字格式" @mousedown.prevent @click="cmd('removeFormat')">⌫</button>
            <span class="te-sp"></span>
            <select class="te-sel" title="字体" @change="onFontChange">
              <option value="">字体</option>
              <option value="FangSong,仿宋_GB2312,serif">仿宋</option>
              <option value="SimSun,宋体,serif">宋体</option>
              <option value="'Microsoft YaHei',sans-serif">黑体</option>
              <option value="KaiTi,楷体,serif">楷体</option>
            </select>
            <select class="te-sel" title="字号" @change="onSizeChange">
              <option value="">字号</option>
              <option value="12">小四</option>
              <option value="10.5">五号</option>
              <option value="14">四号</option>
              <option value="16">三号</option>
            </select>
            <label class="te-clr" title="字体颜色">
              <span>A</span>
              <input type="color" value="#0c447c" @change="onColorChange" />
            </label>
            <span class="te-sp"></span>
            <button class="te-b" title="左对齐" @mousedown.prevent @click="cmd('justifyLeft')">≡</button>
            <button class="te-b" title="居中" @mousedown.prevent @click="cmd('justifyCenter')">≣</button>
            <button class="te-b" title="右对齐" @mousedown.prevent @click="cmd('justifyRight')">≢</button>
            <button class="te-b" title="项目符号" @mousedown.prevent @click="cmd('insertUnorderedList')">•</button>
            <button class="te-b" title="编号列表" @mousedown.prevent @click="cmd('insertOrderedList')">1.</button>
          </div>
          <div class="te-tr">
            <button class="te-b" style="width: auto; padding: 0 8px" title="插入表格" @mousedown.prevent @click="insertTable">
              ▦ 表格
            </button>
            <select class="te-sel" style="max-width: 138px" title="插入项目信息字段占位" @change="onFieldChange">
              <option value="">项目信息字段</option>
              <option v-for="item in fieldOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
            <select class="te-sel" style="max-width: 158px" title="插入正文区块" @change="onBlockInsert">
              <option value="">正文区块</option>
              <option v-for="item in blockOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
            <button class="te-b" style="width: auto; padding: 0 8px" title="插入分页符" @mousedown.prevent @click="insertPageBreak">
              ⌦ 分页
            </button>
            <span class="te-sp"></span>
            <button class="te-b" title="撤销" @mousedown.prevent @click="cmd('undo')">↶</button>
            <button class="te-b" title="重做" @mousedown.prevent @click="cmd('redo')">↷</button>
            <span style="margin-left: auto; display: flex; align-items: center; gap: 6px">
              <button class="btn ghost small" style="flex: none" @click="pickFile">导入模板</button>
              <button class="btn ghost small" style="flex: none" @click="clearContent">清空正文</button>
            </span>
            <input ref="fileInput" type="file" accept=".docx,.html,.htm,.txt,.md" style="display: none" @change="onImport" />
          </div>
        </div>

        <div class="te-paper-wrap">
          <div
            ref="editor"
            class="te-paper"
            contenteditable="true"
            spellcheck="false"
            @input="stat"
            @keyup="rememberSelection"
            @mouseup="rememberSelection"
          ></div>
        </div>
        <div class="te-ft">
          <span>正文 {{ stats.chars }} 字 · 预计 {{ stats.pages }} 页 · 占位字段 {{ stats.fields }} 个</span>
          <span style="margin-left: auto; white-space: nowrap">所见即所得编辑；带底色标签为运行时填充的占位字段</span>
        </div>
      </div>
    </div>
  </div>

  <!-- 版本记录 -->
  <div v-if="ver.open" class="rpt-mask" @click.self="ver.open = false">
    <div class="rpt-modal" style="width: 680px">
      <div class="rpt-modal-hd">
        <span class="t">版本记录 · {{ current?.name }}</span>
        <span class="rpt-x" style="margin-left: auto" @click="ver.open = false">✕</span>
      </div>
      <div class="rpt-modal-bd">
        <div class="rpt-ver-list">
          <div v-for="item in ver.list" :key="item.id" class="rpt-ver-item">
            <span class="v">{{ item.versionNo }}</span>
            <span class="n">{{ item.changeNote || '—' }}</span>
            <span class="m">{{ item.createdName || item.createdBy }} · {{ shortTime(item.createTime) }}</span>
            <a @click="previewVersion(item)">预览</a>
            <a @click="compareVersion(item)">比对</a>
            <a v-if="item.versionNo !== current?.version" @click="rollback(item)">回溯</a>
          </div>
        </div>
        <div style="margin-top: 10px; font-size: 11.5px; color: #6b7280">
          保存模板即生成新版本快照；回溯会以历史版本内容生成新版本，历史记录不覆盖。已生成的报告使用自身快照，不受模板修改影响。
        </div>
      </div>
      <div class="rpt-modal-ft">
        <button class="btn ghost small" @click="ver.open = false">关闭</button>
      </div>
    </div>
  </div>

  <!-- 版本预览 -->
  <div v-if="ver.previewOpen" class="rpt-mask" @click.self="ver.previewOpen = false">
    <div class="rpt-drawer">
      <div class="rpt-drawer-hd">
        <div>
          <div class="t">版本预览 — {{ ver.preview?.versionNo }}</div>
          <div class="s">{{ current?.name }} · {{ ver.preview?.changeNote || '—' }}</div>
        </div>
        <div class="rpt-x" @click="ver.previewOpen = false">✕</div>
      </div>
      <div class="rpt-drawer-bd">
        <div class="paper" v-html="ver.preview?.contentHtml || ''"></div>
      </div>
      <div class="rpt-drawer-ft">
        <button class="dbtn" style="margin-left: auto" @click="ver.previewOpen = false">关闭</button>
      </div>
    </div>
  </div>

  <!-- 版本比对 -->
  <div v-if="ver.compareOpen" class="rpt-mask" @click.self="ver.compareOpen = false">
    <div class="rpt-drawer" style="width: min(1080px, 96vw)">
      <div class="rpt-drawer-hd">
        <div>
          <div class="t">版本比对 — {{ ver.compareVer?.versionNo }} ↔ 当前 {{ current?.version }}</div>
          <div class="s">{{ current?.name }}</div>
        </div>
        <div class="rpt-x" @click="ver.compareOpen = false">✕</div>
      </div>
      <div class="rpt-drawer-bd">
        <div class="rpt-diff-sum">
          左侧为所选历史版本（{{ compareSummary.target }} 字），右侧为当前版本（{{ compareSummary.base }} 字）；
          当前版本相对该版本新增约 {{ compareSummary.added }} 字、减少约 {{ compareSummary.removed }} 字。
        </div>
        <div class="rpt-compare">
          <div class="col">
            <div class="col-hd">{{ ver.compareVer?.versionNo }} · {{ ver.compareVer?.changeNote || '—' }}</div>
            <div class="col-bd">
              <div class="paper" v-html="ver.compareVer?.contentHtml || ''"></div>
            </div>
          </div>
          <div class="col">
            <div class="col-hd">当前版本 {{ current?.version }}</div>
            <div class="col-bd">
              <div class="paper" v-html="current?.contentHtml || ''"></div>
            </div>
          </div>
        </div>
      </div>
      <div class="rpt-drawer-ft">
        <button class="dbtn" style="margin-left: auto" @click="ver.compareOpen = false">关闭</button>
      </div>
    </div>
  </div>

  <!-- 结论逻辑配置 -->
  <div v-if="logic.open" class="rpt-mask" @click.self="logic.open = false">
    <div class="rpt-drawer logic-drawer">
      <div class="rpt-drawer-hd">
        <div>
          <div class="t">结论逻辑配置 — {{ current?.name }}</div>
          <div class="s">按「条件 → 结论」录入映射规则，右侧实时生成伪代码，供 AI 生成总体结论时套用</div>
        </div>
        <div class="rpt-x" @click="logic.open = false">✕</div>
      </div>
      <div class="rpt-drawer-bd">
        <div class="logic-grid">
          <div class="logic-col">
            <div class="logic-col-hd">
              判定规则（启用 {{ logicEnabledCount }} / {{ logic.rules.length }}）
            </div>
            <div class="logic-rule-list">
              <div
                v-for="(r, i) in logic.rules"
                :key="i"
                class="logic-rule-row"
                :class="{ off: r.on !== 1 }"
              >
                <span class="logic-no">L{{ i + 1 }}</span>
                <input
                  type="checkbox"
                  :checked="r.on === 1"
                  @change="r.on = r.on === 1 ? 0 : 1"
                  title="启用 / 停用该规则"
                />
                <input
                  class="logic-rule-input"
                  :value="r.txt"
                  @input="r.txt = ($event.target as HTMLInputElement).value"
                  placeholder="规则格式：条件 → 结论"
                />
                <span class="logic-del" title="删除规则" @click="logic.rules.splice(i, 1)">✕</span>
              </div>
              <div v-if="!logic.rules.length" class="logic-empty">暂无规则，总体结论由人工复核评定</div>
            </div>
            <div class="logic-add">
              <input
                v-model="logic.newRule"
                class="logic-rule-input"
                placeholder="新增规则：条件 → 结论"
                @keyup.enter="addLogicRule"
              />
              <button class="btn primary small" @click="addLogicRule">＋ 添加规则</button>
            </div>
          </div>
          <div class="logic-col">
            <div class="logic-col-hd">伪代码预览（实时）</div>
            <pre class="logic-code"><code><span
              v-for="(l, i) in logicPseudo"
              :key="i"
              :class="l.cls"
            >{{ l.text }}<br /></span></code></pre>
          </div>
        </div>
      </div>
      <div class="rpt-drawer-ft">
        <button class="btn ghost small" style="margin-left: auto" @click="logic.open = false">取消</button>
        <button class="btn primary small" @click="saveLogic">保存配置</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import {
  createReportTemplate,
  fetchReportTemplate,
  fetchReportTemplates,
  fetchReportTemplateVersions,
  importReportTemplate,
  renameReportTemplate,
  rollbackReportTemplate,
  saveReportTemplate
} from '@/api/report'

const templates = ref<any[]>([])
const currentId = ref<number | null>(null)
const current = ref<any>(null)
const dicts = ref<DictMap>({})
const editor = ref<HTMLElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const stats = reactive({ chars: 0, pages: 1, fields: 0 })

const ver = reactive({
  open: false,
  list: [] as any[],
  previewOpen: false,
  preview: null as any,
  compareOpen: false,
  compareVer: null as any
})

interface LogicRule {
  on: number
  txt: string
}
const logic = reactive({
  open: false,
  rules: [] as LogicRule[],
  newRule: ''
})

const fieldOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'report_field'))
const blockOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'report_block'))

const logicEnabledCount = computed(() => logic.rules.filter((r) => r.on === 1).length)
const logicPseudo = computed(() => {
  const enabled = logic.rules.filter((r) => r.on === 1)
  const lines: { text: string; cls: string }[] = []
  lines.push({
    text: '// 规则按顺序执行、命中即出；未命中任何规则时，总体结论由人工复核评定',
    cls: 'ccm'
  })
  if (!enabled.length) {
    lines.push({ text: '-- 未启用任何规则：总体结论由人工复核评定 --', cls: 'ccm' })
  }
  enabled.forEach((r, i) => {
    const parts = r.txt.split('→')
    const cond = (parts[0] || '').trim()
    const out = parts.length > 1 ? parts.slice(1).join('→').trim() : ''
    lines.push({ text: `${i === 0 ? 'IF' : 'ELSE IF'} ${cond}`, cls: 'ckw' })
    if (out) {
      lines.push({ text: `THEN 总体结论 = "${out}"`, cls: 'ckw' })
    }
  })
  lines.push({ text: 'ELSE 总体结论 = "人工复核评定"', cls: 'ckw' })
  return lines
})

let savedRange: Range | null = null

const compareSummary = computed(() => {
  const base = stripHtml(current.value?.contentHtml || '')
  const target = stripHtml(ver.compareVer?.contentHtml || '')
  let prefix = 0
  while (prefix < base.length && prefix < target.length && base[prefix] === target[prefix]) {
    prefix++
  }
  let suffix = 0
  while (
    suffix < base.length - prefix &&
    suffix < target.length - prefix &&
    base[base.length - 1 - suffix] === target[target.length - 1 - suffix]
  ) {
    suffix++
  }
  return {
    base: base.length,
    target: target.length,
    added: Math.max(0, target.length - prefix - suffix),
    removed: Math.max(0, base.length - prefix - suffix)
  }
})

function stripHtml(html: string) {
  const div = document.createElement('div')
  div.innerHTML = html
  return (div.innerText || '').replace(/\s+/g, '')
}

function shortTime(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

async function loadTemplates(selectId?: number) {
  templates.value = await fetchReportTemplates()
  if (!templates.value.length) {
    current.value = null
    currentId.value = null
    if (editor.value) {
      editor.value.innerHTML = ''
    }
    stat()
    return
  }
  const target = selectId || currentId.value || templates.value[0].id
  const exists = templates.value.some((item) => item.id === target)
  await selectTemplate(exists ? target : templates.value[0].id)
}

async function selectTemplate(id: number) {
  const detail = await fetchReportTemplate(id)
  currentId.value = detail.id
  current.value = detail
  if (editor.value) {
    editor.value.innerHTML = detail.contentHtml || ''
  }
  await nextTick()
  stat()
}

function stat() {
  const el = editor.value
  if (!el) {
    return
  }
  const chars = (el.innerText || '').replace(/\s+/g, '').length
  stats.chars = chars
  stats.pages = Math.max(1, Math.ceil(chars / 800))
  stats.fields = el.querySelectorAll('[data-field]').length
}

function rememberSelection() {
  const selection = window.getSelection()
  if (selection && selection.rangeCount && editor.value?.contains(selection.anchorNode)) {
    savedRange = selection.getRangeAt(0).cloneRange()
  }
}

function restoreSelection() {
  if (!savedRange) {
    return
  }
  const selection = window.getSelection()
  selection?.removeAllRanges()
  selection?.addRange(savedRange)
}

function cmd(command: string, value?: string) {
  editor.value?.focus()
  restoreSelection()
  document.execCommand(command, false, value)
  rememberSelection()
  stat()
}

function onBlockChange(event: Event) {
  const el = event.target as HTMLSelectElement
  const value = el.value
  el.value = ''
  if (value) {
    cmd('formatBlock', value)
  }
}

function onFontChange(event: Event) {
  const el = event.target as HTMLSelectElement
  const value = el.value
  el.value = ''
  if (value) {
    cmd('fontName', value)
  }
}

function onSizeChange(event: Event) {
  const el = event.target as HTMLSelectElement
  const raw = el.value
  el.value = ''
  const map: Record<string, string> = { '10.5': '1', '12': '2', '14': '3', '16': '4' }
  if (raw) {
    cmd('fontSize', map[raw] || '3')
  }
}

function onColorChange(event: Event) {
  const el = event.target as HTMLInputElement
  const value = el.value
  if (value) {
    cmd('foreColor', value)
  }
}

function insertHtml(html: string) {
  editor.value?.focus()
  restoreSelection()
  document.execCommand('insertHTML', false, html)
  rememberSelection()
  stat()
}

function insertTable() {
  const cell = '<td style="border:1px solid #cfd8e5;padding:6px 7px"><br></td>'
  const row = `<tr>${cell.repeat(3)}</tr>`
  insertHtml(`<table style="width:100%;border-collapse:collapse;font-size:11.5px">${row.repeat(3)}</table><p><br></p>`)
}

function insertPageBreak() {
  insertHtml('<div class="te-page-break" contenteditable="false">—— 分页符 ——</div><p><br></p>')
}

function onFieldChange(event: Event) {
  const el = event.target as HTMLSelectElement
  const code = el.value
  el.value = ''
  const item = fieldOptions.value.find((option) => option.code === code)
  if (!item) {
    return
  }
  insertHtml(`<span class="te-ph" contenteditable="false" data-field="${item.code}">${item.name}</span>&nbsp;`)
}

function onBlockInsert(event: Event) {
  const el = event.target as HTMLSelectElement
  const code = el.value
  el.value = ''
  const item = blockOptions.value.find((option) => option.code === code)
  if (!item) {
    return
  }
  insertHtml(`<span class="te-ph te-block" contenteditable="false" data-field="${item.code}">${item.name}</span>`)
}

function pickFile() {
  fileInput.value?.click()
}

async function onImport(event: Event) {
  const el = event.target as HTMLInputElement
  const file = el.files?.[0]
  el.value = ''
  if (!file) {
    return
  }
  const data = await importReportTemplate(file)
  if (editor.value) {
    editor.value.innerHTML = data.contentHtml || ''
  }
  stat()
  toast('模板文件已导入正文，请核对后保存')
}

async function clearContent() {
  try {
    await ElMessageBox.confirm('清空后正文内容不可恢复（未保存前），确认清空？', '清空正文', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  if (editor.value) {
    editor.value.innerHTML = '<p><br></p>'
  }
  stat()
}

async function saveTemplate() {
  if (!current.value) {
    toast('请先选择模板', 'warn')
    return
  }
  const html = editor.value?.innerHTML || ''
  if (!html.trim()) {
    toast('报告正文不能为空', 'err')
    return
  }
  const data = await saveReportTemplate(current.value.id, {
    contentHtml: html,
    configJson: current.value.configJson,
    changeNote: '保存模板正文'
  })
  current.value = data
  toast(`模板已保存，版本号更新为 ${data.version}`)
  await loadTemplates(data.id)
}

async function createTemplate() {
  try {
    const { value } = await ElMessageBox.prompt('请输入新模板名称', '新建模板', {
      inputValue: '审核报告模板',
      confirmButtonText: '创建',
      cancelButtonText: '取消',
      inputValidator: (val: string) => (val && val.trim() ? true : '请填写模板名称')
    })
    const data = await createReportTemplate({
      name: value.trim(),
      contentHtml: editor.value?.innerHTML || '',
      configJson: current.value?.configJson
    })
    toast(`模板已创建：${data.name}（${data.version}）`)
    await loadTemplates(data.id)
  } catch {
    // 取消新建
  }
}

async function renameTemplate() {
  if (!current.value) {
    toast('请先选择模板', 'warn')
    return
  }
  try {
    const { value } = await ElMessageBox.prompt('请输入模板名称', '重命名模板', {
      inputValue: current.value.name,
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValidator: (val: string) => (val && val.trim() ? true : '请填写模板名称')
    })
    const data = await renameReportTemplate(current.value.id, value.trim())
    current.value = data
    toast('模板已重命名')
    await loadTemplates(data.id)
  } catch {
    // 取消重命名
  }
}

async function openVersions() {
  if (!current.value) {
    toast('请先选择模板', 'warn')
    return
  }
  ver.list = await fetchReportTemplateVersions(current.value.id)
  ver.open = true
}

function previewVersion(item: any) {
  ver.preview = item
  ver.previewOpen = true
}

function compareVersion(item: any) {
  ver.compareVer = item
  ver.compareOpen = true
}

async function rollback(item: any) {
  try {
    await ElMessageBox.confirm(
      `确认回溯至版本 ${item.versionNo}？系统将以该版本内容生成新版本，历史版本保留。`,
      '版本回溯',
      { confirmButtonText: '回溯', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  const data = await rollbackReportTemplate(current.value.id, item.id)
  ver.open = false
  ver.compareOpen = false
  ver.previewOpen = false
  toast(`已回溯，当前版本 ${data.version}`)
  await loadTemplates(data.id)
}

function parseConfigJson(raw?: string | null): Record<string, any> {
  if (!raw) {
    return {}
  }
  try {
    const value = JSON.parse(raw)
    return value && typeof value === 'object' ? (value as Record<string, any>) : {}
  } catch {
    return {}
  }
}

function openLogic() {
  if (!current.value) {
    toast('请先选择模板', 'warn')
    return
  }
  const cfg = parseConfigJson(current.value.configJson)
  logic.rules = Array.isArray(cfg.logic)
    ? (cfg.logic as any[]).map((r) => ({
        on: r && r.on ? 1 : 0,
        txt: String((r && r.txt) || '')
      }))
    : []
  logic.newRule = ''
  logic.open = true
}

function addLogicRule() {
  const value = logic.newRule.trim()
  if (!value) {
    toast('请按「条件 → 结论」格式输入判定规则', 'warn')
    return
  }
  logic.rules.push({ on: 1, txt: value })
  logic.newRule = ''
}

async function saveLogic() {
  if (!current.value) {
    return
  }
  const cfg = parseConfigJson(current.value.configJson)
  cfg.logic = logic.rules
  const configJson = JSON.stringify(cfg)
  const data = await saveReportTemplate(current.value.id, {
    contentHtml: editor.value?.innerHTML || '',
    configJson,
    changeNote: `更新结论逻辑（启用 ${logicEnabledCount.value} / ${logic.rules.length} 条规则）`
  })
  current.value = data
  logic.open = false
  toast(`结论逻辑已保存，版本号更新为 ${data.version}`)
  await loadTemplates(data.id)
}

onMounted(async () => {
  dicts.value = await fetchDicts(['report_field', 'report_block'])
  await loadTemplates()
})
</script>

<style scoped>
.logic-drawer {
  width: min(960px, 94vw);
}
.logic-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.logic-col-hd {
  font-size: 12.5px;
  font-weight: 600;
  color: #374151;
  margin-bottom: 8px;
}
.logic-rule-list {
  min-height: 220px;
  max-height: 360px;
  overflow-y: auto;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 6px;
  background: #fafafa;
}
.logic-rule-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 4px;
  border-radius: 6px;
}
.logic-rule-row.off .logic-rule-input {
  color: #9ca3af;
}
.logic-no {
  width: 22px;
  font-size: 11px;
  color: #9ca3af;
  font-weight: 600;
  flex: none;
}
.logic-rule-row input[type='checkbox'] {
  width: auto;
  flex: none;
}
.logic-rule-input {
  flex: 1;
  min-width: 0;
  height: 30px;
  border: 1px solid #d5d3c8;
  border-radius: 8px;
  padding: 0 10px;
  font-size: 12.5px;
  background: #fff;
}
.logic-del {
  color: #bf3a2b;
  cursor: pointer;
  font-size: 13px;
  flex: none;
  padding: 0 4px;
}
.logic-empty {
  color: #9ca3af;
  font-size: 12px;
  padding: 20px 8px;
  text-align: center;
}
.logic-add {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}
.logic-code {
  background: #1f2937;
  color: #e5e7eb;
  border-radius: 8px;
  padding: 12px 14px;
  font-size: 12px;
  line-height: 1.7;
  min-height: 220px;
  max-height: 360px;
  overflow: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  white-space: pre-wrap;
  margin: 0;
}
.logic-code .ckw {
  color: #f0abfc;
  font-weight: 600;
}
.logic-code .ccm {
  color: #9ca3af;
}
</style>

<style scoped>
@media (max-width: 900px) {
  .logic-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
