<template>
  <div ref="rootRef" class="rg" :class="{ open: open }">
    <div class="rg-box" @click="toggleOpen">
      <span class="rg-txt">
        <template v-if="selectedNode">
          <span class="rg-sel">{{ selectedNode.name }}</span>
          <span v-if="selectedNode.children?.length" class="rg-sup">上级</span>
        </template>
        <span v-else-if="fallbackLabel" class="rg-sel">{{ fallbackLabel }}</span>
        <span v-else class="ph">{{ placeholder }}</span>
      </span>
      <span class="rg-arrow">▾</span>
    </div>

    <div class="rg-pop" @click.stop>
      <input
        ref="searchInput"
        v-model="keyword"
        class="rg-q"
        placeholder="搜索区划名称 / 编码"
      />
      <div class="rg-nodes">
        <template v-for="row in visibleRows" :key="row.node.code">
          <div
            class="rg-node"
            :class="{ on: row.node.code === modelValue }"
            :style="{ paddingLeft: `${8 + row.level * 15}px` }"
            :title="regionPath(row.node.code)"
            @click="select(row.node)"
          >
            <span class="cw" @click.stop="toggle(row.node.code)">
              {{ hasChildren(row.node) ? (expanded.has(row.node.code) ? '▾' : '▸') : '' }}
            </span>
            <span class="nm">{{ row.node.name }}</span>
            <span v-if="hasChildren(row.node)" class="rg-lv">上级 · 含下级</span>
            <span class="cd">{{ row.node.code }}</span>
          </div>
        </template>
        <div v-if="!visibleRows.length" class="rg-none">没有匹配的区划</div>
      </div>
      <div class="rg-ft">
        <a v-if="modelValue || fallbackLabel" @click="clear">清空</a>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { fetchRegionTree, type RegionNode } from '@/api/region'

const props = withDefaults(
  defineProps<{
    modelValue?: string
    fallbackLabel?: string
    placeholder?: string
  }>(),
  {
    modelValue: '',
    fallbackLabel: '',
    placeholder: '请选择区划'
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'select', payload: { code: string; name: string; path: string } | null): void
}>()

const rootRef = ref<HTMLElement | null>(null)
const searchInput = ref<HTMLInputElement | null>(null)
const open = ref(false)
const keyword = ref('')
const tree = ref<RegionNode[]>([])
const expanded = ref<Set<string>>(new Set(['340000']))

const nodeMap = computed(() => {
  const map = new Map<string, RegionNode>()
  const walk = (nodes: RegionNode[]) => {
    nodes.forEach((node) => {
      map.set(node.code, node)
      if (node.children?.length) {
        walk(node.children)
      }
    })
  }
  walk(tree.value)
  return map
})

const selectedNode = computed(() =>
  props.modelValue ? nodeMap.value.get(props.modelValue) || null : null
)

const visibleRows = computed(() => {
  const keywordText = keyword.value.trim()
  if (keywordText) {
    const rows: Array<{ node: RegionNode; level: number }> = []
    nodeMap.value.forEach((node) => {
      if (node.name.includes(keywordText) || node.code.includes(keywordText)) {
        rows.push({ node, level: 0 })
      }
    })
    return rows.slice(0, 120)
  }

  const rows: Array<{ node: RegionNode; level: number }> = []
  const walk = (nodes: RegionNode[], level: number) => {
    nodes.forEach((node) => {
      rows.push({ node, level })
      if (expanded.value.has(node.code) && node.children?.length) {
        walk(node.children, level + 1)
      }
    })
  }
  walk(tree.value, 0)
  return rows
})

function hasChildren(node: RegionNode) {
  return !!node.children?.length
}

function regionPath(code: string) {
  const names: string[] = []
  let current = nodeMap.value.get(code)
  while (current) {
    names.unshift(current.name)
    current = current.parentCode ? nodeMap.value.get(current.parentCode) : undefined
  }
  return names.join(' / ')
}

function expandTo(code: string) {
  let node = nodeMap.value.get(code)
  while (node?.parentCode) {
    expanded.value.add(node.parentCode)
    node = nodeMap.value.get(node.parentCode)
  }
}

function toggle(code: string) {
  const next = new Set(expanded.value)
  if (next.has(code)) {
    next.delete(code)
  } else {
    next.add(code)
  }
  expanded.value = next
}

function toggleOpen() {
  open.value = !open.value
  if (open.value) {
    keyword.value = ''
    if (props.modelValue) {
      expandTo(props.modelValue)
    }
    nextTick(() => searchInput.value?.focus())
  }
}

function select(node: RegionNode) {
  expandTo(node.code)
  expanded.value = new Set(expanded.value)
  emit('update:modelValue', node.code)
  emit('select', { code: node.code, name: node.name, path: regionPath(node.code) })
  open.value = false
}

function clear() {
  emit('update:modelValue', '')
  emit('select', null)
  open.value = false
}

function handleDocumentClick(event: MouseEvent) {
  if (rootRef.value && !rootRef.value.contains(event.target as Node)) {
    open.value = false
  }
}

watch(
  () => props.modelValue,
  (code) => {
    if (code && nodeMap.value.has(code)) {
      expandTo(code)
      expanded.value = new Set(expanded.value)
    }
  }
)

onMounted(async () => {
  document.addEventListener('click', handleDocumentClick)
  try {
    tree.value = (await fetchRegionTree()) || []
    if (props.modelValue) {
      expandTo(props.modelValue)
      expanded.value = new Set(expanded.value)
    }
  } catch {
    tree.value = []
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocumentClick)
})
</script>

<style scoped>
.rg {
  position: relative;
  width: 100%;
}

.rg-box {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #fff;
  padding: 0 10px;
  font-size: 12.5px;
  color: #1f2937;
  cursor: pointer;
  box-sizing: border-box;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.rg-box:hover {
  border-color: #c6d3e0;
}

.rg.open .rg-box {
  border-color: #1b7fb8;
  box-shadow: 0 0 0 3px rgba(27, 127, 184, 0.08);
}

.rg-txt {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 5px;
  overflow: hidden;
  white-space: nowrap;
}

.rg-txt .ph {
  color: #9ca3af;
}

.rg-sel {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rg-sup {
  flex: none;
  font-size: 10px;
  line-height: 1.6;
  color: #155f8c;
  background: #e8f1fa;
  border-radius: 4px;
  padding: 0 5px;
  font-weight: 400;
}

.rg-arrow {
  flex: none;
  color: #8a94a6;
  font-size: 11px;
  line-height: 1;
  transition: transform 0.15s;
}

.rg.open .rg-arrow {
  transform: rotate(180deg);
}

.rg-pop {
  display: none;
  position: absolute;
  left: 0;
  right: 0;
  top: 100%;
  margin-top: 5px;
  z-index: 60;
  background: #fff;
  border: 1px solid #e1e9f2;
  border-radius: 9px;
  box-shadow: 0 10px 28px rgba(16, 32, 56, 0.14);
  padding: 8px;
}

.rg.open .rg-pop {
  display: block;
}

.rg-q {
  width: 100%;
  box-sizing: border-box;
  height: 29px;
  border: 1px solid #e1e9f2;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12px;
  font-family: inherit;
  margin: 0 0 6px;
}

.rg-q:focus {
  border-color: #1b7fb8;
  outline: none;
}

.rg-nodes {
  max-height: 230px;
  overflow: auto;
}

.rg-node {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 5px 6px;
  border-radius: 6px;
  font-size: 12.5px;
  color: #374151;
  cursor: pointer;
  white-space: nowrap;
}

.rg-node:hover {
  background: #eef5fc;
}

.rg-node.on {
  background: #e3f0fb;
  color: #155f8c;
  font-weight: 600;
}

.rg-node .cw {
  width: 12px;
  flex: none;
  text-align: center;
  color: #9ca3af;
  font-size: 9px;
  line-height: 1;
}

.rg-node .nm {
  overflow: hidden;
  text-overflow: ellipsis;
}

.rg-lv {
  font-size: 9.5px;
  color: #8a94a6;
  background: #f1f4f8;
  border-radius: 4px;
  padding: 0 4px;
  line-height: 1.6;
  font-weight: 400;
  flex: none;
}

.rg-node .cd {
  margin-left: auto;
  font-size: 10.5px;
  color: #a9b3c2;
  font-variant-numeric: tabular-nums;
  flex: none;
}

.rg-none {
  padding: 16px 6px;
  text-align: center;
  font-size: 12px;
  color: #9ca3af;
}

.rg-ft {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  padding: 6px 6px 1px;
  border-top: 1px solid #edf1f6;
  margin-top: 5px;
  font-size: 11px;
}

.rg-ft a {
  cursor: pointer;
  color: #6b7280;
}

.rg-ft a:hover {
  color: #a32d2d;
}
</style>
