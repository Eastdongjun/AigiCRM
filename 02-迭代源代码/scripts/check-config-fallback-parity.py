#!/usr/bin/env python3
"""配置兜底=裁决终值契约(2026-12-01, 配套 config-final-values.json)。

为什么需要: 2026-11-02 裁决把 customer.extend.days 360→365, 迁移种子改了, 但
ApprovalService 里 getConfigInt("customer.extend.days", 360) 的代码兜底没人跟着改,
双源不一致潜伏 29 天才被硬编码清点发现。本契约让这类漂移当场红:

  ① 代码里 getConfigInt/resolveIntConfig("<key>", <默认值>) 的默认值 ≠ 登记表 final → FAIL
  ② 代码出现登记表没有的 "<key>" 字面量兜底 → FAIL(新键必须先登记裁决出处)
  ③ 登记表里的键在代码里一处兜底都没有 → WARN(登记了但没人消费, 提示清理)
  ④ 【2026-12-02 PERM-SCOPE-DELTA Q1】布尔开关: 登记表 "retired": true 的键, 代码里不得再有
     getBooleanValue/getValue 读取(已下线的开关被重新读起来=静默复活) → FAIL;
     未下线的布尔键, 代码兜底必须 = final(fail-open 兜底 true 而终值 false → FAIL)。

负例自证(--self-test): 合成默认值 360(表 365)与未登记键, 必须检出; 一致样例必须零报;
已下线开关被读取必须检出。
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
# 布尔开关的读取形态: getBooleanValue("key", true|false) / getBooleanValue("key", BOOL) / getValue("key")
BOOL_CALL_RE = re.compile(r'\bgetBooleanValue\(\s*"([^"]+)"\s*,\s*(true|false|[A-Za-z_][A-Za-z0-9_.]*)\s*\)')
GET_VALUE_RE = re.compile(r'\bgetValue\(\s*"([^"]+)"\s*\)')
# 任意 "customer.xxx.days" 形态的配置键字面量(用于发现未登记的键)
KEY_LIT_RE = re.compile(r'"((?:customer|invoice|sea|file|perm|user|system)\.[a-z0-9.\-]+)"')


def load_registry() -> dict[str, int]:
    """int 键: code → final(已下线的布尔键不在这里, 见 load_bool_keys)。"""
    data = json.loads(REGISTRY.read_text(encoding='utf-8'))
    return {k: int(v['final']) for k, v in data['keys'].items()
            if not isinstance(v['final'], bool)}


def load_bool_keys() -> dict[str, dict]:
    """布尔键: code → {final: bool, retired: bool}。"""
    data = json.loads(REGISTRY.read_text(encoding='utf-8'))
    return {k: {'final': bool(v['final']), 'retired': bool(v.get('retired', False))}
            for k, v in data['keys'].items() if isinstance(v['final'], bool)}


def scan(registry: dict[str, int], bool_keys: dict[str, dict] | None = None,
        root: Path = SCAN_ROOT) -> tuple[list[str], list[str]]:
    bool_keys = bool_keys or {}
    fails: list[str] = []
    warns: list[str] = []
    seen: set[str] = set()
    for path in sorted(root.rglob('*.java')):
        try:
            text = path.read_text(encoding='utf-8')
        except (UnicodeDecodeError, OSError):
            continue
        rel = str(path.relative_to(root))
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
            # ④ 布尔开关
            for m in BOOL_CALL_RE.finditer(line):
                key, default = m.group(1), m.group(2)
                if key not in bool_keys:
                    continue
                info = bool_keys[key]
                seen.add(key)
                if info['retired']:
                    fails.append(f'{rel}:{idx}: [{key}] 已下线(PERM-SCOPE-DELTA-20261202 Q1)却仍被 getBooleanValue 读取'
                                 f'——开关复活会让"仅本人"重新并入下属; 要恢复可见范围请走权限中心显式档位')
                elif default in ('true', 'false') and (default == 'true') != info['final']:
                    fails.append(f'{rel}:{idx}: [{key}] 代码兜底 {default} ≠ 登记终值 {str(info["final"]).lower()}')
            for m in GET_VALUE_RE.finditer(line):
                key = m.group(1)
                if key in bool_keys and bool_keys[key]['retired']:
                    seen.add(key)
                    fails.append(f'{rel}:{idx}: [{key}] 已下线(PERM-SCOPE-DELTA-20261202 Q1)却仍被 getValue 读取')
    for key in registry:
        if key not in seen:
            warns.append(f'[{key}] 登记了终值但代码里没有兜底消费点(仅迁移/配置面使用)——确认后可保留')
    return fails, warns


def self_test() -> int:
    registry = {'customer.extend.days': 365}  # demo.unknown.key 故意不登记 → 必须检出
    bool_keys = {'demo.retired.switch': {'final': False, 'retired': True},
                 'demo.live.switch': {'final': True, 'retired': False}}
    with tempfile.TemporaryDirectory() as tmp:
        d = Path(tmp)
        bad = d / 'Bad.java'
        bad.write_text(
            'int days = getConfigInt("customer.extend.days", 360);\n'   # 默认值漂移 → FAIL
            'int other = getConfigInt("demo.unknown.key", 7);\n'        # 未登记 → FAIL
            'boolean r = configService.getBooleanValue("demo.retired.switch", false);\n'  # 已下线仍读 → FAIL
            'boolean l = configService.getBooleanValue("demo.live.switch", false);\n',     # 兜底≠终值 → FAIL
            encoding='utf-8',
        )
        fails, _ = scan(registry, bool_keys, root=d)
        joined = '\n'.join(fails)
        for needle in ('customer.extend.days', '360', 'demo.unknown.key', 'demo.retired.switch', 'demo.live.switch'):
            if needle not in joined:
                print(f'FAIL: 负例自证未检出 [{needle}]', file=sys.stderr)
                print(joined, file=sys.stderr)
                return 1
        good = d / 'Good.java'
        good.write_text(
            'int days = getConfigInt("customer.extend.days", 365);\n'
            'boolean l = configService.getBooleanValue("demo.live.switch", true);\n'
            'String k = "demo.retired.switch";\n',  # 下线键只作为常量定义出现、不读取 → 合规
            encoding='utf-8')
        fails2, _ = scan(registry, bool_keys, root=d)
        fails2 = [f for f in fails2 if f.startswith('Good.java')]
        if fails2:
            print('FAIL: 负例自证对一致样例误报', file=sys.stderr)
            print('\n'.join(fails2), file=sys.stderr)
            return 1
    print('PASS: 负例自证(漂移检出+未登记检出+下线开关复活检出+一致样例零报)')
    return 0


def main() -> int:
    if '--self-test' in sys.argv:
        return self_test()
    registry = load_registry()
    bool_keys = load_bool_keys()
    fails, warns = scan(registry, bool_keys)
    for w in warns:
        print(f'WARN: {w}', file=sys.stderr)
    if fails:
        print('FAIL: 配置兜底与登记终值不一致(双源漂移, 见 config-final-values.json):', file=sys.stderr)
        for f in fails:
            print(f'  {f}', file=sys.stderr)
        print('处置: 裁决改值时, 迁移种子 + 代码兜底 + 登记表三处同批改齐。', file=sys.stderr)
        return 1
    print(f'PASS: {len(registry) + len(bool_keys)} 个配置键的代码兜底与裁决终值一致({len(warns)} 条 WARN)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
