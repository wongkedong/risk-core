# Phase 3E Spec Overview：交易分析生产级升级与「组合分析」主菜单闭环

## 1. 背景与目标

本阶段承接 **Phase 3D（持仓分析收官）**，将「交易分析（`trade`）」子菜单从 Phase 1 单组合 Demo 升级为生产级双卡片页，彻底闭合「组合分析」主菜单（产品总览 + 持仓分析 + 交易分析）。

Phase 3E 核心目标：
1. **多粒度指标库扩展（`TRADE` + 复用 `ASSET`）**：在 `RegisteredCkTable` 注册 `dwd_trn_trade`（粒度 `TRADE`），`MetricTemplateService` 声明 `trade` 模块允许 `{TRADE, ASSET}`；零重复定义证券属性，直接将 Phase 3C 已入库的 `dwd_ast_info` 指标授权给 `trade` 模块，并灌入首批 `TRADE` 精选指标与 3 套 `SYSTEM` 模板。
2. **卡片 a「交易统计」**：只读消费全局 `(selectedPortIds, dateRange)`，恒定排除已撤销交易，按 `LONG_AMOUNT` 聚合展示核心 KPI 汇总卡、按日成交走势（金额 + 笔数）以及 5 维度分布（交易方向 / 交易场所 / 交易对手 / 资产大类 / 申万行业，高基数维度自动 **Top 10 + 其他**）。
3. **卡片 b「资产交易明细（`T%`）」**：复用 `stores/metric.ts`（`moduleKey = 'trade'`）、`MetricTemplateBar`、`MetricTemplateModal` 与 `MetricDataTable`，支持模板自定义列、页内轻量筛选（方向码值、证券关键字、交易对手、默认关闭的**「包含已撤销交易」**开关）、服务端分页与当前结果 CSV 导出。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 3E，AI 编程工具**严禁**提前实现：
- **严禁做第 3 个 Tab（如产品资金流水 `C%`）**：本阶段仅交付 **`交易统计 | 资产交易明细`** 两个 Tab，全量查询恒定过滤 `TRAN_SIDE LIKE 'T%'`。
- **严禁引入 `sys_dict` 字典翻译**：`TRAN_SIDE`、`TRADE_MARKET`、`CUR_CODE`、`TRD_WAY_CODE` 均直出原始码值（空值统一 `--`），字典治理留待 Phase 4A 统一落地。
- **严禁跨切片调用 `analytics.holding`**：`analytics.trade` 必须完全独立演进，严禁 `import com.risk.analytics.holding.*`（`ARCH-01`）。
- **严禁在 ClickHouse SQL 中使用 `JOIN`、`FINAL` 或 `SELECT *`**。
- **严禁修改 `analytics/overview`、`analytics/holding`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`**。

---

## 3. 跨 Task 共享契约

### 3.1 `dwd_trn_trade` 强制前置过滤护栏

所有交易查询（统计与明细）必须强制携带：
1. `PORT_ID IN (:portIds)`（经 `PortfolioAccessPolicy.assertCanAccessAll` 鉴权，1~20 个组合）
2. `TRAN_DATE BETWEEN :startDate AND :endDate`（闭区间，跨度 $\le 366$ 天）
3. `_sign = 1`
4. `TRAN_SIDE LIKE 'T%'`
5. `SEC_ID IS NOT NULL AND SEC_ID != ''`
6. 撤销记录过滤：
   - **交易统计（`/summary`）**：恒定排除 `(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`；
   - **资产交易明细（`/records`）**：当 `includeCancelled == false`（默认）时附加 `(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`；当 `includeCancelled == true` 时放开该条件。

### 3.2 交易统计口径与 5 维分布枚举（`TradeSummaryDimension`）

- **成交总额**：`SUM(LONG_AMOUNT)`（`BigDecimal`）。
- **费用合计**：`SUM(COALESCE(LONG_TRAN_FEE, 0) + COALESCE(TRAN_COMMISION, 0))`（`BigDecimal`）。
- **5 种分布维度**：
  - `TRAN_SIDE`（交易方向，单表聚合）
  - `TRADE_MARKET`（交易场所，单表聚合）
  - `COUNTER_PARTY`（交易对手，单表聚合，Top 10 + 其他）
  - `SEC_TYPE`（金融产品大类，先按 `SEC_ID` 聚合再内存反查 `dwd_ast_info` 归并）
  - `INDUSTRY_SW`（申万一级行业，同上，Top 10 + 其他）
  - 空值统一归入 `"未分类"`。

### 3.3 后端接口总览

| 路径 | 方法 | 职责与核心护栏 |
| :--- | :--- | :--- |
| `/api/analytics/trade/summary` | `GET` | 卡片 a 交易统计；入参 `portIds`, `startDate`, `endDate`, `dimension`；返回 KPI 汇总、按日走势与 5 维分布（恒定排除已撤销） |
| `/api/analytics/trade/records` | `GET` | 卡片 b 资产交易明细；入参 `portIds`, `startDate`, `endDate`, `templateId`, `tranSides`(可选), `secKeyword`(可选), `counterParty`(可选), `includeCancelled`(默认 `false`), `page`, `size`(1~200)；返回 `PageResult<TradeMetricRow>` |

---

## 4. 全局不变量与防回归红线

1. **只读消费全局上下文**：在 `交易统计 | 资产交易明细` 切换、切换模板、切换撤销开关或翻页时，严禁修改 `stores/context.ts` 中的 `selectedPortIds` 与 `dateRange`。
2. **`overview` 与 `holding` 零回归**：扩展 `RegisteredCkTable`、`CkMetricProjector` 与 `meta_module_metric` 不得破坏任何已有总览或持仓行为。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；ECharts 实例卸载严格 `dispose()` 并注销 `resize` 监听；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_3e_01_TASK1_TRADE_GRAIN_AND_METRIC_SEED.md` | `RegisteredCkTable` 注册 `DWD_TRN_TRADE`、`trade` 模块粒度白名单、`CkMetricProjector` 扩展交易动态投影与撤销开关、MySQL 幂等种子（`TRADE` 指标 + 复用授权 `ASSET` + 3 套 `SYSTEM` 模板） | Phase 3D 完成 |
| Task 2 | `phase_3e_02_TASK2_BACKEND_TRADE_SUMMARY_AND_RECORDS.md` | 重构 `analytics/trade`（清理旧 Demo）：落地 `/summary`（KPI + 日走势 + 5 维分布 + Top-10）与 `/records`（模板动态投影 + `dwd_ast_info` 两步拼装 + `secKeyword` 预查 + 分页）+ 单测 | Task 1 |
| Task 3 | `phase_3e_03_TASK3_FRONTEND_TRADE_SHELL_AND_SUMMARY_TAB.md` | 重构 `TradePage.vue` 极薄双 Tab 容器；落地 `TradeSummaryTab.vue` + `tradeSummaryChartOption.ts`（KPI + 成交走势图 + 5 维分布切换）+ Vitest 单测 | Task 2 |
| Task 4 | `phase_3e_04_TASK4_FRONTEND_ASSET_TRADE_TAB_AND_E2E.md` | 落地 `AssetTradeTab.vue`（复用指标库模板与 `MetricDataTable` + 筛选条与「包含已撤销交易」开关 + CSV 导出）；更新文档与全栈 `arch-check` 闭环验收 | Task 3 |