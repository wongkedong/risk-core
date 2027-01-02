# Phase 4D - Task 3：Docker（生产/演示分离）与 Linux/Windows 裸机双形态部署编排

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. **生产级 Nginx 反向代理配置（`deploy/nginx/default.conf`）**：
   - SPA 路由回退（`try_files $uri $uri/ /index.html;`）；
   - `index.html` 禁止缓存（`no-cache`），带 hash 的静态资源启用长缓存与 Gzip；
   - 反向代理 `/api/` 至后端，并针对流式全量导出端点（`/api/analytics/.*/export` 与 `/api/reports/.*/export`）单独配置 `proxy_buffering off`、`proxy_request_buffering off` 与 `proxy_read_timeout 120s`。
2. **Docker 容器交付形态（`deploy/docker/`）**：
   - `backend.Dockerfile`（多阶段构建：Maven 编译打包 → 精简 JRE 21 运行镜像，非 root 用户运行，内置 `HEALTHCHECK` 调 `/api/health`）；
   - `frontend.Dockerfile`（多阶段构建：Node + pnpm 构建静态产物 → Nginx Alpine 镜像并挂载 `deploy/nginx/default.conf`）；
   - **默认生产编排 `docker-compose.prod.yml`**：仅启动 `backend` + `frontend`（Nginx），通过 `.env` 直连外部 MySQL 与 ClickHouse，挂载后端日志卷；
   - **单机本地演示编排 `docker-compose.demo.yml`**：与生产编排严格分离，附带本地 MySQL 8 与 ClickHouse 容器及自动初始化挂载，一键拉起完整演示环境；
   - `.env.example`：完整环境变量模板与中文注释。
3. **裸机交付形态（`deploy/bare-metal/`，同时支持 x86_64 Linux 与 x64 Windows）**：
   - **x86_64 Linux（`deploy/bare-metal/linux/`）**：
     * `package-release.sh`：一键打包后端 JAR、前端 `dist/`、MySQL 脚本与配置为版本发布包；
     * `risk-platform.service`：`systemd` 服务单元模板（非 root 用户、JVM 堆/GC 参数、加载 `env.conf`）；
     * `nginx-site.conf`：裸机独立 Nginx 站点模板（含流式导出专项调优）；
     * `env.conf.example`：外部化环境变量模板。
   - **x64 Windows（`deploy/bare-metal/windows/`）**：
     * `package-release.ps1`：一键构建并归档发布目录；
     * `env.ps1.example`：Windows 环境变量配置模板；
     * `start-backend.ps1` & `stop-backend.ps1`：基于 PID 文件的受控启停与日志重定向脚本；
     * `nginx-win.conf`：Windows 版 Nginx 站点配置模板（含流式导出专项调优）。

### 不做什么（Out of Scope）
- 不修改 `backend/src/` 与 `frontend/src/` 业务代码。
- 不提交包含真实生产密码的 `.env` 文件（仅提交 `.env.example`）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/nginx/default.conf` | 新增 | 容器与通用生产级 Nginx 配置（含流式导出专项调优） |
| `deploy/docker/backend.Dockerfile` & `frontend.Dockerfile` | 新增 | 前后端多阶段精简生产镜像 |
| `deploy/docker/docker-compose.prod.yml` | 新增 | 默认生产编排（仅后端 + 前端 Nginx，直连外部库） |
| `deploy/docker/docker-compose.demo.yml` | 新增 | 单机本地演示编排（含本地 MySQL & ClickHouse） |
| `deploy/docker/.env.example` | 新增 | 生产环境变量模板 |
| `deploy/bare-metal/linux/package-release.sh` | 新增 | x86_64 Linux 一键打包脚本 |
| `deploy/bare-metal/linux/risk-platform.service` | 新增 | `systemd` 服务单元模板 |
| `deploy/bare-metal/linux/nginx-site.conf` & `env.conf.example` | 新增 | Linux 裸机 Nginx 与环境变量模板 |
| `deploy/bare-metal/windows/package-release.ps1` | 新增 | x64 Windows 一键打包脚本 |
| `deploy/bare-metal/windows/start-backend.ps1` & `stop-backend.ps1` | 新增 | Windows 受控启停脚本（PID 管理） |
| `deploy/bare-metal/windows/nginx-win.conf` & `env.ps1.example` | 新增 | Windows Nginx 与环境变量模板 |

---

## 3. 详细技术规格

### 3.1 生产与演示编排严格隔离

- `docker-compose.prod.yml` 严禁包含 `mysql` 或 `clickhouse` 容器定义，且强制要求 `SPRING_PROFILES_ACTIVE=prod` 与外部注入 `APP_JWT_SECRET`。
- `docker-compose.demo.yml` 头部明确注释“仅用于单机本地演示，严禁直接用于生产环境”。

---

## 4. 依赖与防回归约束

- 所有 Shell 脚本通过 `bash -n` 语法检查，所有 PowerShell 脚本通过语法解析检查，Nginx 配置与 Compose 文件语法 100% 合法。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4D-3-1 | 校验 `docker-compose.prod.yml` 与 `docker-compose.demo.yml` 语法 | `docker compose -f ... config` 均 0 错误通过，生产编排仅含前后端服务 |
| T4D-3-2 | 校验 Linux Shell 与 Windows PowerShell 裸机脚本语法 | 全部 0 语法错误，打包脚本可正常生成目标发布目录 |
| T4D-3-3 | 检查 Nginx 流式导出 `location` 规则 | 完整覆盖总览/持仓/交易/台账导出路径，带 `proxy_buffering off` 与 `120s` 超时 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
bash -n deploy/bare-metal/linux/package-release.sh
docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env.example config > /dev/null
docker compose -f deploy/docker/docker-compose.demo.yml config > /dev/null
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```