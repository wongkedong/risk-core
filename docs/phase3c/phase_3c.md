# Phase 3C Spec Overview：多粒度指标底座与持仓分析（资产配置 + 全量资产）

## 1. 背景与目标

本阶段承接 **Phase 3B（层级 2 受控元数据列投影引擎与产品总览生产级扩充）**，正式启动「持仓分析（`holding`）」子菜单的生产级升级。持仓分析统一收敛在单个子菜单内，通过页内卡片 Tab 承接 4 个业务视角，并拆分为 **Phase 3C（底座 + 卡片 a/b）** 与 **Phase 3D（卡片 c/d）** 两步交付。

Phase 3C 核心目标：
1. **多粒度指标底座升级**：在 `meta_metric` 引入 `entity_grain`（`PORTFOLIO` / `HOLDING` / `ASSET`）与模块粒度准入校验，扩展 `RegisteredCkTable` 与 `CkMetricProjector` 支持持仓事实表（`vw_tag_val_pt_detail`）与证券拉链维表（`dwd_ast_info`）的两步内存拼装（严禁 CK 大表 `JOIN`）。
2. **四态穿透引擎**：落地强类型枚举 `PenetrationMode`，基于 `PENETRATE_TYPE` 码值组合精确覆盖“穿透前 → 仅自主穿透 → 仅委外穿透 → 全穿透”四种口径，由持仓页内公共工具栏驱动所有卡片页共享。
3. **卡片 a「资产配置」**：按截止日 `dateRange[1]` 展示多组合汇总资产配置，支持多分类维度切换、**饼图 | 矩形树图（Treemap）** 切换（占比分母为当前穿透口径总全价市值 `SUM(FULL_MV)`），点击图表或分类行联动过滤下方持仓详情表（同步计算**占持仓总市值比**与**占组合净资产比**）。
4. **卡片 b「全量资产」**：按完整区间 `[startDate, endDate]` 展示 `产品 × 日期 × 资产` 三维分页明细表，零改底座复用 `stores/metric.ts`（`moduleKey = 'holding'`）、`MetricTemplateBar`、`MetricTemplateModal` 与 `MetricDataTable`。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 3C，AI 编程工具**严禁**提前实现：
- **严禁实现卡片 c「持仓时序」与卡片 d「持仓变动与交易下钻」**：留待 Phase 3D，本阶段顶部 Tab 仅渲染已上线的 `资产配置 | 全量资产`（零占位 Tab）。
- **严禁做指标库网页版后台 CRUD**：继续使用幂等 SQL 脚本维护 `meta_metric` 与 `meta_module_metric`。
- **严禁在 CK SQL 中使用 `JOIN` 或 `FINAL`**：`vw_tag_val_pt_detail` 与 `dwd_ast_info`、`dwd_val_summary` 必须分开查询并在 Java 内存按 `SEC_ID` / `PORT_ID` 拼装；两张 `CollapsingMergeTree` 表统一过滤 `_sign = 1`。
- **严禁反向篡改全局上下文**：切换穿透模式、切换卡片 Tab、点击图表过滤均严禁修改 `stores/context.ts` 中的 `selectedPortIds` 与 `dateRange`。

---

## 3. 跨 Task 共享契约

### 3.1 四态穿透枚举（`PenetrationMode`）

| 枚举值 | 中文展示名 | `PENETRATE_TYPE IN (...)` |
| :--- | :--- | :--- |
| `DIRECT`（默认） | 穿透前（直投） | `('00', '01', '02')` |
| `SELF_ONLY` | 仅自主穿透 | `('00', '11', '02')` |
| `OUTSOURCED_ONLY` | 仅委外穿透 | `('00', '01', '12')` |
| `FULL` | 全穿透 | `('00', '11', '12')` |

### 3.2 `entity_grain` 数据粒度与模块准入白名单

| `entity_grain` | 对应表 | 适用模块 |
| :--- | :--- | :--- |
| `PORTFOLIO` | `dwd_ptl_info`、`dwd_val_summary`、`tag_ptl_*` | 仅 `overview` |
| `HOLDING` | `vw_tag_val_pt_detail`（过滤 `_sign = 1` 与 `PENETRATE_TYPE`） | 仅 `holding` |
| `ASSET` | `dwd_ast_info`（拉链表：过滤 `START_DATE <= bizDate AND END_DATE >= bizDate AND _sign = 1`） | `holding`（未来 `trade` 可直接复用） |

### 3.3 卡片 a「资产配置」可切换分类维度（`AllocationDimension`）

| 枚举值 | 中文名 | 物理来源表与列名 |
| :--- | :--- | :--- |
| `SEC_TYPE`（默认） | 金融产品大类 | `dwd_ast_info.SEC_TYPE` |
| `SEC_TYPE2` | 金融产品二级分类 | `dwd_ast_info.SEC_TYPE2` |
| `INDUSTRY_SW` | 申万一级行业 | `dwd_ast_info.INDUSTRY_SW` |
| `ACCOUNT_CLASS_TYPE` | 会计分类 | `vw_tag_val_pt_detail.ACCOUNT_CLASS_TYPE` |
| `CURRENCY` | 币种 | `vw_tag_val_pt_detail.CURRENCY` |

- 缺失或空白分类值统一归入 `"未分类"`。
- **占比口径**：
  - 资产配置汇总（饼图/矩形树图/汇总表）：`ratio = categoryFullMv / totalHoldingFullMv`（`BigDecimal`，保留 6 位小数，前端按 `PERCENT` 格式化）。
  - 下方持仓详情表：同时返回 `mvRatio = row.fullMv / totalHoldingFullMv` 与 `navRatio = row.fullMv / portfolioNetAsset`（该组合当日 `dwd_val_summary.NET_ASSET` 为空或 `<= 0` 时返回 `null`，前端展示 `--`）。

---

## 4. 全局不变量与防回归红线

1. **拉链表时间切片准确**：反查 `dwd_ast_info` 时必须携带拉链有效期过滤（单日截面：`START_DATE <= :bizDate AND END_DATE >= :bizDate`；多日区间：`START_DATE <= :maxDate AND END_DATE >= :minDate`，再在 Java 内存按每行 `VALID_DATE` 精确匹配对应区间记录），且均带 `_sign = 1`。
2. **`overview` 零回归**：`meta_metric.entity_grain` 默认回填 `PORTFOLIO`，`MetricDataTable.vue` 新增的可选证券列默认关闭，产品总览行为 100% 不变。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；ECharts 卸载严格 `dispose()`；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_3c_01_TASK1_MULTI_GRAIN_METRIC_ENGINE.md` | `meta_metric` 扩展 `entity_grain`、`holding` 首批指标与 2 套 `SYSTEM` 模板种子、模块粒度校验、`CkMetricProjector` 扩展持仓与 `dwd_ast_info` 拉链投影 | Phase 3B 完成 |
| Task 2 | `phase_3c_02_TASK2_BACKEND_HOLDING_ALLOCATION_AND_FULL_ASSET.md` | `analytics/holding` 落地 `PenetrationMode`、卡片 a（`/allocation` + `/allocation/details` 含占净资产比）与卡片 b（`/full-assets` 模板动态投影）+ 单测 | Task 1 |
| Task 3 | `phase_3c_03_TASK3_FRONTEND_HOLDING_SHELL_AND_ALLOCATION.md` | 重构 `HoldingPage.vue` 极薄容器（共享穿透切换 + 2 Tab）+ 卡片 a `AssetAllocationTab.vue`（多维度 + 饼图/矩形树图切换 + 联动详情表） | Task 2 |
| Task 4 | `phase_3c_04_TASK4_FRONTEND_FULL_ASSET_AND_E2E.md` | `MetricDataTable.vue` 扩展可选证券锚点列 + 卡片 b `FullAssetTab.vue`（复用指标库模板 + CSV 导出）+ 全栈 `arch-check` 验收 | Task 3 |