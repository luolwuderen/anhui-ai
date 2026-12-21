"""请求 / 响应契约：与业务系统 DocumentParseClient 保持一致。"""
from typing import Any, Dict, List, Optional

from pydantic import BaseModel, Field


class ParseRequest(BaseModel):
    fileUrl: str = Field(..., description="解析服务可直接下载的文件地址")
    fileName: Optional[str] = None
    fileType: Optional[str] = None
    parseRoute: Optional[str] = None
    model: Optional[str] = None
    options: Dict[str, bool] = Field(default_factory=dict)


class ParseResponse(BaseModel):
    pageCount: int
    tableCount: int
    stampCount: int
    textLength: int
    confidence: float
    text: str
    blocks: List[Dict[str, Any]]
    tables: List[Dict[str, Any]]
    seals: List[Dict[str, Any]]
    sealStatus: str = "DISABLED"


class HealthResponse(BaseModel):
    status: str
    engine: str
    engines: Dict[str, bool]
    seal: bool = False


class ParseError(Exception):
    """解析过程中的可预期错误，main 中统一转换为 HTTP 错误。"""

    def __init__(self, message: str, status_code: int = 422):
        super().__init__(message)
        self.message = message
        self.status_code = status_code
