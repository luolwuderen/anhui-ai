"""印章检测映射测试：不依赖 TextIn 账号。"""
from app import seals


def test_configured_requires_both_credentials():
    assert seals.configured() is False


def test_map_stamp_geometry_and_fields():
    stamp = {
        "type": "公章",
        "color": "红色",
        "stamp_shape": "圆章",
        "value": "某某单位",
        "position": [100, 200, 220, 200, 220, 320, 100, 320],
        "image": "base64-should-not-be-kept",
    }

    result = seals._map_stamp(stamp, 2)

    assert result["page"] == 2
    assert result["unitName"] == "某某单位"
    assert result["matched"] is False
    assert result["type"] == "公章"
    assert result["shape"] == "圆章"
    assert result["geometry"] == {"x": 100, "y": 200, "w": 120, "h": 120}
    assert "image" not in result


def test_detect_returns_empty_without_credentials():
    assert seals.detect_seals(b"not-an-image", "png") == []
