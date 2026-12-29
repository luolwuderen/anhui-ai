# Dify 工作流编排接入说明

- 版本：Dify 社区版 1.21.0（源码内置 `third-party/dify`，Git tag `1.21.0`，来自 `https://gitee.com/mirrors/dify` 镜像仓库）
- 交付日期：2026-12-17
- 适用范围：三期 M11 扩展项（不计入 V2 清单 170 项基线），流程编排界面改由 Dify 提供，本系统负责配置下发、运行透传与运行落库

## 1. 接入口径

| 层面 | 做法 | 说明 |
| --- | --- | --- |
| 编排界面 | 嵌入 Dify 应用编排页 | 新菜单「流程编排（Dify）」（`/workflow/dify`，component `workflow/dify`），iframe 加载 `dify.console.base-url + /app/{appId}/workflow` |
| 运行 | 后端透传 `POST {dify.api.base-url}/workflows/run` | 阻塞模式，入参/出参/逐节点结果原样回传，不做二次加工 |
| 落库 | 新增 `biz_workflow_dify_run` | 运行编号、Dify task/run 编号、状态、入参、出参、节点结果、耗时、token、发起人、租户 |
| 业务接入点 | 本地流程编号可挂载 | 运行请求可带 `workflowId`，记录挂到本地流程上；流程编排页「Dify 编排」按钮跳转时自动携带 |
| 配置 | `sys_param`（category `WORKFLOW`） | 参数页可改、运行时即时生效，缺失或非法值回落默认并给出降级提示 |

不把 Dify 的 Python / Next.js 源码改造成 Java 包：Dify 是 Python(Flask) + Next.js 技术栈，没有 Java 包名概念，强行改包名不可行。源码按「外部组件内置进工程」的方式落地在 `third-party/dify`，本系统集成代码放在 `cn.com.css.biz.dify`，与业务模块解耦。

## 2. 目录与命名隔离

```text
third-party/dify/                 Dify 1.21.0 源码（api / web / docker / cli …）
deploy/dify/
  .env.example                    部署参数模板（不含密钥）
  start-dify.sh                   生成 .env（随机密钥）并拉起容器；顺带注入 /dify 子路径路由
  stop-dify.sh                    停止容器（保留数据卷）
  verify-dify.sh                  容器状态 + 控制台 setup 状态 + 端口探测
  init-admin.sh                   初始化校验 + 建管理员、建工作流应用、签发 API Key（凭据写 .credentials.env）
  apply-params.sh                 把地址/应用ID/API Key/工具令牌写入 sys_param 并开开关
  seed-audit-workflow.sh          生成并发布示例工作流（开始→HTTP→代码→结束）并冒烟运行
  e2e-verify.sh                   端到端自检（容器→登录→发布→运行→落库→代理→工具）
  docker-compose.override.yaml    镜像来源、web 构建参数、nginx 子路径模板与 squid 白名单挂载
  nginx/dify-subpath.conf         /dify 路由片段（start-dify.sh 注入官方模板）
  nginx/default.conf.template     生成产物：官方模板 + /dify 路由（挂进 nginx 容器）
  ssrf/squid.conf.template        生成产物：官方 squid 模板 + 宿主机白名单（挂进 ssrf_proxy）
```

隔离口径：

| 项 | 值 |
| --- | --- |
| Compose 项目名 | `debt-audit-dify`（`--project-name`） |
| 数据库名 | `debt_audit_dify`（与业务库 `debt_audit` 分离） |
| 端口 | `EXPOSE_NGINX_PORT=8088`、`EXPOSE_NGINX_SSL_PORT=8443`（不占用 80/443） |
| 数据卷 | 由 compose 项目名自动加前缀 `debt-audit-dify_*` |

## 3. 部署步骤

1. 确认 `third-party/dify/docker/docker-compose.yaml` 存在，Docker 与 Compose v2.35+ 可用。
2. 构建自有镜像（首次必须执行，或直接用第 3 步的 `--build`）：

```bash
bash deploy/dify/build-dify.sh          # 构建 debt-audit/dify-api 与 debt-audit/dify-web
```

3. 启动：

```bash
bash deploy/dify/start-dify.sh
```

首次执行会：复制 `.env.example` 为 `.env`、用 `openssl rand` 生成 `SECRET_KEY` / `DB_PASSWORD` / `DIFY_AGENT_LOCAL_SANDBOX_AUTH_TOKEN` / `INIT_PASSWORD`，把 `.env` 同步到官方 compose 需要的 `third-party/dify/docker/.env`（覆盖段），然后以「官方 compose + 自有 override」下发。

4. 检查就绪：

```bash
bash deploy/dify/verify-dify.sh
```

5. 初始化管理员、工作流应用与 API Key：

```bash
bash deploy/dify/init-admin.sh
```

脚本先做 Dify 1.21 新增的「初始化校验」（口令取 `.env` 的 `INIT_PASSWORD`），再建管理员、登录、建工作流应用并签发 API Key。登录使用 Base64 口令 + Cookie 会话 + `X-CSRF-Token`。

凭据只写入 `deploy/dify/.credentials.env`（权限 600），终端只显示控制台地址、应用ID，**不回显 API Key 与口令**。任一步失败会给出错误码与手工兜底路径，不伪造成功。

6. 把参数写入本系统（免手工录入）：

```bash
bash deploy/dify/apply-params.sh
```

脚本从凭据文件读取地址/应用ID/API Key，写入 `sys_param`（分类 `WORKFLOW`），同时生成并写入 `dify.tool.token`，按需打开 `dify.enabled`、`dify.proxy.enabled`。只打印「已配置/空」，不回显密钥。

7. 端到端自检：

```bash
bash deploy/dify/e2e-verify.sh
```

逐项输出 `PASS/FAIL`（容器就绪、控制台登录、草稿与发布、Dify 运行、后端连通性、试运行落库、同源代理、工具接口），任一项失败不影响其余项继续执行。

8. 打开「流程编排（Dify）」菜单，页面直接嵌入 Dify 编排界面；「试运行」由后端透传并落库。

停止：`bash deploy/dify/stop-dify.sh`；清空数据：`docker compose -p debt-audit-dify down -v`。

## 4. 参数清单（V88 落库）

| 参数键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `dify.enabled` | SWITCH | false | 关闭时编排页回落本地引擎，并提示原因 |
| `dify.console.base-url` | TEXT | 空 | 浏览器访问地址，如 `http://127.0.0.1:8088`；缺失时无法嵌入 |
| `dify.api.base-url` | TEXT | 空 | 后端调用地址，如 `http://127.0.0.1:8088/v1`；未带 `/v1` 会自动补齐 |
| `dify.app.id` | TEXT | 空 | 工作流应用ID |
| `dify.api.key` | TEXT | 空 | 应用 API Key（`app-` 前缀），接口只回传「是否已配置」，不回传明文 |
| `dify.user` | TEXT | debt-audit | 调用 Dify 时传递的 user 标识 |
| `dify.timeout.seconds` | NUMBER | 120 | 单次运行等待上限，夹取 5—600 秒 |

### 4.1 同源代理与工具参数（V89 落库）

| 参数键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `dify.proxy.enabled` | SWITCH | false | 开启后编排页嵌入本站 `/dify/app/{应用ID}/workflow`，由后端转发到 Dify |
| `dify.proxy.target` | TEXT | 空 | 代理转发目标，如 `http://127.0.0.1:8088`；留空回落 `dify.console.base-url` |
| `dify.proxy.strip-prefix` | SWITCH | false | 转发时是否去掉 `/dify` 前缀；仅当 Dify Web 未按子路径构建时开启 |
| `dify.tool.token` | TEXT | 空 | Dify 自定义工具回调本系统的静态令牌；留空表示关闭工具接口（环境变量 `DIFY_TOOL_TOKEN` 可覆盖） |
| `dify.tool.token.previous` | TEXT | 空（V91 新增） | 令牌轮换窗口期内允许的上一版令牌；当前令牌与旧令牌均通过常量时间比较，轮换完成后必须清空（环境变量 `DIFY_TOOL_TOKEN_PREVIOUS` 可覆盖） |
| `dify.tool.write.enabled` | BOOL | false（V127 新增） | 写回总开关：关闭时 3 个写接口一律返回 503，仅只读工具可用；开启后工作流才能写回指标值与 AI 审核结论（环境变量 `DIFY_TOOL_WRITE_ENABLED` 可覆盖） |
| `dify.tool.operator` | TEXT | `Dify 工作流`（V127 新增） | 写回留痕的操作人名称（Dify 侧无登录用户），空值回落默认值；只进日志与审计，不写人工确认字段（环境变量 `DIFY_TOOL_OPERATOR` 可覆盖） |

### 4.2 免登录嵌入参数（V90 落库）

| 参数键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `dify.console.username` | TEXT | 空 | 同源代理自动登录 Dify 控制台用的账号；填了就不再让用户单独登录 Dify |
| `dify.console.password` | TEXT | 空 | 对应的口令，只给后端会话组件使用，接口不回传明文、日志不打印 |

两个都填才生效；留空时退回「iframe 内自行登录 Dify」的行为。`apply-params.sh` 会自动从 `deploy/dify/.credentials.env` 写入这两项。

### 4.3 环境变量覆盖与限流配置（V91 生产化）

所有 `dify.*` 配置键都支持由 Spring 环境变量覆盖（大写、`.`/`-` 转 `_`），部署密钥建议走 K8s Secret 或密钥管理系统，而不是写库：

| 环境变量 | 对应配置 | 说明 |
| --- | --- | --- |
| `DIFY_TOOL_TOKEN` | `dify.tool.token` | 当前工具令牌；非空时优先于 `sys_param` |
| `DIFY_TOOL_TOKEN_PREVIOUS` | `dify.tool.token.previous` | 轮换窗口期旧令牌；非空时优先于库值 |
| `DIFY_TOOL_RATE_LIMIT_PER_MINUTE` | `dify.tool.rate-limit-per-minute` | 工具接口按来源 IP 的固定窗口限流，默认 `600`；设为 `0` 或负数关闭。该值只从环境变量 / `application*.yml` 读取，不在 `sys_param` |

环境变量为空字符串（如 Secret 键存在但留空）时视为未设置，自动回落 `sys_param`，便于在同一份清单里保留占位键。注意：一旦环境变量非空，参数页对同名键的修改不会再生效，轮换时需同步更新 Secret 并重建 / 滚动重启 Pod。

## 5. 后端交付

迁移：`V88__dify_workflow.sql`、`V89__dify_proxy_tools.sql`、`V90__dify_console_session.sql`、`V91__dify_tool_token_rotation.sql`（均幂等；V91 仅新增 `dify.tool.token.previous` 参数）

- 建表 `biz_workflow_dify_run`（唯一键 `tenant_id + run_no`，索引按流程/应用/租户）
- 7 项 `dify.*` 参数（`INSERT IGNORE`）
- 参数分类字典 `param_category=WORKFLOW`
- 菜单 `id=19310`「流程编排（Dify）」（按 `path` 判重，授权系统管理员角色）
- V89：4 项代理/工具参数、`workflow_node_type=dify` 字典项

代码（`cn.com.css.biz`）：

| 类 | 职责 |
| --- | --- |
| `dify/DifyConfig` | 配置值对象：`configured()`、`apiRoot()`（补 `/v1`）、`embedUrl()`（代理开启时返回同源相对路径）、`proxyRoot()`、`toolEnabled()`、`acceptedToolTokens()`（当前 + 轮换期旧令牌，去空去重） |
| `dify/DifyConfigProvider` | 运行时读取 `sys_param`，同名环境变量 / Spring 属性非空时优先；缺失/非法回落默认并告警，不阻断页面 |
| `dify/DifyToolAccessFilter` | 仅作用于 `/api/dify/tools/**`：按直连来源 IP 固定窗口限流（默认 600 次/分钟，可由 `DIFY_TOOL_RATE_LIMIT_PER_MINUTE` 调整），请求结束写 `Dify工具接口` 审计（含 401/429/503、耗时、`reason=RATE_LIMITED` 与来源 IP） |
| `dify/DifyWorkflowClient` | JDK `HttpClient` 调 `POST /v1/workflows/run`、`GET /v1/parameters`；区分 401/403、404、非 2xx、超时、不可达 |
| `dify/DifyConsoleProxyController` | `/dify/**` 同源反向代理：路径/查询串/Cookie 透传、逐块 flush（兼容 SSE）、剥离 `X-Frame-Options` 与 `Set-Cookie Domain`、Location 改写同源、未就绪返回 502 |
| `dify/DifyToolController` | `/api/dify/tools/**` 16 个只读工具 + `openapi.json`，`X-Dify-Tool-Token`/Bearer 令牌鉴权 |
| `workflow/node/DifyWorkflowNodeHandler` | 节点类型 `dify`：输入模板占位符替换、固定字段透传、未配置降级、运行失败抛出 |
| `service/DifyWorkflowService` + `impl` | 配置视图、连通性探测、试运行（先落 RUNNING 再按响应更新）、运行列表与详情 |
| `controller/DifyWorkflowController` | `/api/dify/**` 五个接口 |

接口（写接口带审计 `@AuditLog(module="工作流编排")`）：

| 方法 | 路径 | 权限点 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/dify/config` | `workflow:design` | 配置视图：`ready`、`embedUrl`、`notice` |
| POST | `/api/dify/connectivity` | `workflow:design` | 调 Dify `parameters` 验证地址与密钥 |
| POST | `/api/dify/runs` | `workflow:run` | 试运行并落库（写审计） |
| GET | `/api/dify/runs?workflowId=&limit=` | `workflow:run` | 运行记录，按流程过滤，最多 200 条 |
| GET | `/api/dify/runs/{id}` | `workflow:run` | 运行详情（出参 + 逐节点结果） |

失败语义：未配置直接提示缺哪个参数、不发请求；Dify 返回 401/403 提示「密钥无效」；超时提示调 `dify.timeout.seconds`；失败记录状态落 `FAILED` 并保存错误信息，不返回伪造结果。

工具接口（免登录，令牌鉴权；`/dify/**` 与 `/api/dify/tools/**` 已在 `SecurityConfig` 放行）：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/dify/tools/openapi.json` | 可直接被 Dify「自定义工具」导入的 OpenAPI 3 描述（`servers` 取当前访问地址，**20 个工具**，版本 1.5.0） |
| GET | `/api/dify/tools/projects?keyword=&page=&size=` | 项目查询，返回分页项目基础信息 |
| GET | `/api/dify/tools/projects/{projectId}` | 项目详情：基本信息、投资/申报金额、建设情况与附件数 |
| GET | `/api/dify/tools/projects/{projectId}/archive` | 项目档案明细：审批、收入、申报、档案记录、附件清单（超 200 条截断并标记） |
| GET | `/api/dify/tools/project-archive?projectId=` | 项目档案明细的查询参数版：Dify 首个节点可直接在 PARAMS 里动态传 `projectId`，无需改 URL 路径 |
| GET | `/api/dify/tools/projects/{projectId}/materials` | 项目申报材料清单：必传/已上传标记、是否补齐 |
| GET | `/api/dify/tools/projects/{projectId}/indicators` | 项目指标值与缺失原因，最多 200 条 |
| GET | `/api/dify/tools/projects/{projectId}/parsed-files` | 项目资料库解析文本摘要与解析任务状态 |
| GET | `/api/dify/tools/rules?keyword=&status=` | 规则目录（分组平铺）：编码、分级、分析类型、版本、状态 |
| GET | `/api/dify/tools/rules/{ruleId}` | 规则详情：表达式、提示词、用例数、印章/OCR 条目数 |
| GET | `/api/dify/tools/indicators?keyword=&category=` | 指标定义：口径、抽取方式、来源文档、启停状态 |
| GET | `/api/dify/tools/indicators/{indicatorId}` | 指标详情：抽取/切分方式、字段名、来源文档与提示词 |
| GET | `/api/dify/tools/tasks?keyword=&publishStatus=&page=&size=` | 任务清单分页：批次、发布/执行状态、项目数 |
| GET | `/api/dify/tools/tasks/{taskId}` | 任务详情：基础信息与分配项目编号（超 200 条截断） |
| GET | `/api/dify/tools/task-runs/{runId}` | 执行轮次明细：轮次统计与各项目执行、风险、复核状态 |
| GET | `/api/dify/tools/reviews/projects/{runProjectId}` | 复核明细：审核项结论、依据、定位与人工确认状态 |
| GET | `/api/dify/tools/reports/{reportId}?contentChars=` | 报告详情：结论、审核项与正文摘要（正文截断，不含 PDF） |
| GET | `/api/dify/tools/kb/search?query=&libId=&topK=` | 知识库混合检索，`topK` 夹取 1—20 |
| POST | `/api/dify/tools/projects/{projectId}/indicator-values` | 指标值写回：按「项目 + 指标编码」覆盖最新一条，人工修正值跳过；需开启 `dify.tool.write.enabled` |
| POST | `/api/dify/tools/reviews/projects/{runProjectId}/items/{itemId}/conclusion` | 单条审核项 AI 结论写回：只写结论/依据/提示/定位/风险等级，不碰人工确认字段 |
| POST | `/api/dify/tools/reviews/projects/{runProjectId}/conclusions` | 批量审核结论写回：同一复核项目多条审核项，项目已复核完成时拒绝 |
| ALL | `/dify/**` | 编排页同源代理 |

工具接口未配置 `dify.tool.token`（且 `DIFY_TOOL_TOKEN` 为空）返回 503；缺少令牌返回 401 `缺少工具令牌`，令牌不符返回 401 `工具令牌无效`；超过来源 IP 限流返回 429。令牌比较使用 `MessageDigest.isEqual` 常量时间比较，接受当前令牌与轮换期旧令牌；只读接口不修改业务数据、不返回令牌明文；写回接口在令牌校验之后再校验 `dify.tool.write.enabled`，未开启返回 503，参数错误 400、对象不存在 404。每次工具调用（含失败与限流）由 `DifyToolAccessFilter` 写审计。

写回边界（V127）：指标值按「项目 + 指标编码」覆盖最新一条，`corrected=1` 且已有值的人工修正值不会被覆盖；审核结论只写 `conclusion/basis/hint/summary/locationFile/locationField/riskLevel`，`confirm_*` 与 `review_status` 只能由复核页写入，项目已 `DONE` 时拒绝。因此写回不会替代人工复核，也不会推进省地流转。

## 6. 前端交付

- 新页面 `web/src/views/workflow/dify.vue`：顶部状态与操作（刷新编排页、连通性检测、新窗口打开、试运行、运行记录），主体为 Dify 编排 iframe；未就绪时展示三步接入指引（部署脚本、四个参数、打开开关）而不是白屏。
- 试运行抽屉：JSON 入参 → 后端透传 → 展示状态、耗时、token、输出与逐节点结果；运行记录表可查历史并展开节点明细。
- `web/src/api/dify.ts`：类型与接口；运行请求前端等待上限放宽到 5 分钟（后端 `dify.timeout.seconds` 仍生效）。
- 旧编排页 `design.vue` 增加「Dify 编排」入口（列表页与流程详情各一处），跳转携带 `workflowId`，运行记录因此可挂到本地流程。
- iframe 依赖 Dify Nginx 未设置 `X-Frame-Options`（1.21.0 默认未设置），若现场反代追加了该头，可用「新窗口打开」作为兜底。
- 开启同源代理后，页面顶部显示「同源代理」标记，嵌入地址改为 `/dify/app/{应用ID}/workflow`；未就绪指引增加代理参数与子路径构建说明。
- 画布节点库新增「外部编排」分组（`dify`），检查器提供「输入模板（JSON）」编辑框，说明占位符与产出键。

## 7. 验证记录（2026-12-17）

已验证：

- 迁移：本地库 Flyway 执行到 V88，`biz_workflow_dify_run` 建表成功（0 行），7 项参数与菜单 `19310` 均在库。
- 接口注册与鉴权：未登录 `GET /api/dify/config` 返回 401；登录后返回配置视图
  `{"enabled":false,...,"ready":false,"notice":"未启用 Dify 编排（dify.enabled=false），流程编排仍使用本地引擎"}`。
- 降级：`POST /api/dify/connectivity` 返回 `ok=false`「未配置 Dify：请在「系统管理 / 参数配置」填写 API 地址、应用ID 与密钥」；`POST /api/dify/runs` 返回业务错误并指明缺失参数 `dify.api.base-url、dify.app.id、dify.api.key`（未发起外部调用）。
- 运行记录查询：`GET /api/dify/runs?limit=5` 返回空列表（表结构与租户过滤正常）。
- 单元测试：后端新增 11 例（`DifyConfigTest` 3、`DifyWorkflowClientTest` 3、`DifyWorkflowServiceImplTest` 5）全部通过，覆盖地址规整、嵌入地址、鉴权头与请求体、401 归类、成功落库、失败落 FAILED、未配置拒绝、密钥掩码；前端新增 `dify.spec.ts` 3 例（未就绪指引、就绪嵌入、运行记录渲染）通过，前端全量 46 个测试文件 323 例通过，`type-check` 与 `build` 通过。

未完成（如实标注）：

- 本机未把 Dify 容器整体拉起：`langgenius/dify-api:1.21.0`、`langgenius/dify-web:1.21.0` 已通过镜像站（`docker.m.daocloud.io`，`--platform linux/arm64`）拉取成功，但 `dify-plugin-daemon`、`dify-sandbox:0.2.15`、`postgres:15-alpine` 等剩余镜像在当前网络下下载未完成（长时间停在首层），因此未执行 `compose up`，也未做「Dify 真实运行 + 本系统落库」的端到端联调。
- 因此以下项目只有代码与脚本、没有现场实测：Dify 管理员初始化脚本、工作流应用与 API Key 自动签发、iframe 嵌入的真实渲染、真实工作流的运行落库。
- 现场联调前置条件：可用的镜像仓库（或预置离线镜像）、≥8GB 可用内存（api + worker + web + db + redis + sandbox + plugin_daemon + nginx + weaviate）、可访问 Dify 插件市场（模型类节点需要 provider 插件）。

## 8. 运维要点

- 启动顺序：Dify 先于业务页面使用；业务后端不依赖 Dify 启动，未配置时编排页自动降级。
- 日志：`docker logs -f debt-audit-dify-api-1`、`debt-audit-dify-worker-1`、`debt-audit-dify-plugin_daemon-1`。
- 备份：Dify 侧 `volumes/app/storage` 与 `db_postgres` 数据卷；本系统侧 `biz_workflow_dify_run` 只存运行结果，Dify 库丢失不影响历史记录可读性。
- 升级：替换 `third-party/dify` 版本后需同步 `docker/.env.example` 与新版本参数差异，升级前先备份 Dify 库。

## 9. 与本地引擎的关系

本地图形/步骤编排引擎（`WorkflowController`、`WorkflowCanvas`、步骤编排与版本快照）保留不动：

- 任务触发的自动化流程仍走本地引擎（`biz_workflow` + `task_workflow_trigger`），不因 Dify 接入改变既有运行链路。
- Dify 用于需要可视化复杂编排、人工在 Dify 中调试的场景；两者的运行记录分别落在 `biz_workflow_run` 与 `biz_workflow_dify_run`，互不覆盖。
- 后续如需「任务触发 → Dify 运行」，可复用 `DifyWorkflowService.run(workflowId, inputs)` 在触发器中接入，无需改动 Dify 侧。
- 本地流程也可把 Dify 应用当作一个节点（`dify`）调用：节点读取全局 `dify.app.id`，输入模板用 `{{key}}` 引用上游入参，输出写入 `difyOutput` / `difyRunId` / `difyStatus`；未配置时降级输出说明并按 SKIP 继续，运行失败按节点失败策略处理。

## 10. 源码构建与镜像命名

口径：编排界面与 API **不再使用官方 `langgenius/dify-*` 镜像**，由工程内置源码 `third-party/dify` 在工程内构建出 `debt-audit/dify-api`、`debt-audit/dify-web`，随本项目 compose 部署。

### 10.1 构建入口

```bash
bash deploy/dify/build-dify.sh              # 构建 api + web
bash deploy/dify/build-dify.sh web          # 只构建前端（Next.js）
bash deploy/dify/build-dify.sh api          # 只构建后端（Flask + Celery 共用镜像）
bash deploy/dify/build-dify.sh --list       # 只打印构建计划，不执行
bash deploy/dify/build-dify.sh api --no-cache
```

构建上下文为 `third-party/dify`（仓库根），Dockerfile 分别 `api/Dockerfile`、`web/Dockerfile`；`api/Dockerfile.dockerignore`、`web/Dockerfile.dockerignore` 已在源码内，构建包体不会带上 `web/node_modules` 等无关目录。脚本不使用 `|| true` 吞错，构建失败即以非 0 退出并保留 Docker 原始报错。

### 10.2 镜像与 compose 对接

新增 `deploy/dify/docker-compose.override.yaml`，只覆盖镜像来源与 build 段，不改动官方 compose 本体：

| compose 服务 | 镜像 | build |
| --- | --- | --- |
| `api`、`api_websocket`、`worker`、`worker_beat`、`worker_external_agents`、`worker_knowledge_fs_upgrade` | `${DIFY_API_IMAGE:-debt-audit/dify-api:1.21.0}` | `context: ../../../third-party/dify`，`dockerfile: api/Dockerfile` |
| `web` | `${DIFY_WEB_IMAGE:-debt-audit/dify-web:1.21.0}` | `context: ../../../third-party/dify`，`dockerfile: web/Dockerfile` |

要点：

- 构建上下文相对路径以**官方 compose 文件所在目录** `third-party/dify/docker` 解析，因此写 `../../../third-party/dify`（已用 `docker compose config` 校验解析结果落在工程内的 `third-party/dify`）。
- 未启用 profile 的可选 worker（`api_websocket`、`worker_external_agents`、`worker_knowledge_fs_upgrade`）只做镜像名对齐，默认不会被拉起。
- `start-dify.sh` 已固定使用 `-f docker-compose.yaml -f docker-compose.override.yaml`；本地没有镜像时 `up` 会按 build 段构建，`--build` 则先强制重建。
- 官方 compose 的服务级 `env_file` 引用 `third-party/dify/docker/.env`，`start-dify.sh` 会以 `deploy/dify/.env` 为唯一来源生成该文件（模板 + 覆盖段），避免两处配置漂移。

### 10.3 构建参数与国内源

对内置源码只做了 3 处**最小且默认等价上游**的改动，用于在受限网络下加速构建：

| 文件 | 改动 | 默认值（等于上游官方源） |
| --- | --- | --- |
| `third-party/dify/api/Dockerfile` | `ARG APT_MIRROR` + `sed` debian 源（放在 `base` 阶段，`packages` 与 `production` 共享），接管原来被注释的阿里云一行 | `deb.debian.org` |
| `third-party/dify/api/Dockerfile` | `ARG UV_DEFAULT_INDEX`（`uv sync` 前声明，uv 直接读该环境变量） | `https://pypi.org/simple` |
| `third-party/dify/web/Dockerfile` | `ARG NPM_REGISTRY` → `npm config set registry`（写用户级 `.npmrc`）与 `COREPACK_NPM_REGISTRY`，接管原来被注释的淘宝源 | `https://registry.npmjs.org` |

实测注意：pnpm **不读取** `npm_config_registry` 环境变量（`pnpm config get registry` 仍返回 npmjs），必须写成用户级 `.npmrc` 才对 `pnpm install` 生效；corepack 取 pnpm 本体走 `COREPACK_NPM_REGISTRY`。

基础镜像（`python:3.13-slim-bookworm`、`node:24.24.0-alpine`）由脚本先经镜像站拉取并重命名（`DIFY_BASE_IMAGE_MIRROR`，默认 `docker.m.daocloud.io`），避免 Dockerfile 里的 `FROM` 直接访问 docker.io 认证超时。

对应开关（`deploy/dify/.env` 或环境变量）：`DIFY_BUILD_UV_INDEX`、`DIFY_BUILD_NPM_REGISTRY`、`DIFY_BUILD_APT_MIRROR`、`DIFY_BASE_IMAGE_MIRROR`、`DIFY_BUILD_PLATFORM`（留空用宿主机架构）、`DIFY_WEB_BASE_PATH`（子路径部署时传给 `NEXT_PUBLIC_BASE_PATH`）。

### 10.4 现场部署与 K8s

- 现场有无外网均可：内网环境下把 `debt-audit/dify-api:1.21.0`、`debt-audit/dify-web:1.21.0` 推到现场镜像仓库，再用 `DIFY_API_IMAGE` / `DIFY_WEB_IMAGE` 指向仓库地址，`build` 段即不再触发。
- K8s 侧沿用同一镜像名：`api`、`worker`、`worker-beat` 三类工作负载用 `debt-audit/dify-api`，仅以 `MODE`（api / worker）与启动命令区分；`web` 用 `debt-audit/dify-web`。镜像内容与 compose 完全一致，参数仍走环境变量与 `dify.*` 配置项。
- 仍需单独提供的上游组件镜像（非本次由 `api`/`web` 源码产出）：`langgenius/dify-plugin-daemon`、`langgenius/dify-sandbox`、`langgenius/dify-agent-backend`、`langgenius/dify-agent-local-sandbox`，以及 `postgres`、`redis`、`nginx`、`weaviate`、`busybox`、`squid`。其中 `dify-agent-backend`、`dify-agent-local-sandbox` 的源码也在 `third-party/dify`（`dify-agent/Dockerfile`、`dify-agent-runtime/docker/Dockerfile`），如需完全离线自建，可后续把这两个 target 接入 `build-dify.sh`。

### 10.5 本机实测状态（2026-12-18）

| 镜像 | 状态 | 说明 |
| --- | --- | --- |
| `debt-audit/dify-web:1.21.0` | **已由源码构建**（666MB） | 构建参数 `NEXT_PUBLIC_BASE_PATH=/dify`，联调实际使用该镜像 |
| `debt-audit/dify-api:1.21.0` | 未构建成功 | apt / uv 依赖源超时、Docker VM 内存不足；联调期间 `.env` 临时指向同版本 `langgenius/dify-api:1.21.0`，构建成功后改回同名即可，compose 与脚本无需改动 |

构建 web 时若出现 `exit 137 / cannot allocate memory`，是 Docker 虚拟机内存不足（本机默认约 8GB、`pnpm build` 需要更多），把 Docker Desktop 内存调到 12GB 后可成功；宿主机内存不足时优先加内存而不是反复重试。

## 11. 双向工具接入

### 11.1 Dify → 本系统（自定义工具）

1. 生成强随机令牌（`openssl rand -hex 32`）：本地 / Compose 部署可由 `apply-params.sh` 自动生成并写入 `sys_param` 与 `deploy/dify/.credentials.env`；K8s / 生产优先写入 Secret 键 `dify-tool-token`（或 `DIFY_TOOL_TOKEN` 环境变量）。
2. Dify 侧不要把令牌明文写进 HTTP 节点：在应用「环境变量」中建立**密钥型**变量 `DIFY_TOOL_TOKEN`，节点请求头引用 `{{#env.DIFY_TOOL_TOKEN#}}`；自定义工具则在工具鉴权配置中填写同一令牌。两个种子脚本（`seed-s1-audit-workflow.py`、`seed-audit-workflow.sh`）已自动创建 / 更新该变量并使用引用头。
3. Dify 控制台「工具 / 自定义工具 / 创建」粘贴 `https://<本系统域名>/api/dify/tools/openapi.json`，鉴权方式选 API Key、Header 名 `X-Dify-Tool-Token`。
4. 导入后得到项目、指标、规则、材料、知识库等 7 个工具，可在工作流节点中直接引用。

数据范围为当前租户（无登录态时回落默认租户 `1`），只读；令牌轮换步骤见本文 11.6 节。

### 11.2 本系统 → Dify（本地节点）

画布「外部编排 / Dify 工作流」节点：

- 输入模板示例：`{"projectId":"{{projectId}}","query":"{{query}}"}`；留空则透传 `projectId/projectCode/projectName/text/content/query/question`，正文截断到 4000 字。
- 产出：`difyOutput`（Dify 出参对象）、`difyRunId`（Dify 运行 ID）、`difyRunNo`（本系统运行编号）、`difyStatus`、`difyElapsedMs`。
- 未配置 Dify：输出 `degraded=true`、`difyStatus=UNCONFIGURED` 与原因，不发起调用；默认策略 `SKIP`。
- 运行未成功：抛业务异常（含 Dify 失败原因），交由节点失败策略处理，不伪造成功。

### 11.3 同源代理的部署要求（已落地）

Java 侧只做透明转发；Dify 侧必须按子路径部署，否则页面静态资源会 404。本仓库已把下列要求固化为脚本与配置，不再依赖现场手工改：

| 环节 | 落地方式 |
| --- | --- |
| Dify Web 构建 | `deploy/dify/.env` 的 `DIFY_WEB_BASE_PATH=/dify` → override 的 `build.args.NEXT_PUBLIC_BASE_PATH`，产出 `debt-audit/dify-web:1.21.0`（页面与 `/_next` 静态资源都在 `/dify` 下） |
| Nginx 子路径路由 | `deploy/dify/nginx/dify-subpath.conf` 片段（`/dify/console/api`、`/dify/api`、`/dify/v1`、`/dify/files`、`/dify/e/` 去前缀转 `api:5001`/`plugin_daemon:5002`；`/dify/` 保留前缀转 `web:3000`），由 `start-dify.sh` 注入官方 `default.conf.template` 后挂进容器，不改 `third-party` 源文件 |
| 控制台接口前缀 | `.env` 的 `CONSOLE_API_URL=/dify`，浏览器把控制台接口打到 `/dify/console/api` |
| iframe 允许嵌入 | `.env` 的 `ALLOW_EMBED=true`（Dify Web 默认 `X-Frame-Options: DENY`）；本系统 `SecurityConfig` 放开为 `SAMEORIGIN` |
| 本系统参数 | `dify.proxy.enabled=true`、`dify.proxy.target=http://127.0.0.1:8088`、`dify.proxy.strip-prefix=false`（由 `apply-params.sh` 写入） |

注意：`rewrite ... break` 必须写在 `set $api_upstream` **之后**，否则 nginx 报 `invalid URL prefix in "http://"`。改动 nginx 模板后需重建/重启 nginx 容器（entrypoint 才会重新 envsubst 生成 `default.conf`）。

若现场无法按子路径重建 Dify Web，保持 `dify.proxy.enabled=false`，继续用「新窗口打开」或直连控制台地址，功能不受影响。

### 11.4 免登录嵌入（V90）

目标：用户只登录本系统，进入「流程编排（Dify）」即可直接编辑，**不再出现 Dify 登录页**。Dify 社区版没有面向第三方的 OAuth/SSO，因此由后端代理层持有会话：

```text
浏览器 --/dify/**--> 本系统代理 --Cookie: access_token/refresh_token/csrf_token--> Dify
```

实现要点（`cn.com.css.biz.dify.DifyConsoleSession` + `DifyConsoleProxyController`）：

| 环节 | 做法 |
| --- | --- |
| 建立会话 | 用 `dify.console.username/password` 调 `POST /console/api/login`（口令 Base64，Dify 1.21 要求），从 `Set-Cookie` 取出三个令牌并缓存，有效期取 JWT `exp`（减 2 分钟余量） |
| 注入会话 | 转发前把浏览器 Cookie 里的同名会话项剔除，拼接缓存的 `access_token/refresh_token/csrf_token`；浏览器没带 `X-CSRF-Token` 时用缓存值补齐，满足 Dify 的 CSRF 校验 |
| 回写 Cookie | 上游 `Set-Cookie` 里的会话项不直接透传，统一由后端回写（`access_token`/`refresh_token` 为 HttpOnly，`csrf_token` 可被前端读取），保证浏览器读到值与注入值一致 |
| 令牌轮换 | 上游刷新令牌时同步进缓存；上游返回 401 且请求是 GET/HEAD 时自动重登并重试一次，页面不会跳回登录页 |
| 降级 | 未配置账号或登录失败 → 只记 warn 日志、不注入，退回手动登录，页面本身仍可用 |

注意：口令以明文存 `sys_param`（与 `dify.api.key` 同策略），需靠「参数配置」菜单的权限点控制可见范围；Dify 侧关闭该账号不会导致本系统报错，只是回落到需要手动登录。后端若容器化部署，`dify.console.base-url` 要填容器内可达的 Dify 地址。

界面收敛：Dify 自带的账号入口（侧边栏头像与「账户 / 偏好设置 / 外观 / 登出」菜单）对使用者没有意义，`web/src/views/workflow/dify.vue` 在 iframe 加载后通过同源 DOM 隐藏账号按钮与「登出」项，并用 `MutationObserver` 兜住客户端重渲染；离开页面时断开观察。

另外，Dify 编排页自带一层应用侧栏（「工作室 / 编排 / 访问入口 / 日志 / 监测」）。本系统已有自己的二级菜单，两层导航叠在一起不像一个页面，因此一并隐藏：定位到含「访问入口」（或同时含「日志」「监测」）的 `nav`，连续上溯 4 层父节点后整块隐藏，画布随即铺满内容区，只保留画布自身的节点工具栏。这样「工作流配置 → 流程编排（Dify）」就是真正的二级页面嵌入，而不是页面里再套一个应用外壳。

高度与沉浸模式：嵌入卡片用 `flex: 1 1 auto` 自适应剩余空间（不再写死 `calc(100vh - 200px)`）；标题条上的「沉浸模式」按钮收起本系统标题条与提示条，画布独占内容区，右上角浮出「退出沉浸模式（Esc）」，选择记在 `localStorage`（`dify.immersive`），刷新后保持，Dify 未就绪时自动回退到带标题条的形态。

定位方式踩过的坑：服务端渲染的隐藏文本是英文 `Account`，但客户端在中文界面下渲染为「系统管理员 账户」，按英文精确匹配会漏掉（表现为「菜单还在」）。现在的判定是「`button[title]` 内 `span.sr-only` 文本以 `账户` 或 `Account` 结尾」，同时兼容中英文。

多人隔离的边界：当前所有使用者共用同一个 Dify 工作区（后端注入的是同一个控制台账号）。若要「每个业务用户对应一个 Dify 账号/工作区」，需要按用户建立并缓存各自的 Dify 会话（`dify.console.*` 改为用户映射表），属于后续增强，不是本次范围。

### 11.5 工作流回调本系统（HTTP 节点 / 自定义工具）

Dify 的出站请求默认走内置 `ssrf_proxy`（squid），官方模板只放行插件市场 `*.marketplace.dify.ai`，**任何私网地址都会被 403**，导致工作流里的 HTTP 节点、自定义工具调不到本系统后端。部署侧的处理：

| 环节 | 做法 |
| --- | --- |
| 放行规则 | `start-dify.sh` 在官方 `ssrf_proxy/squid.conf.template` 的 `http_access deny to_private_networks` 之前插入 `acl dify_backend_hosts dstdomain ${DIFY_SSRF_ALLOW_HOSTS}` 与 `http_access allow dify_backend_hosts`，生成 `deploy/dify/ssrf/squid.conf.template` 由 override 挂载 |
| 默认白名单 | `DIFY_SSRF_ALLOW_HOSTS=host.docker.internal`（Docker Desktop 下宿主机别名）；Linux 可改成网关 IP 或后端服务名 |
| 验证 | 容器内 `curl -x http://ssrf_proxy:3128 http://host.docker.internal:8080/api/dify/tools/projects` 应返回 401（未带令牌）而不是 403 |
| 节点填法 | HTTP 节点：`GET`、URL 指向 `/api/dify/tools/projects`，请求头使用密钥环境变量引用 `X-Dify-Tool-Token: {{#env.DIFY_TOOL_TOKEN#}}`（不要粘贴明文令牌）；自定义工具：直接导入 `/api/dify/tools/openapi.json`，鉴权头填同一令牌 |

示例流程由 `bash deploy/dify/seed-audit-workflow.sh` 生成并发布：**开始（query）→ HTTP 请求（项目清单）→ 代码执行（解析 + 规则汇总）→ 结束**，不依赖模型供应商，装好即可运行；工具地址可用 `WORKFLOW_TOOL_URL` 覆盖。S1 业务审核流由 `deploy/dify/seed-s1-audit-workflow.py deploy|run` 管理。

### 11.6 生产化加固：令牌轮换、限流审计与网络隔离（V91）

方案一「专用服务凭证 + 网络隔离 + Dify 密钥托管 + 轮换 + 审计 / 限流」已落到代码与部署清单：

**1）令牌托管与优先级**

- 后端：`DIFY_TOOL_TOKEN` / `DIFY_TOOL_TOKEN_PREVIOUS` 环境变量优先于 `sys_param`；K8s 清单从 `debt-audit-secret` 的 `dify-tool-token`、`dify-tool-token-previous` 键注入（`optional: true`，空值回落数据库）。
- Dify：令牌只存于应用的密钥型环境变量 `DIFY_TOOL_TOKEN`（Dify 加密存储），HTTP 节点与导出的 DSL 中只有 `{{#env.DIFY_TOOL_TOKEN#}}` 选择器。实测默认导出（`include_secret=false`）中该变量 `value` 为空；**`include_secret=true` 的导出会包含明文密钥，禁止外发或提交**。

**2）轮换步骤（零停机窗口）**

- K8s / 环境变量方式：
  1. 生成新令牌；把 Secret `dify-tool-token-previous` 设为当前旧令牌、`dify-tool-token` 设为新令牌；`kubectl rollout restart deployment/backend` 并等待就绪。
  2. 在 Dify「环境变量」中把 `DIFY_TOOL_TOKEN` 更新为新值（或重跑 `seed-s1-audit-workflow.py deploy`，脚本按 patch 语义 upsert），发布工作流并运行一次验证；若还使用自定义工具鉴权，同步更新工具凭据。
  3. 观察审计确认调用恢复为 200 后，将 `dify-tool-token-previous` 置空并再次重启，旧令牌随即失效。
- `sys_param` 方式（未设置非空环境变量时）：直接更新 `dify.tool.token.previous` 与 `dify.tool.token`，`DifyConfigProvider` 每次实时读库、无需重启；其余 Dify 侧步骤相同，最后清空 `dify.tool.token.previous`。
- 注意：若 `DIFY_TOOL_TOKEN` 已是非空环境变量，数据库里的同名参数不生效，必须改 Secret / 环境变量。

**3）限流与审计**

- `DifyToolAccessFilter` 只拦截 `/api/dify/tools/**`，按 `request.getRemoteAddr()` 做 60 秒固定窗口计数，默认 600 次/分钟（`DIFY_TOOL_RATE_LIMIT_PER_MINUTE` 调整，`0` 关闭），响应头带 `X-RateLimit-Limit/Remaining`，超限返回 HTTP 429 与中文 JSON 错误。
- 每次请求结束写审计：模块 `Dify工具接口`、动作 `GET /api/dify/tools/...`、目标 `DifyToolAccessFilter`、结果 `SUCCESS/FAIL`、详情含 `status/costMs`，限流追加 `reason=RATE_LIMITED`；审计 IP 复用 `AuditServiceImpl` 的 `X-Forwarded-For` 首跳解析。
- 当前限制：计数是**单实例内存态**。现有 K8s `replicas: 1`（Flyway 与本地文件存储约束）下有效；扩多副本后阈值等于「每副本阈值」且计数不共享，需改为 Redis 或网关级限流。若 Dify 与后端之间还经过 Nginx / Ingress 反向代理，`getRemoteAddr()` 是代理 IP，限流域会变成代理粒度；后续如需按真实调用方限流，应只信任受控代理写入的转发头或改在网关实施。

**4）网络隔离（K8s NetworkPolicy）**

- 清单：`deploy/k8s/networkpolicy.yaml`，选中 `app: backend` 的 8080 入站，默认允许同命名空间 `app: web` 与名为 `dify` 的命名空间，并给出 kubelet 节点网段、集群外 / 宿主机 Dify 出口 IP 的 `ipBlock` 模板。
- 该文件依赖 CNI 与现场网段（探针来源是节点 IP），**默认不纳入 `kustomization.yaml`**；启用前必须按文件头把节点 CIDR / Dify 主机网段改成现场值，再 `kubectl apply -f deploy/k8s/networkpolicy.yaml`。若 Dify 与平台不在同一集群（如当前 docker-compose 部署），需用 `ipBlock` 放行其主机 / NAT 地址，或在主机防火墙、上层安全组做等价白名单。
- K8s Secret 清单 `deploy/k8s/secret.yaml` 中 JWT / SM4 / 签名 / MySQL 仍是本地联调默认值，生产必须由密钥系统或 `kubectl create secret` 覆盖；不要把真实令牌提交到仓库。

## 12. 验证记录（2026-12-18：容器端到端联调）

### 12.1 实测环境

| 项 | 值 |
| --- | --- |
| Dify | 1.21.0，compose 项目 `debt-audit-dify`，14 个容器（api/worker/worker_beat/web/nginx/db_postgres/redis/weaviate/sandbox/local_sandbox/agent_backend/plugin_daemon/ssrf_proxy/agent_ssrf_proxy） |
| 访问入口 | 控制台 `http://127.0.0.1:8088`，子路径 `/dify`，库 `debt_audit_dify` |
| 镜像 | api 等沿用 `langgenius/dify-api:1.21.0`；web 由本工程源码按 `/dify` 构建为 `debt-audit/dify-web:1.21.0`（见 12.4） |
| 本系统 | 后端 `8080`（`--spring.profiles.active=local`，Flyway 已到 V89）、业务库 `3307/debt_audit` |

### 12.2 端到端自检结果（`bash deploy/dify/e2e-verify.sh`）

**PASS=17 FAIL=0**，逐项：

| # | 检查项 | 结果 |
| --- | --- | --- |
| A | Dify 容器运行数与 `console/api/setup` 已初始化 | PASS（14 个容器，`step=finished`） |
| B | 控制台登录（Cookie + CSRF） | PASS |
| C | 写入默认草稿（开始→结束）并发布 | PASS |
| D | 应用 API Key 调 `GET /v1/parameters`、`POST /v1/workflows/run` | PASS（`outputs.result=联调冒烟`） |
| E | 业务后端登录、`/api/dify/config`（`ready=true`、`embedUrl=/dify/app/{id}/workflow`）、`/api/dify/connectivity`（`ok=true`）、`POST /api/dify/runs` 成功落库、`biz_workflow_dify_run` 有成功记录 | PASS（run id=2） |
| F | 同源代理：`GET /dify/app/{id}/workflow` 返回 Dify 页面（200，含 `/dify/_next/static` 资源）、`GET /dify/console/api/setup` 200、`/dify/_next/static/**` 200 | PASS |
| F2 | 免登录：不带任何 Dify Cookie 请求 `/dify/console/api/account/profile` 返回 200（管理员资料），`/dify/app/{id}/workflow` 直接 200（不再 307 到 `/dify/signin`） | PASS |
| G | 工具接口：无令牌 401、带令牌 200、`openapi.json` 3 个路径 | PASS |

### 12.3 联调中发现并修复的问题

1. **Dify 1.21 新增初始化校验**：`POST /console/api/setup` 在未校验时返回 401 `not_init_validated`。`init-admin.sh` 增加 `GET/POST /console/api/init`（口令取 `INIT_PASSWORD`）。
2. **登录口令需 Base64**：明文登录返回 `Invalid encrypted data`；改为 Base64 后返回 `{"result":"success"}`。
3. **登录不再返回 access_token**：1.21 把 `access_token`/`csrf_token` 放 HttpOnly Cookie，脚本改为 Cookie 会话 + `X-CSRF-Token` 头；写接口（建应用、签发 Key、草稿、发布）必须带 CSRF 头。
4. **草稿同步 `extra="forbid"`**：`SyncDraftWorkflowPayload` 不接受 `environment_variables` 字段，传了即 400；改为 `graph/features/hash/force/conversation_variables`。
5. **nginx 变量顺序**：`rewrite ... break` 在 `set $api_upstream` 之前会导致变量未初始化，报 `invalid URL prefix in "http://"`；调整为先 `set` 后 `rewrite`，并重启 nginx 以重新 envsubst 生成 `default.conf`。
6. **iframe 被拒**：Dify Web 默认 `X-Frame-Options: DENY`（`ALLOW_EMBED=false`）；置 `ALLOW_EMBED=true`。另外本系统 Spring Security 默认也发 `X-Frame-Options: DENY`，`SecurityConfig` 改为 `SAMEORIGIN`，同源嵌入才生效。
7. **compose 相对路径**：override 里的挂载路径按项目目录（`third-party/dify/docker`）解析，需写 `../../../deploy/dify/nginx/...` 而非 `./nginx/...`。

### 12.4 构建与资源约束（如实标注）

- 本机 Docker 虚拟机默认约 8GB，`pnpm build`（Next.js 16/Turbopack）两次被 OOM kill（exit 137）；把 Docker Desktop 内存调到 12GB 后构建成功（产物 666MB）。
- `langgenius/dify-api:1.21.0` 等镜像经 `docker.m.daocloud.io` 拉取后重新打标签；`cr.weaviate.io/semitechnologies/weaviate:1.39.13` 直接拉取成功（daocloud 未镜像该仓库）。
- api 侧镜像仍为官方镜像，本工程 `third-party/dify/api/Dockerfile` 的源码构建未在本机完成（apt/uv 依赖源与内存限制），见 12.5。

### 12.5 仍未实测（如实标注）

- 浏览器中**已登录状态**的编排画布渲染与拖拽交互：代理链路已验证到「页面 + 静态资源 + 控制台接口」层，未在浏览器里登录后逐屏点验。
- Dify 控制台「自定义工具」界面里**实际粘贴导入** `openapi.json`：接口与描述已验证（3 个路径、令牌 401/200），未在 Dify UI 内完成一次导入并建工作流节点。
- 本地画布 `dify` 节点的**真实流程运行**：节点处理器有单测覆盖（降级/模板/透传/失败），未在画布上编排一条含 `dify` 节点的流程实跑。
- `debt-audit/dify-api` 源码构建：仍用官方 1.21.0 镜像替代。

### 12.6 代码与单测（此前已验）

- 后端：`mvn -o -pl debt-audit-operations -am test` **199 例通过**（代理 5、工具 6、节点 6、配置新增 3）。
- 前端：`npx vitest run src/views/workflow` **20 例通过**，`npm run type-check` 通过。

## 13. 生产化加固验证记录（2026-12-20，V91）

### 13.1 自动化验证

- 新增 / 修改单测：`DifyToolControllerTest` 12 例（含轮换期旧令牌通过）、`DifyToolAccessFilterTest` 3 例（审计写入、超限 429 且不进 FilterChain、非工具路径跳过）、`DifyConfigProviderTest` 2 例（环境变量优先于 `sys_param`、缺失回落库值）。三个测试类合计 **17/17 通过**。
- `mvn -pl debt-audit-operations -am test`：`debt-audit-operations` 模块 **217 例全部通过**（0 失败 / 0 错误 / 0 跳过）。
- `mvn -pl debt-audit-server -am package -DskipTests`：BUILD SUCCESS，产物 `debt-audit-server/target/debt-audit-server-1.0.0-SNAPSHOT.jar`。

### 13.2 运行时验证（本地，profile=local）

- Flyway：首次启动从 V90 升级到 **V91**（`Successfully applied 1 migration ... now at version v91`），`sys_param` 存在 `dify.tool.token.previous` 空值行（分类 `WORKFLOW`）。
- 环境变量注入与限流：以临时 `DIFY_TOOL_TOKEN` / `DIFY_TOOL_TOKEN_PREVIOUS` / `DIFY_TOOL_RATE_LIMIT_PER_MINUTE=8` 启动（未使用真实令牌），连续请求实测状态序列 `401,401,401,200,200,200,200,200,429`，响应头 `X-RateLimit-Limit=8` 与递减的 `X-RateLimit-Remaining` 正确；数据库中的原令牌在环境变量非空时被拒绝（证明 env 优先级），旧令牌可在轮换期访问。
- 审计：`sys_audit_log` 新增模块 `Dify工具接口` 记录（上述 9 次请求对应 ID 393—401），`anonymous` + 来源 IP `127.0.0.1`，401/200 详情含 `status/costMs`，429 详情含 `reason=RATE_LIMITED`。
- 数据库轮换路径：清空环境变量覆盖后常规重启，临时把 `dify.tool.token.previous` 置为轮换令牌 → 旧令牌与当前令牌均 200；清空该参数后旧令牌 401。临时值已恢复为空。
- Dify 密钥环境变量：经控制台 API 创建 `value_type=secret` 的 `DIFY_TOOL_TOKEN`（id `abc8d39b-…`），5 个 HTTP 节点头改为 `{{#env.DIFY_TOOL_TOKEN#}}`；种子脚本支持按 id 的 patch upsert（不存在时用客户端 UUID 创建），`deploy` 幂等执行成功。默认导出 ZIP 的 `app.yaml` 中密钥 `value: ''` 且全文无真实令牌；`include_secret=true` 导出会含明文，已在 11.6 警示。
- 端到端回归：Dify 工作流多次 `run project_id=15` 均 `succeeded`、**8/8 节点成功**；最终恢复 S1 脚本后的运行 `fea85ce9-8c99-4cb6-9698-84a6a2c0f7d6`，输出仍为指标定义 35、指标值 17、有效规则 12、规则 4 条（通过 3 / 依据不足 1）、`INSUFFICIENT/MID`。后端审计显示 Dify 容器来源 IP `172.24.0.8` 的 5 次工具调用全部 200（ID 405—409）。
- 示例流：`seed-audit-workflow.sh` 同步改为密钥变量引用，并修正响应解析（工具接口为顶层 `items/total`，原脚本只读取 `data` 包装层导致显示 0 条）；实跑返回「本页 5 条，总数 12」。验证后已用 `seed-s1-audit-workflow.py deploy` 恢复 S1 工作流并再次运行通过。
- K8s：`configmap.yaml` 增加 `DIFY_TOOL_RATE_LIMIT_PER_MINUTE: "600"`；`secret.yaml` 增加空占位键 `dify-tool-token(-previous)`；`backend.yaml` 以 `optional: true` 注入两项环境变量；新增可选 `networkpolicy.yaml`。`kubectl kustomize deploy/k8s` 渲染成功，`kubectl apply --dry-run=client -f networkpolicy.yaml` 通过。

### 13.3 仍需现场完成（不冒充已验证）

- NetworkPolicy 未纳入默认 kustomization：节点 CIDR、集群外 / 宿主机 Dify 地址需按现场修改并在有 CNI 策略引擎的集群实测探针与 Dify 连通；当前本机未做 K8s 网络策略实跑。
- 限流为单实例内存态（当前 `replicas: 1`）；多副本前需换 Redis / 网关实现。经反向代理时 `remoteAddr` 为代理 IP，限流域为代理粒度。
- K8s Secret 中 MySQL/JWT/SM4/签名仍为本地默认值，生产值需由部署侧注入；真实 `DIFY_TOOL_TOKEN` 未写入仓库。
- Dify 侧密钥环境变量由部署脚本通过控制台 API 维护；若现场禁止控制台 API，可在 Dify 界面手工创建同名密钥变量，值与后端 Secret 保持一致。

