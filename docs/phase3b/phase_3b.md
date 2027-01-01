# Phase 3B Spec Overview：层级 2 受控元数据列投影引擎与产品总览生产级扩充

## 1. 背景与目标

本阶段承接 **Phase 3A（通用多产品/时间段/平台日底座与产品总览表格重构）**，将指标库从“前端显隐 + 后端代码写死映射”升级为**层级 2：受控元数据列投影引擎**，并首批接入 ClickHouse 生产级宽表，使「产品总览（`overview`）」达到投研日终复盘的生产可用标准。

Phase 3B 核心目标：
1. **架构宪法与门禁精准演进**：在 `AGENTS.md`、`.codebuddy/rules/arch.mdc` 与 `ArchUnit` 中为 `com.risk.platform.metric.CkMetricProjector` 开出**唯一受控白名单**（允许其使用 ClickHouse 只读 `NamedParameterJdbcTemplate`），同时严禁其他任何业务类注入 `JdbcTemplate`。
2. **元数据驱动列投影（零代码加字段）**：扩展 MySQL `meta_metric` 增加物理绑定列（`metric_kind`、`source_table`、`source_column`、`value_type`），代码锁死 `RegisteredCkTable` 表白名单与查询骨架，加载时对照 CK `system.columns` 校验列名合法性，提供 `POST /api/platform/metrics/refresh` 热刷新能力。
3. **多宽表按需并发与锚点分页**：重构 `analytics/overview`，按模板命中的 `source_table` 集合并发调用 `CkMetricProjector`，采用“固定优先级锚点两步分页 + Java 内存左连接”消除多表 SQL `JOIN`，子表缺数优雅降级为 `null`（前端显示 `--`）。
4. **首批生产指标入库与前端检索增强**：通过幂等 SQL 脚本注册首批约 50~60 个生产级指标（涵盖 `tag_ptl_info`、`tag_ptl_perform_daily`、`tag_ptl_risk_daily`、`tag_ptl_fin_daily`、`tag_ptl_asset_allt`）及 3 套新 `SYSTEM` 模板；前端 `core/format.ts` 支持小数型/百分数型双口径百分比（种子默认小数型 `PERCENT`），`MetricTemplateModal.vue` 增补关键字搜索与分组折叠/全选。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 3B，AI 编程工具**严禁**提前实现：
- **严禁做无约束动态 SQL 引擎**：`source_column` 仅允许纯物理列名（正则 `^[A-Za-z_][A-Za-z0-9_]*$`），严禁在数据库配置 SQL 表达式、函数、`CASE WHEN` 或 `JOIN`。
- **严禁实现实时派生公式（`COMPUTED`）**：本阶段先预留 `metric_kind` 枚举位，所有首批指标均为 `DIRECT_COLUMN` 直取物理列。
- **严禁做指标库后台管理 CRUD 页面**：本阶段指标维护仍通过幂等 SQL 脚本完成，仅提供 `/api/platform/metrics/refresh` 刷新缓存接口。
- **严禁开发独立饼图/堆叠图组件**：大类资产配置统一由现有 `MetricDataTable.vue` 与 `MetricTrendPanel.vue` 承接。
- **严禁改造 `holding` 与 `trade` 切片**。

---

## 3. 整体架构与数据流

### 3.1 层级 2 受控列投影引擎（`com.risk.platform.metric`）

```text
MySQL meta_metric (metric_kind / source_table / source_column / value_type)
        │  [TTL 缓存 + POST /api/platform/metrics/refresh]
        ▼
CkColumnValidator (正则校验 + ClickHouse system.columns 实时核验)
        │
        ▼
CkMetricProjector (唯一受 ArchUnit 放行的 CK 只读 NamedParameterJdbcTemplate)
  ├─ 表名锁死：RegisteredCkTable 枚举白名单
  ├─ 骨架锁死：仅 SELECT 键列 + 当前模板勾选列，结构上杜绝 SELECT * / FINAL / JOIN
  └─ 强类型直读：按 value_type 直读 BigDecimal / String，零 Map<String, Object>、零浮点
```

### 3.2 `RegisteredCkTable` 首批表白名单与分页锚点优先级

| 优先级 | `RegisteredCkTable` 枚举 | 物理表名 | 主键形态 | 说明 |
| :---: | :--- | :--- | :--- | :--- |
| 0 (静态) | `DWD_PTL_INFO` | `dwd_ptl_info` | `PORT_ID` | 组合基础档案（复用 `MetaService` 缓存，不走 CK 分页） |
| 1 | `DWD_VAL_SUMMARY` | `dwd_val_summary` | `(PORT_ID, VALID_DATE)` | 估值与规模（默认第一锚点） |
| 2 | `TAG_PTL_PERFORM_DAILY` | `tag_ptl_perform_daily` | `(PORT_ID, VALID_DATE)` | 收益与业绩表现 |
| 3 | `TAG_PTL_RISK_DAILY` | `tag_ptl_risk_daily` | `(PORT_ID, VALID_DATE)` | 风险、久期与回撤 |
| 4 | `TAG_PTL_FIN_DAILY` | `tag_ptl_fin_daily` | `(PORT_ID, VALID_DATE)` | 大类资产配置（扁平 10 类） |
| 5 | `TAG_PTL_ASSET_ALLT` | `tag_ptl_asset_allt` | `(PORT_ID, VALID_DATE)` | 大类资产配置（理财穿透一级汇总） |
| 6 | `TAG_PTL_INFO` | `tag_ptl_info` | `(PORT_ID, VALID_DATE)` | 产品期限、开放日与费率标签 |

---

## 4. 跨 Task 共享契约

### 4.1 `meta_metric` 物理绑定扩展字段

- `metric_kind VARCHAR(16) NOT NULL DEFAULT 'DIRECT_COLUMN'`（`DIRECT_COLUMN` | `COMPUTED`）
- `source_table VARCHAR(64) NOT NULL`（对应 `RegisteredCkTable` 物理表名，如 `tag_ptl_perform_daily`）
- `source_column VARCHAR(64) NOT NULL`（物理列名，如 `PORT_RETURN_1Y`）
- `value_type VARCHAR(16) NOT NULL DEFAULT 'DECIMAL'`（`DECIMAL` | `TEXT` | `DATE`）

### 4.2 百分比双口径契约（`format_type`）

- `PERCENT`（默认，小数型）：后端返回 `0.0325`，前端乘以 `100` 展示为 `3.25%`。
- `PERCENT_VALUE`（百分数型）：后端返回 `3.25`，前端直接展示为 `3.25%`（不乘 `100`）。
- 若联调发现某物理列口径与默认相反，仅需 `UPDATE meta_metric SET format_type = 'PERCENT_VALUE' WHERE metric_code = '...'` 并调用 `POST /api/platform/metrics/refresh` 即可零代码生效。

---

## 5. 全局不变量与防回归红线

1. **`JdbcTemplate` 唯一白名单**：除 `com.risk.platform.metric.projector.CkMetricProjector` 外，后端任何类严禁注入或使用 `JdbcTemplate` / `NamedParameterJdbcTemplate`（由 `ArchitectureGuardTest` 强制拦截）。
2. **按需查表与零空列**：未选中的宽表严禁触发任何 CK 查询；单表仅 `SELECT` 当前模板勾选的物理列。
3. **锚点分页与缺数降级**：当模板不含 `dwd_val_summary`（如“风险与久期监控”模板）时，自动按优先级取 `tag_ptl_risk_daily` 作为分页锚点；其余子表缺数时对应指标返回 `null`（前端展示 `--`），绝不丢行。
4. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_3b_01_TASK1_ARCH_WHITELIST_AND_METRIC_SCHEMA.md` | 更新 `AGENTS.md` / `arch.mdc` / `ArchitectureGuardTest`（`CkMetricProjector` 唯一白名单）；MySQL 幂等脚本扩展 `meta_metric` 物理绑定列并灌入首批生产指标与 3 套 `SYSTEM` 模板 | Phase 3A 完成 |
| Task 2 | `phase_3b_02_TASK2_CK_METRIC_PROJECTOR_ENGINE.md` | `platform/metric` 落地 `RegisteredCkTable`、`CkColumnValidator`（`system.columns` 校验）、`CkMetricProjector`（列裁剪 + 强类型直读）、元数据缓存与 `/api/platform/metrics/refresh` | Task 1 |
| Task 3 | `phase_3b_03_TASK3_OVERVIEW_MULTI_TABLE_COORDINATOR.md` | 重构 `analytics/overview` 接入 `CkMetricProjector`，实现并发按需查询、固定优先级锚点两步分页、内存左连接与多宽表趋势对齐，清理旧手写估值 XML 死代码 | Task 2 |
| Task 4 | `phase_3b_04_TASK4_FRONTEND_FORMAT_AND_MODAL_UX.md` | `core/format.ts` 补齐 `PERCENT` / `PERCENT_VALUE` 双口径；`MetricTemplateModal.vue` 增补关键字搜索与分组折叠/全选；全栈联调与 `arch-check` 验收 | Task 3 |