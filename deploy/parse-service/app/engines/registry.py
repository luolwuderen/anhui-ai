"""引擎注册与选择：auto 模式下按文件类型和能力可用性路由。"""
from ..config import Settings
from ..models import ParseError
from .base import BaseEngine
from .docmind_engine import DocMindEngine
from .paddle_engine import PaddleEngine

ENGINES = {"paddle": PaddleEngine, "docmind": DocMindEngine}
# 这些格式没有文本层，必须走 OCR / 云端版面解析
IMAGE_OR_SCAN = {"pdf", "png", "jpg", "jpeg", "bmp", "gif", "tif", "tiff"}
# Office 文档需要版式与表格结构，优先云端文档智能
OFFICE = {"doc", "docx", "xls", "xlsx", "ppt", "pptx", "ofd", "md", "html", "txt"}


def availability() -> dict[str, bool]:
    return {name: engine.available() for name, engine in ENGINES.items()}


def select(settings: Settings, suffix: str, preferred: str | None = None) -> BaseEngine:
    # 请求里显式指定引擎（对应页面「引擎标识」）时优先使用，便于同一文档对比两种引擎
    if preferred and preferred.strip().lower() in ENGINES:
        engine = ENGINES[preferred.strip().lower()]
        if not engine.available():
            raise ParseError(f"引擎 {preferred} 不可用，请检查依赖或凭据", 503)
        return engine()

    if settings.engine in ENGINES:
        engine = ENGINES[settings.engine]
        if not engine.available():
            raise ParseError(f"引擎 {settings.engine} 不可用，请检查依赖或凭据", 503)
        return engine()

    if suffix in OFFICE:
        if DocMindEngine.available():
            return DocMindEngine()
    if PaddleEngine.available():
        return PaddleEngine()
    if DocMindEngine.available():
        return DocMindEngine()
    raise ParseError("没有可用的解析引擎：请安装 PaddleOCR 依赖或配置阿里云 AccessKey", 503)
