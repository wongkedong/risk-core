# Phase 3D - Task 4：卡片 d「持仓变动与直投交易下钻」及「持仓分析」全栈闭环验收

## 1. 任务目标与严格边界

### 做什么（In Scope）

1. 新增 `frontend/src/features/holding/HoldingChangeTab.vue`（`<= 280` 行）：

   * 顶部工具栏：分类维度下拉（5 维度）+ 对比区间摘要提示（展示 `startDate -> endDate` 与总期初/期末市值变动）；

   * **上半区（总变化汇总表）**：展示分类名称、期初市值、期初占比、期末市值、期末占比、市值变动（正红负绿机构色或清晰涨跌标识）、变动幅度、占比变动；支持点击任意分类行高亮选中；

   * **下半区（直投交易明细分页表）**：默认提示“请点击上方任意资产分类查看区间直投交易明细”；点击分类后调用 `fetchHoldingChangeTrades` 分页展示交易号、组合名称、证券名称（含代码）、交易日期、交易方向（码值直出）、交易市场、币种、成交数量、全价、成交金额、交易费用、交易对手；

   * 当 `penetrationMode !== 'DIRECT'` 时，在下半区标题旁展示一行轻量提示：“交易明细仅含组合直投资产交易，不含专户穿透底层交易”。

2. 在 `frontend/src/features/holding/HoldingPage.vue` 中挂载第 4 个 Tab **`持仓变动`**，至此「持仓分析」4 个卡片页（`资产配置 | 全量资产 | 持仓时序 | 持仓变动`）全部收官。

3. 完成生产构建 `pnpm run build` 与全栈 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）

* 不修改 `backend/` 代码。

* 不修改 `features/overview/`、`features/trade/`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`。

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 | 
| ----- | ----- | ----- | 
| `frontend/src/features/holding/HoldingChangeTab.vue` | 新增 | 卡片 d：上半区双截面变动汇总表 + 下半区点击分类联动直投交易分页明细 | 
| `frontend/src/features/holding/HoldingPage.vue` | 修改 | 挂载第 4 个 Tab `持仓变动`（最终 4 Tab 闭合） | 

## 3. 详细技术规格

### 3.1 联动与竞态保护规则

* 上半区监听 `[() => props.portIds.join(','), () => props.dateRange.join(','), () => props.penetrationMode, dimension, () => props.refreshTick]`：

  * 变更时清空当前选中的 `selectedCategory`、清空下半区交易列表、重置 `tradePage = 1`，并带 `changeRequestSeq` 重新拉取 `/api/analytics/holding/changes`。

* 点击上半区任意分类行：

  * 将 `selectedCategory` 设为该分类名、重置 `tradePage = 1`，带独立 `tradeRequestSeq` 拉取 `/api/analytics/holding/change-trades`。

* 下半区翻页或切换 `pageSize` 时仅重查 `/change-trades`，不重查上半区汇总表。

* 全部金额、占比、数量与空值均统一走 `core/format.ts`，空值显示 `--`。

## 4. 依赖与防回归约束

* `HoldingChangeTab.vue` 严格控制在 300 行软上限内（严禁超过 500 行硬上限）。

* 严禁反向修改 `stores/context.ts`；在 4 个持仓 Tab 间来回切换时顶部 `selectedPortIds` 与 `dateRange` 绝对不变。

* 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 | 
| ----- | ----- | ----- | 
| T3D-4-1 | 切至「持仓变动」Tab，查看上半区双截面变动表 | 正确展示各分类期初/期末市值、占比、市值变动与占比变动，期初为 0 时变动幅度显示 `--` | 
| T3D-4-2 | 点击上半区某资产分类行 | 该行高亮，下半区加载该类资产在 `[startDate, endDate]` 内的直投交易分页明细（无撤销记录、无 `C%` 产品交易），证券名称正确回填 | 
| T3D-4-3 | 将穿透模式切至「全穿透」 | 上半区按全穿透口径重算并清空旧下钻选中；再次点击分类后，下半区标题旁显示“交易明细仅含组合直投资产交易，不含专户穿透底层交易” | 
| T3D-4-4 | 在「持仓分析」4 个 Tab 间以及「产品总览」「交易分析」间来回切换 | 顶部全局 `selectedPortIds` 与 `dateRange` 始终不变，无串数、无报错 | 
| T3D-4-5 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 | 

## 6. 完成定义（DoD）与可执行验收命令

```
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```