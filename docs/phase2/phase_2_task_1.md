# Phase 2 - Task 1：前端工程初始化、Core 底座与全栈自动化门禁

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 移除 `frontend/.gitkeep`，使用 `pnpm` 在 `frontend/` 下初始化 Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus + Tailwind CSS + ECharts 工程，并配置 `/api` 开发代理至 `http://localhost:8080`。
2. 落地 `frontend/src/core/` 三件套：`types.ts`、`http.ts`、`format.ts` 及浅色主题基础样式 `styles/base.css`。
3. 配置 ESLint 9（Flat Config）硬拦截规则（`FE-01`~`FE-03`）与 Vitest 单元测试环境（验证 `format.ts`）。
4. 更新根目录 `AGENTS.md`、`.codebuddy/rules/arch.mdc` 补齐前端红线，并扩展 `scripts/arch-check.sh` 与 `scripts/arch-check.ps1` 串联前端类型检查、ESLint、单测与 `.ts/.vue` 行数巡检。

### 不做什么（Out of Scope）
- 不实现登录页、路由守卫、抽屉导航与业务页面（归属 Task 2~4）。
- 不修改 `backend/` 下任何文件。
- 不做深色主题配置。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/.gitkeep` | 删除 | 移除占位文件 |
| `frontend/package.json` | 新增 | `pnpm` 工程依赖与脚本（`dev`, `build`, `typecheck`, `lint`, `test`） |
| `frontend/tsconfig.json` | 新增 | 严格模式 TypeScript 配置（`strict: true`，`@/*` 路径别名） |
| `frontend/vite.config.ts` | 新增 | Vite 配置 + `/api` 代理至 `http://localhost:8080` + Vitest 配置 |
| `frontend/eslint.config.js` | 新增 | ESLint Flat Config（禁止显式 `any`、禁止跨切片 import、禁止组件裸调 `axios`） |
| `frontend/tailwind.config.js` | 新增 | Tailwind 浅色主题基础配置 |
| `frontend/index.html` | 新增 | 页面标题“风险绩效分析系统” |
| `frontend/src/main.ts` | 新增 | 应用最小入口 |
| `frontend/src/App.vue` | 新增 | 最小 `<router-view />` 壳 |
| `frontend/src/styles/base.css` | 新增 | 浅色主题基础变量与表格等宽数字样式（`tabular-nums`） |
| `frontend/src/core/types.ts` | 新增 | `Result<T>`、`PageResult<T>`、`ApiError` |
| `frontend/src/core/http.ts` | 新增 | 唯一 axios 实例、JWT 请求拦截、401 回调钩子、业务错误解包 |
| `frontend/src/core/format.ts` | 新增 | `formatNav`、`formatMoney`、`formatNumber`、`formatRatio`、`formatDate` |
| `frontend/src/core/__tests__/format.spec.ts` | 新增 | 金融格式化与空值 `--` 边界单元测试 |
| `AGENTS.md` | 修改 | 追加前端四层架构与 `FE-01`~`FE-04` 门禁说明（总行数仍控制在 150 行内） |
| `.codebuddy/rules/arch.mdc` | 修改 | 同步包含 `frontend/**/*` 规则范围 |
| `scripts/arch-check.sh` | 修改 | 串联前端 `typecheck`、`lint`、`test` 及 `.ts/.vue` 行数巡检 |
| `scripts/arch-check.ps1` | 修改 | 同上（Windows PowerShell 版） |

---

## 3. 详细技术规格

### 3.1 `frontend/src/core/http.ts` 契约

- 创建唯一 `axios.create({ baseURL: '/api', timeout: 20000 })`。
- 提供 Token 读取与 401 处理注册函数（`configureHttpAuth({ getToken, onUnauthorized })`），避免 `core/http.ts` 反向依赖 `stores/auth.ts` 或 `router`。
- 响应拦截器规则：
  - 若 `response.data?.code === 'OK'`，直接解包返回 `response.data.data`；
  - 若 HTTP 状态码为 `401` 或 `code === 'UNAUTHORIZED'`，触发 `onUnauthorized()` 并 reject `ApiError`；
  - 其他错误统一弹出 Element Plus `ElMessage.error(message)` 并 reject `ApiError`。

### 3.2 `frontend/src/core/format.ts` 确定性函数签名

```ts
export type NumericInput = number | string | null | undefined;
export function formatNav(val: NumericInput): string;     // 4位小数，空值 "--"
export function formatMoney(val: NumericInput): string;   // 千分位2位小数，空值 "--"
export function formatNumber(val: NumericInput, digits?: number): string;
export function formatRatio(val: NumericInput, asPercent?: boolean): string;
export function formatText(val: string | null | undefined): string; // 空值 "--"
```

### 3.3 ESLint 分层拦截规则（`frontend/eslint.config.js`）

- 全局禁止 `@typescript-eslint/no-explicit-any: 'error'`。
- 在 `src/**/*.{ts,vue}`（排除 `src/core/http.ts`）中配置 `no-restricted-imports`，禁止直接 `import 'axios'`。
- 在 `src/features/<slice>/**/*` 中配置 `no-restricted-imports`，禁止导入其他同级切片路径（如 `@/features/overview/**`、`../overview/**`）。

### 3.4 `scripts/arch-check.{sh,ps1}` 扩展规则

1. 先执行 `backend` 检查（保持 Phase 0 逻辑不变）。
2. 检测 `frontend/package.json` 存在后，进入 `frontend/` 依次执行：
   - `pnpm run typecheck`（`vue-tsc --noEmit`）
   - `pnpm run lint`
   - `pnpm run test`（`vitest run`）
3. 遍历 `frontend/src/**/*.{ts,vue}`：>300 行 `[WARN]`，>500 行 `[FAIL]` 并以非 0 退出。

---

## 4. 依赖与防回归约束

- `core/` 目录严禁导入 `stores/`、`components/`、`features/`。
- `scripts/arch-check.{sh,ps1}` 必须继续完整执行后端 `mvn test` 与 Java 行数检查，不得削弱任何 Phase 0/1 门禁。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2-1-1 | `format.spec.ts` 测试正常数值、字符串小数、`null`、`undefined`、`NaN` | 正常值精确格式化，异常/空值全部返回 `"--"` |
| T2-1-2 | 临时在 `src/App.vue` 写 `import axios from 'axios'` 后执行 `pnpm run lint`（验证后还原） | ESLint 立即报错拦截 |
| T2-1-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 全部 0 错误通过 |
| T2-1-4 | 根目录执行 `./scripts/arch-check.sh`（或 `.ps1`） | 前后端全栈门禁通过，退出码为 0 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 安装前端依赖并单独验证前端门禁
cd frontend && pnpm install && pnpm run typecheck && pnpm run lint && pnpm run test

# 2. 根目录执行全栈一键自检（Linux/macOS）
cd .. && ./scripts/arch-check.sh

# Windows PowerShell 验收命令
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```