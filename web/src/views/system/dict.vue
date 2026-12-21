<template>
  <div class="card">
    <h3>数据字典</h3>
    <div class="um-note">
      页面中的业务枚举统一取自字典项；字典编码用于接口传值，字典名称用于页面展示，修改后各业务页面即时生效。
    </div>

    <div class="dict-layout">
      <div class="dict-side">
        <div class="dict-side-head">
          <input v-model="typeKeyword" class="search" placeholder="检索分类" />
          <button class="btn ghost small" v-perm="'system:dict:create'" @click="openCreateType">新建分类</button>
        </div>
        <div class="dict-type-list">
          <div
            v-for="type in filteredTypes"
            :key="type.id"
            class="dict-type-item"
            :class="{ active: selectedType?.id === type.id }"
            @click="selectType(type)"
          >
            <span class="dict-type-name">{{ type.name }}</span>
            <span class="dict-type-code">{{ type.code }}</span>
            <span class="dict-type-actions">
              <a v-perm="'system:dict:update'" @click.stop="openEditType(type)">编辑</a>
              <a v-perm="'system:dict:delete'" class="danger" @click.stop="removeType(type)">删除</a>
            </span>
          </div>
          <div v-if="!filteredTypes.length" class="empty-cell">暂无字典分类</div>
        </div>
        <div class="dict-legend">
          共 {{ types.length }} 类 · 当前分类 {{ items.length }} 个字典项
        </div>
      </div>

      <div class="dict-main">
        <div class="dict-main-head">
          <span class="dict-main-title">
            字典项<template v-if="selectedType"> · {{ selectedType.name }}</template>
          </span>
          <span class="dict-main-tools">
            <input v-model="itemKeyword" class="search" placeholder="检索字典项" />
            <button
              class="btn ghost small"
              :disabled="!selectedType || !items.length"
              @click="exportItems"
            >
              导出
            </button>
            <button
              class="btn ghost small"
              v-perm="'system:dict:create'"
              :disabled="!selectedType"
              @click="openCreateItem"
            >
              新建字典项
            </button>
          </span>
        </div>

        <table>
          <thead>
            <tr>
              <th style="width: 18%">编码</th>
              <th style="width: 24%">名称</th>
              <th style="width: 10%">排序</th>
              <th style="width: 12%">状态</th>
              <th style="width: 16%">标签颜色</th>
              <th style="width: 20%">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filteredItems" :key="item.id">
              <td>{{ item.code }}</td>
              <td>{{ item.name }}</td>
              <td>{{ item.sort }}</td>
              <td>
                <span class="tag" :class="item.status === 1 ? 'green' : 'gray'">
                  {{ item.status === 1 ? '启用' : '停用' }}
                </span>
              </td>
              <td>
                <span v-if="item.remark" class="tag" :class="item.remark">{{ item.remark }}</span>
                <span v-else>—</span>
              </td>
              <td>
                <button class="btn ghost small" v-perm="'system:dict:update'" @click="openEditItem(item)">编辑</button>
                <button class="btn danger small" v-perm="'system:dict:delete'" @click="removeItem(item)">删除</button>
              </td>
            </tr>
            <tr v-if="!filteredItems.length">
              <td colspan="6" class="empty-cell">{{ selectedType ? '暂无字典项' : '请先选择字典分类' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>

  <div v-if="typeFormVisible" class="modal-mask">
    <div class="modal" style="width: 460px">
      <div class="modal-head">
        <span>{{ currentType ? '编辑字典分类' : '新建字典分类' }}</span>
        <span class="x" @click="typeFormVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>字典编码</label>
          <input v-model="typeForm.code" placeholder="小写字母、数字与下划线" />
        </div>
        <div class="field">
          <label>字典名称</label>
          <input v-model="typeForm.name" placeholder="请输入字典名称" />
        </div>
        <div class="field">
          <label>状态</label>
          <select v-model.number="typeForm.status">
            <option v-for="item in options('dict_status')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="typeFormVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitType">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>

  <div v-if="itemFormVisible" class="modal-mask">
    <div class="modal" style="width: 480px">
      <div class="modal-head">
        <span>{{ currentItem ? '编辑字典项' : '新建字典项' }}</span>
        <span class="x" @click="itemFormVisible = false">✕</span>
      </div>
      <div class="modal-body">
        <div class="field">
          <label>所属分类</label>
          <input :value="selectedType?.name" disabled />
        </div>
        <div class="field">
          <label>字典项编码</label>
          <input v-model="itemForm.code" placeholder="接口传值使用的编码" />
        </div>
        <div class="field">
          <label>字典项名称</label>
          <input v-model="itemForm.name" placeholder="页面展示名称" />
        </div>
        <div class="field">
          <label>排序</label>
          <input v-model.number="itemForm.sort" type="number" min="0" />
        </div>
        <div class="field">
          <label>状态</label>
          <select v-model.number="itemForm.status">
            <option v-for="item in options('dict_status')" :key="item.code" :value="Number(item.code)">
              {{ item.name }}
            </option>
          </select>
        </div>
        <div class="field">
          <label>标签颜色</label>
          <select v-model="itemForm.remark">
            <option value="">无</option>
            <option value="blue">蓝色</option>
            <option value="green">绿色</option>
            <option value="red">红色</option>
            <option value="amber">橙色</option>
            <option value="gray">灰色</option>
          </select>
        </div>
      </div>
      <div class="modal-foot">
        <button class="btn ghost small" @click="itemFormVisible = false">取消</button>
        <button class="btn primary small" :disabled="saving" @click="submitItem">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  fetchDictItems,
  fetchDicts,
  fetchDictTypes,
  updateDictItem,
  updateDictType
} from '@/api/system'

const dicts = ref<Record<string, any[]>>({})
const types = ref<any[]>([])
const items = ref<any[]>([])
const selectedType = ref<any>(null)
const typeKeyword = ref('')
const itemKeyword = ref('')
const saving = ref(false)
const typeFormVisible = ref(false)
const itemFormVisible = ref(false)
const currentType = ref<any>(null)
const currentItem = ref<any>(null)
const typeForm = reactive({ code: '', name: '', status: 1 })
const itemForm = reactive({ code: '', name: '', sort: 0, status: 1, remark: '' })

const filteredTypes = computed(() => {
  const kw = typeKeyword.value.trim().toLowerCase()
  if (!kw) {
    return types.value
  }
  return types.value.filter(
    (type) =>
      String(type.code).toLowerCase().includes(kw) || String(type.name).toLowerCase().includes(kw)
  )
})

const filteredItems = computed(() => {
  const kw = itemKeyword.value.trim().toLowerCase()
  if (!kw) {
    return items.value
  }
  return items.value.filter(
    (item) =>
      String(item.code).toLowerCase().includes(kw) || String(item.name).toLowerCase().includes(kw)
  )
})

function options(type: string) {
  return dicts.value[type] || []
}

async function loadTypes(keepSelected = true) {
  types.value = (await fetchDictTypes()) || []
  const hit = keepSelected
    ? types.value.find((type) => type.id === selectedType.value?.id)
    : null
  await selectType(hit || types.value[0] || null)
}

async function selectType(type: any) {
  selectedType.value = type
  items.value = type ? (await fetchDictItems(type.code)) || [] : []
}

function openCreateType() {
  currentType.value = null
  Object.assign(typeForm, { code: '', name: '', status: 1 })
  typeFormVisible.value = true
}

function openEditType(type: any) {
  currentType.value = type
  Object.assign(typeForm, { code: type.code, name: type.name, status: type.status })
  typeFormVisible.value = true
}

async function submitType() {
  if (!typeForm.code.trim() || !typeForm.name.trim()) {
    ElMessage.warning('请填写字典编码与名称')
    return
  }
  saving.value = true
  try {
    if (currentType.value) {
      await updateDictType(currentType.value.id, { ...typeForm })
    } else {
      await createDictType({ ...typeForm })
    }
    ElMessage.success('保存成功')
    typeFormVisible.value = false
    await loadTypes()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function removeType(type: any) {
  await ElMessageBox.confirm(`确认删除字典分类 ${type.name}？`, '提示')
  try {
    await deleteDictType(type.id)
    ElMessage.success('分类已删除')
    if (selectedType.value?.id === type.id) {
      selectedType.value = null
    }
    await loadTypes()
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

function openCreateItem() {
  if (!selectedType.value) {
    ElMessage.warning('请先选择字典分类')
    return
  }
  currentItem.value = null
  Object.assign(itemForm, {
    code: '',
    name: '',
    sort: items.value.length + 1,
    status: 1,
    remark: ''
  })
  itemFormVisible.value = true
}

function openEditItem(item: any) {
  currentItem.value = item
  Object.assign(itemForm, {
    code: item.code,
    name: item.name,
    sort: item.sort,
    status: item.status,
    remark: item.remark || ''
  })
  itemFormVisible.value = true
}

async function submitItem() {
  if (!itemForm.code.trim() || !itemForm.name.trim()) {
    ElMessage.warning('请填写字典项编码与名称')
    return
  }
  saving.value = true
  try {
    const payload = { ...itemForm, typeCode: selectedType.value.code }
    if (currentItem.value) {
      await updateDictItem(currentItem.value.id, payload)
    } else {
      await createDictItem(payload)
    }
    ElMessage.success('保存成功')
    itemFormVisible.value = false
    await selectType(selectedType.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function removeItem(item: any) {
  await ElMessageBox.confirm(`确认删除字典项 ${item.name}？`, '提示')
  try {
    await deleteDictItem(item.id)
    ElMessage.success('字典项已删除')
    await selectType(selectedType.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

/** 导出当前分类字典项为 CSV（带 BOM，Excel 可直接打开）。 */
function exportItems() {
  if (!selectedType.value || !items.value.length) {
    ElMessage.warning('当前分类暂无可导出的字典项')
    return
  }
  const header = ['字典编码', '字典名称', '排序', '状态', '标签颜色']
  const lines = items.value.map((item) => [
    item.code,
    item.name,
    item.sort,
    item.status === 1 ? '启用' : '停用',
    item.remark || ''
  ])
  const escape = (value: unknown) => `"${String(value ?? '').replace(/"/g, '""')}"`
  const csv = [header, ...lines].map((row) => row.map(escape).join(',')).join('\r\n')
  const blob = new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8;' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = `字典_${selectedType.value.name}_${new Date().toISOString().slice(0, 10)}.csv`
  link.click()
  URL.revokeObjectURL(link.href)
  ElMessage.success(`已导出 ${items.value.length} 个字典项`)
}

onMounted(async () => {
  try {
    dicts.value = await fetchDicts(['dict_status'])
  } catch {
    dicts.value = {}
  }
  await loadTypes(false)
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

.dict-layout {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.dict-side {
  width: 260px;
  flex: 0 0 260px;
  border: 1px solid #eef0f3;
  border-radius: 10px;
  overflow: hidden;
}

.dict-side-head {
  display: flex;
  gap: 6px;
  padding: 10px;
  border-bottom: 1px solid #eef0f3;
  background: #fafbfc;
}

.dict-side-head .search {
  width: 100%;
  min-width: 0;
}

.dict-type-list {
  max-height: 480px;
  overflow-y: auto;
}

.dict-type-item {
  padding: 9px 12px;
  border-bottom: 1px solid #f3f4f6;
  cursor: pointer;
  font-size: 12.5px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.dict-type-item:hover {
  background: #f7f9fc;
}

.dict-type-item.active {
  background: #e6f1fb;
}

.dict-type-name {
  color: #1f2937;
  font-weight: 500;
}

.dict-type-code {
  color: #9ca3af;
  font-size: 11px;
}

.dict-type-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
  font-size: 11.5px;
}

.dict-type-actions a {
  color: #185fa5;
  cursor: pointer;
}

.dict-type-actions a.danger {
  color: #a32d2d;
}

.dict-main {
  flex: 1;
  min-width: 0;
}

.dict-main-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.dict-main-title {
  font-size: 13px;
  font-weight: 600;
  color: #374151;
}

.dict-main-tools {
  display: flex;
  gap: 8px;
  align-items: center;
}

.empty-cell {
  text-align: center;
  color: #9ca3af;
  padding: 18px 0;
}

.dict-legend {
  padding: 8px 10px;
  border-top: 1px solid #eef1f5;
  font-size: 11px;
  color: #8a94a6;
}
</style>
