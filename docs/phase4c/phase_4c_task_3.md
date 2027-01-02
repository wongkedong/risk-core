# Phase 4C - Task 3：`CkReportExecutor` 唯一执行通道、统一菜单下发与流式 CSV 导出

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.report.exec` 落地 `ReportPublishedCache`（缓存全部已发布台账的不可变快照，供 Task 1 发布/下线/回滚后即时刷新）与统一菜单下发接口 `GET /api/reports/menus`（返回强类型 `List<UnifiedReportMenuDto>`，仅含 `PUBLISHED` 状态台账，属性与原生菜单完全同构）。
2. 落地唯一执行通道 `CkReportExecutor`（同步在 `ArchUnit` 测试中声明仅 `CkMetricProjector` 与 `CkReportExecutor` 可使用受控动态 ClickHouse 查询通道）：
   - 强制校验 `PortfolioAccessPolicy.assertCanAccessAll(portIds)`、组合数 $\le 20$、日期跨度 $\le 366$ 天；
   - 按快照 `filters` 白名单校验并绑定强类型 `List<ReportFilterParam>`；
   - 执行受控分页查询（`LIMIT/OFFSET`）与总数统计；
   - 执行声明式 Java 内存补齐（`PORTFOLIO_NAME` 批量查组合名、`ASSET_BASIC` 批量查 `dwd_ast_info` 补齐证券简称/资产大类/发行人，全程零 CK `JOIN`）；
   - 按快照 `columns` 元数据将 `BigDecimal` 精确格式化，输出强类型二维协议 `TabularPageResponse`。
3. 落地业务端接口：
   - `POST /api/reports/{reportCode}/query`（挂接 `@AuditLog(QUERY)`）：分页查询已发布台账（未发布或已下线返回 `404`/`400` 明确提示）；
   - `POST /api/reports/{reportCode}/export`（挂接 `@AuditLog(EXPORT)`）：复用 Phase 4B `ExportConcurrencyGuard`（`429` 限流）、`StreamingCsvWriter`（UTF-8 BOM CSV）、`50,000` 行硬上限、每批 2,000 行流式内存补齐与 `DictService` 中文翻译。
4. 补充单元测试与 `ArchUnit` 约束验证。

### 不做什么（Out of Scope）
- 不读取 `sys_report_def` 未发布草稿（业务端严禁看到草稿）。
- 不修改 `frontend/` 代码（归属 Task 4、5、6）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/report/exec/UnifiedReportMenuDto.java` | 新增 | 统一菜单 DTO（`menuCode`, `menuName`, `menuType`, `groupKey`, `parentMenuKey`, `routePath`, `contextMode`, `permissionCode`, `sortOrder`, `reportCode`, `dateMode`, `filters`） |
| `backend/src/main/java/com/risk/platform/report/exec/TabularDtos.java` | 新增 | 强类型 `ReportFilterParam`、`ReportQueryRequest`、`TabularColumnMeta`、`TabularPageResponse` |
| `backend/src/main/java/com/risk/platform/report/exec/ReportPublishedCache.java` | 新增 | 已发布快照内存缓存与刷新入口（供 `ReportAdminService` 写后调用） |
| `backend/src/main/java/com/risk/platform/report/exec/ReportEnrichmentHelper.java` | 新增 | 声明式 `PORTFOLIO_NAME` 与 `ASSET_BASIC` 批量内存补齐 |
| `backend/src/main/java/com/risk/platform/report/exec/CkReportExecutor.java` | 新增 | 唯一受控台账执行器（分页查询 + 流式分批导出） |
| `backend/src/main/java/com/risk/platform/report/controller/ReportQueryController.java` | 新增 | 暴露 `/api/reports/menus`、`/{reportCode}/query`、`/{reportCode}/export` |
| `backend/src/test/java/com/risk/platform/report/exec/CkReportExecutorTest.java` | 新增 | 草稿隔离、内存补齐、精度格式化、50,000 行超限与 `429` 限流单测 |
| `backend/src/test/java/com/risk/arch/AnalyticsSlicesTest.java` | 修改 | 更新 `ArchUnit` 规则将 `CkReportExecutor` 纳入受控白名单 |

---

## 3. 详细技术规格

### 3.1 `TabularPageResponse` 字典与格式化一致性

- `/query` 接口：数值列按 `BigDecimal` 与 `decimalPlaces` 格式化为字符串；带 `dictType` 的列透传原始码值交由前端 `stores/dict.ts` 渲染翻译。
- `/export` 接口：复用 `DictService` 将带 `dictType` 的列翻译为中文标签，与页面所见完全一致。

---

## 4. 依赖与防回归约束

- 严禁出现 `Map<String, Object>` 或 `double`/`float`（`ARCH-04`）。
- 导出 `try-finally` 必须 100% 释放 `ExportConcurrencyGuard` 许可。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-3-1 | 调 `GET /api/reports/menus` | 仅返回已发布的 2 张标杆台账，包含完整同构菜单属性与 `permissionCode` |
| T4C-3-2 | 调 `/query` 查 `holding_valuation_ledger`（含越权组合测试） | 合法组合正常分页返回且内存补齐 `portName` 与 `secName`；越权组合返回 `403` |
| T4C-3-3 | 调 `/export` 导出与并发抢占 | 正常下载 UTF-8 BOM CSV（含中文翻译），超 50,000 行返回 `400`，并发超限返回 `429` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```