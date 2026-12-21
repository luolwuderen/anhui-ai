<template>
  <div>
    <div class="aw-hero">
      <div class="aw-hero-main">
        <h2>{{ greeting }}，{{ roleName }}</h2>
      </div>
      <div class="aw-hero-num">
        <b>{{ summary.total ?? 0 }}</b>
        <span>条日志符合当前条件</span>
      </div>
      <div class="aw-hero-date">
        <div>{{ dateText }}</div>
        <div>审计管理员</div>
      </div>
    </div>

    <div class="card">
      <h3>日志检索<span class="aw-sub">条件即时生效，明细与统计同步刷新</span></h3>
      <div class="aw-filters">
        <input v-model="query.keyword" class="aw-input" placeholder="账号 / 模块 / 动作 / 对象" @keyup.enter="search" />
        <select v-model="query.module" class="aw-input" style="width: 150px" @change="search">
          <option value="">全部模块</option>
          <option v-for="item in modules" :key="item" :value="item">{{ item }}</option>
        </select>
        <input v-model="query.username" class="aw-input" style="width: 130px" placeholder="操作人" @keyup.enter="search" />
        <select v-model="query.result" class="aw-input" style="width: 126px" @change="search">
          <option value="">全部结果</option>
          <option v-for="item in resultOptions" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <input v-model="query.startDate" type="date" class="aw-input" />
        <span class="aw-sep">至</span>
        <input v-model="query.endDate" type="date" class="aw-input" />
        <button class="btn primary small" @click="search">查询</button>
        <button class="btn ghost small" @click="reset">重置</button>
        <select v-model="exportScope" class="aw-input" style="width: 132px" title="导出范围">
          <option value="ALL">全部范围</option>
          <option value="FAIL">仅失败</option>
          <option value="NIGHT">仅非工作时间</option>
        </select>
        <button class="btn ghost small" :disabled="exporting" @click="exportLogs">
          {{ exporting ? '导出中…' : '导出 CSV' }}
        </button>
        <button class="btn ghost small" @click="openExportRecords">导出记录</button>
        <button class="btn ghost small" :disabled="reportLoading" @click="openReport">
          {{ reportLoading ? '生成中…' : '审计摘要' }}
        </button>
        <button class="btn ghost small" @click="openArchives">报告归档</button>
      </div>
      <div class="aw-views">
        <span class="aw-views-t">检索视图</span>
        <select v-model="selectedViewId" class="aw-input" style="width: 220px" @change="applyView">
          <option value="">选择已保存视图</option>
          <option v-for="item in views" :key="item.id" :value="item.id">
            {{ item.name }}{{ item.defaultView ? '（默认）' : '' }}
          </option>
        </select>
        <button class="btn ghost small" @click="openViewSave">保存当前视图</button>
        <button class="btn ghost small" :disabled="!selectedViewId" @click="markViewDefault">设为默认</button>
        <button class="btn ghost small" :disabled="!selectedViewId" @click="removeView">删除视图</button>
        <span v-if="activeView" class="aw-views-tip">{{ activeView.conditionText }}</span>
      </div>
      <div class="aw-note">导出会按当前筛选条件生成 CSV；审计摘要生成自包含 HTML，均写入审计留痕。</div>
    </div>

    <div class="aw-kpis">
      <div class="aw-kpi">
        <div class="n">{{ summary.total ?? 0 }}</div>
        <div class="l">日志总数</div>
        <div class="s">当前筛选条件</div>
        <div v-if="totalDelta" class="d" :class="totalDelta.tone">{{ totalDelta.text }}</div>
      </div>
      <div class="aw-kpi green">
        <div class="n">{{ summary.successCount ?? 0 }}</div>
        <div class="l">成功操作</div>
        <div class="s">结果 SUCCESS</div>
      </div>
      <div class="aw-kpi red">
        <div class="n">{{ summary.failCount ?? 0 }}</div>
        <div class="l">失败操作</div>
        <div class="s">结果 FAIL</div>
        <div v-if="failDelta" class="d" :class="failDelta.tone">{{ failDelta.text }}</div>
      </div>
      <div class="aw-kpi purple">
        <div class="n">{{ summary.moduleCount ?? 0 }}</div>
        <div class="l">行为域</div>
        <div class="s">涉及模块数</div>
      </div>
      <div class="aw-kpi">
        <div class="n">{{ summary.operatorCount ?? 0 }}</div>
        <div class="l">操作人</div>
        <div class="s">去重账号数</div>
        <div v-if="operatorDelta" class="d" :class="operatorDelta.tone">{{ operatorDelta.text }}</div>
      </div>
      <div class="aw-kpi amber">
        <div class="n">{{ summary.nightCount ?? 0 }}</div>
        <div class="l">非工作时间</div>
        <div class="s">{{ thresholdNightLabel }} 的记录</div>
      </div>
    </div>

    <div class="aw-grid">
      <div class="card">
        <h3>日志趋势<span class="aw-sub">蓝：全部 · 红：失败</span></h3>
        <div class="aw-bars">
          <div v-for="bar in trend" :key="bar.label" class="col">
            <em>{{ bar.num }}</em>
            <i :style="{ height: barHeight(bar.num) + '%' }"></i>
            <i class="fail" :style="{ height: barHeight(bar.extra) + '%' }"></i>
            <span>{{ bar.label }}</span>
          </div>
        </div>
        <div v-if="!trend.length" class="aw-empty">暂无趋势数据</div>
      </div>

      <div class="card">
        <h3>
          结果统计
          <span class="aw-sub">
            失败率 {{ failRate }}%
            <span v-if="failRateWarning" class="aw-warn"> · 超预警线 {{ thresholds?.failRate }}%</span>
          </span>
        </h3>
        <div class="aw-res">
          <div class="ok">
            <div class="n">✓ {{ summary.successCount ?? 0 }}</div>
            <div class="l">成功</div>
            <div class="bar"><i :style="{ width: successPercent + '%' }"></i></div>
          </div>
          <div class="fail">
            <div class="n">✕ {{ summary.failCount ?? 0 }}</div>
            <div class="l">失败</div>
            <div class="bar"><i :style="{ width: 100 - successPercent + '%' }"></i></div>
          </div>
        </div>
        <div class="aw-note">失败集中在登录认证、越权授予与参数校验；点击右侧核查项可直接筛出明细。</div>
      </div>
    </div>

    <div class="aw-grid">
      <div class="card">
        <h3>24 小时分布<span class="aw-sub">按操作发生小时 · 红：失败</span></h3>
        <div class="aw-bars aw-bars-hour">
          <div
            v-for="bar in hourStats"
            :key="bar.label"
            class="col clickable"
            :class="{ active: hourFilter === Number(bar.label) }"
            :title="'筛选 ' + bar.label + ':00 时段日志明细'"
            @click="applyHour(Number(bar.label))"
          >
            <em>{{ bar.num }}</em>
            <i :style="{ height: hourHeight(bar.num) + '%' }"></i>
            <i class="fail" :style="{ height: hourHeight(bar.extra) + '%' }"></i>
            <span>{{ bar.label }}</span>
          </div>
        </div>
        <div v-if="!hourStats.length" class="aw-empty">暂无时段数据</div>
        <div class="aw-note">
          统计窗口 {{ analysis?.rangeLabel || '所选区间' }}；环比基准
          {{ analysis?.previousRangeLabel || '—' }}。
        </div>
      </div>

      <div class="card">
        <h3>异常行为核查<span class="aw-sub">区间内实时聚合 · 点击按账号或条件筛明细</span></h3>
        <div class="aw-an">
          <div class="aw-an-sec">
            <div class="aw-an-t">失败登录 TOP<span>共 {{ anomalies?.failedLoginTotal ?? 0 }} 次</span></div>
            <div
              v-for="row in anomalies?.failedLoginTop || []"
              :key="'login-' + row.name"
              class="aw-an-row"
              @click="openLoginCheck(row.name)"
            >
              <span class="k">{{ row.name || '匿名' }}</span>
              <span class="v">{{ row.num }}</span>
            </div>
            <div v-if="!anomalies?.failedLoginTop?.length" class="aw-empty">区间内无失败登录</div>
          </div>
          <div class="aw-an-sec">
            <div class="aw-an-t">
              高频操作人
              <span>人均 {{ thresholds?.frequentFactor ?? 2 }} 倍且 ≥ {{ thresholds?.frequentMin ?? 3 }} 次</span>
            </div>
            <div
              v-for="row in anomalies?.frequentOperators || []"
              :key="'freq-' + row.name"
              class="aw-an-row"
              @click="filterByUser(row.name)"
            >
              <span class="k">{{ row.name || '匿名' }}</span>
              <span class="v">{{ row.num }}</span>
            </div>
            <div v-if="!anomalies?.frequentOperators?.length" class="aw-empty">未发现高频操作人</div>
          </div>
          <div class="aw-an-sec">
            <div class="aw-an-t">越权授予被拒<span>点击筛出明细</span></div>
            <div
              v-for="row in anomalies?.deniedGrants || []"
              :key="'denied-' + row.name"
              class="aw-an-row"
              @click="filterDenied()"
            >
              <span class="k">{{ row.name || '匿名' }}</span>
              <span class="v">{{ row.num }}</span>
            </div>
            <div v-if="!anomalies?.deniedGrants?.length" class="aw-empty">区间内无越权授予被拒</div>
          </div>
          <div class="aw-an-sec">
            <div class="aw-an-t">夜间操作 TOP<span>{{ thresholdNightLabel }}</span></div>
            <div
              v-for="row in anomalies?.nightOperators || []"
              :key="'night-' + row.name"
              class="aw-an-row"
              @click="filterByUser(row.name)"
            >
              <span class="k">{{ row.name || '匿名' }}</span>
              <span class="v">{{ row.num }}</span>
            </div>
            <div v-if="!anomalies?.nightOperators?.length" class="aw-empty">区间内无夜间操作</div>
          </div>
        </div>
        <div class="aw-note">{{ anomalies?.note || '正在读取异常核查数据…' }}</div>
        <div v-if="thresholds" class="aw-note">阈值口径：{{ thresholds.note }}</div>
      </div>
    </div>

    <div class="aw-grid">
      <div class="card">
        <h3>
          哈希链完整性
          <span class="aw-sub">
            <span v-if="integrity" class="tag" :class="integrity.status === 'PASS' ? 'green' : 'red'">
              {{ integrity.status === 'PASS' ? '校验通过' : '发现断点' }}
            </span>
          </span>
        </h3>
        <div v-if="integrity" class="aw-integrity">
          <div><b>{{ integrity.checked }}</b><span>已校验条数</span></div>
          <div><b>{{ integrity.linkedCount }}</b><span>链式一致</span></div>
          <div><b>{{ integrity.brokenCount }}</b><span>断点条数</span></div>
          <div><b>{{ integrity.total }}</b><span>日志总量</span></div>
        </div>
        <div v-if="integrity?.brokenCount" class="aw-broken">
          <span>首个断点：日志 #{{ integrity.firstBrokenId }}（{{ integrity.firstBrokenTime || '时间未知' }}）</span>
          <span class="aw-broken-actions">
            <button class="btn ghost small" @click="openBreaks">断点明细</button>
            <button class="btn ghost small" :disabled="breaksExporting" @click="exportBreaks">
              {{ breaksExporting ? '导出中…' : '导出清单' }}
            </button>
          </span>
        </div>
        <div class="aw-note">{{ integrity?.note || '正在读取校验结果…' }}</div>
        <div class="aw-note">校验时间：{{ integrity?.checkedAt || '—' }}</div>
        <div class="aw-integrity-actions">
          <button class="btn ghost small" :disabled="integrityLoading" @click="refreshIntegrity">
            {{ integrityLoading ? '校验中…' : '重新校验' }}
          </button>
          <button class="btn primary small" :disabled="snapshotSaving" @click="saveSnapshot">
            {{ snapshotSaving ? '留存中…' : '校验并留存' }}
          </button>
        </div>
        <div v-if="integrityTrend?.snapshots?.length" class="aw-trend">
          <div class="aw-trend-hd">
            <span>校验趋势 · 通过 {{ integrityTrend.passCount }} / 失败 {{ integrityTrend.failCount }}</span>
            <span v-if="integrityTrend.worsened" class="tag red">
              较上次恶化{{ integrityTrend.brokenDelta > 0 ? ' +' + integrityTrend.brokenDelta : '' }}
            </span>
          </div>
          <div v-for="item in integrityTrend.snapshots.slice(0, 6)" :key="'snap-' + item.id" class="aw-trend-row">
            <span class="t">{{ formatTime(item.checkedAt) }}</span>
            <span class="tag" :class="item.status === 'PASS' ? 'green' : 'red'">
              {{ item.status === 'PASS' ? '通过' : '断点' }}
            </span>
            <span class="c">校验 {{ item.checked }} · 断点 {{ item.brokenCount }} · {{ item.operator }}</span>
          </div>
          <div class="aw-note">{{ integrityTrend.note }}</div>
        </div>
      </div>

      <div class="card">
        <h3>
          阈值命中关注清单
          <span class="aw-sub">{{ attention?.rangeLabel || '按系统阈值实时判定' }}</span>
        </h3>
        <div
          v-for="item in attention?.items || []"
          :key="item.key"
          class="aw-risk"
          :class="{ clickable: item.hit && item.action !== 'NONE' }"
          @click="applyAttention(item)"
        >
          <div
            class="aw-risk-ic"
            :class="item.hit ? (item.level === 'high' ? 'red' : item.level === 'medium' ? 'amber' : 'blue') : ''"
          >
            {{ item.hit ? '警' : '常' }}
          </div>
          <div class="aw-risk-tx">
            <div class="t1">{{ item.title }} <b>{{ item.value }}</b></div>
            <div class="t2">{{ item.condition }} · {{ item.hint }}</div>
          </div>
          <span v-if="item.hit && item.action !== 'NONE'" class="aw-risk-go">
            {{ item.actionLabel || '查看明细' }} ›
          </span>
        </div>
        <div v-if="!attention?.items?.length" class="aw-empty">阈值命中数据加载失败，请稍后重试</div>
        <div class="aw-note">{{ attention?.note || '阈值口径来自系统参数，命中项优先展示。' }}</div>
      </div>
    </div>

    <div class="card">
      <h3>
        自定义异常规则
        <span class="aw-sub">
          系统阈值之外的组合规则 · 评估区间 {{ ruleEval?.rangeLabel || '跟随当前筛选' }}
        </span>
      </h3>
      <div class="aw-rule-form">
        <input v-model="ruleForm.name" class="aw-input" style="width: 180px" placeholder="规则名称" />
        <select v-model="ruleForm.metric" class="aw-input" style="width: 140px">
          <option v-for="item in ruleMetrics" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <select v-model="ruleForm.comparator" class="aw-input" style="width: 80px">
          <option v-for="item in ruleComparators" :key="item.code" :value="item.code">{{ item.name }}</option>
        </select>
        <input
          v-model.number="ruleForm.threshold"
          type="number"
          min="0"
          step="0.01"
          class="aw-input"
          style="width: 100px"
          placeholder="阈值"
        />
        <button class="btn primary small" :disabled="ruleSaving" @click="saveRule">
          {{ ruleSaving ? '保存中…' : '新增规则' }}
        </button>
        <button class="btn ghost small" :disabled="ruleEvaluating" @click="evaluateRules">
          {{ ruleEvaluating ? '评估中…' : '评估命中' }}
        </button>
      </div>
      <div v-for="rule in rules" :key="'rule-' + rule.id" class="aw-rule-row">
        <div class="aw-rule-main">
          <div class="t1">
            {{ rule.name }}
            <span v-if="!rule.enabled" class="tag">已停用</span>
          </div>
          <div class="t2">{{ rule.conditionText }} · {{ rule.createdBy || '—' }} · {{ rule.createTime || '—' }}</div>
        </div>
        <button class="btn ghost small" @click="removeRule(rule)">删除</button>
      </div>
      <div v-if="!rules.length" class="aw-empty">暂无自定义规则，配置指标与阈值后可评估命中情况</div>
      <div v-if="ruleEval?.hits?.length" class="aw-rule-eval">
        <div
          v-for="hit in ruleEval.hits"
          :key="'hit-' + hit.ruleId"
          class="aw-rule-hit"
          :class="{ on: hit.hit }"
        >
          <span class="n">{{ hit.name }}</span>
          <span class="tag" :class="hit.hit ? 'red' : 'green'">{{ hit.hit ? '命中' : '未命中' }}</span>
          <span class="c">
            {{ hit.conditionText }} · 当前 {{ hit.metricValue }} · 阈值 {{ hit.threshold }}
          </span>
          <button v-if="hit.hit" class="btn ghost small" @click="followUpRule(hit)">登记跟进</button>
        </div>
      </div>
      <div class="aw-note">
        {{ ruleEval?.note || '规则只用于提示与核查排序，不修改日志；评估口径与当前日期区间一致。' }}
      </div>
    </div>

    <div class="aw-grid">
      <div class="card">
        <h3>模块分布<span class="aw-sub">按日志条数</span></h3>
        <div class="aw-kvlist">
          <div
            v-for="row in analysis?.moduleStats || []"
            :key="row.name"
            class="aw-kv clickable"
            :class="{ active: query.module === row.name }"
            :title="'按模块「' + row.name + '」筛选'"
            @click="applyModule(row.name)"
          >
            <span class="k">{{ row.name }}</span>
            <span class="b"><i :style="{ width: row.percent + '%' }"></i></span>
            <span class="v">{{ row.num }}</span>
          </div>
        </div>
        <div v-if="!analysis?.moduleStats?.length" class="aw-empty">当前条件无模块分布</div>
      </div>

      <div class="card">
        <h3>操作人 TOP<span class="aw-sub">按日志条数</span></h3>
        <div
          v-for="(row, index) in analysis?.operatorTop || []"
          :key="row.name"
          class="aw-top"
          :class="{ clickable: row.name }"
          :title="row.name ? '查看 ' + row.name + ' 的行为时间线' : ''"
          @click="openTimeline(row.name)"
        >
          <span class="rk" :class="{ hot: index < 3 }">{{ index + 1 }}</span>
          <span class="acc">{{ row.name || '匿名' }}</span>
          <span class="bar"><i :style="{ width: row.percent + '%' }"></i></span>
          <span class="val">{{ row.num }}</span>
          <span class="aw-top-filter" title="按该操作人筛选明细" @click.stop="applyOperator(row.name)">筛选</span>
        </div>
        <div v-if="!analysis?.operatorTop?.length" class="aw-empty">当前条件无操作人数据</div>
      </div>
    </div>

    <div class="card">
      <h3>
        区间对比与新增异常源
        <span class="aw-sub">
          {{ compare?.rangeLabel || '当前区间' }} 对比 {{ compare?.previousRangeLabel || '上一等长区间' }}
        </span>
      </h3>
      <div class="aw-cmp">
        <div v-for="sec in compareSections" :key="sec.label" class="aw-cmp-sec">
          <div class="aw-cmp-t">
            {{ sec.label }}变化
            <span>新增 {{ sec.newCount }} · 变化 {{ sec.changedCount }}</span>
          </div>
          <div v-for="row in sec.increases" :key="sec.label + '-up-' + row.name" class="aw-cmp-row">
            <span class="nm" :title="row.name">{{ row.name }}</span>
            <span class="tag" :class="row.trend === 'NEW' ? 'amber' : 'red'">
              {{ row.trend === 'NEW' ? '新增' : '增加' }}
            </span>
            <span class="dv up">+{{ row.delta }}</span>
            <span class="bs">{{ row.previous }} → {{ row.current }}</span>
            <span v-if="row.deltaPercent !== null && row.deltaPercent !== undefined" class="pc">
              +{{ row.deltaPercent }}%
            </span>
          </div>
          <div v-for="row in sec.decreases" :key="sec.label + '-down-' + row.name" class="aw-cmp-row">
            <span class="nm" :title="row.name">{{ row.name }}</span>
            <span class="tag blue">减少</span>
            <span class="dv down">{{ row.delta }}</span>
            <span class="bs">{{ row.previous }} → {{ row.current }}</span>
            <span v-if="row.deltaPercent !== null && row.deltaPercent !== undefined" class="pc">
              {{ row.deltaPercent }}%
            </span>
          </div>
          <div v-if="!sec.increases.length && !sec.decreases.length" class="aw-empty">区间内无变化</div>
        </div>
      </div>
      <div class="aw-note">{{ compare?.note || '正在对比当前区间与上一等长区间…' }}</div>
    </div>

    <div class="card">
      <h3>
        对象追踪
        <span class="aw-sub">按模块 + 操作对象聚合 · 操作次数 TOP 12 · 点击查看全生命周期</span>
      </h3>
      <table>
        <thead>
          <tr>
            <th style="width: 11%">模块</th>
            <th style="width: 20%">操作对象</th>
            <th style="width: 9%">操作次数</th>
            <th style="width: 9%">操作人</th>
            <th style="width: 8%">失败</th>
            <th style="width: 21%">首次操作</th>
            <th style="width: 22%">最近操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in objectList?.objects || []"
            :key="row.module + '|' + row.target"
            class="aw-obj-row"
            @click="openObject(row)"
          >
            <td>{{ row.module }}</td>
            <td>{{ row.target }}</td>
            <td>{{ row.num }}</td>
            <td>{{ row.operatorCount }}</td>
            <td>{{ row.failCount }}</td>
            <td>{{ formatTime(row.firstTime) }}</td>
            <td>{{ formatTime(row.lastTime) }}</td>
          </tr>
          <tr v-if="!objectList?.objects?.length">
            <td colspan="7" class="aw-empty" style="text-align: center">当前条件无操作对象</td>
          </tr>
        </tbody>
      </table>
      <div class="aw-note">{{ objectList?.note || '正在读取对象聚合数据…' }}</div>
    </div>

    <div class="card">
      <h3>
        操作对象风险画像
        <span class="aw-sub">
          失败比 / 夜间占比 / 越权关联 / 高频变更 · 高风险 {{ riskList?.highCount ?? 0 }} 项 ·
          中风险 {{ riskList?.mediumCount ?? 0 }} 项
        </span>
      </h3>
      <div class="aw-ork-bar">
        <select v-model="disposalFilter" class="aw-input" style="width: 150px" @change="loadObjectRisk">
          <option value="">全部处置状态</option>
          <option value="NONE">未处置</option>
          <option value="FOLLOW_UP">待跟进</option>
          <option value="CONFIRMED">已核查</option>
          <option value="FALSE_POSITIVE">误报</option>
        </select>
        <span class="aw-views-tip">
          处置登记按模块 + 操作对象唯一，重复登记覆盖状态与说明，登记与撤销均写入审计留痕。
        </span>
        <button class="btn ghost small" @click="openDisposalList">处置记录</button>
      </div>
      <table>
        <thead>
          <tr>
            <th style="width: 7%">等级</th>
            <th style="width: 7%">风险分</th>
            <th style="width: 9%">模块</th>
            <th style="width: 12%">操作对象</th>
            <th style="width: 7%">操作次数</th>
            <th style="width: 7%">失败率</th>
            <th style="width: 6%">夜间</th>
            <th style="width: 6%">越权</th>
            <th style="width: 12%">处置</th>
            <th style="width: 27%">命中原因与处置建议</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in riskList?.objects || []"
            :key="row.module + '|' + row.target"
            class="aw-obj-row aw-ork-row"
            @click="openObject(row)"
          >
            <td>
              <span class="tag" :class="riskColor(row.riskLevel)">{{ riskName(row.riskLevel) }}</span>
            </td>
            <td><b class="aw-ork-score">{{ row.riskScore }}</b></td>
            <td>{{ row.module }}</td>
            <td>
              {{ row.target }}
              <span v-if="row.account" class="aw-ork-acc">→ {{ row.account }}</span>
            </td>
            <td>{{ row.num }}</td>
            <td>{{ row.failRate }}%</td>
            <td>{{ row.nightCount }}</td>
            <td>{{ row.deniedCount }}</td>
            <td>
              <span class="tag" :class="disposalColor(row.disposalStatus)" :title="disposalTitle(row)">
                {{ row.disposalStatusLabel || '未处置' }}
              </span>
              <button class="aw-ork-btn" @click.stop="openDisposal(row)">处置</button>
            </td>
            <td class="aw-detail">
              <div>{{ (row.reasons || []).join('；') }}</div>
              <div class="aw-ork-advice">{{ row.advice }}</div>
            </td>
          </tr>
          <tr v-if="!riskList?.objects?.length">
            <td colspan="10" class="aw-empty" style="text-align: center">当前条件无风险对象</td>
          </tr>
        </tbody>
      </table>
      <div class="aw-note">{{ riskList?.note || '正在计算对象风险画像…' }}</div>
    </div>

    <div class="card">
      <h3>
        处置时效看板
        <span class="aw-sub">
          闭环率 {{ disposalSla?.closeRate ?? 0 }}% · 待跟进 {{ disposalSla?.followUpCount ?? 0 }} ·
          超时 {{ disposalSla?.overdueCount ?? 0 }} · 平均闭环 {{ disposalSla?.avgCloseHours ?? '—' }} 小时
        </span>
      </h3>
      <div class="aw-sla-bar">
        <select v-model.number="slaHours" class="aw-input" style="width: 160px" @change="loadDisposalSla">
          <option :value="24">超时阈值 24 小时</option>
          <option :value="48">超时阈值 48 小时</option>
          <option :value="72">超时阈值 72 小时</option>
          <option :value="168">超时阈值 168 小时</option>
        </select>
        <button class="btn ghost small" @click="loadDisposalSla">刷新</button>
        <button class="btn ghost small" @click="openDisposalList">处置记录</button>
        <span class="aw-views-tip">统计时间 {{ disposalSla?.generatedAt || '—' }}</span>
      </div>
      <div class="aw-sla-kpis">
        <div class="aw-sla-kpi"><b>{{ disposalSla?.total ?? 0 }}</b><span>处置单</span></div>
        <div class="aw-sla-kpi"><b>{{ disposalSla?.confirmedCount ?? 0 }}</b><span>已核查</span></div>
        <div class="aw-sla-kpi"><b>{{ disposalSla?.falsePositiveCount ?? 0 }}</b><span>误报</span></div>
        <div class="aw-sla-kpi"><b>{{ disposalSla?.followUpCount ?? 0 }}</b><span>待跟进</span></div>
        <div class="aw-sla-kpi warn"><b>{{ disposalSla?.overdueCount ?? 0 }}</b><span>超期待跟进</span></div>
        <div class="aw-sla-kpi"><b>{{ disposalSla?.oldestPendingHours ?? '—' }}</b><span>最久待跟进(小时)</span></div>
      </div>
      <div v-if="disposalSla?.overdue?.length" class="aw-sla-overdue">
        <div v-for="item in disposalSla.overdue" :key="'od-' + item.id" class="aw-sla-od">
          <span class="tag red">超时 {{ item.pendingHours }}h</span>
          <span class="t">{{ item.objectLabel }}</span>
          <span class="c">{{ item.handler || '未登记' }} · 登记于 {{ item.createTime || '—' }}</span>
        </div>
      </div>
      <div v-if="disposalSla?.handlers?.length" class="aw-sla-handlers">
        <span v-for="h in disposalSla.handlers" :key="'hd-' + h.handler" class="aw-sla-h">
          {{ h.handler }}：{{ h.total }} 单 / 闭环 {{ h.closedCount }} / 超时 {{ h.overdueCount }}
          <template v-if="h.avgCloseHours !== null && h.avgCloseHours !== undefined">
            / 均 {{ h.avgCloseHours }}h
          </template>
        </span>
      </div>
      <div v-if="!disposalSla?.total" class="aw-empty">暂无处置记录，登记对象核查后自动生成时效统计</div>
      <div class="aw-note">{{ disposalSla?.note || '正在统计处置时效…' }}</div>
    </div>

    <div class="card">
      <h3>
        操作人行为基线
        <span class="aw-sub">
          基线失败率 {{ baselineList?.baseline?.failRate ?? 0 }}% · 基线夜间占比
          {{ baselineList?.baseline?.nightRate ?? 0 }}% · 人均操作 {{ baselineList?.baseline?.avgOps ?? 0 }} 次 ·
          高偏离 {{ baselineList?.highCount ?? 0 }} 人
        </span>
      </h3>
      <table>
        <thead>
          <tr>
            <th style="width: 7%">偏离</th>
            <th style="width: 7%">偏离分</th>
            <th style="width: 11%">操作人</th>
            <th style="width: 7%">操作次数</th>
            <th style="width: 7%">占总操作</th>
            <th style="width: 7%">失败率</th>
            <th style="width: 6%">夜间</th>
            <th style="width: 6%">越权</th>
            <th style="width: 11%">常用时段</th>
            <th style="width: 12%">主要模块</th>
            <th style="width: 19%">偏离原因与核查建议</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in baselineList?.operators || []"
            :key="row.username"
            class="aw-obj-row aw-base-row"
            @click="openTimeline(row.username)"
          >
            <td>
              <span class="tag" :class="riskColor(row.deviationLevel)">{{ deviationName(row.deviationLevel) }}</span>
            </td>
            <td><b class="aw-ork-score">{{ row.deviationScore }}</b></td>
            <td>{{ row.username }}</td>
            <td>{{ row.num }}</td>
            <td>{{ row.opsShare }}%</td>
            <td>{{ row.failRate }}%</td>
            <td>{{ row.nightCount }}</td>
            <td>{{ row.deniedCount }}</td>
            <td>{{ (row.topHours || []).join('、') || '—' }}</td>
            <td>{{ row.topModule ? row.topModule + '（' + row.topModuleShare + '%）' : '—' }}</td>
            <td class="aw-detail">
              <div>{{ (row.reasons || []).join('；') }}</div>
              <div class="aw-ork-advice">{{ row.advice }}</div>
            </td>
          </tr>
          <tr v-if="!baselineList?.operators?.length">
            <td colspan="11" class="aw-empty" style="text-align: center">当前条件无操作人行为数据</td>
          </tr>
        </tbody>
      </table>
      <div class="aw-note">{{ baselineList?.note || '正在计算操作人行为基线…' }}</div>
    </div>

    <div class="card">
      <h3>
        日志明细
        <span class="aw-sub">共 {{ total }} 条 · 第 {{ page.pageNum }} / {{ totalPages }} 页 · 点击行查看哈希追溯</span>
        <span v-if="hourFilter !== null" class="tag amber aw-hour-tag" title="点击清除时段筛选" @click="clearHour">
          时段 {{ hourText }} ✕
        </span>
      </h3>
      <table>
        <thead>
          <tr>
            <th style="width: 15%">操作时间</th>
            <th style="width: 10%">操作人</th>
            <th style="width: 11%">模块</th>
            <th style="width: 13%">动作</th>
            <th style="width: 15%">操作对象</th>
            <th style="width: 8%">结果</th>
            <th style="width: 10%">IP</th>
            <th style="width: 18%">详情</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id" class="aw-row-click" @click="openDetail(row.id)">
            <td>{{ formatTime(row.createTime) }}</td>
            <td>{{ row.username }}</td>
            <td>{{ row.module }}</td>
            <td>{{ row.action }}</td>
            <td>{{ row.target || '—' }}</td>
            <td>
              <span class="tag" :class="dictColor(row.result)">{{ dictName(row.result) }}</span>
            </td>
            <td>{{ row.ip || '—' }}</td>
            <td class="aw-detail" :title="row.detail">{{ row.detail || '—' }}</td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="8" class="aw-empty" style="text-align: center">
              {{ loadError ? '日志加载失败，请稍后重试' : '暂无操作日志' }}
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <span class="pg-t">共 {{ total }} 条</span>
        <span class="pg-s">
          <button class="btn ghost small" :disabled="page.pageNum <= 1" @click="prev">上一页</button>
          <span class="pg-cur">{{ page.pageNum }} / {{ totalPages }}</span>
          <button class="btn ghost small" :disabled="page.pageNum >= totalPages" @click="next">下一页</button>
        </span>
      </div>
    </div>

    <div v-if="detailVisible" class="aw-drawer-mask" @click.self="closeDetail">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>日志详情 · #{{ detail?.id ?? '—' }}</span>
          <span class="x" @click="closeDetail">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="detailLoading" class="aw-empty">正在读取日志详情…</div>
          <div v-else-if="detailError" class="aw-empty">日志详情加载失败，请稍后重试</div>
          <template v-else-if="detail">
            <div class="aw-chain" :class="detail.status === 'PASS' ? 'ok' : 'bad'">
              <b>{{ detail.status === 'PASS' ? '哈希链关系一致' : '哈希链关系异常' }}</b>
              <span>{{ detail.genesis ? '创世块（无上一条）' : '上一条 #' + detail.prevId }}</span>
              <span>{{ detail.nextId ? '下一条 #' + detail.nextId : '当前为最后一条' }}</span>
            </div>
            <dl class="aw-dl">
              <dt>操作时间</dt>
              <dd>{{ formatTime(detail.createTime) }}</dd>
              <dt>操作人</dt>
              <dd>{{ detail.username || '—' }}</dd>
              <dt>模块</dt>
              <dd>{{ detail.module || '—' }}</dd>
              <dt>动作</dt>
              <dd>{{ detail.action || '—' }}</dd>
              <dt>操作对象</dt>
              <dd>{{ detail.target || '—' }}</dd>
              <dt>结果</dt>
              <dd>
                <span class="tag" :class="dictColor(detail.result)">{{ dictName(detail.result) }}</span>
              </dd>
              <dt>IP</dt>
              <dd>{{ detail.ip || '—' }}</dd>
              <dt>详情</dt>
              <dd class="aw-dl-full">{{ detail.detail || '—' }}</dd>
            </dl>
            <div class="aw-hash">
              <div>
                <label>上一条哈希 prev_hash</label>
                <code>{{ detail.prevHash || '—' }}</code>
              </div>
              <div>
                <label>本条哈希 hash</label>
                <code>{{ detail.hash || '—' }}</code>
              </div>
            </div>
            <div class="aw-note">{{ detail.note }}</div>
            <div class="aw-chain-nav">
              <button class="btn ghost small" :disabled="!detail.prevId" @click="openDetail(detail.prevId)">
                ‹ 上一条 #{{ detail.prevId || '—' }}
              </button>
              <button class="btn ghost small" :disabled="!detail.nextId" @click="openDetail(detail.nextId)">
                下一条 #{{ detail.nextId || '—' }} ›
              </button>
            </div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="loginVisible" class="aw-drawer-mask" @click.self="closeLogin">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>登录核查 · {{ loginCheck?.username || '—' }}</span>
          <span class="x" @click="closeLogin">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="loginLoading" class="aw-empty">正在读取登录记录…</div>
          <div v-else-if="!loginCheck" class="aw-empty">登录记录加载失败，请稍后重试</div>
          <template v-else>
            <div class="aw-integrity">
              <div><b>{{ loginCheck.total }}</b><span>登录次数</span></div>
              <div><b>{{ loginCheck.failed }}</b><span>失败次数</span></div>
              <div><b>{{ loginCheck.success }}</b><span>成功次数</span></div>
              <div><b>{{ loginCheck.activeSessionCount }}</b><span>在线会话</span></div>
            </div>
            <h4 class="aw-sec-t">在线会话 IP</h4>
            <div v-for="ip in loginCheck.sessionIps || []" :key="'ip-' + ip.ip" class="aw-kv-row">
              <span class="k">{{ ip.ip || '未知 IP' }}</span>
              <span class="v">{{ ip.num }} 个会话 · 最近活跃 {{ formatTime(ip.lastActiveTime) }}</span>
            </div>
            <div v-if="!loginCheck.sessionIps?.length" class="aw-empty">当前无在线会话</div>
            <h4 class="aw-sec-t">登录事件（最近 {{ loginCheck.events?.length || 0 }} 条）</h4>
            <div v-for="item in loginCheck.events || []" :key="'login-event-' + item.id" class="aw-tl">
              <span class="tag" :class="item.success === 1 ? 'green' : 'red'">
                {{ item.success === 1 ? '成功' : '失败' }}
              </span>
              <div class="aw-tl-main">
                <div class="t1">{{ formatTime(item.createTime) }} · {{ item.ip || '未知 IP' }}</div>
                <div class="t2">
                  {{ item.client || '未知客户端' }}{{ item.failReason ? ' · ' + item.failReason : '' }}
                </div>
              </div>
            </div>
            <div v-if="!loginCheck.events?.length" class="aw-empty">区间内无登录记录</div>
            <div class="aw-note">{{ loginCheck.note }}</div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="timelineVisible" class="aw-drawer-mask" @click.self="closeTimeline">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>行为时间线 · {{ timeline?.username || '—' }}</span>
          <span class="x" @click="closeTimeline">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="timelineLoading" class="aw-empty">正在读取行为时间线…</div>
          <div v-else-if="!timeline" class="aw-empty">行为时间线加载失败，请稍后重试</div>
          <template v-else>
            <div class="aw-note" style="margin-top: 0">统计区间 {{ timeline.rangeLabel }}</div>
            <div v-for="item in timeline.events || []" :key="item.type + '-' + item.id" class="aw-tl">
              <span
                class="tag"
                :class="item.type === '登录' ? 'gray' : item.result === 'FAIL' ? 'red' : 'green'"
              >
                {{ item.type }}
              </span>
              <div class="aw-tl-main">
                <div class="t1">{{ formatTime(item.time) }} · {{ item.module }} · {{ item.action }}</div>
                <div class="t2">
                  {{ item.target || '—' }}{{ item.ip ? ' · ' + item.ip : '' }}{{ item.detail ? ' · ' + item.detail : '' }}
                </div>
              </div>
            </div>
            <div v-if="!timeline.events?.length" class="aw-empty">区间内无操作或登录记录</div>
            <div class="aw-note">{{ timeline.note }}</div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="objectVisible" class="aw-drawer-mask" @click.self="closeObject">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>对象全生命周期 · {{ objectDetail?.target || '—' }}</span>
          <span class="x" @click="closeObject">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="objectLoading" class="aw-empty">正在读取对象全生命周期…</div>
          <div v-else-if="!objectDetail" class="aw-empty">对象记录加载失败，请稍后重试</div>
          <template v-else>
            <div class="aw-note" style="margin-top: 0">
              模块 {{ objectDetail.module }} · 统计区间 {{ objectDetail.rangeLabel
              }}{{ objectDetail.account ? ' · 关联账号 ' + objectDetail.account : '' }}
            </div>
            <div class="aw-integrity">
              <div><b>{{ objectDetail.total }}</b><span>操作次数</span></div>
              <div><b>{{ objectDetail.successCount }}</b><span>成功</span></div>
              <div><b>{{ objectDetail.failCount }}</b><span>失败</span></div>
              <div><b>{{ objectDetail.operatorCount }}</b><span>操作人</span></div>
            </div>
            <div class="aw-kv-row">
              <span class="k">首次操作</span>
              <span class="v">{{ formatTime(objectDetail.firstTime) }}</span>
            </div>
            <div class="aw-kv-row">
              <span class="k">最近操作</span>
              <span class="v">{{ formatTime(objectDetail.lastTime) }}</span>
            </div>
            <h4 class="aw-sec-t">事件时间线（最近 {{ objectDetail.events?.length || 0 }} 条）</h4>
            <div v-for="item in objectDetail.events || []" :key="item.type + '-' + item.id" class="aw-tl">
              <span
                class="tag"
                :class="item.type === '登录' ? 'gray' : item.result === 'FAIL' ? 'red' : 'green'"
              >
                {{ item.type }}
              </span>
              <div class="aw-tl-main">
                <div class="t1">{{ formatTime(item.time) }} · {{ item.module }} · {{ item.action }}</div>
                <div class="t2">
                  {{ item.target || '—' }}{{ item.ip ? ' · ' + item.ip : '' }}{{ item.detail ? ' · ' + item.detail : '' }}
                </div>
              </div>
            </div>
            <div v-if="!objectDetail.events?.length" class="aw-empty">区间内无该对象记录</div>
            <div class="aw-note">{{ objectDetail.note }}</div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="reportVisible" class="aw-drawer-mask aw-report-mask" @click.self="closeReport">
      <div class="aw-report">
        <div class="aw-report-hd">
          <span>{{ report?.title || '审计摘要报告' }} · {{ report?.rangeLabel || '生成中' }}</span>
          <span class="aw-report-actions">
            <button class="btn ghost small" :disabled="!report?.html" @click="downloadReport">下载 HTML</button>
            <button class="btn ghost small" @click="closeReport">关闭</button>
          </span>
        </div>
        <div v-if="reportLoading" class="aw-empty" style="padding: 40px">正在生成审计摘要…</div>
        <div v-else-if="!report" class="aw-empty" style="padding: 40px">审计摘要生成失败，请稍后重试</div>
        <iframe v-else class="aw-report-frame" :srcdoc="report.html" title="审计摘要预览"></iframe>
      </div>
    </div>

    <div v-if="breaksVisible" class="aw-drawer-mask" @click.self="closeBreaks">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>哈希链断点 · 共 {{ integrity?.brokenCount ?? 0 }} 条</span>
          <span class="x" @click="closeBreaks">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div
            v-for="item in integrity?.breaks || []"
            :key="'break-' + item.id"
            class="aw-exp aw-break"
            @click="openDetail(item.id)"
          >
            <div class="aw-exp-main">
              <div class="t1">
                #{{ item.id }} · {{ item.breakTypeLabel }} · {{ formatTime(item.createTime) }}
              </div>
              <div class="t2">
                {{ item.module || '—' }} · {{ item.action || '—' }} · {{ item.target || '—' }}
                <span v-if="item.username"> · {{ item.username }}</span>
              </div>
              <div class="t3">
                记录 prev：{{ shortHash(item.prevHash) }} · 应然：{{ shortHash(item.expectedHash) }}
              </div>
            </div>
            <button class="btn ghost small" @click.stop="openDetail(item.id)">下钻</button>
          </div>
          <div v-if="!integrity?.breaks?.length" class="aw-empty">当前校验未发现断点</div>
          <div class="aw-note">
            断点按日志 ID 升序；下钻可查看该条日志字段快照与前后链式关系。
            {{ integrity?.breakTruncated ? '断点较多，仅展示前 ' + (integrity?.breaks?.length || 0) + ' 条。' : '' }}
          </div>
        </div>
      </aside>
    </div>

    <div v-if="archiveVisible" class="aw-drawer-mask" @click.self="closeArchives">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>报告归档 · 最近 {{ archives.length }} 份</span>
          <span class="x" @click="closeArchives">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="archiveLoading" class="aw-empty">正在读取归档报告…</div>
          <template v-else>
            <div class="aw-arc-cmp">
              <select v-model.number="compareLeftId" class="aw-input">
                <option :value="0">基准报告（旧）</option>
                <option v-for="item in archives" :key="'cl-' + item.id" :value="item.id">
                  #{{ item.id }} · {{ item.rangeLabel }}
                </option>
              </select>
              <select v-model.number="compareRightId" class="aw-input">
                <option :value="0">对照报告（新）</option>
                <option v-for="item in archives" :key="'cr-' + item.id" :value="item.id">
                  #{{ item.id }} · {{ item.rangeLabel }}
                </option>
              </select>
              <button class="btn primary small" :disabled="compareLoading" @click="compareArchives">
                {{ compareLoading ? '对比中…' : '对比' }}
              </button>
            </div>
            <div v-if="archiveCompare" class="aw-arc-cmp-result">
              <div class="aw-arc-cmp-nums">
                <span>
                  总数 {{ archiveCompare.left.totalCount }} → {{ archiveCompare.right.totalCount }}
                  （{{ deltaText(archiveCompare.totalDelta) }}）
                </span>
                <span>
                  失败 {{ archiveCompare.left.failCount }} → {{ archiveCompare.right.failCount }}
                  （{{ deltaText(archiveCompare.failDelta) }}）
                </span>
                <span>
                  失败率 {{ archiveCompare.leftFailRate }}% → {{ archiveCompare.rightFailRate }}%
                  （{{ deltaText(archiveCompare.failRateDelta) }}）
                </span>
              </div>
              <div
                v-for="sec in [archiveCompare.modules, archiveCompare.operators]"
                :key="'cs-' + sec.label"
                class="aw-arc-cmp-sec"
              >
                <div class="t">{{ sec.label }}变化 · 新增来源 {{ sec.newCount }}</div>
                <div class="c">
                  增加：{{ (sec.increases || []).map((i: any) => i.name + ' +' + i.delta).join('、') || '无' }}
                </div>
                <div class="c">
                  减少：{{ (sec.decreases || []).map((i: any) => i.name + ' ' + i.delta).join('、') || '无' }}
                </div>
              </div>
              <div class="aw-note">{{ archiveCompare.note }}</div>
            </div>
            <div v-for="item in archives" :key="'report-' + item.id" class="aw-exp">
              <div class="aw-exp-main">
                <div class="t1">
                  {{ formatTime(item.createTime || undefined) }} · {{ item.rangeLabel }} · {{ item.totalCount }} 条
                </div>
                <div class="t2">{{ item.conditionText }}</div>
                <div class="t3">{{ item.generatedBy || '—' }} · 失败 {{ item.failCount }} 条</div>
              </div>
              <button class="btn ghost small" @click="openArchive(item)">回看</button>
            </div>
            <div v-if="!archives.length" class="aw-empty">暂无归档报告</div>
            <div class="aw-note">
              归档报告来自 sys_audit_report；回看读取生成时的 HTML 快照，下载内容与生成时一致。
            </div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="recordsVisible" class="aw-drawer-mask" @click.self="closeExportRecords">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>导出记录 · 最近 {{ exportRecords.length }} 条</span>
          <span class="x" @click="closeExportRecords">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="recordsLoading" class="aw-empty">正在读取导出记录…</div>
          <template v-else>
            <div v-for="item in exportRecords" :key="'export-' + item.id" class="aw-exp">
              <div class="aw-exp-main">
                <div class="t1">
                  {{ formatTime(item.createTime) }} · {{ item.scopeLabel }} · {{ item.rowCount }} 条
                </div>
                <div class="t2">{{ item.conditionText }}</div>
                <div class="t3">{{ item.operator || '—' }} · {{ item.fileName }}</div>
              </div>
              <button class="btn ghost small" @click="reexport(item)">重新导出</button>
            </div>
            <div v-if="!exportRecords.length" class="aw-empty">暂无导出记录</div>
            <div class="aw-note">
              导出记录来自 sys_audit_export；重新导出会按记录条件生成新的 CSV，并追加一条导出记录。
            </div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="disposalListVisible" class="aw-drawer-mask" @click.self="closeDisposalList">
      <aside class="aw-drawer">
        <div class="aw-drawer-hd">
          <span>处置记录 · 共 {{ disposals.length }} 条</span>
          <span class="x" @click="closeDisposalList">✕</span>
        </div>
        <div class="aw-drawer-bd">
          <div v-if="disposalListLoading" class="aw-empty">正在读取处置记录…</div>
          <template v-else>
            <div v-for="item in disposals" :key="item.id" class="aw-exp">
              <span class="tag" :class="disposalColor(item.status)">{{ item.statusLabel }}</span>
              <div class="aw-exp-main">
                <div class="t1">{{ item.objectLabel }}</div>
                <div class="t2">{{ item.remark || '未填写处置说明' }}</div>
                <div class="t3">{{ item.handler }} · {{ formatTime(item.handleTime || undefined) }}</div>
              </div>
              <button class="btn ghost small" @click="revokeDisposal(item)">撤销</button>
            </div>
            <div v-if="!disposals.length" class="aw-empty">暂无处置记录</div>
            <div class="aw-note">
              处置记录来自 sys_audit_disposal，按处置时间倒序展示最近 50 条；撤销后该对象回到未处置状态。
            </div>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="disposalVisible" class="aw-drawer-mask aw-report-mask" @click.self="closeDisposal">
      <div class="aw-modal">
        <div class="aw-modal-hd">
          <span>对象核查处置 · {{ disposalRow?.target || '—' }}</span>
          <span class="x" @click="closeDisposal">✕</span>
        </div>
        <div class="aw-modal-bd">
          <div class="aw-note" style="margin-top: 0">
            {{ disposalRow?.module }} · 风险分 {{ disposalRow?.riskScore ?? 0 }} ·
            {{ (disposalRow?.reasons || []).join('；') }}
          </div>
          <div class="aw-ork-field">
            <span>处置状态</span>
            <select v-model="disposalForm.status" class="aw-input" style="width: 160px">
              <option value="FOLLOW_UP">待跟进</option>
              <option value="CONFIRMED">已核查</option>
              <option value="FALSE_POSITIVE">误报</option>
            </select>
          </div>
          <textarea
            v-model="disposalForm.remark"
            class="aw-input"
            rows="3"
            maxlength="255"
            placeholder="填写核查结论或后续安排（最多 255 字）"
          ></textarea>
          <div v-if="disposalRow?.disposalHandler" class="aw-note" style="margin-top: 0">
            上次处置：{{ disposalRow.disposalHandler }} · {{ formatTime(disposalRow.disposalHandleTime) }}
            <span v-if="disposalRow.disposalRemark">· {{ disposalRow.disposalRemark }}</span>
          </div>
          <div class="aw-modal-actions">
            <button
              v-if="disposalRow?.disposalStatus"
              class="btn ghost small"
              :disabled="disposalSaving"
              @click="removeDisposal"
            >
              撤销处置
            </button>
            <button class="btn ghost small" @click="closeDisposal">取消</button>
            <button class="btn primary small" :disabled="disposalSaving" @click="submitDisposal">
              {{ disposalSaving ? '保存中…' : '保存' }}
            </button>
          </div>
        </div>
      </div>
    </div>

    <div v-if="viewSaveVisible" class="aw-drawer-mask aw-report-mask" @click.self="closeViewSave">
      <div class="aw-modal">
        <div class="aw-modal-hd">
          <span>保存检索视图</span>
          <span class="x" @click="closeViewSave">✕</span>
        </div>
        <div class="aw-modal-bd">
          <input
            v-model="viewName"
            class="aw-input"
            maxlength="32"
            placeholder="视图名称，最多 32 字"
            @keyup.enter="submitView"
          />
          <label class="aw-check">
            <input v-model="viewAsDefault" type="checkbox" />
            设为默认视图（进入页面自动还原）
          </label>
          <div class="aw-note" style="margin-top: 0">将保存条件：{{ currentConditionText }}</div>
          <div class="aw-modal-actions">
            <button class="btn ghost small" @click="closeViewSave">取消</button>
            <button class="btn primary small" :disabled="viewSaving || !viewName.trim()" @click="submitView">
              {{ viewSaving ? '保存中…' : '保存' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { toast } from '@/utils/feedback'
import {
  deleteAuditDisposal,
  deleteAuditView,
  exportAuditIntegrityBreaks,
  exportAuditLogs,
  fetchAuditAnalysis,
  fetchAuditAnomalies,
  fetchAuditAttention,
  fetchAuditCompare,
  fetchAuditDisposals,
  fetchAuditDisposalSla,
  compareAuditReports,
  fetchAuditIntegrity,
  fetchAuditIntegrityTrend,
  saveAuditIntegritySnapshot,
  fetchAuditRules,
  saveAuditRule,
  deleteAuditRule,
  evaluateAuditRules,
  followUpAuditRule,
  fetchAuditLoginCheck,
  fetchAuditLogDetail,
  fetchAuditLogs,
  fetchAuditModules,
  fetchAuditObjectDetail,
  fetchAuditObjectRisk,
  fetchAuditObjects,
  fetchAuditOperatorBaseline,
  fetchAuditReport,
  fetchAuditReportArchive,
  fetchAuditReportArchives,
  fetchAuditTimeline,
  fetchAuditViews,
  fetchAuditExports,
  fetchDicts,
  saveAuditDisposal,
  saveAuditView,
  setDefaultAuditView
} from '@/api/system'
import type { AuditCompare, AuditCompareSection, AuditDisposal, AuditObjectRiskList, AuditOperatorBaselineList, AuditReportArchive, AuditView } from '@/api/system'

const store = useUserStore()

const dicts = ref<Record<string, any[]>>({})
const modules = ref<string[]>([])
const analysis = ref<any>(null)
const anomalies = ref<any>(null)
const integrity = ref<any>(null)
const breaksVisible = ref(false)
const breaksExporting = ref(false)
const rows = ref<any[]>([])
const total = ref(0)
const loadError = ref(false)
const integrityLoading = ref(false)
const integrityTrend = ref<any>(null)
const snapshotSaving = ref(false)
const rules = ref<any[]>([])
const ruleEval = ref<any>(null)
const ruleSaving = ref(false)
const ruleEvaluating = ref(false)
const ruleForm = reactive({ name: '', metric: 'FAIL_RATE', comparator: 'GTE', threshold: 20 })
const ruleMetrics = [
  { code: 'TOTAL', name: '日志总数' },
  { code: 'FAIL_COUNT', name: '失败条数' },
  { code: 'FAIL_RATE', name: '失败率(%)' },
  { code: 'NIGHT_COUNT', name: '非工作时间条数' },
  { code: 'OPERATOR_COUNT', name: '操作人数' },
  { code: 'MODULE_COUNT', name: '行为域数' }
]
const ruleComparators = [
  { code: 'GTE', name: '≥' },
  { code: 'GT', name: '>' },
  { code: 'LTE', name: '≤' },
  { code: 'LT', name: '<' },
  { code: 'EQ', name: '=' }
]
const exporting = ref(false)
const detail = ref<any>(null)
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref(false)
const loginVisible = ref(false)
const loginLoading = ref(false)
const loginCheck = ref<any>(null)
const timelineVisible = ref(false)
const timelineLoading = ref(false)
const timeline = ref<any>(null)
const objectList = ref<any>(null)
const riskList = ref<AuditObjectRiskList | null>(null)
const baselineList = ref<AuditOperatorBaselineList | null>(null)
const disposalFilter = ref('')
const disposalSla = ref<any>(null)
const slaHours = ref(24)
const disposalVisible = ref(false)
const disposalSaving = ref(false)
const disposalRow = ref<any>(null)
const disposalForm = reactive({ status: 'FOLLOW_UP', remark: '' })
const disposalListVisible = ref(false)
const disposalListLoading = ref(false)
const disposals = ref<AuditDisposal[]>([])
const objectVisible = ref(false)
const objectLoading = ref(false)
const objectDetail = ref<any>(null)
const attention = ref<any>(null)
const compare = ref<AuditCompare | null>(null)
const reportVisible = ref(false)
const reportLoading = ref(false)
const report = ref<any>(null)
const archiveVisible = ref(false)
const archiveLoading = ref(false)
const archives = ref<AuditReportArchive[]>([])
const compareLeftId = ref(0)
const compareRightId = ref(0)
const archiveCompare = ref<any>(null)
const compareLoading = ref(false)
const views = ref<AuditView[]>([])
const selectedViewId = ref<number | ''>('')
const viewSaveVisible = ref(false)
const viewName = ref('')
const viewAsDefault = ref(false)
const viewSaving = ref(false)
const exportScope = ref<'ALL' | 'FAIL' | 'NIGHT'>('ALL')
const exportRecords = ref<any[]>([])
const recordsVisible = ref(false)
const recordsLoading = ref(false)

const query = reactive({
  keyword: '',
  module: '',
  username: '',
  result: '',
  startDate: '',
  endDate: ''
})
const page = reactive({ pageNum: 1, pageSize: 10 })
// 图表时段下钻：仅作用于日志明细与导出，图表保持区间全量口径
const hourFilter = ref<number | null>(null)

const summary = computed(() => analysis.value?.summary || {})
const trend = computed(() => analysis.value?.trend || [])
const hourStats = computed(() => analysis.value?.hourStats || [])
const resultOptions = computed(() => dicts.value.audit_result || [])
const activeView = computed(() => views.value.find((item) => item.id === selectedViewId.value) || null)
const currentConditionText = computed(() => {
  const parts: string[] = []
  if (query.keyword) parts.push(`关键字「${query.keyword}」`)
  if (query.module) parts.push(`模块 ${query.module}`)
  if (query.username) parts.push(`操作人 ${query.username}`)
  if (query.result) parts.push(`结果 ${query.result === 'FAIL' ? '失败' : '成功'}`)
  if (query.startDate || query.endDate) {
    parts.push(`${query.startDate || '不限'} 至 ${query.endDate || '不限'}`)
  }
  return parts.length ? parts.join(' · ') : '全部日志（近 7 日默认区间）'
})
const thresholds = computed(() => analysis.value?.thresholds || anomalies.value?.thresholds || null)
const compareSections = computed(
  () => [compare.value?.modules, compare.value?.operators].filter(Boolean) as AuditCompareSection[]
)

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '凌晨好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const roleName = computed(() => (store.roleNames && store.roleNames[0]) || '审计管理员')

const dateText = computed(() => {
  const now = new Date()
  const week = '日一二三四五六'[now.getDay()]
  return `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 星期${week}`
})

const maxTrend = computed(() => Math.max(1, ...trend.value.flatMap((bar: any) => [bar.num, bar.extra])))
const maxHour = computed(() => Math.max(1, ...hourStats.value.flatMap((bar: any) => [bar.num, bar.extra])))
const hourText = computed(() => {
  if (hourFilter.value === null) {
    return ''
  }
  const start = String(hourFilter.value).padStart(2, '0')
  const end = String((hourFilter.value + 1) % 24).padStart(2, '0')
  return `${start}:00 — ${end}:00`
})

const totalDelta = computed(() => deltaOf('total'))
const failDelta = computed(() => deltaOf('failCount'))
const operatorDelta = computed(() => deltaOf('operatorCount'))

function deltaOf(field: string) {
  const previous = analysis.value?.previousSummary
  if (!previous) {
    return null
  }
  const current = Number(summary.value[field] || 0)
  const before = Number(previous[field] || 0)
  if (before === 0) {
    return current === 0 ? { text: '环比持平', tone: 'flat' } : { text: '上一区间为 0', tone: 'flat' }
  }
  const percent = Math.round(((current - before) * 1000) / before) / 10
  if (percent === 0) {
    return { text: '环比持平', tone: 'flat' }
  }
  return { text: `环比 ${percent > 0 ? '+' : ''}${percent}%`, tone: percent > 0 ? 'up' : 'down' }
}

const successPercent = computed(() => {
  const base = Number(summary.value.total || 0)
  if (!base) {
    return 0
  }
  return Math.round((Number(summary.value.successCount || 0) * 100) / base)
})

const failRate = computed(() => {
  const base = Number(summary.value.total || 0)
  if (!base) {
    return 0
  }
  return Math.round((Number(summary.value.failCount || 0) * 1000) / base) / 10
})

const thresholdNightLabel = computed(
  () =>
    `${padHour(thresholds.value?.nightStart ?? 22)}:00 — ${padHour(thresholds.value?.nightEnd ?? 6)}:00`
)

const failRateWarning = computed(() => {
  if (!thresholds.value?.failRate) {
    return false
  }
  return Number(summary.value.total || 0) > 0 && failRate.value >= Number(thresholds.value.failRate)
})

function padHour(hour: number) {
  return String(hour).padStart(2, '0')
}

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / page.pageSize)))





function barHeight(num: number) {
  return Math.max(2, Math.round((Number(num || 0) / maxTrend.value) * 100))
}

function hourHeight(num: number) {
  return Math.max(2, Math.round((Number(num || 0) / maxHour.value) * 100))
}

function dictName(code?: string) {
  return resultOptions.value.find((item) => item.code === code)?.name || code || '—'
}

function dictColor(code?: string) {
  return resultOptions.value.find((item) => item.code === code)?.remark || 'gray'
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

function queryParams() {
  return {
    keyword: query.keyword || undefined,
    module: query.module || undefined,
    username: query.username || undefined,
    result: query.result || undefined,
    startDate: query.startDate || undefined,
    endDate: query.endDate || undefined
  }
}

async function loadAnalysis() {
  try {
    analysis.value = await fetchAuditAnalysis(queryParams())
  } catch {
    analysis.value = null
  }
}

async function loadLogs() {
  loadError.value = false
  try {
    const data = await fetchAuditLogs({
      ...queryParams(),
      hour: hourFilter.value ?? undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } catch {
    rows.value = []
    total.value = 0
    loadError.value = true
  }
}

async function refreshIntegrity() {
  integrityLoading.value = true
  try {
    integrity.value = await fetchAuditIntegrity()
  } catch {
    integrity.value = null
  } finally {
    integrityLoading.value = false
  }
}

function openBreaks() {
  breaksVisible.value = true
}

function closeBreaks() {
  breaksVisible.value = false
}

async function loadIntegrityTrend() {
  try {
    integrityTrend.value = await fetchAuditIntegrityTrend()
  } catch {
    integrityTrend.value = null
  }
}

async function saveSnapshot() {
  if (snapshotSaving.value) {
    return
  }
  snapshotSaving.value = true
  try {
    await saveAuditIntegritySnapshot()
    toast('已留存校验快照')
    await Promise.all([refreshIntegrity(), loadIntegrityTrend()])
  } catch (error: any) {
    toast(error?.message || '留存校验快照失败', 'err')
  } finally {
    snapshotSaving.value = false
  }
}

async function loadDisposalSla() {
  try {
    disposalSla.value = await fetchAuditDisposalSla(slaHours.value)
  } catch {
    disposalSla.value = null
  }
}

async function loadRules() {
  try {
    rules.value = await fetchAuditRules()
  } catch {
    rules.value = []
  }
}

async function saveRule() {
  const name = ruleForm.name.trim()
  if (!name) {
    toast('请填写规则名称', 'err')
    return
  }
  if (ruleForm.threshold === null || ruleForm.threshold === undefined || Number.isNaN(Number(ruleForm.threshold))) {
    toast('请填写阈值', 'err')
    return
  }
  ruleSaving.value = true
  try {
    await saveAuditRule({
      name,
      metric: ruleForm.metric,
      comparator: ruleForm.comparator,
      threshold: Number(ruleForm.threshold)
    })
    toast('规则已保存')
    ruleForm.name = ''
    await loadRules()
  } catch (error: any) {
    toast(error?.message || '保存规则失败', 'err')
  } finally {
    ruleSaving.value = false
  }
}

async function removeRule(rule: any) {
  try {
    await deleteAuditRule(rule.id)
    toast('规则已删除')
    ruleEval.value = null
    await loadRules()
  } catch (error: any) {
    toast(error?.message || '删除规则失败', 'err')
  }
}

async function evaluateRules() {
  ruleEvaluating.value = true
  try {
    ruleEval.value = await evaluateAuditRules({
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
    toast(`评估完成，命中 ${ruleEval.value?.hitCount ?? 0} 条`)
  } catch (error: any) {
    toast(error?.message || '评估规则失败', 'err')
  } finally {
    ruleEvaluating.value = false
  }
}

async function followUpRule(hit: any) {
  try {
    const disposal = await followUpAuditRule(hit.ruleId, {
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
    toast(`已登记待跟进处置：${disposal?.objectLabel || hit.name}`)
    loadDisposalSla()
  } catch (error: any) {
    toast(error?.message || '登记跟进失败', 'err')
  }
}

function shortHash(value?: string | null) {
  if (!value) {
    return '—'
  }
  return value.length > 12 ? value.slice(0, 12) + '…' : value
}

async function exportBreaks() {
  if (breaksExporting.value) {
    return
  }
  breaksExporting.value = true
  try {
    const blob = await exportAuditIntegrityBreaks()
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `审计哈希断点-${new Date().toISOString().slice(0, 10)}.csv`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 3000)
    toast('断点清单已导出')
  } catch (error: any) {
    toast(error?.message || '导出断点清单失败', 'err')
  } finally {
    breaksExporting.value = false
  }
}

async function loadAnomalies() {
  try {
    anomalies.value = await fetchAuditAnomalies({
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    anomalies.value = null
  }
}

function filterByUser(name?: string) {
  query.username = name || ''
  query.keyword = ''
  query.module = ''
  query.result = ''
  search()
}

function filterDenied() {
  query.username = ''
  query.keyword = ''
  query.module = '用户授权'
  query.result = 'FAIL'
  search()
}

async function openDetail(id?: number | null) {
  if (!id) {
    return
  }
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = false
  try {
    detail.value = await fetchAuditLogDetail(id)
  } catch {
    detail.value = null
    detailError.value = true
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  detailVisible.value = false
  detail.value = null
  detailError.value = false
}

async function openLoginCheck(name?: string) {
  if (!name) {
    return
  }
  loginVisible.value = true
  loginLoading.value = true
  loginCheck.value = null
  try {
    loginCheck.value = await fetchAuditLoginCheck({
      username: name,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    loginCheck.value = null
  } finally {
    loginLoading.value = false
  }
}

function closeLogin() {
  loginVisible.value = false
  loginCheck.value = null
}

async function openTimeline(name?: string) {
  if (!name) {
    return
  }
  timelineVisible.value = true
  timelineLoading.value = true
  timeline.value = null
  try {
    timeline.value = await fetchAuditTimeline({
      username: name,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    timeline.value = null
  } finally {
    timelineLoading.value = false
  }
}

function closeTimeline() {
  timelineVisible.value = false
  timeline.value = null
}

async function loadCompare() {
  try {
    compare.value = await fetchAuditCompare(queryParams())
  } catch {
    compare.value = null
  }
}

async function loadAttention() {
  try {
    attention.value = await fetchAuditAttention({
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    attention.value = null
  }
}

async function loadObjects() {
  try {
    objectList.value = await fetchAuditObjects({
      keyword: query.keyword || undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    objectList.value = null
  }
}

async function loadObjectRisk() {
  try {
    riskList.value = await fetchAuditObjectRisk({
      keyword: query.keyword || undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined,
      disposal: disposalFilter.value || undefined
    })
  } catch {
    riskList.value = null
  }
}

function riskName(level?: string) {
  if (level === 'high') return '高风险'
  return level === 'medium' ? '中风险' : '低风险'
}

function deviationName(level?: string) {
  if (level === 'high') return '高偏离'
  return level === 'medium' ? '中偏离' : '正常'
}

async function loadOperatorBaseline() {
  try {
    baselineList.value = await fetchAuditOperatorBaseline({
      keyword: query.keyword || undefined,
      module: query.module || undefined,
      username: query.username || undefined,
      result: query.result || undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    baselineList.value = null
  }
}

function riskColor(level?: string) {
  if (level === 'high') return 'red'
  return level === 'medium' ? 'amber' : 'blue'
}

function disposalColor(status?: string | null) {
  if (status === 'CONFIRMED') return 'green'
  if (status === 'FALSE_POSITIVE') return 'blue'
  if (status === 'FOLLOW_UP') return 'amber'
  return ''
}

function disposalTitle(row: any) {
  if (!row?.disposalStatus) {
    return '尚未登记处置'
  }
  const parts = [row.disposalStatusLabel || '']
  if (row.disposalHandler) parts.push(row.disposalHandler)
  if (row.disposalHandleTime) parts.push(formatTime(row.disposalHandleTime))
  if (row.disposalRemark) parts.push(row.disposalRemark)
  return parts.join(' · ')
}

function openDisposal(row: any) {
  disposalRow.value = row
  disposalForm.status = row?.disposalStatus || 'FOLLOW_UP'
  disposalForm.remark = row?.disposalRemark || ''
  disposalVisible.value = true
}

function closeDisposal() {
  disposalVisible.value = false
  disposalRow.value = null
}

async function submitDisposal() {
  const row = disposalRow.value
  if (!row?.module || !row?.target) {
    return
  }
  disposalSaving.value = true
  try {
    await saveAuditDisposal({
      module: row.module,
      target: row.target,
      status: disposalForm.status,
      remark: disposalForm.remark.trim() || undefined
    })
    toast('处置已登记并写入审计留痕')
    closeDisposal()
    await loadObjectRisk()
    loadDisposalSla()
    if (disposalListVisible.value) {
      await loadDisposals()
    }
  } catch (error: any) {
    toast(error?.message || '处置登记失败', 'err')
  } finally {
    disposalSaving.value = false
  }
}

async function removeDisposal() {
  const id = disposalRow.value?.disposalId
  if (!id) {
    return
  }
  disposalSaving.value = true
  try {
    await deleteAuditDisposal(Number(id))
    toast('处置已撤销')
    closeDisposal()
    await loadObjectRisk()
    loadDisposalSla()
    if (disposalListVisible.value) {
      await loadDisposals()
    }
  } catch (error: any) {
    toast(error?.message || '撤销处置失败', 'err')
  } finally {
    disposalSaving.value = false
  }
}

async function openDisposalList() {
  disposalListVisible.value = true
  await loadDisposals()
}

function closeDisposalList() {
  disposalListVisible.value = false
  disposals.value = []
}

async function loadDisposals() {
  disposalListLoading.value = true
  try {
    disposals.value = await fetchAuditDisposals({})
  } catch {
    disposals.value = []
  } finally {
    disposalListLoading.value = false
  }
}

async function revokeDisposal(item: AuditDisposal) {
  try {
    await deleteAuditDisposal(item.id)
    toast('处置已撤销')
    await loadDisposals()
    await loadObjectRisk()
    loadDisposalSla()
  } catch (error: any) {
    toast(error?.message || '撤销处置失败', 'err')
  }
}

async function openObject(row: { module?: string; target?: string }) {
  if (!row?.module || !row?.target) {
    return
  }
  objectVisible.value = true
  objectLoading.value = true
  objectDetail.value = null
  try {
    objectDetail.value = await fetchAuditObjectDetail({
      module: row.module,
      target: row.target,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    })
  } catch {
    objectDetail.value = null
  } finally {
    objectLoading.value = false
  }
}

function closeObject() {
  objectVisible.value = false
  objectDetail.value = null
}

async function openReport() {
  reportVisible.value = true
  reportLoading.value = true
  report.value = null
  try {
    report.value = await fetchAuditReport(queryParams())
  } catch {
    report.value = null
  } finally {
    reportLoading.value = false
  }
}

function closeReport() {
  reportVisible.value = false
  report.value = null
}

function deltaText(value: number) {
  return value > 0 ? '+' + value : String(value)
}

async function compareArchives() {
  if (!compareLeftId.value || !compareRightId.value) {
    toast('请选择基准与对照两份归档报告', 'err')
    return
  }
  if (compareLeftId.value === compareRightId.value) {
    toast('基准与对照不能是同一份报告', 'err')
    return
  }
  compareLoading.value = true
  try {
    archiveCompare.value = await compareAuditReports(compareLeftId.value, compareRightId.value)
  } catch (error: any) {
    toast(error?.message || '归档对比失败', 'err')
  } finally {
    compareLoading.value = false
  }
}

async function openArchives() {
  archiveVisible.value = true
  archiveLoading.value = true
  try {
    archives.value = (await fetchAuditReportArchives()) || []
  } catch {
    archives.value = []
  } finally {
    archiveLoading.value = false
  }
}

function closeArchives() {
  archiveVisible.value = false
}

async function openArchive(item: AuditReportArchive) {
  archiveVisible.value = false
  reportVisible.value = true
  reportLoading.value = true
  report.value = null
  try {
    const archived = await fetchAuditReportArchive(item.id)
    report.value = {
      archiveId: archived.id,
      title: archived.title || '审计摘要报告',
      rangeLabel: archived.rangeLabel,
      generatedAt: archived.createTime,
      html: archived.html
    }
  } catch {
    report.value = null
  } finally {
    reportLoading.value = false
  }
}

function downloadReport() {
  if (!report.value?.html) {
    return
  }
  const blob = new Blob([report.value.html], { type: 'text/html;charset=UTF-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `审计摘要-${new Date().toISOString().slice(0, 10)}.html`
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 3000)
}

async function loadExportRecords() {
  recordsLoading.value = true
  try {
    exportRecords.value = (await fetchAuditExports()) || []
  } catch {
    exportRecords.value = []
  } finally {
    recordsLoading.value = false
  }
}

function openExportRecords() {
  recordsVisible.value = true
  loadExportRecords()
}

function closeExportRecords() {
  recordsVisible.value = false
}

const scopeFileLabel: Record<string, string> = {
  ALL: '',
  FAIL: '仅失败-',
  NIGHT: '仅非工作时间-'
}

async function exportLogs() {
  if (exporting.value) {
    return
  }
  exporting.value = true
  try {
    const blob = await exportAuditLogs({
      ...queryParams(),
      scope: exportScope.value,
      hour: hourFilter.value ?? undefined
    })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `审计日志-${scopeFileLabel[exportScope.value] || ''}${new Date()
      .toISOString()
      .slice(0, 10)}.csv`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 3000)
    if (recordsVisible.value) {
      await loadExportRecords()
    }
    const scopeText =
      exportScope.value === 'ALL' ? '全部' : exportScope.value === 'FAIL' ? '仅失败' : '仅非工作时间'
    toast(`导出完成：${scopeText}`)
  } catch (error: any) {
    toast(error?.message || '导出失败，请稍后重试', 'err')
  } finally {
    exporting.value = false
  }
}

async function reexport(item: any) {
  query.keyword = item.keyword || ''
  query.module = item.module || ''
  query.username = item.username || ''
  query.result = item.result || ''
  query.startDate = item.startDate || ''
  query.endDate = item.endDate || ''
  exportScope.value = item.scope === 'FAIL' || item.scope === 'NIGHT' ? item.scope : 'ALL'
  await exportLogs()
}

async function loadViews() {
  try {
    views.value = (await fetchAuditViews()) || []
  } catch {
    views.value = []
  }
}

function fillQuery(view: AuditView) {
  query.keyword = view.keyword || ''
  query.module = view.module || ''
  query.username = view.username || ''
  query.result = view.result || ''
  query.startDate = view.startDate || ''
  query.endDate = view.endDate || ''
}

function applyView() {
  const view = activeView.value
  if (!view) {
    return
  }
  fillQuery(view)
  search()
  toast(`已还原视图「${view.name}」`)
}

function openViewSave() {
  viewName.value = ''
  viewAsDefault.value = false
  viewSaveVisible.value = true
}

function closeViewSave() {
  viewSaveVisible.value = false
}

async function submitView() {
  const name = viewName.value.trim()
  if (!name) {
    toast('请填写视图名称', 'warn')
    return
  }
  viewSaving.value = true
  try {
    const saved = await saveAuditView({
      name,
      ...queryParams(),
      defaultView: viewAsDefault.value
    })
    await loadViews()
    selectedViewId.value = saved?.id || ''
    closeViewSave()
    toast(`视图「${name}」已保存`)
  } catch (error: any) {
    toast(error?.message || '视图保存失败，请稍后重试', 'err')
  } finally {
    viewSaving.value = false
  }
}

async function markViewDefault() {
  if (!selectedViewId.value) {
    return
  }
  try {
    await setDefaultAuditView(Number(selectedViewId.value))
    await loadViews()
    toast('已设为默认视图')
  } catch (error: any) {
    toast(error?.message || '设置默认视图失败', 'err')
  }
}

async function removeView() {
  const view = activeView.value
  if (!view) {
    return
  }
  try {
    await deleteAuditView(view.id)
    selectedViewId.value = ''
    await loadViews()
    toast(`视图「${view.name}」已删除`)
  } catch (error: any) {
    toast(error?.message || '删除视图失败', 'err')
  }
}

function search() {
  page.pageNum = 1
  loadAnalysis()
  loadAnomalies()
  loadLogs()
  loadObjects()
  loadObjectRisk()
  loadOperatorBaseline()
  loadCompare()
  loadAttention()
  loadDisposalSla()
}

function applyModule(name?: string) {
  if (!name) {
    return
  }
  query.module = name
  query.keyword = ''
  query.username = ''
  query.result = ''
  hourFilter.value = null
  search()
}

function applyOperator(name?: string) {
  if (!name) {
    return
  }
  query.username = name
  query.keyword = ''
  query.module = ''
  query.result = ''
  hourFilter.value = null
  search()
}

function applyHour(hour: number) {
  hourFilter.value = hourFilter.value === hour ? null : hour
  page.pageNum = 1
  loadLogs()
}

function clearHour() {
  hourFilter.value = null
  page.pageNum = 1
  loadLogs()
}

function reset() {
  query.keyword = ''
  query.module = ''
  query.username = ''
  query.result = ''
  query.startDate = ''
  query.endDate = ''
  hourFilter.value = null
  search()
}

function applyAttention(item: { action?: string; actionParam?: string; hit?: boolean }) {
  if (!item?.hit || !item.action || item.action === 'NONE') {
    return
  }
  hourFilter.value = null
  if (item.action === 'FILTER_RESULT') {
    query.result = 'FAIL'
    query.module = ''
    query.keyword = ''
    query.username = ''
  } else if (item.action === 'FILTER_DENIED') {
    query.result = 'FAIL'
    query.module = '用户授权'
    query.keyword = ''
    query.username = ''
  } else if (item.action === 'FILTER_OPERATOR') {
    query.username = item.actionParam || ''
    query.result = ''
    query.module = ''
    query.keyword = ''
  } else if (item.action === 'FILTER_KEYWORD') {
    query.keyword = item.actionParam || ''
    query.result = ''
    query.module = ''
    query.username = ''
  } else if (item.action === 'LOGIN_CHECK') {
    if (item.actionParam) {
      openLoginCheck(item.actionParam)
    }
    return
  }
  search()
}

function prev() {
  if (page.pageNum > 1) {
    page.pageNum -= 1
    loadLogs()
  }
}

function next() {
  if (page.pageNum < totalPages.value) {
    page.pageNum += 1
    loadLogs()
  }
}

onMounted(async () => {
  await loadViews()
  const defaultView = views.value.find((item) => item.defaultView)
  if (defaultView) {
    fillQuery(defaultView)
    selectedViewId.value = defaultView.id
  }
  await Promise.all([
    loadAnalysis(),
    loadAnomalies(),
    loadLogs(),
    loadObjects(),
    loadObjectRisk(),
    loadOperatorBaseline(),
    loadCompare(),
    loadAttention(),
    refreshIntegrity(),
    loadIntegrityTrend(),
    loadRules(),
    loadDisposalSla(),
    fetchAuditModules()
      .then((data) => {
        modules.value = data || []
      })
      .catch(() => undefined),
    fetchDicts(['audit_result'])
      .then((data) => {
        dicts.value = data || {}
      })
      .catch(() => undefined)
  ])
})
</script>

<style scoped>
.aw-hero {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
  background: linear-gradient(120deg, #f7f9ff 0%, #eef3fb 55%, #ffffff 100%);
  border: 1px solid #e2eaf6;
  border-radius: 12px;
  padding: 18px 22px;
  margin-bottom: 16px;
}
.aw-hero-main {
  flex: 1;
  min-width: 260px;
}
.aw-hero-main h2 {
  margin: 0 0 6px;
  font-size: 19px;
  font-weight: 600;
  color: #1c2b45;
}
.aw-hero-num {
  text-align: center;
  padding: 0 16px;
  border-left: 1px solid #dde6f3;
  border-right: 1px solid #dde6f3;
}
.aw-hero-num b {
  display: block;
  font-size: 26px;
  color: #185fa5;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}
.aw-hero-num span {
  font-size: 11.5px;
  color: #8a97a6;
}
.aw-hero-date {
  text-align: right;
  font-size: 12px;
  color: #6b7f9c;
  line-height: 1.7;
}
.aw-hero-date div:last-child {
  color: #185fa5;
  font-weight: 600;
}
.aw-sub {
  margin-left: auto;
  font-size: 11.5px;
  color: #9ca3af;
  font-weight: 400;
}
.aw-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.aw-input {
  height: 32px;
  border: 1px solid #dfe6ee;
  border-radius: 8px;
  padding: 0 12px;
  font-size: 12.5px;
  color: #374151;
  background: #fff;
  min-width: 150px;
}
.aw-input:focus {
  outline: none;
  border-color: #8fbfe3;
}
.aw-sep {
  font-size: 12px;
  color: #9ca3af;
}
.aw-views {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed #e3ebf5;
}
.aw-views-t {
  font-size: 12px;
  color: #51678a;
}
.aw-views-tip {
  font-size: 11.5px;
  color: #8b9bb5;
}
.aw-modal {
  width: min(420px, calc(100vw - 40px));
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 18px 48px rgba(15, 23, 42, 0.28);
}
.aw-modal-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid #eef2f7;
  font-size: 13px;
  font-weight: 600;
  color: #17293d;
}
.aw-modal-bd {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px 16px;
}
.aw-modal-bd .aw-input {
  width: 100%;
  box-sizing: border-box;
}
.aw-check {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #51678a;
}
.aw-modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
.aw-exp {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px dashed #eef2f7;
}
.aw-exp-main {
  flex: 1;
  min-width: 0;
}
.aw-exp-main .t1 {
  font-size: 12.5px;
  color: #1f2937;
}
.aw-exp-main .t2 {
  margin-top: 2px;
  font-size: 11.5px;
  color: #6b7280;
  word-break: break-all;
}
.aw-exp-main .t3 {
  margin-top: 2px;
  font-size: 11px;
  color: #9ca3af;
  word-break: break-all;
}
.aw-kpis {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}
.aw-kpi {
  background: #fff;
  border-radius: 10px;
  padding: 14px 16px;
  box-shadow: 0 1px 4px rgba(16, 24, 40, 0.06);
  border-left: 3px solid #3e7fc0;
}
.aw-kpi .n {
  font-size: 24px;
  font-weight: 700;
  color: #0f172a;
  font-variant-numeric: tabular-nums;
}
.aw-kpi .l {
  margin-top: 3px;
  font-size: 12.5px;
  color: #374151;
}
.aw-kpi .s {
  margin-top: 4px;
  font-size: 11px;
  color: #9ca3af;
}
.aw-kpi.green {
  border-left-color: #15a06a;
}
.aw-kpi.green .n {
  color: #0f6e56;
}
.aw-kpi.red {
  border-left-color: #c0392b;
}
.aw-kpi.red .n {
  color: #a32d2d;
}
.aw-kpi.purple {
  border-left-color: #6d45c0;
}
.aw-kpi.purple .n {
  color: #5346a8;
}
.aw-kpi.amber {
  border-left-color: #c08a2a;
}
.aw-kpi.amber .n {
  color: #b45309;
}
.aw-kpi .d {
  margin-top: 4px;
  font-size: 10.5px;
}
.aw-kpi .d.up {
  color: #a32d2d;
}
.aw-kpi .d.down {
  color: #0f6e56;
}
.aw-kpi .d.flat {
  color: #8a97a6;
}
.aw-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.aw-bars {
  display: flex;
  align-items: flex-end;
  gap: 6px;
  height: 96px;
  padding-top: 4px;
}
.aw-bars .col {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  align-items: center;
  gap: 2px;
  height: 100%;
}
.aw-bars .col em {
  font-size: 10px;
  color: #8a97a6;
  font-style: normal;
}
.aw-bars .col i {
  width: 100%;
  max-width: 18px;
  background: linear-gradient(180deg, #6fb2de, #2e7fc4);
  border-radius: 3px 3px 1px 1px;
  min-height: 2px;
}
.aw-bars .col i.fail {
  background: linear-gradient(180deg, #f0a09a, #d9534f);
}
.aw-bars .col span {
  font-size: 10px;
  color: #9ca3af;
}
.aw-bars-hour {
  height: 78px;
  gap: 3px;
}
.aw-bars-hour .col i {
  max-width: 8px;
}
.aw-bars-hour .col em {
  font-size: 9px;
}
.aw-bars-hour .col span {
  font-size: 9px;
}
.aw-res {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}
.aw-res .ok,
.aw-res .fail {
  border-radius: 10px;
  padding: 12px 14px;
  background: #f3faf6;
  border: 1px solid #d8ecdf;
}
.aw-res .fail {
  background: #fdf4f4;
  border-color: #f3dcdc;
}
.aw-res .n {
  font-size: 20px;
  font-weight: 700;
  color: #0f6e56;
  font-variant-numeric: tabular-nums;
}
.aw-res .fail .n {
  color: #a32d2d;
}
.aw-res .l {
  font-size: 11.5px;
  color: #6b7280;
  margin-top: 2px;
}
.aw-res .bar {
  margin-top: 8px;
  height: 6px;
  background: #e6efe9;
  border-radius: 4px;
  overflow: hidden;
}
.aw-res .bar i {
  display: block;
  height: 100%;
  background: #15a06a;
}
.aw-res .fail .bar {
  background: #f6e6e6;
}
.aw-res .fail .bar i {
  background: #d9534f;
}
.aw-note {
  margin-top: 10px;
  font-size: 11.5px;
  color: #8a97a6;
  line-height: 1.7;
}
.aw-integrity {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}
.aw-integrity > div {
  background: #f7fafd;
  border-radius: 8px;
  padding: 10px 12px;
}
.aw-integrity b {
  display: block;
  font-size: 20px;
  color: #0c447c;
  font-variant-numeric: tabular-nums;
}
.aw-integrity span {
  font-size: 11px;
  color: #8a97a6;
}
.aw-arc-cmp {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}
.aw-arc-cmp .aw-input {
  flex: 1;
}
.aw-arc-cmp-result {
  background: #f7fafc;
  border-radius: 8px;
  padding: 10px;
  margin-bottom: 12px;
}
.aw-arc-cmp-nums {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #22313f;
  margin-bottom: 8px;
}
.aw-arc-cmp-sec {
  margin-bottom: 6px;
}
.aw-arc-cmp-sec .t {
  font-size: 12px;
  font-weight: 600;
  color: #4b5a68;
}
.aw-arc-cmp-sec .c {
  font-size: 12px;
  color: #8a97a4;
}
.aw-sla-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}
.aw-sla-kpis {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 10px;
  margin-bottom: 10px;
}
.aw-sla-kpi {
  background: #f7fafc;
  border-radius: 8px;
  padding: 10px;
  text-align: center;
}
.aw-sla-kpi b {
  display: block;
  font-size: 20px;
  color: #22313f;
}
.aw-sla-kpi span {
  font-size: 12px;
  color: #8a97a4;
}
.aw-sla-kpi.warn b {
  color: #c45656;
}
.aw-sla-overdue {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 8px;
}
.aw-sla-od {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  background: #fdf4f4;
  border-radius: 6px;
  padding: 6px 10px;
}
.aw-sla-od .t {
  font-weight: 600;
  color: #22313f;
}
.aw-sla-od .c {
  color: #8a97a4;
}
.aw-sla-handlers {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}
.aw-sla-h {
  font-size: 12px;
  color: #4b5a68;
  background: #f2f6fa;
  border-radius: 12px;
  padding: 3px 10px;
}
.aw-rule-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
}
.aw-rule-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px dashed #eef2f6;
}
.aw-rule-main .t1 {
  font-size: 13px;
  color: #22313f;
  font-weight: 600;
}
.aw-rule-main .t2 {
  font-size: 12px;
  color: #8a97a4;
  margin-top: 2px;
}
.aw-rule-eval {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.aw-rule-hit {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  background: #f7fafc;
  border-radius: 6px;
  padding: 6px 10px;
}
.aw-rule-hit.on {
  background: #fdf4f4;
}
.aw-rule-hit .n {
  font-weight: 600;
  color: #22313f;
}
.aw-rule-hit .c {
  color: #8a97a4;
}
.aw-integrity-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}
.aw-trend {
  margin-top: 10px;
  border-top: 1px dashed #e6eef6;
  padding-top: 8px;
}
.aw-trend-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: #4b5a68;
  margin-bottom: 6px;
}
.aw-trend-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  padding: 3px 0;
}
.aw-trend-row .t {
  color: #6b7a88;
  white-space: nowrap;
}
.aw-trend-row .c {
  color: #8a97a4;
}
.aw-broken {
  margin-top: 10px;
  font-size: 12px;
  color: #a32d2d;
  background: #fdf4f4;
  border: 1px solid #f3dcdc;
  border-radius: 8px;
  padding: 8px 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}
.aw-broken-actions {
  display: flex;
  gap: 8px;
}
.aw-break {
  cursor: pointer;
}
.aw-break:hover {
  background: #f8fbff;
}
.aw-risk {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 6px;
  border-bottom: 1px dashed #eef2f7;
}
.aw-risk:last-child {
  border-bottom: none;
}
.aw-risk.clickable {
  cursor: pointer;
}
.aw-risk.clickable:hover {
  background: #f8fbff;
}
.aw-risk-ic {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  flex: none;
  background: #f2f4f8;
  color: #64748b;
}
.aw-risk-ic.red {
  background: #fdeaea;
  color: #a32d2d;
}
.aw-risk-ic.amber {
  background: #fdf3e3;
  color: #b45309;
}
.aw-risk-ic.blue {
  background: #eaf2fa;
  color: #185fa5;
}
.aw-risk-tx {
  flex: 1;
  min-width: 0;
}
.aw-risk-tx .t1 {
  font-size: 13px;
  color: #17293d;
}
.aw-risk-tx .t1 b {
  color: #c0392b;
  font-size: 15px;
}
.aw-risk-tx .t2 {
  margin-top: 3px;
  font-size: 11.5px;
  color: #8a97a6;
}
.aw-risk-go {
  font-size: 12px;
  color: #185fa5;
  flex: none;
}
.aw-kvlist {
  display: flex;
  flex-direction: column;
  gap: 11px;
}
.aw-kv {
  display: grid;
  grid-template-columns: 120px 1fr 60px;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}
.aw-kv.clickable {
  cursor: pointer;
  border-radius: 6px;
}
.aw-kv.clickable:hover {
  background: #f8fbff;
}
.aw-kv.active {
  background: #eef6ff;
}
.aw-top-filter {
  flex: none;
  font-size: 11px;
  color: #0c447c;
  border: 1px solid #cfe6f7;
  border-radius: 4px;
  padding: 1px 6px;
}
.aw-top-filter:hover {
  background: #eaf4fd;
}
.aw-bars-hour .col.clickable {
  cursor: pointer;
}
.aw-bars-hour .col.clickable:hover,
.aw-bars-hour .col.active {
  background: #eef6ff;
  border-radius: 6px;
}
.aw-hour-tag {
  margin-left: 8px;
  cursor: pointer;
}
.aw-kv .k {
  color: #4b5563;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aw-kv .b {
  height: 7px;
  background: #eef2f7;
  border-radius: 4px;
  overflow: hidden;
}
.aw-kv .b i {
  display: block;
  height: 100%;
  background: #3e7fc0;
  border-radius: 4px;
}
.aw-kv .v {
  text-align: right;
  color: #6b7280;
  font-variant-numeric: tabular-nums;
}
.aw-top {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 0;
  font-size: 12.5px;
}
.aw-top .rk {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: #f2f4f8;
  color: #64748b;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  flex: none;
}
.aw-top .rk.hot {
  background: #fdf3e3;
  color: #b45309;
  font-weight: 600;
}
.aw-top .acc {
  width: 118px;
  color: #374151;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aw-top .bar {
  flex: 1;
  height: 7px;
  background: #eef2f7;
  border-radius: 4px;
  overflow: hidden;
}
.aw-top .bar i {
  display: block;
  height: 100%;
  background: #3e7fc0;
  border-radius: 4px;
}
.aw-top .val {
  width: 52px;
  text-align: right;
  color: #6b7280;
  font-variant-numeric: tabular-nums;
}
.aw-detail {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aw-row-click {
  cursor: pointer;
}
.aw-row-click:hover {
  background: #f8fbff;
}
.aw-obj-row {
  cursor: pointer;
}
.aw-obj-row:hover {
  background: #f8fbff;
}
.aw-ork-score {
  font-size: 15px;
  color: #a32d2d;
  font-variant-numeric: tabular-nums;
}
.aw-ork-acc {
  font-size: 11.5px;
  color: #185fa5;
}
.aw-ork-advice {
  margin-top: 2px;
  font-size: 11.5px;
  color: #8a97a6;
}
.aw-ork-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin: -4px 0 10px;
}
.aw-ork-btn {
  margin-left: 6px;
  padding: 0;
  border: none;
  background: none;
  color: #185fa5;
  font-size: 12px;
  cursor: pointer;
}
.aw-ork-btn:hover {
  text-decoration: underline;
}
.aw-ork-field {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: #334155;
}
.aw-cmp {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 22px;
}
.aw-cmp-sec {
  border-bottom: 1px dashed #eef2f7;
  padding-bottom: 8px;
}
.aw-cmp-t {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 12px;
  font-weight: 600;
  color: #334155;
}
.aw-cmp-t span {
  font-size: 10.5px;
  font-weight: 400;
  color: #9ca3af;
}
.aw-cmp-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 6px;
  border-radius: 6px;
  font-size: 12px;
  color: #4b5563;
}
.aw-cmp-row:hover {
  background: #f8fbff;
}
.aw-cmp-row .nm {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aw-cmp-row .dv {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.aw-cmp-row .dv.up {
  color: #c0392b;
}
.aw-cmp-row .dv.down {
  color: #185fa5;
}
.aw-cmp-row .bs {
  font-size: 11px;
  color: #9ca3af;
}
.aw-cmp-row .pc {
  min-width: 46px;
  text-align: right;
  font-size: 11px;
  color: #8a97a6;
}
.aw-an {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 18px;
}
.aw-an-sec {
  border-bottom: 1px dashed #eef2f7;
  padding-bottom: 6px;
}
.aw-an-t {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  font-weight: 600;
  color: #334155;
  padding: 4px 0;
}
.aw-an-t span {
  font-size: 10.5px;
  font-weight: 400;
  color: #9ca3af;
}
.aw-an-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 5px 6px;
  font-size: 12px;
  color: #4b5563;
  border-radius: 6px;
  cursor: pointer;
}
.aw-an-row:hover {
  background: #f8fbff;
  color: #185fa5;
}
.aw-an-row .v {
  font-variant-numeric: tabular-nums;
  color: #6b7280;
}
.aw-drawer-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.42);
  z-index: 900;
  display: flex;
  justify-content: flex-end;
}
.aw-drawer {
  width: 460px;
  max-width: calc(100vw - 48px);
  height: 100%;
  background: #fff;
  box-shadow: -10px 0 34px rgba(0, 0, 0, 0.16);
  display: flex;
  flex-direction: column;
}
.aw-drawer-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px 12px;
  font-size: 14px;
  font-weight: 600;
  color: #17293d;
  border-bottom: 1px solid #eef2f7;
}
.aw-drawer-hd .x,
.aw-modal-hd .x {
  cursor: pointer;
  color: #6b7280;
  font-size: 16px;
  padding: 0 4px;
}
.aw-drawer-bd {
  flex: 1;
  overflow-y: auto;
  padding: 14px 20px 20px;
}
.aw-chain {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  border-radius: 8px;
  padding: 9px 12px;
  font-size: 11.5px;
  margin-bottom: 12px;
}
.aw-chain.ok {
  background: #f3faf6;
  border: 1px solid #d8ecdf;
  color: #0f6e56;
}
.aw-chain.bad {
  background: #fdf4f4;
  border: 1px solid #f3dcdc;
  color: #a32d2d;
}
.aw-chain b {
  font-size: 12.5px;
}
.aw-chain span {
  color: #6b7280;
  background: #fff;
  border-radius: 999px;
  padding: 1px 8px;
  font-size: 10.5px;
}
.aw-dl {
  display: grid;
  grid-template-columns: 76px 1fr;
  gap: 8px 12px;
  margin: 0 0 14px;
  font-size: 12.5px;
}
.aw-dl dt {
  color: #8a97a6;
}
.aw-dl dd {
  margin: 0;
  color: #1f2937;
  word-break: break-all;
}
.aw-dl .aw-dl-full {
  grid-column: 2;
  white-space: pre-wrap;
}
.aw-hash {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 10px;
}
.aw-hash > div {
  background: #f7fafd;
  border-radius: 8px;
  padding: 8px 10px;
}
.aw-hash label {
  display: block;
  font-size: 10.5px;
  color: #8a97a6;
  margin-bottom: 3px;
}
.aw-hash code {
  display: block;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11px;
  color: #0c447c;
  word-break: break-all;
}
.aw-chain-nav {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  margin-top: 14px;
}
.aw-empty {
  padding: 16px 4px;
  font-size: 12.5px;
  color: #9ca3af;
}
.aw-warn {
  color: #a32d2d;
  font-weight: 400;
}
.aw-sec-t {
  margin: 16px 0 6px;
  font-size: 12px;
  font-weight: 600;
  color: #334155;
}
.aw-kv-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 6px 4px;
  font-size: 12px;
  border-bottom: 1px dashed #eef2f7;
}
.aw-kv-row .k {
  color: #374151;
}
.aw-kv-row .v {
  color: #8a97a6;
}
.aw-tl {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 2px;
  font-size: 12px;
  border-bottom: 1px dashed #eef2f7;
}
.aw-tl .tag {
  flex: none;
}
.aw-tl-main {
  min-width: 0;
}
.aw-tl-main .t1 {
  color: #1f2937;
}
.aw-tl-main .t2 {
  margin-top: 2px;
  color: #8a97a6;
  word-break: break-all;
}
.aw-top.clickable {
  cursor: pointer;
  border-radius: 6px;
}
.aw-top.clickable:hover {
  background: #f8fbff;
}
.aw-report-mask {
  align-items: center;
  justify-content: center;
}
.aw-report {
  width: min(960px, calc(100vw - 48px));
  height: calc(100vh - 80px);
  background: #fff;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: 0 18px 48px rgba(15, 23, 42, 0.28);
}
.aw-report-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid #eef2f7;
  font-size: 13px;
  font-weight: 600;
  color: #17293d;
}
.aw-report-actions {
  display: flex;
  gap: 8px;
}
.aw-report-frame {
  flex: 1;
  width: 100%;
  border: 0;
}
@media (max-width: 1280px) {
  .aw-kpis {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .aw-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>

<style scoped>
@media (max-width: 900px) {
  .aw-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
