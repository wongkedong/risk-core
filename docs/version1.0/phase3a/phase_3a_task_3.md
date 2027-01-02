# Phase 3A - Task 3：全局多选上下文、顶栏平台日切换与通用表格/多产品图表组件

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 升级 `frontend/src/stores/context.ts`：
   - 从单选 `selectedPortId` + `bizDate` 升级为 `selectedPortIds: string[]`（默认选中首个授权组合）+ `dateRange: [string, string]`（由 `platformDate` 初始化）；
   - 新增 `updatePlatformDate(newDate: string)` 动作：调用 `PUT /api/meta/platform-date` 落库、重新拉取组合列表并按新 `platformDate` 重置默认 `dateRange`。
2. 升级 `frontend/src/components/AppShell.vue`：在顶栏右上角（布局切换按钮左侧）新增紧凑的**平台日选择器**（如 `平台日 [2026-12-31]`），修改即持久化更新。
3. 升级 `frontend/src/components/ContextBar.vue` 与 `frontend/src/core/navigation.ts`：
   - `ContextBar.vue` 升级为通用**多选产品下拉框**（支持搜索、`collapse-tags`、`multiple-limit="20"`）+ **通用时间段选择器**（带快捷区间：当日 / 近7日 / 近1月 / 近3月 / 今年以来）；
   - `core/navigation.ts` 中 `portfolio` 三个子菜单统一使用 `'portfolio-range'`，确保切页时顶部控件形态与已选参数零跳变、零重置。
4. 新增跨模块通用纯展示组件 `frontend/src/components/MetricDataTable.vue`（左侧固定产品/日期列 + 右侧动态模板列 + 分页 + 当前结果 CSV 导出）。
5. 升级 `frontend/src/components/MetricTrendPanel.vue` 与 `frontend/src/core/metricGrouping.ts`：支持多产品时按**一指标一子图**渲染多产品对比曲线，单产品时保留按 `formatType` 分组。

### 不做什么（Out of Scope）
- 不改造 `features/overview/OverviewPage.vue`、`HoldingPage.vue`、`TradePage.vue`（归属 Task 4；若 `stores/context.ts` 变更导致旧页面编译报错，可在 Task 3 保留只读 getter `selectedPortId` / `bizDate` 过渡，确保 Task 3 独立通过 `typecheck` 与 `arch-check`）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/navigation.ts` | 修改 | 将 `overview`、`holding`、`trade` 的 `contextMode` 统一为 `'portfolio-range'` |
| `frontend/src/core/metricGrouping.ts` | 修改 | 新增多产品按单指标分组工具 `groupTrendsByMetric`（过滤空组） |
| `frontend/src/core/__tests__/metricGrouping.spec.ts` | 修改 | 补充多产品趋势分组单元测试 |
| `frontend/src/stores/context.ts` | 修改 | 升级为 `selectedPortIds` + `dateRange` + `updatePlatformDate`，保留只读派生 getter `selectedPortId`（首项）与 `bizDate`（截止日） |
| `frontend/src/stores/__tests__/context.spec.ts` | 修改 | 补充多选默认初始化、平台日更新重置区间与切页不丢失单测 |
| `frontend/src/components/AppShell.vue` | 修改 | 顶栏右上角新增紧凑平台日选择器 |
| `frontend/src/components/ContextBar.vue` | 修改 | 升级为多选产品（上限 20、折叠标签）+ 带快捷选项的时间段选择器 |
| `frontend/src/components/MetricDataTable.vue` | 新增 | 跨模块通用动态模板数据表（纯展示、分页、CSV 导出） |
| `frontend/src/components/MetricTrendPanel.vue` | 修改 | 适配多组合 `PortfolioMetricTrendSeries`，支持单产品按量纲 / 多产品按单指标渲染 |

---

## 3. 详细技术规格

### 3.1 `stores/context.ts` 契约

- 状态：`platformDate: string`、`defaultDateRangeDays: number`、`portfolios: PortfolioItemDto[]`、`selectedPortIds: string[]`、`dateRange: [string, string]`、`refreshTick: number`。
- 只读派生 Getter（供单产品/单日页面无侵扰消费，严禁反向写入）：
  - `selectedPortId`: `state.selectedPortIds[0] ?? ''`
  - `bizDate`: `state.dateRange[1] ?? state.platformDate`
- `updatePlatformDate(date: string)`：调用 `http.put('/meta/platform-date', { platformDate: date })` → 更新 `platformDate` → 重置 `dateRange` → 重新拉取 `portfolios` 并保留仍存在的 `selectedPortIds`（若全失效则回退首项）。

### 3.2 `MetricDataTable.vue` 规范（纯展示，<= 300 行）

- Props：`catalog: MetricDefDto[]`、`selectedCodes: string[]`、`rows: OverviewMetricRow[]`、`total: number`、`page: number`、`size: number`、`showDateColumn: boolean`、`loading: boolean`。
- Emits：`update:page`、`update:size`、`exportCsv`。
- 列渲染：
  - 固定左列：`产品名称`（展示 `portName` + 副文本 `portId`）、`统计日期`（`v-if="showDateColumn"`）；
  - 动态右列：按 `selectedCodes` 顺序遍历 `catalog` 渲染，数值类右对齐等宽字体（`tabular-nums`），全部走 `formatMetricValue`，空值 `--`。

### 3.3 `MetricTrendPanel.vue` 多产品渲染规范

- Props：`catalog`、`trendCodes`、`dates`、`series: PortfolioMetricTrendSeries[]`、`portfolioCount: number`、`loading`。
- 渲染分支：
  - `trendCodes.length === 0` 时整块隐藏；
  - `portfolioCount <= 1`：按 `groupTrendsByFormatType` 渲染，未选量纲不渲染空卡片；
  - `portfolioCount > 1`：按 `groupTrendsByMetric` 每个趋势指标渲染 1 张独立子图卡片，图内每条线对应一个 `portName`；
- 组件卸载必须遍历释放所有 ECharts 实例并清理 `window.resize` 监听。

---

## 4. 依赖与防回归约束

- `MetricDataTable.vue` 与 `MetricTrendPanel.vue` 严禁 `import axios` 或导入 `stores/*`、`features/*`（`FE-02`、`FE-03`）。
- 顶栏与 `ContextBar.vue` 严禁出现 Emoji，保持清爽浅色机构风。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3A-3-1 | `context.spec.ts` 测试初始化与 `updatePlatformDate` | 正确落库并按新 `platformDate` 重置 `dateRange` |
| T3A-3-2 | `metricGrouping.spec.ts` 测试多产品按单指标分组 | 每个选中趋势指标生成 1 组，未选中不生成空组 |
| T3A-3-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 全部 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```