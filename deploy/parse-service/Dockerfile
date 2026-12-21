FROM python:3.11-slim

ENV PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PARSE_PORT=9100

# OpenCV / Paddle 推理所需系统库
RUN apt-get update \
    && apt-get install -y --no-install-recommends libgl1 libglib2.0-0 libgomp1 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /srv/parse-service
COPY requirements.txt .
RUN pip install -r requirements.txt

COPY app ./app

# 预下载 OCR / 表格模型；失败不阻断构建，首次解析时会重试下载
RUN python -m app.warmup || true

EXPOSE 9100
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "9100"]
