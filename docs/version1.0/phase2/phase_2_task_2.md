# Phase 2 - Task 2：登录页、JWT 路由守卫、抽屉导航框架与全局上下文栏

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 落地 `features/auth/`（`api.ts`、`types.ts`、`LoginPage.vue`）：标准账号密码登录（无验证码、无快捷进入按钮），登录成功后持久化 JWT 并跳转工作台。
2. 落地 `stores/auth.ts`、`stores/context.ts` 与 `router/index.ts` 全局路由守卫（未登录拦截至 `/login`，401 自动清理登录态并回跳 `/login`）。
3. 落地机构投研风浅色主题主框架 `components/AppShell.vue`（顶部栏 + 抽屉式导航菜单 + 退出登录）与全局筛选栏 `components/ContextBar.vue`（加载 `platform_date` 初始化默认查询日与默认区间，加载授权组合列表支持搜索切换）。
4. 注册 3 个业务切片路由占位（`/overview`、`/holding`、`/trade`），确保框架可完整点击切换。

### 不做什么（Out of Scope）
- 不实现产品总览、持仓分析、交易分析的具体业务图表与表格（归属 Task 3、Task 4）。
- 不做平台日在线修改弹窗、不做管理端菜单。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/auth/types.ts` | 新增 | `LoginRequest`、`LoginResponse`、`UserPrincipal` |
| `frontend/src/features/auth/api.ts` | 新增 | `loginApi`、`fetchMeApi` |
| `frontend/src/features/auth/LoginPage.vue` | 新增 | 极简专业浅色登录页（账号、密码、错误提示、回车提交） |
| `frontend/src/stores/auth.ts` | 新增 | Pinia 登录态 Store（`localStorage` 持久化 Token，挂载 `configureHttpAuth`） |
| `frontend/src/stores/context.ts` | 新增 | Pinia 全局上下文 Store（`platformDate`、`portfolios`、`selectedPortId`、`bizDate`、`dateRange`） |
| `frontend/src/components/AppShell.vue` | 新增 | 顶栏（抽屉触发按钮、系统标题、当前用户、退出）+ `el-drawer` 左侧导航菜单 + `<router-view />` |
| `frontend/src/components/ContextBar.vue` | 新增 | 组合下拉搜索框 + 单日/区间日期选择器 + 手动刷新按钮 |
| `frontend/src/components/MetricCard.vue` | 新增 | 通用投研指标卡片组件（供 Task 3 复用） |
| `frontend/src/router/index.ts` | 新增 | 路由定义（`/login`、`/` → `/overview`、`/holding`、`/trade`）与 JWT 守卫 |
| `frontend/src/main.ts` | 修改 | 挂载 Router、Pinia、Element Plus（中文语言包）与 HTTP 鉴权回调 |
| `frontend/src/stores/__tests__/context.spec.ts` | 新增 | 上下文初始化（由 `platformDate` 计算默认日期与默认区间）单元测试 |

---

## 3. 详细技术规格

### 3.1 `stores/context.ts` 初始化与联动规则

- 暴露 `bootstrapContext()`：登录后或进入主框架时调用一次，并发请求：
  1. `GET /api/meta/system-context` → 写入 `platformDate`、`defaultDateRangeDays`。
  2. `GET /api/meta/portfolios` → 写入 `portfolios` 列表。
- 默认值计算规则（确定性）：
  - `bizDate` 默认等于 `platformDate`。
  - `dateRange` 默认为 `[platformDate 往前推 defaultDateRangeDays 天, platformDate]`。
  - 若 `selectedPortId` 为空且 `portfolios.length > 0`，默认选中第一条 `portfolios[0].portId`。
- 暴露 `selectedPortfolio` getter，返回当前选中组合的完整元数据（名称、币种、投资经理等）。

### 3.2 `components/AppShell.vue` 与 `components/ContextBar.vue` 规范

- **抽屉导航**：点击顶栏菜单图标打开 `el-drawer`（`direction="ltr"`，`size="240px"`），包含 3 个菜单项：`产品总览 (/overview)`、`持仓分析 (/holding)`、`交易分析 (/trade)`，点击后自动关闭抽屉。
- **上下文栏**：通过路由 `meta.dateMode`（`'single'` | `'range'`）决定 `ContextBar` 渲染单日选择器（总览/持仓）还是日期区间选择器（交易），用户可随时手改日期与组合。
- **无业务请求泄漏**：`ContextBar.vue` 仅读写 `stores/context.ts`，不直接调用 `axios` 或 `features/*/api.ts`。

### 3.3 路由守卫规则（`router/index.ts`）

- 访问非 `/login` 页面且无有效 Token → 重定向 `/login`。
- 已登录访问 `/login` → 重定向 `/overview`。
- `http.ts` 收到 401 时调用 `authStore.logout()` 并跳转 `/login`。

---

## 4. 依赖与防回归约束

- 严禁在 `features/auth/` 外散落登录逻辑。
- 严禁引入表情符号，所有图标统一使用 `@element-plus/icons-vue`。
- 单个 `.vue` / `.ts` 文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2-2-1 | 未登录直接访问 `/overview` | 自动跳转 `/login` |
| T2-2-2 | 使用错误密码登录 | 页面提示后端错误信息，停留在 `/login` |
| T2-2-3 | 使用 `tester` / `Risk@123456` 登录 | 跳转 `/overview`，顶部上下文栏自动填充 `platformDate` 与组合列表 |
| T2-2-4 | 抽屉菜单在总览/持仓/交易间切换 | 路由正常切换，选中的 `portId` 保持不丢失 |
| T2-2-5 | 清空 `localStorage` 中 Token 后刷新页面或触发 401 | 自动退出并回跳 `/login` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 全栈门禁与单元测试
./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```