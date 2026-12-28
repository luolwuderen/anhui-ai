<template>
  <div class="page">
    <div
      ref="splitRef"
      class="split indicator-split"
      :class="{ 'is-resizing': treeResizing }"
      :style="{ gridTemplateColumns: `${treeWidth}px minmax(0, 1fr)` }"
    >
      <div class="card indicator-tree-card">
        <div
          class="tree-resizer"
          role="separator"
          aria-orientation="vertical"
          aria-label="拖动调整指标分类树宽度"
          :aria-valuenow="treeWidth"
          :aria-valuemin="TREE_WIDTH_MIN"
          :aria-valuemax="TREE_WIDTH_MAX"
          title="拖动调整分类树宽度"
          tabindex="0"
          @mousedown="startTreeResize"
          @keydown="onTreeResizerKeydown"
        ><span /></div>
        <h3>指标分类树</h3>
        <div class="toolbar" style="margin-bottom: 8px">
          <select
            v-model="categoryFilter"
            class="filter-select"
            style="flex: 1; min-width: 0; width: 100%"
            @change="loadTree"
          >
            <option value="">全部分类</option>
            <option v-for="group in categoryOptions" :key="group.category" :value="group.category">
              {{ group.name }}
            </option>
          </select>
        </div>
        <input
          v-model="keyword"
          class="search"
          style="width: 100%; margin-bottom: 8px"
          placeholder="模糊查询指标名称..."
          @input="loadTree"
        />
        <div class="tree indicator-tree-list" style="max-height: 470px; overflow-y: auto">
          <template v-for="group in groups" :key="group.id">
            <div class="tree-node l1 indicator-cat-node" @click="toggle(group.id)">
              <span>{{ collapsed[group.id] && !keyword && !categoryFilter ? '▶' : '▾' }} {{ group.name }}</span>
              <span class="cat-node-tools">
                <a
                  v-if="!filtering"
                  v-perm="'indicator:delete'"
                  class="cat-del"
                  :class="{ 'is-blocked': group.items.length > 0 }"
                  :aria-label="group.items.length > 0 ? '分类非空，不可删除' : `删除分类 ${group.name}`"
                  :title="group.items.length > 0 ? '分类下仍有指标，清空或移出后可删除' : '删除空分类'"
                  @click.stop="askDeleteCategory(group)"
                >×</a>
                <span class="count">{{ group.items.length }}</span>
              </span>
            </div>
            <template v-if="!collapsed[group.id] || keyword || categoryFilter">
              <div
                v-for="(item, itemIndex) in group.items"
                :key="item.id"
                class="tree-node l2 indicator-leaf-node indicator-tree-child"
                :class="{
                  sel: form.id === item.id,
                  'is-off': item.status === 'DISABLED',
                  'is-last-child': itemIndex === group.items.length - 1
                }"
                @click="selectItem(item)"
              >
                <span class="ind-code">{{ item.code }}</span>
                <span class="ind-nm">{{ item.name }}</span>
                <span
                  v-if="item.status !== 'ENABLED'"
                  class="ind-st"
                  :class="item.status === 'DISABLED' ? 'off' : 'draft'"
                >
                  {{ statusLabel(item.status) }}
                </span>
              </div>
            </template>
          </template>
          <div v-if="!groups.length" style="font-size: 12px; color: #9ca3af; padding: 10px 8px">
            未检索到匹配指标，请调整关键字或分类条件。
          </div>
        </div>
        <div style="border-top: 1px solid #eceade; margin-top: 10px; padding-top: 8px; text-align: right">
          <span id="ind-count" style="font-size: 11.5px; color: #6b7280; white-space: nowrap">
            <template v-if="filtering">
              命中 {{ stats.hit }} 项 · 启用 {{ stats.enabled }} / 停用 {{ stats.disabled }} / 草稿 {{ stats.draft }}
            </template>
            <template v-else>
              共 {{ stats.total }} 个末级指标 ·
              <span style="color: #1a6c5c">启用 {{ stats.enabled }}</span> /
              <span style="color: #6b7280">停用 {{ stats.disabled }}</span> /
              <span style="color: #b97324">草稿 {{ stats.draft }}</span>
            </template>
          </span>
        </div>
        <div style="display: flex; align-items: center; gap: 10px; margin-top: 8px">
          <button v-perm="'indicator:create'" class="btn primary" style="flex: 1.5; justify-content: center; white-space: nowrap" @click="openCreate">
            ＋ 新增指标
          </button>
          <button v-perm="'indicator:import'" class="btn ghost" style="flex: 1; justify-content: center; white-space: nowrap" @click="openImport">
            导入
          </button>
          <a style="font-size: 12.5px; white-space: nowrap; cursor: pointer" @click="openEvaluation">评测报告</a>
          <a style="font-size: 12.5px; white-space: nowrap; cursor: pointer" @click="toggleAll">展开/收起</a>
        </div>
      </div>

      <div class="card">
        <h3 style="margin-bottom: 8px">
          指标配置
          <span style="font-weight: 400; font-size: 13px; color: #4b5563">
            　{{ form.id ? `${form.name}（${currentGroupName}）` : '—' }}
          </span>
          <span v-if="form.id" class="ind-log-inline">
            <span>最近更新 {{ formatTime(form.updateTime) }}　<span class="who">by {{ form.updatedBy || '—' }}</span></span>
          </span>
        </h3>
        <div class="ind-ops">
          <span class="tag" :class="statusTag(form.status)">{{ statusLabel(form.status) }}</span>
          <span style="margin-left: auto" class="row-flex">
            <button v-perm="'indicator:status'" class="btn ghost small" :disabled="!form.id" @click="toggleStatus">
              {{ form.status === 'ENABLED' ? '停用' : '启用' }}
            </button>
            <button v-perm="'indicator:test'" class="btn ghost small" :disabled="!form.id" @click="openTest">试提取</button>
            <button class="btn ghost small" :disabled="!form.id" @click="resetForm">重置</button>
            <button v-perm="'indicator:move'" class="btn ghost small" :disabled="!form.id" @click="openMove">调整归属</button>
            <button v-perm="'indicator:delete'" class="btn danger small" :disabled="!form.id" @click="askDelete">删除</button>
            <button v-perm="'indicator:update'" class="btn primary small" :disabled="!form.id" @click="save">保存配置</button>
          </span>
        </div>
        <div class="form-grid">
          <div class="field">
            <label>指标编码 <em>*</em></label>
            <input
              v-model="form.code"
              disabled
              title="指标编码由系统按分类流水自动生成，不可修改"
              style="background: #f4f6f9; color: #7a8794; cursor: not-allowed"
            />
          </div>
          <div class="field">
            <label>指标名称 <em>*</em></label>
            <input v-model="form.name" />
          </div>
          <div class="field">
            <label>提取方式 <em>*</em></label>
            <select v-model="form.extractMode">
              <option value="">未选择</option>
              <option v-for="item in extractModes" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
          <div class="field">
            <label>指标状态 <em>*</em></label>
            <select v-model="form.status">
              <option v-for="item in statusOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
            </select>
          </div>
        </div>
        <div class="er-sec">
          提取配置
          <span class="tag" :class="form.extractMode === 'SQL' ? 'gray' : form.extractMode === 'LLM' ? 'blue' : 'amber'">
            {{ extractLabel(form.extractMode) }}
          </span>
        </div>
        <div v-if="form.extractMode === 'LLM'">
          <div class="form-grid">
            <div class="field">
              <label>片段提取方式</label>
              <select v-model="form.fragmentMode">
                <option v-for="item in fragmentModes" :key="item.code" :value="item.code">{{ item.name }}</option>
              </select>
            </div>
            <div class="field">
              <label>API-KEY 类型</label>
              <input :value="form.apiKeyType || '按所选模型服务配置（取值见「模型与检索配置」）'" readonly style="background: #f7f9fc; color: #4b5563" />
            </div>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>AI 指标提取提示词</label>
            <textarea v-model="form.promptExtract" rows="3"></textarea>
          </div>
        </div>
        <div v-else-if="form.extractMode === 'SQL'">
          <div class="form-grid" style="margin-bottom: 0">
            <div class="field" style="grid-column: 1 / -1; margin-bottom: 0">
              <label>SQL 取数语句</label>
              <input v-model="form.sqlText" />
            </div>
          </div>
        </div>
        <div v-else class="ind-st-note">请选择提取方式：大模型提取用于非结构化材料抽取，SQL 提取用于项目信息表取数。</div>
      </div>
    </div>

    <div v-if="createState.show" class="modal-mask" @click.self="createState.show = false">
      <div class="modal" style="width: 460px">
        <div class="modal-head">
          新增指标
          <span class="x" @click="createState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>指标级次 <em>*</em></label>
            <select v-model.number="createState.level">
              <option :value="2">二级指标</option>
              <option :value="1">一级指标</option>
            </select>
          </div>
          <div v-if="createState.level === 2" class="field">
            <label>上级指标名称 <em>*</em></label>
            <select v-model.number="createState.parentId">
              <option v-for="group in categoryOptions" :key="group.id" :value="group.id">{{ group.name }}</option>
            </select>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>指标名称 <em>*</em></label>
            <input v-model="createState.name" placeholder="如：绩效目标表规范性" />
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="createState.show = false">取消</button>
          <button class="btn primary" :disabled="creating" @click="confirmCreate">{{ creating ? '新增中…' : '新 增' }}</button>
        </div>
      </div>
    </div>

    <div v-if="moveState.show" class="modal-mask" @click.self="moveState.show = false">
      <div class="modal" style="width: 480px">
        <div class="modal-head">
          调整层级归属 — {{ form.name }}
          <span class="x" @click="moveState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>当前指标</label>
            <div style="font-size: 12.5px; line-height: 1.8; padding: 8px 10px; background: #f7f5ef; border: 1px solid #e5e2d8; border-radius: 6px">
              <b>{{ form.name }}</b>（{{ form.code }}）　当前归属：<b>{{ currentGroupName }}</b>
            </div>
          </div>
          <div class="field">
            <label>调整后归属一级分类</label>
            <select v-model.number="moveState.targetParentId">
              <option v-for="group in moveTargets" :key="group.id" :value="group.id">
                {{ group.name }}（{{ group.items.length }} 项）
              </option>
            </select>
          </div>
          <div class="field" style="margin-bottom: 0">
            <label>编码处理策略</label>
            <select v-model="moveState.keepCode">
              <option :value="false">按目标分类重新编码</option>
              <option :value="true">保留原编码</option>
            </select>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="moveState.show = false">取消</button>
          <button class="btn primary" :disabled="moving" @click="confirmMove">{{ moving ? '调整中…' : '确认调整' }}</button>
        </div>
      </div>
    </div>

    <div v-if="testState.show" class="modal-mask" @click.self="testState.show = false">
      <div class="modal" style="width: 680px">
        <div class="modal-head">
          试提取 — {{ form.name }}（{{ form.code }}）
          <span class="x" @click="testState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="form.extractMode !== 'SQL'" class="field">
            <div v-if="!testState.file" style="display: flex; gap: 8px; align-items: center">
              <select v-model="testState.sample" aria-label="样例材料" style="flex: 1; min-width: 0">
                <option v-for="sample in sampleOptions" :key="sample" :value="sample">{{ sample }}</option>
              </select>
              <button type="button" class="btn ghost small" style="white-space: nowrap" @click="trialFileInput?.click()">
                上传本地材料
              </button>
            </div>
            <div
              v-else
              style="display: flex; align-items: center; gap: 10px; border: 1px solid #d9d4c5; border-radius: 8px; background: #faf8f2; padding: 9px 11px"
            >
              <div style="min-width: 0; flex: 1">
                <div style="font-size: 12.5px; font-weight: 600; color: #1f2937; overflow: hidden; text-overflow: ellipsis; white-space: nowrap">
                  {{ testState.file.name }}
                </div>
                <div style="font-size: 11.5px; color: #8a94a6; margin-top: 2px">{{ formatFileSize(testState.file.size) }}</div>
              </div>
              <div style="display: flex; gap: 8px; flex-shrink: 0">
                <button type="button" class="btn ghost small" @click="trialFileInput?.click()">重新选择</button>
                <button type="button" class="btn ghost small" @click="clearTrialFile">移除</button>
              </div>
            </div>
            <input
              ref="trialFileInput"
              type="file"
              accept=".pdf,.docx,.xlsx,.xls,.txt,.md,.csv,.json,.log,.xml,.html,.htm"
              style="display: none"
              @change="onTrialFileChange"
            />
          </div>
          <div style="display: flex; gap: 8px; margin-bottom: 12px">
            <button class="btn primary small" :disabled="testState.loading" @click="runTest">
              {{ testState.loading ? '提取中…' : '开始试提取' }}
            </button>
          </div>
          <div v-if="testState.result" style="border: 1px solid #e5e7eb; border-radius: 10px; overflow: hidden">
            <div style="display: flex; align-items: stretch">
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">指标值</div>
                <div style="font-size: 15px; font-weight: 700; color: #111827; line-height: 1.5; word-break: break-all">
                  {{ testState.result.value }}{{ testState.result.unit ? ` ${testState.result.unit}` : '' }}
                </div>
              </div>
              <div style="width: 1px; background: #f0f0ec"></div>
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">置信度</div>
                <div style="font-size: 15px; font-weight: 700; color: #16a34a">{{ testState.result.confidence }}</div>
              </div>
              <div style="width: 1px; background: #f0f0ec"></div>
              <div style="flex: 1; min-width: 0; padding: 12px 14px">
                <div style="font-size: 11px; color: #9ca3af; margin-bottom: 4px">定位 / 耗时</div>
                <div style="font-size: 12px; color: #374151; line-height: 1.9">
                  {{ testState.result.sourceDoc }}
                  <template v-if="testState.result.sourcePage"> P{{ testState.result.sourcePage }}</template>
                  <br />耗时 {{ testState.result.elapsedMs }} ms
                </div>
              </div>
            </div>
            <div style="border-top: 1px solid #f0f0ec; background: #fffcf3; padding: 10px 14px; font-size: 12px; line-height: 1.9">
              <b style="color: #92400e">原文片段　</b>
              <span style="background: #fde68a; padding: 1px 4px; border-radius: 3px">{{ testState.result.sourceFragment || '—' }}</span>
            </div>
            <div v-if="testState.result.message" style="border-top: 1px solid #f0f0ec; padding: 9px 14px; font-size: 11.5px; color: #6b7280; line-height: 1.7; background: #fafafa">
              {{ testState.result.message }}
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="testState.show = false">关 闭</button>
        </div>
      </div>
    </div>

    <div v-if="importState.show" class="modal-mask" @click.self="importState.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          导入指标
          <span class="x" @click="importState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="imp-head">
            <span class="imp-label">选择文件</span>
            <button class="btn ghost small" @click="downloadTemplate">
              <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                <polyline points="7 10 12 15 17 10" />
                <line x1="12" y1="15" x2="12" y2="3" />
              </svg>
              下载模板
            </button>
          </div>

          <div
            class="imp-file"
            :class="{ dragover: dragOver, selected: !!importState.file }"
            :role="importState.file ? undefined : 'button'"
            :tabindex="importState.file ? undefined : 0"
            @click="onZoneClick"
            @keydown="onZoneKeydown"
            @dragover.prevent="dragOver = true"
            @dragleave="onDragLeave"
            @drop.prevent="onDrop"
          >
            <input ref="importInput" type="file" accept=".xlsx,.xls" @change="onImportFile" />
            <template v-if="!importState.file">
              <span class="imp-upload-ic">
                <svg width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                  <polyline points="17 8 12 3 7 8" />
                  <line x1="12" y1="3" x2="12" y2="15" />
                </svg>
              </span>
              <span class="imp-upload-text">点击选择文件，或将 Excel 文件拖拽到此处</span>
              <span class="imp-upload-ext">.xlsx / .xls</span>
            </template>
            <template v-else>
              <span class="imp-file-badge">XLS</span>
              <span class="imp-file-meta">
                <b :title="importState.file.name">{{ importState.file.name }}</b>
                <span>{{ fileSizeText }}</span>
              </span>
              <button class="btn ghost small" @click.stop="chooseFile">重新选择</button>
              <button class="btn primary small" :disabled="parsing" @click.stop="parseImport">
                {{ parsing ? '解析中…' : importState.preview ? '重新解析' : '解析预览' }}
              </button>
              <button class="imp-file-remove" title="移除文件" @click.stop="clearFile">✕</button>
            </template>
          </div>

          <div v-if="importState.preview" class="imp-result">
            <div class="imp-stats">
              <div class="imp-stat">
                <span class="n">{{ importState.preview.total }}</span>
                <span class="l">读取行数</span>
              </div>
              <div class="imp-stat ok">
                <span class="n">{{ importState.preview.okCount }}</span>
                <span class="l">可导入</span>
              </div>
              <div class="imp-stat skip" :class="{ active: importState.preview.skipCount > 0 }">
                <span class="n">{{ importState.preview.skipCount }}</span>
                <span class="l">跳过</span>
              </div>
            </div>
            <div class="imp-table-wrap">
              <table class="imp-tb">
                <thead>
                  <tr>
                    <th style="width: 150px">一级分类</th>
                    <th>指标名称</th>
                    <th style="width: 130px">预分配编码</th>
                    <th style="width: 100px">导入后</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in importState.preview.rows" :key="row.rowNo">
                    <td>{{ row.category }}</td>
                    <td>{{ row.name }}</td>
                    <td>
                      <span v-if="row.status === 'OK'"><span class="tag green">{{ row.preCode }}</span></span>
                      <span v-else class="tag red">{{ row.reason }}</span>
                    </td>
                    <td>
                      <span v-if="row.status === 'OK'" class="tag blue">草稿</span>
                      <span v-else class="tag gray">不导入</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="importState.show = false">取消</button>
          <button class="btn primary" :disabled="!canConfirmImport || importing" @click="confirmImport">
            {{ importing ? '导入中…' : confirmText }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="evalState.show" class="modal-mask" @click.self="evalState.show = false">
      <div class="modal" style="width: 760px">
        <div class="modal-head">
          指标评测报告 V1
          <span class="x" @click="evalState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <template v-if="evalState.report && evalState.report.batchNo">
            <div class="imp-sum" style="gap: 22px">
              <span>评测批次 <b>{{ evalState.report.batchNo }}</b></span>
              <span>指标数 <b>{{ evalState.report.indicatorCount }}</b></span>
              <span>平均准确率 <b>{{ percent(evalState.report.accuracy) }}</b></span>
              <span>平均漏取率 <b style="color: #b42318">{{ percent(evalState.report.missRate) }}</b></span>
            </div>
            <div style="max-height: 300px; overflow: auto; border: 1px solid #eef2f7; border-radius: 8px">
              <table class="imp-tb">
                <thead>
                  <tr>
                    <th style="width: 130px">指标编码</th>
                    <th>指标名称</th>
                    <th style="width: 66px">样本数</th>
                    <th style="width: 60px">取到</th>
                    <th style="width: 60px">漏取</th>
                    <th style="width: 88px">准确率</th>
                    <th style="width: 88px">漏取率</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in evalState.report.records" :key="row.id">
                    <td style="white-space: nowrap">{{ row.indicatorCode }}</td>
                    <td>{{ row.indicatorName }}</td>
                    <td style="text-align: center">{{ row.sampleTotal }}</td>
                    <td style="text-align: center">{{ row.hitCount }}</td>
                    <td style="text-align: center; color: #b42318">{{ row.missCount }}</td>
                    <td>{{ percent(row.accuracy) }}</td>
                    <td>{{ percent(row.missRate) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </template>
          <div v-else class="syn-empty">暂无评测数据，点击「重新评测」生成</div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="evalState.show = false">关 闭</button>
          <button class="btn primary" :disabled="evalState.loading" @click="runEval">
            {{ evalState.loading ? '评测中…' : '重新评测' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal" style="width: 440px">
        <div class="modal-head">
          {{ deleteState.mode === 'category' ? '删除指标分类' : '删除指标' }}
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div v-if="deleteState.mode === 'category'" class="cf-d">
                确定删除一级分类「{{ deleteState.category?.name }}」吗？仅支持删除没有指标的空分类。
              </div>
              <div v-else class="cf-d">确定删除指标「{{ form.name }}」（{{ form.code }}）吗？已被流程引用的指标不可删除。</div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="confirmDelete">{{ deleting ? '删除中…' : '删除' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  confirmIndicatorImport,
  createIndicator,
  deleteIndicator,
  downloadIndicatorTemplate,
  fetchEvaluationReport,
  fetchIndicator,
  fetchIndicatorTree,
  moveIndicator,
  previewIndicatorImport,
  runEvaluation,
  testIndicator,
  testIndicatorFile,
  updateIndicator,
  updateIndicatorStatus
} from '@/api/indicator'
import { fetchDicts } from '@/api/system'
import { dictItems, type DictItem, type DictMap } from '@/utils/dict'
import { toast } from '@/utils/feedback'

const TREE_WIDTH_STORAGE_KEY = 'indicator-definition.tree-width'
const TREE_WIDTH_DEFAULT = 312
const TREE_WIDTH_MIN = 260
const TREE_WIDTH_MAX = 560
const CONFIG_PANEL_MIN_WIDTH = 420
const splitRef = ref<HTMLElement | null>(null)

function getMaxTreeWidth() {
  const containerWidth = splitRef.value?.clientWidth || 0
  if (!containerWidth) return TREE_WIDTH_MAX
  return Math.max(
    TREE_WIDTH_MIN,
    Math.min(TREE_WIDTH_MAX, containerWidth - 12 - CONFIG_PANEL_MIN_WIDTH)
  )
}

function clampTreeWidth(width: number) {
  const safeWidth = Number.isFinite(width) ? Math.round(width) : TREE_WIDTH_DEFAULT
  return Math.min(getMaxTreeWidth(), Math.max(TREE_WIDTH_MIN, safeWidth))
}

function readStoredTreeWidth() {
  try {
    const raw = window.localStorage.getItem(TREE_WIDTH_STORAGE_KEY)
    if (raw !== null) {
      const stored = Number(raw)
      if (Number.isFinite(stored)) return clampTreeWidth(stored)
    }
  } catch {
    // 本地存储不可用时使用默认宽度
  }
  return TREE_WIDTH_DEFAULT
}

const treeWidth = ref(readStoredTreeWidth())
const treeResizing = ref(false)
let treeDragState: { startX: number; startWidth: number } | null = null

function persistTreeWidth() {
  try {
    window.localStorage.setItem(TREE_WIDTH_STORAGE_KEY, String(treeWidth.value))
  } catch {
    // 宽度偏好仅在当前会话生效
  }
}

function onTreeResizeMove(event: MouseEvent) {
  if (!treeDragState) return
  treeWidth.value = clampTreeWidth(treeDragState.startWidth + event.clientX - treeDragState.startX)
}

function stopTreeResize() {
  if (!treeResizing.value) return
  treeResizing.value = false
  treeDragState = null
  window.document.body.classList.remove('indicator-tree-resizing')
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  persistTreeWidth()
}

function startTreeResize(event: MouseEvent) {
  event.preventDefault()
  treeDragState = { startX: event.clientX, startWidth: treeWidth.value }
  treeResizing.value = true
  window.document.body.classList.add('indicator-tree-resizing')
  window.addEventListener('mousemove', onTreeResizeMove)
  window.addEventListener('mouseup', stopTreeResize)
}

function onTreeResizerKeydown(event: KeyboardEvent) {
  let nextWidth: number | null = null
  if (event.key === 'ArrowLeft') nextWidth = treeWidth.value - 16
  if (event.key === 'ArrowRight') nextWidth = treeWidth.value + 16
  if (event.key === 'Home') nextWidth = TREE_WIDTH_MIN
  if (event.key === 'End') nextWidth = getMaxTreeWidth()
  if (nextWidth === null) return
  event.preventDefault()
  treeWidth.value = clampTreeWidth(nextWidth)
  persistTreeWidth()
}

const groups = ref<any[]>([])
const categoryOptions = ref<any[]>([])
const categoryFilter = ref('')
const keyword = ref('')
const collapsed = reactive<Record<number, boolean>>({})
const stats = reactive({ total: 0, hit: 0, enabled: 0, disabled: 0, draft: 0 })
const dicts = ref<DictMap>({})

const form = reactive<any>({
  id: null,
  code: '',
  name: '',
  category: '',
  extractMode: '',
  status: 'ENABLED',
  fragmentMode: 'KB',
  apiKeyType: '',
  promptExtract: '',
  fieldName: '',
  sqlText: '',
  docName: '',
  updateTime: '',
  updatedBy: ''
})
let snapshot = ''

const creating = ref(false)
const moving = ref(false)
const deleting = ref(false)
const parsing = ref(false)
const importing = ref(false)
const importInput = ref<HTMLInputElement | null>(null)

const createState = reactive({ show: false, level: 2, parentId: undefined as number | undefined, name: '' })
const moveState = reactive({ show: false, targetParentId: undefined as number | undefined, keepCode: false })
const trialFileInput = ref<HTMLInputElement | null>(null)
const testState = reactive({
  show: false,
  sample: '',
  file: null as File | null,
  loading: false,
  result: null as any
})
const TRIAL_FILE_MAX_SIZE = 10 * 1024 * 1024
const importState = reactive({ show: false, file: null as File | null, preview: null as any })
const dragOver = ref(false)
const fileSizeText = computed(() => (importState.file ? formatFileSize(importState.file.size) : ''))
const canConfirmImport = computed(() => Number(importState.preview?.okCount || 0) > 0)
const confirmText = computed(() => {
  const count = Number(importState.preview?.okCount || 0)
  return count > 0 ? `确认导入（${count}）` : '确认导入'
})
const evalState = reactive({ show: false, loading: false, report: null as any })
const deleteState = reactive<{ show: boolean; mode: 'indicator' | 'category'; category: any | null }>({
  show: false,
  mode: 'indicator',
  category: null
})

const sampleOptions = [
  'CZB-2026-0305《XX水库工程项目》实施方案.docx（任务材料库）',
  'CZB-2026-0306《XX道路改造项目》实施方案.docx（任务材料库）'
]

const extractModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_extract_mode'))
const statusOptions = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_status'))
const fragmentModes = computed<DictItem[]>(() => dictItems(dicts.value, 'indicator_fragment_mode'))
const filtering = computed(() => !!keyword.value.trim() || !!categoryFilter.value)
const currentGroupName = computed(() => {
  const group = groups.value.find((item) => item.items?.some((child: any) => child.id === form.id))
  return group?.name || '—'
})
const moveTargets = computed(() => categoryOptions.value.filter((group) => group.category !== form.category))

onBeforeUnmount(() => {
  window.removeEventListener('mousemove', onTreeResizeMove)
  window.removeEventListener('mouseup', stopTreeResize)
  window.document.body.classList.remove('indicator-tree-resizing')
})

onMounted(async () => {
  await Promise.all([loadDicts(), loadTree()])
})

async function loadDicts() {
  try {
    dicts.value = await fetchDicts(['indicator_extract_mode', 'indicator_status', 'indicator_fragment_mode'])
  } catch {
    dicts.value = {}
  }
}

async function loadTree() {
  const tree = await fetchIndicatorTree({
    category: categoryFilter.value || undefined,
    keyword: keyword.value.trim() || undefined
  })
  groups.value = tree.groups || []
  stats.total = tree.total || 0
  stats.hit = tree.hit || 0
  stats.enabled = tree.enabled || 0
  stats.disabled = tree.disabled || 0
  stats.draft = tree.draft || 0
  if (!categoryFilter.value && !keyword.value.trim()) {
    categoryOptions.value = groups.value.map((group) => ({
      id: group.id,
      category: group.category,
      name: group.name,
      items: group.items
    }))
  }
  if (!form.id) {
    const first = groups.value.find((group) => group.items?.length)?.items?.[0]
    if (first) {
      selectItem(first)
    }
  }
}

function toggle(id: number) {
  collapsed[id] = !collapsed[id]
}

function toggleAll() {
  const anyOpen = groups.value.some((group) => !collapsed[group.id] && group.items.length)
  groups.value.forEach((group) => {
    collapsed[group.id] = anyOpen
  })
}

function selectItem(item: any) {
  Object.assign(form, item)
  snapshot = JSON.stringify(form)
}

function statusFallback(code?: string) {
  return code === 'ENABLED' ? '启用' : code === 'DISABLED' ? '停用' : code === 'DRAFT' ? '草稿' : '—'
}

function statusLabel(code?: string) {
  const items = statusOptions.value
  if (!items.length) {
    return statusFallback(code)
  }
  return items.find((item) => item.code === code)?.name || statusFallback(code)
}

function statusTag(code?: string) {
  return code === 'ENABLED' ? 'green' : code === 'DISABLED' ? 'gray' : 'amber'
}

function extractLabel(code?: string) {
  const items = extractModes.value
  return items.find((item) => item.code === code)?.name || (code === 'SQL' ? 'SQL提取' : code === 'LLM' ? '大模型提取' : '未选择')
}

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function save() {
  if (!form.id) {
    toast('请先在左侧选择指标', 'warn')
    return
  }
  if (!form.name?.trim() || !form.code?.trim()) {
    toast('指标名称与编码不能为空', 'err')
    return
  }
  if (!form.extractMode) {
    toast('请先选择提取方式', 'err')
    return
  }
  await updateIndicator(form.id, {
    name: form.name.trim(),
    code: form.code.trim(),
    extractMode: form.extractMode,
    status: form.status,
    fragmentMode: form.fragmentMode,
    promptSegment: form.promptSegment,
    promptExtract: form.promptExtract,
    fieldName: form.fieldName,
    sqlText: form.sqlText,
    remark: form.remark
  })
  await refreshCurrent()
  toast(`指标「${form.name}」配置已保存（状态：${statusLabel(form.status)}）`)
}

async function refreshCurrent() {
  const detail = await fetchIndicator(form.id)
  Object.assign(form, detail)
  snapshot = JSON.stringify(form)
  await loadTree()
}

async function toggleStatus() {
  const target = form.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  await updateIndicatorStatus(form.id, target)
  await refreshCurrent()
  toast(`指标「${form.name}」已${target === 'ENABLED' ? '启用' : '停用'}`)
}

function resetForm() {
  if (!snapshot) {
    return
  }
  Object.assign(form, JSON.parse(snapshot))
  toast('配置已重置为上次保存的版本')
}

function openCreate() {
  createState.level = 2
  createState.parentId = groups.value[0]?.id || categoryOptions.value[0]?.id
  createState.name = ''
  createState.show = true
}

async function confirmCreate() {
  if (!createState.name.trim()) {
    toast('请填写指标名称', 'err')
    return
  }
  creating.value = true
  try {
    const created = await createIndicator({
      level: createState.level,
      parentId: createState.level === 2 ? createState.parentId : undefined,
      name: createState.name.trim(),
      status: 'DRAFT'
    })
    createState.show = false
    if (createState.level === 1) {
      toast(`一级指标分类「${createState.name.trim()}」已新增`)
    } else {
      toast(`指标「${createState.name.trim()}」已新增（草稿）`)
    }
    await loadTree()
    if (created?.level === 2) {
      selectItem(created)
    }
  } finally {
    creating.value = false
  }
}

function openMove() {
  moveState.targetParentId = moveTargets.value[0]?.id
  moveState.keepCode = false
  moveState.show = true
}

async function confirmMove() {
  if (!moveState.targetParentId) {
    toast('请选择目标分类', 'warn')
    return
  }
  moving.value = true
  try {
    const moved = await moveIndicator(form.id, {
      targetParentId: moveState.targetParentId,
      keepCode: moveState.keepCode
    })
    moveState.show = false
    toast(`指标「${moved.name}」层级归属已调整，编码 ${moved.code}`)
    await loadTree()
    selectItem(moved)
  } finally {
    moving.value = false
  }
}

function openTest() {
  if (!form.extractMode) {
    toast('请先选择提取方式', 'warn')
    return
  }
  testState.sample = sampleOptions[0]
  testState.file = null
  testState.result = null
  if (trialFileInput.value) trialFileInput.value.value = ''
  testState.show = true
  if (form.extractMode === 'SQL') {
    runTest()
  }
}

function onTrialFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  if (file.size > TRIAL_FILE_MAX_SIZE) {
    toast('文件超过 10MB 上限', 'warn')
    input.value = ''
    return
  }
  testState.file = file
  testState.result = null
}

function clearTrialFile() {
  testState.file = null
  testState.result = null
  if (trialFileInput.value) trialFileInput.value.value = ''
}

function formatFileSize(bytes: number) {
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

async function runTest() {
  if (form.extractMode !== 'SQL' && !testState.file && !testState.sample) {
    toast('请选择样例材料或上传本地材料', 'warn')
    return
  }
  testState.loading = true
  testState.result = null
  try {
    testState.result = testState.file
      ? await testIndicatorFile(form.id, testState.file)
      : await testIndicator(form.id, {
          sample: form.extractMode === 'SQL' ? undefined : testState.sample,
          projectCode: '3401002026001'
        })
  } finally {
    testState.loading = false
  }
}

function askDelete() {
  deleteState.mode = 'indicator'
  deleteState.category = null
  deleteState.show = true
}

function askDeleteCategory(group: any) {
  if ((group.items?.length || 0) > 0) {
    toast('该分类下仍有指标，请先移出或删除指标后再删除分类', 'warn')
    return
  }
  deleteState.mode = 'category'
  deleteState.category = group
  deleteState.show = true
}

async function confirmDelete() {
  deleting.value = true
  try {
    if (deleteState.mode === 'category' && deleteState.category) {
      const category = deleteState.category
      await deleteIndicator(category.id)
      deleteState.show = false
      toast(`分类「${category.name}」已删除`)
      if (form.category === category.category) {
        form.id = null
        snapshot = ''
      }
      deleteState.category = null
      await loadTree()
      return
    }

    await deleteIndicator(form.id)
    deleteState.show = false
    toast(`指标「${form.name}」已删除`)
    form.id = null
    snapshot = ''
    await loadTree()
  } finally {
    deleting.value = false
  }
}

function openImport() {
  importState.file = null
  importState.preview = null
  dragOver.value = false
  if (importInput.value) importInput.value.value = ''
  importState.show = true
}

async function downloadTemplate() {
  const blob = await downloadIndicatorTemplate()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = '指标导入模板.xlsx'
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

function onZoneClick(event: MouseEvent) {
  if (importState.file) return
  chooseFile(event)
}

function chooseFile(event?: MouseEvent) {
  if (event && event.target === importInput.value) return
  if (!importInput.value) return
  importInput.value.value = ''
  importInput.value.click()
}

function onZoneKeydown(event: KeyboardEvent) {
  if (importState.file || event.target !== event.currentTarget) return
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    chooseFile()
  }
}

function onImportFile(event: Event) {
  setImportFile((event.target as HTMLInputElement).files?.[0] || null)
}

function onDrop(event: DragEvent) {
  dragOver.value = false
  setImportFile(event.dataTransfer?.files?.[0] || null)
}

function onDragLeave(event: DragEvent) {
  const current = event.currentTarget as HTMLElement
  const next = event.relatedTarget as Node | null
  if (!next || !current.contains(next)) dragOver.value = false
}

function setImportFile(file: File | null) {
  if (file && !/\.(xlsx|xls)$/i.test(file.name)) {
    toast('仅支持 .xlsx / .xls 格式文件', 'warn')
    return
  }
  importState.file = file
  importState.preview = null
}

function clearFile() {
  importState.file = null
  importState.preview = null
  if (importInput.value) importInput.value.value = ''
}

async function parseImport() {
  if (!importState.file) {
    toast('请先选择 Excel 文件', 'warn')
    return
  }
  parsing.value = true
  try {
    importState.preview = await previewIndicatorImport(importState.file)
  } finally {
    parsing.value = false
  }
}

async function confirmImport() {
  if (!canConfirmImport.value) {
    toast('暂无可导入的指标', 'warn')
    return
  }
  importing.value = true
  try {
    const added = await confirmIndicatorImport(importState.preview.rows || [])
    importState.show = false
    toast(`导入完成：新增 ${added} 项`)
    await loadTree()
  } finally {
    importing.value = false
  }
}

function percent(value: any) {
  return value == null ? '—' : `${(Number(value) * 100).toFixed(2)}%`
}

async function openEvaluation() {
  evalState.show = true
  evalState.report = await fetchEvaluationReport()
}

async function runEval() {
  evalState.loading = true
  try {
    evalState.report = await runEvaluation()
    toast(`指标评测完成：${evalState.report.indicatorCount} 项指标，平均准确率 ${percent(evalState.report.accuracy)}`)
  } finally {
    evalState.loading = false
  }
}
</script>

<style scoped>
.indicator-tree-card {
  position: relative;
  min-width: 0;
}

.tree-resizer {
  position: absolute;
  top: 0;
  right: -7px;
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 100%;
  cursor: col-resize;
}

.tree-resizer span {
  width: 3px;
  height: 52px;
  border-radius: 3px;
  background: transparent;
  transition: background-color 0.15s ease;
  pointer-events: none;
}

.tree-resizer:hover span,
.tree-resizer:focus-visible span,
.indicator-split.is-resizing .tree-resizer span {
  background: #8abce8;
}

.tree-resizer:focus-visible {
  outline: none;
}

.indicator-split.is-resizing {
  user-select: none;
}

.indicator-tree-list .indicator-cat-node {
  font-size: 14px;
}

.indicator-tree-list .indicator-cat-node .count {
  font-size: 13px;
}

.indicator-tree-child {
  position: relative;
}

.indicator-leaf-node {
  padding-top: 9px;
  padding-bottom: 9px;
  padding-left: 30px;
  background-image: linear-gradient(#dbe4ee, #dbe4ee);
  background-repeat: no-repeat;
  background-size: 1px 100%;
  background-position: 15px 0;
}

.indicator-leaf-node.is-last-child {
  background-size: 1px 50%;
}

.indicator-leaf-node::after {
  content: '';
  position: absolute;
  left: 15px;
  top: 50%;
  width: 13px;
  border-top: 1px solid #dbe4ee;
  pointer-events: none;
}

.indicator-tree-list .ind-code {
  min-width: 68px;
  margin-right: 10px;
  font-size: 12px;
  color: #5f9fcb;
  opacity: 1;
}

.indicator-tree-list .tree-node.sel .ind-nm {
  color: #1677b8;
  font-weight: 500;
}

.cat-node-tools {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.cat-del {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 4px;
  font-size: 16px;
  font-weight: 600;
  line-height: 1;
  color: #d92d20;
  text-decoration: none;
  cursor: pointer;
  user-select: none;
  opacity: 0;
  visibility: hidden;
  transition: opacity 0.15s ease, background-color 0.15s ease, color 0.15s ease;
}

.tree-node.l1:hover .cat-del,
.tree-node.l1:focus-within .cat-del,
.cat-del:focus-visible {
  opacity: 1;
  visibility: visible;
}

.cat-del:hover {
  color: #b42318;
  background: rgba(217, 45, 32, 0.1);
}

.cat-del.is-blocked {
  color: #d92d20;
}

.cat-del.is-blocked:hover {
  color: #b42318;
}

@media (hover: none) {
  .cat-del {
    opacity: 1;
    visibility: visible;
  }
}

@media (max-width: 900px) {
  .tree-resizer {
    display: none;
  }
}
</style>

<style>
body.indicator-tree-resizing,
body.indicator-tree-resizing * {
  cursor: col-resize !important;
  user-select: none !important;
}
</style>
