<template>
  <div class="card">
    <h3>
      参数配置
      <span style="margin-left: auto; display: flex; gap: 8px">
        <button v-perm="'system:param:create'" class="btn ghost small" @click="openCreate">＋ 新增参数</button>
        <button class="btn ghost small" @click="openChanges">变更记录</button>
      </span>
    </h3>
    <div class="um-note">
      参数修改后即时生效并记入审计日志；如配置异常可通过“恢复默认”回退到出厂值。
    </div>

    <div class="rpt-filters">
      <select v-model="category" @change="load">
        <option value="">全部分类</option>
        <option v-for="item in options('param_category')" :key="item.code" :value="item.code">
          {{ item.name }}
        </option>
      </select>
      <input v-model="keyword" class="search" placeholder="按参数键 / 名称检索" />
      <button class="btn primary small" @click="load">查询</button>
      <button class="btn ghost small" @click="resetQuery">重置</button>
    </div>

    <table>
      <thead>
        <tr>
          <th style="width: 18%">参数键</th>
          <th style="width: 18%">参数名称</th>
          <th style="width: 8%">分类</th>
          <th style="width: 8%">类型</th>
          <th style="width: 18%">参数值</th>
          <th style="width: 12%">默认值</th>
          <th style="width: 12%">更新时间</th>
          <th style="width: 16%">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in filteredRows" :key="row.id">
          <td>{{ row.paramKey }}</td>
          <td>
            {{ row.paramName }}
            <span v-if="row.paramValue !== row.defaultValue" class="tag amber" style="margin-left: 6px">已调整</span>
          </td>
          <td>{{ dictName('param_category', row.category) }}</td>
          <td>{{ dictName('param_type', row.paramType) }}</td>
          <td>
            <select v-if="editingId === row.id && row.paramType === 'SWITCH'" v-model="editValue">
              <option value="true">true</option>
              <option value="false">false</option>
            </select>
            <input
              v-else-if="editingId === row.id"
              v-model="editValue"
              class="inline-input"
              type="text"
            />
            <span v-else>{{ row.paramValue ?? '—' }}</span>
          </td>
          <td>{{ row.defaultValue ?? '—' }}</td>
          <td>{{ row.updateTime || '—' }}</td>
          <td>
            <template v-if="editingId === row.id">
              <button class="btn primary small" :disabled="saving" @click="save(row)">保存</button>
              <button class="btn ghost small" @click="cancelEdit">取消</button>
            </template>
            <template v-else>
              <button class="btn ghost small" v-perm="'system:param:update'" @click="startEdit(row)">修改</button>
              <button class="btn ghost small" v-perm="'system:param:reset'" @click="restore(row)">恢复默认</button>
            </template>
          </td>
        </tr>
        <tr v-if="!filteredRows.length"><td colspan="8" class="empty-cell">暂无参数配置</td></tr>
      </tbody>
    </table>

    <div v-if="createState.show" class="modal-mask" @click.self="closeCreate">
      <div class="modal" style="width: 620px">
        <div class="modal-head">新增参数<span class="x" @click="closeCreate">✕</span></div>
        <div class="modal-body">
          <div class="form-grid">
            <div class="field">
              <label>参数键 <em>*</em></label>
              <input v-model="createState.form.paramKey" placeholder="如 audit.retry.max" />
            </div>
            <div class="field">
              <label>参数名称 <em>*</em></label>
              <input v-model="createState.form.paramName" placeholder="如 同步任务最大重试次数" />
            </div>
            <div class="field">
              <label>参数值 <em>*</em></label>
              <input v-model="createState.form.paramValue" placeholder="当前生效值" />
            </div>
            <div class="field">
              <label>默认值 <em>*</em></label>
              <input v-model="createState.form.defaultValue" placeholder="恢复默认时使用" />
            </div>
            <div class="field">
              <label>类型 <em>*</em></label>
              <select v-model="createState.form.paramType">
                <option v-for="item in options('param_type')" :key="item.code" :value="item.code">
                  {{ item.name }}
                </option>
              </select>
            </div>
            <div class="field">
              <label>所属分类 <em>*</em></label>
              <select v-model="createState.form.category">
                <option v-for="item in options('param_category')" :key="item.code" :value="item.code">
                  {{ item.name }}
                </option>
              </select>
            </div>
          </div>
          <div class="field" style="margin-top: 12px">
            <label>说明</label>
            <input v-model="createState.form.remark" placeholder="选填：该参数影响什么，便于运维判断" />
          </div>
          <div class="um-note" style="margin: 12px 0 0">
            新增参数后即时生效；参数键全局唯一，重复提交将被拒绝。
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost small" @click="closeCreate">取消</button>
          <button class="btn primary small" :disabled="createState.saving" @click="submitCreate">保存</button>
        </div>
      </div>
    </div>

    <div v-if="changeState.show" class="modal-mask" @click.self="changeState.show = false">
      <div class="modal" style="width: 760px">
        <div class="modal-head">参数变更记录<span class="x" @click="changeState.show = false">✕</span></div>
        <div class="modal-body">
          <table>
            <thead>
              <tr>
                <th style="width: 150px">时间</th>
                <th style="width: 110px">操作人</th>
                <th style="width: 110px">操作</th>
                <th>对象与说明</th>
                <th style="width: 74px">结果</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in changeState.rows" :key="row.id">
                <td>{{ formatTime(row.createTime) }}</td>
                <td>{{ row.username || '—' }}</td>
                <td>{{ row.action || '—' }}</td>
                <td>
                  <div>{{ row.target || '—' }}</div>
                  <div v-if="row.detail" class="chg-detail">{{ row.detail }}</div>
                </td>
                <td>
                  <span class="tag" :class="row.result === 'FAIL' ? 'red' : 'green'">
                    {{ row.result === 'FAIL' ? '失败' : '成功' }}
                  </span>
                </td>
              </tr>
              <tr v-if="!changeState.rows.length">
                <td colspan="5" class="empty-cell">暂无参数变更记录</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost small" @click="openChanges">刷新</button>
          <button class="btn ghost small" @click="changeState.show = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createParam, fetchDicts, fetchParamChanges, fetchParams, resetParam, updateParam } from '@/api/system'

const dicts = ref<Record<string, any[]>>({})
const rows = ref<any[]>([])
const keyword = ref('')
const category = ref('')
const editingId = ref<number | null>(null)
const editValue = ref('')
const saving = ref(false)
const createState = reactive({
  show: false,
  saving: false,
  form: {
    paramKey: '',
    paramName: '',
    paramValue: '',
    defaultValue: '',
    paramType: 'TEXT',
    category: 'BUSINESS',
    remark: ''
  }
})
const changeState = reactive<{ show: boolean; rows: any[] }>({ show: false, rows: [] })

const filteredRows = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((row) => {
    const matchCategory = !category.value || row.category === category.value
    const matchKeyword =
      !kw ||
      String(row.paramKey).toLowerCase().includes(kw) ||
      String(row.paramName).toLowerCase().includes(kw)
    return matchCategory && matchKeyword
  })
})

function options(type: string) {
  return dicts.value[type] || []
}

function dictName(type: string, code: string) {
  return options(type).find((item) => item.code === code)?.name || code || '—'
}

function formatTime(value?: string) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

async function load() {
  rows.value = (await fetchParams()) || []
}

function resetQuery() {
  keyword.value = ''
  category.value = ''
  load()
}

function startEdit(row: any) {
  editingId.value = row.id
  editValue.value = row.paramValue ?? ''
}

function cancelEdit() {
  editingId.value = null
  editValue.value = ''
}

async function save(row: any) {
  saving.value = true
  try {
    await updateParam(row.id, editValue.value)
    ElMessage.success('参数已更新')
    cancelEdit()
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function restore(row: any) {
  await ElMessageBox.confirm(`确认将 ${row.paramName} 恢复为默认值？`, '提示')
  try {
    await resetParam(row.id)
    ElMessage.success('已恢复默认值')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

function openCreate() {
  createState.form = {
    paramKey: '',
    paramName: '',
    paramValue: '',
    defaultValue: '',
    paramType: options('param_type')[0]?.code || 'TEXT',
    category: options('param_category')[0]?.code || 'BUSINESS',
    remark: ''
  }
  createState.show = true
}

function closeCreate() {
  createState.show = false
}

async function submitCreate() {
  const form = createState.form
  if (!form.paramKey.trim()) {
    ElMessage.warning('请填写参数键')
    return
  }
  if (!form.paramName.trim()) {
    ElMessage.warning('请填写参数名称')
    return
  }
  if (!form.paramValue.trim()) {
    ElMessage.warning('请填写参数值')
    return
  }
  if (!form.defaultValue.trim()) {
    ElMessage.warning('请填写默认值')
    return
  }
  createState.saving = true
  try {
    await createParam(form)
    ElMessage.success('参数已新增并即时生效')
    createState.show = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '新增失败')
  } finally {
    createState.saving = false
  }
}

async function openChanges() {
  try {
    changeState.rows = (await fetchParamChanges(50)) || []
    changeState.show = true
  } catch (e: any) {
    ElMessage.error(e?.message || '变更记录加载失败')
  }
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts(['param_category', 'param_type'])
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

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

.inline-input,
td select {
  height: 30px;
  border: 1px solid #d5d3c8;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12.5px;
  font-family: inherit;
  color: #374151;
  background: #fff;
  width: 100%;
  max-width: 220px;
}

.chg-detail {
  margin-top: 2px;
  font-size: 11.5px;
  color: #9ca3af;
  line-height: 1.6;
}
</style>
