# Phase 3B - Task 4：前端百分比双口径、模板弹窗检索增强与全栈验收

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 升级 `frontend/src/core/format.ts`：扩展 `MetricFormatType` 支持 `PERCENT`（小数型，乘 100 加 `%`）与 `PERCENT_VALUE`（百分数型，直接加 `%`），并补充单元测试。
2. 增强 `frontend/src/components/MetricTemplateModal.vue`（严控 `<= 300` 行）：
   - 右侧指标选择区顶部新增**关键字搜索框**（按指标名称 / `metricCode` 实时过滤）；
   - 各指标分类支持**折叠/展开**与分类内**一键全选 / 清空**（保持只读态下 `SYSTEM` 模板不可编辑）。
3. 同步更新 `frontend/src/core/metricGrouping.ts`：确保 `PERCENT` 与 `PERCENT_VALUE` 在单产品按量纲分组画图时均归入“百分比走势”子图（避免拆成两张重复量纲图）。
4. 完成真实 ClickHouse 环境下的全栈联调与 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）
- 不修改 `backend/` 代码。
- 不修改 `AppShell.vue`、`NavDrawer.vue`、`SubMenuTabs.vue`、`ContextBar.vue`。
- 不新增独立饼图/柱状图组件。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/format.ts` | 修改 | `MetricFormatType` 新增 `'PERCENT_VALUE'` 并完善 `formatMetricValue` 分发 |
| `frontend/src/core/__tests__/format.spec.ts` | 修改 | 补充 `PERCENT`（`0.0325 -> 3.25%`）与 `PERCENT_VALUE`（`3.25 -> 3.25%`）及空值 `--` 单测 |
| `frontend/src/core/metricGrouping.ts` | 修改 | 将 `PERCENT` 与 `PERCENT_VALUE` 统一归入百分比走势量纲组 |
| `frontend/src/core/__tests__/metricGrouping.spec.ts` | 修改 | 补充双口径百分比归组单测 |
| `frontend/src/components/MetricTemplateModal.vue` | 修改 | 新增关键字搜索、分类折叠与分类内全选/清空（若逼近 300 行可抽纯过滤函数至 `core/metricGrouping.ts`） |

---

## 3. 详细技术规格

### 3.1 `formatMetricValue` 百分比双口径规则

- `formatType === 'PERCENT'`：数值有效时 `(Number(val) * 100).toFixed(digits) + '%'`（例如 `0.0325`、2 位小数 → `'3.25%'`）。
- `formatType === 'PERCENT_VALUE'`：数值有效时 `Number(val).toFixed(digits) + '%'`（例如 `3.25`、2 位小数 → `'3.25%'`）。
- 任一空值（`null` / `undefined` / `''` / `NaN`）统一返回 `'--'`。

### 3.2 `MetricTemplateModal.vue` 检索与批量勾选规范

- 搜索框仅过滤视觉展示的指标列表，**严禁清空或丢失已被搜索隐藏的已勾选字段**。
- 分类级“全选/清空”仅作用于当前可见的（或该分类全部）指标，且取消勾选某指标时自动将其从 `trendMetricCodes` 中移除。
- 依然严格遵守趋势指标上限 `6` 个与 `trendCapable === true` 约束。

---

## 4. 依赖与防回归约束

- `MetricTemplateModal.vue` 严禁 `import axios` 或导入 `stores/*`、`features/*`（`FE-02`、`FE-03`）。
- 所有 `.ts` / `.vue` 文件严格控制在 300 行软上限内（绝不超过 500 行硬上限）。
- 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3B-4-1 | 切换至「收益业绩透视」「风险与久期监控」「大类资产配置」3 套新 `SYSTEM` 模板 | 表格正常分页渲染对应宽表指标，百分比按小数型正确展示，缺数单元格显示 `--` |
| T3B-4-2 | 在「风险与久期监控」下切至 `趋势图表` 视图 | 正常展示 `ptl_duration` 与 `max_drawdown_1y` 走势图（多产品时一指标一图） |
| T3B-4-3 | 打开「指标库模板」弹窗搜索“回撤”并勾选，清空搜索后保存为个人模板 | 原有已勾选字段不丢失，新模板正常保存并可切回使用 |
| T3B-4-4 | 在 MySQL 修改某列 `format_type` 并调 `POST /api/platform/metrics/refresh` 后刷新页面 | 无需重启后端，新格式化口径立即生效 |
| T3B-4-5 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 |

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