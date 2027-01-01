# Phase 3A - Task 4：产品总览表格与图表切换重构、旧页兼容与全栈验收

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 更新 `frontend/src/features/overview/types.ts` 与 `api.ts`，对齐 Task 2 的 `/api/analytics/overview/records`（分页）与 `/api/analytics/overview/trends`（多组合）强类型契约。
2. 重构 `frontend/src/features/overview/OverviewPage.vue`：
   - 统一使用 `MetricDataTable.vue` 展示多产品 × 时间段数据（纯 `BASE_INFO` 模板自动隐藏统计日期列）；
   - 在 `MetricTemplateBar` 右侧放置轻量视图切换 **`数据表格 | 趋势图表`**，默认停留 `数据表格`；
   - 仅当处于 `趋势图表` 视图且模板包含趋势指标时才按需请求 `/trends`；模板无趋势指标时禁用/隐藏图表入口并自动回退至 `数据表格`；
   - 接入当前表格结果的 UTF-8 BOM CSV 导出。
3. 无回归适配 `HoldingPage.vue` 与 `TradePage.vue`：只读消费 `context.selectedPortId`（首项）与 `context.bizDate` / `context.dateRange`，当用户选中多个产品时在页内显示一行轻量提示（如“当前明细按首个选中组合展示”），严禁修改 `stores/context.ts`。
4. 同步更新 `docs/rules/frontend-dev-guide.md` 中关于全局多选上下文与 `MetricDataTable` 的最新约定。

### 不做什么（Out of Scope）
- 不修改 `backend/` 代码。
- 不改造 `holding` 与 `trade` 接入指标库模板（留待后续各自 Phase）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/overview/types.ts` | 修改 | 对齐 `OverviewMetricRow`、`PortfolioMetricTrendSeries`、`OverviewTrendDto` |
| `frontend/src/features/overview/api.ts` | 修改 | 演进为 `fetchOverviewRecords` 与 `fetchOverviewTrends`（多组合） |
| `frontend/src/features/overview/csvExport.ts` | 新增 | 纯函数将当前 `OverviewMetricRow[]` 按模板列导出为带 UTF-8 BOM 的 CSV |
| `frontend/src/features/overview/OverviewPage.vue` | 修改 | 统一表格视图 + `数据表格 \| 趋势图表` 按需加载切换 + 请求竞态保护 |
| `frontend/src/features/holding/HoldingPage.vue` | 修改 | 只读消费全局上下文 + 多选组合时展示轻量口径提示 |
| `frontend/src/features/trade/TradePage.vue` | 修改 | 只读消费全局上下文 + 多选组合时展示轻量口径提示 |
| `docs/rules/frontend-dev-guide.md` | 修改 | 同步更新通用多选上下文、`MetricDataTable` 与 `ContextMode` 约定 |

---

## 3. 详细技术规格

### 3.1 `OverviewPage.vue` 视图切换与按需请求编排

- 视图状态：`activeView = ref<'table' | 'chart'>('table')`。
- 当 `activeTemplate.trendMetricCodes.length === 0` 时：
  - 若 `activeView === 'chart'`，自动切回 `'table'`；
  - 视图切换器中的 `趋势图表` 项置灰禁用（附带 tooltip“当前模板未配置走势指标”）。
- 响应式监听 `[() => context.selectedPortIds.join(','), () => context.dateRange.join(','), activeTemplateId, () => context.refreshTick]`：
  - 参数变化时重置 `page = 1`；
  - 若当前在 `'table'` 视图，调用 `fetchOverviewRecords`；若当前在 `'chart'` 视图且存在趋势指标，调用 `fetchOverviewTrends`；
  - 切换 `activeView` 时，若目标视图对应数据尚未按当前参数拉取过，则立即触发一次对应请求；
  - 使用 `requestSeq` 计数器丢弃过期响应，杜绝高频切换串数。
- 顶部 `selectedPortIds` 与 `dateRange` 在切模板、切表格/图表、翻页过程中**绝对保持不变**。

---

## 4. 依赖与防回归约束

- `OverviewPage.vue` 严格控制在 280 行以内（远离 300 行软上限）。
- `HoldingPage.vue` 与 `TradePage.vue` 严禁调用任何写入 `stores/context.ts` 的方法。
- 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3A-4-1 | 在右上角修改平台日并刷新浏览器 | 新平台日持久化生效，默认区间同步锚定新平台日 |
| T3A-4-2 | 顶部多选 2 个组合 + 选择近 1 个月，在总览/持仓/交易页签间来回切换 | 顶部已选组合与时间段完全不变；持仓/交易正常展示首个组合并给出轻量提示 |
| T3A-4-3 | 产品总览切换“产品基本信息”模板 | 仅展示 2 行（每组合 1 行），统计日期列隐藏，`趋势图表` 切换置灰，无 `/trends` 请求 |
| T3A-4-4 | 产品总览切换“估值规模概览”模板，先看 `数据表格` 再切 `趋势图表` | 表格分页与 CSV 导出正常；切到 `趋势图表` 后按需拉取 `/trends`，每个趋势指标独立一张多产品对比子图 |
| T3A-4-5 | 执行全栈自检 `./scripts/arch-check.sh`（或 `.ps1`）与 `pnpm run build` | 前后端编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```