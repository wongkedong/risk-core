# Phase 4C Spec Overview：通用台账报表引擎（受控在线 SQL、统一菜单挂载与配置同步）

## 1. 背景与目标

本阶段承接 **Phase 4B（数据权限治理、异步审计与流式全量导出）**，将“指标库模板无法完全覆盖的定制口径、字段表达式变换、固定表头台账”彻底平台化，实现**零前端发版、受控在线 SQL 编排、统一菜单动态挂载与跨环境 JSON 配置同步**。

Phase 4C 核心目标：
1. **双态隔离的受控在线 SQL 编排**：采用 `sys_report_def`（工作草稿）与 `sys_report_version`（不可变发布快照）双态隔离；线上查询与前端导航始终只读已发布快照。所有字段增删、数值倍率缩放、字符串替换均通过 ClickHouse 受控 `SELECT` 表达式完成；通过 **试运行（`LIMIT 5`）** 自动从 `ResultSetMetaData` 推演输出列并一键同步列配置，发布即快照、异常一键回滚。
2. **`RegisteredCkTable` 白名单强门禁**：`CkSqlLinter` 在保存、试运行、发布与配置同步预检四处统一拦截——`FROM` 目标表**必须命中 `RegisteredCkTable` 枚举白名单**，硬禁止 `FINAL`、`SELECT *`、`JOIN`、多语句与非 `SELECT` 写操作，强制校验 `:portIds` 与日期占位符。
3. **统一菜单模型动态挂载**：SQL 台账（`menuType = 'SQL_REPORT'`）与原生业务页面（`NATIVE`）共享完全一致的导航与权限码属性；支持在「系统管理 → 基础配置 → 台账报表管理」中可视化配置挂载至「投资分析」下任意现有主菜单（默认「台账报表」，也支持挂到「组合分析」），硬屏蔽「系统管理」分组，为后续菜单级 RBAC 铺平道路。
4. **跨环境 JSON 配置同步与 Diff 对比**：支持多选导出可移植 JSON 配置包、目标环境无副作用预检与结构化 Diff（`NEW` / `CHANGED` / `UNCHANGED` / `INVALID`）以及事务性选择性导入（仅写入工作草稿，绝不直接覆盖线上已发布版本）。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 4C，AI 编程工具**严禁**提前实现：
- **严禁放开未注册的 ClickHouse 物理表**：`CkSqlLinter` 必须严格校验 `FROM` 表名位于 `RegisteredCkTable` 白名单内。
- **严禁导入外部 JSON 时直接覆盖线上已发布版本**：选择性导入仅写入 `sys_report_def` 工作草稿，需在目标环境试运行验证后再由管理员手动点击「发布」。
- **严禁在 `meta` 层发明元数据计算公式 DSL**（如 `scaleFactor`）：一切数值缩放与字符串处理统一在受控 SQL `SELECT` 表达式中完成。
- **严禁将 SQL 台账挂载至「系统管理」分组**。

---

## 3. 跨 Task 共享契约

### 3.1 统一菜单模型契约（`NATIVE` / `SQL_REPORT` 同构）

| 属性 | 原生菜单示例 | SQL 台账菜单示例 | 说明 |
| :--- | :--- | :--- | :--- |
| `menuCode` | `analytics:overview` | `report:holding_valuation_ledger` | 全局唯一菜单主键 |
| `menuName` | `产品总览` | `持仓估值核对台账` | 抽屉 / 顶部 Tab 显示名 |
| `menuType` | `NATIVE` | `SQL_REPORT` | 区分原生组件与动态台账壳 |
| `groupKey` | `INVESTMENT_ANALYSIS` | `INVESTMENT_ANALYSIS` | 固定归属「投资分析」分组 |
| `parentMenuKey` | `portfolio-analysis` | `ledger-reports`（可配为 `portfolio-analysis` 等） | 挂载目标主菜单 |
| `routePath` | `/analytics/overview` | `/reports/holding_valuation_ledger` | 统一命中 `/reports/:reportCode` |
| `contextMode` | `portfolio-date` | `portfolio-date` | 只读消费顶部组合与日期栏 |
| `permissionCode` | `menu:analytics:overview` | `menu:report:holding_valuation_ledger` | 统一权限码，便于后续菜单 RBAC |
| `sortOrder` | `10` | `10` | 同级菜单排序权重 |

### 3.2 导航结构扩展

```text
[分组] 投资分析（所有登录用户可见，contextMode: 'portfolio'）
 ├── 组合分析    → 产品总览 | 持仓分析 | 交易分析（+ 可选挂载的 SQL 台账 Tab）
 └── 台账报表    → 持仓估值核对台账 | 成交与税费核对台账（动态发布台账默认挂载点）

[分组] 系统管理（requiresAdmin: true，contextMode: 'none'）
 ├── 基础配置    → 指标库管理 | 系统模板管理 | 数据字典管理 | 台账报表管理
 └── 权限与审计  → 用户与组合授权 | 操作审计日志
```

### 3.3 后端新增接口总览

| 路径 | 方法 | 权限 | 职责 |
| :--- | :--- | :--- | :--- |
| `/api/admin/reports` | `GET` / `POST` | `ADMIN` | 台账草稿列表查询、新建台账草稿 |
| `/api/admin/reports/{reportCode}` | `GET` / `PUT` / `DELETE` | `ADMIN` | 草稿详情、更新草稿、删除未发布草稿 |
| `/api/admin/reports/{reportCode}/dry-run` | `POST` | `ADMIN` | Linter 校验 + 1 组合/1 日 `LIMIT 5` 试运行，返回预览与推演列 |
| `/api/admin/reports/{reportCode}/publish` | `POST` | `ADMIN` | 校验通过后生成不可变快照并切换线上发布版本 |
| `/api/admin/reports/{reportCode}/disable` | `POST` | `ADMIN` | 下线台账（清空线上生效态，保留草稿与历史快照） |
| `/api/admin/reports/{reportCode}/versions` | `GET` | `ADMIN` | 查询不可变发布快照历史列表 |
| `/api/admin/reports/{reportCode}/rollback/{versionNo}` | `POST` | `ADMIN` | 回滚至指定历史快照（同步恢复草稿并切换线上版本） |
| `/api/admin/reports/sync/export` | `POST` | `ADMIN` | 多选导出标准可移植 JSON 配置包 |
| `/api/admin/reports/sync/preview` | `POST` | `ADMIN` | 无副作用目标环境 Linter 预检 + 结构化 Diff 对比 |
| `/api/admin/reports/sync/apply` | `POST` | `ADMIN` | 事务性选择性导入至工作草稿（绝不直接发布） |
| `/api/reports/menus` | `GET` | 已登录 | 获取全部已发布 SQL 台账的统一菜单定义列表 |
| `/api/reports/{reportCode}/query` | `POST` | 已登录 | 业务端分页查询已发布台账（`TabularPageResponse`） |
| `/api/reports/{reportCode}/export` | `POST` | 已登录 | 业务端流式全量 UTF-8 BOM CSV 导出 |

---

## 4. 全局不变量与防回归红线

1. **全链路生产护栏继承**：`CkReportExecutor` 唯一受 `ArchUnit` 放行，强制执行 `PortfolioAccessPolicy.assertCanAccessAll`、组合数 $\le 20$、日期跨度 $\le 366$ 天、15 秒超时、3 秒慢查询告警、导出 50,000 行上限与并发信号量 `429` 限流；后台全量写/同步动作打 `@AuditLog(ADMIN_WRITE)`，业务查询与导出打 `@AuditLog(QUERY / EXPORT)`。
2. **零 CK `JOIN` 与强类型协议**：跨维表补齐统一走声明式 Java 内存补齐（`PORTFOLIO_NAME` / `ASSET_BASIC`）；返回协议严格使用强类型 `TabularPageResponse` 与 `ReportSyncDiffItem`，零 `Map<String, Object>`。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；零 `any`、零 Emoji；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_4c_01_TASK1_REPORT_SCHEMA_LINTER_AND_ADMIN_API.md` | MySQL 幂等建表与 2 张标杆种子；`CkSqlLinter`（`RegisteredCkTable` 白名单）；管理端 CRUD、试运行推演列、发布快照、下线与回滚 + 审计 | Phase 4B 完成 |
| Task 2 | `phase_4c_02_TASK2_REPORT_CONFIG_SYNC_BACKEND.md` | `ReportSyncService`：多选 JSON 导出、目标环境无副作用预检与结构化 Diff（`NEW`/`CHANGED`/`UNCHANGED`/`INVALID`）、选择性导入草稿 + 审计 | Task 1 |
| Task 3 | `phase_4c_03_TASK3_REPORT_EXECUTOR_MENU_AND_EXPORT.md` | `CkReportExecutor`（只读发布快照 + 内存补齐 + `BigDecimal`）、统一菜单下发、业务查询与流式 CSV 导出（复用 `429` 与 50,000 行上限）+ `ArchUnit` | Task 2 |
| Task 4 | `phase_4c_04_TASK4_FRONTEND_UNIFIED_NAV_AND_REPORT_VIEW.md` | 前端原生与动态 SQL 菜单统一合并、`/reports/:reportCode` 路由、`LedgerReportView.vue`、`ReportFilterBar.vue`、`TabularDataTable.vue` | Task 3 |
| Task 5 | `phase_4c_05_TASK5_FRONTEND_REPORT_ADMIN_UI.md` | 「台账报表管理」：列表、SQL 编排与筛选配置、试运行预览 + 一键同步列、菜单挂载配置、发布与历史版本回滚弹窗（热刷新导航树） | Task 4 |
| Task 6 | `phase_4c_06_TASK6_FRONTEND_CONFIG_SYNC_UI_AND_E2E.md` | 配置导出勾选与 `ReportSyncImportModal.vue`（上传预检 + SQL/列/筛选/菜单 Diff 对比 + 选择性导入）；更新文档与全栈 `arch-check` 闭环验收 | Task 5 |