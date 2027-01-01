# Risk Analytics MVP

组合风险与绩效分析工作台：Spring Boot 3.2 + MyBatis（MySQL 8 配置/主数据 + ClickHouse 只读分析）+ Vue 3 / TypeScript / Vite 前端，附 Nginx 生产交付配置与全栈架构门禁。

## 1. 环境要求

- JDK 17+ / Maven 3.8+
- Node.js 20+ / pnpm 10+
- Docker（MySQL 8 容器与 Nginx 交付验证）
- 可访问的测试 ClickHouse 实例

## 2. 启动 MySQL 8（配置与主数据）

```bash
docker compose -f deploy/mysql/docker-compose.yml up -d
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root -e "USE risk_mvp; SHOW TABLES; SELECT username, data_scope FROM sys_user;"
```

默认端口 `3307`，库 `risk_mvp`，账号 `root / risk_mvp_root`，初始化脚本位于 `deploy/mysql/init/`。预置测试账号：`tester / Risk@123456`。

## 3. 配置并启动后端

复制配置模板并填入测试 ClickHouse 连接（该文件已被 `.gitignore` 忽略）：

```bash
cp backend/src/main/resources/application-local.yml.example backend/src/main/resources/application-local.yml
```

`backend/src/main/resources/application-local.yml` 示例：

```yaml
risk:
  datasource:
    mysql:
      jdbc-url: jdbc:mysql://127.0.0.1:3307/risk_mvp?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
      username: root
      password: risk_mvp_root
    clickhouse:
      jdbc-url: jdbc:ch://<CLICKHOUSE_HOST>:8123/<DATABASE>
      username: <CLICKHOUSE_USERNAME>
      password: <CLICKHOUSE_PASSWORD>
```

默认后端端口 `8080`（可用 `SERVER_PORT` 覆盖），系统平台日与默认区间天数保存在 MySQL `sys_config` 的 `platform_date`、`default_date_range_days`，需与 ClickHouse 数据日期对齐：

```bash
cd backend && SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
# Windows PowerShell
# $env:SPRING_PROFILES_ACTIVE='local'; mvn spring-boot:run
curl http://127.0.0.1:8080/api/health
```

## 4. 前端开发启动

```bash
cd frontend
pnpm install
pnpm run dev
```

开发态 `/api` 代理至 `http://localhost:8080`；若后端使用其他端口，可执行 `VITE_API_TARGET=http://localhost:8081 pnpm run dev`。登录后默认进入 `/portfolio/overview`（支持左侧常驻 / 顶部悬浮导航切换与多标签页管理）。

## 5. 生产打包与 Nginx 交付

```bash
cd frontend && pnpm run build
cd ..
docker compose -f deploy/nginx/docker-compose.yml up -d
curl http://127.0.0.1/api/health
```

`deploy/nginx/nginx.conf` 托管 `frontend/dist/`、配置 SPA `try_files` 回退与 `/api/` 反代：

- Docker 模式：使用 `http://host.docker.internal:8080/api/`（`docker-compose.yml` 已配置 `host-gateway`），宿主机端口可通过 `NGINX_PORT` 覆盖。
- 裸机模式：将 `root` 改为本机 `frontend/dist` 绝对路径，并将 `proxy_pass` 改为 `http://127.0.0.1:8080/api/`。

配置语法校验：

```bash
docker run --rm -v "$(pwd)/deploy/nginx/nginx.conf:/etc/nginx/conf.d/default.conf:ro" nginx:1.27-alpine nginx -t
```

## 6. 全栈一键自检

```bash
# Linux / macOS
./scripts/arch-check.sh

# Windows PowerShell
powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```

串联后端 `mvn test`（含 `ArchitectureGuardTest`、`CkMapperLintTest`）、Java 行数巡检、前端 `vue-tsc --noEmit` / ESLint / Vitest 与 `.ts`/`.vue` 行数巡检（软上限 300 行、硬上限 500 行）。

## 7. 规范与文档索引

- 全局架构宪法与红线：`AGENTS.md`（AI 规则薄入口：`.codebuddy/rules/arch.mdc`）
- 前端新增子模块与菜单操作手册：`docs/rules/frontend-dev-guide.md`
- 阶段规格文档：`docs/phase0/`、`docs/phase1/`、`docs/phase2/`、`docs/phase2b/`、`docs/phase2c/`、`docs/phase3a/`