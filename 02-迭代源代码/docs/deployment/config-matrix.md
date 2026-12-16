# 部署配置矩阵(生产 / 测试 / 本地)

> 部署前必须逐行核对本表。2026-08-02 部署时曾因 OSS 环境变量缺失、CORS 域名未配置导致启动失败与登录 403,已记录在此防止复发。

## 一、环境总览

| 项 | 生产 | 测试 | 本地开发 |
|---|---|---|---|
| 服务器 | 39.99.35.218 (CentOS 7) | 111.229.37.220 (Ubuntu 24.04) | Mac |
| 访问 | https://www.aigicrm.com (SSL) | http://111.229.37.220 | http://localhost:5173 |
| 后端容器 | aigicrm-backend:2.7.0 (独立) | aigicrm-backend (共享 MySQL/Redis) | 源码运行 |
| 前端容器 | aigicrm-frontend:2.6.1 + NAS 挂载 | aigicrm-frontend (docker cp) | vite dev |
| 数据库 | 独立 aigicrm-mysql (55 表) | shared-mysql (与 ShopJoy 共享) | 本地 |
| 存储 | 数据盘 /data + NAS /Aigicrm/files | 系统盘 | 本地 |

## 二、后端环境变量(容器必需)

> 〔2026-12-10〕第 26～30 行已按实际配置更正（出处：`docker-compose.prod.yml`、`scripts/deploy-lib.sh`、`scripts/deploy-backend.sh`、应用的 `application.yml` 与 `OssConfig`、测试服实况）。**其余各行没有逐格复核**，仍是 8 月写的内容，用之前先对一遍实际配置。

| 变量 | 生产值 | 测试值 | 缺失后果 |
|---|---|---|---|
| DB_HOST | mysql | shared-mysql | 连不上库 |
| DB_PORT | 3306 | 3306 | — |
| DB_USER / DB_PASSWORD | aigicrm_app / ${APP_DB_PASSWORD}（经 ~/.aigicrm-deploy.env 注入，不落明文；生产 root 已轮换） | root / <redacted>（测试库已接受风险） | — |
| REDIS_HOST / PORT | redis / 6379 | shared-redis / 6379 | — |
| STORAGE_TYPE | local | (无,默认) | local=本地存储 |
| UPLOAD_DIR | /app/uploads | /app/uploads | — |
| **OSS_ENDPOINT** | oss-cn-beijing.aliyuncs.com（`deploy-lib.sh` 启动参数里写死） | 同（基础 compose 的默认值） | 本地存储下不参与：OSS 客户端只在 `STORAGE_TYPE=oss` 时才创建 |
| **OSS_ACCESS_KEY_ID** | 部署 env 里的阿里云访问密钥（短信服务用的是同一对）；为空或等于占位符时 `deploy-backend.sh` 拒绝部署 | 测试服务器 `.env` 里配了（基础 compose 的默认值是空） | 本地存储下不参与（短信客户端启动时只把值存起来）；**开了 OSS 存储而密钥为空则启动报错**（2026-12-10 起不再带占位值起来） |
| **OSS_ACCESS_KEY_SECRET** | 同上,与 ID 成对 | 同上 | 同上 |
| OSS_BUCKET_NAME | aigicrm-files（`deploy-backend.sh`：没配就用这个） | 空（`.env` 里没配；基础 compose 的默认值 2026-12-10 起是空） | 本地存储下不读。**变量设了但为空时就是空**,不会退回应用的默认值 aigicrm-files——开了 OSS 存储的环境要显式配桶名 |
| **CORS_ORIGINS** | https://www.aigicrm.com（`deploy-lib.sh` 启动参数里写死;`docker-compose.prod.yml` 同） | `.env` 里没配,用基础 compose 的默认值：http://localhost,http://localhost:3000,http://localhost:5173（2026-12-10 起不含测试服地址） | **名单外的跨源请求 403 Invalid CORS request**。站点自己的请求是同源（nginx 把 `Host` 原样转给后端）,不靠这份名单 |
| **JWT_SECRET** | 必配(256位随机,存 ~/.aigicrm-deploy.env) | 必配(测试服务器 .jwt-secret) | **缺失则启动失败**(安全失败,2026-08-02 H9 修复后无默认值) |
| TRUSTED_PROXY_CIDRS | 默认 10/8,172.16/12,192.168/16 | 同 | 登录限流取真实 IP 的代理网段,默认私有网段即可 |
| TZ | Asia/Shanghai | — | 时区 |

> 说明:〔2026-12-10 更正〕OSS 客户端只在 `STORAGE_TYPE=oss` 时才创建（`OssConfig` 上的条件注解,2026-09-11 起）,本地存储模式下不创建;CORS 白名单按环境配置,HTTPS 下后端同源判断依赖白名单(不依赖 X-Forwarded-Proto)。JWT_SECRET 变更后**全员需重新登录**(旧 token 失效)。

## 三、数据库差异

| 项 | 生产 | 测试 |
|---|---|---|
| 表数 | 50 (v2.7.0 迁移后) | 50 |
| 客户 | 572 (权威) | 577 (含测试残留) |
| 用户 | 63 (28 启用) | 63 (29 启用) |
| 数据方向 | **生产 → 测试**(单向) | — |
| 迁移脚本 | sql/migration/20260802/ | 同脚本演练 |

## 四、前端差异

| 项 | 生产 | 测试 |
|---|---|---|
| dist 位置 | NAS /Aigicrm/files/aigicrm-dist (bind mount) | 容器内 docker cp |
| 部署方式 | 更新 NAS 目录即生效 | 构建后 docker cp |
| nginx | nginx-ssl.conf (443 SSL + 301) | default.conf (80) |
| nginx 配置怎么换 | 仓库的 `nginx/nginx-ssl.conf` 在服务器上放在 `/root/ycmn/nginx-ssl.conf`，**直接挂成 `/etc/nginx/conf.d/default.conf`（不是模板，所以服务器那份里写的是 `ycmn-backend`，不是 `${BACKEND_HOST}`）——仓库里改了这一份，要单独同步到服务器，不会随后端 / 电脑端发布带上去**。换法（`NGINX-HEADER-HARDENING-DELTA-20261216`）：把仓库这份的 `${BACKEND_HOST}` 换成 `ycmn-backend` → 和服务器现有那份比 diff、看一眼只多出预期的改动 → 旧的带时间戳备份 → 放新的 → `nginx -t` → 通过了才 `nginx -s reload`（不重启容器）。两份配置由 `scripts/check-nginx-security-headers.sh` 钉着 | `aigicrm-ui/nginx.conf.template` 打在电脑端镜像里，容器启动时替换 `${BACKEND_HOST}`；随后端 / 电脑端镜像走，不用单独同步 |

## 五、部署后必检清单

- [ ] 登录 API 带 Origin 返回 200(非 403)
- [ ] 核心 API:auth/info、customer/list、system/users 200
- [ ] 页面:工作台、客户列表、系统设置 Logo 预览正常
- [ ] 磁盘/数据盘/NAS 挂载正常
- [ ] compose 与实际运行一致(镜像 tag/挂载/env),并提交 git

## 六、运维要点(踩坑记录)

- NAS 挂载**必须用 VPC 挂载点地址**(如 0823dohqgjv16v6efx9-gaf47...),**接入点(ap-*)地址会被拒**(权限控制独立)
- 权限组 AIGICRM 规则需含服务器 IP(172.29.188.178/32)
- 数据盘 /dev/vdb → /data;Docker 卷符号链接指向 /data/volumes/
- 每日备份:02:30 crontab → NAS backup/daily/(保留 14 天)
- 〔2026-12-10〕**测试服务器上的 `docker-compose.yml` 是服务器专用版**,与仓库不是同一份(16 行不同):上传目录是目录挂载 `/data/aigicrm/uploads-prod-20261016:/app/uploads`(仓库是命名卷 `upload-data`)、前端没有 `networks:`(仓库 11-19 起挂 `default` + `shopjoy-net`)、没有 `FILE_GRANT_MODE` 透传(值由 `docker-compose.r15-*.yml` 给)。把仓库的这份整份拷过去,后端重建后测试服的附件就看不到了——同步前先比对差异
