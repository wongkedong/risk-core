# Phase 2B Spec Overview：声明式二级导航底座与前端界面优化

## 1. 背景与目标

本阶段承接 **Phase 2（业务前端工作台与 Nginx 交付闭环）**，是一次短平快的纯前端导航架构与交互升级。目标是把“导航结构、前端切片架构、未来按主菜单域推进的 Phase 节奏”三者彻底对齐，为后续平行扩展新主菜单（如绩效归因、风险监控等）打下零硬编码、零耦合的导航底座。

Phase 2B 核心目标：
1. 在 `frontend/src/core/navigation.ts` 建立**声明式导航注册表（`MENU_REGISTRY`）**，作为“主菜单 → 子菜单 → 层级路由 → 上下文栏模式”的唯一事实来源，仅渲染已上线的真实主菜单。
2. 统一启用按主菜单分组的层级路由规范（`/portfolio/overview`、`/portfolio/holding`、`/portfolio/trade`），彻底移除旧的扁平路径，登录后与根路径 `/` 自动进入第一个可用主菜单的首个子页面。
3. 重构 `AppShell.vue` 与 `ContextBar.vue`，落地 **260px 单栏折叠抽屉（`NavDrawer.vue`）** 与 **同域高频二级切换条（`SubMenuTabs.vue`）**，保持克制的浅色机构投研终端风格（无表情符号）。
4. 将“导航必须走注册表、禁止布局壳硬编码业务路径”的约束同步写入 `AGENTS.md` 与 `.codebuddy/rules/arch.mdc`，保持全栈 `scripts/arch-check` 零回归通过。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 2B，AI 编程工具**严禁**提前实现或越界修改：
- **严禁修改后端代码**：不改动 `backend/` 下任何 Java 代码、XML、配置或测试。
- **严禁修改业务页数据逻辑**：不改动 `features/overview/`、`features/holding/`、`features/trade/` 的 API 调用、DTO 字段与表格/图表业务逻辑。
- **严禁渲染未开发主菜单占位**：不在抽屉中展示“绩效归因（敬请期待）”等禁用态占位菜单。
- **严禁保留旧扁平路由**：不保留 `/overview`、`/holding`、`/trade` 的重定向兼容，全项目统一切换至 `/portfolio/*` 规范。
- **严禁引入深色主题或多余 UI 库**：保持单一浅色主题与现有 Element Plus + Tailwind CSS 技术栈。

---

## 3. 整体架构与数据流

### 3.1 声明式导航数据流

```text
frontend/src/core/navigation.ts (MENU_REGISTRY 单一事实来源)
        │
        ├──▶ frontend/src/router/index.ts        (路由 path、meta、首屏默认重定向)
        ├──▶ frontend/src/components/NavDrawer.vue    (260px 单栏折叠抽屉：主菜单 → 子菜单)
        ├──▶ frontend/src/components/SubMenuTabs.vue  (当前主菜单下的高频二级切换条)
        ├──▶ frontend/src/components/AppShell.vue     (顶栏面包屑：主菜单 / 子菜单)
        └──▶ frontend/src/components/ContextBar.vue   (按 contextMode 按需渲染组合/日期控件)
```

### 3.2 布局分层结构（浅色高密度投研风）

```text
┌─────────────────────────────────────────────────────────────────────────┐
│ [☰ 抽屉按钮]  风险绩效分析系统  │  组合分析 / 产品总览       [用户 | 退出] │  ◀ 顶栏 Header (48px)
├─────────────────────────────────────────────────────────────────────────┤
│  产品总览   │   持仓分析   │   交易分析                                    │  ◀ SubMenuTabs (40px，当前主菜单高频切换)
├─────────────────────────────────────────────────────────────────────────┤
│  [组合选择器]  [业务日 / 日期区间 (按 contextMode 动态显示)]   [刷新]      │  ◀ ContextBar (按需渲染)
├─────────────────────────────────────────────────────────────────────────┤
│                                                                         │
│                       <router-view /> 业务切片内容区                      │
│                                                                         │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 4. 跨 Task 共享契约

### 4.1 导航注册表类型定义（`frontend/src/core/navigation.ts`）

```ts
export type ContextMode = 'portfolio-date' | 'portfolio-range' | 'none';

export interface SubMenuItem {
  key: string;           // 唯一标识，如 'overview'
  label: string;         // 展示名，如 '产品总览'
  path: string;          // 完整层级路径，如 '/portfolio/overview'
  contextMode: ContextMode;
}

export interface MainMenuGroup {
  key: string;           // 主菜单唯一标识，如 'portfolio'
  label: string;         // 主菜单展示名，如 '组合分析'
  order: number;         // 排序权重，升序展示
  children: SubMenuItem[];
}
```

### 4.2 首期注册表唯一真值（`MENU_REGISTRY`）

| 主菜单 `key` | 主菜单 `label` | 子菜单 `key` | 子菜单 `label` | 路由 `path` | `contextMode` |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `portfolio` | 组合分析 | `overview` | 产品总览 | `/portfolio/overview` | `'portfolio-date'` |
| `portfolio` | 组合分析 | `holding` | 持仓分析 | `/portfolio/holding` | `'portfolio-date'` |
| `portfolio` | 组合分析 | `trade` | 交易分析 | `/portfolio/trade` | `'portfolio-range'` |

### 4.3 导航纯查找工具签名

```ts
export function getDefaultHomePath(): string;
export function findMenuByPath(path: string): {
  group: MainMenuGroup;
  item: SubMenuItem;
} | null;
```

---

## 5. 全局不变量与防回归红线

1. **零业务硬编码**：`AppShell.vue`、`NavDrawer.vue`、`SubMenuTabs.vue`、`ContextBar.vue` 严禁硬编码任何具体业务路径字符串（如 `'/portfolio/overview'`）或中文菜单名，所有导航与定位均从 `core/navigation.ts` 派生。
2. **依赖方向守恒**：`core/navigation.ts` 严禁导入 `vue-router`、`stores/`、`components/`、`features/`，保持 `core/` 零业务与零框架视图依赖。
3. **上下文状态不丢失**：通过 `NavDrawer` 或 `SubMenuTabs` 在同域子页面间切换时，`stores/context.ts` 中的 `selectedPortId`、`bizDate`、`dateRange` 必须保持不变。
4. **全栈门禁通过**：每个 Task 交付前必须通过 `./scripts/arch-check.sh`（Windows 下 `powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1`），所有 `.ts`/`.vue` 文件严禁超过 500 行（建议 <= 300 行）。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_2b_01_TASK1_MENU_REGISTRY_AND_ROUTER.md` | 落地 `core/navigation.ts` 与单元测试、统一 `router/index.ts` 为 `/portfolio/*` 规范与动态默认首页、更新 `AGENTS.md` 与 `.codebuddy/rules/arch.mdc` | Phase 2 完成 |
| Task 2 | `phase_2b_02_TASK2_DRAWER_SUBNAV_AND_SHELL_UI.md` | 落地 `NavDrawer.vue`（260px 单栏折叠抽屉）、`SubMenuTabs.vue`（高频二级切换条）、重构 `AppShell.vue` 与 `ContextBar.vue`、浅色投研视觉微调与全栈验收 | Task 1 |