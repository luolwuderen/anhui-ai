"""引擎抽象：两种引擎返回同一结构，由 main 统一组装契约响应。"""
from dataclasses import dataclass, field
from typing import Any, Dict, List


@dataclass
class EngineOutput:
    page_count: int = 0
    text: str = ""
    blocks: List[Dict[str, Any]] = field(default_factory=list)
    tables: List[Dict[str, Any]] = field(default_factory=list)
    seals: List[Dict[str, Any]] = field(default_factory=list)
    confidence: float = 0.0


class BaseEngine:
    name = "base"

    @classmethod
    def available(cls) -> bool:
        return False

    def parse(self, data: bytes, suffix: str, request) -> EngineOutput:  # noqa: ANN001
        raise NotImplementedError
