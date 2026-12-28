<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal yh">
      <div class="modal-head">
        项目一户式 — {{ archive?.projectName || '' }}
        <span class="x" @click="$emit('close')">✕</span>
      </div>
      <div class="modal-body">
        <div v-if="loading" class="rp-empty">加载中…</div>
        <div v-else-if="!archive" class="rp-empty">项目档案不存在或已删除</div>
        <template v-else>
          <div class="tabs">
            <div
              v-for="tab in tabs"
              :key="tab.key"
              class="tab"
              :class="{ active: active === tab.key }"
              @click="active = tab.key"
            >
              {{ tab.name }}
            </div>
          </div>

          <div v-if="active === 'basic'" class="yh-pane active">
            <table class="yh-tb">
              <tbody>
                <tr>
                  <td style="width: 130px; color: #6b7280">项目名称</td>
                  <td><b style="font-weight: 500">{{ archive.projectName }}</b></td>
                </tr>
                <tr><td style="color: #6b7280">项目编码</td><td>{{ archive.projectCode }}</td></tr>
                <tr><td style="color: #6b7280">所在区划</td><td>{{ archive.region || '—' }}</td></tr>
                <tr><td style="color: #6b7280">申报单位</td><td>{{ archive.unit || '—' }}</td></tr>
                <tr><td style="color: #6b7280">主管部门</td><td>{{ archive.dept || '—' }}</td></tr>
                <tr><td style="color: #6b7280">项目类型</td><td>{{ archive.projectType || '—' }}</td></tr>
                <tr><td style="color: #6b7280">资金投向领域</td><td>{{ archive.fundField || '—' }}</td></tr>
                <tr>
                  <td style="color: #6b7280">项目总投资</td>
                  <td>{{ amountText(archive.investAmount) }}</td>
                </tr>
                <tr>
                  <td style="color: #6b7280">申请金额</td>
                  <td>{{ amountText(archive.applyAmount) }}</td>
                </tr>
                <tr><td style="color: #6b7280">债券期限</td><td>{{ archive.bondTerm || '—' }}</td></tr>
                <tr>
                  <td style="color: #6b7280">建设状态</td>
                  <td>
                    {{ archive.buildStatus || '—' }}
                    <span v-if="archive.startDate">（开工日期 {{ archive.startDate }}）</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div v-if="active === 'approval'" class="yh-pane active">
            <table class="yh-tb">
              <thead>
                <tr>
                  <th>手续名称</th>
                  <th>文号</th>
                  <th>日期 / 有效期</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in archive.approvals || []" :key="item.id">
                  <td>{{ item.itemName }}</td>
                  <td>{{ item.docNo || '—' }}</td>
                  <td>{{ item.itemDate || '—' }}</td>
                  <td>
                    <span class="tag" :class="item.status === '已上传' ? 'green' : 'red'">
                      {{ item.status || '未上传' }}
                    </span>
                  </td>
                </tr>
                <tr v-if="!(archive.approvals || []).length">
                  <td colspan="4" style="text-align: center; color: #9ca3af">暂无前期准备手续</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div v-if="active === 'income'" class="yh-pane active">
            <table class="yh-tb">
              <thead>
                <tr>
                  <th style="width: 100px">年度</th>
                  <th>收入来源</th>
                  <th style="width: 160px">预测金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in archive.incomes || []" :key="item.id">
                  <td>{{ item.year }}</td>
                  <td>{{ item.sourceName }}</td>
                  <td>{{ item.amountText }}</td>
                </tr>
                <tr v-if="!(archive.incomes || []).length">
                  <td colspan="3" style="text-align: center; color: #9ca3af">暂无收入测算数据</td>
                </tr>
              </tbody>
            </table>
            <table class="yh-tb" style="margin-top: 10px">
              <tbody>
                <tr>
                  <td style="width: 130px; color: #6b7280">运营成本</td>
                  <td>{{ archive.annualCost || '—' }}</td>
                </tr>
                <tr>
                  <td style="color: #6b7280">本息覆盖倍数</td>
                  <td>{{ archive.coverage || '—' }}</td>
                </tr>
              </tbody>
            </table>
            <ProjectFinancePanel :project-id="projectId" />
          </div>

          <div v-if="active === 'declare'" class="yh-pane active">
            <table class="yh-tb">
              <tbody>
                <tr v-for="item in archive.declares || []" :key="item.id">
                  <td style="width: 130px; color: #6b7280">{{ item.itemLabel }}</td>
                  <td>{{ item.itemValue }}</td>
                </tr>
                <tr v-if="!(archive.declares || []).length">
                  <td colspan="2" style="text-align: center; color: #9ca3af">暂无申报信息</td>
                </tr>
              </tbody>
            </table>
            <h4 style="font-size: 13.5px; font-weight: 500; margin: 14px 0 8px">申报记录</h4>
            <table class="yh-tb">
              <thead>
                <tr>
                  <th style="width: 140px">时间</th>
                  <th>事项</th>
                  <th style="width: 100px">状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in archive.records || []" :key="item.id">
                  <td>{{ item.occurredAt }}</td>
                  <td>{{ item.content }}</td>
                  <td>
                    <span class="tag" :class="item.tagColor || 'gray'">{{ item.tagText }}</span>
                  </td>
                </tr>
                <tr v-if="!(archive.records || []).length">
                  <td colspan="3" style="text-align: center; color: #9ca3af">暂无申报记录</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div v-if="active === 'file'" class="yh-pane active">
            <div v-for="item in archive.files || []" :key="item.id" class="attach">
              <span>📄</span>
              <b style="font-weight: 500">{{ item.fileName }}</b>
              <span style="color: #6b7280">{{ item.fileSize }}</span>
              <span v-if="item.requiredFlag" class="must">（必传）</span>
              <span class="tag green">已上传</span>
              <a style="margin-left: auto" @click="toast(`附件预览：${item.fileName}`)">预览</a>
              <a @click="toast(`${item.fileName} 已开始下载`)">下载</a>
            </div>
            <div v-if="!(archive.files || []).length" class="rp-empty">暂无附件</div>
          </div>
        </template>
      </div>
      <div class="modal-foot">
        <button class="btn ghost" @click="$emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { fetchProjectArchive } from '@/api/project'
import ProjectFinancePanel from './ProjectFinancePanel.vue'
import { toast } from '@/utils/feedback'

const props = defineProps<{ projectId: number }>()
defineEmits<{ (e: 'close'): void }>()

type TabKey = 'basic' | 'approval' | 'income' | 'declare' | 'file'

const loading = ref(false)
const archive = ref<any>(null)
const active = ref<TabKey>('basic')

const tabs = computed(() => [
  { key: 'basic' as TabKey, name: '基本信息' },
  { key: 'approval' as TabKey, name: '前期准备' },
  { key: 'income' as TabKey, name: '收支预算' },
  { key: 'declare' as TabKey, name: '本次申报' },
  { key: 'file' as TabKey, name: `附件（${(archive.value?.files || []).length}）` }
])

function amountText(value: number | null | undefined) {
  if (value === null || value === undefined) {
    return '—'
  }
  return `${Number(value || 0).toLocaleString('zh-CN')} 万元`
}

async function load() {
  loading.value = true
  try {
    archive.value = await fetchProjectArchive(props.projectId)
  } catch {
    archive.value = null
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => props.projectId, load)
</script>
