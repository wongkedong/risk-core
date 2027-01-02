# Phase 4D Spec Overview：v1.0 生产交付、双形态部署与全栈收尾

## 1. 背景与目标

本阶段承接 **Phase 4C（通用台账报表引擎与配置同步）**，不新增业务表与新功能模块，聚焦 **v1.0 正式基线收口**：完成后端生产级加固与从零建库幂等验证、前端合规体检与双主题打磨、Docker（生产/演示分离）与裸机（x86_64 Linux + x64 Windows）双形态部署编排，以及端到端自动化冒烟与交付文档闭环。

Phase 4D 核心目标：
1. **后端生产加固与空库初始化验证**：落地 `application-prod.yml`、JWT 强密钥启动期拦截、受控健康探针（检测进程及 MySQL/ClickHouse 连通性）与脱敏滚动日志；验证 Phase 1–4C 全部 MySQL 脚本在全新空库上按序执行一次成功、重复执行 100% 幂等（保留现有 `tester`/`ADMIN` 与 `analyst`/`USER` 初始账号）。
2. **前端合规体检、双主题打磨与构建优化**：清查全站逼近或超过 300 行软上限的组件并拆薄，修复 Phase 4A–4C 管理页与 Diff 弹窗的深浅双主题样式断层，优化 Vite 分包策略并清理死代码。
3. **双形态生产部署编排**：
   - **生产级 Nginx 模板**（双形态共用）：静态资源缓存、SPA 路由回退，以及针对流式 CSV 导出端点的 `proxy_buffering off` 与 `120s` 读超时专项调优；
   - **Docker 形态**：严格区分 **默认生产编排**（`docker-compose.prod.yml`，仅启动后端 + 前端 Nginx，直连外部 MySQL/ClickHouse）与 **单机本地演示编排**（`docker-compose.demo.yml`，附带本地 MySQL/ClickHouse 容器）；
   - **裸机形态**：同时提供 **x86_64 Linux**（`systemd` + Nginx + Shell 打包/启停脚本）与 **x64 Windows**（PowerShell 打包/启停脚本 + Nginx 配置）。
4. **v1.0 自动化冒烟与交付文档**：落地跨平台可重复黑盒冒烟脚本（Linux Shell + Windows PowerShell），更新 `README.md` 并落地 `docs/v1.0/DEPLOYMENT_GUIDE.md`，正式锁定 v1.0 发布基线。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 4D，AI 编程工具**严禁**提前实现：
- **严禁新增业务功能、新菜单或新 MySQL 业务表**（如菜单级 RBAC、新分析模块等留待 Phase 5）。
- **严禁改动现有业务接口契约与数据口径**（总览、持仓、交易、管理后台、台账引擎均保持零破坏）。
- **严禁修改现有默认初始化账号体系**（保留 `tester`/`ADMIN` 与 `analyst`/`USER`，仅在部署文档中提示生产上线后通过后台重置密码）。
- **严禁引入 Kubernetes/Helm 等重型云原生编排**（v1.0 仅交付 Docker Compose 与 Linux/Windows 裸机双形态）。

---

## 3. 跨 Task 共享契约

### 3.1 生产环境核心环境变量契约（`.env.example`）

| 变量名 | 必填 | 默认值（仅 `dev`） | 说明 |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | 是 | `prod` | 激活生产配置与 JWT 强密钥启动门禁 |
| `SERVER_PORT` | 否 | `8080` | 后端服务监听端口 |
| `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD` | 是 | - | 外部 MySQL 8 连接信息 |
| `CK_URL` / `CK_USERNAME` / `CK_PASSWORD` | 是 | - | 外部 ClickHouse 连接信息（含 `max_execution_time=15`） |
| `APP_JWT_SECRET` | 是（`prod` 强制） | - | 长度 $\ge 32$ 字符的外部强密钥；`prod` 下缺失或为默认值直接阻断启动 |
| `APP_CORS_ALLOWED_ORIGINS` | 否 | `http://localhost` | 允许的前端来源白名单 |
| `APP_EXPORT_MAX_ROWS` | 否 | `50000` | 流式全量 CSV 导出硬上限 |
| `FRONTEND_PORT` | 否 | `80` | Nginx 对外服务端口 |

### 3.2 Nginx 流式导出专项契约

针对 `/api/analytics/overview/export`、`/api/analytics/holding/full-assets/export`、`/api/analytics/trade/records/export` 及 `/api/reports/` 下的 `/export` 端点，Nginx 必须配置：
- `proxy_buffering off;`
- `proxy_request_buffering off;`
- `proxy_read_timeout 120s;`
- `proxy_send_timeout 120s;`

---

## 4. 全局不变量与 v1.0 发布门槛（Exit Criteria）

1. **全栈门禁 100% 绿灯**：`./scripts/arch-check.sh`（及 Windows `scripts/arch-check.ps1`）零报错通过，涵盖编译、全量单测、ArchUnit、SQL Lint、ESLint、TypeScript 类型检查与文件行数门禁。
2. **文件体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；零 `any`、零 `Map<String, Object>`、零 Emoji。
3. **双形态可验证**：Docker 生产/演示编排配置合法且镜像可构建；x86_64 Linux 与 x64 Windows 裸机打包与启停脚本均通过语法校验。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_4d_01_TASK1_BACKEND_HARDENING_AND_CLEAN_DB_INIT.md` | `application-prod.yml`、JWT 强密钥启动门禁、受控健康探针、脱敏滚动日志、MySQL 从零空库全量初始化索引脚本与幂等验证 | Phase 4C 完成 |
| Task 2 | `phase_4d_02_TASK2_FRONTEND_POLISH_AND_THEME_COMPLIANCE.md` | 全站组件体积巡检与超行拆薄、4A–4C 深浅双主题视觉对齐、Vite 生产分包优化与死代码清理 | Task 1 |
| Task 3 | `phase_4d_03_TASK3_DOCKER_AND_BARE_METAL_DEPLOY.md` | 生产 Nginx 模板（流式导出调优）、Docker 生产与演示双编排、x86_64 Linux 与 x64 Windows 裸机打包/启停模板 | Task 2 |
| Task 4 | `phase_4d_04_TASK4_V1_SMOKE_TEST_AND_RELEASE_DOCS.md` | 跨平台 v1.0 黑盒冒烟脚本（Shell + PowerShell）、`README.md` 与 `docs/v1.0/DEPLOYMENT_GUIDE.md`、全栈 `arch-check` 终验 | Task 3 |