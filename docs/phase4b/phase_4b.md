# Phase 4B Spec Overview：数据权限治理、异步审计与流式全量导出加固

## 1. 背景与目标

本阶段承接 **Phase 4A（管理配置后台、统一数据字典翻译与 `ADMIN` 权限闭环）**，面向多账号真实业务试用场景，补齐数据权限治理、流式全量导出、全链路异步审计与 ClickHouse 生产防打爆护栏。

Phase 4B 核心目标：
1. **用户与组合数据权限可视化治理**：在「系统管理」下平级新增 **「权限与审计」**（`用户与组合授权 | 操作审计日志`），支持账号 CRUD、重置密码、角色切换与组合数据范围配置（`ALL` 全部组合 / `ASSIGNED` 指定组合），保存后即时失效 `PortfolioAccessPolicy` 缓存；内置防自锁与末位管理员护栏。
2. **异步非阻塞操作与查询审计 + ClickHouse 生产护栏**：落地 `sys_audit_log` 与 `@AuditLog` 切面（走有界异步线程池，满载降级丢弃、绝不阻塞主链路），覆盖 `AUTH`（登录登出）、`ADMIN_WRITE`（管理端写操作）、`EXPORT`（全量导出）与 `QUERY`（`/api/analytics/**` 普通查询），精确记录 `duration_ms` 与 `is_slow`（$\ge 3000\text{ms}$）；ClickHouse 查询链路统一挂载 15 秒执行超时与 3 秒慢查询结构化告警。
3. **受控流式全量 CSV 导出引擎**：落地 `platform/export` 流式导出底座（UTF-8 BOM CSV、复用 `CkMetricProjector` 模板列 + `BigDecimal` 格式化 + `platform/dict` 中文翻译、单次 50,000 行硬上限、并发信号量限流返回 `429`），在「产品总览」「持仓-全量资产」「交易-资产明细」以 **「全量导出」** 替换原有「导出当前页」。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 4B，AI 编程工具**严禁**提前实现：
- **严禁引入重型异步任务队列（如 Kafka/RabbitMQ/导出任务中心）**：导出采用受控同步流式写出 + 轻量信号量限流。
- **严禁引入 POI `.xlsx` 导出依赖**：首期统一输出带 UTF-8 BOM 的流式 CSV。
- **严禁提供审计日志的修改或删除接口**：`sys_audit_log` 仅允许只读分页筛选查询。
- **严禁审计静默高频元数据读接口**（如 `/api/meta/dicts`、菜单、心跳），避免日志注水。
- **严禁实现通用台账报表引擎（留待后续阶段）**。

---

## 3. 跨 Task 共享契约

### 3.1 导航层级扩展（`core/navigation.ts`）

```text
[分组] 投资分析（所有登录用户可见，contextMode: 'portfolio'）
 └── 组合分析    → 顶部 Tab：产品总览 | 持仓分析 | 交易分析

[分组] 系统管理（requiresAdmin: true，contextMode: 'none'）
 ├── 基础配置    → 顶部 Tab：指标库管理 | 系统模板管理 | 数据字典管理
 └── 权限与审计  → 顶部 Tab：用户与组合授权 | 操作审计日志
```

### 3.2 用户数据范围与权限护栏

- `data_scope` 枚举：`ALL`（全部组合可见） / `ASSIGNED`（仅可见 `sys_user_portfolio` 显式授权组合）。
- 默认策略：`ADMIN` 默认 `ALL`，普通 `USER` 默认 `ASSIGNED`（管理员可在后台手动为特定 `USER` 切换为 `ALL`）。
- 硬护栏：禁止禁用或降级当前登录的自己；禁止停用或降级全站最后一个启用中的 `ADMIN`。

### 3.3 后端新增接口总览

| 路径 | 方法 | 权限 | 职责 |
| :--- | :--- | :--- | :--- |
| `/api/admin/users` | `GET` / `POST` | `ADMIN` | 用户分页查询、新增账号（含初始角色与 `dataScope`） |
| `/api/admin/users/{id}` | `PUT` | `ADMIN` | 修改用户姓名、角色、启用状态、`dataScope`（含防自锁与末位管理员校验） |
| `/api/admin/users/{id}/reset-password` | `PUT` | `ADMIN` | 管理员重置用户密码 |
| `/api/admin/users/{id}/portfolios` | `GET` / `PUT` | `ADMIN` | 查询/覆盖更新用户授权组合列表（写后即时刷新权限缓存） |
| `/api/admin/audit-logs` | `GET` | `ADMIN` | 审计日志只读分页查询（支持时间、操作人、动作分类、`onlySlow`、`onlyFailed` 筛选） |
| `/api/analytics/overview/export` | `GET` | 已登录 | 产品总览按模板流式全量 CSV 导出 |
| `/api/analytics/holding/full-assets/export` | `GET` | 已登录 | 持仓-全量资产按模板流式全量 CSV 导出 |
| `/api/analytics/trade/records/export` | `GET` | 已登录 | 交易-资产明细按模板流式全量 CSV 导出 |

---

## 4. 全局不变量与防回归红线

1. **审计绝不拖慢或打断主链路**：异步线程池队列满或写库异常时仅记录 `WARN` 日志并丢弃，严禁向业务线程抛异常；严禁落盘密码、Token 或完整大结果集。
2. **权限实时生效**：授权变更后立即失效缓存；普通用户越权请求组合返回 `403`，前端弹“权限不足”轻提示且不跳 403 死页。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；零 `any`、零 `Map<String, Object>`、零 Emoji；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_4b_01_TASK1_USER_AND_PORTFOLIO_AUTH_BACKEND.md` | MySQL 迁移补齐 `data_scope`/`enabled` 与授权表；用户 CRUD、重置密码、组合授权接口与 `PortfolioAccessPolicy` 缓存即时刷新 + 护栏单测 | Phase 4A 完成 |
| Task 2 | `phase_4b_02_TASK2_AUDIT_LOG_AND_CK_GUARDRAILS.md` | `sys_audit_log` 建表、`@AuditLog` 异步切面（覆盖 `AUTH`/`ADMIN_WRITE`/`EXPORT`/`QUERY`，记录 `duration_ms` 与 `is_slow`）、只读查询接口、CK 15s 超时与 3s 慢查询告警、导出并发信号量（`429`） | Task 1 |
| Task 3 | `phase_4b_03_TASK3_BACKEND_STREAMING_EXPORT_ENGINE.md` | `platform/export` 流式 UTF-8 BOM CSV 底座（50,000 行上限、`BigDecimal` 格式化、字典翻译）+ 总览/持仓/交易 3 个 `/export` 端点 | Task 2 |
| Task 4 | `phase_4b_04_TASK4_FRONTEND_AUTH_AND_AUDIT_ADMIN_UI.md` | 导航挂载「权限与审计」；`features/admin/` 落地「用户与组合授权」与「操作审计日志」（含仅看慢查询/仅看失败快捷开关） | Task 3 |
| Task 5 | `phase_4b_05_TASK5_FRONTEND_FULL_EXPORT_AND_E2E.md` | 总览/持仓/交易接入后端「全量导出」按钮（防连点与 `429`/`403`/超限提示）；更新文档与全栈 `arch-check` 闭环验收 | Task 4 |