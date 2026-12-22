<template>
  <div class="card">
    <h3>
      任务列表
      <span class="pml-legend">
        <i class="up">▲</i>较上次执行新增待审核
        <span class="sep"></span>
        <i class="down">▼</i>项目被退回或移出本任务
      </span>
    </h3>

    <div class="toolbar">
      <input
        v-model="query.keyword"
        class="search"
        placeholder="按任务名称搜索"
        @keyup.enter="search"
      />
      <select
        v-model="query.publishStatus"
        class="filter-select"
        style="width: 140px"
        @change="search"
      >
        <option value="">全部发布状态</option>
        <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
      </select>
      <button class="btn ghost small" @click="search">查询</button>
      <button class="btn ghost small" @click="reset">重置</button>
      <button v-perm="'task:create'" class="btn primary small" style="margin-left: auto" @click="openCreate">
        ＋ 新建任务
      </button>
    </div>

    <table>
      <thead>
        <tr>
          <th>任务名称</th>
          <th style="width: 150px">区划</th>
          <th>发布状态</th>
          <th>执行方式</th>
          <th>项目数</th>
          <th>执行轮次</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td><b style="font-weight: 500">{{ row.name }}</b></td>
          <td>{{ row.region || '—' }}</td>
          <td>
            <span class="tag" :class="row.publishStatus === 'PUBLISHED' ? 'green' : 'gray'">
              {{ statusText(row.publishStatus) }}
            </span>
          </td>
          <td>{{ modeText(row.execMode) }}</td>
          <td>
            {{ row.projectCount ?? 0 }}
            <span
              v-if="row.addedCount"
              class="pdelta up"
              title="较上次执行新增待审核项目"
            >▲{{ row.addedCount }}</span>
            <span
              v-if="row.removedCount"
              class="pdelta down"
              title="项目被退回或移出本任务"
            >▼{{ row.removedCount }}</span>
          </td>
          <td class="round-cell">{{ row.execRound || '—' }}</td>
          <td>
            <template v-if="row.publishStatus === 'PUBLISHED'">
              <a v-perm="'task:publish'" @click="disable(row)">停用</a>
            </template>
            <template v-else>
              <a v-perm="'task:update'" @click="openEdit(row)">编辑</a> ·
              <a v-perm="'task:publish'" @click="publish(row)">发布</a> ·
              <a v-perm="'task:delete'" style="color: #dc2626" @click="remove(row)">删除</a>
            </template>
          </td>
        </tr>
        <tr v-if="!loading && !rows.length">
          <td colspan="7" style="text-align: center; color: #9ca3af; padding: 18px">暂无任务</td>
        </tr>
      </tbody>
    </table>

    <div class="pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s"
        >每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条</span
      >
      <button class="pg-b" :disabled="query.pageNum <= 1" @click="onPage(query.pageNum - 1)">‹</button>
      <button
        v-for="page in pageList"
        :key="page"
        class="pg-b"
        :class="{ on: page === query.pageNum }"
        @click="onPage(page)"
      >
        {{ page }}
      </button>
      <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="onPage(query.pageNum + 1)">
        ›
      </button>
    </div>

    <div v-if="confirmState.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">
          {{ confirmState.title }}
          <span class="x" @click="closeConfirm(false)">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic" :class="confirmState.kind">
              {{ confirmState.kind === 'info' ? 'i' : '!' }}
            </div>
            <div class="cf-tx">
              <div class="cf-d" v-html="confirmState.message"></div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="closeConfirm(false)">取消</button>
          <button
            class="btn"
            :class="confirmState.kind === 'danger' ? 'danger' : 'primary'"
            @click="closeConfirm(true)"
          >
            {{ confirmState.okText }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { deleteTask, disableTask, fetchTasks, publishTask } from '@/api/task'
import { fetchDicts } from '@/api/system'
import { dictItems, dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const router = useRouter()
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ keyword: '', publishStatus: '', pageNum: 1, pageSize: 10 })
const dicts = ref<DictMap>({})

const statusOptions = computed(() => dictItems(dicts.value, 'task_publish_status'))

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))

const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})

const statusText = (value: string) => dictLabel(dicts.value, 'task_publish_status', value)

const modeText = (value: string) => dictLabel(dicts.value, 'task_exec_mode', value)

async function load() {
  loading.value = true
  try {
    const data = await fetchTasks({ ...query })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  load()
}

function reset() {
  query.keyword = ''
  query.publishStatus = ''
  query.pageNum = 1
  load()
}

function onPage(page: number) {
  if (page < 1 || page > totalPages.value) {
    return
  }
  query.pageNum = page
  load()
}

function openCreate() {
  router.push('/task/create')
}

function openEdit(row: any) {
  router.push(`/task/edit/${row.id}`)
}

async function publish(row: any) {
  const ok = await confirmBox('<b>发布后任务定义将转为只读。</b>确定发布吗？', {
    title: '确认发布？',
    okText: '确认发布',
    kind: 'info'
  })
  if (!ok) {
    return
  }
  await publishTask(row.id)
  toast(`任务「${row.name}」已发布 · 请到「任务执行监控」发起或查看执行`)
  load()
}

async function disable(row: any) {
  const ok = await confirmBox('停用后任务不再触发新的执行，已有执行记录保留。确定停用吗？', {
    title: '确认停用？',
    okText: '确认停用',
    kind: 'warn'
  })
  if (!ok) {
    return
  }
  await disableTask(row.id)
  toast('任务已停用 · 历史执行记录保留，可再次发布', 'warn')
  load()
}

async function remove(row: any) {
  const ok = await confirmBox(`删除后任务及其编排配置将不可恢复。确定删除任务「${row.name}」吗？`, {
    title: '确认删除？',
    okText: '确认删除',
    kind: 'danger'
  })
  if (!ok) {
    return
  }
  await deleteTask(row.id)
  toast(`任务「${row.name}」已删除`, 'warn')
  load()
}

const confirmState = reactive({
  show: false,
  title: '操作确认',
  message: '',
  okText: '确定',
  kind: 'info' as 'info' | 'warn' | 'danger'
})
let confirmResolve: ((value: boolean) => void) | null = null

function confirmBox(
  message: string,
  options: { title?: string; okText?: string; kind?: 'info' | 'warn' | 'danger' }
) {
  confirmState.message = message
  confirmState.title = options.title || '操作确认'
  confirmState.okText = options.okText || '确定'
  confirmState.kind = options.kind || 'info'
  confirmState.show = true
  return new Promise<boolean>((resolve) => {
    confirmResolve = resolve
  })
}

function closeConfirm(value: boolean) {
  confirmState.show = false
  confirmResolve?.(value)
  confirmResolve = null
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['task_publish_status', 'task_exec_mode'])
  } catch {
    dicts.value = {}
  }
}

onMounted(async () => {
  await loadDicts()
  await load()
})
</script>
