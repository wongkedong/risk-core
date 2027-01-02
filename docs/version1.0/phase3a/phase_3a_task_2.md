# Phase 3A - Task 2：`analytics/overview` 多组合区间分页记录与多组合趋势演进

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 直接演进 `com.risk.analytics.overview`，将旧单组合单日 `/summary` 替换为多组合区间分页记录接口 `GET /api/analytics/overview/records`（移除旧 `/summary` 与 `OverviewSnapshotDto` 死代码）。
2. 实现 `/records` 的**按需查表 + 纯静态去重**：
   - 模板仅包含 `BASE_INFO` 时，**严禁查询 CK `dwd_val_summary`**，按请求 `portIds` 顺序每个组合返回 1 行（`bizDate = null`）并执行内存分页；
   - 模板包含 `VAL_SUMMARY` 时，按 `PORT_ID IN (...) AND VALID_DATE BETWEEN #{startDate} AND #{endDate}` 查询 CK 白名单列并分页，Java 内存拼装 `BASE_INFO` 字段（严禁 SQL `JOIN`）。
3. 将 `GET /api/analytics/overview/trends` 演进为多组合入参 `portIds` + `startDate` + `endDate` + `templateId`，返回对齐日期轴 `dates` 与 `List<PortfolioMetricTrendSeries>`；当模板无趋势指标时直接短路返回空结构，不查 CK。
4. 更新 `AnalyticsSlicesTest.java` 覆盖多组合分页、纯静态去重、按需查表、空趋势短路与边界拦截。

### 不做什么（Out of Scope）
- 不接入 Phase 3B 的 `tag_ptl_perform_daily` / `tag_ptl_risk_daily` 等宽表。
- 不修改 `analytics/holding`、`analytics/trade` 与 `frontend/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewMetricRow.java` | 新增 | 分页单行记录 DTO（`portId`, `portName`, `bizDate`, `items`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/PortfolioMetricTrendSeries.java` | 新增 | 多组合趋势单条序列 DTO（`portId`, `portName`, `metricCode`, `values`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewTrendDto.java` | 修改 | 升级为 `portIds`, `startDate`, `endDate`, `templateId`, `dates`, `series: List<PortfolioMetricTrendSeries>` |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewSnapshotDto.java` | 删除 | 清理旧单日单组合快照 DTO |
| `backend/src/main/java/com/risk/analytics/overview/mapper/ck/OverviewCkMapper.java` | 修改 | 新增多组合区间分页查询（`countValRecords`、`selectValRecordsPage`）与多组合趋势查询（`selectValSeriesBatch`） |
| `backend/src/main/resources/mapper/ck/overview/OverviewCkMapper.xml` | 修改 | 白名单 SQL（`<foreach collection="portIds">`、`ORDER BY VALID_DATE DESC, PORT_ID ASC LIMIT #{size} OFFSET #{offset}`） |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewMetricMapper.java` | 修改 | 适配多组合行映射与按统一日期轴对齐多组合 `PortfolioMetricTrendSeries` |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewService.java` | 修改 | 改用 `assertCanAccessAll(portIds)`、日期跨度 `<= 366` 天防守、按需查表与纯静态去重 |
| `backend/src/main/java/com/risk/analytics/overview/controller/OverviewController.java` | 修改 | 演进为 `GET /api/analytics/overview/records` 与 `GET /api/analytics/overview/trends` |
| `backend/src/test/java/com/risk/analytics/AnalyticsSlicesTest.java` | 修改 | 更新 `overview` 测试，验证纯静态去重、多组合分页、趋势对齐与 366 天/20 组合拦截 |

---

## 3. 详细技术规格

### 3.1 `GET /api/analytics/overview/records`

- 入参：`portIds`（`List<String>`，逗号分隔或重复参数）、`startDate`（`LocalDate`）、`endDate`（`LocalDate`）、`templateId`（可选 `Long`）、`page`（默认 `1`，`>= 1`）、`size`（默认 `50`，`1..200`）。
- 防守校验：
  1. `portfolioAccessPolicy.assertCanAccessAll(portIds)`（自动去重并校验 `1..20`）。
  2. `startDate <= endDate` 且 `ChronoUnit.DAYS.between(startDate, endDate) <= 366`，否则抛 `BAD_REQUEST`。
  3. `page >= 1` 且 `1 <= size <= 200`，否则抛 `BAD_REQUEST`。
- 执行分支：
  - **分支 A（仅 `BASE_INFO`）**：不调用 `OverviewCkMapper`，从 `MetaService` 缓存映射每个 `portId` 为 1 条 `OverviewMetricRow(portId, portName, null, items)`，内存切片返回 `PageResult`。
  - **分支 B（含 `VAL_SUMMARY`）**：调用 `countValRecords` 与 `selectValRecordsPage` 获取分页 `ValSummaryRow`，内存关联 `MetaService` 组合信息拼装 `OverviewMetricRow` 返回 `PageResult`。

### 3.2 `GET /api/analytics/overview/trends`

- 入参：`portIds`、`startDate`、`endDate`、`templateId`（可选）。
- 防守校验同 `/records`（`assertCanAccessAll` + 跨度 `<= 366` 天）。
- 若 `tpl.trendMetricDefs().isEmpty()`，直接返回空 `dates` 与空 `series`，**不调用 `OverviewCkMapper`**。
- 查询 `selectValSeriesBatch(portIds, startDate, endDate)`（按 `VALID_DATE ASC, PORT_ID ASC`），提取全局有序唯一 `dates`，为每个 `(portId, trendMetric)` 对齐生成等长 `values`（缺失日期填 `null`）。

---

## 4. 依赖与防回归约束

- `OverviewCkMapper.xml` 必须 100% 通过 `CkMapperLintTest`（禁 `SELECT *`、`FINAL`、`JOIN`）。
- 严禁出现 `Map<String, Object>` 或 `Double`/`Float`（`ARCH-04`），严禁注入 MySQL Mapper（`ARCH-03`）。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3A-2-1 | 传 3 个组合 + “产品基本信息”模板调 `/records` | 返回 3 行且 `bizDate == null`，Mock 验证 `OverviewCkMapper` 调用 `0` 次 |
| T3A-2-2 | 传 2 个组合 + “估值规模概览”模板调 `/records` | 正常分页返回 `PageResult<OverviewMetricRow>` |
| T3A-2-3 | 传 2 个组合 + 跨度 400 天调 `/records` 或 `/trends` | 抛 `BizException(ErrorCode.BAD_REQUEST)` |
| T3A-2-4 | 传 2 个组合 + 勾选 `["nav"]` 调 `/trends` | 返回 2 条按统一 `dates` 对齐的 `PortfolioMetricTrendSeries` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```