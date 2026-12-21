"""阿里云文档智能引擎：异步提交解析任务并轮询结果，映射为统一契约。

凭据是阿里云 RAM AccessKey（ALIBABA_CLOUD_ACCESS_KEY_ID / SECRET），
不是百炼 DashScope 的 sk- 密钥；fileUrl 需为文档智能可访问的公网地址或 OSS 链接。

能力边界：文档智能解析返回版面与表格，不提供印章检测，seals 固定为空。
"""
import logging
import time

from ..config import settings
from ..models import ParseError
from .base import BaseEngine, EngineOutput

logger = logging.getLogger(__name__)

SUPPORTED = {"pdf", "docx", "doc", "xlsx", "xls", "pptx", "ppt",
             "png", "jpg", "jpeg", "bmp", "gif", "md", "html", "txt"}


class DocMindEngine(BaseEngine):
    name = "docmind"

    @classmethod
    def available(cls) -> bool:
        try:
            import alibabacloud_docmind_api20220711  # noqa: F401

            return bool(settings.access_key_id and settings.access_key_secret)
        except Exception:
            return False

    def parse(self, data: bytes, suffix: str, request) -> EngineOutput:
        if suffix not in SUPPORTED:
            raise ParseError(f"文档智能不支持的文件类型：{suffix or '未知'}", 415)
        if not (settings.access_key_id and settings.access_key_secret):
            raise ParseError("未配置阿里云 AccessKey，无法调用文档智能", 503)

        from alibabacloud_docmind_api20220711.client import Client as DocMindClient
        from alibabacloud_docmind_api20220711 import models as docmind_models
        from alibabacloud_tea_openapi import models as open_api_models
        from alibabacloud_tea_util import models as util_models

        config = open_api_models.Config(
            access_key_id=settings.access_key_id,
            access_key_secret=settings.access_key_secret,
            endpoint=settings.docmind_endpoint,
        )
        client = DocMindClient(config)
        runtime = util_models.RuntimeOptions(read_timeout=60000, connect_timeout=10000)

        submit = docmind_models.SubmitDocStructureJobRequest(
            file_url=request.fileUrl,
            file_name=request.fileName,
            file_name_extension=suffix,
        )
        try:
            submitted = client.submit_doc_structure_job_with_options(submit, runtime)
        except Exception as exc:
            raise ParseError(f"文档智能提交失败：{exc}", 502) from exc

        job_id = None
        data = submitted.body.data
        if isinstance(data, dict):
            job_id = data.get("Id") or data.get("id")
        elif data is not None:
            job_id = getattr(data, "id", None)
        if not job_id:
            code = getattr(submitted.body, "code", "") or ""
            message = getattr(submitted.body, "message", "") or "未返回任务 ID"
            raise ParseError(f"文档智能提交失败：{code} {message}".strip(), 502)

        deadline = time.time() + settings.docmind_timeout
        while time.time() < deadline:
            time.sleep(settings.docmind_poll_interval)
            try:
                result = client.get_doc_structure_result(
                    docmind_models.GetDocStructureResultRequest(id=job_id))
            except Exception as exc:
                raise ParseError(f"文档智能查询结果失败：{exc}", 502) from exc
            body = result.body
            if not body.completed:
                continue
            if (body.status or "").lower() not in ("success", "succeeded"):
                raise ParseError(f"文档智能解析失败：{body.message or body.status}", 502)
            return self._map(body.data or {})

        raise ParseError("文档智能解析超时", 504)

    def _map(self, data: dict) -> EngineOutput:
        layouts = data.get("layouts") or data.get("Layouts") or []
        blocks = []
        tables = []
        texts = []
        page_numbers = []
        pages_with_text = set()

        ordered = sorted(layouts, key=lambda item: item.get("index", 0))
        for layout in ordered:
            page = self._first_page(layout.get("pageNum"))
            page_numbers.append(page)
            block_type = str(layout.get("type") or layout.get("subType") or "text").lower()
            content = (layout.get("markdownContent") or layout.get("text") or "").strip()
            if not content:
                continue
            blocks.append({
                "page": page,
                "section": layout.get("subType") or "",
                "text": content,
                "type": block_type,
            })
            texts.append(content)
            pages_with_text.add(page)
            if block_type == "table":
                tables.append({
                    "page": page,
                    "rows": content.count("\n") + 1,
                    "cols": self._markdown_cols(content),
                    "html": content,
                })

        page_count = max(page_numbers) if page_numbers else len(pages_with_text)
        confidence = round(len(pages_with_text) / page_count, 4) if page_count else 0.0
        return EngineOutput(
            page_count=page_count,
            text="\n".join(texts),
            blocks=blocks,
            tables=tables,
            seals=[],
            confidence=confidence,
        )

    def _first_page(self, value) -> int:
        """文档智能的 pageNum 可能是整数或数组（跨页单元格），统一取首个页码并转为 1 起始。"""
        if isinstance(value, (list, tuple)):
            value = value[0] if value else 0
        try:
            return int(value) + 1
        except (TypeError, ValueError):
            return 1

    def _markdown_cols(self, content: str) -> int:
        for line in content.splitlines():
            if "|" in line:
                return max(len([cell for cell in line.strip().strip("|").split("|")]), 0)
        return 0
