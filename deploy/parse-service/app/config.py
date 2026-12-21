"""解析服务配置：全部通过环境变量注入，避免把密钥写入代码或镜像。"""
import os
from dataclasses import dataclass, field


def _env(*names: str, default: str = "") -> str:
    for name in names:
        value = os.getenv(name)
        if value:
            return value.strip()
    return default


def _int(name: str, default: int) -> int:
    try:
        return int(os.getenv(name, str(default)))
    except ValueError:
        return default


@dataclass(frozen=True)
class Settings:
    # auto：按文件类型自动选引擎；paddle：本地 OCR；docmind：阿里云文档智能
    engine: str = field(default_factory=lambda: _env("PARSE_ENGINE", default="auto").lower())
    service_token: str = field(default_factory=lambda: _env("PARSE_SERVICE_TOKEN"))
    host: str = field(default_factory=lambda: _env("PARSE_HOST", default="0.0.0.0"))
    port: int = field(default_factory=lambda: _int("PARSE_PORT", 9100))

    max_file_mb: int = field(default_factory=lambda: _int("PARSE_MAX_FILE_MB", 50))
    max_pages: int = field(default_factory=lambda: _int("PARSE_MAX_PAGES", 50))
    render_dpi: int = field(default_factory=lambda: _int("PARSE_RENDER_DPI", 200))
    fetch_timeout: float = field(default_factory=lambda: float(os.getenv("PARSE_FETCH_TIMEOUT", "30")))

    # 阿里云文档智能使用 RAM AccessKey，不是百炼/DashScope 的 sk- 密钥
    access_key_id: str = field(default_factory=lambda: _env(
        "ALIBABA_CLOUD_ACCESS_KEY_ID", "ALIYUN_ACCESS_KEY_ID"))
    access_key_secret: str = field(default_factory=lambda: _env(
        "ALIBABA_CLOUD_ACCESS_KEY_SECRET", "ALIYUN_ACCESS_KEY_SECRET"))
    docmind_endpoint: str = field(default_factory=lambda: _env(
        "DOCMIND_ENDPOINT", default="docmind-api.cn-hangzhou.aliyuncs.com"))
    docmind_poll_interval: float = field(default_factory=lambda: float(
        os.getenv("DOCMIND_POLL_INTERVAL", "5")))
    docmind_timeout: float = field(default_factory=lambda: float(
        os.getenv("DOCMIND_TIMEOUT", "600")))

    # TextIn 印章检测识别：未配置 app_id / secret_code 时跳过印章检测
    textin_app_id: str = field(default_factory=lambda: _env("TEXTIN_APP_ID"))
    textin_secret_code: str = field(default_factory=lambda: _env("TEXTIN_SECRET_CODE"))
    textin_seal_endpoint: str = field(default_factory=lambda: _env(
        "TEXTIN_SEAL_ENDPOINT", default="https://api.textin.com/ai/service/v1/recognize_stamp"))
    textin_seal_max_pages: int = field(default_factory=lambda: _int("TEXTIN_SEAL_MAX_PAGES", 10))
    textin_timeout: float = field(default_factory=lambda: float(os.getenv("TEXTIN_TIMEOUT", "30")))


settings = Settings()
