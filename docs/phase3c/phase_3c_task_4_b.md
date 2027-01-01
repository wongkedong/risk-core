# Phase 3C - Task 4：通用表格证券锚点列扩展、卡片 b「全量资产」与全栈验收

## 1. 任务目标与严格边界

### 做什么（In Scope）

1. 轻量扩展 `frontend/src/components/MetricDataTable.vue`：新增可选 Props `showSecColumn?: boolean`（默认 `false`，保持 `OverviewPage.vue` 100% 零回归）；当 `showSecColumn === true` 时，在左侧固定列中紧随 `产品名称`、`统计日期` 后渲染 `证券名称`（展示 `secName` + 副文本 `secId`）。

2. 完整实现 `frontend/src/features/holding/FullAssetTab.vue`（`<= 260` 行）：

   * 接入 `stores/metric.ts`（`moduleKey = 'holding'`），复用通用组件 `MetricTemplateBar`、`MetricTemplateModal`、`MetricDataTable`；

   * 全量消费全局 `selectedPortIds`、`dateRange`（完整时间段）与 `HoldingPage` 传入的 `penetrationMode`，调用 `fetchFullAssets` 分页展示 `产品 × 日期 × 资产` 三维动态明细；

   * 复用或更新 `frontend/src/features/holding/csvExport.ts`，支持按当前模板列导出当前结果集为带 UTF-8 BOM 的 CSV。

3. 完成全栈 `scripts/arch-check`、生产构建 `pnpm run build` 与真实 ClickHouse 端到端联调验收。

### 不做什么（Out of Scope）

* 不修改 `backend/` 代码。

* 不修改 `features/overview/` 与 `features/trade/`。

* 不实现卡片 c（持仓时序）与卡片 d（持仓变动）。

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 | 
| ----- | ----- | ----- | 
| `frontend/src/components/MetricDataTable.vue` | 修改 | 扩展可选 `showSecColumn`（默认 `false`）与兼容 `secId`/`secName` 可选字段 | 
| `frontend/src/features/holding/csvExport.ts` | 修改 | 适配 `FullAssetMetricRow` 按模板列动态导出 CSV（同步更新 `csvExport.spec.ts`） | 
| `frontend/src/features/holding/__tests__/csvExport.spec.ts` | 修改 | 更新动态模板列 CSV 导出单测 | 
| `frontend/src/features/holding/FullAssetTab.vue` | 修改 | 完整实现卡片 b：模板栏 + 模板弹窗 + 动态三维表格 + 分页 + 导出 | 

## 3. 详细技术规格

### 3.1 `FullAssetTab.vue` 编排规则

* `onMounted` 调用 `await metricStore.ensureLoaded('holding')`。

* 监听 `[() => props.portIds.join(','), () => props.dateRange.join(','), () => props.penetrationMode, activeTemplateId, () => props.refreshTick]`：

  * 任一变更时重置 `page = 1` 并调用 `fetchFullAssets`（带 `requestSeq` 竞态保护）。

* 由于 `holding` 指标全部 `trendCapable === false`，`MetricTemplateModal` 自动不显示走势复选框，无需任何特殊判断。

* 支持翻页（`page` / `size`）与当前结果集 CSV 导出。

## 4. 依赖与防回归约束

* `MetricDataTable.vue` 依然严禁发 HTTP 或依赖 `stores/*`、`features/*`（`FE-02`、`FE-03`），且总行数严格 `<= 300` 行。

* `OverviewPage.vue` 零改动、零回归。

* 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 | 
| ----- | ----- | ----- | 
| T3C-4-1 | 切至「全量资产」Tab，默认加载“持仓核心明细”模板 | 正常分页展示 `产品 × 日期 × 证券` 与模板列数据，切换 4 种穿透模式数据实时变化 | 
| T3C-4-2 | 打开「指标库模板」弹窗，另存为个人模板并勾选 `dwd_ast_info` 字段（如发行人、申万行业） | 保存后表格立即展示内存拼装的证券属性列，且不出现走势图勾选框 | 
| T3C-4-3 | 在「资产配置」与「全量资产」Tab 间切换，并切回「产品总览」 | 顶部全局 `selectedPortIds`、`dateRange` 始终不变，产品总览表格与图表零回归 | 
| T3C-4-4 | 点击「导出 CSV」 | 生成带 UTF-8 BOM 的 CSV 文件，列头与当前模板完全一致 | 
| T3C-4-5 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 | 

## 6. 完成定义（DoD）与可执行验收命令

```
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1

```