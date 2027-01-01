# Phase 3E - Task 4：卡片 b「资产交易明细」与「组合分析」全主菜单闭环验收

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 完整实现 `frontend/src/features/trade/AssetTradeTab.vue`（`<= 280` 行）：
   - 接入 `stores/metric.ts`（`moduleKey = 'trade'`），复用 `MetricTemplateBar`、`MetricTemplateModal` 与 `MetricDataTable`（开启 `showSecColumn = true`，左侧固定锚点列：`产品名称`、`交易日期`、`证券名称/代码`）；
   - 页内轻量筛选栏：交易方向码值输入/选择、证券关键字搜索、交易对手关键字搜索、**「包含已撤销交易」开关（默认关闭 `false`）**、查询与重置按钮；
   - 支持服务端分页与当前结果集 UTF-8 BOM CSV 导出。
2. 新增 `frontend/src/features/trade/csvExport.ts` 及单元测试（按当前模板列动态导出 `TradeMetricRow[]`）。
3. 同步更新 `docs/rules/frontend-dev-guide.md` 中关于「组合分析」三子菜单（总览/持仓/交易）通用复用范式的最新说明。
4. 完成前端生产构建 `pnpm run build` 与全栈 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）
- 不修改 `backend/` 代码。
- 不修改 `features/overview/`、`features/holding/`、`AppShell.vue`、`ContextBar.vue` 与 `stores/context.ts`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/trade/csvExport.ts` | 新增 | 纯函数将 `TradeMetricRow[]` 按模板列导出为带 UTF-8 BOM 的 CSV |
| `frontend/src/features/trade/__tests__/csvExport.spec.ts` | 新增 | 动态模板列 CSV 导出单测 |
| `frontend/src/features/trade/AssetTradeTab.vue` | 修改 | 完整实现卡片 b：模板栏 + 筛选栏（含撤销开关）+ 动态表格 + 分页 + CSV 导出 |
| `docs/rules/frontend-dev-guide.md` | 修改 | 同步更新三子菜单共享 `MetricDataTable` 与多粒度模板复用说明 |

---

## 3. 详细技术规格

### 3.1 `AssetTradeTab.vue` 编排与筛选规范

- `onMounted` 调用 `await metricStore.ensureLoaded('trade')`。
- 监听 `[() => props.portIds.join(','), () => props.dateRange.join(','), activeTemplateId, includeCancelled, () => props.refreshTick]`：
  - 变更时重置 `page = 1` 并带 `requestSeq` 竞态保护调用 `fetchTradeRecords`。
- 关键字筛选（`tranSide`、`secKeyword`、`counterParty`）点击「查询」或回车时重置 `page = 1` 触发查询；点击「重置」清空筛选条件并将 `includeCancelled` 复位为 `false`。
- `MetricDataTable` 行映射：将 `TradeMetricRow.tranDate` 映射为通用表格的 `bizDate` 列展示（表头保持日期口径），`secId` / `secName` 展示在证券固定列。

---

## 4. 依赖与防回归约束

- `AssetTradeTab.vue` 严格控制在 300 行软上限内。
- 严禁反向修改 `stores/context.ts`；在「产品总览」「持仓分析」「交易分析」三个子菜单间任意切换时，顶部 `selectedPortIds` 与 `dateRange` 始终不变。
- 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3E-4-1 | 切至「资产交易明细」Tab，默认加载“标准成交明细”模板且撤销开关关闭 | 正常分页展示未撤销的 `T%` 资产交易，证券名称正确回填，码值直出 |
| T3E-4-2 | 勾选「包含已撤销交易」开关并切换至“税费成本拆解”模板 | 重新查询并包含已撤销记录，表格动态切换为税费列 |
| T3E-4-3 | 打开「指标库模板」弹窗勾选 `dwd_ast_info` 字段（如发行人、申万行业）保存为个人模板 | 表格立即展示复用自 `ASSET` 粒度的证券属性列，且不出现走势勾选框 |
| T3E-4-4 | 在「产品总览」「持仓分析」「交易分析」三子菜单间来回切换 | 顶部全局多选组合与时间段完全不变，全主菜单零报错、零串数 |
| T3E-4-5 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 |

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