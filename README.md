# Risk Analytics MVP v1.0

组合风险与绩效分析工作台：Spring Boot 3.2 + MyBatis（MySQL 8 配置/主数据 + ClickHouse 只读分析）+ Vue 3 / TypeScript / Vite 前端，提供 Docker 生产/演示双编排与 x86_64 Linux / x64 Windows 裸机交付模板，并内置全栈架构门禁与 v1.0 黑盒冒烟脚本。

## 1. 环境要求

- 后端运行：JDK 17+（Docker 镜像使用 JRE 21）/ Maven 3.8+
- 前端构建：Node.js 20+ / pnpm 10+
- 数据库：MySQL 8（必需）、ClickHouse（只读分析）
- 部署与校验：Docker（可选，用于 Docker 交付与配置校验）、curl

## 2. v1.0 快速启动

### 2.1 Docker 单机演示（含本地 MySQL 8 + ClickHouse）

仅用于单机本地演示，严禁直接用于生产环境：

```bash
docker compose -f deploy/docker/docker-compose.demo.yml up -d --build
curl http://127.0.0.1/api/health
```

- 前端访问：`http://localhost`（`FRONTEND_PORT` 可覆盖）
- 演示 MySQL 自动挂载 `deploy/mysql/init/` 初始化全部表与种子数据（默认 `127.0.0.1:3307`，root/`risk_mvp_root`）
- 演示 ClickHouse 默认 `127.0.0.1:8123` 为空白库，如需真实分析数据请导入业务表或改用已有测试 ClickHouse
- 停止：`docker compose -f deploy/docker/docker-compose.demo.yml down`

### 2.2 Docker 生产部署（连接外部 MySQL / ClickHouse）

```bash
# 1) 先对外部 MySQL 幂等执行全量初始化脚本
MYSQL_HOST=<mysql-host> MYSQL_PORT=3306 MYSQL_USER=<user> MYSQL_PASSWORD=<password> \
  ./deploy/mysql/init-all.sh

# 2) 准备生产环境变量（勿提交真实 .env）
cp deploy/docker/.env.example deploy/docker/.env
# 编辑 deploy/docker/.env：填写 MYSQL_*、CK_*（CK_URL 建议带 max_execution_time=15）与 >=32 位随机 APP_JWT_SECRET

# 3) 语法校验并启动（仅 backend + frontend，不包含数据库容器）
docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env config
docker compose -f deploy/docker/docker-compose.prod.yml --env-file deploy/docker/.env up -d --build
curl http://127.0.0.1/api/health
```

### 2.3 裸机部署（x86_64 Linux / x64 Windows）

```bash
# Linux：生成 release/risk-platform-v1.0.0-linux-x86_64.tar.gz
VERSION=v1.0.0 bash deploy/bare-metal/linux/package-release.sh
```

```powershell
# Windows：生成 release\risk-platform-v1.0.0-windows-x64.zip
powershell -ExecutionPolicy Bypass -File deploy\bare-metal\windows\package-release.ps1 -Version v1.0.0
```

发布包内包含可执行 JAR、前端 `dist/`、MySQL 脚本、环境变量模板、systemd 服务单元 / Windows 启停脚本与对应 Nginx 站点模板。完整安装、升级、回滚与排障步骤见 [docs/v1.0/DEPLOYMENT_GUIDE.md](docs/v1.0/DEPLOYMENT_GUIDE.md)。

## 3. 默认账号与权限模型

预置双角色测试账号（密码均为 `Risk@123456`，**生产上线后请立即通过后台重置密码**）：

| 账号 | 角色 | 权限范围 |
| :--- | :--- | :--- |
| `tester` | `ADMIN` | 全部「投资分析」菜单（含统一动态台账）+ 修改平台日 +「系统管理」下「基础配置」（指标库管理、系统模板管理、数据字典管理、台账报表管理）与「权限与审计」（用户与组合授权、操作审计日志），默认 `data_scope = ALL` |
| `analyst` | `USER` | 仅「投资分析」菜单，平台日只读，默认 `data_scope = ASSIGNED`；不可见「系统管理」，手动访问 `/admin/**` 弹“权限不足”并回退产品总览，调用管理接口返回 HTTP 403 |

`analyst` 默认授权测试组合 `0000000`、`0900099C93`（`sys_user_portfolio`，可在库中自行增删；管理员可在「用户与组合授权」中切换 `ALL / ASSIGNED` 并即时刷新权限缓存）。

## 4. 功能全景

- **投资分析**
  - 产品总览：多组合模板驱动指标查询、区间走势与流式 CSV 全量导出。
  - 持仓分析：资产配置（饼图/矩形树图与联动明细）、全量资产、持仓时序与变动、直投交易下钻。
  - 交易分析：交易统计 KPI/走势/多维度分布、资产交易明细模板投影与筛选。
  - 台账报表：统一动态菜单合并、已发布 SQL 快照受控执行（Linter + 白名单 + 权限 + 15s 超时）、分页查询与流式 CSV 导出。
- **系统管理（仅 ADMIN）**
  - 基础配置：指标库管理、系统模板管理、数据字典管理、台账报表管理（草稿/发布/下线/版本回滚/跨环境 JSON 配置同步 Diff）。
  - 权限与审计：用户与组合授权（防自锁与末位管理员保护）、操作审计日志只读查询（异步落盘、慢查询标记、脱敏摘要）。

### 4.1 全量导出与生产护栏

- 总览/持仓全量资产/交易资产明细与台账报表统一通过受控流式 CSV 导出 UTF-8 BOM：单次硬上限由 `APP_EXPORT_MAX_ROWS`（默认 50,000 行）控制、每批 2,000 行分页投影并即时 flush。
- 导出并发由 `ExportConcurrencyGuard` 限制（全局上限 3、单用户上限 1），超限返回 HTTP `429`；前端统一通过 `core/fileDownload.ts` 携带鉴权 Header 下载。
- ClickHouse 查询统一挂载 `max_execution_time = 15` 秒执行超时；慢查询（≥ 3000ms）输出结构化 `CK_SLOW_QUERY` WARN 告警。
- Nginx 对流式导出端点 `/api/analytics/*/export` 与 `/api/reports/*/export` 关闭代理缓冲并放宽读写超时至 `120s`。

## 5. 本地开发

### 5.1 启动 MySQL 8 与初始化

```bash
docker compose -f deploy/mysql/docker-compose.yml up -d
./deploy/mysql/init-all.sh
# Windows: powershell -ExecutionPolicy Bypass -File deploy\mysql\init-all.ps1
```

默认端口 `3307`，库 `risk_mvp`，账号 `root / risk_mvp_root`，初始化脚本位于 `deploy/mysql/init/`（按编号顺序执行且幂等）。

### 5.2 配置并启动后端

```bash
cp backend/src/main/resources/application-local.yml.example backend/src/main/resources/application-local.yml
# 编辑 application-local.yml 填入测试 ClickHouse 连接
cd backend && SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
# Windows: $env:SPRING_PROFILES_ACTIVE='local'; mvn spring-boot:run
curl http://127.0.0.1:8080/api/health
```

`application-prod.yml` 为生产 Profile，可执行 JAR 通过 `mvn package` 生成；生产镜像与发布包均打包为可执行 Spring Boot JAR。

### 5.3 前端开发启动

```bash
cd frontend
pnpm install
pnpm run dev
```

开发态 `/api` 代理至 `http://localhost:8080`；若后端使用其他端口，可执行 `VITE_API_TARGET=http://localhost:8081 pnpm run dev`。登录后默认进入 `/portfolio/overview`。

## 6. 冒烟与全栈自检

```bash
# v1.0 黑盒冒烟（8 项：健康探针、登录、元数据/菜单、三大核心查询、标杆台账查询、流式导出 BOM、越权 403、审计落盘）
./scripts/smoke-v1.sh http://localhost:8080
# Windows
powershell -ExecutionPolicy Bypass -File scripts\smoke-v1.ps1 -BaseUrl http://localhost:8080

# 全栈架构门禁
./scripts/arch-check.sh
# Windows
powershell -ExecutionPolicy Bypass -File scripts\arch-check.ps1
```

冒烟脚本仅执行只读查询、登录、导出与越权探测，不修改业务数据，可安全重复执行。架构门禁串联后端 `mvn test`（含 `ArchitectureGuardTest`、`CkMapperLintTest`）、Java 行数巡检、前端 `vue-tsc --noEmit` / ESLint / Vitest 与 `.ts`/`.vue` 行数巡检（软上限 300 行、硬上限 500 行）。

## 7. 仓库目录结构

```text
risk/
├── backend/                         # Spring Boot 模块化单体（analytics / platform / common）
├── frontend/                        # Vue 3 + TypeScript + Vite 前端
├── deploy/
│   ├── docker/                      # backend/frontend Dockerfile、生产/演示 Compose、.env.example
│   ├── nginx/                       # default.conf 生产级 Nginx 模板（含流式导出调优）
│   ├── bare-metal/
│   │   ├── linux/                   # 打包脚本、systemd 单元、Nginx 站点、env.conf.example
│   │   └── windows/                 # 打包脚本、PID 启停脚本、Nginx 站点、env.ps1.example
│   └── mysql/                       # init/ 全量 SQL、init-all.sh / init-all.ps1、本地 compose
├── scripts/                         # smoke-v1.sh/.ps1、arch-check.sh/.ps1
├── docs/
│   ├── v1.0/DEPLOYMENT_GUIDE.md     # v1.0 部署、升级、回滚与排障手册
│   ├── phase4d/                     # Phase 4D 规格文档
│   └── rules/frontend-dev-guide.md  # 前端开发规范
├── AGENTS.md                        # 架构宪法与开发红线
└── README.md
```

## 8. 文档索引

- v1.0 部署与运维手册：[docs/v1.0/DEPLOYMENT_GUIDE.md](docs/v1.0/DEPLOYMENT_GUIDE.md)
- 全局架构宪法与红线：`AGENTS.md`（AI 规则薄入口：`.codebuddy/rules/arch.mdc`）
- 前端开发规范：`docs/rules/frontend-dev-guide.md`
- 阶段规格文档：`docs/version1.0/phase0/`、`docs/version1.0/phase1/`、`docs/version1.0/phase2/`、`docs/version1.0/phase2b/`、`docs/version1.0/phase2c/`、`docs/version1.0/phase3a/`、`docs/version1.0/phase3b/`、`docs/version1.0/phase3c/`、`docs/version1.0/phase3d/`、`docs/version1.0/phase3e/`、`docs/version1.0/phase4a/`、`docs/version1.0/phase4b/`、`docs/version1.0/phase4c/`、`docs/version1.0/phase4d/`
