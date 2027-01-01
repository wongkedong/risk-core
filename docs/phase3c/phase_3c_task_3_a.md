# Phase 3C - Task 3：持仓分析极薄主壳与卡片 a「资产配置」

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 更新 `frontend/src/features/holding/types.ts` 与 `api.ts`，对齐 Task 2 的 `/allocation`、`/allocation/details` 与 `/full-assets` 强类型契约。
2. 重构 `frontend/src/features/holding/HoldingPage.vue` 为极薄容器（`<= 150` 行）：
   - 顶部公共栏：左侧 2 个卡片 Tab（**`资产配置 | 全量资产`**），右侧公共**穿透方式切换器**（穿透前 / 仅自主穿透 / 仅委外穿透 / 全穿透）；
   - 严格只读消费 `stores/context.ts` 的 `selectedPortIds`、`dateRange` 与 `refreshTick`，严禁反向修改。
3. 新增 `frontend/src/features/holding/allocationChartOption.ts`（纯函数生成饼图与矩形树图 ECharts Option，配 Vitest 单测）。
4. 新增 `frontend/src/features/holding/AssetAllocationTab.vue`（`<= 280` 行）：
   - 顶部工具条：分类维度切换下拉（大类 / 二级分类 / 申万行业 / 会计分类 / 币种）+ 图标切换（**`饼图 | 矩形树图`**）+ 截面日弱提示（显示当前按截止日 `dateRange[1]` 统计）；
   - 上半区（左右双栏）：左栏 ECharts 饼图/矩形树图（支持点击某分类高亮过滤），右栏分类汇总表（分类名称、全价市值、占总市值比、条数，支持点击行联动过滤）；
   - 下半区：持仓详情分页表（展示当前已选分类过滤标签与“清除过滤”按钮，包含**占总市值比**与**占净资产比**列）。

### 不做什么（Out of Scope）
- 不实现 `FullAssetTab.vue` 的完整内容（Task 3 可先挂一个极简占位空壳组件确保编译通过，Task 4 完整落地）。
- 不修改 `backend/`、`AppShell.vue`、`ContextBar.vue`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/holding/types.ts` | 修改 | 对齐 `PenetrationMode`、`AllocationDimension`、`HoldingAllocationDto`、`HoldingDetailRowDto`、`FullAssetMetricRow` |
| `frontend/src/features/holding/api.ts` | 修改 | 实现 `fetchHoldingAllocation`、`fetchHoldingAllocationDetails`、`fetchFullAssets` |
| `frontend/src/features/holding/allocationChartOption.ts` | 新增 | 纯函数：`buildPieOption` 与 `buildTreemapOption` |
| `frontend/src/features/holding/__tests__/allocationChartOption.spec.ts` | 新增 | 饼图与矩形树图 Option 构造单测 |
| `frontend/src/features/holding/AssetAllocationTab.vue` | 新增 | 卡片 a：分类维度切换 + 饼图/矩形树图 + 汇总表 + 联动持仓详情表 |
| `frontend/src/features/holding/FullAssetTab.vue` | 新增 | 卡片 b 轻量占位组件（Task 4 完整实现） |
| `frontend/src/features/holding/HoldingPage.vue` | 修改 | 重构为极薄 2-Tab 容器 + 共享穿透方式切换器 |

---

## 3. 详细技术规格

### 3.1 图表与明细联动规则

- 点击饼图扇区、矩形树图色块或右侧分类汇总表任意行，将 `selectedCategory` 设为该分类名并重置 `page = 1` 重新拉取 `/allocation/details`；再次点击同一分类或点击“清除过滤”恢复全量明细。
- 当 `selectedPortIds`、`dateRange[1]`、`penetrationMode` 或 `dimension` 变更时，自动清空 `selectedCategory` 并并发刷新 `/allocation` 与 `/allocation/details`（带 `requestSeq` 竞态保护）。
- ECharts 实例必须在 `onUnmounted` 中显式调用 `dispose()` 并移除 `window.resize` 监听。

---

## 4. 依赖与防回归约束

- 所有金额与占比严格走 `core/format.ts`，严禁散落 `.toFixed()`，空值统一 `--`。
- 严禁 Emoji、深色主题、任何 `any`（`FE-01`），严禁跨切片引用 `features/overview`（`FE-02`）。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3C-3-1 | 切换 4 种穿透模式与 5 种分类维度 | 饼图/矩形树图与汇总表实时刷新，顶部全局 `selectedPortIds` / `dateRange` 保持不变 |
| T3C-3-2 | 切换 `饼图 | 矩形树图` 并点击某资产大类 | 下方持仓详情表联动过滤至该大类，且同时显示 `占总市值比` 与 `占净资产比` |
| T3C-3-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```