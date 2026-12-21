"""契约与映射测试：不依赖真实模型或云凭据。"""
from fastapi.testclient import TestClient

from app import main as main_module
from app.engines.base import BaseEngine, EngineOutput
from app.engines.docmind_engine import DocMindEngine
from app.fetch import suffix_of


class FakeEngine(BaseEngine):
    name = "fake"

    def parse(self, data, suffix, request):
        return EngineOutput(
            page_count=2,
            text="项目总投资为125600万元\n第二页正文",
            blocks=[
                {"page": 1, "section": "", "text": "项目总投资为125600万元", "type": "text"},
                {"page": 2, "section": "", "text": "第二页正文", "type": "text"},
            ],
            tables=[{"page": 1, "rows": 2, "cols": 2, "html": "<table></table>"}],
            seals=[],
            confidence=0.93,
        )


def test_suffix_detection():
    assert suffix_of("http://host/a.PDF?x=1", None, None) == "pdf"
    assert suffix_of("http://host/download", "材料.docx", "DOCX") == "docx"
    assert suffix_of("http://host/download", None, "IMAGE") == ""


def test_parse_contract(monkeypatch):
    async def fake_download(url, settings):
        return b"data"

    monkeypatch.setattr(main_module, "download", fake_download)
    monkeypatch.setattr(main_module, "select", lambda settings, suffix, preferred=None: FakeEngine())

    client = TestClient(main_module.app)
    response = client.post("/parse", json={
        "fileUrl": "http://host/a.pdf",
        "fileName": "a.pdf",
        "fileType": "PDF",
        "options": {"ocr": True, "layout": True, "table": True, "seal": True},
    })

    assert response.status_code == 200, response.text
    body = response.json()
    assert body["pageCount"] == 2
    assert body["tableCount"] == 1
    assert body["stampCount"] == 0
    assert body["textLength"] == len(body["text"])
    assert body["confidence"] == 0.93
    assert body["sealStatus"] == "DISABLED"
    assert body["blocks"][0]["page"] == 1


def test_parse_rejects_empty_url():
    client = TestClient(main_module.app)
    response = client.post("/parse", json={"fileUrl": "  "})
    assert response.status_code == 400


def test_health_reports_seal_flag():
    client = TestClient(main_module.app)
    body = client.get("/health").json()
    assert body["status"] == "ok"
    assert body["seal"] is False


def test_docmind_mapping():
    data = {
        "layouts": [
            {"index": 1, "pageNum": 0, "type": "text", "text": "第二段"},
            {"index": 0, "pageNum": 0, "type": "title", "markdownContent": "# 标题"},
            {"index": 2, "pageNum": [1, 2], "type": "table",
             "markdownContent": "| a | b |\n| - | - |\n| 1 | 2 |"},
            {"index": 3, "pageNum": 1, "type": "text", "text": ""},
        ]
    }

    output = DocMindEngine()._map(data)

    assert output.page_count == 2
    assert output.blocks[0]["text"] == "# 标题"
    assert len(output.tables) == 1
    assert output.tables[0]["page"] == 2
    assert output.tables[0]["cols"] == 2
    assert output.confidence == 1.0
    assert output.seals == []
