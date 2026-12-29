<template>
  <div class="page">
    <div class="card">
      <h3>知识库</h3>
      <div class="kb-layout">
        <div class="kb-side">
          <div class="kb-side-list">
            <div class="kb-sub kb-all" :class="{ on: !currentLibId }" @click="selectLib(null)">
              <div class="n kb-node-card">
                <svg class="kb-folder-icon" viewBox="0 0 20 20" aria-hidden="true">
                  <path d="M2 6.2C2 5.54 2.54 5 3.2 5h3.05c.4 0 .78.16 1.06.44l1.06 1.06h8.43c.66 0 1.2.54 1.2 1.2V8H2V6.2Z" fill="currentColor" opacity=".72" />
                  <path d="M2 7.2h16v7.1c0 .94-.76 1.7-1.7 1.7H3.7c-.94 0-1.7-.76-1.7-1.7V7.2Z" fill="currentColor" />
                </svg>
                <span class="t">全部</span>
                <em>{{ rootLibCount }} 个库</em>
              </div>
            </div>
            <div
              v-for="row in libRows"
              :key="row.lib.id"
              class="kb-sub kb-tree-row"
              :class="{ on: currentLibId === row.lib.id }"
              @click="selectLib(row.lib.id)"
            >
              <span class="kb-guides">
                <span v-for="level in row.level" :key="level" class="kb-guide">
                  <i
                    v-if="level < row.level && row.ancestorContinue[level - 1]"
                    class="kb-guide-line"
                  ></i>
                  <template v-else-if="level === row.level">
                    <i
                      class="kb-guide-v"
                      :class="{
                        first: row.isFirst,
                        last: row.isLast,
                        only: row.isOnly,
                        nested: row.depth > 0
                      }"
                    ></i>
                    <i class="kb-guide-h"></i>
                  </template>
                </span>
              </span>
              <i
                v-if="row.hasChildren"
                class="kb-guide-down"
                :style="{ left: `${row.level * 18 + 8}px` }"
                aria-hidden="true"
              ></i>
              <div class="n kb-node-card">
                <svg
                  class="kb-folder-icon"
                  :class="{ off: row.lib.status !== 'ENABLED' }"
                  viewBox="0 0 20 20"
                  aria-hidden="true"
                >
                  <path d="M2 6.2C2 5.54 2.54 5 3.2 5h3.05c.4 0 .78.16 1.06.44l1.06 1.06h8.43c.66 0 1.2.54 1.2 1.2V8H2V6.2Z" fill="currentColor" opacity=".72" />
                  <path d="M2 7.2h16v7.1c0 .94-.76 1.7-1.7 1.7H3.7c-.94 0-1.7-.76-1.7-1.7V7.2Z" fill="currentColor" />
                </svg>
                <span class="t">{{ row.lib.name }}</span>
                <em>{{ libCountText(row) }}</em>
              </div>
            </div>
          </div>
          <div class="kb-side-ft">
            <button v-perm="'kb:create'" class="btn primary small" @click="openCreateLib">＋ 新建知识库</button>
          </div>
        </div>

        <div class="kb-main">
          <div class="kb-mhd">
            <div class="kb-mtt">
              <b>{{ currentLib?.name || '全部知识库' }}</b>
              <span v-if="currentLib" class="tag blue">{{ currentLib.type }}</span>
              <span v-if="currentLib" class="tag" :class="currentLib.status === 'ENABLED' ? 'green' : 'gray'">
                {{ currentLib.status === 'ENABLED' ? '启用' : '停用' }}
              </span>
              <span v-for="region in currentRegions" :key="region" class="kb-region-tag">{{ region }}</span>
              <em>{{ currentLib?.description || '跨库查看全部文档与片段' }}</em>
            </div>
            <div class="kb-mops">
              <button v-if="currentLib" v-perm="'kb:update'" class="btn ghost small" @click="openEditLib">
                编辑
              </button>
              <button class="btn ghost small" @click="openSearch">检索测试</button>
              <button v-perm="'kb:upload'" class="btn ghost small" :disabled="!currentLibId" @click="openUpload">
                ＋ 上传文件
              </button>
              <button
                v-if="currentLib && currentLib.scope === 'PROJECT'"
                v-perm="'project:member'"
                class="btn ghost small"
                @click="openMembers"
              >
                项目成员
              </button>
              <button
                v-if="currentLib"
                v-perm="'kb:update'"
                class="btn ghost small"
                @click="toggleLibStatus"
              >
                {{ currentLib.status === 'ENABLED' ? '停用' : '启用' }}
              </button>
            </div>
          </div>

          <div class="kb-stats">
            <div class="kb-st"><span>文件数</span><b>{{ statFiles }}</b></div>
            <div class="kb-st"><span>片段数</span><b>{{ statChunks }}</b></div>
            <div class="kb-st"><span>入库完成</span><b>{{ indexedCount }}</b></div>
            <div class="kb-st"><span>最近更新</span><b style="font-size: 13px">{{ lastUpdate }}</b></div>
          </div>

          <table v-if="currentLibId" class="kb-tb">
            <thead>
              <tr>
                <th>名称</th>
                <th style="width: 100px; text-align: center">入库状态</th>
                <th style="width: 86px; text-align: center">片段数</th>
                <th style="width: 210px; text-align: center">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="doc in docs" :key="doc.id">
                <td style="overflow: hidden">
                  <div style="display: flex; align-items: center; min-width: 0">
                    <span class="tag gray" style="margin-right: 6px">{{ doc.fileType }}</span>
                    <span style="overflow: hidden; text-overflow: ellipsis; white-space: nowrap">{{ doc.docName }}</span>
                  </div>
                  <span style="display: block; font-size: 11px; color: #9ca3af; margin-top: 2px">
                    {{ doc.fileSize }} · {{ libName(doc.libId) }} · {{ formatTime(doc.createTime) }}
                    · 切片 {{ doc.chunkSize || '—' }} 字 / 重叠 {{ doc.chunkOverlap ?? '—' }}
                    <template v-if="doc.status === 'FAILED'"> · {{ doc.failReason }}</template>
                  </span>
                </td>
                <td style="text-align: center">
                  <span class="tag" :class="docColor(doc.status)">{{ docStatusText(doc.status) }}</span>
                </td>
                <td style="text-align: center">{{ doc.chunkCount || 0 }}</td>
                <td class="kb-opc">
                  <a @click="openDocChunks(doc)">预览片段</a>
                  <i style="font-style: normal; color: #d1d5db"> · </i>
                  <a v-perm="'kb:index'" @click="reindex(doc)">{{ doc.status === 'INDEXED' ? '重新解析' : '入库' }}</a>
                  <i style="font-style: normal; color: #d1d5db"> · </i>
                  <a :class="{ disabled: !doc.contentText }" @click="downloadDoc(doc)">下载</a>
                  <i style="font-style: normal; color: #d1d5db"> · </i>
                  <a v-perm="'kb:delete'" style="color: #a32d2d" @click="askDelete(doc)">删除</a>
                </td>
              </tr>
              <tr v-if="!docs.length">
                <td colspan="4" class="kb-empty">当前知识库暂无文件，请上传或切换左侧知识库</td>
              </tr>
            </tbody>
          </table>

          <table v-else class="kb-tb">
            <thead>
              <tr>
                <th>知识库</th>
                <th style="width: 132px">上级知识库</th>
                <th style="width: 92px; text-align: center">类型</th>
                <th style="width: 74px; text-align: center">文件数</th>
                <th style="width: 86px; text-align: center">片段数</th>
                <th style="width: 78px; text-align: center">状态</th>
                <th style="width: 86px" class="kb-opc">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="lib in libs" :key="lib.id">
                <td>{{ lib.name }}</td>
                <td>{{ lib.parentId ? libName(lib.parentId) : '—' }}</td>
                <td style="text-align: center">{{ lib.type || '—' }}</td>
                <td style="text-align: center">{{ lib.fileCount || 0 }}</td>
                <td style="text-align: center">{{ (lib.chunkCount || 0).toLocaleString() }}</td>
                <td style="text-align: center">
                  <span class="tag" :class="lib.status === 'ENABLED' ? 'green' : 'gray'">
                    {{ lib.status === 'ENABLED' ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="kb-opc"><a @click="selectLib(lib.id)">查看文件</a></td>
              </tr>
              <tr v-if="!libs.length">
                <td colspan="7" class="kb-empty">暂无可见知识库，点击左下「新建知识库」创建</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <div v-if="searchState.show" class="modal-mask" @click.self="searchState.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          知识库检索测试
          <span class="x" @click="searchState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div style="display: flex; gap: 8px; margin-bottom: 12px">
            <input
              v-model="searchState.query"
              class="search"
              style="flex: 1"
              placeholder="输入政策条款、指标口径或材料原文，如：覆盖倍数"
              @keydown.enter="runSearch"
            />
            <select v-model.number="searchState.topK" class="topk-select">
              <option :value="3">Top 3</option>
              <option :value="5">Top 5</option>
              <option :value="10">Top 10</option>
            </select>
            <button class="btn primary" :disabled="searchState.loading" @click="runSearch">
              {{ searchState.loading ? '检索中…' : '检 索' }}
            </button>
          </div>
          <div style="font-size: 11.5px; color: #8a94a6; margin-bottom: 10px">
            向量 + 关键词混合召回，返回文件 / 页码 / 章节 / 原文片段
          </div>
          <div v-if="searchState.ran && !searchState.results.length" class="kb-empty">未命中相关片段，请调整检索词</div>
          <div v-for="(hit, index) in searchState.results" :key="index" class="kb-hit">
            <div class="hm">
              <b>{{ hit.docName }}</b>
              <span class="tag blue">{{ hit.libName }}</span>
              <span>第 {{ hit.pageNo }} 页 · {{ hit.section }}</span>
              <span style="margin-left: auto; color: #0f6e56">相似度 {{ (hit.score * 100).toFixed(1) }}%</span>
            </div>
            <div class="hc" v-html="highlight(hit.content, searchState.query)"></div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="searchState.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="strategyState.show" class="modal-mask" @click.self="strategyState.show = false">
      <div class="modal" style="width: 900px">
        <div class="modal-head">
          切片策略与试算
          <span class="x" @click="strategyState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="kb-stats" style="margin-bottom: 10px">
            <div class="kb-st"><span>片段长度</span><b>{{ strategyState.form.chunkSize }}</b></div>
            <div class="kb-st"><span>重叠字符</span><b>{{ strategyState.form.overlap }}</b></div>
            <div class="kb-st"><span>章节标题上限</span><b>{{ strategyState.form.sectionMax }}</b></div>
            <div class="kb-st"><span>表格片段上限</span><b>{{ strategyState.form.tableMax }}</b></div>
            <div class="kb-st">
              <span>标题识别</span><b style="font-size: 13px">{{ strategyState.form.headingDetect ? '开启' : '关闭' }}</b>
            </div>
          </div>
          <div style="font-size: 11.5px; color: #8a94a6; margin-bottom: 12px; line-height: 1.7">
            {{ strategyState.notice }}
          </div>
          <div
            class="slice-form"
            style="display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin-bottom: 8px"
          >
            <div class="field">
              <label>片段长度</label>
              <input v-model.number="strategyState.form.chunkSize" type="number" min="200" max="2000" />
            </div>
            <div class="field">
              <label>重叠字符</label>
              <input v-model.number="strategyState.form.overlap" type="number" min="0" />
            </div>
            <div class="field">
              <label>章节标题上限</label>
              <input v-model.number="strategyState.form.sectionMax" type="number" min="8" max="120" />
            </div>
            <div class="field">
              <label>表格片段上限</label>
              <input v-model.number="strategyState.form.tableMax" type="number" min="200" max="4000" />
            </div>
          </div>
          <label class="slice-switch" style="display: inline-flex; align-items: center; gap: 6px; font-size: 12px">
            <input v-model="strategyState.form.headingDetect" type="checkbox" /> 识别章节标题
          </label>
          <div class="slice-source" style="display: flex; gap: 8px; margin: 10px 0 8px">
            <select v-model.number="strategyState.docId" class="search" style="width: 320px">
              <option :value="null">不选择文档（使用下方正文）</option>
              <option v-for="doc in previewDocs" :key="doc.id" :value="doc.id">{{ doc.docName }}</option>
            </select>
            <button class="btn primary small" :disabled="strategyState.loading" @click="runPreview">
              {{ strategyState.loading ? '试算中…' : '试算预览' }}
            </button>
          </div>
          <textarea
            v-model="strategyState.content"
            class="search"
            rows="3"
            style="width: 100%; margin-bottom: 10px"
            placeholder="或粘贴正文试算，如：一、测算范围 / 项目收益应当覆盖债券本息。"
          ></textarea>
          <div v-if="strategyState.preview" class="slice-preview">
            <div class="kb-stats" style="margin-bottom: 10px">
              <div class="kb-st"><span>片段数</span><b>{{ strategyState.preview.total }}</b></div>
              <div class="kb-st">
                <span>正文 / 表格</span>
                <b>{{ strategyState.preview.textCount }} / {{ strategyState.preview.tableCount }}</b>
              </div>
              <div class="kb-st"><span>章节数</span><b>{{ strategyState.preview.sectionCount }}</b></div>
              <div class="kb-st"><span>平均字数</span><b>{{ strategyState.preview.avgChars }}</b></div>
              <div class="kb-st"><span>最大字数</span><b>{{ strategyState.preview.maxChars }}</b></div>
            </div>
            <div v-if="!strategyState.preview.items.length" class="kb-empty">正文为空或参数过小，未切出片段</div>
            <div v-for="item in strategyState.preview.items" :key="item.chunkNo" class="kb-hit">
              <div class="hm">
                <b>#{{ item.chunkNo }}</b>
                <span class="tag" :class="item.type === 'TABLE' ? 'blue' : 'gray'">{{ item.typeName }}</span>
                <span>{{ item.section }}</span>
                <span style="margin-left: auto; color: #0f6e56">{{ item.charCount }} 字</span>
              </div>
              <div class="hc">{{ item.content }}{{ item.truncated ? '…' : '' }}</div>
            </div>
            <div v-if="strategyState.preview.truncated" style="font-size: 11.5px; color: #8a94a6; margin-top: 6px">
              仅展示前 {{ strategyState.preview.items.length }} 条片段
            </div>
          </div>
          <div class="slice-reindex" style="margin-top: 12px; display: flex; align-items: center; gap: 8px">
            <template v-if="strategyState.confirmReindex">
              <span style="font-size: 12px; color: #a32d2d">
                将按当前生效参数重建「{{ currentLib?.name }}」下有正文或已入库文档的切片，确定继续？
              </span>
              <button class="btn ghost small" @click="strategyState.confirmReindex = false">取消</button>
              <button class="btn primary small" :disabled="strategyState.reindexing" @click="doReindex">
                {{ strategyState.reindexing ? '重建中…' : '确认重建' }}
              </button>
            </template>
            <template v-else>
              <button
                v-perm="'kb:index'"
                class="btn ghost small"
                :disabled="!currentLibId"
                @click="strategyState.confirmReindex = true"
              >
                按当前参数重建本库
              </button>
              <span style="font-size: 11.5px; color: #8a94a6">
                {{
                  currentLibId
                    ? '重建后可在「RAG 评测」跑同一问题集对比命中率'
                    : '先在左侧选择知识库'
                }}
              </span>
            </template>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="strategyState.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="cacheState.show" class="modal-mask" @click.self="cacheState.show = false">
      <div class="modal" style="width: 820px">
        <div class="modal-head">
          检索缓存
          <span class="x" @click="cacheState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="kb-stats" style="margin-bottom: 10px">
            <div class="kb-st">
              <span>缓存状态</span><b style="font-size: 13px">{{ cacheState.data?.enabled ? '已启用' : '已关闭' }}</b>
            </div>
            <div class="kb-st"><span>L1 条目</span><b>{{ cacheState.data?.l1Entries ?? 0 }}</b></div>
            <div class="kb-st"><span>L2 条目</span><b>{{ cacheState.data?.l2Entries ?? 0 }}</b></div>
            <div class="kb-st"><span>命中率</span><b>{{ cacheState.data?.hitRate ?? 0 }}%</b></div>
            <div class="kb-st">
              <span>L1 / L2 命中</span>
              <b style="font-size: 13px">{{ cacheState.data?.l1Hits ?? 0 }} / {{ cacheState.data?.l2Hits ?? 0 }}</b>
            </div>
            <div class="kb-st"><span>索引失效次数</span><b>{{ cacheState.data?.invalidations ?? 0 }}</b></div>
          </div>
          <div style="font-size: 11.5px; color: #8a94a6; margin-bottom: 10px; line-height: 1.7">
            {{ cacheState.data?.notice }}
            <template v-if="cacheState.data?.paramKeys?.length">
              <br />参数键：{{ cacheState.data.paramKeys.join('、') }}
            </template>
          </div>
          <table class="kb-tb">
            <thead>
              <tr>
                <th>检索词</th>
                <th style="width: 90px; text-align: center">范围</th>
                <th style="width: 70px; text-align: center">TopK</th>
                <th style="width: 100px; text-align: center">检索方式</th>
                <th style="width: 80px; text-align: center">命中次数</th>
                <th style="width: 130px; text-align: center">过期时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in cacheState.data?.recent || []" :key="index">
                <td style="overflow: hidden; text-overflow: ellipsis; white-space: nowrap">{{ item.queryText }}</td>
                <td style="text-align: center">{{ item.libId ? libName(item.libId) : '跨库' }}</td>
                <td style="text-align: center">{{ item.topK }}</td>
                <td style="text-align: center">{{ item.method === 'HYBRID' ? '向量+关键词' : '关键词' }}</td>
                <td style="text-align: center">{{ item.hitCount }}</td>
                <td style="text-align: center">{{ formatTime(item.expireTime) }}</td>
              </tr>
              <tr v-if="!(cacheState.data?.recent || []).length">
                <td colspan="6" class="kb-empty">缓存为空，执行检索后会自动写入</td>
              </tr>
            </tbody>
          </table>
          <div class="cache-clear" style="margin-top: 12px; display: flex; align-items: center; gap: 8px">
            <template v-if="cacheState.confirmClear">
              <span style="font-size: 12px; color: #a32d2d">将清空全部 L1 / L2 检索缓存，确定继续？</span>
              <button class="btn ghost small" @click="cacheState.confirmClear = false">取消</button>
              <button class="btn danger small" :disabled="cacheState.clearing" @click="doClearCache">
                {{ cacheState.clearing ? '清理中…' : '确认清理' }}
              </button>
            </template>
            <template v-else>
              <button v-perm="'kb:index'" class="btn ghost small" @click="cacheState.confirmClear = true">
                清理全部缓存
              </button>
              <span style="font-size: 11.5px; color: #8a94a6">
                索引重建 / 文档删除会自动失效对应缓存，无需手工清理
              </span>
            </template>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="cacheState.show = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="uploadState.show" class="modal-mask" @click.self="uploadState.show = false">
      <div class="modal" style="width: 520px">
        <div class="modal-head">
          上传知识库文件 — {{ currentLib?.name }}
          <span class="x" @click="uploadState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="up-drop" @click="fileInput?.click()">
            <div class="up-ico">⇪</div>
            <div class="up-t">点击选择文件，或拖拽到此处</div>
            <div class="up-s">支持 PDF / Word / Excel / 图片，单文件 ≤ 20MB<br />上传后需执行「入库」生成知识片段</div>
            <input
              ref="fileInput"
              type="file"
              accept=".pdf,.doc,.docx,.xls,.xlsx,.png,.jpg,.jpeg"
              style="display: none"
              @change="onFilePicked"
            />
          </div>
          <div v-if="uploadState.file" class="up-item" style="margin-top: 10px">
            <span>📄</span>
            <span class="nm">{{ uploadState.file.name }}</span>
            <span class="sz">{{ sizeText(uploadState.file.size) }}</span>
            <span class="rm" @click="uploadState.file = null">✕</span>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="uploadState.show = false">取消</button>
          <button class="btn primary" :disabled="!uploadState.file || uploading" @click="submitUpload">
            {{ uploading ? '上传中…' : '上传' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="libSliceState.show" class="modal-mask" @click.self="libSliceState.show = false">
      <div class="modal" style="width: 520px">
        <div class="modal-head">
          库切片配置 · {{ currentLib?.name }}
          <span class="x" @click="libSliceState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>切片策略</label>
            <select v-model="libSliceState.strategy">
              <option value="">沿用全局策略</option>
              <option value="CLAUSE">政策法规条款切分（400 字 / 重叠 40 字，推荐）</option>
              <option value="PARAGRAPH">按段落切分（512 字 / 重叠 64 字，推荐）</option>
              <option value="HEADING">按章节标题切分（600 字 / 重叠 80 字）</option>
              <option value="TABLE">表格优先切分（700 字 / 表格上限 3000 字）</option>
              <option value="QA">问答 / 短句切分（300 字 / 重叠 30 字）</option>
              <option value="FIXED">固定长度切分（800 字 / 不重叠）</option>
              <option value="CUSTOM">自定义切片</option>
            </select>
          </div>
          <div v-if="libSliceState.strategy === 'CUSTOM'" class="field">
            <label>自定义切片参数</label>
            <div class="kb-slice-box">
              <label class="kb-slice-item">
                <span>片段长度</span>
                <input v-model.number="libSliceState.custom.chunkSize" type="number" min="200" max="2000" />
              </label>
              <label class="kb-slice-item">
                <span>重叠字符</span>
                <input v-model.number="libSliceState.custom.overlap" type="number" min="0" />
              </label>
              <label class="kb-slice-check">
                <input v-model="libSliceState.custom.headingDetect" type="checkbox" />
                <span>识别章节标题</span>
              </label>
            </div>
          </div>
          <div class="field">
            <label class="kb-slice-check">
              <input v-model="libSliceState.reindex" type="checkbox" />
              <span>保存后立即按新策略重建该库索引</span>
            </label>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="libSliceState.show = false">取消</button>
          <button class="btn primary" :disabled="libSliceState.saving" @click="saveLibSlice">
            {{ libSliceState.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="createLibState.show" class="modal-mask" @click.self="createLibState.show = false">
      <div class="modal" style="width: 480px">
        <div class="modal-head">
          {{ createLibState.editingId ? '编辑知识库' : '新建知识库' }}
          <span class="x" @click="createLibState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>知识库名称</label>
            <input v-model="createLibState.name" placeholder="如：专项债券绩效评价库" />
          </div>
          <div class="field">
            <label>上级知识库</label>
            <select
              v-model="createLibState.parentId"
              :disabled="createLibState.scope === 'PROJECT'"
            >
              <option :value="0">顶级知识库</option>
              <option v-for="lib in parentLibOptions" :key="lib.id" :value="lib.id">{{ lib.name }}</option>
            </select>
            <small v-if="createLibState.scope === 'PROJECT'" class="kb-field-hint">
              项目知识库统一放在「项目知识库」分组下
            </small>
          </div>
          <div class="field">
            <label>所属区划 <em>*</em></label>
            <div class="kb-region-box">
              <span v-for="r in createLibState.regions" :key="r" class="kb-region-tag">
                {{ r }}<i @click="removeRegion(r)">✕</i>
              </span>
              <input
                v-model="regionInput"
                placeholder="输入区划后回车添加"
                @keydown.enter.prevent="addRegion"
              />
            </div>
          </div>
          <div class="field">
            <label>切片策略</label>
            <select v-model="createLibState.sliceStrategy">
              <option value="CLAUSE">政策法规条款切分（400 字 / 重叠 40 字，推荐）</option>
              <option value="PARAGRAPH">按段落切分（512 字 / 重叠 64 字，推荐）</option>
              <option value="HEADING">按章节标题切分（600 字 / 重叠 80 字）</option>
              <option value="TABLE">表格优先切分（700 字 / 表格上限 3000 字）</option>
              <option value="QA">问答 / 短句切分（300 字 / 重叠 30 字）</option>
              <option value="FIXED">固定长度切分（800 字 / 不重叠）</option>
              <option value="CUSTOM">自定义切片</option>
            </select>
          </div>
          <div v-if="createLibState.sliceStrategy === 'CUSTOM'" class="field">
            <label>自定义切片参数</label>
            <div class="kb-slice-box">
              <label class="kb-slice-item">
                <span>片段长度</span>
                <input v-model.number="createLibState.customSlice.chunkSize" type="number" min="200" max="2000" />
              </label>
              <label class="kb-slice-item">
                <span>重叠字符</span>
                <input v-model.number="createLibState.customSlice.overlap" type="number" min="0" />
              </label>
              <label class="kb-slice-check">
                <input v-model="createLibState.customSlice.headingDetect" type="checkbox" />
                <span>识别章节标题</span>
              </label>
            </div>
          </div>
          <div class="field">
            <label>知识库类型</label>
            <select v-model="createLibState.type">
              <option value="制度">制度</option>
              <option value="标准">标准</option>
              <option value="项目">项目</option>
              <option value="案例">案例</option>
            </select>
          </div>
          <div class="field">
            <label>归属范围</label>
            <select v-model="createLibState.scope" @change="onScopeChange">
              <option value="GLOBAL">全局（所有登录用户可见）</option>
              <option value="PROJECT">项目（仅项目成员可见）</option>
            </select>
          </div>
          <div v-if="createLibState.scope === 'PROJECT'" class="field">
            <label>归属项目</label>
            <select v-model.number="createLibState.projectId">
              <option :value="null">请选择项目</option>
              <option v-for="p in projectOptions" :key="p.id" :value="p.id">{{ p.projectName }}</option>
            </select>
          </div>
          <div class="field">
            <label>说明</label>
            <textarea v-model="createLibState.description" rows="3" placeholder="知识库用途与收录范围"></textarea>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="createLibState.show = false">取消</button>
          <button class="btn primary" :disabled="creatingLib" @click="submitCreateLib">
            {{ creatingLib ? '保存中…' : createLibState.editingId ? '保存' : '创建' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="memberState.show" class="modal-mask" @click.self="memberState.show = false">
      <div class="modal" style="width: 580px">
        <div class="modal-head">
          项目成员 · {{ currentLib?.name }}
          <span class="x" @click="memberState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="field">
            <label>添加成员</label>
            <div style="display: flex; gap: 8px">
              <select v-model.number="memberState.pickUserId" style="flex: 1">
                <option :value="null">请选择账号</option>
                <option v-for="u in memberState.candidates" :key="u.userId" :value="u.userId">
                  {{ u.realName || u.username }}（{{ u.username }}）
                </option>
              </select>
              <select v-model="memberState.pickRole" style="width: 110px">
                <option value="OWNER">负责人</option>
                <option value="HANDLER">经办人</option>
              </select>
              <button class="btn ghost small" @click="addMember">添加</button>
            </div>
          </div>
          <table class="kb-tb">
            <thead>
              <tr>
                <th>成员</th>
                <th style="width: 140px">角色</th>
                <th style="width: 70px; text-align: center">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(m, i) in memberState.members" :key="m.userId">
                <td>{{ m.realName || m.username }}（{{ m.username }}）</td>
                <td>
                  <select v-model="m.memberRole" class="filter-select" style="width: 100%">
                    <option value="OWNER">负责人</option>
                    <option value="HANDLER">经办人</option>
                  </select>
                </td>
                <td style="text-align: center">
                  <a style="color: #a32d2d" @click="memberState.members.splice(i, 1)">移除</a>
                </td>
              </tr>
              <tr v-if="!memberState.members.length">
                <td colspan="3" class="kb-empty">暂无成员，项目库仅成员可见</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="memberState.show = false">取消</button>
          <button class="btn primary" :disabled="memberState.saving" @click="submitMembers">
            {{ memberState.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="deleteState.show" class="modal-mask">
      <div class="modal">
        <div class="modal-head">
          删除知识库文件
          <span class="x" @click="deleteState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div class="cf-row">
            <div class="cf-ic danger">!</div>
            <div class="cf-tx">
              <div class="cf-d">
                确定删除 <b>{{ deleteState.doc?.docName }}</b> 吗？删除后其知识片段将一并移除。
              </div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="deleteState.show = false">取消</button>
          <button class="btn danger" :disabled="deleting" @click="confirmDelete">
            {{ deleting ? '删除中…' : '删除' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="chunkState.show" class="modal-mask" @click.self="chunkState.show = false">
      <div class="modal" style="width: 720px">
        <div class="modal-head">
          片段预览 · {{ chunkState.docName }}
          <span class="x" @click="chunkState.show = false">✕</span>
        </div>
        <div class="modal-body">
          <div v-if="chunkState.loading" class="kb-empty">正在按当前切片策略预览…</div>
          <template v-else-if="chunkState.data">
            <div class="kb-stats" style="margin-bottom: 12px">
              <div class="kb-st"><span>片段数</span><b>{{ chunkState.data.total }}</b></div>
              <div class="kb-st"><span>正文章节</span><b>{{ chunkState.data.textCount }} / {{ chunkState.data.sectionCount }}</b></div>
              <div class="kb-st"><span>平均字数</span><b>{{ chunkState.data.avgChars }}</b></div>
              <div class="kb-st"><span>最大字数</span><b>{{ chunkState.data.maxChars }}</b></div>
            </div>
            <div v-if="!chunkState.data.items?.length" class="kb-empty">该文件正文为空，未切出片段</div>
            <div v-for="item in chunkState.data.items" :key="item.chunkNo" class="kb-hit">
              <div class="hm">
                <b>#{{ item.chunkNo }}</b>
                <span class="tag" :class="item.type === 'TABLE' ? 'blue' : 'gray'">{{ item.typeName }}</span>
                <span>{{ item.section || '—' }}</span>
                <span style="margin-left: auto; color: #0f6e56">{{ item.charCount }} 字</span>
              </div>
              <div class="hc">{{ item.content }}{{ item.truncated ? '…' : '' }}</div>
            </div>
            <div v-if="chunkState.data.truncated" style="font-size: 11.5px; color: #8a94a6; margin-top: 6px">
              仅展示前 {{ chunkState.data.items?.length || 0 }} 条片段
            </div>
          </template>
        </div>
        <div class="modal-foot">
          <button class="btn ghost" @click="chunkState.show = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import {
  clearSearchCache,
  createKbLib,
  deleteKbDoc,
  fetchKbDocs,
  fetchKbLibs,
  fetchSearchCacheStats,
  fetchSliceStrategy,
  indexKbDoc,
  previewSlice,
  reindexKbLib,
  searchKb,
  updateKbLib,
  updateKbLibStatus,
  updateKbSliceStrategy,
  uploadKbDoc
} from '@/api/kb'
import { fetchMemberCandidates, fetchProjectMembers, saveProjectMembers } from '@/api/project'
import { fetchProjects } from '@/api/task'
import { toast } from '@/utils/feedback'

const projectOptions = ref<any[]>([])

const libs = ref<any[]>([])
const docs = ref<any[]>([])
const currentLibId = ref<number | null>(null)
const deleting = ref(false)
const uploading = ref(false)
const route = useRoute()
const creatingLib = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)
const searchState = reactive({ show: false, query: '', topK: 5, loading: false, ran: false, results: [] as any[] })
const uploadState = reactive<{ show: boolean; file: File | null }>({ show: false, file: null })
const createLibState = reactive({
  show: false,
  editingId: null as number | null,
  name: '',
  type: '制度',
  description: '',
  scope: 'GLOBAL',
  projectId: null as number | null,
  parentId: 0,
  regions: [] as string[],
  sliceStrategy: 'CLAUSE',
  customSlice: { chunkSize: 512, overlap: 64, headingDetect: true }
})
const regionInput = ref('')
const libSliceState = reactive({
  show: false,
  saving: false,
  reindex: true,
  strategy: 'CLAUSE',
  custom: { chunkSize: 512, overlap: 64, headingDetect: true }
})
const parentLibOptions = computed(() => libs.value.filter((l: any) => l.scope !== 'PROJECT'))
const projectRootLib = computed(() =>
  libs.value.find((l: any) => l.name === '项目知识库' && l.scope !== 'PROJECT')
)
function onScopeChange() {
  if (createLibState.scope === 'PROJECT') {
    createLibState.parentId = projectRootLib.value?.id || 0
  }
}
type LibTreeRow = {
  lib: any
  depth: number
  level: number
  childCount: number
  hasChildren: boolean
  isFirst: boolean
  isLast: boolean
  isOnly: boolean
  ancestorContinue: boolean[]
}

const libRows = computed<LibTreeRow[]>(() => {
  const rows: LibTreeRow[] = []
  const children = new Map<number, any[]>()
  libs.value.forEach((lib: any) => {
    const pid = lib.parentId || 0
    if (!children.has(pid)) {
      children.set(pid, [])
    }
    children.get(pid)!.push(lib)
  })
  const rootRank = (lib: any) => (lib.type === '项目' || lib.scope === 'PROJECT' ? 1 : 0)
  children.set(
    0,
    [...(children.get(0) || [])].sort((a, b) => rootRank(a) - rootRank(b) || a.id - b.id)
  )
  const walked = new Set<number>()
  const walk = (pid: number, depth: number, ancestorContinue: boolean[]) => {
    const siblings = children.get(pid) || []
    siblings.forEach((lib: any, index: number) => {
      if (walked.has(lib.id)) {
        return
      }
      walked.add(lib.id)
      const childCount = children.get(lib.id)?.length || 0
      const isFirst = index === 0
      const isLast = index === siblings.length - 1
      rows.push({
        lib,
        depth,
        level: depth + 1,
        childCount,
        hasChildren: childCount > 0,
        isFirst,
        isLast,
        isOnly: isFirst && isLast,
        ancestorContinue
      })
      walk(lib.id, depth + 1, [...ancestorContinue, !isLast])
    })
  }
  walk(0, 0, [])
  libs.value.forEach((lib: any) => {
    if (!walked.has(lib.id)) {
      rows.push({
        lib,
        depth: 0,
        level: 1,
        childCount: children.get(lib.id)?.length || 0,
        hasChildren: (children.get(lib.id)?.length || 0) > 0,
        isFirst: true,
        isLast: true,
        isOnly: true,
        ancestorContinue: []
      })
    }
  })
  return rows
})

const rootLibCount = computed(() => libRows.value.filter((row) => row.depth === 0).length)

function libCountText(row: LibTreeRow) {
  if (row.hasChildren) {
    return `${row.childCount} 个库`
  }
  const fileCount = row.lib.fileCount || 0
  return row.depth > 0 ? `${fileCount} 文件` : String(fileCount)
}
const memberState = reactive({
  show: false,
  saving: false,
  projectId: null as number | null,
  members: [] as any[],
  candidates: [] as any[],
  pickUserId: null as number | null,
  pickRole: 'HANDLER'
})
const deleteState = reactive<{ show: boolean; doc: any }>({ show: false, doc: null })
const chunkState = reactive<{ show: boolean; loading: boolean; docName: string; data: any }>({
  show: false,
  loading: false,
  docName: '',
  data: null
})
const strategyState = reactive({
  show: false,
  loading: false,
  reindexing: false,
  confirmReindex: false,
  notice: '',
  form: { chunkSize: 500, overlap: 80, sectionMax: 40, tableMax: 1200, headingDetect: true },
  docId: null as number | null,
  content: '',
  preview: null as any
})
const cacheState = reactive({
  show: false,
  confirmClear: false,
  clearing: false,
  data: null as any
})

const previewDocs = computed(() =>
  docs.value.filter((doc) => doc.contentText || doc.status === 'INDEXED')
)

const currentLib = computed(() => libs.value.find((item) => item.id === currentLibId.value) || null)
const currentRegions = computed(() => {
  const codes = currentLib.value?.regionCodes
  return codes
    ? String(codes)
        .split(/[,，]/)
        .map((item) => item.trim())
        .filter(Boolean)
    : []
})
const totalFiles = computed(() => libs.value.reduce((sum, item) => sum + (item.fileCount || 0), 0))
const statFiles = computed(() => (currentLib.value ? currentLib.value.fileCount || 0 : totalFiles.value))
const statChunks = computed(() =>
  currentLib.value
    ? currentLib.value.chunkCount || 0
    : libs.value.reduce((sum, item) => sum + (item.chunkCount || 0), 0)
)
const indexedCount = computed(() => docs.value.filter((item) => item.status === 'INDEXED').length)
const lastUpdate = computed(() => formatTime(docs.value[0]?.indexTime || docs.value[0]?.createTime))

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

function sizeText(bytes: number) {
  return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`
}

function libName(id: number) {
  return libs.value.find((item) => item.id === id)?.name || '—'
}

function docStatusText(status?: string) {
  return status === 'INDEXED' ? '已完成' : status === 'FAILED' ? '失败' : '待入库'
}

function docColor(status?: string) {
  return status === 'INDEXED' ? 'green' : status === 'FAILED' ? 'red' : 'gray'
}

function escapeHtml(text: string) {
  return String(text || '').replace(/[&<>"']/g, (char) => {
    const map: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
    return map[char]
  })
}

function highlight(content: string, query: string) {
  const safe = escapeHtml(content)
  if (!query) return safe
  const safeQuery = escapeHtml(query)
  return safe.split(safeQuery).join(`<mark>${safeQuery}</mark>`)
}

async function loadLibs() {
  libs.value = await fetchKbLibs()
}

async function loadDocs() {
  docs.value = await fetchKbDocs({ libId: currentLibId.value || undefined })
}

async function selectLib(libId: number | null) {
  currentLibId.value = libId
  await loadDocs()
}

function openSearch() {
  searchState.show = true
}

async function runSearch() {
  if (!searchState.query.trim()) {
    toast('请输入检索内容', 'warn')
    return
  }
  searchState.loading = true
  try {
    searchState.results = await searchKb({
      query: searchState.query.trim(),
      libId: currentLibId.value || undefined,
      topK: searchState.topK
    })
    searchState.ran = true
  } finally {
    searchState.loading = false
  }
}

async function openStrategy() {
  strategyState.show = true
  strategyState.preview = null
  strategyState.confirmReindex = false
  strategyState.docId = null
  strategyState.content = ''
  const data = await fetchSliceStrategy()
  strategyState.notice = data.notice || ''
  strategyState.form = {
    chunkSize: data.chunkSize,
    overlap: data.overlap,
    sectionMax: data.sectionMax,
    tableMax: data.tableMax,
    headingDetect: data.headingDetect
  }
}

async function openCache() {
  cacheState.show = true
  cacheState.confirmClear = false
  cacheState.data = await fetchSearchCacheStats()
}

async function doClearCache() {
  cacheState.clearing = true
  try {
    const removed = await clearSearchCache()
    toast(`已清理 ${removed ?? 0} 条检索缓存`)
    cacheState.confirmClear = false
    cacheState.data = await fetchSearchCacheStats()
  } finally {
    cacheState.clearing = false
  }
}

async function runPreview() {
  const body: any = { ...strategyState.form }
  if (strategyState.docId) {
    body.docId = strategyState.docId
  } else if (strategyState.content.trim()) {
    body.content = strategyState.content.trim()
  } else {
    toast('请选择文档或粘贴正文', 'warn')
    return
  }
  strategyState.loading = true
  try {
    strategyState.preview = await previewSlice(body)
  } finally {
    strategyState.loading = false
  }
}

async function doReindex() {
  if (!currentLibId.value) return
  strategyState.reindexing = true
  try {
    const result = await reindexKbLib(currentLibId.value)
    toast(
      `重建完成：成功 ${result.success} 个，失败 ${result.failed} 个，跳过 ${result.skipped} 个，共 ${result.chunkCount} 个片段`
    )
    strategyState.confirmReindex = false
    await Promise.all([loadLibs(), loadDocs()])
  } finally {
    strategyState.reindexing = false
  }
}

function openUpload() {
  uploadState.file = null
  uploadState.show = true
}

function onFilePicked(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (file) uploadState.file = file
}

async function submitUpload() {
  if (!uploadState.file || !currentLibId.value) return
  uploading.value = true
  try {
    await uploadKbDoc(currentLibId.value, uploadState.file)
    toast('文件已上传，待入库')
    uploadState.show = false
    await Promise.all([loadLibs(), loadDocs()])
  } finally {
    uploading.value = false
  }
}

async function reindex(doc: any) {
  await indexKbDoc(doc.id)
  toast('入库完成，已生成知识片段')
  await Promise.all([loadLibs(), loadDocs()])
}

async function openDocChunks(doc: any) {
  chunkState.docName = doc.docName
  chunkState.data = null
  chunkState.loading = true
  chunkState.show = true
  try {
    chunkState.data = await previewSlice({ docId: doc.id })
  } catch (e) {
    chunkState.show = false
  } finally {
    chunkState.loading = false
  }
}

function downloadDoc(doc: any) {
  if (!doc.contentText) {
    toast('该文件尚未回填正文，暂无可下载内容', 'warn')
    return
  }
  const blob = new Blob([doc.contentText], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${doc.docName}.txt`
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
}

async function toggleLibStatus() {
  const lib = currentLib.value
  if (!lib) {
    return
  }
  const next = lib.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const label = next === 'DISABLED' ? '停用' : '启用'
  const tip = next === 'DISABLED' ? '停用后该知识库不再参与检索。' : ''
  try {
    await ElMessageBox.confirm(`确认${label}知识库「${lib.name}」？${tip}`, `${label}知识库`, {
      confirmButtonText: `确认${label}`,
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  await updateKbLibStatus(lib.id, next)
  toast(`知识库已${label}`)
  await loadLibs()
  if (currentLibId.value) {
    await loadDocs()
  }
}

function askDelete(doc: any) {
  deleteState.doc = doc
  deleteState.show = true
}

async function confirmDelete() {
  deleting.value = true
  try {
    await deleteKbDoc(deleteState.doc.id)
    toast('文件已删除')
    deleteState.show = false
    await Promise.all([loadLibs(), loadDocs()])
  } finally {
    deleting.value = false
  }
}

function openLibSlice() {
  const lib = currentLib.value
  if (!lib) {
    return
  }
  libSliceState.strategy = lib.sliceStrategy || ''
  let config: any = null
  try {
    config = lib.sliceConfig ? JSON.parse(lib.sliceConfig) : null
  } catch (e) {
    config = null
  }
  libSliceState.custom = {
    chunkSize: config?.chunkSize || 512,
    overlap: config?.overlap ?? 64,
    headingDetect: config?.headingDetect !== false
  }
  libSliceState.reindex = true
  libSliceState.show = true
}

async function saveLibSlice() {
  const lib = currentLib.value
  if (!lib) {
    return
  }
  const custom = libSliceState.custom
  if (libSliceState.strategy === 'CUSTOM') {
    const size = Number(custom.chunkSize)
    const overlap = Number(custom.overlap)
    if (!size || size < 200 || size > 2000) {
      toast('片段长度需在 200-2000 之间', 'warn')
      return
    }
    if (overlap < 0 || overlap > Math.floor(size / 2)) {
      toast('重叠字符需在 0-' + Math.floor(size / 2) + ' 之间', 'warn')
      return
    }
  }
  libSliceState.saving = true
  try {
    await updateKbSliceStrategy(lib.id, {
      sliceStrategy: libSliceState.strategy,
      sliceConfig: libSliceState.strategy === 'CUSTOM'
        ? JSON.stringify({
            chunkSize: Number(custom.chunkSize),
            overlap: Number(custom.overlap),
            headingDetect: custom.headingDetect
          })
        : null
    })
    if (libSliceState.reindex) {
      await reindexKbLib(lib.id)
    }
    toast(libSliceState.reindex ? '切片配置已保存并重建索引' : '切片配置已保存')
    libSliceState.show = false
    await loadLibs()
    await loadDocs()
  } finally {
    libSliceState.saving = false
  }
}

function openEditLib() {
  const lib = currentLib.value
  if (!lib) {
    return
  }
  createLibState.editingId = lib.id
  createLibState.name = lib.name || ''
  createLibState.type = lib.type || '制度'
  createLibState.description = lib.description || ''
  createLibState.scope = lib.scope || 'GLOBAL'
  createLibState.projectId = lib.projectId || null
  createLibState.parentId = lib.parentId || 0
  if (createLibState.scope === 'PROJECT' && projectRootLib.value) {
    createLibState.parentId = projectRootLib.value.id
  }
  createLibState.regions = lib.regionCodes
    ? String(lib.regionCodes).split(/[,，]/).map((item) => item.trim()).filter(Boolean)
    : []
  createLibState.sliceStrategy = lib.sliceStrategy || ''
  let config: any = null
  try {
    config = lib.sliceConfig ? JSON.parse(lib.sliceConfig) : null
  } catch (e) {
    config = null
  }
  createLibState.customSlice = {
    chunkSize: config?.chunkSize || 512,
    overlap: config?.overlap ?? 64,
    headingDetect: config?.headingDetect !== false
  }
  regionInput.value = ''
  createLibState.show = true
}

async function openCreateLib() {
  createLibState.editingId = null
  createLibState.name = ''
  createLibState.type = '制度'
  createLibState.description = ''
  createLibState.scope = 'GLOBAL'
  createLibState.projectId = null
  const selected = libs.value.find((l: any) => l.id === currentLibId.value)
  createLibState.parentId = selected && selected.scope !== 'PROJECT' ? selected.id : 0
  createLibState.regions = []
  createLibState.sliceStrategy = 'CLAUSE'
  createLibState.customSlice = { chunkSize: 512, overlap: 64, headingDetect: true }
  regionInput.value = ''
  createLibState.show = true
  if (!projectOptions.value.length) {
    try {
      const data = await fetchProjects({ pageNum: 1, pageSize: 500 })
      projectOptions.value = (data && data.records) || []
    } catch (e) {
      projectOptions.value = []
    }
  }
}

function addRegion() {  const value = regionInput.value.trim().replace(/[,，]/g, '')
  if (!value) {
    return
  }
  if (!createLibState.regions.includes(value)) {
    createLibState.regions.push(value)
  }
  regionInput.value = ''
}

function removeRegion(region: string) {
  createLibState.regions = createLibState.regions.filter((r) => r !== region)
}

async function submitCreateLib() {
  if (!createLibState.name.trim()) {
    toast('请输入知识库名称', 'warn')
    return
  }
  if (!createLibState.regions.length) {
    toast('请选择所属区划', 'warn')
    return
  }
  const custom = createLibState.customSlice
  if (createLibState.sliceStrategy === 'CUSTOM') {
    const size = Number(custom.chunkSize)
    const overlap = Number(custom.overlap)
    if (!size || size < 200 || size > 2000) {
      toast('片段长度需在 200-2000 之间', 'warn')
      return
    }
    if (overlap < 0 || overlap > Math.floor(size / 2)) {
      toast('重叠字符需在 0-' + Math.floor(size / 2) + ' 之间', 'warn')
      return
    }
  }
  if (createLibState.scope === 'PROJECT' && !createLibState.projectId) {
    toast('请选择归属项目', 'warn')
    return
  }
  creatingLib.value = true
  try {
    const payload = {
      name: createLibState.name.trim(),
      type: createLibState.type,
      description: createLibState.description,
      parentId: createLibState.parentId || 0,
      regionCodes: createLibState.regions.join(','),
      sliceStrategy: createLibState.sliceStrategy,
      sliceConfig:
        createLibState.sliceStrategy === 'CUSTOM'
          ? JSON.stringify({
              chunkSize: Number(custom.chunkSize),
              overlap: Number(custom.overlap),
              headingDetect: custom.headingDetect
            })
          : null
    }
    if (createLibState.editingId) {
      await updateKbLib(createLibState.editingId, payload)
      toast('知识库已更新')
    } else {
      await createKbLib({
        ...payload,
        scope: createLibState.scope,
        projectId: createLibState.scope === 'PROJECT' ? createLibState.projectId : null
      })
      toast('知识库已创建')
    }
    createLibState.show = false
    await loadLibs()
    if (currentLibId.value) {
      await loadDocs()
    }
  } finally {
    creatingLib.value = false
  }
}

async function openMembers() {
  if (!currentLib.value?.projectId) {
    toast('该知识库未绑定项目', 'warn')
    return
  }
  memberState.projectId = currentLib.value.projectId
  memberState.members = []
  memberState.pickUserId = null
  memberState.pickRole = 'HANDLER'
  memberState.show = true
  try {
    const [members, candidates] = await Promise.all([
      fetchProjectMembers(memberState.projectId as number),
      fetchMemberCandidates()
    ])
    memberState.members = members || []
    memberState.candidates = candidates || []
  } catch (e) {
    toast('成员加载失败', 'err')
  }
}

function addMember() {
  if (!memberState.pickUserId) {
    toast('请选择账号', 'warn')
    return
  }
  if (memberState.members.some((m) => m.userId === memberState.pickUserId)) {
    toast('该账号已在成员列表中', 'warn')
    return
  }
  const user = memberState.candidates.find((u) => u.userId === memberState.pickUserId)
  if (!user) {
    return
  }
  memberState.members.push({
    userId: user.userId,
    username: user.username,
    realName: user.realName,
    memberRole: memberState.pickRole
  })
  memberState.pickUserId = null
}

async function submitMembers() {
  memberState.saving = true
  try {
    await saveProjectMembers(
      memberState.projectId as number,
      memberState.members.map((m) => ({ userId: m.userId, memberRole: m.memberRole }))
    )
    toast('项目成员已保存')
    memberState.show = false
  } finally {
    memberState.saving = false
  }
}

defineExpose({ openStrategy, openCache, openLibSlice })

onMounted(async () => {
  await loadLibs()
  const queryLibId = Number(route.query.libId)
  if (queryLibId && libs.value.some((lib) => lib.id === queryLibId)) {
    currentLibId.value = queryLibId
  }
  await loadDocs()
})
</script>

<style scoped>
.topk-select {
  width: 96px;
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  font-family: inherit;
}

.kb-region-box {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 34px;
  padding: 4px 8px;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  background: #fff;
}

.kb-region-box input {
  flex: 1;
  min-width: 120px;
  border: none;
  padding: 2px 0;
  font-size: 12.5px;
  font-family: inherit;
  background: transparent;
  outline: none;
}

.kb-region-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 10px;
  background: #eef6fb;
  color: #185fa5;
  font-size: 12px;
}

.kb-region-tag i {
  cursor: pointer;
  font-style: normal;
}

.kb-field-hint {
  display: block;
  margin-top: 4px;
  color: #8a94a6;
  font-size: 12px;
  line-height: 1.4;
}

.kb-slice-box {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.kb-slice-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #6b7280;
}

.kb-slice-item input {
  width: 120px;
}

.kb-slice-check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  font-size: 12.5px;
  color: #374151;
}

.kb-layout {
  grid-template-columns: 292px minmax(0, 1fr);
}

.kb-all .kb-node-card {
  padding-left: 12px;
  background: #f0f7fd;
}

.kb-all.on .kb-node-card {
  background: #eaf4fd;
  box-shadow: inset 0 0 0 1px #c7ddf1;
}

.kb-tree-row {
  position: relative;
  align-items: stretch;
}

.kb-guides {
  display: flex;
  flex: none;
  align-self: stretch;
}

.kb-guide-down {
  position: absolute;
  top: calc(50% + 9px);
  bottom: 0;
  z-index: 1;
  width: 1px;
  background: #dbe5ef;
  pointer-events: none;
}

.kb-guide {
  position: relative;
  width: 18px;
  flex: none;
}

.kb-guide-line,
.kb-guide-v,
.kb-guide-h {
  display: block;
  background: #dbe5ef;
  font-style: normal;
}

.kb-guide-line,
.kb-guide-v {
  position: absolute;
  left: 8px;
  width: 1px;
  top: 0;
  bottom: 0;
}

.kb-guide-v.first {
  top: 50%;
}

.kb-guide-v.first.nested {
  top: 0;
}

.kb-guide-v.last {
  bottom: 50%;
}

.kb-guide-v.only {
  display: none;
}

.kb-guide-v.only.nested {
  display: block;
  top: 0;
  bottom: 50%;
}

.kb-guide-h {
  position: absolute;
  left: 8px;
  top: 50%;
  width: 9px;
  height: 1px;
}

.kb-node-card {
  height: 38px;
  padding-top: 0 !important;
  padding-bottom: 0 !important;
  gap: 8px !important;
}

.kb-folder-icon {
  width: 17px;
  height: 17px;
  flex: none;
  color: #8fc1e9;
}

.kb-folder-icon.off {
  color: #c8d1dc;
}

.kb-tree-row.on .kb-folder-icon {
  color: #2f86d1;
}

.kb-node-card em {
  white-space: nowrap;
}
</style>
