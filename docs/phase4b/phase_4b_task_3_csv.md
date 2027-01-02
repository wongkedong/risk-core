# Phase 4B - Task 3：`platform/export` 流式全量 UTF-8 BOM CSV 导出引擎

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.export` 落地受控流式 CSV 导出底座：
   - `StreamingCsvWriter`：自动写入 UTF-8 BOM（`\uFEFF`）、安全转义逗号/双引号/换行符、防范 CSV 公式注入（以 `=`, `+`, `-`, `@` 开头的纯文本列做安全前缀处理，纯数字除外）；
   - `ExportValueFormatter`：基于 `MetricDefDto`（`formatType`, `decimalPlaces`, `dictType`）将 `BigDecimal` 与字典码值格式化为与前端一致的展示文本（直接复用 `DictService` 内存缓存，空值输出 `--`）；
   - 硬上限常量 `MAX_EXPORT_ROWS = 50_000`：导出前先查 `count`，若超过 50,000 行直接抛 `BAD_REQUEST("导出数据超过 50,000 行上限，请缩小日期或组合范围")`；通过后按批次（每批 2,000 行）分页拉取并流式 `flush` 到 `HttpServletResponse.getOutputStream()`，零全量堆内存驻留。
2. 为 3 个核心模板明细页新增后端 `/export` 端点（均挂接 `@AuditLog(EXPORT)`、`ExportConcurrencyGuard` 与 `PortfolioAccessPolicy.assertCanAccessAll`）：
   - `GET /api/analytics/overview/export`（产品总览按模板全量导出）
   - `GET /api/analytics/holding/full-assets/export`（持仓-全量资产按模板全量导出，含穿透模式与 `ASSET` 内存拼装）
   - `GET /api/analytics/trade/records/export`（交易-资产明细按模板全量导出，含筛选条件与 `includeCancelled` 开关）
3. 编写单元测试覆盖 UTF-8 BOM、字典翻译格式化、50,000 行超限拦截与并发锁释放。

### 不做什么（Out of Scope）
- 不引入 Apache POI / `.xlsx` 导出。
- 不修改 `frontend/` 代码（归属 Task 5）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/export/StreamingCsvWriter.java` | 新增 | 流式 UTF-8 BOM CSV 写出器与转义/防注入逻辑 |
| `backend/src/main/java/com/risk/platform/export/ExportValueFormatter.java` | 新增 | `BigDecimal` 精度格式化 + `DictService` 码值翻译 |
| `backend/src/main/java/com/risk/platform/export/ExportGuardException.java` | 新增 | 导出上限与并发保护辅助 |
| `backend/src/main/java/com/risk/analytics/overview/controller/OverviewController.java` | 修改 | 新增 `GET /api/analytics/overview/export` |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewExportService.java` | 新增 | 产品总览分批流式导出（独立类防 `OverviewService` 超 300 行） |
| `backend/src/main/java/com/risk/analytics/holding/controller/HoldingController.java` | 修改 | 新增 `GET /api/analytics/holding/full-assets/export` |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingExportService.java` | 新增 | 持仓全量资产分批流式导出 |
| `backend/src/main/java/com/risk/analytics/trade/controller/TradeController.java` | 修改 | 新增 `GET /api/analytics/trade/records/export` |
| `backend/src/main/java/com/risk/analytics/trade/service/TradeExportService.java` | 新增 | 资产交易明细分批流式导出 |
| `backend/src/test/java/com/risk/platform/export/StreamingCsvWriterTest.java` | 新增 | BOM、转义、字典翻译与 50,000 行超限单测 |

---

## 3. 详细技术规格

### 3.1 响应头与批处理流式协议

- 响应头：`Content-Type: text/csv; charset=UTF-8`，`Content-Disposition: attachment; filename*=UTF-8''<urlEncodedName>.csv`。
- 必须在 `try-finally` 中获取与释放 `ExportConcurrencyGuard` 许可，确保客户端中途断开或异常时许可 100% 释放。
- 固定锚点列与前端表格完全一致：
  - 总览：`产品代码, 产品名称, 统计日期, <模板列...>`
  - 持仓全量资产：`产品代码, 产品名称, 统计日期, 证券代码, 证券名称, <模板列...>`
  - 交易资产明细：`产品代码, 产品名称, 交易日期, 证券代码, 证券名称, <模板列...>`

---

## 4. 依赖与防回归约束

- 严禁跨切片互调（`ARCH-01`），严禁出现 `double`/`float` 或 `Map<String, Object>`（`ARCH-04`）。
- 三个导出 Service 均严格复用 `CkMetricProjector`，不新增裸 `JdbcTemplate`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4B-3-1 | 导出含字典码值与小数的模板数据 | 首字节为 UTF-8 BOM，码值已翻译为中文，空值显示 `--` |
| T4B-3-2 | 模拟 `count = 50001` 触发导出 | 立即拦截返回 `400` 提示缩小范围，不进入分批写出 |
| T4B-3-3 | 非授权组合调用 `/export` | `PortfolioAccessPolicy` 拦截返回 `403` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```