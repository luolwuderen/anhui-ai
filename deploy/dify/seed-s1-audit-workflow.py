#!/usr/bin/env python3
"""Create/run the S1 special-bond audit workflow in the configured Dify app.

Usage:
  python3 deploy/dify/seed-s1-audit-workflow.py test [projectId]
  python3 deploy/dify/seed-s1-audit-workflow.py deploy
  python3 deploy/dify/seed-s1-audit-workflow.py run [projectId]

Secrets are read from deploy/dify/.credentials.env and never printed.
"""
import json
import os
import sys
import urllib.error
import urllib.request
import http.cookiejar
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CRED = ROOT / "deploy/dify/.credentials.env"

# Dify 密钥型环境变量名：HTTP 节点只引用 {{#env.<name>#}}，令牌明文不进入工作流图/DSL。
TOOL_TOKEN_ENV_NAME = "DIFY_TOOL_TOKEN"
TOOL_TOKEN_ENV_DESCRIPTION = "专项债审核平台工具接口令牌（由部署脚本注入；轮换时更新此变量）"
BACKEND_IN_DIFY = os.getenv(
    "DIFY_BACKEND_INTERNAL_URL", "http://host.docker.internal:8080"
).rstrip("/")
BACKEND_LOCAL = os.getenv(
    "DIFY_BACKEND_LOCAL_URL", "http://127.0.0.1:8080"
).rstrip("/")

# ---------------------------------------------------------------------------
# Workflow code-node source (runs inside Dify's Python 3 sandbox)
# ---------------------------------------------------------------------------
AUDIT_CODE = r'''
import json
import re

DEFAULT_RULES = ["R-2026-062", "R-2026-021", "R-2026-063", "R-2026-018"]
RULE_ALIASES = {"R-2026-071": "R-2026-018"}

def parse_body(value):
    if value is None:
        return {}
    if isinstance(value, (dict, list)):
        return value
    text = str(value).strip()
    if not text:
        return {}
    try:
        return json.loads(text)
    except Exception:
        return {"_raw": text[:500]}

def items_of(payload):
    data = parse_body(payload)
    if isinstance(data, list):
        return data
    if not isinstance(data, dict):
        return []
    for key in ("items", "records", "list", "rows"):
        value = data.get(key)
        if isinstance(value, list):
            return value
    nested = data.get("data")
    if isinstance(nested, dict):
        return items_of(nested)
    if isinstance(nested, list):
        return nested
    return []

def nums(value):
    out = []
    for token in re.findall(r"\d[\d,]*(?:\.\d+)?", str(value or "")):
        try:
            out.append(float(token.replace(",", "")))
        except Exception:
            pass
    return out

def first_num(value):
    values = nums(value)
    return values[0] if values else None

def same_number(a, b, tol=None):
    if a is None or b is None:
        return False
    if tol is None:
        tol = max(0.01, abs(a) * 0.0001)
    return abs(a - b) <= tol

def norm_text(value):
    text = str(value or "")
    return re.sub(r"[\s\u3000“”\"'‘’（）()【】\[\]]", "", text)

def split_codes(raw):
    if not raw:
        return list(DEFAULT_RULES)
    parts = re.split(r"[,，;；\s\n\r\t]+", str(raw))
    codes = [p.strip().upper() for p in parts if p.strip()]
    return codes or list(DEFAULT_RULES)

def value_map(raw_items):
    latest = {}
    for item in raw_items:
        code = item.get("indicatorCode") or item.get("code")
        if not code:
            continue
        old = latest.get(code)
        if old is None:
            latest[code] = item
            continue
        try:
            new_round = int(item.get("roundNo") or 0)
            old_round = int(old.get("roundNo") or 0)
        except Exception:
            new_round, old_round = 0, 0
        if new_round >= old_round:
            latest[code] = item
    return latest

def evidence(codes, values, defs):
    rows = []
    for code in codes:
        value = values.get(code) or {}
        definition = defs.get(code) or {}
        rows.append({
            "code": code,
            "name": value.get("indicatorName") or definition.get("name"),
            "category": definition.get("category"),
            "value": value.get("valueText"),
            "unit": value.get("unit") or definition.get("unit"),
            "sourceDoc": value.get("sourceDoc") or definition.get("docName"),
            "sourcePage": value.get("sourcePage"),
            "confidence": value.get("confidence"),
            "missingReason": value.get("missingReason"),
            "extractMode": definition.get("extractMode"),
            "status": definition.get("status"),
        })
    return rows

def missing_codes(codes, values):
    result = []
    for code in codes:
        item = values.get(code)
        text = str((item or {}).get("valueText") or "").strip()
        reason = (item or {}).get("missingReason")
        if not item or not text or reason:
            result.append(code)
    return result

def make_item(order, rule_code, rule_map, codes, values, defs, conclusion, basis,
               checks=None, risk=None):
    rule = rule_map.get(rule_code) or {}
    if not risk:
        risk = {"PASS": "LOW", "FAIL": "HIGH"}.get(conclusion, "MID")
    return {
        "sort": order,
        "ruleCode": rule_code,
        "ruleId": rule.get("id"),
        "ruleName": rule.get("name"),
        "dimensionL1": rule.get("l1"),
        "reviewStandard": rule.get("l2"),
        "analysisType": rule.get("analysisType"),
        "ruleType": rule.get("ruleType"),
        "ruleStatus": rule.get("status"),
        "keyRule": rule.get("isKey"),
        "ruleVersion": rule.get("versionNo"),
        "conclusion": conclusion,
        "riskLevel": risk,
        "basis": basis,
        "checks": checks or [],
        "evidence": evidence(codes, values, defs),
        "libraryMatched": bool(rule),
    }

def audit_consistency(order, rule_code, rule_map, values, defs, project):
    name_codes = ["IMPL-A01", "FIN-B01", "LAW-C01"]
    invest_codes = ["IMPL-A04", "FIN-B04", "LAW-C02"]
    bond_codes = ["IMPL-A05", "FIN-B05", "LAW-C03"]
    current_codes = ["IMPL-A06", "FIN-B06", "LAW-C04"]
    coverage_codes = ["FIN-B10"]
    all_codes = name_codes + invest_codes + bond_codes + current_codes + coverage_codes

    checks = []
    missing = []
    mismatch = []

    groups = [
        ("项目名称", name_codes, "text"),
        ("项目总投资", invest_codes, "num"),
        ("专项债券申请总额", bond_codes, "num"),
        ("本期发行金额", current_codes, "first_num"),
    ]
    for label, codes, mode in groups:
        absent = missing_codes(codes, values)
        if absent:
            missing.extend(absent)
            checks.append({"check": label, "status": "INSUFFICIENT",
                           "detail": "缺少或未取到指标：" + "、".join(absent)})
            continue
        raw = {code: (values.get(code) or {}).get("valueText") for code in codes}
        if mode == "text":
            normalized = {code: norm_text(raw[code]) for code in codes}
            ok = len(set(normalized.values())) == 1
        else:
            normalized = {code: first_num(raw[code]) for code in codes}
            base = next((x for x in normalized.values() if x is not None), None)
            ok = base is not None and all(same_number(base, x) for x in normalized.values())
        status = "PASS" if ok else "FAIL"
        if not ok:
            mismatch.append(label)
        checks.append({"check": label, "status": status, "values": raw,
                       "normalized": normalized})

    coverage_absent = missing_codes(coverage_codes, values)
    if coverage_absent:
        missing.extend(coverage_absent)
        checks.append({"check": "本息覆盖倍数", "status": "INSUFFICIENT",
                       "detail": "缺少 FIN-B10"})
    else:
        coverage = first_num((values.get("FIN-B10") or {}).get("valueText"))
        threshold = 1.2
        standard = str((rule_map.get(rule_code) or {}).get("l2") or "")
        match = re.search(r"不低于\s*(\d+(?:\.\d+)?)", standard)
        if match:
            threshold = float(match.group(1))
        ok = coverage is not None and coverage >= threshold
        checks.append({"check": "本息覆盖倍数阈值", "status": "PASS" if ok else "FAIL",
                       "value": coverage, "threshold": threshold,
                       "source": (values.get("FIN-B10") or {}).get("sourceDoc")})
        if not ok:
            mismatch.append("本息覆盖倍数")

    term = project.get("bondTerm")
    if term:
        checks.append({"check": "项目档案债券期限", "status": "INFO", "value": term,
                       "detail": "期限口径以发行补充说明及正式发行文件为准；指标库本轮未抽取期限编码。"})

    if mismatch:
        conclusion = "FAIL"
        basis = "关键要素比对发现不一致：" + "、".join(mismatch) + "。需退回核对材料口径。"
    elif missing:
        conclusion = "INSUFFICIENT"
        basis = "部分关键指标缺失或带缺失原因：" + "、".join(sorted(set(missing))) + "，现有证据不足。"
    else:
        conclusion = "PASS"
        basis = ("项目名称、总投资、申请发债总额、本期发行金额及本息覆盖倍数可相互印证；"
                 "实施方案/财评报告中本期与年度计划发行金额并存时，应以发行补充说明的本期口径为准。")
    return make_item(order, rule_code, rule_map, all_codes, values, defs,
                     conclusion, basis, checks)

def audit_seal(order, rule_code, rule_map, values, defs, materials):
    items = items_of(materials)
    completed = materials.get("completed") if isinstance(materials, dict) else None
    required = materials.get("requiredCount")
    uploaded_required = materials.get("uploadedRequiredCount")
    files = [{
        "fileName": x.get("fileName"),
        "requiredFlag": x.get("requiredFlag"),
        "uploadedFlag": x.get("uploadedFlag"),
    } for x in items]
    checks = [{
        "check": "必传材料上传",
        "status": "PASS" if completed else "INSUFFICIENT",
        "requiredCount": required,
        "uploadedRequiredCount": uploaded_required,
        "files": files,
    }, {
        "check": "印章/用印类型识别",
        "status": "INSUFFICIENT",
        "detail": "材料清单接口只返回上传状态，未返回印章检测结果；不能据此确认项目单位、主管部门、财政部门三类用印齐全。"
    }]
    basis = ("材料接口显示必传材料 %s/%s 已上传；但 Dify 当前通过后台工具接口未取得印章检测明细，"
             "用印规范性需调用解析/印章服务或人工核验原件。" % (uploaded_required, required))
    return make_item(order, rule_code, rule_map, [], values, defs,
                     "INSUFFICIENT", basis, checks, risk="MID")

def audit_name(order, rule_code, rule_map, values, defs, project):
    codes = ["IMPL-A01", "FIN-B01", "LAW-C01"]
    project_name = project.get("projectName")
    absent = missing_codes(codes, values)
    checks = []
    if absent:
        conclusion = "INSUFFICIENT"
        basis = "项目名称指标缺失：" + "、".join(absent)
        checks.append({"check": "名称抽取完整性", "status": "INSUFFICIENT", "missing": absent})
    else:
        names = {code: (values.get(code) or {}).get("valueText") for code in codes}
        expected = norm_text(project_name)
        normalized = {code: norm_text(name) for code, name in names.items()}
        ok = all(value == expected for value in normalized.values()) and expected != ""
        conclusion = "PASS" if ok else "FAIL"
        basis = ("项目档案与实施方案、财评报告、法律意见书名称一致。" if ok
                 else "项目名称与档案/材料抽取值不完全一致，需逐字核对。")
        checks.append({"check": "项目名称逐字一致性", "status": conclusion,
                       "projectName": project_name, "names": names,
                       "normalized": normalized})
    return make_item(order, rule_code, rule_map, codes, values, defs,
                     conclusion, basis, checks)

def audit_coverage(order, rule_code, rule_map, values, defs):
    codes = ["FIN-B10"]
    absent = missing_codes(codes, values)
    standard = str((rule_map.get(rule_code) or {}).get("l2") or "")
    threshold = 1.2
    match = re.search(r"不低于\s*(\d+(?:\.\d+)?)", standard)
    if match:
        threshold = float(match.group(1))
    if absent:
        conclusion = "INSUFFICIENT"
        basis = "未取得 FIN-B10 本息覆盖倍数，无法按规则阈值核验。"
        value = None
    else:
        item = values.get("FIN-B10") or {}
        value = first_num(item.get("valueText"))
        ok = value is not None and value >= threshold
        conclusion = "PASS" if ok else "FAIL"
        page_text = (" 第%s页" % item.get("sourcePage")) if item.get("sourcePage") else ""
        basis = ("财评报告指标值为 %s%s，高于参考线 %s；来源：%s%s。" % (
            item.get("valueText"), item.get("unit") or "", threshold,
            item.get("sourceDoc"), page_text)) if ok else \
            "本息覆盖倍数 %s 低于参考线 %s。" % (value, threshold)
    checks = [{"check": "本息覆盖倍数", "status": conclusion,
               "value": value, "threshold": threshold,
               "ruleStandard": standard}]
    return make_item(order, rule_code, rule_map, codes, values, defs,
                     conclusion, basis, checks)

def main(project_resp=None, material_resp=None, indicator_resp=None,
         value_resp=None, rule_resp=None, rule_codes=None):
    project = parse_body(project_resp)
    materials = parse_body(material_resp)
    indicator_payload = parse_body(indicator_resp)
    value_payload = parse_body(value_resp)
    rule_payload = parse_body(rule_resp)

    definitions = {x.get("code"): x for x in items_of(indicator_payload) if x.get("code")}
    values = value_map(items_of(value_payload))
    rules = {x.get("code"): x for x in items_of(rule_payload) if x.get("code")}
    requested = []
    for raw_code in split_codes(rule_codes):
        code = RULE_ALIASES.get(raw_code, raw_code)
        if code not in requested:
            requested.append(code)

    handlers = {
        "R-2026-062": lambda i, c: audit_consistency(i, c, rules, values, definitions, project),
        "R-2026-021": lambda i, c: audit_seal(i, c, rules, values, definitions, materials),
        "R-2026-063": lambda i, c: audit_name(i, c, rules, values, definitions, project),
        "R-2026-018": lambda i, c: audit_coverage(i, c, rules, values, definitions),
    }

    audit_items = []
    for index, code in enumerate(requested, start=1):
        handler = handlers.get(code)
        if handler:
            audit_items.append(handler(index, code))
        else:
            rule = rules.get(code) or {}
            audit_items.append(make_item(
                index, code, rules, [], values, definitions, "INSUFFICIENT",
                "Dify 工作流暂未配置规则 " + code + " 的确定性研判逻辑；已从规则库读取到元数据，需人工复核。",
                [{"check": "处理器", "status": "INSUFFICIENT",
                  "detail": "no deterministic handler in Dify workflow"}]))

    pass_count = sum(1 for x in audit_items if x["conclusion"] == "PASS")
    fail_count = sum(1 for x in audit_items if x["conclusion"] == "FAIL")
    insufficient_count = sum(1 for x in audit_items if x["conclusion"] == "INSUFFICIENT")
    if fail_count:
        conclusion, risk = "FAIL", "HIGH"
    elif insufficient_count:
        conclusion, risk = "INSUFFICIENT", "MID"
    else:
        conclusion, risk = "PASS", "LOW"

    summary = ("已通过后台接口读取指标库 %s 项定义、项目指标值 %s 项、规则库 %s 条有效规则；"
               "本次选取 %s 条规则：通过 %s、不通过 %s、依据不足 %s。" % (
                   len(definitions), len(values), len(rules), len(audit_items),
                   pass_count, fail_count, insufficient_count))

    lines = [
        "# 合肥新桥机场S1线（寿县建设段）Dify 初审结果",
        "",
        "- 项目：%s（%s）" % (project.get("projectName") or "—", project.get("projectCode") or "—"),
        "- 结论：%s；风险：%s" % (conclusion, risk),
        "- " + summary,
        "",
        "## 审核项",
    ]
    for item in audit_items:
        lines += [
            "",
            "### %s. %s（%s）" % (item["sort"], item["ruleName"] or item["ruleCode"], item["ruleCode"]),
            "- 库内口径：%s" % (item["reviewStandard"] or "—"),
            "- 结论：%s；风险：%s；规则版本：%s" % (
                item["conclusion"], item["riskLevel"], item["ruleVersion"] or "—"),
            "- 研判依据：%s" % item["basis"],
        ]
        if item["evidence"]:
            lines.append("- 指标证据：")
            for evidence in item["evidence"]:
                lines.append("  - `%s` %s = %s %s（来源：%s%s）" % (
                    evidence["code"], evidence["name"] or "", evidence["value"] or "缺失",
                    evidence["unit"] or "", evidence["sourceDoc"] or "—",
                    (" 第%s页" % evidence["sourcePage"]) if evidence.get("sourcePage") else ""))
    markdown = "\n".join(lines)

    report = {
        "project": {
            "id": project.get("id"),
            "code": project.get("projectCode"),
            "name": project.get("projectName"),
            "region": project.get("region"),
            "unit": project.get("unit"),
            "applyAmount": project.get("applyAmount"),
            "investAmount": project.get("investAmount"),
            "bondTerm": project.get("bondTerm"),
            "coverage": project.get("coverage"),
        },
        "dataSources": {
            "indicatorDefinitions": "/api/dify/tools/indicators",
            "projectIndicatorValues": "/api/dify/tools/projects/{id}/indicators",
            "effectiveRules": "/api/dify/tools/rules?status=EFFECTIVE",
            "projectDetail": "/api/dify/tools/projects/{id}",
            "materials": "/api/dify/tools/projects/{id}/materials",
        },
        "counts": {
            "indicatorDefinitions": len(definitions),
            "projectIndicatorValues": len(values),
            "effectiveRules": len(rules),
            "ruleCount": len(audit_items),
            "pass": pass_count,
            "fail": fail_count,
            "insufficient": insufficient_count,
        },
        "conclusion": conclusion,
        "riskLevel": risk,
        "summary": summary,
        "items": audit_items,
    }

    return {
        "conclusion": conclusion,
        "risk_level": risk,
        "summary": summary,
        "rule_count": len(audit_items),
        "indicator_def_count": len(definitions),
        "indicator_value_count": len(values),
        "pass_count": pass_count,
        "fail_count": fail_count,
        "insufficient_count": insufficient_count,
        "items_json": json.dumps(audit_items, ensure_ascii=False),
        "report_json": json.dumps(report, ensure_ascii=False),
        "markdown": markdown,
    }
'''

OUTPUT_SCHEMA = {
    "conclusion": {"type": "string", "children": None},
    "risk_level": {"type": "string", "children": None},
    "summary": {"type": "string", "children": None},
    "rule_count": {"type": "number", "children": None},
    "indicator_def_count": {"type": "number", "children": None},
    "indicator_value_count": {"type": "number", "children": None},
    "pass_count": {"type": "number", "children": None},
    "fail_count": {"type": "number", "children": None},
    "insufficient_count": {"type": "number", "children": None},
    "items_json": {"type": "string", "children": None},
    "report_json": {"type": "string", "children": None},
    "markdown": {"type": "string", "children": None},
}


def read_creds():
    env = {}
    for raw in CRED.read_text().splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        env[key.strip()] = value.strip().strip('"').strip("'")
    return env


def edge(source, target, source_type, target_type):
    return {
        "id": f"e-{source}-{target}",
        "source": source,
        "sourceHandle": "source",
        "target": target,
        "targetHandle": "target",
        "type": "custom",
        "data": {
            "sourceType": source_type,
            "targetType": target_type,
            "isInIteration": False,
            "isInLoop": False,
        },
    }


def http_node(node_id, title, desc, url, x, y=240):
    # 令牌通过 Dify 密钥型环境变量注入，图与导出的 DSL 中只有选择器模板。
    auth_header = "X-Dify-Tool-Token: {{#env." + TOOL_TOKEN_ENV_NAME + "#}}"
    return {
        "id": node_id,
        "type": "custom",
        "position": {"x": x, "y": y},
        "data": {
            "type": "http-request",
            "title": title,
            "desc": desc,
            "method": "get",
            "url": url,
            "authorization": {"type": "no-auth", "config": None},
            "headers": auth_header + "\nContent-Type: application/json",
            "params": "",
            "body": {"type": "none", "data": []},
            "timeout": {"connect": 10, "read": 30, "write": 30},
            "retry_config": {"max_retries": 2, "retry_interval": 200, "retry_enabled": True},
            "ssl_verify": False,
        },
    }


def build_graph():
    base = BACKEND_IN_DIFY + "/api/dify/tools"
    pid = "{{#start.project_id#}}"
    nodes = [
        {
            "id": "start",
            "type": "custom",
            "position": {"x": 40, "y": 260},
            "data": {
                "type": "start",
                "title": "开始",
                "desc": "输入专项债项目ID与待复核规则编码",
                "variables": [
                    {"variable": "project_id", "label": "项目ID", "type": "text-input",
                     "required": True, "max_length": 32, "options": []},
                    {"variable": "rule_codes", "label": "规则编码（逗号分隔，可空）",
                     "type": "text-input", "required": False, "max_length": 512, "options": []},
                ],
            },
        },
        http_node("http_project", "项目详情", "调用后台项目一户式接口",
                  f"{base}/projects/{pid}", 330),
        http_node("http_materials", "材料清单", "调用后台申报材料接口",
                  f"{base}/projects/{pid}/materials", 620),
        http_node("http_indicators", "指标库定义", "调用后台指标库接口获取具体指标定义",
                  f"{base}/indicators", 910),
        http_node("http_values", "项目指标值", "读取本次项目已入库的指标具体值",
                  f"{base}/projects/{pid}/indicators", 1200),
        http_node("http_rules", "规则库有效规则", "调用后台规则库接口获取评审口径",
                  f"{base}/rules?status=EFFECTIVE", 1490),
        {
            "id": "code_audit",
            "type": "custom",
            "position": {"x": 1780, "y": 260},
            "data": {
                "type": "code",
                "title": "指标规则 join 与初审研判",
                "desc": "按规则库口径、指标库定义和项目指标值生成审核项",
                "code_language": "python3",
                "variables": [
                    {"variable": "project_resp", "value_selector": ["http_project", "body"]},
                    {"variable": "material_resp", "value_selector": ["http_materials", "body"]},
                    {"variable": "indicator_resp", "value_selector": ["http_indicators", "body"]},
                    {"variable": "value_resp", "value_selector": ["http_values", "body"]},
                    {"variable": "rule_resp", "value_selector": ["http_rules", "body"]},
                    {"variable": "rule_codes", "value_selector": ["start", "rule_codes"]},
                ],
                "code": AUDIT_CODE,
                "outputs": OUTPUT_SCHEMA,
            },
        },
        {
            "id": "end",
            "type": "custom",
            "position": {"x": 2100, "y": 260},
            "data": {
                "type": "end",
                "title": "结束",
                "desc": "输出结构化初审结果和 Markdown",
                "outputs": [
                    {"variable": "conclusion", "value_selector": ["code_audit", "conclusion"]},
                    {"variable": "risk_level", "value_selector": ["code_audit", "risk_level"]},
                    {"variable": "summary", "value_selector": ["code_audit", "summary"]},
                    {"variable": "rule_count", "value_selector": ["code_audit", "rule_count"]},
                    {"variable": "indicator_def_count", "value_selector": ["code_audit", "indicator_def_count"]},
                    {"variable": "indicator_value_count", "value_selector": ["code_audit", "indicator_value_count"]},
                    {"variable": "pass_count", "value_selector": ["code_audit", "pass_count"]},
                    {"variable": "fail_count", "value_selector": ["code_audit", "fail_count"]},
                    {"variable": "insufficient_count", "value_selector": ["code_audit", "insufficient_count"]},
                    {"variable": "items_json", "value_selector": ["code_audit", "items_json"]},
                    {"variable": "report_json", "value_selector": ["code_audit", "report_json"]},
                    {"variable": "markdown", "value_selector": ["code_audit", "markdown"]},
                ],
            },
        },
    ]
    chain = [
        ("start", "http_project", "start", "http-request"),
        ("http_project", "http_materials", "http-request", "http-request"),
        ("http_materials", "http_indicators", "http-request", "http-request"),
        ("http_indicators", "http_values", "http-request", "http-request"),
        ("http_values", "http_rules", "http-request", "http-request"),
        ("http_rules", "code_audit", "http-request", "code"),
        ("code_audit", "end", "code", "end"),
    ]
    edges = [edge(*args) for args in chain]
    return {
        "nodes": nodes,
        "edges": edges,
        "viewport": {"x": 20, "y": 80, "zoom": 0.55},
    }


class DifyClient:
    def __init__(self, env):
        self.env = env
        self.base = env["DIFY_CONSOLE_BASE_URL"].rstrip("/")
        self.app_id = env["DIFY_APP_ID"]
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.csrf = None
        self.access = None

    def _request(self, method, url, payload=None, headers=None, timeout=60):
        data = None
        hdrs = headers or {}
        if payload is not None:
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            hdrs.setdefault("Content-Type", "application/json")
        req = urllib.request.Request(url, data=data, headers=hdrs, method=method)
        try:
            with self.opener.open(req, timeout=timeout) as resp:
                body = resp.read().decode("utf-8")
                return resp.status, body
        except urllib.error.HTTPError as e:
            body = e.read().decode("utf-8", "replace")
            return e.code, body

    def login(self):
        import base64
        password = base64.b64encode(self.env["DIFY_ADMIN_PASSWORD"].encode()).decode()
        code, body = self._request("POST", self.base + "/console/api/login", {
            "email": self.env["DIFY_ADMIN_EMAIL"],
            "password": password,
            "remember_me": True,
            "language": "zh-Hans",
        })
        if code != 200:
            raise RuntimeError(f"login failed {code}: {body[:300]}")
        for cookie in self.jar:
            if cookie.name == "csrf_token":
                self.csrf = cookie.value
            if cookie.name == "access_token":
                self.access = cookie.value
        if not self.access:
            raise RuntimeError("missing access_token cookie")

    def console_headers(self):
        headers = {"Authorization": "Bearer " + self.access}
        if self.csrf:
            headers["X-CSRF-Token"] = self.csrf
        return headers

    def draft(self):
        code, body = self._request(
            "GET", f"{self.base}/console/api/apps/{self.app_id}/workflows/draft",
            headers=self.console_headers())
        if code != 200:
            raise RuntimeError(f"get draft failed {code}: {body[:500]}")
        return json.loads(body)

    def environment_variables(self):
        url = (f"{self.base}/console/api/apps/{self.app_id}"
               "/workflows/draft/environment-variables")
        code, body = self._request("GET", url, headers=self.console_headers())
        if code != 200:
            raise RuntimeError(f"get environment variables failed {code}: {body[:500]}")
        return url, json.loads(body).get("items") or []

    def ensure_tool_env_variable(self, token):
        """创建或更新密钥型环境变量（patch 语义，保留应用内其他环境变量）。

        Dify 1.21 的 patch 契约要求每个 upsert 变量带稳定 id：已存在用服务端 id，
        新建由调用方生成 UUID（实测接受）。GET 会回显当前值，相同则跳过写入。
        """
        url, items = self.environment_variables()
        existing = next(
            (it for it in items if it.get("name") == TOOL_TOKEN_ENV_NAME), None)
        if existing and existing.get("value") == token \
                and existing.get("value_type") == "secret" \
                and (existing.get("description") or "") == TOOL_TOKEN_ENV_DESCRIPTION:
            print("env_variable up_to_date", TOOL_TOKEN_ENV_NAME)
            return

        variable_id = existing.get("id") if existing else str(uuid.uuid4())
        payload = {
            "environment_variables": [{
                "id": variable_id,
                "name": TOOL_TOKEN_ENV_NAME,
                "value_type": "secret",
                "value": token,
                "description": TOOL_TOKEN_ENV_DESCRIPTION,
            }],
            "patch": True,
            "deleted_environment_variable_ids": [],
        }
        code, body = self._request("POST", url, payload,
                                    headers=self.console_headers())
        if code != 200:
            raise RuntimeError(
                f"upsert environment variable failed {code}: {body[:1000]}")
        print("env_variable", "updated" if existing else "created",
              TOOL_TOKEN_ENV_NAME)

    def deploy(self):
        self.ensure_tool_env_variable(self.env["DIFY_TOOL_TOKEN"])
        current = self.draft()
        digest = current.get("hash")
        graph = build_graph()
        payload = {
            "graph": graph,
            "features": current.get("features") or {},
            "hash": digest,
            "force": False,
            "conversation_variables": current.get("conversation_variables") or [],
        }
        code, body = self._request(
            "POST", f"{self.base}/console/api/apps/{self.app_id}/workflows/draft",
            payload, headers=self.console_headers(), timeout=90)
        if code != 200:
            raise RuntimeError(f"save draft failed {code}: {body[:2000]}")
        saved = json.loads(body)
        print("draft_saved hash=", str(saved.get("hash"))[:12])

        pub_payload = {
            "marked_name": "S1项目专项债初审工作流",
            "marked_comment": "指标库、项目指标值、规则库均通过后台工具接口获取；按R-2026-062/021/063/018生成初审项；工具令牌由密钥环境变量注入",
        }
        code, body = self._request(
            "POST", f"{self.base}/console/api/apps/{self.app_id}/workflows/publish",
            pub_payload, headers=self.console_headers(), timeout=90)
        if code != 200:
            raise RuntimeError(f"publish failed {code}: {body[:2000]}")
        print("published")

    def run(self, inputs, timeout=180):
        url = self.env["DIFY_API_BASE_URL"].rstrip("/") + "/workflows/run"
        payload = {
            "inputs": inputs,
            "response_mode": "blocking",
            "user": "debt-audit-s1-e2e",
        }
        req = urllib.request.Request(
            url,
            data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
            headers={
                "Authorization": "Bearer " + self.env["DIFY_API_KEY"],
                "Content-Type": "application/json",
            },
            method="POST")
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.status, resp.read().decode("utf-8")
        except urllib.error.HTTPError as e:
            return e.code, e.read().decode("utf-8", "replace")


def http_get_json(url, token):
    req = urllib.request.Request(url, headers={"X-Dify-Tool-Token": token})
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.loads(resp.read().decode("utf-8"))


def local_test(project_id="15"):
    env = read_creds()
    base = BACKEND_LOCAL + "/api/dify/tools"
    token = env["DIFY_TOOL_TOKEN"]
    responses = {
        "project_resp": http_get_json(f"{base}/projects/{project_id}", token),
        "material_resp": http_get_json(f"{base}/projects/{project_id}/materials", token),
        "indicator_resp": http_get_json(f"{base}/indicators", token),
        "value_resp": http_get_json(f"{base}/projects/{project_id}/indicators", token),
        "rule_resp": http_get_json(f"{base}/rules?status=EFFECTIVE", token),
        "rule_codes": "",
    }
    namespace = {}
    exec(AUDIT_CODE, namespace)
    result = namespace["main"](**responses)
    print(json.dumps({k: v for k, v in result.items() if not k.endswith("_json")},
                     ensure_ascii=False, indent=2))
    report = json.loads(result["report_json"])
    print("\nITEMS:")
    for item in report["items"]:
        print(item["sort"], item["ruleCode"], item["conclusion"], "|", item["basis"][:180])
    Path("/tmp/s1-local-report.json").write_text(result["report_json"], encoding="utf-8")
    Path("/tmp/s1-local-report.md").write_text(result["markdown"], encoding="utf-8")


def main():
    action = sys.argv[1] if len(sys.argv) > 1 else "test"
    env = read_creds()
    if action == "test":
        local_test(sys.argv[2] if len(sys.argv) > 2 else "15")
    elif action == "deploy":
        client = DifyClient(env)
        client.login()
        client.deploy()
    elif action == "run":
        client = DifyClient(env)
        inputs = {"project_id": sys.argv[2] if len(sys.argv) > 2 else "15",
                  "rule_codes": ""}
        code, body = client.run(inputs)
        print("http", code)
        data = json.loads(body)
        print("workflow_status", (data.get("data") or {}).get("status") if isinstance(data, dict) else None)
        outputs = ((data.get("data") or {}).get("outputs") or {}) if isinstance(data, dict) else {}
        for key in ("conclusion", "risk_level", "summary", "rule_count",
                    "indicator_def_count", "indicator_value_count",
                    "pass_count", "fail_count", "insufficient_count"):
            print(f"{key}=", outputs.get(key))
        if outputs.get("report_json"):
            Path("/tmp/s1-dify-report.json").write_text(outputs["report_json"], encoding="utf-8")
        if outputs.get("markdown"):
            Path("/tmp/s1-dify-report.md").write_text(outputs["markdown"], encoding="utf-8")
        if code != 200 or (data.get("data") or {}).get("status") != "succeeded":
            print(body[:4000])
            sys.exit(2)
    else:
        raise SystemExit("usage: s1_dify_builder.py [test|deploy|run] [projectId]")


if __name__ == "__main__":
    main()
