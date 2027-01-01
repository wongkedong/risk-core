# Risk Analytics MVP 架构宪法

> 本文件是 AI 编程工具与所有开发者的常驻架构宪法。修改任何代码前必读；与本文件冲突的实现一律视为违规。

## 1. 技术栈与目录锚点

- 后端：JDK 17 + Spring Boot 3.2.x + Maven + 原生 MyBatis（仅 XML 白名单 SQL）。
- 数据：MySQL 8（仅配置/主数据读写）+ ClickHouse（只读业务分析）。
- 前端：Vue 3 + TypeScript + Vite + pnpm + Pinia + Vue Router + Element Plus + Tailwind CSS + ECharts。
- 目录锚点：
  - `backend/`：后端模块化单体。
  - `frontend/`：前端投研工作台。
  - `deploy/`：本机 MySQL 与 Nginx 交付编排。
  - `docs/`：阶段规格文档与开发规范（`docs/rules/frontend-dev-guide.md`）。
  - `scripts/`：全栈一键自检脚本（`arch-check.sh` / `arch-check.ps1`）。
  - `AGENTS.md` / `.codebuddy/rules/arch.mdc`：架构宪法与 AI 规则薄入口。

## 2. 后端三层单向架构

```text
analytics (业务垂直切片层)
   ↓ 允许调用
platform  (稳态底座层)
   ↓ 允许调用
common    (零依赖原语层)
```

- `common`：仅放 `Result`、`PageResult`、`ErrorCode`、`BizException`、`UserPrincipal` 等原语，严禁依赖 `platform` 或 `analytics`。
- `platform`：`config`、`auth`、`meta`、`compute` 等稳态能力，严禁依赖 `analytics`。
- `analytics`：按域垂直切分（`overview`、`holding`、`trade` 等）；同级 `analytics.<A>` 与 `analytics.<B>` 严禁互相 import/调用。
- 每个业务切片内部仅允许 4 类角色：`controller/`、`service/`（复杂纯计算可拆 `*Calc`）、`mapper/ck/`（配套 `resources/mapper/ck/<domain>/*.xml`）、`dto/`。

## 3. 后端开发红线（禁止清单）

- SQL：严禁 `SELECT *`；严禁 CK `FINAL`；严禁未授权大表 `JOIN`；严禁 `dwd_trn_trade` 明细查询缺少 `LIMIT`（`COUNT(*)` 除外）。
- 数值与契约：金融 DTO 严禁使用 `double`/`float`/`Double`/`Float`，统一 `BigDecimal`；接口层严禁使用 `Map<String, Object>`。
- 依赖与隔离：严禁引入 Redis / Nacos / MQ / MyBatis-Plus 等未批准中间件；`analytics` 严禁依赖任何 `*.mapper.mysql.*`。
- 受控列投影白名单：仅 `com.risk.platform.metric.projector.CkMetricProjector` 允许使用 ClickHouse 只读 `NamedParameterJdbcTemplate` 执行受控列投影；除该类外，后端任何类严禁注入或使用 `JdbcTemplate` / `NamedParameterJdbcTemplate`（由 `ARCH-08` 强制拦截）。
- 权限：严禁绕过 `PortfolioAccessPolicy`，所有组合数据切片入口必须校验组合权限。
- 工程纪律：严禁 `pom.xml` 配置 `skipTests=true`，严禁给架构门禁测试加 `@Disabled`。
- 体积约束：Java 源文件软上限 300 行、硬上限 500 行；Controller 只做参数校验、权限守卫、委派 Service 并包装 `Result<T>`。

## 4. 前端四层单向架构与红线

```text
features  (业务垂直切片：auth / overview / holding / trade / <新增切片>)
   ↓ 允许调用
components / stores  (跨页纯展示组件 / 全局上下文)
   ↓ 允许调用
core      (零业务依赖：types / http / format / navigation)
```

- 视觉与主题：仅浅色主题，严禁深色主题与 Emoji。
- 依赖隔离：`core/` 严禁导入 `vue`、`vue-router`、`pinia`、`stores/*`、`components/*`、`features/*`；`components/` 严禁直接发送 HTTP 请求或导入 `features/*/api.ts`；`features/<A>` 严禁 import 同级 `features/<B>`。
- 数值与存储：金融数值统一经 `core/format.ts` 格式化，空值统一 `--`，严禁业务组件散落 `.toFixed()`；严禁在 `stores/auth.ts` 之外直接读写 `localStorage` / `sessionStorage`。
- 性能与资源：路由页面组件必须通过懒加载 `() => import(...)` 注册；使用 ECharts 的组件必须在 `onUnmounted` 中显式 `dispose()` 并清理 `resize` 监听。
- 防串数铁律：标签栏切页默认**禁用 `keep-alive`**（若未来启用，页面必须在 `onActivated` 中比对 `portId / bizDate / dateRange` 变更并立即重查），严禁残留旧组合数据。

### 前端门禁规则（arch-check 同步执行）

| 编号 | 规则 | 载体 |
| :--- | :--- | :--- |
| `FE-01` | `strict: true`，严禁隐式或显式 `any` | `vue-tsc --noEmit` + ESLint |
| `FE-02` | `features/<A>` 严禁 import `features/<B>` | ESLint `no-restricted-imports` |
| `FE-03` | 仅 `core/http.ts` 允许 `import axios`，组件严禁裸调 HTTP | ESLint `no-restricted-imports` |
| `FE-04` | `.ts` / `.vue` 软上限 300 行、硬上限 500 行 | `scripts/arch-check.{sh,ps1}` |

## 5. 前端声明式导航与子模块扩展规范

> 完整操作步骤与示例见 `docs/rules/frontend-dev-guide.md`。

- `frontend/src/core/navigation.ts` 的 `MENU_REGISTRY` 是导航唯一事实来源，仅登记已上线的真实主菜单，严禁展示未开发占位菜单。
- 布局组件（`AppShell.vue`、`NavDrawer.vue`、`SubMenuTabs.vue`、`ContextBar.vue`）严禁硬编码业务路径或中文菜单名，一律由 `getMenuGroups()`、`findMenuByPath()` 派生。
- 路由统一采用 `/<groupKey>/<itemKey>` 层级规范（首期 `/portfolio/*`），严禁保留旧扁平路径；`/`、已登录访问 `/login` 及未知路径兜底动态取 `getDefaultHomePath()`。
- 新增子菜单流程：`MENU_REGISTRY` 登记 → `router/index.ts` 的 `MENU_COMPONENTS` 注册懒加载组件 → 新建 `features/<slice>/`（跨主菜单同名子功能须带域前缀防冲突）；布局组件与 ESLint 配置零改动。

## 6. 每次交付必跑命令

以下命令为交付前统一验收关卡，未通过禁止声明完成：

```bash
# Linux / macOS
./scripts/arch-check.sh

# Windows PowerShell
powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```