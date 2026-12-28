<template>
  <div class="card">
    <div class="rv-tb-hd">
      <div class="rv-tb-hl">
        <span class="rv-tb-t">项目清单</span>
        <span class="rv-tb-c">{{ listCountText }}</span>
      </div>
    </div>

    <div class="rv-qbar">
      <select v-model.number="query.runId" class="rv-task-sel" title="按 AI 辅审任务过滤项目" @change="taskChange">
        <option v-for="task in tasks" :key="task.runId" :value="task.runId">{{ task.taskName }}</option>
      </select>
      <select v-model="query.result" class="rv-res-sel" title="按 AI 审核结果过滤" @change="search">
        <option value="">审核结果：全部</option>
        <option v-for="item in resultOptions" :key="item.code" :value="item.code">
          审核结果：{{ item.name }}
        </option>
      </select>
      <input
        v-model="query.keyword"
        class="rv-q"
        placeholder="搜索项目名称 / 编码 / 任务名称"
        @keyup.enter="search"
      />
      <button class="btn primary small" @click="search">查询</button>
      <button class="btn ghost small" @click="reset">重置</button>
    </div>

    <div class="tabs" style="margin-bottom: 12px">
      <div
        v-for="tab in tabDefs"
        :key="tab.code"
        class="tab"
        :class="{ active: query.stage === tab.code }"
        @click="switchTab(tab.code)"
      >
        {{ tab.name }}（{{ tab.count }}）
      </div>
    </div>

    <template v-if="query.stage !== 'DONE'">
      <div class="rv-tools">
        <span class="rv-sum">
          <span class="dot-item" style="color: #16a34a"><i></i>{{ resultName('PASS') }} <b>{{ summaryCount('PASS') }}</b></span>
          <span class="dot-item" style="color: #dc2626"><i></i>{{ resultName('FAIL') }} <b>{{ summaryCount('FAIL') }}</b></span>
          <span class="dot-item" style="color: #d97706"><i></i>{{ resultName('INSUFFICIENT') }} <b>{{ summaryCount('INSUFFICIENT') }}</b></span>
        </span>
        <div class="rv-bulk" :class="{ on: selected.length > 0 }">
          <span>已选 <b>{{ selected.length }}</b> 项</span>
          <a v-if="selected.length" @click="clearSelection">取消选择</a>
          <button
            v-perm="'review:batch'"
            class="btn primary small"
            style="flex: none"
            :disabled="!selected.length"
            @click="openBatch"
          >
            一键复核
          </button>
        </div>
      </div>

      <table class="rv-tb">
        <thead>
          <tr>
            <th class="ck">
              <input type="checkbox" title="全选本页项目" :checked="allChecked" @change="toggleAll" />
            </th>
            <th>项目名称</th>
            <th style="width: 182px">任务名称</th>
            <th style="width: 132px">项目单位</th>
            <th style="width: 112px" class="num">申请金额（万元）</th>
            <th style="width: 112px">AI 建议结论</th>
            <th style="width: 92px">风险等级</th>
            <th style="width: 82px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in rows"
            :key="row.runProjectId"
            class="rv-row"
            :class="{ selected: detail && detail.project.runProjectId === row.runProjectId }"
            @click="openDetail(row)"
          >
            <td class="ck">
              <input
                type="checkbox"
                :checked="selected.includes(row.runProjectId)"
                title="勾选后可批量一键复核"
                @click.stop="pick(row.runProjectId)"
              />
            </td>
            <td>
              <div class="rv-nm" :title="row.projectName">{{ row.projectName }}</div>
              <div class="rv-cd">{{ row.projectCode }}</div>
            </td>
            <td class="rv-tk" :title="row.taskName">{{ row.taskName }}</td>
            <td class="rv-unit" :title="row.unit">{{ row.unit || '—' }}</td>
            <td class="rv-num">{{ amountText(row.applyAmount) }}</td>
            <td><span class="tag" :class="resultTag(row.status)">{{ resultName(row.status) }}</span></td>
            <td><span class="tag" :class="riskTag(row.riskLevel)">{{ riskName(row.riskLevel) }}</span></td>
            <td class="op">
              <a @click.stop="openDetail(row)">复核</a>
            </td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="8" class="rv-empty">{{ emptyText }}</td>
          </tr>
        </tbody>
      </table>
    </template>

    <template v-else>
      <div class="rv-tools">
        <span class="rv-sum">
          <span class="dot-item" style="color: #16a34a"><i></i>通过 <b>{{ summaryCount('DONE_PASS') }}</b></span>
          <span class="dot-item" style="color: #dc2626"><i></i>不通过 <b>{{ summaryCount('DONE_FAIL') }}</b></span>
        </span>
      </div>

      <table class="rv-tb">
        <thead>
          <tr>
            <th>项目名称</th>
            <th style="width: 132px">项目单位</th>
            <th style="width: 104px">AI 建议结论</th>
            <th style="width: 92px">人工终审</th>
            <th style="width: 170px">复核人 / 时间</th>
            <th style="width: 88px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.runProjectId" class="rv-row" @click="openDetail(row)">
            <td>
              <div class="rv-nm" :title="row.projectName">{{ row.projectName }}</div>
              <div class="rv-cd">{{ row.projectCode }}</div>
            </td>
            <td class="rv-unit" :title="row.unit">{{ row.unit || '—' }}</td>
            <td><span class="tag" :class="resultTag(row.status)">{{ resultName(row.status) }}</span></td>
            <td><span class="tag" :class="row.reviewResult === 'PASS' ? 'green' : 'red'">{{ reviewResultName(row.reviewResult) }}</span></td>
            <td class="rv-unit">
              {{ row.reviewerName || '—' }}
              <div class="rv-cd">{{ timeText(row.reviewTime) }}</div>
            </td>
            <td class="op"><a @click.stop="openDetail(row)">查看留痕</a></td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="6" class="rv-empty">{{ emptyText }}</td>
          </tr>
        </tbody>
      </table>
    </template>

    <div v-if="total" class="pager rv-pager">
      <span class="pg-t">共 {{ total }} 条</span>
      <span class="pg-s">
        每页
        <select v-model.number="query.pageSize" @change="search">
          <option :value="10">10</option>
          <option :value="20">20</option>
          <option :value="50">50</option>
        </select>
        条
      </span>
      <span class="pg-btns">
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
        <button class="pg-b" :disabled="query.pageNum >= totalPages" @click="onPage(query.pageNum + 1)">›</button>
      </span>
      <span class="pg-s" style="margin-left: 6px">第 {{ query.pageNum }}/{{ totalPages }} 页</span>
    </div>

    <!-- 复核弹框 -->
    <template v-if="detail">
      <div class="rvd-mask" @click="closeDetail"></div>
      <div class="rvd">
        <div class="rvd-hd">
          <span class="t">人工复核确认</span>
          <span class="c">{{ detail.project.projectCode }} · {{ detail.project.taskName }}</span>
          <div class="rvd-x" title="关闭" @click="closeDetail">✕</div>
        </div>
        <div class="rvd-bd">
          <div class="rvd-main">
            <div style="display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; flex-wrap: wrap">
              <div style="min-width: 0; flex: 1 1 240px">
                <div class="rv-h1">
                  <b>{{ detail.project.projectName }}</b>
                  <span class="tag" :class="headTagClass">{{ headTagText }}</span>
                </div>
                <div style="margin: 5px 0 7px">
                  <span class="rv-risk" :class="riskClass">
                    <b>{{ riskName(detail.project.riskLevel) }}</b>· 关键规则不通过 {{ keyFailCount }} 项
                  </span>
                </div>
              </div>
              <div style="display: flex; gap: 6px; flex: none; margin-left: auto">
                <button class="btn ghost small" @click="archiveId = detail.project.projectId">项目一户式</button>
                <button class="btn ghost small rv-report-preview-btn" @click="openReportPreview">预览审核报告</button>
              </div>
            </div>

            <div class="rv-prog">
              <span style="white-space: nowrap">确认进度</span>
              <div class="rv-bar">
                <i :style="{ width: `${progressPct}%` }"></i>
                <span class="rv-frac">{{ confirmedCount }}/{{ detail.items.length }}</span>
              </div>
              <span style="font-size: 11.5px; color: #6b7280; white-space: nowrap">{{ progressPct }}%</span>
              <template v-if="!isReadonly">
                <button
                  v-perm="'review:handle'"
                  class="btn primary small"
                  style="margin-left: 8px; flex: none"
                  @click="oneKeyReview"
                >
                  {{ allConfirmed ? '提交整体结论' : '⚡ 一键复核' }}
                </button>
                <button class="btn ghost small" style="flex: none" @click="toast('已暂存当前确认意见，可稍后继续复核')">暂存</button>
              </template>
            </div>

            <div class="pane active">
              <div style="margin: 0 0 12px">
                <span
                  v-for="chip in itemChips"
                  :key="chip.key"
                  class="rv-chip"
                  :class="{ on: itemFilter === chip.key }"
                  @click="toggleItemFilter(chip.key)"
                >
                  <span>{{ chip.name }}</span>
                  <b :class="chip.color">{{ chip.count }}</b>
                </span>
              </div>

              <div class="rv-items">
                <div v-for="item in filteredItems" :key="item.id" class="review-item">
                  <div class="rv-rule">
                    <div class="rv-rule-h">
                      <span class="rv-rule-lb">⚖ 评审规则：</span>
                      <b>{{ item.ruleCode }}</b>
                      <span class="tag rv-rule-res" :class="resultTag(item.conclusion)">
                        {{ resultName(item.conclusion) }}
                      </span>
                      <span
                        v-if="item.confirmed && item.confirmResult && item.confirmResult !== item.conclusion"
                        class="tag"
                        :class="item.confirmResult === 'PASS' ? 'green' : 'red'"
                      >
                        人工调整留痕
                      </span>
                      <div v-if="!isReadonly && !item.confirmed" class="rv-rule-ops">
                        <button class="btn ghost small" @click="startEdit(item)">填写确认意见</button>
                      </div>
                    </div>
                    <div class="rv-rule-desc">{{ item.ruleDesc }}</div>
                  </div>

                  <div class="ce-grid">
                    <div class="ce-row">
                      <span class="ce-lb">评审结论</span>
                      <span class="ce-vl">
                        <span class="tag" :class="resultTag(item.conclusion)" style="font-size: 11.5px">
                          {{ resultName(item.conclusion) }}
                        </span>
                      </span>
                    </div>
                    <div class="ce-row">
                      <span class="ce-lb">风险等级</span>
                      <span class="ce-vl">
                        <span class="tag" :class="riskTag(item.riskLevel)" style="font-size: 11.5px">
                          {{ riskName(item.riskLevel) }}
                        </span>
                      </span>
                    </div>
                    <div v-if="elemVisible('BASIS')" class="ce-row">
                      <span class="ce-lb">{{ elemLabel('BASIS') }}</span>
                      <span class="ce-vl">{{ item.basis || '—' }}</span>
                    </div>
                    <div v-if="elemVisible('LOC')" class="ce-row ce-row-loc">
                      <span class="ce-lb">{{ elemLabel('LOC') }}</span>
                      <span class="ce-vl">
                        {{ item.locationFile || '—' }}
                        <span class="ce-loc-f">{{ item.locationField }}</span>
                        <span class="ce-loc-go" @click="toast(`已定位：${item.locationFile} ${item.locationField}`)">追溯 →</span>
                      </span>
                    </div>
                    <div v-if="elemVisible('HINT')" class="ce-row">
                      <span class="ce-lb">{{ elemLabel('HINT') }}</span>
                      <span class="ce-vl">{{ item.hint || '—' }}</span>
                    </div>
                    <div v-if="elemVisible('SUMMARY')" class="ce-row">
                      <span class="ce-lb">{{ elemLabel('SUMMARY') }}</span>
                      <span class="ce-vl">{{ item.summary || '—' }}</span>
                    </div>
                  </div>

                  <template v-if="isReadonly">
                    <div class="op-done ro">✔ {{ item.confirmOpinion || '与 AI 结论一致' }}</div>
                  </template>
                  <template v-else>
                    <div class="op-chips-row">
                      <span
                        v-for="option in itemResultOptions"
                        :key="option.code"
                        class="op-chip"
                        :class="{
                          active: draftOf(item).result === option.code,
                          'c-g': option.code === 'PASS',
                          'c-r': option.code === 'FAIL',
                          'c-a': option.code === 'INSUFFICIENT'
                        }"
                        @click="setDraftResult(item, option.code)"
                      >
                        {{ option.name }}
                      </span>
                    </div>
                    <div
                      v-if="item.confirmed && !draftOf(item).editing"
                      class="op-done"
                      title="点击修改确认结果与意见"
                      @click="startEdit(item)"
                    >
                      ✔ {{ item.confirmOpinion || '与 AI 结论一致' }}
                      <span class="op-edit-hint">✎ 修改</span>
                    </div>
                    <div v-if="draftOf(item).editing || !item.confirmed" class="opinion-box">
                      <textarea
                        v-model="draftOf(item).opinion"
                        rows="2"
                        placeholder="确认意见（选填）：可说明调整理由与依据"
                      ></textarea>
                      <div style="margin-top: 6px; display: flex; gap: 6px">
                        <button class="btn primary small" @click="saveItem(item)">保存意见</button>
                        <button class="btn ghost small" @click="cancelEdit(item)">取消</button>
                      </div>
                    </div>
                  </template>
                </div>
                <div v-if="!filteredItems.length" style="font-size: 12px; color: #9ca3af; padding: 12px 0">
                  {{ itemFilter === 'all' ? '本项目暂无审核项' : '该结论类型下暂无审核项' }}
                </div>
              </div>
            </div>
          </div>

          <div class="rvd-side">
            <div class="card">
              <div class="tabs" style="margin-bottom: 0; padding: 0 8px">
                <div class="tab" :class="{ active: sideTab === 'docs' }" style="flex: 1; text-align: center; font-size: 12.5px; padding: 9px 10px" @click="sideTab = 'docs'">底稿文件</div>
                <div class="tab" :class="{ active: sideTab === 'ai' }" style="flex: 1; text-align: center; font-size: 12.5px; padding: 9px 10px" @click="sideTab = 'ai'">AI 助手</div>
                <div class="tab" :class="{ active: sideTab === 'trail' }" style="flex: 1; text-align: center; font-size: 12.5px; padding: 9px 10px" @click="sideTab = 'trail'">历史记录</div>
              </div>
              <div class="pane" :class="{ active: sideTab === 'docs' }" style="padding: 12px">
                <div v-for="doc in docs" :key="doc.name" class="frow">
                  <div class="fbadge">{{ doc.type }}</div>
                  <div class="fmeta">
                    <div class="fname">
                      {{ doc.name }}
                      <span class="tag" :class="doc.required ? 'red' : 'gray'" style="font-size: 10px; padding: 1px 7px">
                        {{ doc.required ? '必传' : '选传' }}
                      </span>
                    </div>
                    <div class="fsub">{{ doc.size }} · {{ doc.date }}</div>
                  </div>
                  <div class="fops">
                    <a @click="toast(`附件预览：${doc.name}`)">预览</a>
                    <a @click="toast(`${doc.name} 已开始下载`)">下载</a>
                  </div>
                </div>
                <button class="btn ghost small" style="width: 100%; margin-top: 12px" @click="toast('已打包全部底稿文件，ZIP 开始下载')">
                  下载全部（ZIP）
                </button>
              </div>
              <div class="pane" :class="{ active: sideTab === 'ai' }" style="padding: 12px">
                <div class="rv-chat">
                  <div class="rv-chat-msgs">
                    <div class="msg ai">
                      我是本项目审核助手，已掌握本项目<b>全量申报材料与 AI 评审结论</b>。
                      <span class="src">可询问：总投资是多少 · 为什么覆盖倍数偏低 · 缺少哪些材料 · 盖章是否规范</span>
                    </div>
                    <div v-for="(msg, index) in chatMsgs" :key="index" class="msg" :class="msg.role === 'me' ? 'me' : 'ai'">
                      {{ msg.text }}
                    </div>
                  </div>
                  <div style="margin: 6px 0 8px">
                    <span v-for="q in quickQuestions" :key="q" class="chip" @click="chatInput = q">{{ q }}</span>
                  </div>
                  <div style="display: flex; gap: 6px">
                    <input v-model="chatInput" class="search" style="flex: 1" placeholder="输入问题…" @keyup.enter="sendChat" />
                    <button class="btn primary small" @click="sendChat">发送</button>
                  </div>
                </div>
              </div>
              <div class="pane" :class="{ active: sideTab === 'trail' }" style="padding: 12px">
                <div v-for="(item, index) in detail.trail" :key="index" class="rv-trail-item">
                  <span class="t">{{ timeText(item.time) }}</span>
                  <span class="x">{{ item.text }}</span>
                </div>
                <div v-if="!detail.trail.length" style="font-size: 12px; color: #9ca3af">暂无操作记录</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </template>

    <!-- 一键复核：确认全部审核项 -->
    <div v-if="confirmAll.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">一键复核</div>
        <div class="modal-body">
          <div style="font-size: 12.5px; color: #374151; line-height: 1.8">
            本项目共 <b style="color: #185fa5">{{ detail?.items.length || 0 }}</b> 个审核项
          </div>
          <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 9px">
            <span class="tag green">{{ resultName('PASS') }} {{ itemChips[0].count }}</span>
            <span class="tag red">{{ resultName('FAIL') }} {{ itemChips[1].count }}</span>
            <span class="tag amber">{{ resultName('INSUFFICIENT') }} {{ itemChips[2].count }}</span>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="confirmAll.show = false">取消</button>
          <button class="btn primary" @click="confirmAllItems">全部确认</button>
        </div>
      </div>
    </div>

    <!-- 录入项目整体结论 -->
    <div v-if="finalEntry.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">录入项目整体结论</div>
        <div class="modal-body">
          <div style="font-size: 12.5px; color: #374151; margin-bottom: 12px">
            项目：<b>{{ detail?.project.projectName }}</b>
            <span style="color: #9ca3af"> {{ detail?.project.projectCode }}</span>
          </div>
          <div style="display: flex; align-items: center; gap: 12px; margin-bottom: 12px">
            <span style="font-size: 12.5px; color: #4b5563">项目整体结论 *</span>
            <button
              v-for="option in reviewResultOptions"
              :key="option.code"
              class="op-chip"
              :class="{
                active: finalEntry.result === option.code,
                'c-g': option.code === 'PASS',
                'c-r': option.code === 'FAIL',
                'c-a': option.code === 'INSUFFICIENT'
              }"
              @click="finalEntry.result = option.code"
            >
              {{ option.name }}
            </button>
          </div>
          <div style="margin: -4px 0 10px; padding: 7px 10px; border-radius: 6px; background: #f5f7fb; color: #4b5563; font-size: 12px; line-height: 1.6">
            {{ flowHint }}
          </div>
          <textarea
            v-model="finalEntry.opinion"
            rows="3"
            style="width: 100%; box-sizing: border-box; border: 1px solid #d1d5db; border-radius: 6px; padding: 6px 8px; font-size: 12px; font-family: inherit"
            :placeholder="isReturnConclusion(finalEntry.result)
              ? '退回补正必须填写原因，将写入流转记录并随结果留痕'
              : '填写整体结论的依据、需申报单位补充整改的事项等（选填，提交后随结果留痕）'"
          ></textarea>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="finalEntry.show = false">稍后确认</button>
          <button class="btn primary" @click="submitFinal">确认提交</button>
        </div>
      </div>
    </div>

    <!-- 批量一键复核 -->
    <div v-if="batch.show" class="modal-mask">
      <div class="modal wide">
        <div class="modal-head">一键复核 · 已选 {{ batch.rows.length }} 个项目</div>
        <div class="modal-body">
          <div style="border: 1px solid #e5e7eb; border-radius: 8px; overflow: hidden; max-height: 352px; overflow-y: auto">
            <table class="rbb-tb" style="width: 100%; border-collapse: collapse">
              <thead>
                <tr>
                  <th>项目名称</th>
                  <th style="width: 70px; text-align: center">审核项</th>
                  <th style="width: 98px">AI 结论</th>
                  <th style="width: 96px">整体结论</th>
                  <th style="width: 220px">确认意见</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in batch.rows" :key="row.runProjectId">
                  <td>
                    {{ row.projectName }}
                    <div class="rbb-cd">{{ row.projectCode }}</div>
                  </td>
                  <td style="text-align: center">{{ row.itemTotal }} 项</td>
                  <td><span class="tag" :class="resultTag(row.status)">{{ resultName(row.status) }}</span></td>
                  <td>
                    <select v-model="row.finalResult" class="rbb-sel">
                      <option v-for="option in reviewResultOptions" :key="option.code" :value="option.code">{{ option.name }}</option>
                    </select>
                  </td>
                  <td>
                    <input
                      v-model="row.opinion"
                      class="rbb-op"
                      :class="{ err: isReturnConclusion(row.finalResult) && !row.opinion.trim() && !batch.opinion.trim() }"
                      maxlength="200"
                      :placeholder="isReturnConclusion(row.finalResult) ? '退回补正必须录入原因' : '录入本项目确认意见（选填）'"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div style="margin-top: 10px">
            <textarea
              v-model="batch.opinion"
              rows="2"
              style="width: 100%; box-sizing: border-box; border: 1px solid #d1d5db; border-radius: 6px; padding: 6px 8px; font-size: 12px; font-family: inherit"
              placeholder="统一填写本次批量复核的确认意见（选填；已逐项目填写的意见优先）"
            ></textarea>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="batch.show = false">取消</button>
          <button class="btn primary" @click="submitBatch">确认一键复核</button>
        </div>
      </div>
    </div>

    <!-- 审核报告预览 -->
    <div v-if="reportViewer.open" class="rpt-mask rv-report-mask" @click.self="closeReportPreview">
      <div class="rpt-drawer rv-report-drawer" role="dialog" aria-modal="true" aria-label="审核报告预览">
        <div class="rpt-drawer-hd">
          <div style="min-width: 0">
            <div class="t">审核报告预览 — {{ detail?.project?.projectName || '' }}</div>
            <div class="s rv-report-sub">{{ reportSubtitle }}</div>
          </div>
          <div class="rpt-x" title="关闭" @click="closeReportPreview">✕</div>
        </div>
        <div class="rpt-drawer-bd">
          <div v-if="reportViewer.loading" class="rv-report-state">报告加载中…</div>
          <div v-else-if="reportViewer.contentHtml" class="rv-report-content" v-html="reportViewer.contentHtml"></div>
          <div v-else class="rv-report-state">暂无可预览的报告内容</div>
        </div>
        <div class="rpt-drawer-ft">
          <span class="hint">{{ reportFooterHint }}</span>
          <button class="dbtn primary" style="margin-left: auto" @click="closeReportPreview">关闭预览</button>
        </div>
      </div>
    </div>

    <ProjectArchiveModal v-if="archiveId" :project-id="archiveId" @close="archiveId = null" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  batchReview,
  confirmReviewItem,
  fetchReviewDetail,
  fetchReviewProjects,
  fetchReviewReport,
  fetchReviewTasks,
  submitReview
} from '@/api/review'
import { fetchDicts } from '@/api/system'
import { dictItems, dictLabel, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'
import ProjectArchiveModal from '@/components/ProjectArchiveModal.vue'

interface Draft {
  result: string
  opinion: string
  editing: boolean
}

const dicts = ref<DictMap>({})
const tasks = ref<any[]>([])
const rows = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const selected = ref<number[]>([])
const detail = ref<any>(null)
const archiveId = ref<number | null>(null)
const reportViewer = reactive<{
  open: boolean
  loading: boolean
  report: any | null
  contentHtml: string
}>({
  open: false,
  loading: false,
  report: null,
  contentHtml: ''
})
const draft = reactive<Record<number, Draft>>({})
const itemFilter = ref('all')
const sideTab = ref('docs')
const chatInput = ref('')
const chatMsgs = ref<{ role: string; text: string }[]>([])

const query = reactive({
  runId: 0,
  stage: 'PENDING',
  result: '',
  keyword: '',
  pageNum: 1,
  pageSize: 10
})

const confirmAll = reactive({ show: false })
const finalEntry = reactive({ show: false, result: 'PASS', opinion: '' })
const batch = reactive({ show: false, rows: [] as any[], opinion: '' })

const docs = [
  { name: '项目实施方案', type: 'PDF', size: '6.8 MB', date: '2026-11-09', required: true },
  { name: '财务评价报告', type: 'PDF', size: '4.2 MB', date: '2026-11-09', required: true },
  { name: '法律意见书', type: 'PDF', size: '1.1 MB', date: '2026-11-09', required: true },
  { name: '项目信息表', type: 'XLSX', size: '86 KB', date: '2026-11-09', required: true },
  { name: '立项批复', type: 'PDF', size: '0.9 MB', date: '2026-11-09', required: false }
]

const quickQuestions = ['总投资是多少', '为什么覆盖倍数偏低', '缺少哪些材料', '盖章是否规范']

const resultOptions = computed(() => dictItems(dicts.value, 'task_audit_result'))
const itemResultOptions = computed(() => dictItems(dicts.value, 'task_audit_result'))
const reviewResultOptions = computed(() => dictItems(dicts.value, 'task_review_result'))

const defaultElemNames: Record<string, string> = {
  BASIS: '判定依据',
  LOC: '问题定位',
  HINT: '规则提示信息',
  SUMMARY: 'AI 分析摘要'
}
const conclusionElemMap = computed(() => {
  const map = new Map<string, any>()
  for (const elem of detail.value?.conclusionElems || []) {
    map.set(elem.code, elem)
  }
  return map
})

function elemVisible(code: string) {
  const elems = detail.value?.conclusionElems
  // 兼容未返回要素配置的旧接口数据；新接口会显式返回当前可见要素集合。
  return !Array.isArray(elems) || elems.some((elem: any) => elem.code === code)
}

function elemLabel(code: string) {
  return conclusionElemMap.value.get(code)?.name || defaultElemNames[code] || code
}

function isReturnConclusion(result?: string) {
  return result === 'FAIL' || result === 'INSUFFICIENT'
}

const flowHint = computed(() => {
  const tier = detail.value?.project?.auditTier === 'PROVINCE' ? 'PROVINCE' : 'CITY'
  if (finalEntry.result === 'PASS') {
    if (tier === 'CITY') {
      return `提交并通过后：${dictLabel(dicts.value, 'alloc_flow_node', 'PROVINCE_REPORTED') || '上报省厅'}（经中间库同步）`
    }
    return `提交并通过后：${dictLabel(dicts.value, 'alloc_flow_node', 'REVIEW_DONE') || '审核完成'}，结果同步中间库`
  }
  const nodeCode = tier === 'PROVINCE' ? 'RETURN_CITY' : 'RETURN_COUNTY'
  return `提交后：${dictLabel(dicts.value, 'alloc_flow_node', nodeCode) || (tier === 'PROVINCE' ? '退回地市' : '退回区县')}`
})

const currentTask = computed(() => tasks.value.find((item) => item.runId === query.runId) || null)

const tabDefs = computed(() => [
  { code: 'PENDING', name: dictLabel(dicts.value, 'task_review_status', 'PENDING'), count: currentTask.value?.pendingCount ?? 0 },
  { code: 'DOING', name: dictLabel(dicts.value, 'task_review_status', 'DOING'), count: currentTask.value?.doingCount ?? 0 },
  { code: 'DONE', name: dictLabel(dicts.value, 'task_review_status', 'DONE'), count: currentTask.value?.doneCount ?? 0 }
])

const listCountText = computed(() => (total.value ? `共 ${total.value} 个项目` : ''))

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.pageSize)))
const pageList = computed(() => {
  const pages: number[] = []
  const start = Math.max(1, Math.min(query.pageNum - 2, totalPages.value - 4))
  for (let page = start; page <= Math.min(totalPages.value, start + 4); page += 1) {
    pages.push(page)
  }
  return pages
})

const allChecked = computed(() => rows.value.length > 0 && rows.value.every((row) => selected.value.includes(row.runProjectId)))

const emptyText = computed(() => {
  if (query.result || query.keyword) {
    return '未找到匹配的项目'
  }
  if (query.stage === 'DOING') {
    return '该任务下暂无复核中的项目（确认部分审核项后自动进入）'
  }
  if (query.stage === 'DONE') {
    return '该任务下暂无已复核项目'
  }
  return '该任务下暂无待复核项目'
})

const isReadonly = computed(() => detail.value?.project.reviewStatus === 'DONE')

const confirmedCount = computed(() =>
  detail.value ? detail.value.items.filter((item: any) => item.confirmed).length : 0
)

const allConfirmed = computed(
  () => !!detail.value && detail.value.items.length > 0 && confirmedCount.value === detail.value.items.length
)

const progressPct = computed(() =>
  detail.value && detail.value.items.length
    ? Math.min(100, Math.round((confirmedCount.value / detail.value.items.length) * 100))
    : 0
)

const itemChips = computed(() => [
  {
    key: 'PASS',
    name: dictLabel(dicts.value, 'task_audit_result', 'PASS'),
    color: 'cv-green',
    count: detail.value ? detail.value.items.filter((item: any) => item.conclusion === 'PASS').length : 0
  },
  {
    key: 'FAIL',
    name: dictLabel(dicts.value, 'task_audit_result', 'FAIL'),
    color: 'cv-red',
    count: detail.value ? detail.value.items.filter((item: any) => item.conclusion === 'FAIL').length : 0
  },
  {
    key: 'INSUFFICIENT',
    name: dictLabel(dicts.value, 'task_audit_result', 'INSUFFICIENT'),
    color: 'cv-amber',
    count: detail.value ? detail.value.items.filter((item: any) => item.conclusion === 'INSUFFICIENT').length : 0
  }
])

const filteredItems = computed(() => {
  if (!detail.value) {
    return []
  }
  if (itemFilter.value === 'all') {
    return detail.value.items
  }
  return detail.value.items.filter((item: any) => item.conclusion === itemFilter.value)
})

const keyFailCount = computed(() =>
  detail.value ? detail.value.items.filter((item: any) => item.conclusion === 'FAIL' && item.riskLevel !== 'LOW').length : 0
)

const headTagText = computed(() => {
  if (!detail.value) {
    return ''
  }
  if (isReadonly.value) {
    return `人工终审：${reviewResultName(detail.value.project.reviewResult)}`
  }
  return resultName(detail.value.project.status)
})

const headTagClass = computed(() => {
  if (!detail.value) {
    return 'gray'
  }
  if (isReadonly.value) {
    return detail.value.project.reviewResult === 'PASS' ? 'green' : 'red'
  }
  return resultTag(detail.value.project.status)
})

const riskClass = computed(() => {
  const level = detail.value?.project.riskLevel
  return level === 'HIGH' ? 'high' : level === 'MID' ? 'mid' : 'low'
})

const resultName = (code?: string) => dictLabel(dicts.value, 'task_audit_result', code)
const reviewResultName = (code?: string) => dictLabel(dicts.value, 'task_review_result', code)
const riskName = (code?: string) => dictLabel(dicts.value, 'review_risk_level', code)
const riskTag = (code?: string) => (code === 'HIGH' ? 'red' : code === 'MID' ? 'amber' : 'green')
const resultTag = (code?: string) => (code === 'PASS' ? 'green' : code === 'FAIL' ? 'red' : 'amber')
const amountText = (value?: number) => (value === null || value === undefined ? '—' : Number(value).toLocaleString('zh-CN'))
const timeText = (value?: string) => (value ? String(value).replace('T', ' ').slice(0, 16) : '—')

const reportStatusName = computed(() => {
  const status = reportViewer.report?.status
  return status ? dictLabel(dicts.value, 'report_status', status) || status : ''
})
const reportSubtitle = computed(() => {
  if (reportViewer.loading && !reportViewer.report) return '正在加载报告正文…'
  const report = reportViewer.report
  if (!report) return '报告生成后可在此预览'
  return [
    report.reportNo ? `报告编号 ${report.reportNo}` : '',
    reportStatusName.value,
    report.generatedTime ? `生成时间 ${timeText(report.generatedTime)}` : ''
  ].filter(Boolean).join(' · ')
})
const reportFooterHint = computed(() => {
  if (reportViewer.report?.status === 'DRAFT') {
    return '初稿按当前审核数据实时生成；提交复核结论后生成终稿。'
  }
  if (reportViewer.report?.status === 'FINAL') {
    return '终稿报告；归档、下载和批注请前往「报告管理」。'
  }
  if (reportViewer.report?.status === 'ARCHIVED') {
    return '报告已归档；下载和批注请前往「报告管理」。'
  }
  return '报告内容由系统按审核数据与模板动态生成。'
})

async function openReportPreview() {
  const runProjectId = detail.value?.project?.runProjectId
  if (!runProjectId) {
    toast('请先打开需要预览的复核项目', 'warn')
    return
  }
  reportViewer.open = true
  reportViewer.loading = true
  reportViewer.report = null
  reportViewer.contentHtml = ''
  try {
    const data = await fetchReviewReport(runProjectId)
    reportViewer.report = {
      ...(data?.report || {}),
      generatedTime: data?.generatedTime || data?.report?.generatedTime
    }
    reportViewer.contentHtml = data?.contentHtml || ''
  } catch {
    reportViewer.open = false
  } finally {
    reportViewer.loading = false
  }
}

function closeReportPreview() {
  reportViewer.open = false
  reportViewer.loading = false
  reportViewer.report = null
  reportViewer.contentHtml = ''
}

function summaryCount(key: string) {
  if (key === 'DONE_PASS') {
    return rows.value.filter((row) => row.reviewResult === 'PASS').length
  }
  if (key === 'DONE_FAIL') {
    return rows.value.filter((row) => row.reviewResult === 'FAIL').length
  }
  return rows.value.filter((row) => row.status === key).length
}

async function loadDicts() {
  try {
    dicts.value = await fetchDicts([
      'task_review_status',
      'task_audit_result',
      'task_review_result',
      'review_risk_level',
      'alloc_flow_status',
      'alloc_flow_node',
      'report_status'
    ])
  } catch {
    dicts.value = {}
  }
}

async function loadTasks() {
  const data = await fetchReviewTasks()
  tasks.value = data || []
  if (!tasks.value.some((task) => task.runId === query.runId)) {
    query.runId = tasks.value.length ? tasks.value[0].runId : 0
  }
}

async function loadRows() {
  if (!query.runId) {
    rows.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const data = await fetchReviewProjects({
      runId: query.runId,
      stage: query.stage,
      result: query.result,
      keyword: query.keyword,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function taskChange() {
  query.pageNum = 1
  selected.value = []
  detail.value = null
  loadRows()
}

function switchTab(code: string) {
  query.stage = code
  query.pageNum = 1
  selected.value = []
  loadRows()
}

function search() {
  query.pageNum = 1
  selected.value = []
  loadRows()
}

function reset() {
  query.result = ''
  query.keyword = ''
  query.pageNum = 1
  selected.value = []
  loadRows()
}

function onPage(page: number) {
  if (page < 1 || page > totalPages.value) {
    return
  }
  query.pageNum = page
  loadRows()
}

function pick(runProjectId: number) {
  const index = selected.value.indexOf(runProjectId)
  if (index >= 0) {
    selected.value.splice(index, 1)
  } else {
    selected.value.push(runProjectId)
  }
}

function toggleAll() {
  selected.value = allChecked.value ? [] : rows.value.map((row) => row.runProjectId)
}

function clearSelection() {
  selected.value = []
}

async function openDetail(row: any) {
  const data = await fetchReviewDetail(row.runProjectId)
  detail.value = data
  itemFilter.value = 'all'
  sideTab.value = 'docs'
  chatMsgs.value = []
  chatInput.value = ''
  initDraft(data.items)
}

function initDraft(items: any[]) {
  Object.keys(draft).forEach((key) => delete draft[Number(key)])
  items.forEach((item) => {
    draft[item.id] = {
      result: item.confirmResult || item.conclusion,
      opinion: item.confirmOpinion || '',
      editing: false
    }
  })
}

function draftOf(item: any): Draft {
  if (!draft[item.id]) {
    draft[item.id] = { result: item.confirmResult || item.conclusion, opinion: item.confirmOpinion || '', editing: false }
  }
  return draft[item.id]
}

function startEdit(item: any) {
  draftOf(item).editing = true
}

function cancelEdit(item: any) {
  const current = draftOf(item)
  current.editing = false
  current.result = item.confirmResult || item.conclusion
  current.opinion = item.confirmOpinion || ''
}

function setDraftResult(item: any, code: string) {
  draftOf(item).result = code
}

function toggleItemFilter(key: string) {
  itemFilter.value = itemFilter.value === key ? 'all' : key
}

async function saveItem(item: any) {
  const current = draftOf(item)
  const data = await confirmReviewItem(detail.value.project.runProjectId, item.id, {
    result: current.result,
    opinion: current.opinion
  })
  detail.value = data
  initDraft(data.items)
  toast('审核项已确认，项目进入「复核中」')
  await refreshTasks()
}

function closeDetail() {
  closeReportPreview()
  detail.value = null
}

function oneKeyReview() {
  if (allConfirmed.value) {
    openFinalEntry()
    return
  }
  confirmAll.show = true
}

async function confirmAllItems() {
  confirmAll.show = false
  const pending = detail.value.items.filter((item: any) => !item.confirmed)
  for (const item of pending) {
    await confirmReviewItem(detail.value.project.runProjectId, item.id, {
      result: item.conclusion,
      opinion: '同意 AI 结论，保留当前结论。'
    })
  }
  const runProjectId = detail.value.project.runProjectId
  const data = await fetchReviewDetail(runProjectId)
  detail.value = data
  initDraft(data.items)
  toast(`一键复核：已按 AI 建议结论确认 ${pending.length} 个审核项`)
  await refreshTasks()
  openFinalEntry()
}

function openFinalEntry() {
  const status = detail.value.project.status
  finalEntry.result = ['PASS', 'FAIL', 'INSUFFICIENT'].includes(status) ? status : 'FAIL'
  finalEntry.opinion = ''
  finalEntry.show = true
}

async function submitFinal() {
  if (isReturnConclusion(finalEntry.result) && !finalEntry.opinion.trim()) {
    toast('退回补正项目必须录入复核意见/退回原因', 'err')
    return
  }
  const flow = await submitReview(detail.value.project.runProjectId, {
    result: finalEntry.result,
    opinion: finalEntry.opinion
  }) as { flowStatus?: string } | undefined
  finalEntry.show = false
  const label = reviewResultName(finalEntry.result)
  const flowLabel = flow?.flowStatus
    ? dictLabel(dicts.value, 'alloc_flow_status', flow.flowStatus)
    : ''
  closeDetail()
  toast(flowLabel
    ? `整体结论「${label}」已提交，流转状态：${flowLabel}`
    : `确认成功：整体结论「${label}」已提交生效，已转入「已复核」归档`)
  await refreshTasks()
  await loadRows()
}

function openBatch() {
  batch.rows = rows.value
    .filter((row) => selected.value.includes(row.runProjectId) && row.reviewStatus !== 'DONE')
    .map((row) => ({ ...row, finalResult: row.status === 'PASS' ? 'PASS' : 'FAIL', opinion: '' }))
  batch.opinion = ''
  if (!batch.rows.length) {
    toast('请先在项目清单中勾选需要复核的项目', 'warn')
    return
  }
  batch.show = true
}

async function submitBatch() {
  const missing = batch.rows.filter(
    (row) => isReturnConclusion(row.finalResult) && !row.opinion.trim() && !batch.opinion.trim()
  )
  if (missing.length) {
    toast(`有 ${missing.length} 个退回补正项目尚未录入原因，请补充后再提交`, 'err')
    return
  }
  const count = batch.rows.length
  await batchReview({
    items: batch.rows.map((row) => ({
      runProjectId: row.runProjectId,
      result: row.finalResult,
      opinion: row.opinion
    })),
    opinion: batch.opinion
  })
  batch.show = false
  selected.value = []
  toast(`一键复核完成：${count} 个项目已提交结论并按审核层级流转`)
  await refreshTasks()
  await loadRows()
}

async function refreshTasks() {
  await loadTasks()
}

function sendChat() {
  const question = chatInput.value.trim()
  if (!question) {
    return
  }
  chatMsgs.value.push({ role: 'me', text: question })
  chatInput.value = ''
  chatMsgs.value.push({
    role: 'ai',
    text: '已结合本项目申报材料与 AI 评审结论定位相关依据，可在左侧审核项的「判定依据 / 原文定位」查看原文片段。'
  })
}

onMounted(async () => {
  await loadDicts()
  await loadTasks()
  await loadRows()
})
</script>
