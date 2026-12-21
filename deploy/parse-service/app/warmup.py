"""离线预热：容器构建或启动前下载 OCR / 表格模型，避免首次解析超时。"""
import logging

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("warmup")


def warmup() -> None:
    try:
        from rapidocr_onnxruntime import RapidOCR

        RapidOCR()
        logger.info("PaddleOCR（ONNX）模型预热完成")
    except Exception as exc:
        logger.warning("PaddleOCR 预热失败：%s", exc)

    try:
        from rapid_table import RapidTable

        RapidTable()
        logger.info("PP-Structure 表格模型预热完成")
    except Exception as exc:
        logger.warning("表格模型预热跳过：%s", exc)


if __name__ == "__main__":
    warmup()
