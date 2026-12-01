#!/usr/bin/env python3
# 【PERM-SCOPE-DELTA-20261202】档位生成物独立真值契约(照 check-permission-codes-generated.sh 的"双源互证"做法)。
# 旧形态缺陷("自指恒 PASS"): 只重跑生成器再 diff——生成器抽取失灵时生成物同样缺档, diff 恒空恒绿。
# 本契约两道独立真值, 都不是生成器那段逐行正则:
#   ① 码集: 后端保存入口接受的档位码 RolePermScopeService.VALID_SCOPES(手维护集合) ⊆ 生成物码集 ∪ 旧别名 dept_and_children;
#   ② 文案: 在枚举常量区用"区间 + 串扫描"独立抽出 (code,label,description,anchorOptional,deprecated) 元组, 与生成物逐档比对。
# 另有一条新鲜度闸由 dev-verify 单独跑: gen-scope-tiers.py --check(重跑生成器 diff 须空)。
# 用法: check-scope-tiers-generated.py [--self-test]   自证: 构造三种漂移必须被抓出, 否则退出 1
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ENUM = ROOT / "aigicrm-backend/src/main/java/com/aigicrm/common/enums/DataScopeType.java"
ROLE_PERM = ROOT / "aigicrm-backend/src/main/java/com/aigicrm/module/system/service/RolePermScopeService.java"
GEN = ROOT / "aigicrm-miniprogram/generated/scope-tiers.js"
LEGACY_ALIAS = {"dept_and_children"}


def truth_from_enum(text: str):
    """独立抽取: 先定位枚举常量区(enum 名之后到第一个常量结束的分号), 再在区内扫描四元组; @Deprecated 按出现位置归属到下一个元组。
    注意: 常量区以"括号深度为 0 的分号"结束——枚举常量的 Javadoc 里不要写 ASCII 括号/分号(用全角), 否则区间被截断→本契约红(fail-closed)。"""
    start = text.index("{", text.index("enum DataScopeType")) + 1
    body = text[start:]
    depth = 0
    end = len(body)
    for i, ch in enumerate(body):
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
        elif ch == ";" and depth == 0:
            end = i
            break
    region = body[:end]
    tuples = []
    for m in re.finditer(r'"([a-z_]+)",\s*"([^"]+)",\s*"([^"]*)",\s*(true|false)', region):
        # 元组前面是 "@Deprecated? NAME(" 形式的常量头; 有 @Deprecated 时它紧贴在常量名之前
        before = region[:m.start()]
        deprecated = re.search(r"@Deprecated\s+[A-Z][A-Z0-9_]*\(\s*$", before) is not None
        tuples.append((m.group(1), m.group(2), m.group(3), m.group(4) == "true", bool(deprecated)))
    return tuples


def generated_tuples(text: str):
    return [(m.group(1), m.group(2), m.group(3), m.group(4) == "true", m.group(5) == "true")
            for m in re.finditer(r"\{ value: '([a-z_]+)', label: '([^']+)', description: '([^']*)', anchorOptional: (true|false), deprecated: (true|false) \}", text)]


def valid_scopes(text: str):
    consts = dict(re.findall(r'String\s+(LIT_[A-Z0-9_]+)\s*=\s*"([^"]*)"', text))
    block = re.search(r"Set<String> VALID_SCOPES = java\.util\.Set\.of\((.*?)\);", text, re.S)
    if not block:
        return None
    codes = set()
    for tok in re.findall(r'"([^"]+)"|(LIT_[A-Z0-9_]+)', block.group(1)):
        lit, const = tok
        codes.add(lit if lit else consts[const])
    return codes


def diff(truth, gen):
    problems = []
    if truth != gen:
        for t in truth:
            if t not in gen:
                problems.append("生成物缺档或文案不符: %r" % (t,))
        for g in gen:
            if g not in truth:
                problems.append("生成物多档或文案不符: %r" % (g,))
    return problems


def check_codes(gen_tuples, valid) -> list:
    if valid is None:
        return ["VALID_SCOPES 抽取为空(RolePermScopeService 形态漂移?)"]
    gen_codes = {t[0] for t in gen_tuples}
    problems = []
    for c in sorted(valid - gen_codes - LEGACY_ALIAS):
        problems.append("后端可保存的档位码不在生成物: %s" % c)
    for c in sorted(gen_codes - valid):
        problems.append("生成物有而后端不接受的档位码: %s" % c)
    return problems


def self_test(enum_text, gen_text, valid) -> int:
    """三种漂移: 改文案 / 删一档 / 后端词表多一档——都必须被抓出, 否则扫描器假绿"""
    failures = 0
    cases = [
        ("改文案", enum_text, gen_text.replace("label: '本大区',", "label: '大区',"), valid),
        ("删一档", enum_text, re.sub(r"  Object\.freeze\(\{ value: 'direct'.*\n", "", gen_text), valid),
        ("后端词表多一档", enum_text, gen_text, valid | {"galaxy"}),
    ]
    for name, e, g, v in cases:
        caught = diff(truth_from_enum(e), generated_tuples(g)) or check_codes(generated_tuples(g), v)
        if caught:
            print("  自证[%s]: 已抓出 -> %s" % (name, caught[0]))
        else:
            failures += 1
            print("  自证[%s]: 未抓出(扫描器假绿)" % name, file=sys.stderr)
    # 正向用例: 未变异时必须零差异(否则真值抽取本身坏了)
    clean = diff(truth_from_enum(enum_text), generated_tuples(gen_text)) + check_codes(generated_tuples(gen_text), valid)
    if clean:
        failures += 1
        print("  自证[正向]: 未变异却有差异 -> %s" % clean[0], file=sys.stderr)
    return failures


def main(argv) -> int:
    if not GEN.exists():
        print("FAIL: 生成物缺失: %s(先运行 python3 scripts/gen-scope-tiers.py)" % GEN.relative_to(ROOT), file=sys.stderr)
        return 1
    enum_text = ENUM.read_text(encoding="utf-8")
    gen_text = GEN.read_text(encoding="utf-8")
    valid = valid_scopes(ROLE_PERM.read_text(encoding="utf-8"))
    if "--self-test" in argv:
        failures = self_test(enum_text, gen_text, valid)
        if failures:
            print("FAIL: 档位生成物契约自证失败(%d 项未抓出/正向误报)" % failures, file=sys.stderr)
            return 1
        print("PASS: 档位生成物契约自证(改文案/删档/词表多档 均被抓出, 正向零差异)")
        return 0
    truth = truth_from_enum(enum_text)
    gen = generated_tuples(gen_text)
    if len([t for t in truth if not t[4]]) < 11:
        print("FAIL: 独立真值抽取的有效档位不足 11(枚举形态漂移?)", file=sys.stderr)
        return 1
    problems = diff(truth, gen) + check_codes(gen, valid)
    if problems:
        for p in problems:
            print("FAIL: " + p, file=sys.stderr)
        print("FAIL: 档位生成物与独立真值漂移——修复 gen-scope-tiers.py 后重新生成", file=sys.stderr)
        return 1
    active = len([t for t in gen if not t[4]])
    print("PASS: 档位生成物=独立真值(%d 档有效, 码集与后端 VALID_SCOPES 一致)" % active)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
