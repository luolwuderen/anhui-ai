"""解析服务入口：对外只暴露 /parse、/health、/engines 三个接口。"""
import asyncio
import logging

from fastapi import FastAPI, Header, Request
from fastapi.responses import JSONResponse

from .config import settings
from .engines.registry import availability, select
from .fetch import download, suffix_of
from .models import HealthResponse, ParseError, ParseRequest, ParseResponse
from .seals import configured as seal_configured
from .seals import detect_seals

logging.basicConfig(level=logging.INFO,
                    format="%(asctime)s %(levelname)s %(name)s %(message)s")
logger = logging.getLogger(__name__)

app = FastAPI(title="Debt Audit Parse Service", version="1.0.0")


@app.exception_handler(ParseError)
async def handle_parse_error(_: Request, exc: ParseError):
    return JSONResponse(status_code=exc.status_code, content={"detail": exc.message})


def _check_token(authorization: str | None) -> None:
    if not settings.service_token:
        return
    if (authorization or "") != f"Bearer {settings.service_token}":
        raise ParseError("解析服务鉴权失败", 401)


@app.get("/health", response_model=HealthResponse)
async def health():
    return HealthResponse(status="ok", engine=settings.engine, engines=availability(),
                          seal=seal_configured())


@app.get("/engines")
async def engines():
    return {"engine": settings.engine, "engines": availability()}


@app.post("/parse", response_model=ParseResponse)
async def parse(payload: ParseRequest, authorization: str | None = Header(default=None)):
    _check_token(authorization)
    if not payload.fileUrl or not payload.fileUrl.strip():
        raise ParseError("fileUrl 不能为空", 400)

    suffix = suffix_of(payload.fileUrl, payload.fileName, payload.fileType)
    engine = select(settings, suffix, payload.model)
    logger.info("解析开始：engine=%s suffix=%s file=%s", engine.name, suffix, payload.fileName)

    data = await download(payload.fileUrl, settings)
    try:
        result = await asyncio.to_thread(engine.parse, data, suffix, payload)
    except ParseError:
        raise
    except Exception as exc:  # 引擎内部异常统一按 502 返回，由业务侧降级
        logger.exception("解析失败")
        raise ParseError(f"解析失败：{exc}", 502) from exc

    seal_status = "DISABLED"
    if payload.options.get("seal", True) and seal_configured():
        # 印章检测独立于解析引擎，配置 TextIn 凭据后自动补全 seals；失败只记日志不影响解析。
        # CONFIGURED 表示检测链路已配置并尝试执行；具体页码/印章以返回 seals 为准。
        seal_status = "CONFIGURED"
        seals = await asyncio.to_thread(detect_seals, data, suffix)
        if seals:
            result.seals = seals

    return ParseResponse(
        pageCount=result.page_count,
        tableCount=len(result.tables),
        stampCount=len(result.seals),
        textLength=len(result.text or ""),
        confidence=result.confidence,
        text=result.text or "",
        blocks=result.blocks,
        tables=result.tables,
        seals=result.seals,
        sealStatus=seal_status,
    )


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host=settings.host, port=settings.port)
