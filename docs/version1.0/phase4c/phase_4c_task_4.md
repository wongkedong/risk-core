# Phase 4C - Task 4：前端统一菜单树合并与通用台账查询导出视图

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 升级前端导航底座实现**原生菜单与已发布 SQL 台账菜单统一合并**：
   - 新增 `frontend/src/stores/navigation.ts`（登录后拉取 `GET /api/reports/menus`，与 `core/navigation.ts` 静态原生菜单按 `groupKey`、`parentMenuKey` 与 `sortOrder` 合并为唯一导航树，并提供 `reloadDynamicMenus()` 供管理端发布/回滚后热刷新）；
   - 在 `core/navigation.ts` 的「投资分析」分组下新增静态主菜单容器 **`台账报表`**（`key: 'ledger-reports'`，作为 SQL 台账默认挂载点，若其下无已发布台账则自动隐藏或提示空态）；
   - `NavDrawer.vue` 与 `SubMenuTabs.vue` 统一消费合并后的导航树，零特例渲染逻辑；
   - `router/index.ts` 注册唯一动态路由 `/reports/:reportCode`（`contextMode: 'portfolio'`），指向 `LedgerReportView.vue`。
2. 在 `frontend/src/features/report/` 落地通用业务台账视图（单文件均 $\le 280$ 行）：
   - `types.ts`、`api.ts`：强类型 `UnifiedReportMenuDto`、`TabularPageResponse` 与查询/流式导出方法；
   - `ReportFilterBar.vue`：根据元数据动态渲染轻量筛选栏（文本、下拉字典、布尔开关）与「查询 / 重置 / 全量导出」按钮；
   - `TabularDataTable.vue`：高密度二维表格组件，按 `TabularColumnMeta` 自动右对齐数值、走 `formatDict`（props 传入，保持零 Store 耦合）翻译字典列、空值显示 `--`；
   - `LedgerReportView.vue`：只读消费 `stores/context.ts`（`selectedPortIds`、`dateRange`、`refreshTick`），标题旁清晰标注当前台账日期消费口径（截面日 `endDate` 或区间 `startDate ~ endDate`），切换 `:reportCode` 时自动重置筛选与页码并带 `requestSeq` 竞态保护，全量导出复用 `core/fileDownload.ts`。
3. 编写 Vitest 单测覆盖统一菜单合并排序（含挂载至「组合分析」与「台账报表」两种场景）与字典渲染。

### 不做什么（Out of Scope）
- 不实现「系统管理 → 基础配置 → 台账报表管理」后台界面（归属 Task 5、6）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/navigation.ts` | 修改 | 「投资分析」下新增 `ledger-reports` 主菜单容器；导出统一菜单合并纯函数 `mergeUnifiedMenus` |
| `frontend/src/stores/navigation.ts` | 新增 | 动态菜单拉取、合并导航树与 `reloadDynamicMenus()` |
| `frontend/src/stores/__tests__/navigation.spec.ts` | 新增 | 原生与 SQL 菜单合并、排序及跨主菜单挂载单测 |
| `frontend/src/components/NavDrawer.vue` & `SubMenuTabs.vue` & `AppShell.vue` | 修改 | 切换消费合并后的统一导航树；登录后触发动态菜单加载 |
| `frontend/src/router/index.ts` | 修改 | 注册动态路由 `/reports/:reportCode` |
| `frontend/src/features/report/types.ts` & `api.ts` | 新增 | 强类型协议与查询/导出 API |
| `frontend/src/features/report/ReportFilterBar.vue` | 新增 | 动态元数据筛选栏与全量导出按钮 |
| `frontend/src/features/report/TabularDataTable.vue` | 新增 | 通用二维表格（props 注入字典翻译函数） |
| `frontend/src/features/report/LedgerReportView.vue` | 新增 | 通用台账容器页（只读全局上下文 + 分页 + 导出） |

---

## 3. 详细技术规格

### 3.1 动态路由切换防串数规范

- `LedgerReportView.vue` 监听 `route.params.reportCode` 变化时，必须先重置筛选条件、页码至 `1`、递增 `requestSeq`，再拉取新台账数据，杜绝快速切换台账 Tab 导致旧响应覆盖新页面。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖 `features/overview|holding|trade`（`FE-02`）、严禁 Emoji 与深色主题。
- 严禁反向修改 `stores/context.ts` 中的组合与日期。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-4-1 | 登录后打开左侧抽屉查看「投资分析」 | 出现「组合分析」与「台账报表」，点击「台账报表」顶部 Tab 展示 2 张标杆台账 |
| T4C-4-2 | 在两张台账间切换、输入筛选并点击「全量导出」 | 数据与字典中文标签准确渲染，顶部组合/日期不变，CSV 下载正常且 `429`/`403` 有轻提示 |
| T4C-4-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```