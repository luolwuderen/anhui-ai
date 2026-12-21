"""PaddleOCR 引擎：PP-OCR 模型（ONNX 推理）负责文字与坐标，表格尝试 PP-Structure 表格模型。

说明：
- 使用 rapidocr_onnxruntime 加载 PaddleOCR 模型，无需 GPU，Docker 内可离线预热。
- 未安装 rapid_table 时只返回文字，不伪造表格结构。
- 印章检测不在该引擎能力范围，seals 固定为空，由业务侧标注人工复核。
"""
import io
import logging
import statistics

from .base import BaseEngine, EngineOutput

logger = logging.getLogger(__name__)

_ocr_engine = None
_table_engine = None


def _load_ocr():
    global _ocr_engine
    if _ocr_engine is None:
        from rapidocr_onnxruntime import RapidOCR

        _ocr_engine = RapidOCR()
    return _ocr_engine


def _load_table():
    global _table_engine
    if _table_engine is None:
        try:
            from rapid_table import RapidTable

            _table_engine = RapidTable()
        except Exception as exc:  # 未安装或模型缺失时保持纯文字解析
            logger.warning("表格模型不可用，仅返回文字：%s", exc)
            _table_engine = False
    return _table_engine or None


class PaddleEngine(BaseEngine):
    name = "paddle"

    @classmethod
    def available(cls) -> bool:
        try:
            import rapidocr_onnxruntime  # noqa: F401

            return True
        except Exception:
            return False

    def parse(self, data: bytes, suffix: str, request) -> EngineOutput:
        from PIL import Image
        import numpy as np

        pages = self._page_images(data, suffix)
        ocr = _load_ocr()
        table_engine = _load_table() if request.options.get("table", True) else None

        blocks: list[dict] = []
        tables: list[dict] = []
        all_text: list[str] = []
        weighted_score = 0.0
        total_chars = 0
        pages_with_text = 0

        for page_no, image in enumerate(pages, start=1):
            array = np.array(image.convert("RGB"))
            result, _ = ocr(array)
            lines = self._normalize(result)
            if lines:
                pages_with_text += 1
            heights = [abs(line["box"][3][1] - line["box"][0][1]) for line in lines]
            median_height = statistics.median(heights) if heights else 0

            for line in lines:
                height = abs(line["box"][3][1] - line["box"][0][1])
                block_type = "heading" if median_height and height > median_height * 1.3 else "text"
                blocks.append({
                    "page": page_no,
                    "section": "",
                    "text": line["text"],
                    "type": block_type,
                    "score": round(line["score"], 4),
                })
                all_text.append(line["text"])
                weighted_score += line["score"] * len(line["text"])
                total_chars += len(line["text"])

            if table_engine is not None:
                try:
                    table_result = table_engine(array)
                    html = self._extract_html(table_result)
                    if html:
                        tables.append({
                            "page": page_no,
                            "rows": html.lower().count("<tr"),
                            "cols": 0,
                            "html": html,
                        })
                except Exception as exc:  # 表格识别失败不影响文字结果
                    logger.warning("第 %s 页表格识别失败：%s", page_no, exc)

        confidence = round(weighted_score / total_chars, 4) if total_chars else 0.0
        return EngineOutput(
            page_count=len(pages),
            text="\n".join(all_text),
            blocks=blocks,
            tables=tables,
            seals=[],
            confidence=confidence,
        )

    def _page_images(self, data: bytes, suffix: str):
        from PIL import Image, ImageSequence

        if suffix == "pdf":
            try:
                import pymupdf as fitz
            except ImportError:  # 兼容旧版本包名
                import fitz

            from ..config import settings

            pages = []
            with fitz.open(stream=data, filetype="pdf") as doc:
                for index, page in enumerate(doc):
                    if index >= settings.max_pages:
                        break
                    pixmap = page.get_pixmap(dpi=settings.render_dpi)
                    pages.append(Image.open(io.BytesIO(pixmap.tobytes("png"))))
            if not pages:
                from ..models import ParseError

                raise ParseError("PDF 没有可解析页面", 422)
            return pages

        image = Image.open(io.BytesIO(data))
        if suffix in ("tif", "tiff") and getattr(image, "n_frames", 1) > 1:
            return [frame.convert("RGB") for frame in ImageSequence.Iterator(image)]
        return [image]

    def _normalize(self, result) -> list[dict]:
        lines = []
        for item in result or []:
            try:
                box, text, score = item
            except (TypeError, ValueError):
                continue
            if not text or not str(text).strip():
                continue
            lines.append({"box": box, "text": str(text).strip(), "score": float(score)})
        lines.sort(key=lambda line: (min(point[1] for point in line["box"]),
                                     min(point[0] for point in line["box"])))
        return lines

    def _extract_html(self, table_result) -> str:
        if isinstance(table_result, str):
            return table_result
        if isinstance(table_result, (list, tuple)) and table_result:
            first = table_result[0]
            return first if isinstance(first, str) else ""
        return ""
