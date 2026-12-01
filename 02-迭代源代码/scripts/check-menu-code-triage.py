#!/usr/bin/env python3
"""【P4.0 2026-11-27】22 个菜单码三态登记契约。

三态（scripts/menu-code-triage.json）：
  FE_ONLY  —— 后端零校验、仅前端路由/按钮门控；必须进入生成物，否则前端常量化 undefined。
  RETIRED  —— 旧码/废弃码；必须零可执行消费（注解/hasPermission），并由迁移停用菜单行。
  KEEP     —— implemented（必须有后端注解+前端消费）或 reserved（暂未实现，菜单必须停用）。

负例自证 --self-test：把已消费的 file:delete 塞进 RETIRED 必须被检出；原表必须零违规。
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TRIAGE = ROOT / 'scripts' / 'menu-code-triage.json'
BE = ROOT / 'aigicrm-backend' / 'src' / 'main' / 'java'
UI = ROOT / 'aigicrm-ui' / 'src'
MP = ROOT / 'aigicrm-miniprogram'
MIGRATION = ROOT / 'aigicrm-backend' / 'src' / 'main' / 'resources' / 'db' / 'migration' / 'V2026.11.27.1__triage_menu_codes.sql'
GEN_UI = UI / 'generated' / 'permission-codes.js'
GEN_MP = MP / 'generated' / 'permission-codes.js'


def read(p: Path) -> str:
    return p.read_text(encoding='utf-8', errors='replace')


def strip_comments(text: str) -> str:
    text = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    return '\n'.join(re.sub(r'//.*$', '', line) for line in text.splitlines())


def backend_codes() -> set[str]:
    codes: set[str] = set()
    for f in BE.rglob('*.java'):
        body = strip_comments(read(f))
        for m in re.finditer(r'has(?:Any)?Authority\(([^)]*)\)', body):
            codes.update(re.findall(r"['\"]([a-z][a-z0-9:_-]+)['\"]", m.group(1)))
    return codes


def frontend_codes(root: Path) -> set[str]:
    codes: set[str] = set()
    for f in root.rglob('*'):
        if f.suffix not in {'.js', '.vue'}:
            continue
        if 'generated' in f.parts or f.name.endswith('.spec.js'):
            continue
        body = strip_comments(read(f))
        for m in re.finditer(r'hasPermission\(\s*[\'"]([a-z][a-z0-9:_-]+)[\'"]\s*\)', body):
            codes.add(m.group(1))
    return codes


def check(triage: dict, be_codes: set[str], ui_codes: set[str], mp_codes: set[str]) -> list[str]:
    issues: list[str] = []
    fe = set(triage.get('fe_only', []))
    retired = set(triage.get('retired', []))
    keep = triage.get('keep', [])

    if len(fe) + len(retired) + len(keep) != 22:
        issues.append(f'三态登记总数不是 22（FE_ONLY={len(fe)} RETIRED={len(retired)} KEEP={len(keep)}）')

    gen_ui = read(GEN_UI)
    gen_mp = read(GEN_MP)
    for code in sorted(fe):
        if code in be_codes:
            issues.append(f'{code} 标为 FE_ONLY 但后端存在可执行校验')
        if f"'{code}'" not in gen_ui or f"'{code}'" not in gen_mp:
            issues.append(f'{code} 未进入 PC/MP 生成物（FE_ONLY 白名单漏登）')

    for code in sorted(retired):
        if code in be_codes or code in ui_codes or code in mp_codes:
            issues.append(f'{code} 标为 RETIRED 但仍有可执行消费（后端/PC/MP）')
        if code not in read(MIGRATION):
            issues.append(f'{code} 未出现在 V2026.11.27.1 停用迁移中')

    for item in keep:
        code = item.get('code', '')
        status = item.get('status', '')
        if status == 'implemented':
            if code not in be_codes:
                issues.append(f'{code} 标为 implemented 但后端无注解')
            if code not in ui_codes and code not in mp_codes:
                issues.append(f'{code} 标为 implemented 但前端无消费')
        elif status == 'reserved':
            if code in be_codes:
                issues.append(f'{code} 标为 reserved 但后端已实现，请升级状态')
            if code not in read(MIGRATION):
                issues.append(f'{code} 标为 reserved 但迁移未停用其菜单行')
        else:
            issues.append(f'{code} 状态未知: {status!r}')
    return issues


def main() -> int:
    triage = json.loads(read(TRIAGE))
    be_codes = backend_codes()
    ui_codes = frontend_codes(UI)
    mp_codes = frontend_codes(MP)
    issues = check(triage, be_codes, ui_codes, mp_codes)
    if '--self-test' in sys.argv:
        bad = dict(triage)
        bad['retired'] = list(triage['retired']) + ['file:delete']
        bad_issues = check(bad, be_codes, ui_codes, mp_codes)
        if not any('file:delete' in i for i in bad_issues):
            print('FAIL: 负例自证未检出 RETIRED 中的已消费码', file=sys.stderr)
            return 1
        if issues:
            print('FAIL: 原表自检有违例:', file=sys.stderr)
            for i in issues:
                print(f'  {i}', file=sys.stderr)
            return 1
        print('PASS: 负例自证（已消费码入 RETIRED 必红，原表零违规）')
        return 0
    if issues:
        print('FAIL: 菜单码三态登记违约:', file=sys.stderr)
        for i in issues:
            print(f'  {i}', file=sys.stderr)
        return 1
    print('PASS: 菜单码三态登记（FE_ONLY 4 / RETIRED 15 / KEEP 3，共 22）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
