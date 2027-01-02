# 前端开发规范（新增子模块与菜单）

> 权威来源：根目录 `AGENTS.md` §4～§5 与 `.codebuddy/rules/arch.mdc`。本文是面向日常开发的操作手册，与架构宪法冲突时以 `AGENTS.md` 为准。

## 1. 技术栈与目录锚点

- 技术栈：Vue 3 + TypeScript + Vite + pnpm + Pinia + Vue Router + Element Plus + Tailwind CSS + ECharts；仅浅色主题，严禁深色主题与 Emoji。
- 关键路径：

```text
frontend/src/
├── core/          # 零业务依赖：types / http / format / navigation（含统一菜单合并纯函数）
├── stores/        # 全局上下文：auth / context / metric / dict / navigation
├── components/    # 跨页布局与纯展示组件（AppShell / NavDrawer / SubMenuTabs / ContextBar / MetricDataTable / MetricTrendPanel / MetricTemplateBar / MetricTemplateModal）
├── router/        # 由 MENU_REGISTRY + MENU_COMPONENTS 自动生成业务路由，并注册动态台账路由
└── features/      # 业务垂直切片：auth / overview / holding / trade / report / admin
```

- 依赖方向：`features -> components / stores -> core`，单向自上而下，严禁反向依赖与同级互调。

## 2. 前端架构门禁与实战红线

| 编号 | 规则 | 载体 |
| :--- | :--- | :--- |
| `FE-01` | `strict: true`，严禁隐式或显式 `any` | `vue-tsc --noEmit` + ESLint |
| `FE-02` | `features/<A>` 严禁 import `features/<B>` | ESLint `no-restricted-imports`（自动发现切片目录） |
| `FE-03` | 仅 `core/http.ts` 允许 `import axios`；组件严禁裸调 HTTP | ESLint `no-restricted-imports` |
| `FE-04` | `.ts` / `.vue` 软上限 300 行、硬上限 500 行 | `scripts/arch-check.{sh,ps1}` |

### 必须遵守的 5 条前端实战红线
1. **零框架污染**：`core/` 严禁导入 `vue`、`vue-router`、`pinia`、`stores/*`、`components/*`、`features/*`。
2. **统一格式化**：金融数值统一兼容 `number | string | null | undefined`，全部经 `core/format.ts` 格式化，空值统一展示 `--`；**严禁在业务组件内散落 `.toFixed()` 拼接**。
3. **存储收口**：**严禁在 `stores/auth.ts` 之外直接读写 `localStorage` / `sessionStorage`**。
4. **图表防泄漏**：凡使用 ECharts 的页面/组件，必须在 `onUnmounted` 中显式调用 `chart.dispose()` 并移除 `window.resize` 监听。
5. **切页防串数**：标签栏切页默认**禁用 `keep-alive`**（若未来引入，所有页面必须在 `onActivated` 中比对 `portId / bizDate / dateRange` 变更并立即重查），严禁切回旧标签后残留上一个组合的数据。

## 3. 声明式导航结构

```text
core/navigation.ts (MENU_REGISTRY / mergeUnifiedMenus / getDefaultHomePath / findMenuByPath)
   ├── stores/navigation.ts      登录后拉取 GET /api/reports/menus，原生与 SQL 台账统一合并 + reloadDynamicMenus()
   ├── router/index.ts           MENU_COMPONENTS 懒加载映射 key -> Page.vue；动态路由 /reports/:reportCode -> LedgerReportView
   ├── components/NavDrawer.vue  左侧常驻菜单 / 顶部悬浮下拉主菜单（统一消费合并导航树）
   ├── components/SubMenuTabs.vue 已打开页面标签栏（统一消费合并导航树，支持动态台账标签）
   ├── components/AppShell.vue   顶栏、布局切换、组合容器；登录后加载字典与动态菜单
   └── components/ContextBar.vue 按合并菜单 contextMode 渲染上下文控件（动态台账只读消费顶部组合/日期）
```

- `MENU_REGISTRY` 仅登记已上线的真实主菜单，严禁展示「敬请期待」等占位项。
- 业务路由由 `getMenuGroups()` 自动生成：`path = item.path`、`name = item.key`、`meta = { title: item.label, menuKey: item.key, contextMode: item.contextMode }`；缺失 `MENU_COMPONENTS[item.key]` 会在启动时抛错。动态 SQL 台账统一命中 `/reports/:reportCode`，由 `LedgerReportView.vue` 按 `reportCode` 复用渲染。
- `/`、已登录访问 `/login`、`/:pathMatch(.*)*` 均动态重定向至 `getDefaultHomePath()`，严禁保留旧扁平路径兼容。
- `stores/context.ts` 是全站唯一筛选事实来源：`selectedPortIds: string[]`（最多 20 个，默认首个授权组合）+ `dateRange: [string, string]`（由平台日初始化）；切页、切模板、切视图时严禁重置或反向改写。当前持仓分析 / 交易分析页面、产品总览与动态台账页面均只读消费 `selectedPortIds` 与 `dateRange` 全量数组；需要单产品口径的场景可只读消费派生只读 getter `selectedPortId`（首项）与 `bizDate`（区间截止日）。

### 3.1 「投资分析 / 系统管理」导航分组与权限轻提示规范

- `MENU_REGISTRY` 固定两个主菜单分组，顶层为业务域而非页面：
  - **投资分析**（`key: 'invest'`，`requiresAdmin: false`，`subTitle: '组合分析'`）：通过 `sections` 分为「组合分析」（产品总览 | 持仓分析 | 交易分析，`contextMode: 'portfolio-range'`）与「台账报表」（`key: 'ledger-reports'`，默认 SQL 台账挂载容器，无已发布台账时自动隐藏）；SQL 台账还可按 `parentMenuKey: 'portfolio-analysis'` 挂载至「组合分析」。动态菜单由 `mergeUnifiedMenus` 按 `groupKey` / `parentMenuKey` / `sortOrder` 合并，绝不修改 `MENU_REGISTRY`。
  - **系统管理**（`key: 'system'`，`requiresAdmin: true`，`contextMode: 'none'`）：通过 `sections` 并列两个二级业务域（`children` 保持扁平全量用于路由与路径反查）：
    - **基础配置**：指标库管理 | 系统模板管理 | 数据字典管理 | 台账报表管理；
    - **权限与审计**：用户与组合授权 | 操作审计日志。
- 分组显隐一律走 `getVisibleMenuGroups(isAdmin)`（`NavDrawer` 已内置）：`requiresAdmin: true` 的分组对普通用户整体隐藏，严禁在组件内手写角色判断散落各处。
- 路由守卫（`router/index.ts`）：`to.meta.requiresAdmin === true && !authStore.isAdmin` 时调用 `ElMessage.warning('权限不足，仅管理员可访问')` 并返回 `{ path: '/portfolio/overview' }` 平滑回退，**绝不跳转孤立 403 报错死页**。
- HTTP 拦截器（`core/http.ts`）：响应 `403` / `FORBIDDEN` 统一弹出“权限不足”轻提示并保持当前页面不崩溃，与路由守卫共同构成无死页权限闭环。
- `stores/auth.ts` 的 `isAdmin` 计算属性（`roleCode === 'ADMIN'`）是唯一角色事实来源；`AppShell` 据此切换右上角平台日为管理员可编辑 / 普通用户只读文本。

### 3.2 `stores/dict.ts` 渲染层翻译规范

- 登录进入主框架后 `AppShell` 调用 `dictStore.ensureLoaded()` 一次拉取 `GET /api/meta/dicts`（全量启用字典）；管理端「数据字典管理」任意写操作成功后必须 `await dictStore.reload()`，翻译即刻生效，无需刷新浏览器。
- 翻译只作用于**展示层**：表格单元格、图表标签、CSV 导出文本。筛选参数、图表点击联动、传给后端的参数**必须继续使用原始码值（rawCode）**，严禁把中文标签回传后端。
- 空值统一展示 `--`，未命中字典优雅回退原始码值（`translateWithIndex` 纯函数保证）。
- `components/MetricDataTable.vue` 保持零 Store 耦合：经可选 prop `formatDict?: DictTranslate` 由页面层传入 `dictStore.translateDict`；指标 `MetricDefDto.dictType` 命中时自动翻译单元格与 CSV 列。
- 图表展示名翻译经 `labelFor` 参数注入（如 `buildPieOption(slices, selected, labelFor)`），点击联动须用“展示名 → rawCode”反查映射回查原始码值后再传参。
- 管理端（指标/模板/字典）写操作成功后分别调用 `metricStore.invalidateAll()` / `metricStore.invalidateModule(moduleKey)` / `dictStore.reload()`，保证切回投研页即时生效。

### 3.3 统一动态菜单与台账报表切片规范

- 登录进入主框架或路由守卫进入受保护路由时，`stores/navigation.ts` 调用 `ensureLoaded()` 拉取 `GET /api/reports/menus` 一次（幂等）；仅返回 `PUBLISHED` 状态台账的统一菜单定义（与原生菜单属性同构：`menuCode / menuName / menuType / groupKey / parentMenuKey / routePath / contextMode / permissionCode / sortOrder / reportCode / dateMode / filters`）。
- `NavDrawer.vue`、`SubMenuTabs.vue`、`ContextBar.vue` 必须统一消费 `navigationStore.menuGroups` 与 `navigationStore.findMenu(path)`，严禁为 SQL 台账写特例渲染；动态路由 `/reports/:reportCode` 的 `contextMode` 为 `portfolio-date`，只读消费 `stores/context.ts` 的 `selectedPortIds` 与 `dateRange`（截面日取 `endDate`，区间取 `startDate ~ endDate`）。
- 管理端发布、下线、回滚成功后必须 `await navigationStore.reloadDynamicMenus()` 热刷新导航；退出登录时 `navigationStore.reset()`。
- `features/report/` 通用台账视图：`ReportFilterBar.vue` 按菜单 `filters` 元数据渲染文本/字典下拉/布尔筛选；`TabularDataTable.vue` 纯展示（`formatDict` 由页面传入，保持零 Store 耦合，空值显示 `--`，数值列右对齐）；`LedgerReportView.vue` 监听 `route.params.reportCode` 变化时必须先重置筛选与页码、递增 `requestSeq` 再拉取，杜绝快速切换旧响应覆盖新台账；查询走 `POST /api/reports/{reportCode}/query`，全量导出复用 `core/fileDownload.ts` 的 `downloadBlobPostFile`（POST JSON，400/403/429 轻提示不下载损坏文件）。
- 管理端「台账报表管理」（`features/admin/AdminReportPage.vue`）复用 `reportTypes.ts` / `reportApi.ts` 强类型契约；`reportColumnSync.ts` 的 `mergeColumnsFromDryRun` 仅纯函数处理列配置同步（保留已有中文表头/字典/显隐，追加新列并清理残留列）；`ReportEditorDrawer.vue` 通过 Task 1 试运行接口获取 LIMIT 5 预览与推演列；`ReportVersionModal.vue` 展示不可变发布快照并支持一键回滚。
- **配置同步 UI**：`AdminReportPage.vue` 顶部「导出选中配置」调用 `/api/admin/reports/sync/export` 下载 `report-configs-YYYYMMDD-HHmmss.json`；「导入同步配置」打开 `ReportSyncImportModal.vue`：先本地 JSON 解析与顶层结构守卫，再调用 `/sync/preview` 无副作用预检；左侧按 `NEW` / `CHANGED` / `UNCHANGED` / `INVALID` 展示勾选列表（`NEW`/`CHANGED` 默认勾选，`UNCHANGED` 默认不勾，`INVALID` 置顶锁定禁选并展示原因）；右侧通过 `reportDiffHelper.ts` 的 LCS 行级 SQL 差异（`ADDED` / `REMOVED` / `SAME`）与配置字段差异表展示；点击「导入选中项至草稿」调用 `/sync/apply` 仅写入工作草稿并清空试运行摘要，绝不直接覆盖线上发布版本，导入后须在目标环境试运行验证再发布。

## 4. 命名与契约约定

- 路径：`/<groupKey>/<itemKey>`，投资分析静态页为 `/portfolio/overview`、`/portfolio/holding`、`/portfolio/trade`，动态台账统一为 `/reports/:reportCode`；系统管理为 `/admin/metrics`、`/admin/templates`、`/admin/dicts`、`/admin/reports`、`/admin/users`、`/admin/audit-logs`（路由 meta 自动携带 `requiresAdmin: true`）。
- `MainMenuGroup.order` 升序展示；最小 `order` 且 `children` 非空的组的首个子菜单即默认首页，新增主菜单不得挤占现有 `order`。
- `item.key` 与 `features/<slice>/` 目录名保持一致（小写连字符）且**全局唯一**；当后续扩展多个主菜单出现同名功能时，必须带域前缀区分（如 `risk-overview`、`attribution-summary`）。
- `ContextMode`：当前 `portfolio` 三个子菜单统一使用 `'portfolio-range'`（通用多选产品 + 时间段）；`'portfolio-date'`（组合 + 单日）仅作历史类型保留、新模块不推荐使用；`'none'`（整栏隐藏）；无需组合/日期的新模块统一选 `'none'`。

## 5. 标准操作流程

### 5.1 新增子菜单（同一主菜单下）

1. 在 `frontend/src/core/navigation.ts` 追加子菜单项：

```ts
{
  key: 'attribution',
  label: '绩效归因',
  path: '/portfolio/attribution',
  contextMode: 'portfolio-range',
}
```

2. 在 `frontend/src/router/index.ts` 的 `MENU_COMPONENTS` 中**强制使用懒加载函数**登记页面（严禁静态 `import`，防止主包膨胀）：

```ts
const MENU_COMPONENTS: Record<string, () => Promise<{ default: Component }>> = {
  overview: () => import('@/features/overview/OverviewPage.vue'),
  holding: () => import('@/features/holding/HoldingPage.vue'),
  trade: () => import('@/features/trade/TradePage.vue'),
  attribution: () => import('@/features/attribution/AttributionPage.vue'),
};
```

3. 新建 `frontend/src/features/attribution/`，包含 `AttributionPage.vue`、`api.ts`、`types.ts`、纯计算 `*Calc.ts`、`__tests__/*.spec.ts`。`eslint.config.js` 自动发现该目录并施加 `FE-02` 隔离，无需修改配置。
4. 侧栏、顶部悬浮菜单、已打开页面标签栏、`ContextBar` 与路由 `meta` 自动生效，禁止改动四个布局组件。

### 5.2 新增主菜单

1. 在 `MENU_REGISTRY` 追加 `MainMenuGroup`（`key` 唯一、`label`、`subTitle`、`order` 大于现有组、`requiresAdmin`（管理分组为 true）、`children` 非空）。
2. 为每个子菜单重复 5.1 第 2～3 步；默认首页保持不变。
3. 仅当新模块需要新的上下文控件时，才扩展 `ContextMode` 与 `ContextBar.vue`，并补充对应单测。

### 5.3 新增业务切片内部约定

- 页面只做交互编排与组件组合；复杂纯计算抽取到 `*Calc.ts` 并配单测。
- API 统一通过 `@/core/http` 发起，声明完整 TypeScript 入参/出参类型（严禁 `any`）。
- 切片内不得 import 其他 `features/<B>`，共享能力下沉到 `core/` 或 `stores/`。
- 通用展示组件：跨模块表格统一复用 `components/MetricDataTable.vue`（纯展示，禁止 import `features/*`/`stores/*`/`axios`，分页与 CSV 导出通过 `update:page` / `update:size` / `exportCsv` 事件外抛）；趋势图统一复用 `components/MetricTrendPanel.vue`（单产品按 `formatType` 分组，多产品按 `groupTrendsByMetric` 一指标一图，各序列对齐统一 `dates` 日期轴）。
- 指标模板范式（「组合分析」三子菜单通用）：「产品总览 / 持仓分析 / 交易分析」统一经 `stores/metric.ts` 按 `moduleKey` 分桶加载指标目录与模板（`ensureLoaded(moduleKey)` 幂等），并复用 `components/MetricTemplateBar.vue`（模板下拉 + 弹窗入口）与 `components/MetricTemplateModal.vue`（个人模板 CRUD / 另存 / 设默认，走势勾选框仅在指标 `trendCapable` 时出现）。粒度白名单：`overview -> {PORTFOLIO}`、`holding -> {HOLDING, ASSET}`、`trade -> {TRADE, ASSET}`；后粒度指标（如 `dwd_ast_info` 的证券属性）可在多模块间零重复授权复用。
- 明细行映射约定：切片私有行 DTO 需适配 `MetricDataTable` 的通用 `MetricTableRow`（`portId / portName / bizDate / secId? / secName? / items`），日期列映射保持原始口径（如交易明细将 `tranDate` 映射为 `bizDate` 展示）。
- **全量导出规范（Phase 4B 起）**：严禁在前端拼接当前页 CSV 死代码；总览/持仓全量资产/交易资产明细的「全量导出」按钮统一调用 `core/fileDownload.ts` 的 `downloadBlobFile` 携带 Bearer Token 下载后端流式接口（`/api/analytics/overview/export`、`/api/analytics/holding/full-assets/export`、`/api/analytics/trade/records/export`）。导出中按钮通过 `MetricDataTable` 的 `exportLoading` 置 `loading` 防连点；`400`（超过 50,000 行上限）/`403`（权限不足）/`429`（并发限流统一提示“当前导出任务较多，请稍后再试”）必须读取 JSON 错误信息轻提示，严禁下载损坏文件。
- **操作审计日志页**：`/admin/audit-logs` 仅只读分页查询（时间、操作人、动作分类、仅看慢查询 ≥3s、仅看失败），耗时 `durationMs` 达 3000ms 醒目标记、失败状态可悬浮查看 `errorSummary`；页面不得出现修改或删除入口，纯展示规范收口到 `features/admin/userAuthGuard.ts`。
- **台账报表管理页**（`/admin/reports`）：列表展示草稿/已发布/已下线状态、当前发布版本号与挂载位置，多选用于「导出选中配置」；编辑抽屉包含基础与菜单挂载、CK 表/列只读参考、受控 SQL 编排与试运行 LIMIT 5 预览、一键同步列配置与筛选配置；历史版本弹窗支持回滚；发布/下线/回滚成功后必须调用 `navigationStore.reloadDynamicMenus()`。
- 平台日由 `AppShell.vue` 顶栏右上角选择器调用 `context.updatePlatformDate` 持久化，变更后自动重置默认 `dateRange` 并重拉组合；页面不得自行修改平台日。

## 6. 布局与视觉约定

- 顶栏 48px：左侧 `风险绩效分析系统 | 主菜单组`（顶部模式，中间留白供后续扩展），右侧 `平台日 | 侧栏/顶栏切换 | 当前用户 | 退出`；不显示面包屑。平台日按角色显隐：`ADMIN` 渲染日期选择器（可修改平台日），普通 `USER` 仅渲染只读文本。
- 左侧常驻导航 200px，正文与上下文栏、标签栏左对齐为 16px 间距；顶部模式悬浮主菜单向下展开下拉，点击子菜单后自动收起。
- 上下文栏提供通用多选产品下拉（搜索、`collapse-tags`、上限 20）与带快捷区间（当日 / 近7日 / 近1月 / 近3月 / 今年以来）的时间段选择器。
- 标签栏只显示已打开页面，支持右键「关闭其他 / 关闭左侧 / 关闭右侧」；切页不得重置 `stores/context.ts` 的 `selectedPortIds`、`dateRange` 与 `platformDate`。

## 7. 交付前检查

交付前必须执行并确保全部通过：

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build
cd .. && ./scripts/arch-check.sh      # Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```