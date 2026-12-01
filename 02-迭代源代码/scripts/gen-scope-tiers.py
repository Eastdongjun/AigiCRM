#!/usr/bin/env python3
# 【PERM-SCOPE-DELTA-20261202】数据范围档位生成物: 后端 DataScopeType 枚举 → 小程序常量文件。
# 三端各自手写档位文案(PC scopeMap / MP label-maps.dataScopeLabel / 后端枚举)是"配的和看的不一样"的来源之一。
# 运行期三端都读 /auth/info 下发的元数据(后端枚举单一源); 本生成物只做旧后端/元数据缺失时的兜底文案,
# 以及"后端枚举改了、前端文案必须跟着改"的机器闸(见 check-scope-tiers-generated.py)。
# 用法: gen-scope-tiers.py [--check]    --check 只比对不写, 生成物漂移退出 1
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ENUM = ROOT / "aigicrm-backend/src/main/java/com/aigicrm/common/enums/DataScopeType.java"
OUT_MP = ROOT / "aigicrm-miniprogram/generated/scope-tiers.js"
# 形态漂移守卫: 有效档位少于这个数说明抽取失灵(当前 11 档 + 1 个兼容常量)
MIN_TIERS = 11


def parse(text: str):
    """逐行匹配枚举常量 NAME("code", "label", "description", anchorOptional); 紧邻的上一非空行是 @Deprecated 则标记"""
    rows = []
    lines = text.splitlines()
    for i, line in enumerate(lines):
        m = re.match(
            r'\s*([A-Z][A-Z0-9_]+)\("([a-z_]+)",\s*"([^"]*)",\s*"([^"]*)",\s*(true|false)\)\s*[;,]', line)
        if not m:
            continue
        prev = next((l.strip() for l in reversed(lines[:i]) if l.strip()), "")
        rows.append({
            "name": m.group(1),
            "value": m.group(2),
            "label": m.group(3),
            "description": m.group(4),
            "anchorOptional": m.group(5) == "true",
            "deprecated": prev.startswith("@Deprecated"),
        })
    return rows


def render(rows) -> str:
    banner = "// 由 scripts/gen-scope-tiers.py 自动生成——禁止手改; 权威源=后端 DataScopeType 枚举(声明序=宽松度由宽到窄)。\n"
    out = banner + "// MP(CommonJS): const { SCOPE_TIERS, SCOPE_DEFAULT } = require('../generated/scope-tiers')\n"
    out += "// deprecated=true 的档位不可选, 只作为旧值兼容(如组织管理员通道的 org_and_children), 文案仍要能显示。\n"
    out += "const SCOPE_TIERS = Object.freeze([\n"
    for r in rows:
        out += ("  Object.freeze({ value: '%s', label: '%s', description: '%s', anchorOptional: %s, deprecated: %s }),\n"
                % (r["value"], r["label"], r["description"],
                   "true" if r["anchorOptional"] else "false", "true" if r["deprecated"] else "false"))
    out += "])\n"
    # 兜底档位 = 枚举里 anchorOptional=false 的最后一个(仅本人): 与 DataScopeType.fromCode(null) 同值
    default = next((r["value"] for r in reversed(rows) if not r["anchorOptional"]), "self")
    out += "const SCOPE_DEFAULT = '%s'\n" % default
    out += "module.exports = { SCOPE_TIERS, SCOPE_DEFAULT }\n"
    return out


def build() -> str:
    text = ENUM.read_text(encoding="utf-8")
    rows = parse(text)
    active = [r for r in rows if not r["deprecated"]]
    assert len(active) >= MIN_TIERS, "档位抽取失灵: 有效档位 %d 个(期望 ≥%d), 检查 DataScopeType 常量形态" % (len(active), MIN_TIERS)
    assert any(r["value"] == "self" for r in rows), "档位抽取失灵: 缺 self 档"
    return render(rows)


def main(argv):
    content = build()
    if "--check" in argv:
        current = OUT_MP.read_text(encoding="utf-8") if OUT_MP.exists() else ""
        if current != content:
            sys.stderr.write("FAIL: %s 与后端 DataScopeType 枚举漂移——运行 python3 scripts/gen-scope-tiers.py 重新生成\n" % OUT_MP.relative_to(ROOT))
            return 1
        print("PASS: 档位生成物与后端枚举一致(%s)" % OUT_MP.relative_to(ROOT))
        return 0
    OUT_MP.parent.mkdir(parents=True, exist_ok=True)
    OUT_MP.write_text(content, encoding="utf-8")
    print("已生成 %s" % OUT_MP.relative_to(ROOT))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
