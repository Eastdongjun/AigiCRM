# 需求规格书交付清单（2026-11-28）

> 复制自：`/Users/dongjun/东来/Agent/05-领域/01-工程/10-项目/aigicrm/03-阶段/02-需求/`
> 状态：Draft（静态还原，运行态未验）；ALIGNED = 0；L4 BLOCKED。
> 说明：本目录是交付副本；生成脚本内的路径指向 Agent 项目原目录，若要在此重跑需先改路径。

## 交付文件

| 文件 | 大小 | SHA256（前16位） |
|---|---|---|
| `README.md` | 7 KB | `a42921761264843d` |
| `生成脚本/build_check_xlsx.py` | 13 KB | `93b5cba44f2081b6` |
| `生成脚本/build_registry.py` | 40 KB | `d75f25da592e9306` |
| `生成脚本/extract_perms.py` | 3 KB | `b3a1112bc9928014` |
| `生成脚本/gen_spec.py` | 28 KB | `c83751e38a326ef0` |
| `生成脚本/gen_spec_nl.py` | 32 KB | `337d125d75f35d85` |
| `生成脚本/gen_spec_template.py` | 76 KB | `4a8bdb87d25dccd4` |
| `生成脚本/md2html.py` | 7 KB | `7211090a30d9a74a` |
| `证据/数据源/AIGICRM-原子级探测-20261128.xlsx` | 285 KB | `499579c944467cba` |
| `证据/数据源/AIGICRM-差异总表-20261128.xlsx` | 24 KB | `026c5930768dc93b` |
| `证据/数据源/AIGICRM-行为剧本-全模块-20261128.xlsx` | 32 KB | `9c4c119af1872af1` |
| `证据/数据源/AIGICRM-需求功能总表-20261128.xlsx` | 190 KB | `2dcccdc19b34911e` |
| `证据/映射与数据源/PERMISSION-FINDINGS.md` | 2 KB | `0d7df194d3ca1ac7` |
| `证据/映射与数据源/decisions.yaml` | 30 KB | `3c3c679a713dd387` |
| `证据/映射与数据源/endpoint_perms.json` | 34 KB | `42c73481f3a462c3` |
| `证据/映射与数据源/feat.yaml` | 85 KB | `f33e58d63bfb7c43` |
| `证据/映射与数据源/links.yaml` | 177 KB | `a5d44278b5c0f0e2` |
| `证据/映射与数据源/req.yaml` | 150 KB | `306c6cb0507a2dcf` |
| `证据/映射与数据源/scene_features.yaml` | 17 KB | `2f30b10af59913d5` |
| `需求登记册-AIGICRM-v1.xlsx` | 426 KB | `16b502c34b2cc644` |
| `需求规格书-AIGICRM-v1-自然语言版.html` | 349 KB | `030d1219878da11f` |
| `需求规格书-AIGICRM-v1-自然语言版.md` | 300 KB | `8e350c2bfcd24bec` |
| `需求规格书-AIGICRM-v1.html` | 1.12 MB | `b9aafdf93d38bba7` |
| `需求规格书-AIGICRM-v1.md` | 887 KB | `e6d9d0102abb8bcc` |
| `需求逐条核对-AIGICRM-20261128.xlsx` | 43 KB | `3292de02e78b402a` |

## 证据与数据源

- `证据/映射与数据源/scene_features.yaml`：56 场景→功能点/接口/涉及表的人工核对映射。
- `证据/映射与数据源/endpoint_perms.json`：352 端点按 Controller `@PreAuthorize` 提取的权限码。
- `证据/映射与数据源/req.yaml|feat.yaml|links.yaml|decisions.yaml`：106 条款需求、92 功能点、367 链接、42 裁决。
- `证据/数据源/`：行为剧本（56 场景）、原子级探测（352 接口/783 字段/1081 列/472 规则/563 提示/25 状态机）、差异总表（45 条）、需求功能总表。

## 边界

- 本副本不是发布结论；所有需求只到 L2 静态证据，L3/L4 未取得。
- 条款缺口：PROF-01 应用中心；模块级工作台/统计分析/个人中心无条款级 REQ。
- P1 未闭环：DEC-020 private 边界、DEC-024 审批空范围、DEC-018 H5 票撤权、DEC-042 发布 BLOCKED。
