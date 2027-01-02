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

默认端口 `3307`，库 `risk_mvp`，账号 `root / risk_mvp_root`，初始化脚本位于 `deploy/mysql/init/`（按编号顺序执行；Phase 4A 的 `10_rbac_and_dict_schema.sql`、Phase 4B 的 `11_user_auth_and_audit_schema.sql` 与 Phase 4C 的 `12_sql_report_schema.sql` 均幂等，可重复执行）。

预置双角色测试账号（密码均为 `Risk@123456`）：

| 账号 | 角色 | 权限范围 |
| :--- | :--- | :--- |
| `tester` | `ADMIN` | 全部「投资分析」菜单（含统一动态台账）+ 修改右上角平台日 + 「系统管理」下「基础配置」（指标库管理、系统模板管理、数据字典管理、台账报表管理）与「权限与审计」（用户与组合授权、操作审计日志）全部功能，默认 `data_scope = ALL` |
| `analyst` | `USER` | 仅「投资分析」菜单，平台日只读，默认 `data_scope = ASSIGNED`；不可见「系统管理」，手动访问 `/admin/**` 弹“权限不足”并回退产品总览，调用管理接口返回 HTTP 403 |

`analyst` 默认授权测试组合 `0000000`、`0900099C93`（`sys_user_portfolio`，可在库中自行增删；管理员可在「用户与组合授权」中切换 `ALL / ASSIGNED` 并即时刷新权限缓存）。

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

## 5. 系统管理后台（仅 ADMIN）

「系统管理」分两个二级业务域（均仅 `tester(ADMIN)` 可见，普通用户隐藏，路由守卫与 HTTP 403 拦截统一轻提示“权限不足”，绝不跳转孤立 403 报错页）：

**基础配置**

- **指标库管理**（`/admin/metrics`）：探查已注册 ClickHouse 表（`RegisteredCkTable` 白名单）与 `system.columns` 物理列，零代码上架/编辑/停用指标并分配模块；保存后前后端缓存自动热刷新，切回投研页即时生效。
- **系统模板管理**（`/admin/templates`）：按模块维护 `SYSTEM` 预置模板的展示列顺序、默认走势列与默认模板（每模块至少保留一套 SYSTEM 默认模板，留底护栏自动拦截）。
- **数据字典管理**（`/admin/dicts`）：维护 `sys_dict` 码值中文标签（新增/编辑/启停/删除），保存后全站渲染层翻译与 CSV 导出即时生效；码值展示翻译，筛选与联动传参保持原始码值。
- **台账报表管理**（`/admin/reports`）：双态隔离管理 SQL 台账草稿与不可变发布快照；在线编排受控 SQL（`CkSqlLinter` + `RegisteredCkTable` 白名单）、表/列参考、LIMIT 5 试运行预览与自动推演列、一键同步列配置（保留中文表头与字典绑定并清理残留列）、筛选配置、菜单挂载（台账报表/组合分析）与历史版本一键回滚；发布/下线/回滚后即时热刷新统一导航菜单。

**权限与审计**

- **用户与组合授权**（`/admin/users`）：账号新增/编辑/启用停用、管理员重置密码、角色切换与组合数据范围（`ALL` 全部组合 / `ASSIGNED` 指定组合）配置；保存后立即失效 `PortfolioAccessPolicy` 缓存。内置防自锁（禁止禁用或降级当前登录账号）与末位管理员保护（至少保留一个启用中的 `ADMIN`）。
- **操作审计日志**（`/admin/audit-logs`）：只读分页查询（时间范围、操作人、动作分类、仅看慢查询、仅看失败），展示耗时 `durationMs` 与脱敏参数摘要，慢查询（≥ 3000ms）与失败状态醒目标记；不提供任何修改或删除接口。审计覆盖 `AUTH`、`ADMIN_WRITE`、`EXPORT`、`QUERY`，通过有界异步线程池落盘，队列满或写库异常仅 WARN 丢弃，绝不阻塞主链路。

### 5.1 全量导出与生产护栏

- 总览/持仓全量资产/交易资产明细统一经 `GET /api/analytics/{overview/export, holding/full-assets/export, trade/records/export}` 受控流式导出 UTF-8 BOM CSV：单次硬上限 50,000 行、每批 2,000 行分页投影并即时 flush，模板列复用 `CkMetricProjector` 与 `BigDecimal` 格式化，字典码值按 `platform/dict` 内存缓存翻译为中文。
- 导出并发由 `ExportConcurrencyGuard` 限制（全局上限 3、单用户上限 1），超限返回 HTTP `429`；前端统一通过 `core/fileDownload.ts` 携带鉴权 Header 下载，`400`（超限）/`403`（权限不足）/`429`（并发限流）先解析 JSON 错误信息弹出轻提示，绝不下载损坏文件。
- ClickHouse 查询统一挂载 `max_execution_time = 15` 秒执行超时；`CkMetricProjector` 与 MyBatis `CkSlowQueryInterceptor` 对单次 CK 查询耗时 ≥ 3000ms 输出结构化 `CK_SLOW_QUERY` WARN 告警。

### 5.2 台账报表引擎、统一动态菜单与配置同步

- **统一菜单合并**：登录后前端经 `GET /api/reports/menus` 拉取已发布 SQL 台账统一菜单（仅 `PUBLISHED` 快照），与原生静态菜单按 `groupKey` / `parentMenuKey` / `sortOrder` 合并；「投资分析」下分为「组合分析」与「台账报表」主菜单，SQL 台账可挂载至任一主菜单，未发布任何台账时自动隐藏空「台账报表」容器。
- **受控唯一执行通道**：`CkReportExecutor` 只读已发布快照，强制 `PortfolioAccessPolicy.assertCanAccessAll`、组合数 ≤ 20、日期跨度 ≤ 366 天、15 秒执行超时；`CkSqlLinter` 拦截 `FINAL`、`SELECT *`、`JOIN`、多语句与未注册表名；查询返回强类型 `TabularPageResponse`（`PORTFOLIO_NAME` / `ASSET_BASIC` 声明式 Java 内存补齐，零 CK JOIN，数值按 `BigDecimal` 与列小数位精确格式化，字典列透传原始码值由页面翻译）。
- **流式导出**：`POST /api/reports/{reportCode}/export` 复用 `ExportConcurrencyGuard`（超限 429）、`StreamingCsvWriter`（UTF-8 BOM CSV）、每批 2,000 行内存补齐与 50,000 行硬上限；导出时将字典码值经 `DictService` 翻译为中文标签，与页面展示一致。
- **跨环境 JSON 配置同步**：台账管理页多选「导出选中配置」生成 `report-configs-YYYYMMDD-HHmmss.json`；目标环境「导入同步配置」先调用 `/sync/preview` 做无副作用 Linter/菜单校验与结构化 Diff（`NEW` / `CHANGED` / `UNCHANGED` / `INVALID`），左侧勾选列表默认勾选 `NEW`/`CHANGED`、锁定 `INVALID`，右侧展示 SQL 行级差异与配置字段差异；点击「导入选中项至草稿」调用 `/sync/apply` 事务性仅写入工作草稿并清空试运行摘要，绝不直接覆盖线上已发布版本，需先试运行验证再手动发布。

## 6. 生产打包与 Nginx 交付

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

## 7. 全栈一键自检

```bash
# Linux / macOS
./scripts/arch-check.sh

# Windows PowerShell
powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```

串联后端 `mvn test`（含 `ArchitectureGuardTest`、`CkMapperLintTest`）、Java 行数巡检、前端 `vue-tsc --noEmit` / ESLint / Vitest 与 `.ts`/`.vue` 行数巡检（软上限 300 行、硬上限 500 行）。

## 8. 规范与文档索引

- 全局架构宪法与红线：`AGENTS.md`（AI 规则薄入口：`.codebuddy/rules/arch.mdc`）
- 前端新增子模块与菜单操作手册：`docs/rules/frontend-dev-guide.md`
- 阶段规格文档：`docs/phase0/`、`docs/phase1/`、`docs/phase2/`、`docs/phase2b/`、`docs/phase2c/`、`docs/phase3a/`、`docs/phase3b/`、`docs/phase3c/`、`docs/phase3d/`、`docs/phase3e/`、`docs/phase4a/`、`docs/phase4b/`、`docs/phase4c/`