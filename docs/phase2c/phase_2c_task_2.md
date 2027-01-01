# Phase 2C - Task 2：`analytics/overview` 模板驱动按需查表与多序列走势演进

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 直接演进 `com.risk.analytics.overview`，将 `/api/analytics/overview/summary` 升级为模板驱动的按需查表快照接口，将 `/api/analytics/overview/nav-series` 演进为多指标区间走势接口 `/api/analytics/overview/trends`（移除旧 Demo 死代码）。
2. 在 `OverviewService` 中注入 `MetricTemplateService` 与 `MetaService`（读取已缓存的 `dwd_ptl_info` 组合基本信息），根据模板解析出的 `sourceGroups` **按需查表**：
   - 仅含 `BASE_INFO` 时，**严禁触发 `OverviewCkMapper` 查 `dwd_val_summary`**；
   - 含 `VAL_SUMMARY` 时，按白名单查询 `dwd_val_summary`。
3. 趋势接口 `/trends` 根据模板 `trendMetricCodes` 映射对应数值序列；当 `trendMetricCodes` 为空时直接短路返回空序列，不查 CK。
4. 更新 `AnalyticsSlicesTest.java`，覆盖按需查表（Verify CK Mapper 0 次调用）、空趋势短路、无权组合拦截与多序列映射验证。

### 不做什么（Out of Scope）
- 不引入任何新 CK 宽表（`tag_ptl_perform_daily` 等留待 Phase 3A）。
- 不修改 `analytics/holding`、`analytics/trade` 与 `frontend/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewSnapshotDto.java` | 新增 | 模板快照响应 DTO（`portId`, `bizDate`, `templateId`, `items: List<MetricValueItem>`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewTrendDto.java` | 新增 | 多指标趋势响应 DTO（`portId`, `startDate`, `endDate`, `templateId`, `dates`, `series: List<MetricTrendSeries>`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/ValSummaryRow.java` | 新增 | `dwd_val_summary` 白名单行映射 DTO（替代旧 `OverviewSummaryDto` / `NavPointDto`） |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewMetricMapper.java` | 新增 | 无状态纯映射类：将 `PortfolioItemDto` / `ValSummaryRow` 映射为有序 `MetricValueItem` 与 `MetricTrendSeries` |
| `backend/src/main/java/com/risk/analytics/overview/mapper/ck/OverviewCkMapper.java` | 修改 | 更新返回类型为 `ValSummaryRow`，区间查询补齐 `VAL_SUMMARY` 全部 `trend_capable` 白名单列 |
| `backend/src/main/resources/mapper/ck/overview/OverviewCkMapper.xml` | 修改 | 显式白名单列（含 `NAV`, `LJ_NAV`, `NET_ASSET`, `TOTAL_ASSET`, `TOTAL_LIABILITY`, `SHARES`, `LEVER_RATIO`） |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewService.java` | 修改 | 接入 `MetricTemplateService` + `MetaService` 实现按需查表与短路逻辑 |
| `backend/src/main/java/com/risk/analytics/overview/controller/OverviewController.java` | 修改 | 演进 `/summary` 与 `/trends`（移除旧 `/nav-series`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewSummaryDto.java` | 删除 | 清理旧 Demo DTO |
| `backend/src/main/java/com/risk/analytics/overview/dto/NavPointDto.java` | 删除 | 清理旧 Demo DTO |
| `backend/src/test/java/com/risk/analytics/AnalyticsSlicesTest.java` | 修改 | 更新 `overview` 用例，增加按需查表与空趋势短路验证 |

---

## 3. 详细技术规格

### 3.1 `GET /api/analytics/overview/summary`

- 参数：`portId`（必填）、`bizDate`（必填，`LocalDate`）、`templateId`（可选，`Long`）。
- 执行链路：
  1. `portfolioAccessPolicy.assertReadable(portId)`（满足 `ARCH-05`）。
  2. `ResolvedTemplate tpl = metricTemplateService.resolveTemplate("overview", templateId)`。
  3. 若 `tpl.sourceGroups().contains("BASE_INFO")`，从 `MetaService` 获取该组合的 `PortfolioItemDto`（缓存命中，零额外 CK 负担）。
  4. 若 `tpl.sourceGroups().contains("VAL_SUMMARY")`，调用 `overviewCkMapper.selectSummary(portId, bizDate)`。
  5. 通过 `OverviewMetricMapper.toSnapshotItems(tpl.metricDefs(), portfolio, valRow)` 按模板顺序输出 `List<MetricValueItem>`（缺数时 `numericValue`/`textValue` 均为 `null`）。

### 3.2 `GET /api/analytics/overview/trends`

- 参数：`portId`（必填）、`startDate`（必填）、`endDate`（必填）、`templateId`（可选）。
- 执行链路：
  1. `portfolioAccessPolicy.assertReadable(portId)`；校验 `startDate <= endDate` 且跨度 `<= 1096` 天。
  2. `ResolvedTemplate tpl = metricTemplateService.resolveTemplate("overview", templateId)`。
  3. 若 `tpl.trendMetricDefs().isEmpty()`，直接返回空 `dates` 与空 `series`，**不调用 `OverviewCkMapper`**。
  4. 查询 `overviewCkMapper.selectValSeries(portId, startDate, endDate)`（按 `VALID_DATE ASC`），映射为 `dates` 与 `List<MetricTrendSeries>`。

---

## 4. 依赖与防回归约束

- `analytics/overview` 严禁注入任何 `*.mapper.mysql.*`（只能通过 `MetricTemplateService` 访问元数据，`ARCH-03`）。
- `OverviewCkMapper.xml` 必须通过 `CkMapperLintTest`（禁 `SELECT *`、`FINAL`、`JOIN`）。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2C-2-1 | 使用“产品基本信息”模板调 `/summary` | 返回 9 个 `BASE_INFO` 字段，Mock 验证 `OverviewCkMapper` 调用次数为 `0` |
| T2C-2-2 | 使用“估值规模概览”模板调 `/summary` | 返回 7 个 `VAL_SUMMARY` 字段，`BigDecimal` 精度无损 |
| T2C-2-3 | 使用无趋势字段的模板调 `/trends` | 返回空 `dates` 与空 `series`，Mock 验证 `OverviewCkMapper` 调用次数为 `0` |
| T2C-2-4 | 使用勾选 `["nav","net_asset"]` 的模板调 `/trends` | 返回两条对齐日期轴的 `MetricTrendSeries` |
| T2C-2-5 | 执行 `./scripts/arch-check.sh` | 后端单测、ArchUnit、SQL Lint 全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```