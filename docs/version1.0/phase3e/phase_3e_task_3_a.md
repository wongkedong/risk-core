# Phase 3E - Task 3：交易分析极薄双 Tab 容器与卡片 a「交易统计」

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 更新 `frontend/src/features/trade/types.ts` 与 `api.ts`，对齐 Task 2 的 `/api/analytics/trade/summary` 与 `/api/analytics/trade/records` 强类型契约。
2. 重构 `frontend/src/features/trade/TradePage.vue` 为极薄双 Tab 容器（`<= 130` 行）：
   - 页内切换 **`交易统计 | 资产交易明细`**；
   - 严格只读消费 `stores/context.ts` 的 `selectedPortIds`、`dateRange` 与 `refreshTick`，彻底移除 Phase 1 的单组合提示与旧 Demo 逻辑。
3. 新增 `frontend/src/features/trade/tradeSummaryChartOption.ts`（纯函数构造按日成交金额柱状 + 笔数折线双轴图 Option，以及 5 维分布横向条形/饼图 Option）并编写 Vitest 单测。
4. 新增 `frontend/src/features/trade/TradeSummaryTab.vue`（`<= 280` 行）：
   - 顶部 4 格核心 KPI 概览卡（总成交笔数、成交总额、费用合计、涉及证券数，附弱提示“仅统计未撤销直投资产交易”）；
   - 中区：按日成交金额与笔数双轴组合图；
   - 下区：5 维分布切换器（交易方向 / 交易场所 / 交易对手 / 资产大类 / 申万行业）+ 左右双栏（左分布图、右占比汇总表）。

### 不做什么（Out of Scope）
- 不实现 `AssetTradeTab.vue` 完整逻辑（Task 3 先挂极简占位组件确保编译通过，Task 4 完整落地）。
- 不修改 `backend/`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/trade/types.ts` | 修改 | 对齐 `TradeSummaryDimension`、`TradeSummaryDto`、`TradeMetricRow`、`TradeRecordsQuery` |
| `frontend/src/features/trade/api.ts` | 修改 | 实现 `fetchTradeSummary` 与 `fetchTradeRecords` |
| `frontend/src/features/trade/tradeSummaryChartOption.ts` | 新增 | 纯函数：`buildDailyTradeOption` 与 `buildTradeDistOption` |
| `frontend/src/features/trade/__tests__/tradeSummaryChartOption.spec.ts` | 新增 | 双轴走势图与分布图 Option 构造单测 |
| `frontend/src/features/trade/TradeSummaryTab.vue` | 新增 | 卡片 a：KPI 概览 + 日成交走势 + 5 维分布图与汇总表 |
| `frontend/src/features/trade/AssetTradeTab.vue` | 新增 | 卡片 b 轻量占位组件（Task 4 完整实现） |
| `frontend/src/features/trade/TradePage.vue` | 修改 | 重构为极薄双 Tab 容器 |

---

## 3. 详细技术规格

### 3.1 图表与竞态规范

- 监听 `[() => props.portIds.join(','), () => props.dateRange.join(','), dimension, () => props.refreshTick]` 拉取 `/api/analytics/trade/summary`（带 `requestSeq` 竞态保护）。
- 两个 ECharts 实例均必须在 `onUnmounted` 中显式执行 `dispose()` 并注销 `window.resize` 监听。
- 所有金额、占比、笔数均走 `core/format.ts`，严禁散落 `.toFixed()`，空值统一 `--`。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片引用 `features/overview` 或 `features/holding`（`FE-02`）、严禁 Emoji 与深色主题。
- 单文件严格控制在 300 行软上限内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3E-3-1 | `tradeSummaryChartOption.spec.ts` 单测 | 正确生成双轴日走势图与分布图 ECharts 配置 |
| T3E-3-2 | 进入「交易分析」默认「交易统计」Tab，切换 5 个分布维度 | KPI、日走势图与分布表正常渲染，顶部全局 `selectedPortIds` / `dateRange` 不变 |
| T3E-3-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```