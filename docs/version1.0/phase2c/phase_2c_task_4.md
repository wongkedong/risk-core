# Phase 2C - Task 4：「产品总览」接入通用指标模板与全栈联调验收

## 1. 任务目标与严格边界

### 做什么（In Scope）

1. 更新 `frontend/src/features/overview/types.ts` 与 `api.ts`，对齐 Task 2 演进后的 `/api/analytics/overview/summary` 与 `/api/analytics/overview/trends` 强类型契约。

2. 重构 `frontend/src/features/overview/OverviewPage.vue`，接入 `stores/metric.ts`（`moduleKey = 'overview'`）与 4 个通用组件（`MetricTemplateBar`、`MetricTemplateModal`、`MetricSectionGrid`、`MetricTrendPanel`）。

3. 删除旧的 `frontend/src/features/overview/navChartOption.ts` 冗余代码。

4. 确保完整闭环：切换组合/业务日/模板时防串数刷新；当激活模板 `trendMetricCodes` 为空时隐藏趋势面板且**不发 `/trends` 请求**。

### 不做什么（Out of Scope）

* 不修改 `components/AppShell.vue`、`NavDrawer.vue`、`SubMenuTabs.vue`、`ContextBar.vue`。

* 不修改 `features/holding/`、`features/trade/` 与 `backend/`。

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 | 
| ----- | ----- | ----- | 
| `frontend/src/features/overview/types.ts` | 修改 | 对齐 `OverviewSnapshotDto`、`OverviewTrendDto`、`MetricValueItem`、`MetricTrendSeries` | 
| `frontend/src/features/overview/api.ts` | 修改 | 演进为 `fetchOverviewSummary(portId, bizDate, templateId)` 与 `fetchOverviewTrends(portId, startDate, endDate, templateId)` | 
| `frontend/src/features/overview/OverviewPage.vue` | 修改 | 接入 `useMetricStore` 与 4 个通用组件，编排查询与模板弹窗交互 | 
| `frontend/src/features/overview/navChartOption.ts` | 删除 | 已被通用 `MetricTrendPanel.vue` 替代 | 

## 3. 详细技术规格

### 3.1 `OverviewPage.vue` 编排与防串数规则

* **初始化**：`onMounted` 时调用 `await metricStore.ensureLoaded('overview')`，加载 `catalog` 与 `templates` 并确定 `activeTemplateId`。

* **响应式拉数**：监听 `[() => context.selectedPortId, () => context.bizDate, activeTemplateId]`：

  * `portId`、`bizDate` 或 `activeTemplate` 任一为空时不发请求；

  * 总是调用 `fetchOverviewSummary(portId, bizDate, activeTemplate.id)`；

  * 仅当 `activeTemplate.trendMetricCodes.length > 0` 时，根据 `bizDate` 与当前 `rangeKey`（默认 `'3M'`）推算 `startDate` 并调用 `fetchOverviewTrends(...)`；为空时清空本地趋势数据且不发请求。

* **请求竞态保护**：使用递增 `requestSeq` 计数器，丢弃过期异步响应，防止高频切换组合或模板时旧响应覆盖新数据。

* **模板变更联动**：在 `MetricTemplateModal` 中新建、修改、删除或另存为模板后，自动同步更新 `metricStore` 并在必要时触发重新查数。

## 4. 依赖与防回归约束

* `OverviewPage.vue` 严格控制在 250 行以内（远离 300 行软上限）。

* 严禁破坏 `holding` 与 `trade` 页面功能。

* 必须 100% 通过全栈 `scripts/arch-check`。

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 | 
| ----- | ----- | ----- | 
| T2C-4-1 | 登录后进入 `/portfolio/overview` | 默认加载“全部基础指标”系统模板，展示「产品基本信息」与「估值与规模」两张卡片 + 「净值走势」子图卡片 | 
| T2C-4-2 | 切换模板为“产品基本信息” | 仅渲染「产品基本信息」1 张卡片，「估值与规模」卡片与整个走势图面板均隐藏，Network 面板无 `/trends` 请求 | 
| T2C-4-3 | 切换模板为“估值规模概览” | 仅渲染「估值与规模」卡片 + 「净值走势」与「规模走势」2 张独立子图卡片（量纲隔离） | 
| T2C-4-4 | 打开「指标库模板」弹窗，将“估值规模概览”另存为个人模板，修改字段并设为默认，刷新页面 | 刷新后自动命中该个人默认模板并按新字段展示 | 
| T2C-4-5 | 执行全栈自检 `./scripts/arch-check.sh`（或 `.ps1`）与 `pnpm run build` | 前后端编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 | 

## 6. 完成定义（DoD）与可执行验收命令

```
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈一键架构与测试自检（Linux/macOS）
cd .. && ./scripts/arch-check.sh

# Windows PowerShell 验收命令
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1

```