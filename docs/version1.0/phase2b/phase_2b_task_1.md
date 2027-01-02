# Phase 2B - Task 1：声明式导航注册表、层级路由规范与架构规则更新

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `frontend/src/core/navigation.ts` 中落地强类型声明式导航注册表 `MENU_REGISTRY` 及纯查找工具 `getDefaultHomePath()`、`findMenuByPath(path)`。
2. 编写 `frontend/src/core/__tests__/navigation.spec.ts`，完整覆盖默认首页解析、路径反查、排序与未知路径兜底。
3. 修改 `frontend/src/router/index.ts`，将业务路由统一迁移至 `/portfolio/overview`、`/portfolio/holding`、`/portfolio/trade`，彻底移除旧扁平路径；根路径 `/`、已登录访问 `/login` 以及未知路径兜底均动态重定向至 `getDefaultHomePath()`。
4. 更新根目录 `AGENTS.md` 与 `.codebuddy/rules/arch.mdc`，补充“前端导航必须走 `core/navigation.ts` 注册表、禁止布局组件硬编码业务路径”的架构红线。

### 不做什么（Out of Scope）
- 不重构 `AppShell.vue`、`ContextBar.vue`、不新建 `NavDrawer.vue` 与 `SubMenuTabs.vue`（归属 Task 2）。
- 不修改 `features/overview/`、`features/holding/`、`features/trade/` 的业务代码（若 `LoginPage.vue` 中硬编码了跳转 `'/overview'`，需同步改为调用 `getDefaultHomePath()`）。
- 不修改 `backend/` 下任何文件。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/navigation.ts` | 新增 | `ContextMode`、`SubMenuItem`、`MainMenuGroup`、`MENU_REGISTRY`、`getDefaultHomePath`、`findMenuByPath` |
| `frontend/src/core/__tests__/navigation.spec.ts` | 新增 | 导航注册表与纯工具函数单元测试 |
| `frontend/src/router/index.ts` | 修改 | 统一为 `/portfolio/*` 层级路径，移除旧路径，使用 `getDefaultHomePath()` 作为默认入口 |
| `frontend/src/features/auth/LoginPage.vue` | 修改 | 若存在硬编码 `'/overview'` 跳转，替换为 `getDefaultHomePath()` |
| `AGENTS.md` | 修改 | 追加前端导航注册表约束（保持简洁，总行数 <= 160 行） |
| `.codebuddy/rules/arch.mdc` | 修改 | 同步追加导航注册表约束摘要 |

---

## 3. 详细技术规格

### 3.1 `frontend/src/core/navigation.ts` 规范

- `MENU_REGISTRY: readonly MainMenuGroup[]`：按 `order` 升序排列，首期仅包含 1 个主菜单组：
  - `key: 'portfolio'`，`label: '组合分析'`，`order: 1`
  - `children`:
    1. `{ key: 'overview', label: '产品总览', path: '/portfolio/overview', contextMode: 'portfolio-date' }`
    2. `{ key: 'holding', label: '持仓分析', path: '/portfolio/holding', contextMode: 'portfolio-date' }`
    3. `{ key: 'trade', label: '交易分析', path: '/portfolio/trade', contextMode: 'portfolio-range' }`
- `getDefaultHomePath()`：
  - 取 `MENU_REGISTRY` 按 `order` 排序后第一个 `children.length > 0` 的主菜单组的首个子菜单 `path`（即 `'/portfolio/overview'`）。
  - 若注册表意外为空，抛出明确 `Error('MENU_REGISTRY must contain at least one sub-menu item')`。
- `findMenuByPath(path: string)`：
  - 规范化去除尾部斜杠后精确匹配 `SubMenuItem.path`，命中返回 `{ group, item }`，未命中返回 `null`。

### 3.2 `frontend/src/router/index.ts` 规范

- 路由表结构：
  - `/login`：`LoginPage.vue`（`meta: { public: true }`）
  - `/`：`AppShell.vue`，`redirect: () => getDefaultHomePath()`，子路由：
    - `/portfolio/overview` → `OverviewPage.vue`（`meta: { menuKey: 'overview', contextMode: 'portfolio-date' }`）
    - `/portfolio/holding` → `HoldingPage.vue`（`meta: { menuKey: 'holding', contextMode: 'portfolio-date' }`）
    - `/portfolio/trade` → `TradePage.vue`（`meta: { menuKey: 'trade', contextMode: 'portfolio-range' }`）
  - `/:pathMatch(.*)*`：`redirect: () => getDefaultHomePath()`
- 全局前置守卫：
  - 未登录访问非公开路由 → 重定向 `'/login'`。
  - 已登录访问 `'/login'` → 重定向 `getDefaultHomePath()`。

---

## 4. 依赖与防回归约束

- `frontend/src/core/navigation.ts` 严禁 import `vue`、`vue-router`、`pinia`、`stores/*`、`components/*`、`features/*`。
- 若 `AppShell.vue` 在 Task 1 期间仍有指向旧路径 `/overview` 的临时链接，需在 Task 1 中先临时同步为 `/portfolio/*`（或直接读 `MENU_REGISTRY`），保证 Task 1 结束时应用可正常点击运行，待 Task 2 完成完整组件重构。
- 必须保持 `scripts/arch-check` 全栈通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2B-1-1 | 调用 `getDefaultHomePath()` | 返回 `'/portfolio/overview'` |
| T2B-1-2 | 调用 `findMenuByPath('/portfolio/holding')` 与带尾斜杠 `'/portfolio/holding/'` | 均返回 `{ group: portfolio, item: holding }` |
| T2B-1-3 | 调用 `findMenuByPath('/unknown')` | 返回 `null` |
| T2B-1-4 | 登录成功或已登录访问 `/login`、`/`、`/overview`（旧路径） | 全部自动落入 `'/portfolio/overview'` |
| T2B-1-5 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | 前后端单测、类型检查、ESLint、ArchUnit 全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 前端单测、类型检查与 Lint
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test

# 2. 全栈架构自检（Linux/macOS）
cd .. && ./scripts/arch-check.sh

# Windows PowerShell 验收命令
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```