# 文档解析服务（可插拔）

为业务系统提供 `POST /parse` 文档解析能力，支持两种引擎，按配置切换：

- `paddle`：本地 PaddleOCR（ONNX 推理）+ PyMuPDF，无需外网；印章由 TextIn 独立检测。
- `docmind`：阿里云文档智能（异步提交 + 轮询），支持 Office / PDF；印章由 TextIn 独立检测。
- `auto`（默认）：Office 文档优先文档智能，PDF / 图片优先本地 OCR。

两种引擎返回同一契约，业务系统无需改代码，只需在「AI 服务配置 → 文档解析」填写地址。

## 1. 快速启动（Docker）

```bash
cd deploy/parse-service
cp .env.example .env      # 按需填写引擎、令牌、阿里云 AccessKey、TextIn 印章凭据
docker compose up -d --build
curl http://127.0.0.1:9100/health
```

返回示例：

```json
{"status":"ok","engine":"auto","engines":{"paddle":true,"docmind":true},"seal":true}
```

首次解析会下载 PaddleOCR 模型，镜像构建阶段已执行预热；内网离线部署时请先联网构建镜像。

## 2. 本地直接运行

```bash
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env                       # 填阿里云 AccessKey、TextIn 印章凭据等
set -a; . ./.env; set +a                   # 本地运行不会自动读 .env，必须先导出环境变量
uvicorn app.main:app --host 0.0.0.0 --port 9100
```

本地运行与 Docker 的差别：Docker 通过 `env_file` 自动注入 `.env`，本地必须显式 `source`；漏掉这一步时文档智能与印章都不会生效（解析仍可用 `paddle` 完成）。改完 `.env` 需重启进程，配置在启动时读取。

## 3. 两种引擎的凭据与限制

| 项目 | PaddleOCR（本地） | 文档智能（云端） |
|---|---|---|
| 凭据 | 无 | 阿里云 RAM AccessKey（不是百炼 `sk-` 密钥） |
| 数据出网 | 否 | 是，`fileUrl` 需公网可访问或 OSS 链接 |
| 表格 | `rapid_table` 已安装时可返回 HTML | 返回版面与表格 |
| 印章 | 与引擎无关，由 TextIn 独立提供（见第 5 节） | 同左 |
| 免费额度 | 无限制（消耗本机 CPU） | 文档智能解析约 100 页免费额度，超出按量计费 |

印章识别不依赖解析引擎：配置 TextIn 凭据后，两种引擎的解析结果都会补全 `seals`；未配置凭据时 `stampCount=0`，业务侧标注人工复核，不伪造识别结果。

## 4. 请求与响应契约

请求：

```json
{
  "fileUrl": "https://example.com/a.pdf",
  "fileName": "a.pdf",
  "fileType": "PDF",
  "parseRoute": "OCR",
  "model": "",
  "options": {"ocr": true, "layout": true, "table": true, "seal": true}
}
```

响应：

```json
{
  "pageCount": 12,
  "tableCount": 3,
  "stampCount": 0,
  "textLength": 18600,
  "confidence": 0.93,
  "text": "全文",
  "blocks": [{"page": 1, "section": "", "text": "段落", "type": "text"}],
  "tables": [{"page": 2, "rows": 5, "cols": 4, "html": "<table>...</table>"}],
  "seals": []
}
```

`confidence` 为真实计算值：PaddleOCR 按文字长度加权平均识别分数；文档智能按有文字页占比计算，不使用固定值。上例为未启用印章检测的形态，启用后 `stampCount` / `seals` 见第 5 节。

## 5. 印章识别（TextIn，可选）

文档解析与文档智能都不提供印章检测，印章能力由 TextIn 印章接口单独提供，与解析引擎解耦：正文解析完成后按页调用，命中结果统一填入响应的 `seals`。

### 5.1 接入步骤

1. 在 [TextIn 工作台](https://www.textin.com/) 开通「印章检测识别」服务，获取 `app-id` 与 `secret-code`。
2. 写入 `.env`（不要提交到代码仓库，`.gitignore` 已忽略该文件）：

   ```bash
   TEXTIN_APP_ID=<32 位 app-id>
   TEXTIN_SECRET_CODE=<32 位 secret-code>
   TEXTIN_SEAL_MAX_PAGES=10
   ```

3. 重启服务，`/health` 的 `seal` 字段变为 `true` 即已加载：

   ```bash
   docker compose up -d          # 或本地重启 uvicorn
   curl -s http://127.0.0.1:9100/health
   # {"status":"ok","engine":"auto","engines":{"paddle":true,"docmind":true},"seal":true}
   ```

4. 用带印章的材料调用 `/parse`，确认 `stampCount > 0` 且 `seals` 非空（见 5.3）。

### 5.2 检测方式与限制

- PDF 按页渲染（`PARSE_RENDER_DPI`，默认 200）后逐页调用，页码即真实页码；图片直接调用；多页 TIFF 按帧拆分。
- 单页图片压缩到 10MB 以内（先降 JPEG 质量、再按 0.8 缩放），超过 `TEXTIN_SEAL_MAX_PAGES` 的页不再检测。
- 单页接口超时由 `TEXTIN_TIMEOUT`（默认 30 秒）控制，超时该页跳过。
- 未配置凭据、渲染失败、接口报错均只记录日志并返回空印章，**不影响正文解析**；业务侧对 `stampCount=0` 的材料标注人工复核。
- `matched` 固定为 `false`：TextIn 不提供与申报单位的比对基准，印章与项目单位是否一致需业务侧自行比对，本服务不伪造匹配结果。
- 只保留印章文字与几何信息，不落库印章切图 base64，避免数据膨胀。
- 接口按调用次数计费，页数多的材料可调小 `TEXTIN_SEAL_MAX_PAGES`，或在请求体中关闭 `options.seal`。

### 5.3 返回字段

```json
{
  "stampCount": 1,
  "seals": [
    {
      "page": 2,
      "unitName": "北京示例建设有限公司 1101010000000",
      "matched": false,
      "type": "公章",
      "color": "红色",
      "shape": "圆章",
      "geometry": {"x": 929, "y": 1597, "w": 537, "h": 533}
    }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `page` | 印章所在页码，从 1 开始 |
| `unitName` | 印章识别文字（单位名称、下方编号等，按接口原文返回） |
| `type` | 印章类型，如公章、财务专用章、法人章 |
| `color` | 印章颜色，如红色、蓝色 |
| `shape` | 印章形状，如圆章、椭圆章、方章 |
| `geometry` | 印章外接矩形，单位为该页渲染图上的像素：`x / y` 为左上角，`w / h` 为宽高 |
| `matched` | 固定 `false`，一致性比对由业务侧完成 |

### 5.4 常见错误码

配置后仍无印章时，先看服务日志中的 `印章检测返回 <code>`，常见原因（以实现方返回为准）：

| 返回码 | 含义 | 处理建议 |
|---|---|---|
| `200` | 成功（无印章时 `stamp` 为空数组） | 正常 |
| `40102` | `app-id` / `secret-code` 无效 | 核对 `.env` 中两项凭据，注意不要与阿里云 AccessKey 混用 |
| `40008` | 对应服务未开通 | 在 TextIn 控制台开通「印章检测识别」 |
| `40003` | 余额不足或次数用尽 | 充值或调整调用页数 |

日志示例：

```text
WARNING app.seals 第 3 页印章检测返回 40102：invalid app id or secret code
```

## 6. 接入业务系统

1. 启动本服务，确认 `/health` 正常。
2. 打开「AI 模型 → AI 服务配置 → 文档解析」。
3. 接入地址填 `http://<解析服务地址>:9100`；若设置了 `PARSE_SERVICE_TOKEN`，API Key 填同一个值。
4. 保存后创建带 `fileUrl` 的解析任务并执行。
5. 解析日志出现“真实解析完成”即接入成功，正文会自动回填知识库；启用印章后日志同时给出“印章 N 处”，印章明细保存在任务 `result_json` 的 `seals` 字段。

注意：

- 「连通性测试」只验证地址可达，契约要通过实际解析任务验证。
- `fileUrl` 必须是本服务能下载的地址；业务系统内网地址、`127.0.0.1` 在容器部署时不可用。
- 文档智能要求公网可访问的 `fileUrl`，内网材料请选 `paddle` 引擎。

## 7. 配置项

请求体中的 `model` 字段可强制指定引擎（`paddle` / `docmind`），用于同一文档对比两种引擎；留空则按 `PARSE_ENGINE` 与文件类型自动路由。

| 环境变量 | 说明 | 默认 |
|---|---|---|
| `PARSE_ENGINE` | `auto` / `paddle` / `docmind` | `auto` |
| `PARSE_SERVICE_TOKEN` | 对外鉴权令牌，留空不鉴权 | 空 |
| `PARSE_MAX_FILE_MB` | 单文件大小上限 | 50 |
| `PARSE_MAX_PAGES` | 单文档最多解析页数 | 50 |
| `PARSE_RENDER_DPI` | PDF 渲染 DPI | 200 |
| `ALIBABA_CLOUD_ACCESS_KEY_ID` | 阿里云 RAM AccessKeyId | 空 |
| `ALIBABA_CLOUD_ACCESS_KEY_SECRET` | 阿里云 RAM AccessKeySecret | 空 |
| `DOCMIND_ENDPOINT` | 文档智能接入点 | `docmind-api.cn-hangzhou.aliyuncs.com` |
| `TEXTIN_APP_ID` | TextIn 印章接口 app-id（与 `ALIBABA_CLOUD_ACCESS_KEY_ID` 不同） | 空（不启用印章检测） |
| `TEXTIN_SECRET_CODE` | TextIn 印章接口 secret-code | 空 |
| `TEXTIN_SEAL_ENDPOINT` | 印章接口地址 | `https://api.textin.com/ai/service/v1/recognize_stamp` |
| `TEXTIN_SEAL_MAX_PAGES` | 最多检测印章的页数 | 10 |
| `TEXTIN_TIMEOUT` | 单页印章接口超时秒数 | 30 |

印章相关变量均为空时服务照常解析，只是 `stampCount=0`；`TEXTIN_APP_ID` 与 `TEXTIN_SECRET_CODE` 需同时填写才生效，只填一项视为未配置。

## 8. 测试

```bash
pip install pytest
python -m pytest -q tests
```

测试包含契约、后缀识别、文档智能结果映射、印章字段映射，以及一次真实 PaddleOCR 冒烟识别；印章测试不依赖 TextIn 账号，未配置凭据时断言返回空列表。
