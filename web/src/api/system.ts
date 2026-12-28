import request from './request'

export function fetchUsers(params: Record<string, unknown>) {
  return request.get('/system/users', { params }) as Promise<any>
}

export function exportUserCsv(params: Record<string, unknown>) {
  return request.get('/system/users/export', { params, responseType: 'blob' }) as Promise<Blob>
}

export function createUser(data: Record<string, unknown>) {
  return request.post('/system/users', data) as Promise<any>
}

export function updateUser(id: number, data: Record<string, unknown>) {
  return request.put(`/system/users/${id}`, data) as Promise<any>
}

export function deleteUser(id: number) {
  return request.delete(`/system/users/${id}`) as Promise<any>
}

export function changeUserStatus(id: number, status: number) {
  return request.put(`/system/users/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function resetPassword(id: number) {
  return request.post(`/system/users/${id}/reset-password`) as Promise<any>
}

export function unlockUser(id: number, reason: string) {
  return request.put(`/system/users/${id}/unlock`, null, { params: { reason } }) as Promise<any>
}

/** 用户授权管理列表：onlyGranted=true 取已授权，否则按 status 过滤（9=待授权）。 */
export function fetchUserAuthorizations(params: Record<string, unknown>) {
  return request.get('/system/users/authorizations', { params }) as Promise<any>
}

/** 授予角色：授权事由必填，有效期 PERMANENT / ONE_YEAR / HALF_YEAR / QUARTER。 */
export function authorizeUser(id: number, data: { roleId: number; expireType?: string; reason: string }) {
  return request.post(`/system/users/${id}/authorize`, data) as Promise<any>
}

/** 回收授权：账号回到待授权状态并强制下线。 */
export function revokeUserGrant(id: number) {
  return request.delete(`/system/users/${id}/grant`) as Promise<any>
}

/** 角色授权管理：菜单授权 + 数据范围 + 敏感字段标记。 */
export function fetchRoleAuthorization(id: number) {
  return request.get(`/system/roles/${id}/authorization`) as Promise<any>
}

export function saveRoleAuthorization(
  id: number,
  data: { menuIds: number[]; dataScope: string; maskProjectAmount: number; maskPhone: number }
) {
  return request.put(`/system/roles/${id}/authorization`, data) as Promise<any>
}

/** 版本发布与备份 */
export function fetchReleaseOverview() {
  return request.get('/system/releases/overview') as Promise<any>
}

export function fetchReleaseRecords(params: Record<string, unknown>) {
  return request.get('/system/releases/records', { params }) as Promise<any>
}

export function fetchBackups() {
  return request.get('/system/releases/backups') as Promise<any[]>
}

export function publishRelease(data: { version: string; env: string; content: string }) {
  return request.post('/system/releases/records', data) as Promise<any>
}

export function rollbackRelease(version: string) {
  return request.post('/system/releases/records/rollback', null, { params: { version } }) as Promise<any>
}

export function createBackup() {
  return request.post('/system/releases/backups') as Promise<any>
}

export function restoreBackup(id: number) {
  return request.post(`/system/releases/backups/${id}/restore`) as Promise<any>
}

/** 组织机构概览：机关/部门 + 直接账号数与含下级账号数。 */
export function fetchDeptOverview() {
  return request.get('/system/depts/overview') as Promise<any[]>
}

export function createDept(data: Record<string, unknown>) {
  return request.post('/system/depts', data) as Promise<number>
}

export function updateDept(id: number, data: Record<string, unknown>) {
  return request.put(`/system/depts/${id}`, data) as Promise<any>
}

export function changeDeptStatus(id: number, status: number) {
  return request.put(`/system/depts/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function deleteDept(id: number) {
  return request.delete(`/system/depts/${id}`) as Promise<any>
}

/** 上传部门印章：文件落盘到服务端文件系统，返回相对路径。 */
export function uploadDeptSeal(id: number, file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post(`/system/depts/${id}/seal`, form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<string>
}

/** 读取部门印章图片流（需鉴权，前端以 blob 预览）。 */
export function fetchDeptSeal(id: number) {
  return request.get(`/system/depts/${id}/seal`, { responseType: 'blob' }) as Promise<Blob>
}

export function fetchDeptSealLogs(id: number) {
  return request.get(`/system/depts/${id}/seal/logs`) as Promise<Array<{
    id: number
    deptId: number
    action: string
    operatorId?: number
    operatorName?: string
    createTime: string
  }>>
}

export function deleteDeptSeal(id: number) {
  return request.delete(`/system/depts/${id}/seal`) as Promise<any>
}

export function fetchRoles(params?: Record<string, unknown>) {
  return request.get('/system/roles', { params }) as Promise<any[]>
}

export function fetchRolePage(params: Record<string, unknown>) {
  return request.get('/system/roles/page', { params }) as Promise<any>
}

export function fetchRoleMembers(id: number, params: Record<string, unknown>) {
  return request.get(`/system/roles/${id}/users`, { params }) as Promise<any>
}

export function fetchRoleCandidates(id: number, params: Record<string, unknown>) {
  return request.get(`/system/roles/${id}/candidates`, { params }) as Promise<any>
}

export function addRoleMember(id: number, userId: number) {
  return request.post(`/system/roles/${id}/users/${userId}`) as Promise<any>
}

export function batchRoleStatus(ids: number[], status: number) {
  return request.put('/system/roles/batch/status', { ids, status }) as Promise<any>
}

export function fetchRoleDetail(id: number) {
  return request.get(`/system/roles/${id}/detail`) as Promise<any>
}

export function exportRoleJson() {
  return request.get('/system/roles/export', { responseType: 'blob' }) as Promise<Blob>
}

export function importRoleJson(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/system/roles/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function batchMenuStatus(ids: number[], status: number) {
  return request.put('/system/menus/batch/status', { ids, status }) as Promise<any>
}

export function exportMenuJson() {
  return request.get('/system/menus/export', { responseType: 'blob' }) as Promise<Blob>
}

export function importMenuJson(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/system/menus/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function copyMenu(id: number) {
  return request.post(`/system/menus/${id}/copy`) as Promise<number>
}

export function fetchMenuPermAudit() {
  return request.get('/system/menus/perm-audit') as Promise<any>
}

export function batchDeleteMenus(ids: number[]) {
  return request.delete('/system/menus/batch', { data: { ids } }) as Promise<any>
}

export function fetchMenuHistory(params: Record<string, unknown>) {
  return request.get('/system/menus/history', { params }) as Promise<any>
}

export function removeRoleMember(id: number, userId: number) {
  return request.delete(`/system/roles/${id}/users/${userId}`) as Promise<any>
}

export function createRole(data: Record<string, unknown>) {
  return request.post('/system/roles', data) as Promise<number>
}

export function updateRole(id: number, data: Record<string, unknown>) {
  return request.put(`/system/roles/${id}`, data) as Promise<any>
}

export function deleteRole(id: number) {
  return request.delete(`/system/roles/${id}`) as Promise<any>
}

export function fetchRoleMenus(id: number) {
  return request.get(`/system/roles/${id}/menus`) as Promise<number[]>
}

export function saveRoleMenus(id: number, menuIds: number[]) {
  return request.put(`/system/roles/${id}/menus`, menuIds) as Promise<any>
}

export function fetchMenuTree() {
  return request.get('/system/menus') as Promise<any[]>
}

export function createMenu(data: Record<string, unknown>) {
  return request.post('/system/menus', data) as Promise<number>
}

export function updateMenu(id: number, data: Record<string, unknown>) {
  return request.put(`/system/menus/${id}`, data) as Promise<any>
}

export function deleteMenu(id: number) {
  return request.delete(`/system/menus/${id}`) as Promise<any>
}

export function fetchMenuDetail(id: number) {
  return request.get(`/system/menus/${id}/detail`) as Promise<any>
}

export function previewRoleMenus(roleId: number) {
  return request.get('/system/menus/preview', { params: { roleId } }) as Promise<any[]>
}

export function previewMenuImport(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/system/menus/import/preview', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function fetchDictTypes(keyword?: string) {
  return request.get('/system/dicts/types', { params: { keyword } }) as Promise<any[]>
}

export function createDictType(data: Record<string, unknown>) {
  return request.post('/system/dicts/types', data) as Promise<number>
}

export function updateDictType(id: number, data: Record<string, unknown>) {
  return request.put(`/system/dicts/types/${id}`, data) as Promise<any>
}

export function deleteDictType(id: number) {
  return request.delete(`/system/dicts/types/${id}`) as Promise<any>
}

export function fetchDictItems(typeCode: string, keyword?: string) {
  return request.get('/system/dicts/items', {
    params: { typeCode, keyword }
  }) as Promise<any[]>
}

export function createDictItem(data: Record<string, unknown>) {
  return request.post('/system/dicts/items', data) as Promise<number>
}

export function updateDictItem(id: number, data: Record<string, unknown>) {
  return request.put(`/system/dicts/items/${id}`, data) as Promise<any>
}

export function deleteDictItem(id: number) {
  return request.delete(`/system/dicts/items/${id}`) as Promise<any>
}

export function updateParam(id: number, paramValue: string) {
  return request.put(`/system/params/${id}`, { paramValue }) as Promise<any>
}

export function fetchParams() {
  return request.get('/system/params') as Promise<any[]>
}

export function resetParam(id: number) {
  return request.put(`/system/params/${id}/reset`) as Promise<any>
}

export function createParam(payload: Record<string, unknown>) {
  return request.post('/system/params', payload) as Promise<any>
}

export function fetchParamChanges(limit = 50) {
  return request.get('/system/params/changes', { params: { limit } }) as Promise<any[]>
}

export function fetchAuditLogs(params: Record<string, unknown>) {
  return request.get('/system/logs/audit', { params }) as Promise<any>
}

export function fetchLoginLogs(params: Record<string, unknown>) {
  return request.get('/system/logs/login', { params }) as Promise<any>
}

export function fetchAuditAnalysis(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/analysis', { params }) as Promise<any>
}

export interface AuditDeltaRow {
  name: string
  current: number
  previous: number
  delta: number
  deltaPercent?: number | null
  trend: 'NEW' | 'UP' | 'DOWN' | 'FLAT'
}

export interface AuditCompareSection {
  label: string
  newCount: number
  changedCount: number
  increases: AuditDeltaRow[]
  decreases: AuditDeltaRow[]
}

export interface AuditCompare {
  rangeLabel: string
  previousRangeLabel: string
  modules: AuditCompareSection
  operators: AuditCompareSection
  note: string
}

export function fetchAuditCompare(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/compare', { params }) as Promise<AuditCompare>
}

export interface AuditObjectRow {
  module: string
  target: string
  num: number
  operatorCount: number
  failCount: number
  firstTime?: string
  lastTime?: string
}

export interface AuditObjectList {
  rangeLabel: string
  note: string
  objects: AuditObjectRow[]
}

export interface AuditObjectEvent {
  type: string
  id?: number
  time?: string
  module?: string
  action?: string
  target?: string
  result?: string
  ip?: string
  detail?: string
}

export interface AuditObjectDetail {
  module: string
  target: string
  account?: string
  rangeLabel: string
  total: number
  successCount: number
  failCount: number
  operatorCount: number
  firstTime?: string
  lastTime?: string
  events: AuditObjectEvent[]
  note: string
}

export function fetchAuditModules() {
  return request.get('/system/audit/workbench/modules') as Promise<string[]>
}

export function fetchAuditIntegrity() {
  return request.get('/system/audit/workbench/integrity') as Promise<any>
}

export function exportAuditIntegrityBreaks() {
  return request.get('/system/audit/workbench/integrity/export', { responseType: 'blob' }) as Promise<Blob>
}

export interface AuditIntegritySnapshot {
  id: number
  total: number
  checked: number
  linkedCount: number
  brokenCount: number
  firstBrokenId?: number | null
  breakIds: number[]
  genesisOk: boolean
  limited: boolean
  status: string
  checkedAt: string
  operator: string
}

export interface AuditIntegrityTrend {
  snapshots: AuditIntegritySnapshot[]
  passCount: number
  failCount: number
  latestStatus?: string
  latestCheckedAt?: string
  worsened: boolean
  brokenDelta: number
  note: string
}

export function fetchAuditIntegrityTrend(limit = 20) {
  return request.get('/system/audit/workbench/integrity/snapshots', {
    params: { limit }
  }) as Promise<AuditIntegrityTrend>
}

export function saveAuditIntegritySnapshot() {
  return request.post('/system/audit/workbench/integrity/snapshots') as Promise<AuditIntegritySnapshot>
}

export interface AuditArchiveCompare {
  left: AuditReportArchive
  right: AuditReportArchive
  totalDelta: number
  failDelta: number
  leftFailRate: number
  rightFailRate: number
  failRateDelta: number
  modules: AuditCompareSection
  operators: AuditCompareSection
  note: string
}

export function compareAuditReports(leftId: number, rightId: number) {
  return request.get('/system/audit/workbench/reports/compare', {
    params: { leftId, rightId }
  }) as Promise<AuditArchiveCompare>
}

export function followUpAuditRule(id: number, params: { startDate?: string; endDate?: string }) {
  const search = new URLSearchParams()
  if (params.startDate) {
    search.set('startDate', params.startDate)
  }
  if (params.endDate) {
    search.set('endDate', params.endDate)
  }
  const qs = search.toString()
  return request.post(`/system/audit/workbench/rules/${id}/follow-up${qs ? '?' + qs : ''}`) as Promise<AuditDisposal>
}

export interface AuditDisposalOverdue {
  id: number
  module: string
  target: string
  objectLabel: string
  handler: string
  createTime: string
  pendingHours: number
  remark?: string
}

export interface AuditDisposalHandlerStat {
  handler: string
  total: number
  closedCount: number
  followUpCount: number
  overdueCount: number
  avgCloseHours?: number | null
}

export interface AuditDisposalSla {
  slaHours: number
  total: number
  followUpCount: number
  confirmedCount: number
  falsePositiveCount: number
  closedCount: number
  closeRate: number
  overdueCount: number
  avgCloseHours?: number | null
  oldestPendingHours?: number | null
  overdue: AuditDisposalOverdue[]
  handlers: AuditDisposalHandlerStat[]
  generatedAt: string
  note: string
}

export function fetchAuditDisposalSla(slaHours = 24) {
  return request.get('/system/audit/workbench/disposals/sla', {
    params: { slaHours }
  }) as Promise<AuditDisposalSla>
}

export interface AuditRule {
  id: number
  name: string
  metric: string
  metricLabel: string
  comparator: string
  comparatorLabel: string
  threshold: string
  enabled: boolean
  conditionText: string
  createdBy: string
  createTime: string
}

export interface AuditRuleHit {
  ruleId: number
  name: string
  metricLabel: string
  conditionText: string
  metricValue: string
  threshold: string
  hit: boolean
}

export interface AuditRuleEval {
  rangeLabel: string
  evaluatedCount: number
  hitCount: number
  hits: AuditRuleHit[]
  note: string
}

export function fetchAuditRules() {
  return request.get('/system/audit/workbench/rules') as Promise<AuditRule[]>
}

export function saveAuditRule(payload: {
  name: string
  metric: string
  comparator: string
  threshold: number
}) {
  return request.post('/system/audit/workbench/rules', payload) as Promise<AuditRule>
}

export function deleteAuditRule(id: number) {
  return request.delete(`/system/audit/workbench/rules/${id}`) as Promise<void>
}

export function evaluateAuditRules(params: { startDate?: string; endDate?: string }) {
  return request.get('/system/audit/workbench/rules/evaluate', {
    params
  }) as Promise<AuditRuleEval>
}

export function fetchAuditLogDetail(id: number) {
  return request.get(`/system/audit/workbench/log/${id}`) as Promise<any>
}

export function fetchAuditAnomalies(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/anomalies', { params }) as Promise<any>
}

export function fetchAuditLoginCheck(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/login-check', { params }) as Promise<any>
}

export function fetchAuditTimeline(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/timeline', { params }) as Promise<any>
}

export function fetchAuditReport(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/report', { params }) as Promise<any>
}

export interface AuditReportArchive {
  id: number
  title: string
  rangeLabel: string
  keyword?: string | null
  module?: string | null
  username?: string | null
  result?: string | null
  startDate?: string | null
  endDate?: string | null
  totalCount: number
  failCount: number
  generatedBy: string
  createTime?: string | null
  conditionText: string
}

export interface AuditReportArchiveDetail {
  id: number
  title: string
  rangeLabel: string
  totalCount: number
  failCount: number
  generatedBy: string
  createTime?: string | null
  conditionText: string
  html: string
}

export function fetchAuditReportArchives() {
  return request.get('/system/audit/workbench/reports') as Promise<AuditReportArchive[]>
}

export function fetchAuditReportArchive(id: number) {
  return request.get(`/system/audit/workbench/reports/${id}`) as Promise<AuditReportArchiveDetail>
}

export function fetchAuditObjects(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/objects', { params }) as Promise<AuditObjectList>
}

export function fetchAuditObjectDetail(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/object', { params }) as Promise<AuditObjectDetail>
}

export interface AuditObjectRiskRow extends AuditObjectRow {
  account?: string | null
  nightCount: number
  deniedCount: number
  failRate: number
  nightRate: number
  numRatio: number
  riskScore: number
  riskLevel: 'high' | 'medium' | 'low'
  reasons: string[]
  advice: string
  disposalStatus?: string | null
  disposalStatusLabel?: string
  disposalRemark?: string | null
  disposalHandler?: string | null
  disposalHandleTime?: string | null
}

export interface AuditObjectRiskList {
  rangeLabel: string
  candidateCount: number
  highCount: number
  mediumCount: number
  objects: AuditObjectRiskRow[]
  note: string
}

export function fetchAuditObjectRisk(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/object-risk', { params }) as Promise<AuditObjectRiskList>
}

export interface AuditBaseline {
  total: number
  operatorCount: number
  failCount: number
  failRate: number
  nightRate: number
  avgOps: number
}

export interface AuditOperatorBaseline {
  username: string
  num: number
  failCount: number
  failRate: number
  nightCount: number
  nightRate: number
  deniedCount: number
  moduleCount: number
  opsShare: number
  opsRatio: number
  topModule?: string | null
  topModuleShare: number
  topHours: string[]
  deviationScore: number
  deviationLevel: 'high' | 'medium' | 'low'
  reasons: string[]
  advice: string
}

export interface AuditOperatorBaselineList {
  rangeLabel: string
  baseline: AuditBaseline
  candidateCount: number
  highCount: number
  mediumCount: number
  operators: AuditOperatorBaseline[]
  note: string
}

export function fetchAuditOperatorBaseline(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/operator-baseline', { params }) as Promise<AuditOperatorBaselineList>
}

export interface AuditDisposal {
  id: number
  module: string
  target: string
  objectLabel: string
  status: string
  statusLabel: string
  remark?: string | null
  handler: string
  handleTime?: string | null
  createTime?: string | null
}

export function fetchAuditDisposals(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/disposals', { params }) as Promise<AuditDisposal[]>
}

export function saveAuditDisposal(data: Record<string, unknown>) {
  return request.post('/system/audit/workbench/disposals', data) as Promise<AuditDisposal>
}

export function deleteAuditDisposal(id: number) {
  return request.delete(`/system/audit/workbench/disposals/${id}`) as Promise<void>
}

export function fetchAuditAttention(params: Record<string, unknown>) {
  return request.get('/system/audit/workbench/attention', { params }) as Promise<any>
}

export function exportAuditLogs(params: Record<string, unknown>) {
  return request.get('/system/logs/audit/export', { params, responseType: 'blob' }) as Promise<Blob>
}

export function fetchAuditExports() {
  return request.get('/system/audit/workbench/exports') as Promise<any[]>
}

export interface AuditView {
  id: number
  name: string
  keyword?: string | null
  module?: string | null
  username?: string | null
  result?: string | null
  startDate?: string | null
  endDate?: string | null
  defaultView: boolean
  createBy: string
  createTime?: string | null
  updateTime?: string | null
  conditionText: string
}

export function fetchAuditViews() {
  return request.get('/system/audit/workbench/views') as Promise<AuditView[]>
}

export function saveAuditView(data: Record<string, unknown>) {
  return request.post('/system/audit/workbench/views', data) as Promise<AuditView>
}

export function deleteAuditView(id: number) {
  return request.delete(`/system/audit/workbench/views/${id}`) as Promise<void>
}

export function setDefaultAuditView(id: number) {
  return request.post(`/system/audit/workbench/views/${id}/default`) as Promise<AuditView>
}

export function fetchDict(typeCode: string) {
  return request.get(`/system/dicts/${typeCode}`) as Promise<any[]>
}

export function fetchDicts(typeCodes: string[]) {
  return request.get('/system/dicts/batch', {
    params: { codes: typeCodes.join(',') }
  }) as Promise<Record<string, any[]>>
}
