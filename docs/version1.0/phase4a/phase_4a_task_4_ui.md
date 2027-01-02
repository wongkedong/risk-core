# Phase 4A - Task 4：「指标库管理」与「系统模板管理」前端页面

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `frontend/src/features/admin/` 新增强类型 `types.ts` 与 `api.ts`，对接 Task 1、2 的全部 `/api/admin/**` 接口。
2. 完整实现 **「指标库管理」**（`AdminMetricPage.vue` + `MetricFormModal.vue`，单文件均 $\le 280$ 行）：
   - 列表支持按关键字、粒度（`PORTFOLIO`/`HOLDING`/`TRADE`/`ASSET`）、归属模块筛选；
   - 新增/编辑弹窗：选择已注册 CK 表（自动锁定对应 `entityGrain`）→ 下拉加载 `system.columns`（展示列名、CK 类型、注释与已注册标识，点选自动带出建议中文名与格式）→ 配置格式类型/小数位/单位/字典类型/是否可画走势 → 勾选归属模块（按 `entityGrain` 自动禁用不兼容模块防呆）；
   - 保存或删除成功后自动调用 `metricStore.invalidateAll()`（使前端指标缓存失效，切回投研页即时生效）。
3. 完整实现 **「系统模板管理」**（`AdminTemplatePage.vue` + `SystemTemplateModal.vue`，单文件均 $\le 280$ 行）：
   - 顶部按模块切换（`overview` 产品总览 / `holding` 持仓分析 / `trade` 交易分析）；
   - 展示该模块全部 `SYSTEM` 模板，支持新增、编辑（从该模块已分配指标中勾选与上下调整列顺序、勾选默认走势列、设为默认模板）与删除（若仅剩 1 套则禁用删除并给提示）；
   - 保存或删除成功后自动调用 `metricStore.invalidateModule(moduleKey)`。
4. 在 `stores/metric.ts` 补充 `invalidateAll()` 与 `invalidateModule(moduleKey)` 方法并配单测。

### 不做什么（Out of Scope）
- 不实现 `AdminDictPage.vue` 完整逻辑（归属 Task 5）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/stores/metric.ts` | 修改 | 新增 `invalidateAll()` 与 `invalidateModule(moduleKey)` |
| `frontend/src/features/admin/types.ts` | 新增 | 指标管理、CK 列探查、系统模板与字典管理强类型定义 |
| `frontend/src/features/admin/api.ts` | 新增 | 封装 `/api/admin/metrics/**`、`/api/admin/system-templates/**`、`/api/admin/dicts/**` |
| `frontend/src/features/admin/MetricFormModal.vue` | 新增 | 指标新增/编辑表单弹窗（选表 → 选 `system.columns` → 粒度联动模块勾选） |
| `frontend/src/features/admin/AdminMetricPage.vue` | 修改 | 完整实现「指标库管理」页面 |
| `frontend/src/features/admin/SystemTemplateModal.vue` | 新增 | `SYSTEM` 预置模板新增/编辑弹窗（列勾选与排序、趋势列勾选） |
| `frontend/src/features/admin/AdminTemplatePage.vue` | 修改 | 完整实现「系统模板管理」页面 |
| `frontend/src/features/admin/__tests__/adminValidation.spec.ts` | 新增 | 粒度允许模块映射与表单校验纯函数单测 |

---

## 3. 详细技术规格

### 3.1 粒度与模块前端防呆联动

- 纯函数 `allowedModulesForGrain(grain)`：
  - `PORTFOLIO` → `['overview']`
  - `HOLDING` → `['holding']`
  - `TRADE` → `['trade']`
  - `ASSET` → `['holding', 'trade']`
- 切换 `sourceTable` 时自动更新 `entityGrain`，并自动剔除 `moduleKeys` 中不再合法的模块。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖 `features/overview|holding|trade`（`FE-02`）、严禁 Emoji 与深色主题。
- 所有 `.vue` 与 `.ts` 文件严格控制在 300 行软上限内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4A-4-1 | 在「指标库管理」选 `tag_ptl_perform_daily` 并下拉点选未注册列上架到 `overview` | 保存成功，切回「产品总览」打开模板弹窗立即可勾选该新字段并查出真实数据 |
| T4A-4-2 | 在「系统模板管理」修改 `trade` 默认模板并保存 | 切回「交易分析 / 资产交易明细」立即按新模板列渲染 |
| T4A-4-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```