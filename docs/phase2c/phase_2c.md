# Phase 2C Spec Overview：通用指标库与模板底座（含产品总览首批接入）

## 1. 背景与目标

本阶段承接 **Phase 2B（声明式二级导航底座与前端界面优化）**，在进入 Phase 3A 大规模扩充生产指标之前，先建设一套**跨子菜单可复用的指标库与业务模板底座**，并以「产品总览（`overview`）」作为首个接入方跑通全栈闭环。

Phase 2C 核心目标：
1. 在 MySQL `risk_mvp` 新增 4 张极简元数据与模板表（`meta_metric`、`meta_module_metric`、`user_metric_template`、`user_metric_template_default`），**只存指标语义与用户偏好，绝不存动态 SQL 或公式表达式**。
2. 在后端稳态底座层新增 `com.risk.platform.metric`，提供完全模块无关（`moduleKey` 驱动）的指标目录查询与模板管理接口（`SYSTEM` 系统预置只读 + `PRIVATE` 个人增删改 + 另存为副本 + 设个人默认）。
3. 将 `com.risk.analytics.overview` 直接演进为模板驱动契约（不保留旧 Demo 死代码）：按模板所需 `source_group` **按需查表**（如仅看基本信息时跳过 `dwd_val_summary`），并支持对 `trend_capable = 1` 的数值指标输出多序列区间走势。
4. 在前端落地 `stores/metric.ts`（按 `moduleKey` 分桶）与 4 个零业务耦合纯展示组件（`MetricTemplateBar`、`MetricTemplateModal`、`MetricSectionGrid`、`MetricTrendPanel`），同步将 `router/index.ts` 改为路由懒加载，并完成「产品总览」重构。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 2C，AI 编程工具**严禁**提前实现：
- **严禁做动态 SQL 拼装引擎**：所有 ClickHouse 查询必须继续使用原生 MyBatis 静态白名单 XML，受 `CkMapperLintTest` 约束。
- **严禁做“指标库管理员后台 CRUD 页面”**：`meta_metric` 与 `meta_module_metric` 前台只读，仅通过 SQL 脚本维护。
- **严禁接入 Phase 3A 生产宽表**：本阶段 `overview` 仅使用已打通的 `BASE_INFO`（`dwd_ptl_info`）与 `VAL_SUMMARY`（`dwd_val_summary`），不查 `tag_ptl_perform_daily`、`tag_ptl_risk_daily`、`tag_ptl_fin_daily`、`tag_ptl_asset_allt`。
- **严禁改造 `holding` 与 `trade` 页面**：其他子菜单的模板接入顺延至各自 Phase，本阶段只做通用底座 + `overview` 接入。
- **严禁引入拖拽排序第三方库**：模板字段排序仅使用上移/下移按钮。

---

## 3. 整体架构与数据流

### 3.1 后端落位（严格符合 `analytics -> platform -> common`）

```text
com.risk
├── platform
│   └── metric                    # [新增稳态底座] 模块无关的指标目录、模板管理与共享协议 DTO
│       ├── controller/           # MetricPlatformController (/api/platform/metrics/**)
│       ├── service/              # MetricCatalogService / MetricTemplateService
│       ├── mapper/mysql/         # MetricMetadataMapper / MetricTemplateMapper
│       ├── entity/               # 数据库行实体
│       └── dto/                  # MetricDefDto / MetricTemplateDto / MetricValueItem / MetricTrendSeries
└── analytics
    └── overview                  # [直接演进] 依赖 platform.metric 解析模板 -> 按需查 CK/Meta -> 返回强类型列表
```

### 3.2 前端落位（严格符合 `features -> components/stores -> core`）

```text
frontend/src/
├── core/format.ts                # 新增 formatByType(val, formatType, decimalPlaces, unit)
├── stores/metric.ts              # [新增] 按 moduleKey 分桶管理目录与模板状态（唯一发起 /api/platform/metrics/* 请求）
├── components/                   # [新增 4 个跨模块通用纯展示组件，严禁发 HTTP]
│   ├── MetricTemplateBar.vue     # 模板下拉切换 + 「指标库模板」按钮
│   ├── MetricTemplateModal.vue   # 左栏模板管理 + 右栏分组勾选/排序/走势开关
│   ├── MetricSectionGrid.vue     # 按 category 分组渲染指标网格（未选类别不渲染卡片）
│   └── MetricTrendPanel.vue      # 按 format_type 自动量纲隔离的独立 ECharts 子图面板（空趋势整块隐藏）
└── features/overview/            # [重构] 接入上述 4 个通用组件，移除旧 navChartOption.ts
```

---

## 4. 跨 Task 共享契约

### 4.1 枚举与常量约束

- **`format_type`**：`TEXT` | `DATE` | `NAV` | `AMOUNT` | `NUMBER` | `RATIO` | `PERCENT`
- **`scope`**：`SYSTEM`（系统预置，全员可见，不可改删，可另存为副本）| `PRIVATE`（个人私有，仅创建人可见与改删）
- **单模板趋势指标硬上限**：`MAX_TREND_METRICS = 6`（前后端双重校验）
- **单模板展示指标硬下限**：`MIN_VISIBLE_METRICS = 1`

### 4.2 跨模块强类型查数协议（零 `Map<String, Object>`、零浮点）

```java
// 标量快照单条指标值
public record MetricValueItem(
    String metricCode,
    BigDecimal numericValue,
    String textValue
) {}

// 区间走势单条指标序列
public record MetricTrendSeries(
    String metricCode,
    List<BigDecimal> values
) {}
```

### 4.3 `overview` 直接演进后的接口契约

1. **`GET /api/analytics/overview/summary?portId={portId}&bizDate={yyyy-MM-dd}&templateId={可选}`**
   - `templateId` 为空时，自动解析当前用户在 `overview` 模块的默认模板。
   - 返回 `Result<OverviewSnapshotDto>`，包含 `portId`、`bizDate`、`templateId`、`items: List<MetricValueItem>`。
2. **`GET /api/analytics/overview/trends?portId={portId}&startDate={yyyy-MM-dd}&endDate={yyyy-MM-dd}&templateId={可选}`**（替代旧 `/nav-series`）
   - 若模板 `trendMetricCodes` 为空，直接返回 `dates: []`、`series: []` 且不查 CK。
   - 返回 `Result<OverviewTrendDto>`，包含 `portId`、`startDate`、`endDate`、`templateId`、`dates: List<LocalDate>`、`series: List<MetricTrendSeries>`。

---

## 5. 全局不变量与防回归红线

1. **零空卡片原则**：前端 `MetricSectionGrid` 对未选中任何字段的 `category` 不渲染卡片；`MetricTrendPanel` 对未选中任何趋势指标的 `format_type` 不渲染子图卡片；`trendMetricCodes` 为空时整块隐藏趋势面板且不发 `/trends` 请求。
2. **能力位隔离**：只有 `trend_capable = 1` 的指标允许加入 `trendMetricCodes`，后端校验不通过返回 HTTP 400 `BAD_REQUEST`。
3. **权限隔离**：任何用户修改/删除 `SYSTEM` 模板或他人 `PRIVATE` 模板，后端统一返回 HTTP 403 `FORBIDDEN`。
4. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_2c_01_TASK1_METRIC_PLATFORM_API.md` | MySQL 4 表 DDL/迁移脚本 + `overview` 首批指标与 3 套 `SYSTEM` 模板种子 + `platform/metric` 全套接口与单测 | Phase 2B 完成 |
| Task 2 | `phase_2c_02_TASK2_OVERVIEW_TEMPLATE_QUERY.md` | `analytics/overview` 直接演进为模板驱动按需查表 `/summary` 与多序列 `/trends`（移除旧 `/nav-series`）+ 单测 | Task 1 |
| Task 3 | `phase_2c_03_TASK3_FRONTEND_METRIC_KIT.md` | `core/format.ts` 通用分发、`stores/metric.ts`、4 个通用纯展示组件、`router/index.ts` 懒加载改造 + Vitest 单测 | Task 2 |
| Task 4 | `phase_2c_04_TASK4_OVERVIEW_INTEGRATION.md` | `features/overview/` 接入通用模板组件重构 + 全栈 `arch-check` 与端到端联调验收 | Task 3 |