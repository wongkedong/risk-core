# Phase 2C - Task 3：前端通用指标模板底座、4 个纯展示组件与路由懒加载

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `frontend/src/core/format.ts` 增加按 `formatType` 分发的通用格式化函数 `formatMetricValue(numericVal, textVal, formatType, decimalPlaces, unit)`，统一空值 `--`。
2. 新增 `frontend/src/stores/metric.ts`：按 `moduleKey` 分桶管理各子菜单的指标目录、模板列表、当前激活模板与全部 `/api/platform/metrics/*` 接口调用。
3. 在 `frontend/src/components/` 落地 4 个零业务耦合、零 HTTP 调用的通用纯展示组件：
   - `MetricTemplateBar.vue`
   - `MetricTemplateModal.vue`
   - `MetricSectionGrid.vue`
   - `MetricTrendPanel.vue`（按 `formatType` 自动量纲隔离为独立 ECharts 子图卡片，未选中类别不渲染卡片，严格 `onUnmounted` 释放）
4. 顺手收口技术债：将 `frontend/src/router/index.ts` 的 `MENU_COMPONENTS` 改为 `() => import(...)` 动态懒加载（对齐修订后的 `frontend-dev-guide.md`）。
5. 编写 Vitest 单元测试，覆盖分组过滤（零空卡片）、量纲隔离与 6 趋势上限校验。

### 不做什么（Out of Scope）
- 不改造 `features/overview/OverviewPage.vue`（归属 Task 4）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/format.ts` | 修改 | 新增 `MetricFormatType` 与 `formatMetricValue` 通用分发函数 |
| `frontend/src/core/metricGrouping.ts` | 新增 | 零依赖纯函数：按 `category` 分组（过滤空组）、按 `formatType` 趋势分组（过滤空组） |
| `frontend/src/core/__tests__/metricGrouping.spec.ts` | 新增 | 分组过滤、零空卡片、量纲隔离单元测试 |
| `frontend/src/stores/metric.ts` | 新增 | 按 `moduleKey` 分桶的 Pinia Store（封装 catalog/templates/CRUD/copy/setDefault） |
| `frontend/src/components/MetricTemplateBar.vue` | 新增 | 模板下拉切换 + 「指标库模板」触发按钮 |
| `frontend/src/components/MetricTemplateModal.vue` | 新增 | 通用模板配置弹窗（左栏模板列表管理 + 右栏分组勾选/上下移/趋势开关） |
| `frontend/src/components/MetricSectionGrid.vue` | 新增 | 按 `category` 分组渲染指标卡片网格（未选类别不渲染卡片） |
| `frontend/src/components/MetricTrendPanel.vue` | 新增 | 快捷区间切换 + 按 `formatType` 分组的独立 ECharts 子图面板 |
| `frontend/src/router/index.ts` | 修改 | 将 `MENU_COMPONENTS` 改为 `() => import(...)` 懒加载 |

---

## 3. 详细技术规格

### 3.1 `frontend/src/core/metricGrouping.ts` 纯函数契约

- `groupMetricsByCategory(metricDefs, selectedCodes)`：
  - 按 `selectedCodes` 顺序筛选出已选指标，按 `categoryCode` 聚合；**未选中任何字段的 `category` 严禁出现在返回数组中**。
- `groupTrendsByFormatType(metricDefs, trendCodes)`：
  - 按 `trendCodes` 筛选出已选趋势指标，按 `formatType` 聚合为 `{ formatType, title, metrics }[]`（如 `NAV -> 净值走势`、`AMOUNT -> 规模走势`、`RATIO -> 比率走势`）；**未选中任何趋势指标的 `formatType` 严禁出现在返回数组中**。

### 3.2 4 个通用纯展示组件规范（单文件严格 <= 300 行）

1. **`MetricTemplateBar.vue`**：
   - Props：`templates`、`activeTemplateId`、`loading`；Emits：`select(id)`、`openModal()`。
   - 下拉项标注 `[系统]` / `[个人]` 及 `(默认)` 标签。
2. **`MetricTemplateModal.vue`**：
   - Props：`visible`、`catalog`、`templates`、`activeTemplateId`、`saving`；Emits：`update:visible`、`create`、`update`、`delete`、`copy`、`setDefault`。
   - 选中 `SYSTEM` 模板时右侧勾选区为只读预览态，提供「另存为我的模板」与「设为默认」按钮；选中或新建 `PRIVATE` 模板时可编辑名称、按分组勾选字段、上移/下移排序。
   - 仅当 `metric.trendCapable === true` 且该字段已勾选展示时，才渲染“走势图”复选框；当已勾选趋势数达到 **6** 个时，其余未勾选的趋势复选框自动禁用并显示提示“最多选择 6 个走势指标”。
3. **`MetricSectionGrid.vue`**：
   - Props：`catalog`、`selectedCodes`、`values`、`loading`。
   - 调用 `groupMetricsByCategory`，每个非空分组渲染一张纯白浅色卡片（4 列自适应网格），全部经 `formatMetricValue` 格式化。
4. **`MetricTrendPanel.vue`**：
   - Props：`catalog`、`trendCodes`、`dates`、`series`、`rangeKey`（`'1M' | '3M' | '6M' | '1Y' | 'YTD'`）、`loading`；Emits：`changeRange(key)`。
   - 当 `trendCodes.length === 0` 时，**整个组件返回空（`v-if="groups.length > 0"`）**。
   - 按 `groupTrendsByFormatType` 渲染独立 ECharts 子图卡片（1 个分组占满整行，>=2 个分组两列并排），组件卸载时遍历所有 ECharts 实例执行 `dispose()` 并移除 `window.resize` 监听。

---

## 4. 依赖与防回归约束

- 4 个 `components/Metric*.vue` 严禁 `import axios`、严禁导入 `stores/metric.ts` 或任何 `features/*`（`FE-02`、`FE-03`）。
- 严禁在组件内散落 `.toFixed()`，全部走 `core/format.ts`。
- 严禁出现任何显式或隐式 `any`（`FE-01`）。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2C-3-1 | `groupMetricsByCategory` 仅传入 `BASE_INFO` 字段 | 返回仅 1 个分组，`VAL_SUMMARY` 不出现 |
| T2C-3-2 | `groupTrendsByFormatType` 传入 `["nav","lj_nav","net_asset"]` | 返回 2 个分组（`NAV` 含 2 项、`AMOUNT` 含 1 项），无其他空分组 |
| T2C-3-3 | `groupTrendsByFormatType` 传入 `[]` | 返回空数组 |
| T2C-3-4 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build` | 路由懒加载分包正常，全部 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```