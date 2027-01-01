# Phase 2B - Task 2：单栏折叠抽屉、高频二级切换条与主框架重构

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 新增 `frontend/src/components/NavDrawer.vue`：260px 单栏折叠抽屉，消费 `MENU_REGISTRY`，支持主菜单展开/收起、子菜单缩进高亮、选中跳转后自动收起抽屉。
2. 新增 `frontend/src/components/SubMenuTabs.vue`：位于顶栏下方的轻量高频二级切换条，自动渲染当前激活主菜单组下的全部子菜单，实现同组合下零抽屉开合的高频切页。
3. 重构 `frontend/src/components/AppShell.vue`：集成顶栏（抽屉触发按钮 + 系统名 + 动态面包屑 `主菜单 / 子菜单` + 用户与退出）、`SubMenuTabs`、`ContextBar` 与 `<router-view />`，零硬编码业务路径。
4. 增强 `frontend/src/components/ContextBar.vue`：读取当前子菜单的 `contextMode`（`'portfolio-date'` / `'portfolio-range'` / `'none'`），按需渲染组合与日期控件（`'none'` 时整栏隐藏）。
5. 微调 `frontend/src/styles/base.css`，统一浅色高密度机构投研终端的间距、细边框与激活态配色（严禁表情符号）。

### 不做什么（Out of Scope）
- 不修改 `features/overview/`、`features/holding/`、`features/trade/` 内部业务代码。
- 不做双栏抽屉、不做未上线主菜单占位、不做深色主题。
- 不修改 `backend/` 或 `deploy/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/components/NavDrawer.vue` | 新增 | 260px 单栏折叠抽屉（主菜单展开/收起 + 子菜单跳转 + 自动关闭） |
| `frontend/src/components/SubMenuTabs.vue` | 新增 | 当前激活主菜单组的高频二级切换条 |
| `frontend/src/components/AppShell.vue` | 修改 | 集成顶栏面包屑、`NavDrawer`、`SubMenuTabs`、`ContextBar` |
| `frontend/src/components/ContextBar.vue` | 修改 | 根据当前子菜单 `contextMode` 按需渲染控件 |
| `frontend/src/styles/base.css` | 修改 | 统一浅色投研风顶栏、二级切换条、抽屉激活态样式变量 |

---

## 3. 详细技术规格

### 3.1 `frontend/src/components/NavDrawer.vue` 规范

- Props：`modelValue: boolean`（控制抽屉显隐）。
- Emits：`update:modelValue`。
- 宽度与行为：`el-drawer`（`direction="ltr"`，`size="260px"`，`close-on-click-modal`、`close-on-press-escape` 均为 `true`）。
- 菜单结构：使用 `el-menu`（单栏垂直折叠，`:default-active="route.path"`，`:default-openeds="openedGroupKeys"`）：
  - 外层 `el-sub-menu` 遍历 `MENU_REGISTRY`（`index` 为 `group.key`，标题为 `group.label`）。
  - 内层 `el-menu-item` 遍历 `group.children`（`index` 为 `item.path`，标题为 `item.label`）。
  - 每次打开抽屉时，自动将当前路由所属 `group.key` 加入展开列表。
  - 点击任意 `el-menu-item` 后执行 `router.push(item.path)` 并立即 `emit('update:modelValue', false)` 自动收起抽屉。

### 3.2 `frontend/src/components/SubMenuTabs.vue` 规范

- 通过 `findMenuByPath(route.path)` 计算当前激活的 `group`。
- 若 `group` 存在且 `group.children.length > 0`，渲染紧凑水平切换条（高度 `40px`，白底 + 底部分隔细线 `#E2E8F0`），按 `group.children` 顺序展示子菜单项：
  - 当前激活项底部 `2px` 主色（`#1D4ED8`）下划线 + 深色加粗文字；
  - 点击切换项执行 `router.push(item.path)`，不重置 `stores/context.ts` 中的组合与日期。

### 3.3 `frontend/src/components/AppShell.vue` 规范

- 顶栏高度 `48px`，纯白背景 + 底部 `1px solid #E2E8F0`：
  - 左侧：抽屉触发图标按钮（`@element-plus/icons-vue` 的 `Menu` 或 `Operation`） + 系统名称“风险绩效分析系统” + 竖线分隔 + 动态面包屑（`currentMenu.group.label / currentMenu.item.label`）。
  - 右侧：当前登录用户名称 + 退出登录按钮。
- 顶栏下方依次挂载 `<SubMenuTabs />` → `<ContextBar />` → 主内容区 `<router-view />`（浅灰底 `#F5F7FA`）。

### 3.4 `frontend/src/components/ContextBar.vue` 规范

- 通过 `findMenuByPath(route.path)?.item.contextMode ?? 'none'` 确定当前模式：
  - `'none'`：整栏不渲染（`v-if="contextMode !== 'none'"`）。
  - `'portfolio-date'`：渲染组合选择器 + 单日选择器（`bizDate`） + 刷新按钮。
  - `'portfolio-range'`：渲染组合选择器 + 日期区间选择器（`dateRange`） + 刷新按钮。

---

## 4. 依赖与防回归约束

- 四个布局组件（`AppShell`、`NavDrawer`、`SubMenuTabs`、`ContextBar`）严禁硬编码业务路径或中文菜单名，全部由 `core/navigation.ts` 驱动。
- 严禁在布局组件中直接 `import axios` 或调用 `features/*/api.ts`（`FE-03`）。
- 单个 `.vue` 文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2B-2-1 | 登录后进入系统 | 默认落入 `/portfolio/overview`，抽屉默认收起，顶栏面包屑显示 `组合分析 / 产品总览` |
| T2B-2-2 | 点击左上角抽屉按钮 | 弹出 260px 单栏折叠抽屉，仅展示已上线的“组合分析”主菜单并默认展开其 3 个子菜单 |
| T2B-2-3 | 在抽屉中点击“持仓分析” | 跳转 `/portfolio/holding`，抽屉自动收起，面包屑更新为 `组合分析 / 持仓分析` |
| T2B-2-4 | 在顶部高频切换条点击“交易分析” | 跳转 `/portfolio/trade`，`ContextBar` 自动切换为组合 + 日期区间模式，已选组合 `selectedPortId` 保持不变 |
| T2B-2-5 | 前端生产构建与全栈门禁 | `pnpm run build` 成功，`scripts/arch-check` 退出码为 0 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 前端类型检查、Lint、单测与生产构建
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build

# 2. 全栈架构自检（Linux/macOS）
cd .. && ./scripts/arch-check.sh

# Windows PowerShell 验收命令
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```