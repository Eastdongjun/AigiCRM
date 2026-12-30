#!/bin/bash
# 数据库迁移（2026-08-09 Flyway 化）: 生产备份 → 迁移前快照 → Flyway migrate → 结构验证 + 迁移后断言
#
# 用法:
#   ./deploy-db.sh              # 迁移 src/main/resources/db/migration 目录（Flyway 版本化）
#   ./deploy-db.sh <sql文件>    # 兼容旧用法: 直接执行单个 SQL（非 Flyway，仅应急）
#
# Flyway 说明:
#   - 迁移在服务器端用 docker flyway/flyway 镜像执行（Mac 无法直连 DB 端口，数据库访问必须经 SSH）
#   - 连接生产 ${APP_SLUG}-mysql 容器（root，经部署 env 注入 DB_PASSWORD）
#   - 迁移目录仅 V1__baseline.sql(2026-08-11 重建的生产 schema 快照,mysqldump 自带 FOREIGN_KEY_CHECKS=0,
#     空库可直接加载; 旧 V1-V9 已归档 sql/migration/archive/)。V1 为唯一 schema 真源。
#   - 生产应用账号无 DDL 权限，迁移仅限本脚本以 root 执行
#   - Flyway 版本锁定 9.22.3(与 pom flyway-core 一致), 不用 latest 保证可复现
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
source "$SCRIPT_DIR/deploy-lib.sh"

# 【2026-09-12】生产环境前置硬门禁（见 deploy-lib.sh: assert_prod_env_pinned）
assert_prod_env_pinned
check_deploy_arch
# 【D6 2026-10-21】破坏性动作(备份覆盖/迁移)前先做只读 TLS 预检：去 -k 后健康检查
# 依赖系统 CA 能校验生产证书链；链不完整时在此暴露(而不是迁移完才发现健康检查必失败)。
check_prod_tls

MIGRATION_DIR="${1:-$SCRIPT_DIR/../aigicrm-backend/src/main/resources/db/migration}"

# 兼容旧用法: 传了 .sql 文件则用旧方式直接执行（应急通道，不走 Flyway）
if [ -f "$MIGRATION_DIR" ] && [[ "$MIGRATION_DIR" == *.sql ]]; then
  echo "⚠️ 检测到单 SQL 文件参数 —— 使用旧版直接执行方式（应急，不经 Flyway 版本化）"
  bash "$SCRIPT_DIR/deploy-db-legacy.sh" "$MIGRATION_DIR"
  exit $?
fi

[ -d "$MIGRATION_DIR" ] || { echo "❌ 迁移目录不存在: $MIGRATION_DIR"; exit 1; }

echo "=== [1/4] 生产数据库备份 ==="
# 【DeepSeek四审 P0-2 修复 2026-09-22】旧写法 mysqldump 失败后分号仍执行 ls, ssh 返回 ls 的 0 = 假绿,
# 旧备份可掩盖本次失败而迁移照跑。改为: 记录本次目标文件 → mysqldump 显式判错 → 校验本次文件存在且非空
# 【2026-09-23 上线实测】本地 env DB_PASSWORD 与容器 root 口令不符(1045)——改为服务端从
# ycmn-mysql 容器自身 MYSQL_ROOT_PASSWORD 派生(仅存在于远端 shell 变量,不回传不落盘)
ssh_prod "
  PW=\$(docker exec ${APP_SLUG}-mysql sh -c 'printf %s \"\$MYSQL_ROOT_PASSWORD\"')
  BK=$DEPLOY_DIR/backup-pre-migrate-\$(date +%Y%m%d-%H%M%S).sql
  if ! docker exec -e MYSQL_PWD=\"\$PW\" ${APP_SLUG}-mysql mysqldump -uroot --default-character-set=utf8mb4 --single-transaction $DB_NAME > \"\$BK\"; then
    echo '❌ mysqldump 失败, 中止(不得依赖旧备份继续迁移)'; exit 1
  fi
  if [ ! -s \"\$BK\" ]; then echo '❌ 备份文件为空, 中止'; exit 1; fi
  echo '备份完成:'; ls -la \"\$BK\" | awk '{print \$5, \$9}'
"

echo "=== [1b/4] 迁移前快照 ==="
# 【GL-07 2026-11-24】记下"迁移前"的样子: 当前已应用的 Flyway 版本 + 内容类型旧值计数。
#   本批迁移里的类型重映射(诵读→每日诵读, 心得+正能量→每日随施)和按菜单名定位的两支, 事后必须有基准才对得了账。
#   快照读不到就中止: 宁可不迁, 也不能迁完才发现无从核对。
SNAP="$(bash "$SCRIPT_DIR/verify-post-migrate.sh" prod --snapshot)" || { echo '❌ 读不到迁移前快照(Flyway 版本 / 内容类型计数), 中止'; exit 1; }
PRE_VER="$(printf '%s\n' "$SNAP" | sed -n 's/^SINCE=//p')"
PRE_CNT="$(printf '%s\n' "$SNAP" | sed -n 's/^PRE=//p')"
case "$PRE_VER" in ''|*[!0-9.]*) echo "❌ 迁移前快照里的版本号不合法: [${PRE_VER}]"; exit 1 ;; esac
case "$PRE_CNT" in ''|*[!0-9,]*) echo "❌ 迁移前快照里的内容类型计数不合法: [${PRE_CNT}]"; exit 1 ;; esac
printf '%s\n' "$PRE_CNT" | awk -F, 'NF != 4 { exit 1 } { for (i = 1; i <= NF; i++) if ($i !~ /^[0-9]+$/) exit 1 }' \
  || { echo "❌ 迁移前快照里的内容类型计数应为 4 个非负整数: [${PRE_CNT}]"; exit 1; }
echo "迁移前: 已应用版本=${PRE_VER}, 内容类型(诵读,心得,正能量,总量)=${PRE_CNT}"

echo "=== [2/4] 上传迁移目录到生产 ==="
ssh_prod "rm -rf $DEPLOY_DIR/flyway-sql && mkdir -p $DEPLOY_DIR/flyway-sql"
# 【P0-4 修复 2026-11-12】迁移冻结契约在【本地】执行(远端无 scripts/ 目录, \$SCRIPT_DIR 为空致误拦)
#   —— 本地迁移文件就是将要上传的同一份, 在本地校验等价且更早失败
bash "$SCRIPT_DIR/check-migration-contract.sh" || { echo '❌ 迁移冻结契约违例——已发布迁移可能被修改, 拒绝继续'; exit 1; }
# 逐个上传迁移文件（tar 管道避免 scp 目录传输的权限问题）
# macOS AppleDouble 元数据: BSD tar 的 --exclude 按 './' 前缀全路径匹配, 需 '*/._*' 才生效;
# 上传后再远端兜底删一遍(2026-08-15 实测 '._*' 写法失效导致 ._V*.sql 混入 flyway-sql)
tar czf - --exclude='*/._*' --exclude='.DS_Store' -C "$MIGRATION_DIR" . | ssh_prod "tar xzf - -C $DEPLOY_DIR/flyway-sql"
ssh_prod "find $DEPLOY_DIR/flyway-sql -name '._*' -delete 2>/dev/null; true"
MIG_CNT=$(ssh_prod "ls $DEPLOY_DIR/flyway-sql/*.sql 2>/dev/null | wc -l" | tr -d '[:space:]')
echo "迁移文件: $MIG_CNT 个"
[ "${MIG_CNT:-0}" -gt 0 ] || { echo '❌ 迁移文件上传失败(0 个 .sql) —— 中止, 避免 flyway 空跑后误报成功'; exit 1; }

echo "=== [3/4] Flyway repair + migrate ==="
# 2026-08-15 审计修复(生产 flyway 历史实测状态):
#   ① 历史含 V2-V11 但仓库已归档/缺失对应文件 → validate 报 applied not resolved, 必须 -ignoreMigrationPatterns='*:missing'
#   ② V12-V14 为手工登记的 checksum=0 与本地文件不符 → repair 按本地文件重算回写
#   ③ repair 前先做同样 ignore 处理, 否则 repair 也会死在 validate 阶段
# 2026-09-11 加固(防"静默空跑"):
#   ④ -validateMigrationNaming=true: 默认 false 时非法文件名的迁移只打一行 warning 然后**不执行**,
#      migrate 仍退出 0 —— 实测 V2026-09-11-v1__x.sql 这种连字符版本号就是这样被静默跳过的
#   ⑤ 上传后断言 .sql 数量 > 0, 否则 flyway 报 "No migrations found" 也算成功
#   ⑥ 失败判定补上 "did not follow the filename convention" / "No migrations found" 两种伪成功输出
ssh_prod "
  PW=\$(docker exec ${APP_SLUG}-mysql sh -c 'printf %s \"\$MYSQL_ROOT_PASSWORD\"')
  TABLE_CNT=\$(docker exec -e MYSQL_PWD=\"\$PW\" ${APP_SLUG}-mysql mysql -uroot -N -e \"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB_NAME'\" 2>/dev/null)
  echo \"迁移前: 表数 \$TABLE_CNT\"
  # 【D3 2026-10-21】Flyway 口令改经环境变量传递：export FLYWAY_PASSWORD 后 docker run -e FLYWAY_PASSWORD
  # (只给变量名，不带 =值)——旧写法 -password=\"\$PW\" 会把 root 口令写进远端 flyway 容器进程 argv(ps 可见)。
  export FLYWAY_PASSWORD=\"\$PW\"
  # 【P0-4 2026-11-12 GoLive 审计加固】迁移前三防线:
  # ① 迁移冻结契约已在本地执行(上传前); ② validate; ③ 条件 repair
  echo \"=== [3b] Flyway validate(迁移前校验) ===\"
  VALIDATE_RC=0  # 【Batch-4 #2 假绿修复 2026-11-18】A2 窗口实证: docker run 失败被 || true 吞退出码致假绿, 改退出码门禁
  MIGRATE_RC=0
  VALIDATE_OUT=\$(docker run --rm --network ${APP_SLUG}_default -v $DEPLOY_DIR/flyway-sql:/flyway/sql \
    -e FLYWAY_PASSWORD \
    flyway/flyway:9.22.3-alpine \
    -url='jdbc:mysql://${APP_SLUG}-mysql:3306/$DB_NAME?characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci&useSSL=false&allowPublicKeyRetrieval=true' \
    -user=root \
    -validateMigrationNaming=true \
    -ignoreMigrationPatterns='*:missing' \
    validate 2>&1) || VALIDATE_RC=\$?
  echo \"\$VALIDATE_OUT\" | tail -3
  # 【窗口实证补例 2026-11-18】pending 迁移存在时 validate 语义性 rc=1(Detected resolved
  # migration not applied)=待迁移预期状态, 与 checksum mismatch 同待遇放行——其余 rc≠0 才拒。
  if [ \"\$VALIDATE_RC\" -ne 0 ] && ! echo \"\$VALIDATE_OUT\" | grep -q 'checksum mismatch' \
      && ! echo \"\$VALIDATE_OUT\" | grep -q 'Detected resolved migration not applied'; then
    echo \"❌ Flyway validate 未执行成功(rc=\${VALIDATE_RC}——通道/镜像/DB 故障, 非 checksum 预期失败)——拒绝继续\"; exit 1
  fi
  if echo \"\$VALIDATE_OUT\" | grep -q 'checksum mismatch'; then
    echo '⚠️  checksum mismatch 检出——执行 repair(有据可查)'
  elif [ \"\$VALIDATE_RC\" -ne 0 ] && ! echo \"\$VALIDATE_OUT\" | grep -q 'Detected resolved migration not applied'; then
    echo '❌ Flyway validate 失败(rc 非零)——不执行 repair, 拒绝继续'; exit 1
  else
    echo '✅ validate 通过——跳过 repair'
  fi
  REPAIR_RC=0
  REPAIR=\$(docker run --rm --network ${APP_SLUG}_default -v $DEPLOY_DIR/flyway-sql:/flyway/sql \
    -e FLYWAY_PASSWORD \
    flyway/flyway:9.22.3-alpine \
    -url='jdbc:mysql://${APP_SLUG}-mysql:3306/$DB_NAME?characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci&useSSL=false&allowPublicKeyRetrieval=true' \
    -user=root \
    -validateMigrationNaming=true \
    -ignoreMigrationPatterns='*:missing' \
    repair 2>&1) || REPAIR_RC=\$?
  echo \"\$REPAIR\" | grep -E 'Repairing|Successfully repaired|not necessary' | head -6
  if [ \"\$REPAIR_RC\" -ne 0 ]; then
    echo \"❌ Flyway repair 未执行成功(rc=\$REPAIR_RC)——拒绝继续\"; exit 1
  fi
  MIGRATE_RC=0
  OUT=\$(docker run --rm --network ${APP_SLUG}_default -v $DEPLOY_DIR/flyway-sql:/flyway/sql \
    -e FLYWAY_PASSWORD \
    flyway/flyway:9.22.3-alpine \
    -url='jdbc:mysql://${APP_SLUG}-mysql:3306/$DB_NAME?characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci&useSSL=false&allowPublicKeyRetrieval=true' \
    -user=root \
    -validateMigrationNaming=true \
    -baselineOnMigrate=true \
    -ignoreMigrationPatterns='*:missing' \
    migrate 2>&1) || MIGRATE_RC=\$?
  if [ \"\$MIGRATE_RC\" -ne 0 ]; then
    echo \"❌ Flyway 迁移失败(rc=\$MIGRATE_RC):\"; echo \"\$OUT\" | tail -8; exit 1
  fi
  # 【r21 生产演练 2026-12-31】MySQL 对 INSERT IGNORE 等语句会经 Flyway 打 WARNING: DB: ... Error Code: 1062，
  # 迁移本身成功(rc=0 且 Successfully applied)；失败关键词判定必须剔除 WARNING: DB: 行，防误报阻断已成功的迁移。
  MIG_ERR_LINES=\$(echo \"\$OUT\" | grep -v '^WARNING: DB:' | grep -iE 'error|failed|did not follow the filename convention|No migrations found' || true)
  if [ -n \"\$MIG_ERR_LINES\" ]; then
    echo '❌ Flyway 迁移失败:'; echo \"\$MIG_ERR_LINES\" | head -5; exit 1
  fi
  echo \"\$OUT\" | grep -E 'Migrating|Successfully|Version|Current version' | head -10
  echo '迁移执行完成'
"

echo "=== [4/4] 结构验证 ==="
ssh_prod "
  PW=\$(docker exec ${APP_SLUG}-mysql sh -c 'printf %s \"\$MYSQL_ROOT_PASSWORD\"')
  docker exec -e MYSQL_PWD=\"\$PW\" ${APP_SLUG}-mysql mysql -uroot -N --default-character-set=utf8mb4 -e \"
    SELECT '表数', COUNT(*) FROM information_schema.tables WHERE table_schema='$DB_NAME';
    SELECT '菜单', COUNT(*) FROM $DB_NAME.sys_menu;
    SELECT '客户', COUNT(*) FROM $DB_NAME.biz_customer;
    SELECT 'flyway记录', COUNT(*) FROM $DB_NAME.flyway_schema_history;
  \" 2>/dev/null
"

echo "=== [4b/4] 迁移后断言 ==="
# 【GL-07 2026-11-24】上面的计数只打印、不判断。这里做硬断言(只读 SQL): 本批迁移全部成功应用、
#   内容类型对账、租户列齐全且只有 1、菜单名与父组、行业词表、首启向导标记、提醒频率无旧值。
#   .8/.9 按菜单名定位, 目标行不存在时"0 行受影响"也算迁移成功 —— 只有这里能发现。
#   不通过就不算迁移完成: 不要启动新后端, 用 [1/4] 打印的备份文件恢复后排查。
bash "$SCRIPT_DIR/verify-post-migrate.sh" prod --since "$PRE_VER" --pre "$PRE_CNT" || {
  echo "❌ 迁移后断言未通过 —— 不要启动新后端; 用 [1/4] 打印的备份文件恢复后排查"; exit 1; }
check_health
echo "✅ 数据库迁移完成"
