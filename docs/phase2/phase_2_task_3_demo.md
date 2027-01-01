# Phase 2 - Task 3：产品总览与持仓分析垂直切片页面

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 落地 **产品总览切片（`frontend/src/features/overview/`）**：
   - 对接 `GET /api/analytics/overview/summary` 展示单日核心指标卡（单位净值、累计净值、资产净值、资产总值、总负债、总份额、杠杆率、币种）。
   - 对接 `GET /api/analytics/overview/nav-series` 使用 ECharts 渲染区间单位净值/累计净值折线图（内置快捷区间切换：近1月 / 近3月 / 近1年 / 自定义，均基于 `bizDate` 倒推）。
2. 落地 **持仓分析切片（`frontend/src/features/holding/`）**：
   - 对接 `GET /api/analytics/holdings/penetrate-types` 动态渲染穿透类型下拉选项（首项为“全部”，不传 `penetrateType`）。
   - 对接 `GET /api/analytics/holdings` 展示持仓明细表格（支持前端关键字过滤证券代码/名称、列排序、等宽右对齐数字）。
   - 提供当前表格结果的纯前端 **CSV 导出**（带 UTF-8 BOM 防止 Excel 中文乱码）。

### 不做什么（Out of Scope）
- `overview` 与 `holding` 切片之间严禁互相 `import`（`FE-02`）。
- 不做多维持仓分组聚合、不做大类资产饼图（后端 Demo 尚未提供）。
- 不实现交易分析页（归属 Task 4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/overview/types.ts` | 新增 | `OverviewSummaryDto`、`NavPointDto`（与 Phase 1 后端字段 1:1 对齐） |
| `frontend/src/features/overview/api.ts` | 新增 | `fetchOverviewSummary`、`fetchNavSeries` |
| `frontend/src/features/overview/navChartOption.ts` | 新增 | 纯函数生成 ECharts 折线图 Option（浅色机构风配色） |
| `frontend/src/features/overview/OverviewPage.vue` | 新增 | 产品总览页面（监听 `selectedPortId` 与 `bizDate` 自动刷新） |
| `frontend/src/features/holding/types.ts` | 新增 | `HoldingItemDto`（与 Phase 1 后端字段 1:1 对齐） |
| `frontend/src/features/holding/api.ts` | 新增 | `fetchPenetrateTypes`、`fetchHoldings` |
| `frontend/src/features/holding/csvExport.ts` | 新增 | 纯函数将 `HoldingItemDto[]` 转为带 UTF-8 BOM 的 CSV 并触发下载 |
| `frontend/src/features/holding/HoldingPage.vue` | 新增 | 持仓分析页面（穿透下拉 + 搜索 + 表格 + CSV 导出） |
| `frontend/src/features/holding/__tests__/csvExport.spec.ts` | 新增 | CSV 转义（含逗号、引号、空值）单元测试 |
| `frontend/src/router/index.ts` | 修改 | 将 `/overview`、`/holding` 指向真实页面组件 |

---

## 3. 详细技术规格

### 3.1 产品总览切片（`features/overview/`）

- **响应上下文变化**：使用 `watch([() => context.selectedPortId, () => context.bizDate])` 自动重查；`portId` 或 `bizDate` 为空时不发请求。
- **空数据态**：当 `summary` 返回 `null` 时，指标卡全部显示 `--` 并展示轻量提示“当日暂无估值汇总数据”，不报错。
- **净值曲线**：
  - 默认展示近 3 个月（`[bizDate - 90天, bizDate]`），提供 `1M` / `3M` / `1Y` 快捷切换按钮。
  - 图表组件在 `onUnmounted` 时必须调用 `chart.dispose()`，并监听 `window.resize` 防变形。

### 3.2 持仓分析切片（`features/holding/`）

- **加载顺序**：组合或日期变更时，先请求 `fetchPenetrateTypes(portId, bizDate)` 更新下拉选项并重置 `penetrateType = ''`（全部），再请求 `fetchHoldings(portId, bizDate, penetrateType)`；用户切换下拉项时仅重查 `fetchHoldings`。
- **明细表列定义**：证券代码（`secId`）、证券名称（`secName`）、穿透类型（`penetrateType`）、会计分类（`accountClassType`）、持仓数量（`holdingAmount`）、全价（`fullPrice`）、全价市值（`fullMv`）、净成本（`netCost`）、总盈亏（`totalGl`）、浮盈亏（`urGl`）、已实现盈亏（`rGl`）、币种（`ccy`）。
- **数值展示**：全部经 `core/format.ts` 格式化；盈亏列按中国金融习惯正红（`#DC2626`）负绿（`#16A34A`）零灰。
- **CSV 导出**：导出文件名格式为 `holdings_${portId}_${bizDate}.csv`，必须包含 `\uFEFF` BOM 头并对含逗号/双引号的字段做 RFC 4180 转义。

---

## 4. 依赖与防回归约束

- 两个切片严禁互相引用，严禁直接 `import axios`（由 ESLint 硬拦截）。
- 所有 DTO 字段名必须与 Phase 1 `OverviewSummaryDto`、`NavPointDto`、`HoldingItemDto` 严格一致。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2-3-1 | 总览页切换组合或业务日 | 指标卡与 ECharts 净值曲线同步刷新，无内存泄漏 |
| T2-3-2 | 总览页选择无数据日期 | 指标卡显示 `--`，图表区显示空状态提示 |
| T2-3-3 | 持仓页切换 `penetrateType` 下拉项 | 表格按穿透类型重新查询并刷新 |
| T2-3-4 | 持仓页点击“导出 CSV” | 下载合法 UTF-8 BOM CSV 文件，Excel 打开中文无乱码 |
| T2-3-5 | 运行 `csvExport.spec.ts` 与 `./scripts/arch-check.sh` | 全部单测与全栈门禁通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```