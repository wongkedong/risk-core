# Phase 2 Spec Overview：业务前端工作台与 Nginx 交付闭环

## 1. 背景与目标

本阶段承接 **Phase 0（架构宪法与自动化门禁）** 和 **Phase 1（后端底座与组合分析三域 Demo API）**，在仓库 `frontend/` 目录下构建与后端三层架构镜像对齐的前端工作台，并完成生产态 Nginx 静态托管与反向代理交付。

Phase 2 核心目标：
1. 在 `frontend/` 原地初始化 `pnpm` 工程（Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus + Tailwind CSS + ECharts），并建立 `core / stores / components / features` 四层单向架构。
2. 将前端确定性门禁（`vue-tsc --noEmit` + ESLint 分层红线 + 文件行数巡检）接入根目录 `scripts/arch-check.sh` 与 `scripts/arch-check.ps1`，同步更新 `AGENTS.md` 与 `.codebuddy/rules/arch.mdc`。
3. 实现克制的机构投研终端风格（**仅浅色主题**、无表情符号、抽屉式主导航），落地标准账号密码登录、JWT 路由守卫与全局组合/日期上下文栏。
4. 跑通组合分析 3 个独立业务切片 Demo 页：产品总览（指标卡 + ECharts 净值曲线）、持仓分析（穿透类型探测 + 明细表 + 前端 CSV 导出）、交易分析（日期区间防守 + 后端分页流水表）。
5. 产出 `deploy/nginx/` 交付配置，同时支持 Docker 容器与裸机 Nginx 复用同一份静态托管与 `/api` 反代规则。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 2，AI 编程工具**严禁**提前实现：
- **严禁开发管理端页面**：不做用户管理、组合权限配置、字典管理、平台日在线修改页。
- **严禁实现深色主题**：首期仅支持单一清爽浅色主题，不建主题切换开关与双套色板。
- **严禁前端做复杂金融重算**：不做多维持仓分组聚合、不做买卖统计重算、不做跨组合汇总。
- **严禁修改后端业务代码**：不改动 `backend/` 任何接口路径、DTO 字段或 ArchUnit/SQL Lint 规则。
- **严禁引入重型前端依赖**：不引入微前端框架、富文本编辑器、复杂工作流画布或多余图表库。

---

## 3. 整体架构与分层规范

### 3.1 前端目录拓扑（`frontend/src/`）

```text
frontend/src/
├── main.ts                 # 应用入口（挂载 Pinia / Router / Element Plus / 全局样式）
├── App.vue                 # 根组件（仅 <router-view />）
├── router/
│   └── index.ts            # 路由表与 JWT 全局前置守卫
├── core/                   # [稳态底座层] 零业务依赖
│   ├── types.ts            # Result<T> / PageResult<T> / ApiError 协议类型
│   ├── http.ts             # 唯一 axios 实例、JWT 注入、401 清理跳转、统一错误提示
│   └── format.ts           # 确定性金融格式化（金额、4位净值、百分比、空值 "--"）
├── stores/                 # [全局上下文层]
│   ├── auth.ts             # accessToken、user、login/logout 状态管理
│   └── context.ts          # platformDate、defaultDateRangeDays、portfolios、当前 portId/bizDate/dateRange
├── components/             # [跨页纯展示组件] 严禁直接发业务 HTTP 请求
│   ├── AppShell.vue        # 抽屉式主导航 + 顶部栏 + 内容区骨架
│   ├── ContextBar.vue      # 全局组合选择器 + 日期/区间选择器
│   └── MetricCard.vue      # 机构投研风指标卡片
└── features/               # [业务垂直切片层] 同级切片严禁互相 import
    ├── auth/               # api.ts + types.ts + LoginPage.vue
    ├── overview/           # api.ts + types.ts + navChartOption.ts + OverviewPage.vue
    ├── holding/            # api.ts + types.ts + csvExport.ts + HoldingPage.vue
    └── trade/              # api.ts + types.ts + TradePage.vue
```

### 3.2 前后端接口对齐契约（后端端口 `8080`）

所有接口均通过 `/api` 前缀访问（开发态由 Vite 代理至 `http://localhost:8080`，生产态由 Nginx 反代至 `http://127.0.0.1:8080`或容器内网地址）：

| 前端切片/模块 | 调用后端接口 | 核心响应类型 |
| :--- | :--- | :--- |
| `features/auth` | `POST /api/auth/login`、`GET /api/auth/me` | `Result<LoginResponse>`、`Result<UserPrincipal>` |
| `stores/context` | `GET /api/meta/system-context`、`GET /api/meta/portfolios` | `Result<SystemContextDto>`、`Result<PortfolioItemDto[]>` |
| `features/overview` | `GET /api/analytics/overview/summary`、`GET /api/analytics/overview/nav-series` | `Result<OverviewSummaryDto \| null>`、`Result<NavPointDto[]>` |
| `features/holding` | `GET /api/analytics/holdings/penetrate-types`、`GET /api/analytics/holdings` | `Result<string[]>`、`Result<HoldingItemDto[]>` |
| `features/trade` | `GET /api/analytics/trades` | `Result<PageResult<TradeItemDto>>` |

---

## 4. 跨 Task 共享契约与自动化门禁

### 4.1 前端自动化门禁规则表

| 规则编号 | 规则名称 | 执行载体 | 触发时机 |
| :--- | :--- | :--- | :--- |
| `FE-01` | 强类型零报错（`strict: true`，严禁隐式或显式 `any`） | `vue-tsc --noEmit` + ESLint | `arch-check` |
| `FE-02` | 业务切片零互调（`features/<A>` 严禁 import `features/<B>`） | ESLint `no-restricted-imports` | `arch-check` |
| `FE-03` | HTTP 统一收口（仅 `core/http.ts` 允许 `import axios`，组件严禁直接调用） | ESLint `no-restricted-imports` | `arch-check` |
| `FE-04` | 单文件体积约束（`.ts` / `.vue` 软告警 `300` 行，硬阻断 `500` 行） | `scripts/arch-check.{sh,ps1}` | `arch-check` |

### 4.2 金融数值与空值展示统一约定（`core/format.ts`）

- 后端返回的 `BigDecimal` 序列化为 JSON 数字或字符串，前端统一兼容 `number | string | null | undefined`。
- 空值（`null` / `undefined` / `""` / `NaN`）统一展示为 `--`，严禁出现 `NaN`、`undefined` 或 `0` 误导。
- 单位净值/累计净值固定保留 `4` 位小数；金额与份额默认千分位保留 `2` 位小数；杠杆率/比率保留 `2` 位小数或百分比格式。

---

## 5. 全局不变量与防回归红线

1. **后端门禁零回退**：Phase 2 任何改动都不得破坏 Phase 0/1 的 `mvn test`、`ArchitectureGuardTest` 与 `CkMapperLintTest`。
2. **统一自检命令**：每个 Task 交付前必须执行 `./scripts/arch-check.sh`（Windows 下 `powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1`）且退出码为 `0`。
3. **样式克制原则**：页面中严禁出现 Emoji 表情符号；浅色主题配色统一采用中性灰白背景（`#F5F7FA`）、纯白卡片（`#FFFFFF`）、深蓝灰主色（`#1D4ED8` / `#1E293B`）与细边框（`#E2E8F0`）。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_2_01_TASK1_FRONTEND_BASE_AND_GATES.md` | `frontend/` 初始化、`core/` 三件套、ESLint 分层红线、更新 `AGENTS.md`/`.codebuddy/rules/arch.mdc` 与 `arch-check` | Phase 1 完成 |
| Task 2 | `phase_2_02_TASK2_AUTH_SHELL_CONTEXT.md` | 登录页、JWT 路由守卫、抽屉导航框架 `AppShell`、全局上下文栏 `ContextBar`（对接 `platform_date` 与组合列表） | Task 1 |
| Task 3 | `phase_2_03_TASK3_OVERVIEW_HOLDING_UI.md` | 产品总览切片（指标卡 + ECharts 净值曲线）与持仓分析切片（穿透下拉 + 明细表 + CSV 导出） | Task 2 |
| Task 4 | `phase_2_04_TASK4_TRADE_NGINX_DELIVERY.md` | 交易分析切片（日期区间防守 + 分页流水表）、`deploy/nginx/` 双模式交付配置与 `README.md` | Task 3 |