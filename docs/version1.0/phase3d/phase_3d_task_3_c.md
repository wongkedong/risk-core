# Phase 3D - Task 3：卡片 c「持仓时序」前端实现与单测

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 更新 `frontend/src/features/holding/types.ts` 与 `api.ts`，补充 `HoldingSeriesDto`、`HoldingChangeDto`、`HoldingChangeTradeRowDto` 强类型定义及 `fetchHoldingSeries`、`fetchHoldingChanges`、`fetchHoldingChangeTrades` API 方法。
2. 新增 `frontend/src/features/holding/holdingSeriesChartOption.ts`（纯函数构造堆叠面积图与折线图 ECharts Option，支持市值/占比双口径切换）并编写 Vitest 单元测试。
3. 新增 `frontend/src/features/holding/HoldingSeriesTab.vue`（`<= 260` 行）：
   - 顶部工具栏：分类维度下拉（5 维度）+ 指标切换（**`全价市值 | 市值占比`**）+ 图形切换（**`堆叠面积 | 折线图`**）；
   - 主图区：全宽 ECharts 走势图（Top 10 +「其他」图例、等宽悬浮 Tooltip），卸载严格 `dispose()` 并注销 `resize` 监听；
   - 底部轻量汇总区：展示区间期末各分类市值与占比概览。
4. 在 `frontend/src/features/holding/HoldingPage.vue` 中挂载第 3 个 Tab **`持仓时序`**（仅传入只读 props：`portIds`、`dateRange`、`penetrationMode`、`refreshTick`）。

### 不做什么（Out of Scope）
- 不实现卡片 d `HoldingChangeTab.vue`（归属 Task 4，本 Task 暂不挂载第 4 个 Tab，保持零占位原则）。
- 不修改 `backend/`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/holding/types.ts` | 修改 | 新增时序、变动与下钻交易强类型接口 |
| `frontend/src/features/holding/api.ts` | 修改 | 新增 `fetchHoldingSeries`、`fetchHoldingChanges`、`fetchHoldingChangeTrades` |
| `frontend/src/features/holding/holdingSeriesChartOption.ts` | 新增 | 纯函数：`buildHoldingSeriesOption(data, valueMode, chartType)` |
| `frontend/src/features/holding/__tests__/holdingSeriesChartOption.spec.ts` | 新增 | 堆叠面积/折线、市值/占比 Option 构造单测 |
| `frontend/src/features/holding/HoldingSeriesTab.vue` | 新增 | 卡片 c：分类维度 + 市值/占比 + 堆叠/折线 ECharts 走势页 |
| `frontend/src/features/holding/HoldingPage.vue` | 修改 | 追加 `持仓时序` Tab（保持极薄容器 `<= 160` 行） |

---

## 3. 详细技术规格

### 3.1 `HoldingSeriesTab.vue` 交互与防串数规则

- 监听 `[() => props.portIds.join(','), () => props.dateRange.join(','), () => props.penetrationMode, dimension, () => props.refreshTick]` 拉取 `/api/analytics/holding/series`（带 `requestSeq` 竞态保护）。
- 切换 `valueMode`（`'mv' | 'ratio'`）或 `chartType`（`'area' | 'line'`）时，**不重新发后端请求**，直接基于已缓存的 `seriesData` 本地重绘 ECharts。
- 当 `valueMode === 'ratio'` 时，Y 轴与 Tooltip 统一走 `core/format.ts` 按 `PERCENT` 格式化；`valueMode === 'mv'` 时按 `AMOUNT` 格式化，空值统一 `--`。
- `onUnmounted` 必须显式执行 `chartInstance?.dispose()` 并移除 `window.removeEventListener('resize', ...)`。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片导入 `features/overview` 或 `features/trade`（`FE-02`）、严禁 Emoji 与深色主题。
- 严禁在 `HoldingSeriesTab.vue` 中写死 `.toFixed()`，全部走 `core/format.ts`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3D-3-1 | `holdingSeriesChartOption.spec.ts` 单测 | 正确生成堆叠面积（`stack: 'total'`, `areaStyle`）与折线图配置 |
| T3D-3-2 | 切至「持仓时序」Tab，切换 `全价市值 | 市值占比` 与 `堆叠面积 | 折线图` | 本地秒切重绘，无多余网络请求，顶部全局上下文不变 |
| T3D-3-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```