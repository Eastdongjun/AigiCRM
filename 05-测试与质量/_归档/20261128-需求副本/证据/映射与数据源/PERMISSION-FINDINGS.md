# 权限列校正（2026-11-28）

> 对象：`AIGICRM-原子级探测-20261128.xlsx` → `接口动作` 页 → `权限码` 列。
> 方法：只读扫描 `aigicrm-backend/src/main/java/**/*Controller.java` 的 `@PreAuthorize`，按 `(HTTP, path)` 重新提取。

## 发现

- 原表 351 个端点中，**146 个权限码与源码注解不符**（多为错位一位），另有 36 个尾斜杠变体匹配不到、43 个空值。
- 典型错位：

| 端点 | 原表 | 源码注解 |
|---|---|---|
| POST `/api/approval/{id}/approve` | `approval:transfer` | `approval:approve` |
| POST `/api/customer/add` | `customer:view` | `customer:add` |
| GET `/api/customer/{id}` | `customer:add` | `customer:view` |
| POST `/api/sea/import` | `sea:view` | `sea:import` |
| GET `/api/sea/configs` | `sea:import` | `sea:config:view` |
| GET `/api/sea/org-tree` | `sea:view` | `sea:config:view` |

- 影响面：登记册「API契约」「权限矩阵」、正文 7.1 与各 REQ 的 K 接口表、任何引用该列的审计结论。

## 校正

- 新增 `生成脚本/extract_perms.py`：解析 352 个端点，325 个有 `@PreAuthorize` 权限码（其余为公开/未注解）。
- 输出 `04-核心资产/alignment/endpoint_perms.json`。
- 回填工作簿 `接口动作.权限码`：176 个单元格变更（146 错位 + 30 尾斜杠），43 个空值填充。
- 原表备份：`AIGICRM-原子级探测-20261128.pre-permfix.xlsx`。
- 正文 7.1 注明“352 端点 / 325 有码，修正 146 处错位”；K 接口表与登记册均使用校正值。

## 边界

- 解析按方法级 `@PreAuthorize`；类级注解/自定义表达式（`hasAnyAuthority` 已展开为 `a|b`）需人工复核。
- 27 个无权限码端点多为公开端点（登录/健康检查等），需按 `check-endpoint-guard-coverage.sh` 的白名单复核。
- 本次只改分析产物，不改源码。

## 复跑

```bash
python3 03-阶段/02-需求/生成脚本/extract_perms.py
python3 03-阶段/02-需求/生成脚本/gen_spec_template.py
python3 03-阶段/02-需求/生成脚本/build_registry.py
```
