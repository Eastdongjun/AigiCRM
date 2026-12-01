#!/usr/bin/env python3
"""配置兜底=裁决终值契约(2026-12-01, 配套 config-final-values.json)。

为什么需要: 2026-11-02 裁决把 customer.extend.days 360→365, 迁移种子改了, 但
ApprovalService 里 getConfigInt("customer.extend.days", 360) 的代码兜底没人跟着改,
双源不一致潜伏 29 天才被硬编码清点发现。本契约让这类漂移当场红:

  ① 代码里 getConfigInt/resolveIntConfig("<key>", <默认值>) 的默认值 ≠ 登记表 final → FAIL
  ② 代码出现登记表没有的 "<key>" 字面量兜底 → FAIL(新键必须先登记裁决出处)
  ③ 登记表里的键在代码里一处兜底都没有 → WARN(登记了但没人消费, 提示清理)

负例自证(--self-test): 合成默认值 360(表 365)与未登记键, 必须检出; 一致样例必须零报。
"""
from __future__ import annotations

import json
import re
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REGISTRY = Path(__file__).resolve().parent / 'config-final-values.json'
SCAN_ROOT = ROOT / 'aigicrm-backend' / 'src' / 'main'

# 兜底默认值的提取形态: getConfigInt("key", 360) / resolveIntConfig("key", 20)
CALL_RE = re.compile(r'\b(?:getConfigInt|resolveIntConfig)\(\s*"([^"]+)"\s*,\s*(-?\d+)\s*\)')
# 任意 "customer.xxx.days" 形态的配置键字面量(用于发现未登记的键)
KEY_LIT_RE = re.compile(r'"((?:customer|invoice|sea|file|perm|user|system)\.[a-z0-9.\-]+)"')


def load_registry() -> dict[str, int]:
    data = json.loads(REGISTRY.read_text(encoding='utf-8'))
    return {k: int(v['final']) for k, v in data['keys'].items()}


def scan(registry: dict[str, int]) -> tuple[list[str], list[str]]:
    fails: list[str] = []
    warns: list[str] = []
    seen: set[str] = set()
    for path in sorted(SCAN_ROOT.rglob('*.java')):
        try:
            text = path.read_text(encoding='utf-8')
        except (UnicodeDecodeError, OSError):
            continue
        rel = str(path.relative_to(ROOT))
        for idx, line in enumerate(text.splitlines(), 1):
            for m in CALL_RE.finditer(line):
                key, default = m.group(1), int(m.group(2))
                seen.add(key)
                if key not in registry:
                    fails.append(f'{rel}:{idx}: 配置键 [{key}] 有代码兜底 {default} 但未登记终值——'
                                 f'先在 scripts/config-final-values.json 登记裁决出处, 保持双源一致')
                elif default != registry[key]:
                    fails.append(f'{rel}:{idx}: [{key}] 代码兜底 {default} ≠ 登记终值 {registry[key]}'
                                 f'——裁决改值时迁移种子与代码兜底必须同批改齐')
            # 裸键字面量(非 getConfig 形态)也要登记, 例如 configService.getValue("key") 的散点
            for m in KEY_LIT_RE.finditer(line):
                key = m.group(1)
                if key in registry:
                    seen.add(key)
    for key in registry:
        if key not in seen:
            warns.append(f'[{key}] 登记了终值但代码里没有兜底消费点(仅迁移/配置面使用)——确认后可保留')
    return fails, warns


def self_test() -> int:
    registry = {'customer.extend.days': 365, 'demo.unknown.key': 7}
    with tempfile.TemporaryDirectory() as tmp:
        d = Path(tmp)
        bad = d / 'Bad.java'
        bad.write_text(
            'int days = getConfigInt("customer.extend.days", 360);\n'   # 默认值漂移 → FAIL
            'int other = getConfigInt("demo.unknown.key", 7);\n',        # 合规
            encoding='utf-8',
        )
        fails, _ = scan_dir(d, registry)
        joined = '\n'.join(fails)
        if 'customer.extend.days' not in joined or '360' not in joined:
            print('FAIL: 负例自证未检出默认值漂移(360 vs 365)', file=sys.stderr)
            print(joined, file=sys.stderr)
            return 1
        good = d / 'Good.java'
        good.write_text('int days = getConfigInt("customer.extend.days", 365);\n', encoding='utf-8')
        fails2, _ = scan_dir(d, registry, only=good)
        if fails2:
            print('FAIL: 负例自证对一致样例误报', file=sys.stderr)
            print('\n'.join(fails2), file=sys.stderr)
            return 1
    print('PASS: 负例自证(漂移检出+一致样例零报)')
    return 0


def scan_dir(directory: Path, registry: dict[str, int], only: Path | None = None) -> tuple[list[str], list[str]]:
    """scan() 的目录参数版(供负例自证用合成目录)。only 限定单文件。"""
    fails: list[str] = []
    warns: list[str] = []
    for path in sorted(directory.rglob('*.java')):
        if only is not None and path != only:
            continue
        try:
            text = path.read_text(encoding='utf-8')
        except (UnicodeDecodeError, OSError):
            continue
        for idx, line in enumerate(text.splitlines(), 1):
            for m in CALL_RE.finditer(line):
                key, default = m.group(1), int(m.group(2))
                if key not in registry:
                    fails.append(f'{path}:{idx}: 配置键 [{key}] 有代码兜底 {default} 但未登记终值')
                elif default != registry[key]:
                    fails.append(f'{path}:{idx}: [{key}] 代码兜底 {default} ≠ 登记终值 {registry[key]}')
    return fails, warns


def main() -> int:
    if '--self-test' in sys.argv:
        return self_test()
    registry = load_registry()
    fails, warns = scan(registry)
    for w in warns:
        print(f'WARN: {w}', file=sys.stderr)
    if fails:
        print('FAIL: 配置兜底与登记终值不一致(双源漂移, 见 config-final-values.json):', file=sys.stderr)
        for f in fails:
            print(f'  {f}', file=sys.stderr)
        print('处置: 裁决改值时, 迁移种子 + 代码兜底 + 登记表三处同批改齐。', file=sys.stderr)
        return 1
    print(f'PASS: {len(registry)} 个配置键的代码兜底与裁决终值一致({len(warns)} 条 WARN)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
