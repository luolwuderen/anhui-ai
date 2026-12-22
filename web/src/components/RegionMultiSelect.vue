<template>
  <div ref="rootRef" class="rmg" :class="{ open }">
    <div class="rmg-box" @click="toggleOpen">
      <span v-if="selected.length" class="rmg-tags">
        <span v-for="item in selected.slice(0, 3)" :key="item.reviewerTier + item.regionCode" class="rmg-tag">
          {{ regionName(item.regionCode) || item.regionCode }}
          <em>{{ tierShort(item.reviewerTier) }}</em>
        </span>
        <span v-if="selected.length > 3" class="rmg-more">+{{ selected.length - 3 }}</span>
      </span>
      <span v-else class="ph">选择审核区划（可多选）</span>
      <span class="rmg-arrow">▾</span>
    </div>

    <div class="rmg-pop" @click.stop>
      <div class="rmg-tabs">
        <button
          v-for="tier in tiers"
          :key="tier.code"
          type="button"
          :class="{ on: activeTier === tier.code }"
          @click="activeTier = tier.code"
        >
          {{ tier.name }}
        </button>
      </div>
      <input v-model="keyword" class="rmg-q" placeholder="搜索区划名称 / 编码" />
      <div class="rmg-nodes">
        <template v-for="row in visibleRows" :key="row.node.code">
          <label
            class="rmg-node"
            :style="{ paddingLeft: `${8 + row.level * 15}px` }"
            :title="regionPath(row.node.code)"
          >
            <input
              type="checkbox"
              :checked="isChecked(row.node.code)"
              @change="toggle(row.node.code)"
            />
            <span class="nm">{{ row.node.name }}</span>
            <span v-if="row.node.children?.length" class="lv">含下级</span>
            <span class="cd">{{ row.node.code }}</span>
          </label>
        </template>
        <div v-if="!visibleRows.length" class="none">没有匹配的区划</div>
      </div>
      <div class="rmg-ft">
        <a @click="clearTier">清空当前层级</a>
        <a @click="clearAll">全部清空</a>
        <button type="button" class="btn primary small" @click="open = false">完成</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { fetchRegionTree, type RegionNode } from '@/api/region'
import type { ReviewerRegion } from '@/api/alloc'

const props = defineProps<{ modelValue?: ReviewerRegion[] }>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: ReviewerRegion[]): void
}>()

const tiers = [
  { code: 'CITY', name: '地市审核范围' },
  { code: 'PROVINCE', name: '省厅审核范围' }
]

const rootRef = ref<HTMLElement | null>(null)
const open = ref(false)
const keyword = ref('')
const activeTier = ref('CITY')
const tree = ref<RegionNode[]>([])
const expanded = ref<Set<string>>(new Set(['340000']))

const selected = computed(() => props.modelValue || [])
const nodeMap = computed(() => {
  const map = new Map<string, RegionNode>()
  const walk = (nodes: RegionNode[]) => {
    nodes.forEach((node) => {
      map.set(node.code, node)
      if (node.children?.length) walk(node.children)
    })
  }
  walk(tree.value)
  return map
})

const visibleRows = computed(() => {
  const text = keyword.value.trim()
  if (text) {
    const rows: Array<{ node: RegionNode; level: number }> = []
    nodeMap.value.forEach((node) => {
      if (node.name.includes(text) || node.code.includes(text)) {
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

function regionName(code: string) {
  return nodeMap.value.get(code)?.name || code
}

function tierShort(tier: string) {
  return tier === 'PROVINCE' ? '省' : '市'
}

function keyOf(code: string, tier = activeTier.value) {
  return `${tier}:${code}`
}

function isChecked(code: string) {
  return selected.value.some((item) => keyOf(item.regionCode, item.reviewerTier) === keyOf(code))
}

function toggle(code: string) {
  const current = [...selected.value]
  const index = current.findIndex(
    (item) => item.reviewerTier === activeTier.value && item.regionCode === code
  )
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push({ regionCode: code, reviewerTier: activeTier.value })
  }
  emit('update:modelValue', current)
}

function clearTier() {
  emit(
    'update:modelValue',
    selected.value.filter((item) => item.reviewerTier !== activeTier.value)
  )
}

function clearAll() {
  emit('update:modelValue', [])
}

function regionPath(code: string) {
  const names: string[] = []
  let node = nodeMap.value.get(code)
  while (node) {
    names.unshift(node.name)
    node = node.parentCode ? nodeMap.value.get(node.parentCode) : undefined
  }
  return names.join(' / ')
}

function toggleOpen() {
  open.value = !open.value
  if (open.value) keyword.value = ''
}

function handleDocumentClick(event: MouseEvent) {
  if (rootRef.value && !rootRef.value.contains(event.target as Node)) {
    open.value = false
  }
}

onMounted(async () => {
  document.addEventListener('click', handleDocumentClick)
  try {
    tree.value = (await fetchRegionTree()) || []
  } catch {
    tree.value = []
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocumentClick)
})
</script>

<style scoped>
.rmg {
  position: relative;
  width: 100%;
}

.rmg-box {
  min-height: 34px;
  display: flex;
  align-items: center;
  gap: 6px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #fff;
  padding: 4px 10px;
  cursor: pointer;
  box-sizing: border-box;
}

.rmg-box:hover {
  border-color: #c6d3e0;
}

.rmg.open .rmg-box {
  border-color: #1b7fb8;
  box-shadow: 0 0 0 3px rgba(27, 127, 184, 0.08);
}

.rmg-tags {
  flex: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.rmg-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 150px;
  background: #eef5fb;
  color: #155f8c;
  border-radius: 4px;
  padding: 1px 6px;
  font-size: 11px;
  white-space: nowrap;
}

.rmg-tag em {
  font-style: normal;
  color: #6b8aa3;
  font-size: 10px;
}

.rmg-more {
  font-size: 11px;
  color: #6b7280;
}

.ph {
  flex: 1;
  color: #9ca3af;
  font-size: 12.5px;
}

.rmg-arrow {
  margin-left: auto;
  color: #8a94a6;
  font-size: 11px;
}

.rmg-pop {
  display: none;
  position: absolute;
  z-index: 80;
  left: 0;
  right: 0;
  top: calc(100% + 5px);
  background: #fff;
  border: 1px solid #e1e9f2;
  border-radius: 9px;
  box-shadow: 0 10px 28px rgba(16, 32, 56, 0.14);
  padding: 8px;
}

.rmg.open .rmg-pop {
  display: block;
}

.rmg-tabs {
  display: flex;
  gap: 6px;
  margin-bottom: 6px;
}

.rmg-tabs button {
  border: 1px solid #e1e9f2;
  background: #f8fafc;
  border-radius: 6px;
  padding: 4px 10px;
  font-size: 12px;
  cursor: pointer;
  color: #6b7280;
}

.rmg-tabs button.on {
  background: #e8f3fb;
  border-color: #b9d9ee;
  color: #155f8c;
  font-weight: 600;
}

.rmg-q {
  width: 100%;
  box-sizing: border-box;
  height: 29px;
  border: 1px solid #e1e9f2;
  border-radius: 6px;
  padding: 0 8px;
  font-size: 12px;
  margin-bottom: 6px;
}

.rmg-nodes {
  max-height: 230px;
  overflow: auto;
}

.rmg-node {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 6px;
  border-radius: 6px;
  font-size: 12.5px;
  color: #374151;
  cursor: pointer;
}

.rmg-node:hover {
  background: #eef5fc;
}

.rmg-node input {
  width: 14px;
  height: 14px;
  flex: none;
}

.rmg-node .nm {
  white-space: nowrap;
}

.lv {
  font-size: 9.5px;
  color: #8a94a6;
  background: #f1f4f8;
  border-radius: 4px;
  padding: 0 4px;
  line-height: 1.6;
}

.cd {
  margin-left: auto;
  font-size: 10.5px;
  color: #a9b3c2;
  font-variant-numeric: tabular-nums;
}

.none {
  padding: 16px 6px;
  text-align: center;
  color: #9ca3af;
  font-size: 12px;
}

.rmg-ft {
  display: flex;
  align-items: center;
  gap: 12px;
  justify-content: flex-end;
  border-top: 1px solid #edf1f6;
  margin-top: 5px;
  padding-top: 7px;
  font-size: 11px;
}

.rmg-ft a {
  cursor: pointer;
  color: #6b7280;
}

.rmg-ft a:hover {
  color: #a32d2d;
}
</style>
