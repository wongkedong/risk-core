# Phase 3A Spec Overview：通用多产品/时间段/平台日底座与产品总览表格重构

## 1. 背景与目标

本阶段承接 **Phase 2C（通用指标库与模板底座）**，将工作台从“单产品单日卡片快照”升级为支持**多产品横向对比 + 时间段纵向复盘**的投研终端底座，并完成「产品总览（`overview`）」的统一表格化与零干扰图表切换重构，为后续 Phase 3B 批量接入生产级收益/风险/资产配置宽表打好承载基础。

Phase 3A 核心目标：
1. **全局上下文解耦**：将 `stores/context.ts` 与 `ContextBar.vue` 升级为全站通用的**多选产品（`selectedPortIds`）+ 时间段（`dateRange`）**参数源；切页、切模板、切表格/图表视图时严禁重置全局筛选，各子页面/组件仅只读消费。
2. **顶栏右上角平台日切换**：在 `AppShell.vue` 右上角提供平台日选择器，调用 `PUT /api/meta/platform-date` 持久化写回 MySQL `sys_config.platform_date`（后端预留 `ADMIN` 角色拦截钩子，本阶段先对登录态放行便于联调）。
3. **后端批量鉴权与多组合区间查数**：`PortfolioAccessPolicy` 扩展批量校验（单次上限 20 组合）；`analytics/overview` 直接演进为分页记录接口 `/records`（含按需查表与纯静态基本信息去重）与多组合趋势接口 `/trends`（上限 366 天）。
4. **通用动态表格与零干扰图表切换**：沉淀跨模块通用纯展示组件 `MetricDataTable.vue`，升级 `MetricTrendPanel.vue` 支持多产品“一指标一图”对比；重构 `OverviewPage.vue` 统一使用高密度表格，并在模板栏右侧提供 `数据表格 | 趋势图表` 轻量切换。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 3A，AI 编程工具**严禁**提前实现：
- **严禁接入 Phase 3B 生产宽表**：本阶段不新增 `tag_ptl_perform_daily`、`tag_ptl_risk_daily`、`tag_ptl_fin_daily`、`tag_ptl_asset_allt` 查询与指标种子。
- **严禁做管理员角色与按钮权限管理界面**：平台日修改仅在后端预留 `ADMIN` 校验钩子，暂不做角色管理或前端按钮隐藏。
- **严禁在 `OverviewPage.vue` 保留单日卡片视图**：产品总览统一使用 `MetricDataTable.vue` 高密度表格展示（删除旧 `MetricSectionGrid.vue` 在总览页的引用，组件本身可保留供其他页面按需复用）。
- **严禁大改 `holding` 与 `trade` 后端接口**：本阶段仅对 `HoldingPage.vue` 与 `TradePage.vue` 做只读消费全局多选上下文的无回归兼容。

---

## 3. 整体架构与数据流

### 3.1 全局参数“只读消费、禁止逆向篡改”数据流

```text
AppShell.vue (右上角平台日切换 -> PUT /api/meta/platform-date -> 重置默认 dateRange)
      │
      ▼
ContextBar.vue (通用多选产品 selectedPortIds + 通用时间段 dateRange)
      │  [单一事实来源：stores/context.ts]
      ├──────────────────────────────────────────┬──────────────────────────┐
      ▼                                          ▼                          ▼
OverviewPage.vue                           HoldingPage.vue            TradePage.vue
(全量消费 selectedPortIds + dateRange)     (只读消费 portIds[0]        (只读消费 portIds[0]
 ├─ 数据表格：MetricDataTable.vue            与 dateRange[1]，           与 dateRange，
 └─ 趋势图表：MetricTrendPanel.vue           严禁反向改写 context)       严禁反向改写 context)
```

### 3.2 后端演进契约总览

| 路径 | 方法 | 职责与硬护栏 |
| :--- | :--- | :--- |
| `/api/meta/platform-date` | `PUT` | 持久化更新 MySQL `sys_config.platform_date` 并失效组合缓存；入口预留 `assertPlatformDateWritable()` 钩子 |
| `/api/analytics/overview/records` | `GET` | 替代旧 `/summary`；入参 `portIds`（1~20 个）、`startDate`、`endDate`（跨度 $\le 366$ 天）、`templateId`、`page`、`size`（1~200）；返回 `Result<PageResult<OverviewMetricRow>>` |
| `/api/analytics/overview/trends` | `GET` | 演进为多组合入参 `portIds`（1~20 个）、`startDate`、`endDate`（跨度 $\le 366$ 天）、`templateId`；返回 `Result<OverviewTrendDto>`（含对齐日期轴与多组合序列） |

---

## 4. 跨 Task 共享契约

### 4.1 后端强类型 DTO（严禁 `Map<String, Object>` 与浮点）

```java
// 单行多指标记录（供 /records 分页返回）
public record OverviewMetricRow(
    String portId,
    String portName,
    LocalDate bizDate, // 纯 BASE_INFO 模板时为 null
    List<MetricValueItem> items
) {}

// 多组合多指标趋势单条序列（供 /trends 返回）
public record PortfolioMetricTrendSeries(
    String portId,
    String portName,
    String metricCode,
    List<BigDecimal> values
) {}
```

### 4.2 多产品与单产品走势图画法规则

- **单产品（`selectedPortIds.length === 1`）**：沿用按 `formatType` 自动分组（同量纲叠加在一张子图卡片内），未选中类别不渲染空卡片。
- **多产品（`selectedPortIds.length > 1`）**：按**每个趋势指标独立一张子图卡片**渲染，卡片内每条折线代表一个产品（图例为 `portName`），彻底避免多产品 × 多指标混杂。

---

## 5. 全局不变量与防回归红线

1. **筛选状态零污染**：切换 `SubMenuTabs` 页签、切换指标模板、切换 `数据表格 | 趋势图表` 视图时，`stores/context.ts` 中的 `selectedPortIds` 与 `dateRange` 必须完全保持不变。
2. **按需请求与按需查表**：
   - 仅勾选 `BASE_INFO` 模板查 `/records` 时，后端严禁触发 `OverviewCkMapper` 查询 `dwd_val_summary`，且每个组合仅返回 1 行（`bizDate = null`），前端自动隐藏“统计日期”列。
   - 用户停留在 `数据表格` 视图或模板无趋势指标时，前端严禁发起 `/trends` 请求。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_3a_01_TASK1_BACKEND_CONTEXT_AND_PLATFORM_DATE.md` | `PortfolioAccessPolicy.assertCanAccessAll` 批量鉴权（上限 20）、`PUT /api/meta/platform-date` 权限钩子预留与单测 | Phase 2C 完成 |
| Task 2 | `phase_3a_02_TASK2_BACKEND_OVERVIEW_MULTI_QUERY.md` | `analytics/overview` 直接演进为多组合分页 `/records`（纯静态去重 + 按需查表）与多组合 `/trends` + 单测 | Task 1 |
| Task 3 | `phase_3a_03_TASK3_FRONTEND_GLOBAL_CONTEXT_AND_TABLE_KIT.md` | 升级 `stores/context.ts`、`AppShell.vue`（右上角平台日）、`ContextBar.vue`（多选产品 + 时间段）、`core/navigation.ts`；新增 `MetricDataTable.vue` 并升级 `MetricTrendPanel.vue` | Task 2 |
| Task 4 | `phase_3a_04_TASK4_OVERVIEW_TABLE_VIEW_AND_COMPAT.md` | 重构 `OverviewPage.vue`（统一表格 + `数据表格 \| 趋势图表` 切换）；无回归兼容 `HoldingPage.vue` / `TradePage.vue`；更新 `frontend-dev-guide.md` 与全栈验收 | Task 3 |