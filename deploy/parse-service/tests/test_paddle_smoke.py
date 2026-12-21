"""PaddleOCR 引擎冒烟测试：真实加载模型识别一张生成图片。"""
import importlib.util

import pytest

pytestmark = pytest.mark.skipif(
    importlib.util.find_spec("rapidocr_onnxruntime") is None,
    reason="未安装 rapidocr_onnxruntime",
)


def test_ocr_smoke():
    from PIL import Image, ImageDraw

    from app.engines.paddle_engine import PaddleEngine
    from app.models import ParseRequest

    image = Image.new("RGB", (420, 120), "white")
    draw = ImageDraw.Draw(image)
    draw.text((30, 40), "TEST 12345", fill="black")
    import io

    buffer = io.BytesIO()
    image.save(buffer, format="PNG")

    output = PaddleEngine().parse(buffer.getvalue(), "png",
                                  ParseRequest(fileUrl="http://host/a.png"))

    assert output.page_count == 1
    assert "TEST" in output.text.upper() or "12345" in output.text
    assert 0 < output.confidence <= 1
    assert output.seals == []
