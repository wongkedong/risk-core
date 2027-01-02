# Phase 4A - Task 3：前端全局字典翻译、`投资分析 / 系统管理` 导航与权限提示闭环

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 新增 `frontend/src/stores/dict.ts`（登录后自动加载 `GET /api/meta/dicts`，提供 `ensureLoaded()`、`reload()` 与纯函数 `translateDict(dictType, rawCode)`：空值返回 `--`，未命中字典优雅回退 `rawCode`），并编写 Vitest 单测。
2. 全站渲染层接入 `translateDict`（严禁改变传给后端的原始 `rawCode`）：
   - `MetricDataTable.vue`：单元格检测到 `metricDef.dictType` 时自动翻译；
   - 持仓与交易的 CSV 导出工具（`features/holding/csvExport.ts`、`features/trade/csvExport.ts`）：按 `dictType` 同步输出中文标签；
   - 持仓「资产配置 / 持仓时序 / 持仓变动下钻」与交易「交易统计」固定展示位：对 `TRAN_SIDE`、`TRADE_MARKET`、`CUR_CODE`、`ACCOUNT_CLASS_TYPE`、`PENETRATE_TYPE`、`IS_CANCEL` 做渲染层翻译。
3. 升级导航与权限壳：
   - `core/navigation.ts` 与 `NavDrawer.vue`：抽屉按 **「投资分析」**（下挂「组合分析」）与 **「系统管理」**（`requiresAdmin: true`，下挂「基础配置」：`指标库管理 | 系统模板管理 | 数据字典管理`，`contextMode: 'none'`）分栏隔离，普通用户不渲染「系统管理」分组；
   - `AppShell.vue`：平台日按用户角色显隐（`ADMIN` 可编辑，`USER` 仅只读文本）；
   - 路由守卫与 HTTP 拦截器：普通用户手动访问 `/admin/**` 时弹出轻提示“权限不足，仅管理员可访问”并平滑回退 `/portfolio/overview`；HTTP `403` 统一弹出“权限不足”轻提示，**绝不跳转至孤立 403 报错页**。
4. 在 `frontend/src/features/admin/` 注册 3 个轻量路由占位壳（Task 4/5 完整填充），保证路由与编译闭环。

### 不做什么（Out of Scope）
- 不实现指标管理、系统模板管理与字典管理的完整业务表单（归属 Task 4、5）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/stores/dict.ts` | 新增 | 全局字典 Store 与 `translateDict` 纯函数 |
| `frontend/src/stores/__tests__/dict.spec.ts` | 新增 | 翻译命中、空值 `--`、未命中回退原码单测 |
| `frontend/src/stores/auth.ts` | 修改 | 暴露 `isAdmin` 计算属性（基于 `user.role === 'ADMIN'`） |
| `frontend/src/core/http.ts` | 修改 | 捕获 HTTP `403` 弹出“权限不足”轻提示，不跳转错误页 |
| `frontend/src/core/navigation.ts` | 修改 | 新增分组结构：「投资分析（组合分析）」与「系统管理（基础配置 3 Tab）」 |
| `frontend/src/router/index.ts` | 修改 | 注册 `/admin/metrics`、`/admin/templates`、`/admin/dicts` 路由与非管理员守卫轻提示回退 |
| `frontend/src/components/NavDrawer.vue` | 修改 | 按分组渲染并隐藏非管理员的「系统管理」 |
| `frontend/src/components/AppShell.vue` | 修改 | 平台日按 `isAdmin` 切换可编辑 / 只读展示；登录后触发 `dictStore.ensureLoaded()` |
| `frontend/src/components/MetricDataTable.vue` | 修改 | 渲染单元格接入 `dictType` 翻译（通过 props 传入翻译函数或 `dictMap`，保持 `FE-02`/`FE-03` 零 Store 耦合） |
| `frontend/src/features/holding/*` & `frontend/src/features/trade/*` | 修改 | 固定表格、图表标签与 CSV 导出接入 `translateDict`（筛选参数保持 `rawCode`） |
| `frontend/src/features/admin/AdminMetricPage.vue` / `AdminTemplatePage.vue` / `AdminDictPage.vue` | 新增 | 轻量占位页面（Task 4/5 完整实现） |

---

## 3. 详细技术规格

### 3.1 `MetricDataTable.vue` 零 Store 耦合原则

- 为严守 `FE-02`/`FE-03`（`components/*` 禁止直接依赖 `stores/*`），`MetricDataTable.vue` 接收可选 prop `formatDict?: (dictType: string, rawCode: string | null | undefined) => string`，由页面层传入 `dictStore.translateDict`。

### 3.2 403 与路由权限提示规范

- 路由守卫检测 `to.meta.requiresAdmin && !authStore.isAdmin` 时，调用轻提示（如 `ElMessage.warning('权限不足，仅管理员可访问')`）并返回 `{ path: '/portfolio/overview' }`（若来源页有效也可保持原页），绝不跳至 403 死页。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖（`FE-02`）、严禁 Emoji 与深色主题。
- 持仓/交易图表点击联动下钻传给后端的参数必须是原始码值，严禁传翻译后的中文。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4A-3-1 | 以 `analyst` 登录查看抽屉菜单与右上角平台日 | 仅见「投资分析 / 组合分析」，平台日为只读文本；手动输入 `/admin/metrics` 弹“权限不足”并回退产品总览 |
| T4A-3-2 | 进入持仓「全量资产」与交易「资产交易明细」 | 穿透类型、会计分类、交易方向、币种均显示中文标签，导出 CSV 同步显示中文 |
| T4A-3-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```