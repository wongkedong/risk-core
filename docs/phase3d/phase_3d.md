# Phase 3D Spec Overview：持仓分析收官（持仓时序 + 持仓变动与交易下钻）

## 1. 背景与目标

本阶段承接 **Phase 3C（多粒度指标底座与持仓分析「资产配置 + 全量资产」）**，补齐「持仓分析（`holding`）」子菜单的剩余两个卡片页——**卡片 c「持仓时序」** 与 **卡片 d「持仓变动」**，实现「持仓分析」4 卡片页的完整生产级闭环。

Phase 3D 核心目标：
1. **卡片 c「持仓时序」**：基于全局 `(selectedPortIds, dateRange)`、页内共享穿透模式 `PenetrationMode` 与分类维度 `AllocationDimension`，按日聚合多组合各资产分类的全价市值与占比走势（按期末市值自动保留 **Top 10 + 其他**），前端支持 **市值 \| 占比** 与 **堆叠面积图 \| 折线图** 切换。
2. **卡片 d「持仓变动」上半区（总变化）**：并发查询期初（`startDate`）与期末（`endDate`）双截面持仓（数据层已对非交易日平移补齐），在 Java 内存按分类计算期初/期末市值与占比、市值变动、变动幅度与占比变动（全 `BigDecimal`）。
3. **卡片 d「持仓变动」下半区（直投交易下钻）**：点击上方任意资产分类行，联动加载该类资产在闭区间 `[startDate, endDate]` 内的 `dwd_trn_trade` 组合直投资产交易明细（`TRAN_SIDE LIKE 'T%'`、排除已撤销交易、切片内独立 `HoldingTradeCkMapper` 零跨调 `analytics.trade`、两步内存分类过滤零 CK `JOIN`、强制分页 `LIMIT`）。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 3D，AI 编程工具**严禁**提前实现：
- **严禁跨切片调用 `analytics.trade`**：卡片 d 的交易查询必须在 `com.risk.analytics.holding` 内部通过独立只读 `HoldingTradeCkMapper` 完成，严禁 `import com.risk.analytics.trade.*`（`ARCH-01`）。
- **严禁引入 `sys_dict` 翻译与新增 MySQL 迁移脚本**：本期 `TRAN_SIDE`、`TRADE_MARKET`、`CUR_CODE` 均直接透传原始码值展示（空值统一 `--`），字典翻译留待后续字典治理阶段统一接入。
- **严禁在 ClickHouse SQL 中使用 `JOIN`、`FINAL` 或 `SELECT *`**。
- **严禁修改 `analytics/overview`、`analytics/trade`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`**。

---

## 3. 跨 Task 共享契约

### 3.1 新增 3 个后端接口总览

| 路径 | 方法 | 职责与核心护栏 |
| :--- | :--- | :--- |
| `/api/analytics/holding/series` | `GET` | 卡片 c 持仓时序；入参 `portIds`(1~20)、`startDate`、`endDate`(跨度 $\le 366$ 天)、`penetrationMode`、`dimension`；返回每日对齐日期轴与 Top 10 +「其他」分类市值/占比序列 |
| `/api/analytics/holding/changes` | `GET` | 卡片 d 上半区双截面变动汇总；入参同上；返回按市值变动绝对值降序的分类变动列表及总期初/期末市值 |
| `/api/analytics/holding/change-trades` | `GET` | 卡片 d 下半区直投交易下钻；入参 `portIds`、`startDate`、`endDate`(闭区间)、`dimension`、`category`、`page`、`size`(1~200)；返回 `PageResult<HoldingChangeTradeRowDto>` |

### 3.2 `dwd_trn_trade` 直投资产交易硬过滤口径

所有下钻交易 SQL 必须同时满足以下 6 项固定前置过滤：
1. `PORT_ID IN (:portIds)`（经过 `PortfolioAccessPolicy.assertCanAccessAll` 鉴权）
2. `TRAN_DATE BETWEEN :startDate AND :endDate`（闭区间）
3. `_sign = 1`
4. `TRAN_SIDE LIKE 'T%'`（剥离 `C%` 产品层面申赎/分红交易）
5. `SEC_ID IS NOT NULL AND SEC_ID != ''`
6. `(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`（排除已撤销交易）

### 3.3 分类维度下钻映射规则（零 CK `JOIN`）

- 当 `dimension` 属于证券属性（`SEC_TYPE` / `SEC_TYPE2` / `INDUSTRY_SW`）：先查目标 `(portIds, dateRange)` 满足前置过滤的去重 `SEC_ID` 集合 → 反查 `dwd_ast_info` 拉链表获取分类与 `SEC_ABBR`/`SEC_NAME` → 内存筛选属于目标 `category` 的 `matchedSecIds`（空则直接短路返回空页）→ 按 `SEC_ID IN (:matchedSecIds)` 分页查交易明细并回填证券名称。
- 当 `dimension == CURRENCY`：直接按 `CUR_CODE = :category`（或 `"未分类"` 匹配 `CUR_CODE IS NULL OR CUR_CODE = ''`）分页查交易明细，再按当页 `SEC_ID` 反查 `dwd_ast_info` 回填证券名称。
- 当 `dimension == ACCOUNT_CLASS_TYPE`（交易表无会计分类列）：从 `[startDate, endDate]` 持仓表中提取属于该 `ACCOUNT_CLASS_TYPE` 的去重 `SEC_ID` 集合作为 `matchedSecIds`（空则短路返回空页），再分页查交易明细并回填证券名称。

---

## 4. 全局不变量与防回归红线

1. **只读消费全局上下文**：在 4 个持仓卡片 Tab（`资产配置 | 全量资产 | 持仓时序 | 持仓变动`）与 4 种穿透模式之间任意切换，严禁修改 `stores/context.ts` 中的 `selectedPortIds` 与 `dateRange`。
2. **穿透态交易口径透明**：当 `penetrationMode !== 'DIRECT'` 时，卡片 d 下半区交易明细表标题旁必须展示轻量提示：“交易明细仅含组合直投资产交易，不含专户穿透底层交易”。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；ECharts 实例卸载严格 `dispose()` 并清理 `resize` 监听；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_3d_01_TASK1_BACKEND_HOLDING_SERIES.md` | `GET /api/analytics/holding/series`、`HoldingSeriesCalc`（每日市值/占比 + Top 10「其他」归并）与白名单 XML + 单测 | Phase 3C 完成 |
| Task 2 | `phase_3d_02_TASK2_BACKEND_HOLDING_CHANGE_AND_TRADE_DRILLDOWN.md` | `GET /api/analytics/holding/changes`（双截面 Diff）与 `GET /api/analytics/holding/change-trades`（切片内独立 `HoldingTradeCkMapper` + 两步分类过滤 + 分页）+ 单测 | Task 1 |
| Task 3 | `phase_3d_03_TASK3_FRONTEND_HOLDING_SERIES_TAB.md` | `HoldingPage.vue` 接入 `持仓时序` Tab；落地 `HoldingSeriesTab.vue` + `holdingSeriesChartOption.ts` + Vitest 单测 | Task 2 |
| Task 4 | `phase_3d_04_TASK4_FRONTEND_HOLDING_CHANGE_TAB_AND_E2E.md` | `HoldingPage.vue` 接入 `持仓变动` Tab；落地 `HoldingChangeTab.vue`（变动汇总 + 点击分类下钻直投交易明细）+ 全栈 `arch-check` 闭环验收 | Task 3 |