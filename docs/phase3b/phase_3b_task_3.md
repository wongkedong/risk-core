# Phase 3B - Task 3：`analytics/overview` 多宽表并发按需引擎与锚点分页重构

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 重构 `com.risk.analytics.overview`，全面接入 Task 2 的 `CkMetricProjector`，将 `/api/analytics/overview/records` 与 `/api/analytics/overview/trends` 升级为**多宽表并发按需引擎**。
2. 实现**固定优先级锚点两步分页 + Java 内存左连接**：
   - 仅含 `dwd_ptl_info`（纯静态）模板：继续保持按 `PORT_ID` 去重、零 CK 查询短路；
   - 含 1 张或多张日频宽表模板：按 `RegisteredCkTable` 优先级选取命中集合中的首个日频表作为锚点，先查 `total` 与当页 `(portId, bizDate)` 键列表，再按当页命中的 `portIds` 与 `[minDate, maxDate]` 并发调用 `CkMetricProjector` 投影各表勾选列，在 Java 内存中按 `(portId, bizDate)` 左连接拼装，子表缺数项填 `null`（绝不丢行）。
3. 趋势接口 `/trends` 支持跨多张宽表并发拉取趋势指标，并在 Java 内存中按全局有序唯一 `dates` 对齐输出 `List<PortfolioMetricTrendSeries>`。
4. 清理已被 `CkMetricProjector` 取代的旧手写 `OverviewCkMapper.java`、`OverviewCkMapper.xml` 与 `ValSummaryRow.java` 死代码。

### 不做什么（Out of Scope）
- 不修改 `frontend/` 代码（归属 Task 4）。
- 不修改 `analytics/holding` 与 `analytics/trade`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewSourceCoordinator.java` | 新增 | 多宽表并发调度、锚点表选择、两步分页与内存左连接组装 |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewService.java` | 修改 | 委派 `OverviewSourceCoordinator` 完成 `/records` 与 `/trends` |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewMetricMapper.java` | 修改 | 适配静态 `PortfolioItemDto` 与多表 `ProjectedRow` 合并为有序 `MetricValueItem` 及趋势对齐 |
| `backend/src/main/java/com/risk/analytics/overview/mapper/ck/OverviewCkMapper.java` | 删除 | 已被 `CkMetricProjector` 取代，清理死代码 |
| `backend/src/main/resources/mapper/ck/overview/OverviewCkMapper.xml` | 删除 | 同上 |
| `backend/src/main/java/com/risk/analytics/overview/dto/ValSummaryRow.java` | 删除 | 同上 |
| `backend/src/test/java/com/risk/analytics/AnalyticsSlicesTest.java` | 修改 | 更新 `overview` 测试，覆盖多宽表并发、无估值列自动换锚点、子表缺数降级 `null` 与跨表趋势对齐 |

---

## 3. 详细技术规格

### 3.1 `OverviewSourceCoordinator` 并发与锚点分页规则

- 使用受控固定线程池（或复用平台轻量异步执行器，并发度上限 `4`，单表超时保护），严禁无界创建线程。
- **两步分页逻辑**：
  1. 提取模板中所有日频 `RegisteredCkTable`（排除 `DWD_PTL_INFO`），按优先级升序取第 1 张作为 `anchorTable`。
  2. 调用 `projector.countAnchor(anchorTable, portIds, startDate, endDate)`；若 `total == 0`，直接返回空 `PageResult`。
  3. 调用 `projector.selectAnchorKeysPage(anchorTable, portIds, startDate, endDate, page, size)` 得到当页 `List<ProjectedKey>`。
  4. 计算当页命中的 `pagePortIds`、`minDate`、`maxDate`，对所有命中的日频 `RegisteredCkTable` 并发调用 `projector.projectByDateBounds(...)`，将结果按 `ProjectedKey` 归并后，再按模板 `metricDefs` 顺序与 `DWD_PTL_INFO` 合并输出 `OverviewMetricRow`。

### 3.2 跨宽表 `/trends` 对齐规则

- 若模板 `trendMetricDefs` 为空，直接返回空 `dates` 与 `series`，零 CK 查询。
- 按 `sourceTable` 分组 `trendMetricDefs`，并发调用 `projector.projectTrendRows(...)`。
- 汇总所有返回行的唯一有序 `dates`（升序），为每个 `(portId, trendMetricDef)` 构建与 `dates` 等长的 `List<BigDecimal>`（某日缺数填 `null`）。

---

## 4. 依赖与防回归约束

- `analytics/overview` 严禁直接注入 `JdbcTemplate`，必须全部通过 `platform.metric.projector.CkMetricProjector` 访问 CK（`ARCH-08`）。
- 删除旧 `OverviewCkMapper` 后需确认 `CkMapperLintTest` 仍正常通过。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3B-3-1 | 仅选 `RISK_DAILY`（不含估值表）查 `/records` | 自动以 `TAG_PTL_RISK_DAILY` 为分页锚点，不查 `dwd_val_summary` |
| T3B-3-2 | 同时选 `VAL_SUMMARY` + `PERF_DAILY`，其中某日 `PERF_DAILY` 缺数 | 该行正常保留，`PERF_DAILY` 对应列为 `null`，不报错不丢行 |
| T3B-3-3 | 仅选 `BASE_INFO` 查 `/records` | 返回每组合 1 行（`bizDate = null`），`CkMetricProjector` 调用 `0` 次 |
| T3B-3-4 | 同时勾选 `nav`（估值表）与 `ptl_duration`（风险表）查 `/trends` | 并发查两表并按统一 `dates` 对齐返回多序列 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```