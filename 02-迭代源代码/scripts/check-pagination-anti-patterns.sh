#!/bin/bash
# 分页反模式扫描器（AIGICRM 前端）
# 发现并阻止分页最佳实践违规，接入 pre-delivery-check。
# 反模式:
#   A. 筛选 @change/@keyup.enter 调 loadData 但不先重置 current/pageNum → 翻页后筛选显示错误页
#   B. 后端分页(服务端 total) 页面里 .filter() 本地过滤 records → total 与显示不一致
#   C. el-table/v-for 大列表页无分页（提示）
set -uo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# 被扫的视图目录。AIGI_PAGINATION_SRC 只给行为测试(test-pagination-anti-patterns-path-safety.sh)喂夹具用, 平时不用设。
SRC="${AIGI_PAGINATION_SRC:-$ROOT/aigicrm-ui/src/views}"
COMPOSABLES="$ROOT/aigicrm-ui/src/composables"
FAIL=0
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[0;33m'; NC='\033[0m'

echo "== 分页反模式扫描 =="
# 【2026-12-12】分页条也可以是公共组件 ProTable（表格 + 分页条，PAGE-SKELETON-PROTABLE-CRUDDIALOG-DELTA）：页面里不再有 el-pagination 这几个字。
#  带了它的页面同样算「有分页器的页面」；它自己的 @change 和 el-pagination 的一样不当成筛选查。
PAGER_TAG='(<el-pagination|<ProTable)([[:space:]/>]|$)'
if [ ! -d "$SRC" ]; then
  echo -e "${RED}  ❌ 前端视图目录不存在: $SRC${NC}"
  exit 1
fi

# 反模式 A: 筛选 @change/@keyup.enter 绑筛选函数且函数未重置页码（仅对"有分页"页面生效）
# 函数名匹配"筛选/搜索"语义：load*/search*/doSearch/onXxxFilterChange/handleXxxFilter* 等，
# 不匹配弹窗级联类 handler（如 onOrgChange——那是编辑表单选组织的，不是列表筛选）。
while IFS= read -r f; do
  has_pager=$(grep -c -E "$PAGER_TAG" "$f")
  [ "$has_pager" = "0" ] && continue
  while IFS= read -r record; do
    ln="${record%%:*}"
    line="${record#*:}"
    # 分页组件自己的 @change 本来就保留当前页（el-pagination 的，或带分页条的 ProTable 的），不查。
    # Vue 属性可以跨行（还可能带冒号），所以看一小段源码窗口，不按冒号拆事件文字。
    component_start=$((ln-2)); [ "$component_start" -lt 1 ] && component_start=1
    sed -n "${component_start},${ln}p" "$f" | grep -q -E "$PAGER_TAG" && continue
    # 该行±10行内有分页器的，也当作是分页器的 @change
    start=$((ln-10)); [ $start -lt 1 ] && start=1
    end=$((ln+10))
    if sed -n "${start},${end}p" "$f" | grep -q -E "$PAGER_TAG"; then
      continue
    fi
    fn=$(echo "$line" | grep -oE 'load[A-Za-z]*|searchFiles|doSearch|on[A-Z][A-Za-z]*Filter[A-Za-z]*|handle[A-Z][A-Za-z]*(Filter|Search)[A-Za-z]*' | head -1)
    if [ -n "$fn" ]; then
      defline=$(grep -n "function $fn\b\|const $fn =" "$f" | head -1 | cut -d: -f1)
      if [ -n "$defline" ]; then
        # 【2026-11-25】显式归类: 不分页的加载函数(不带页码参数、不喂任何分页列表)只有写了
        #   `pagination-audit: no-pager 理由` 才放行, 而且必须写在定义行本身, 或紧贴定义的上一行且那一行是纯注释。
        #   不写就照旧要查, 所以不会被默认放过; 写在别的函数那一行的行尾不算。
        if sed -n "${defline}p" "$f" | grep -qF 'pagination-audit: no-pager'; then
          continue
        fi
        if [ "$defline" -gt 1 ] && sed -n "$((defline-1))p" "$f" | grep -qE '^[[:space:]]*(//|/\*|\*)' \
          && sed -n "$((defline-1))p" "$f" | grep -qF 'pagination-audit: no-pager'; then
          continue
        fi
        # 页码变量名覆盖 current/pageNum/page 三种常见命名
        has_reset=$(sed -n "${defline},$((defline+15))p" "$f" | grep -cE "(current|pageNum|page)(\.value)?\s*=\s*1\b")
        if [ "$has_reset" = "0" ]; then
          echo -e "${RED}  [A] $f:$ln 筛选 @change=$fn 未重置页码 → 翻页后筛选显示错误页${NC}"
          FAIL=1
        fi
      fi
    fi
  done < <(grep -nE '@(change|keyup\.enter)="(load|search|doSearch|on[A-Z][A-Za-z]*Filter[A-Za-z]*|handle[A-Z][A-Za-z]*(Filter|Search)[A-Za-z]*)[A-Za-z]*"' "$f" 2>/dev/null || true)
done < <(find "$SRC" -name "*.vue" | grep -v "\.bak")

# 反模式 B: 服务端分页(total.value = res...total) + 本地过滤覆盖展示数据 → total 与显示不一致
# 只抓两类真反模式：
#   B1: records.filter(...) —— records 是服务端分页返回的记录，对它过滤必然 total 错
#   B2: 赋值形态 xxx = xxx.filter(...) / xxx.value = xxx.value.filter(...) —— 过滤结果覆盖展示数据源
# 不抓统计用途：模板 {{ tableData.filter(...).length }}、const sameOffice = tableData.value.filter(...)
# （对当前数据做统计/辅助计算是合法的，不污染分页 total）。
while IFS= read -r f; do
  has_server_total=$(grep -cE "total(\.value)?\s*=\s*res\.data[^;]*\.total|total(\.value)?\s*=\s*res\.data\?" "$f")
  if [ "$has_server_total" -gt "0" ]; then
    # B1: records.filter 读取（排除 {{ }} 模板内的统计）
    b1=$(grep -nE "records\.filter\(" "$f" | grep -v "{{" | head -2)
    # B2: 过滤结果赋值覆盖数据源（表驱动数据）
    b2=$(grep -nE "(tableData|list|data|records)(\.value)?\s*=\s*(tableData|list|data|records)(\.value)?\.filter\(" "$f" | head -2)
    if [ -n "$b1" ] || [ -n "$b2" ]; then
      echo -e "${RED}  [B] $f: 服务端分页页面本地 .filter() 覆盖展示数据 → total 与显示不一致${NC}"
      [ -n "$b1" ] && echo "$b1" | while read -r h; do echo "       $h"; done
      [ -n "$b2" ] && echo "$b2" | while read -r h; do echo "       $h"; done
      FAIL=1
    fi
  fi
done < <(find "$SRC" -name "*.vue" | grep -v "\.bak")

# 反模式 C: 大列表页无分页（提示，不阻塞）
while IFS= read -r f; do
  has_table=$(grep -c "el-table" "$f")
  has_vfor=$(grep -c "v-for" "$f")
  has_pager=$(grep -c -E "$PAGER_TAG" "$f")
  if [ "$has_table" -gt "0" ] && [ "$has_vfor" -gt "2" ] && [ "$has_pager" = "0" ]; then
    base=$(basename "$f" .vue)
    case "$base" in
      role|group|position|dept|org|rule|config|approvalConfig|incentiveCategory|login|add|detail|overview|ForgotPasswordDialog)
        continue;;
    esac
    echo -e "${YELLOW}  [C][提示] $f: 列表页无分页(数据量小可接受,增长后需加)${NC}"
  fi
done < <(find "$SRC" -name "*.vue" | grep -v "\.bak")

# 反模式 D: 默认分页 size 与 page-sizes 首选项不一致（2026-08-10 人员管理教训）
# 用户报"人员管理只有15条": useUserList 默认 size=15 但 UserPager page-sizes=[30,50,100] 不一致,
# 导致默认每页15条, 数据多时翻页/误以为数据少。检查: 有 el-pagination 的页面/共享文件里
# 若 page-sizes 不含其默认 size, 即命中。
echo "  [D] 默认分页 size 与 page-sizes 首选项一致性检查"
# 扫描所有含 el-pagination 的页面及其依赖的 composable(共享分页状态文件)
while IFS= read -r f; do
  has_pager=$(grep -c "el-pagination" "$f")
  [ "$has_pager" = "0" ] && continue
  # 提取 page-sizes 首选项
  ps=$(grep -oE 'page-sizes="\[[0-9, ]+\]"' "$f" | head -1 | grep -oE '[0-9]+' | head -1)
  [ -z "$ps" ] && continue
  # 提取默认 size —— 以 el-pagination 实际绑定的 page-size 变量为准。
  # 实现: 页面取 `v-model:page-size="X"` 的变量名 X(常见 query.size / pageSize),
  #       在页面或共享 composable 中找 X 的默认值(ref(N) 或 query={size:N})。
  # 排除: 模板 :size="...", CSS font-size/line-height 等。
  size_def=""
  # 1. 取绑定变量名
  var=$(grep -oE 'v-model:page-size="[A-Za-z0-9_.]+"' "$f" | grep -oE '"[A-Za-z0-9_.]+"' | tr -d '"' | head -1)
  # 2. 找变量默认值所在文件: 页面自身或引用的 composable
  def_src="$f"
  if ! grep -qE "(const|let|var)[[:space:]]+${var}[[:space:]]*=" "$f"; then
    comp=$(grep -oE "use[A-Za-z]+List|injectUserList|use[A-Za-z]+Page" "$f" | head -1)
    [ -n "$comp" ] && [ -f "$COMPOSABLES/${comp}.js" ] && def_src="$COMPOSABLES/${comp}.js"
  fi
  if [ -n "$var" ]; then
    # 匹配 ref(N) 或 query 对象内 size: N
    size_def=$(grep -oE "${var}[[:space:]]*=[[:space:]]*ref\([0-9]+\)|${var}[[:space:]]*:[[:space:]]*[0-9]+" "$def_src" | grep -oE '[0-9]+' | head -1)
    # 若 query.size 形式(var=query.size), 匹配 query 对象定义
    if [ -z "$size_def" ] && echo "$var" | grep -q "query"; then
      size_def=$(grep -E "query[[:space:]]*=[[:space:]]*reactive" "$def_src" \
        | sed 's/.*reactive(//' | sed 's/).*//' \
        | grep -oE "size:[[:space:]]*[0-9]+" | grep -oE '[0-9]+' | head -1)
      if [ -z "$size_def" ]; then
        line=$(grep -nE "query[[:space:]]*=[[:space:]]*reactive" "$def_src" | head -1 | cut -d: -f1)
        [ -n "$line" ] && size_def=$(sed -n "${line},$((line+5))p" "$def_src" \
          | grep -oE "size:[[:space:]]*[0-9]+" | grep -oE '[0-9]+' | head -1)
      fi
    fi
  fi
  if [ -n "$size_def" ] && [ "$size_def" != "$ps" ]; then
    echo -e "${RED}  [D] $f: 默认分页 size=$size_def 与 page-sizes 首项=$ps 不一致(默认每页应=page-sizes 首项)${NC}"
    FAIL=1
  fi
done < <(find "$SRC" -name "*.vue" | grep -v "\.bak")

if [ "$FAIL" = "0" ]; then
  echo -e "${GREEN}  ✅ 分页反模式扫描通过${NC}"
else
  echo -e "${RED}  ❌ 发现分页反模式,请修复后重跑${NC}"
  exit 1
fi
