"""文件下载：只允许 http/https，限制大小与超时，避免把解析服务变成任意文件代理。"""
from urllib.parse import urlparse

import httpx

from .config import Settings
from .models import ParseError

ALLOWED_SUFFIX = {
    "pdf", "png", "jpg", "jpeg", "bmp", "gif", "tif", "tiff",
    "docx", "doc", "xlsx", "xls", "pptx", "ppt", "ofd",
}


def suffix_of(url: str, file_name: str | None, file_type: str | None) -> str:
    for candidate in (file_name, urlparse(url).path):
        if not candidate:
            continue
        name = candidate.split("?")[0]
        if "." in name:
            suffix = name.rsplit(".", 1)[-1].lower()
            if suffix:
                return suffix
    fallback = (file_type or "").lower()
    return fallback if fallback in ALLOWED_SUFFIX else ""


async def download(url: str, settings: Settings) -> bytes:
    parsed = urlparse(url or "")
    if parsed.scheme not in ("http", "https"):
        raise ParseError("fileUrl 必须是 http/https 地址", 400)

    limit = settings.max_file_mb * 1024 * 1024
    received = bytearray()
    try:
        async with httpx.AsyncClient(
                timeout=settings.fetch_timeout, follow_redirects=True) as client:
            async with client.stream("GET", url) as response:
                if response.status_code != 200:
                    raise ParseError(f"下载文件失败：HTTP {response.status_code}", 422)
                async for chunk in response.aiter_bytes():
                    received.extend(chunk)
                    if len(received) > limit:
                        raise ParseError(f"文件超过 {settings.max_file_mb}MB 上限", 413)
    except httpx.HTTPError as exc:
        raise ParseError(f"下载文件失败：{exc}", 422) from exc

    if not received:
        raise ParseError("下载到的文件内容为空", 422)
    return bytes(received)
