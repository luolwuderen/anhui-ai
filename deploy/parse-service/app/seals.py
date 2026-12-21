"""印章检测识别：调用 TextIn 印章接口，按页返回印章位置与识别文本。

设计说明：
- 未配置 TEXTIN_APP_ID / TEXTIN_SECRET_CODE 时直接返回空列表，不影响文档解析。
- PDF 逐页渲染后调用，保证印章能对应到具体页码；单页图片压缩到 10MB 以内。
- 返回结果只保留文本与几何信息，不落库印章切图 base64，避免数据膨胀。
- matched 固定为 False：接口不提供与项目单位的比对基准，业务侧需自行比对，不伪造匹配结果。
"""
import io
import logging

import httpx

from .config import settings

logger = logging.getLogger(__name__)

MAX_IMAGE_BYTES = 10 * 1024 * 1024


def configured() -> bool:
    return bool(settings.textin_app_id and settings.textin_secret_code)


def detect_seals(data: bytes, suffix: str) -> list[dict]:
    if not configured():
        return []
    try:
        pages = _page_images(data, suffix)
    except Exception as exc:  # 渲染失败同样不能影响主解析结果
        logger.warning("印章检测跳过，文件无法渲染：%s", exc)
        return []
    seals: list[dict] = []
    for page_no, image in enumerate(pages, start=1):
        try:
            jpeg = _encode(image)
            response = httpx.post(
                settings.textin_seal_endpoint,
                params={"edge_extension": 0},
                headers={
                    "x-ti-app-id": settings.textin_app_id,
                    "x-ti-secret-code": settings.textin_secret_code,
                    "Content-Type": "application/octet-stream",
                },
                content=jpeg,
                timeout=settings.textin_timeout,
            )
            body = response.json()
        except Exception as exc:  # 印章检测失败不影响主解析结果
            logger.warning("第 %s 页印章检测失败：%s", page_no, exc)
            continue
        if body.get("code") != 200:
            logger.warning("第 %s 页印章检测返回 %s：%s", page_no,
                           body.get("code"), body.get("message"))
            continue
        for stamp in (body.get("result", {}).get("details", {}) or {}).get("stamp", []) or []:
            seals.append(_map_stamp(stamp, page_no))
    return seals


def _page_images(data: bytes, suffix: str):
    from PIL import Image

    if suffix == "pdf":
        try:
            import pymupdf as fitz
        except ImportError:
            import fitz

        pages = []
        with fitz.open(stream=data, filetype="pdf") as doc:
            for index, page in enumerate(doc):
                if index >= settings.textin_seal_max_pages:
                    break
                pixmap = page.get_pixmap(dpi=200)
                pages.append(Image.open(io.BytesIO(pixmap.tobytes("png"))))
        return pages

    if suffix in ("tif", "tiff"):
        from PIL import ImageSequence

        image = Image.open(io.BytesIO(data))
        return [frame.convert("RGB") for frame in ImageSequence.Iterator(image)][
               :settings.textin_seal_max_pages]
    return [Image.open(io.BytesIO(data))]


def _encode(image) -> bytes:
    from PIL import Image

    if image.mode not in ("RGB", "L"):
        image = image.convert("RGB")
    quality = 85
    while True:
        buffer = io.BytesIO()
        image.save(buffer, format="JPEG", quality=quality)
        payload = buffer.getvalue()
        if len(payload) <= MAX_IMAGE_BYTES or quality <= 40:
            break
        quality -= 15
    while len(payload) > MAX_IMAGE_BYTES:
        width, height = image.size
        image = image.resize((int(width * 0.8), int(height * 0.8)), Image.LANCZOS)
        buffer = io.BytesIO()
        image.save(buffer, format="JPEG", quality=70)
        payload = buffer.getvalue()
    return payload


def _map_stamp(stamp: dict, page_no: int) -> dict:
    position = stamp.get("position") or []
    geometry = {}
    if isinstance(position, list) and len(position) >= 8:
        xs = position[0::2]
        ys = position[1::2]
        geometry = {
            "x": min(xs),
            "y": min(ys),
            "w": max(xs) - min(xs),
            "h": max(ys) - min(ys),
        }
    return {
        "page": page_no,
        "unitName": stamp.get("value") or "",
        "matched": False,
        "type": stamp.get("type") or "",
        "color": stamp.get("color") or "",
        "shape": stamp.get("stamp_shape") or "",
        "geometry": geometry,
    }
