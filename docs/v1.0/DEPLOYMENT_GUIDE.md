# Risk Analytics MVP v1.0 部署与运维交付手册

> 适用版本：v1.0（Phase 4D 收口基线）。覆盖 Docker（生产/本地演示分离）与 x86_64 Linux / x64 Windows 裸机双形态部署、升级、回滚与排障。

## 1. 架构与功能全景

```text
浏览器（Vue 3 + TypeScript + Element Plus + ECharts）
        │  HTTP
        ▼
Nginx（静态资源 + SPA 回退 + /api/ 反向代理 + 流式导出免缓冲）
        │  /api/
        ▼
Spring Boot 3.2 后端（JDK 17 编译 / JRE 21 运行，prod Profile 强密钥门禁）
   ├── MySQL 8：用户/权限/字典/指标元数据/台账配置/审计日志（读写）
   └── ClickHouse（只读，max_execution_time=15）：组合风险与绩效分析数据
```

v1.0 功能分为两大业务域：

- **投资分析**：组合分析（产品总览、持仓资产配置、持仓全量资产、持仓时序与变动、交易统计、资产交易明细）与台账报表（统一动态菜单、受控 SQL 发布快照查询、配置同步 Diff 与流式 CSV 全量导出）。
- **系统管理（仅 ADMIN）**：基础配置（指标库管理、系统模板管理、数据字典管理、台账报表管理）与权限与审计（用户与组合授权、操作审计日志只读查询）。

核心交付物路径：

| 类型 | 路径 |
| :--- | :--- |
| 后端生产配置与日志 | `backend/src/main/resources/application-prod.yml`、`backend/src/main/resources/logback-spring.xml` |
| MySQL 全量初始化 | `deploy/mysql/init/`、`deploy/mysql/init-all.sh`、`deploy/mysql/init-all.ps1` |
| 生产 Nginx 模板 | `deploy/nginx/default.conf` |
| Docker 交付 | `deploy/docker/backend.Dockerfile`、`deploy/docker/frontend.Dockerfile`、`deploy/docker/docker-compose.prod.yml`、`deploy/docker/docker-compose.demo.yml`、`deploy/docker/.env.example` |
| Linux 裸机交付 | `deploy/bare-metal/linux/package-release.sh`、`risk-platform.service`、`nginx-site.conf`、`env.conf.example` |
| Windows 裸机交付 | `deploy/bare-metal/windows/package-release.ps1`、`start-backend.ps1`、`stop-backend.ps1`、`nginx-win.conf`、`env.ps1.example` |
| 冒烟与门禁 | `scripts/smoke-v1.sh`、`scripts/smoke-v1.ps1`、`scripts/arch-check.sh`、`scripts/arch-check.ps1` |

## 2. 环境变量与安全基线

### 2.1 生产环境变量清单

远端 Docker 生产编排与 Linux/Windows 裸机均遵循同一组环境变量契约（Docker 模板见 `deploy/docker/.env.example`，Linux 裸机见 `deploy/bare-metal/linux/env.conf.example`，Windows 裸机见 `deploy/bare-metal/windows/env.ps1.example`）：

| 变量名 | 必填 | 默认值（仅 dev/demo） | 说明 |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | 是 | `prod` | 必须为 `prod`，激活生产配置与 JWT 强密钥启动门禁 |
| `SERVER_PORT` | 否 | `8080` | 后端服务监听端口 |
| `MYSQL_URL` | 是 | - | 外部 MySQL 8 JDBC URL（含库名 `risk_mvp` 与连接参数） |
| `MYSQL_USERNAME` | 是 | - | 外部 MySQL 账号 |
| `MYSQL_PASSWORD` | 是 | - | 外部 MySQL 密码 |
| `CK_URL` | 是 | - | 外部 ClickHouse JDBC URL，建议显式携带 `max_execution_time=15` |
| `CK_USERNAME` | 是 | - | 外部 ClickHouse 只读账号 |
| `CK_PASSWORD` | 是 | - | 外部 ClickHouse 密码 |
| `APP_JWT_SECRET` | 是（`prod` 强制） | - | 长度不少于 32 字符且不得为开发默认值的强随机密钥；缺失、过短或为默认值将直接阻断启动 |
| `APP_CORS_ALLOWED_ORIGINS` | 否 | `http://localhost` | 允许的前端来源白名单 |
| `APP_EXPORT_MAX_ROWS` | 否 | `50000` | 流式全量 CSV 导出硬上限 |
| `JWT_EXPIRATION_MINUTES` | 否 | `120` | JWT 有效分钟数 |
| `LOG_DIR` | 否 | `logs`（容器内 `/app/logs`，Linux 裸机 `/opt/risk-platform/shared/logs`） | 日志目录，按天/大小滚动保留 30 天 |
| `FRONTEND_PORT` | 否 | `80` | Docker 前端 Nginx 宿主机映射端口 |
| `APP_VERSION` | 否 | `v1.0` | Docker 镜像标签版本 |

`docker-compose.demo.yml` 额外使用本地演示变量：`MYSQL_ROOT_PASSWORD`（默认 `risk_mvp_root`）、`MYSQL_DATABASE`（默认 `risk_mvp`）、`MYSQL_PORT`（默认 `3307`）、`CK_HTTP_PORT`（默认 `8123`）。

### 2.2 安全基线

- **默认账号**：初始化脚本预置 `tester / Risk@123456`（`ADMIN`、`ALL` 数据范围）与 `analyst / Risk@123456`（`USER`、`ASSIGNED` 数据范围，默认授权测试组合 `0000000`、`0900099C93`）。**生产上线后必须立即使用 `tester` 登录「系统管理 → 权限与审计 → 用户与组合授权」重置默认密码或停用演示账号**。
- **JWT 强密钥**：`prod` 下由 `ProdSecurityStartupValidator` 校验 `app.jwt.secret`（经 `APP_JWT_SECRET` 注入），禁止提交真实密钥到版本库；生成示例：`openssl rand -base64 48`。
- **配置文件权限**：Linux `env.conf` 建议 `chmod 600` 且属主为 `risk`；Windows `env.ps1` 仅授权运行账号读取；`.env` 文件已被 `.gitignore` 忽略，严禁提交真实生产密码。
- **日志脱敏**：`logback-spring.xml` 对 `password/secret/token/authorization` 等键值统一替换为 `***`，生产只写应用日志，不记录请求体与 Token。
- **最小权限**：MySQL 账号具备 `risk_mvp` 读写权限；ClickHouse 账号仅授权只读访问业务分析表白名单。
- **健康探针**：`GET /api/health` 匿名可访问，仅返回 `UP/DOWN` 与时间戳，不泄露异常堆栈或连接串；任一数据源不可用返回 HTTP `503`。

## 3. MySQL 初始化

MySQL 需为 8.x，库名默认 `risk_mvp`。`deploy/mysql/init/` 下 12 个脚本按编号顺序执行，支持全新空库首次初始化重复执行 100% 幂等，并保留 `tester(ADMIN)` 与 `analyst(USER)` 初始账号：

```bash
# Linux / macOS
MYSQL_HOST=127.0.0.1 MYSQL_PORT=3306 MYSQL_USER=root MYSQL_PASSWORD='***' \
  ./deploy/mysql/init-all.sh
```

```powershell
# Windows PowerShell
powershell -ExecutionPolicy Bypass -File deploy\mysql\init-all.ps1 `
  -MysqlHost 127.0.0.1 -Port 3306 -User root -Password '***'
```

> 脚本优先使用本机 `mysql` 客户端；未安装时自动回退 `docker exec`（容器名由 `MYSQL_CONTAINER` / `-Container` 指定，默认 `risk-mvp-mysql`）。

## 4. Docker 部署（生产 / 演示严格分离）

### 4.1 生产编排（外部 MySQL / ClickHouse）

`deploy/docker/docker-compose.prod.yml` **仅包含 `backend` 与 `frontend` 两个服务**，严禁在本编排中定义 MySQL 或 ClickHouse 容器，后端强制 `SPRING_PROFILES_ACTIVE=prod` 并校验 `APP_JWT_SECRET`。

```bash
cp deploy/docker/.env.example deploy/docker/.env
# 编辑 deploy/docker/.env：填写外部 MYSQL_URL/MYSQL_USERNAME/MYSQL_PASSWORD、
# CK_URL/CK_USERNAME/CK_PASSWORD 与 >=32 位随机 APP_JWT_SECRET
docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env config
docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env up -d --build
```

- 后端日志卷 `backend_logs` 挂载至容器 `/app/logs`，对外暴露业务端口由前端 Nginx `FRONTEND_PORT`（默认 `80`）提供。
- `frontend` 容器内置 `deploy/nginx/default.conf`，等待 `backend` 健康检查（`GET /api/health`）通过后启动。
- 验证：`curl http://127.0.0.1:${FRONTEND_PORT:-80}/api/health` 应返回 `{"status":"UP",...}`。

### 4.2 单机本地演示编排

`deploy/docker/docker-compose.demo.yml` **仅用于单机本地演示，严禁直接用于生产环境**。附带本地 MySQL 8（自动挂载 `deploy/mysql/init` 初始化）与 ClickHouse 容器，一键拉起完整演示栈。

```bash
docker compose -f deploy/docker/docker-compose.demo.yml up -d --build
docker compose -f deploy/docker/docker-compose.demo.yml ps
```

- 默认访问端口：前端 `http://localhost:${FRONTEND_PORT:-80}`、MySQL `127.0.0.1:${MYSQL_PORT:-3307}`、ClickHouse HTTP `127.0.0.1:${CK_HTTP_PORT:-8123}`。
- 演示 MySQL 首次启动自动执行 `deploy/mysql/init/*.sql`；演示 ClickHouse 为新空白实例，如需真实分析数据请导入业务数据表，或将 `CK_URL` 覆盖为已有测试 ClickHouse。
- 停止并清理（数据卷保留；如需清空追加 `-v`）：`docker compose -f deploy/docker/docker-compose.demo.yml down`。

### 4.3 Nginx 流式导出专项要求

`deploy/nginx/default.conf`（以及裸机模板）对 `/api/analytics/*/export` 与 `/api/reports/*/export` 统一配置：

```nginx
location ~ ^/api/(analytics/.+|reports/.+)/export$ {
    proxy_buffering off;
    proxy_request_buffering off;
    proxy_read_timeout 120s;
    proxy_send_timeout 120s;
}
```

同时 `index.html` 禁用缓存、`/assets/` 长缓存 immutable、全站开启 Gzip 与 SPA `try_files` 回退。

## 5. 裸机部署

### 5.1 x86_64 Linux（systemd + Nginx）

1. 打包发布包（产物位于 `release/`）：

```bash
VERSION=v1.0.0 bash deploy/bare-metal/linux/package-release.sh
# 产物：release/risk-platform-v1.0.0-linux-x86_64/ 与 .tar.gz
```

2. 发布包结构：`backend/risk-core.jar`、`frontend/dist/`、`mysql/init/` + `mysql/init-all.sh`、`config/application-prod.yml`、`systemd/risk-platform.service`、`nginx/nginx-site.conf`、`env.conf.example`。

3. 主机准备（示例目录 `/opt/risk-platform`）：

```bash
sudo useradd -r -s /sbin/nologin risk
sudo mkdir -p /opt/risk-platform/releases/v1.0.0 /opt/risk-platform/shared/logs
sudo tar -xzf release/risk-platform-v1.0.0-linux-x86_64.tar.gz -C /opt/risk-platform/releases/
sudo ln -sfn /opt/risk-platform/releases/v1.0.0 /opt/risk-platform/current
sudo chown -R risk:risk /opt/risk-platform
```

4. 配置环境变量（复制模板为 `env.conf` 并填真实值，权限 600）：

```bash
sudo cp /opt/risk-platform/current/env.conf.example /opt/risk-platform/shared/env.conf
sudo vi /opt/risk-platform/shared/env.conf
sudo chown root:risk /opt/risk-platform/shared/env.conf && sudo chmod 640 /opt/risk-platform/shared/env.conf
```

5. 初始化外部 MySQL（幂等）：

```bash
MYSQL_HOST=127.0.0.1 MYSQL_PORT=3306 MYSQL_USER=root MYSQL_PASSWORD='***' \
  /opt/risk-platform/current/mysql/init-all.sh
```

6. 安装 systemd 与 Nginx：

```bash
sudo cp /opt/risk-platform/current/systemd/risk-platform.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now risk-platform
sudo cp /opt/risk-platform/current/nginx/nginx-site.conf /etc/nginx/conf.d/risk-platform.conf
sudo nginx -t && sudo systemctl reload nginx
curl -fsS http://127.0.0.1:8080/api/health
```

`risk-platform.service` 以非 root 用户 `risk` 运行，默认 JVM 参数 `-Xms512m -Xmx2g -XX:+UseG1GC -XX:MaxGCPauseMillis=200`，通过 `EnvironmentFile=/opt/risk-platform/shared/env.conf` 加载环境变量，日志写入 `/opt/risk-platform/shared/logs`。

### 5.2 x64 Windows（PowerShell + Nginx）

1. 打包发布包（产物位于 `release\`）：

```powershell
powershell -ExecutionPolicy Bypass -File deploy\bare-metal\windows\package-release.ps1 -Version v1.0.0
# 产物：release\risk-platform-v1.0.0-windows-x64\ 与 .zip
```

2. 发布包结构：`backend\risk-core.jar`、`frontend\dist\`、`mysql\init\` + `mysql\init-all.ps1`、`config\application-prod.yml`、`nginx\nginx-win.conf`、`start-backend.ps1`、`stop-backend.ps1`、`env.ps1.example`、`VERSION`。

3. 部署到目标目录（示例 `C:\risk-platform`），将发布目录解压/复制为 `C:\risk-platform\current`，创建日志目录 `C:\risk-platform\shared\logs`。

4. 配置环境变量：复制 `C:\risk-platform\current\env.ps1.example` 为 `env.ps1` 并按实际修改（MySQL/ClickHouse 连接、`APP_JWT_SECRET`、`LOG_DIR`）；`start-backend.ps1` 会自动加载同目录 `env.ps1`。

5. 初始化外部 MySQL：

```powershell
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\mysql\init-all.ps1 `
  -MysqlHost 127.0.0.1 -Port 3306 -User root -Password '***'
```

6. 配置 Nginx：将 `C:\risk-platform\current\nginx\nginx-win.conf` 复制到 Nginx 站点目录（如 `C:\nginx\conf\conf.d\risk-platform.conf`）并在 `nginx.conf` 的 `http {}` 中 `include conf.d/*.conf;`，执行 `nginx.exe -t` 后 `nginx.exe -s reload`（首次直接 `start nginx`）。

7. 启停后端（PID 文件 `risk-backend.pid`，日志重定向至 `LOG_DIR\backend.out.log` / `backend.err.log`）：

```powershell
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\start-backend.ps1
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\stop-backend.ps1
```

8. 验证：`curl.exe http://127.0.0.1:8080/api/health` 或经 Nginx `http://127.0.0.1/api/health`。

## 6. 升级与回滚指引

### 6.1 Linux 升级 / 回滚

```bash
# 升级：解压新版本到 releases/v1.0.1，幂等执行 MySQL 脚本后切换软链并重启
sudo tar -xzf release/risk-platform-v1.0.1-linux-x86_64.tar.gz -C /opt/risk-platform/releases/
MYSQL_HOST=... /opt/risk-platform/releases/v1.0.1/mysql/init-all.sh
sudo ln -sfn /opt/risk-platform/releases/v1.0.1 /opt/risk-platform/current
sudo systemctl restart risk-platform
curl -fsS http://127.0.0.1:8080/api/health

# 回滚：切回上一版本软链并重启（MySQL 脚本均为幂等增量迁移，不破坏既有数据）
sudo ln -sfn /opt/risk-platform/releases/v1.0.0 /opt/risk-platform/current
sudo systemctl restart risk-platform
```

### 6.2 Windows 升级 / 回滚

```powershell
# 升级：停止旧进程 -> 解压新版本目录 -> 幂等执行 MySQL 脚本 -> 切换目录/软链 -> 启动
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\stop-backend.ps1
# 将新发布包解压至 C:\risk-platform\releases\v1.0.1，并把 C:\risk-platform\current 指向新目录
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\mysql\init-all.ps1
powershell -ExecutionPolicy Bypass -File C:\risk-platform\current\start-backend.ps1

# 回滚：停止 -> 将 current 指回上一版本目录 -> 启动并验证 /api/health
```

> 升级前建议备份 MySQL `risk_mvp` 库与 `shared/env.conf` / `env.ps1`；Docker 形态升级通过更新 `docker-compose.prod.yml`、拉取/构建新镜像并 `up -d`，回滚通过 `APP_VERSION` 切换上一镜像标签。

## 7. 冒烟与门禁自检

- 全链路冒烟（只读、无副作用，可重复执行）：

```bash
./scripts/smoke-v1.sh http://localhost:8080
# Windows
powershell -ExecutionPolicy Bypass -File scripts\smoke-v1.ps1 -BaseUrl http://localhost:8080
```

依次验证：健康探针 `UP` -> `tester(ADMIN)` 登录 -> 字典/指标元数据/台账菜单 -> 总览/持仓配置/交易统计查询 -> 标杆台账查询 -> 流式导出 200 且首 3 字节为 UTF-8 BOM -> `analyst(USER)` 访问管理接口返回 403 -> 审计日志已异步落盘登录/查询/导出记录且包含 `durationMs`。

- 全栈架构门禁：

```bash
./scripts/arch-check.sh
# Windows
powershell -ExecutionPolicy Bypass -File scripts\arch-check.ps1
```

串联后端 `mvn test`（含 ArchUnit 与 CK SQL Lint）、Java 行数巡检、前端 `vue-tsc --noEmit` / ESLint / Vitest 与 `.ts`/`.vue` 行数巡检。

## 8. 常见排障手册

### 8.1 JWT 强密钥阻断启动

- 现象：`ProdSecurityStartupValidator` 抛出 `IllegalStateException`，启动失败，日志提示“生产环境 app.jwt.secret 不能为空/长度必须不少于 32 个字符/不允许使用开发默认密钥”。
- 处理：确认 `SPRING_PROFILES_ACTIVE=prod` 且已注入 `APP_JWT_SECRET`（长度 >= 32、非 `risk-mvp-local-jwt-secret-key-change-me-2026` 等默认值）；Docker 检查 `.env` 是否被 `--env-file` 正确加载，裸机检查 `env.conf` / `env.ps1` 是否被服务单元或启动脚本加载。

### 8.2 ClickHouse 超时 / 慢查询

- 现象：接口返回 HTTP `504` 或日志出现 `CK_SLOW_QUERY` WARN（单次 CK 查询耗时 >= 3000ms），健康探针 `clickhouse=DOWN`。
- 处理：确认 `CK_URL` 可达且带 `max_execution_time=15`（配置层也会兜底追加只读、`max_execution_time=15`、`max_result_rows=50000`、`socket_timeout=20000`）；缩小平台日区间或组合数量；检查 ClickHouse 集群负载与表分区；`GET /api/health` 可快速区分 MySQL/ClickHouse 连通性。

### 8.3 Nginx 流式导出中断 / 缓冲问题

- 现象：大 CSV 导出卡顿、被截断或前端长时间无响应。
- 处理：确认 Nginx 命中 `location ~ ^/api/(analytics/.+|reports/.+)/export$` 且 `proxy_buffering off`、`proxy_request_buffering off`、`proxy_read_timeout 120s`、`proxy_send_timeout 120s` 生效；修改配置后执行 `nginx -t && nginx -s reload`（Linux `systemctl reload nginx`）；确认 Nginx 与后端之间无其他反向代理二次缓冲。

### 8.4 导出 429 限流 / 400 超限

- `429 TOO_MANY_REQUESTS`：`ExportConcurrencyGuard` 全局最多 3 个并发导出、单用户最多 1 个，等待现有导出完成后重试即可。
- `400` 导出超限：单次导出硬上限由 `APP_EXPORT_MAX_ROWS`（默认 50,000 行）控制，请缩小日期区间或组合范围后重试。

### 8.5 其他快速定位

- 健康探针：`curl -i http://<host>/api/health`，200 为全链路可用，503 时根据 `mysql` / `clickhouse` 字段定位（响应体不含连接串）。
- 容器状态：`docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env ps`、`docker logs --tail 200 risk-backend`。
- Windows 后端启动失败：查看 `LOG_DIR\backend.err.log` 与 `backend.out.log`；PID 文件残留可先执行 `stop-backend.ps1` 清理。
