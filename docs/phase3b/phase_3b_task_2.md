# Phase 3B - Task 2：`CkMetricProjector` 受控列投影引擎与 `system.columns` 校验

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.metric.projector` 下落地层级 2 核心执行引擎：
   - `RegisteredCkTable`：锁死允许投影的 7 张 CK 物理表白名单及分页锚点优先级；
   - `CkColumnValidator`：列名正则校验（`^[A-Za-z_][A-Za-z0-9_]*$`）+ 启动/刷新期查询 ClickHouse `system.columns` 核验物理列真实性；
   - `CkMetricProjector`（唯一受 `ARCH-08` 放行使用 CK 只读 `NamedParameterJdbcTemplate`）：实现按模板动态列裁剪的分页锚点查询、按 `(portId, bizDate)` 批量点查、以及多组合区间趋势查询，全部 JDBC 强类型直读（`BigDecimal` / `String`）。
2. 为 `MetricTemplateService` / 目录查询增加短 TTL Caffeine 缓存（默认 5 分钟），并在 `MetricPlatformController` 新增 `POST /api/platform/metrics/refresh` 热刷新接口（清空缓存并触发 `CkColumnValidator` 重新校验，返回校验摘要）。
3. 编写充分单元测试覆盖非白名单表拦截、非法列名拦截、列裁剪 SQL 断言与强类型读取。

### 不做什么（Out of Scope）
- 不改造 `analytics/overview`（归属 Task 3）。
- 不修改 `frontend/`（归属 Task 4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/config/DataSourceConfig.java` | 修改 | 暴露只读 ClickHouse `NamedParameterJdbcTemplate` Bean（限定名 `ckNamedParameterJdbcTemplate`） |
| `backend/src/main/java/com/risk/platform/metric/projector/RegisteredCkTable.java` | 新增 | 7 张 CK 白名单表枚举、表名反查与锚点优先级 |
| `backend/src/main/java/com/risk/platform/metric/projector/CkColumnValidator.java` | 新增 | 正则校验 + 查询 `system.columns` 缓存与核验 |
| `backend/src/main/java/com/risk/platform/metric/projector/ProjectedKey.java` | 新增 | 强类型行键 `record ProjectedKey(String portId, LocalDate bizDate)` |
| `backend/src/main/java/com/risk/platform/metric/projector/ProjectedRow.java` | 新增 | 强类型投影行 `record ProjectedRow(String portId, LocalDate bizDate, List<MetricValueItem> items)` |
| `backend/src/main/java/com/risk/platform/metric/projector/CkMetricProjector.java` | 新增 | 唯一受控列投影执行器（`countAnchor`、`selectAnchorKeysPage`、`projectByDateBounds`、`projectTrendRows`） |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricRefreshResultDto.java` | 新增 | 刷新校验结果摘要（`totalMetrics`、`validCount`、`invalidMetricCodes`） |
| `backend/src/main/java/com/risk/platform/metric/service/MetricTemplateService.java` | 修改 | 增加目录 Caffeine 缓存与 `refreshCatalog()` 方法 |
| `backend/src/main/java/com/risk/platform/metric/controller/MetricPlatformController.java` | 修改 | 新增 `POST /api/platform/metrics/refresh` |
| `backend/src/test/java/com/risk/platform/metric/CkMetricProjectorTest.java` | 新增 | SQL 列裁剪、非法表/列拦截、强类型读取单元测试 |

---

## 3. 详细技术规格

### 3.1 `CkMetricProjector` SQL 骨架规范（结构上杜绝违规）

所有 SQL 均由 `RegisteredCkTable.tableName()` 与经 `CkColumnValidator.assertSafeColumn()` 校验后的列名列表拼接，参数全部走具名绑定（`:portIds`、`:startDate`、`:endDate`、`:size`、`:offset`）：
1. **锚点总数**：`SELECT count() FROM <table> WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate`
2. **锚点分页键**：`SELECT PORT_ID, VALID_DATE FROM <table> WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate ORDER BY VALID_DATE DESC, PORT_ID ASC LIMIT :size OFFSET :offset`
3. **按列裁剪点查**：`SELECT PORT_ID, VALID_DATE, <col1>, <col2>... FROM <table> WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :minDate AND :maxDate`
4. **区间趋势查询**：`SELECT PORT_ID, VALID_DATE, <trendCol1>... FROM <table> WHERE PORT_ID IN (:portIds) AND VALID_DATE BETWEEN :startDate AND :endDate ORDER BY VALID_DATE ASC, PORT_ID ASC`

### 3.2 JDBC 强类型读取规则

- `valueType == "DECIMAL"` → `rs.getBigDecimal(col)` 写入 `MetricValueItem.numericValue`，`textValue = null`。
- `valueType == "DATE"` → 读取日期格式化为 `yyyy-MM-dd` 写入 `textValue`，`numericValue = null`。
- `valueType == "TEXT"` → `rs.getString(col)` 写入 `textValue`，`numericValue = null`。
- 严禁调用 `queryForList` 返回 `Map<String, Object>`，严禁使用 `getDouble` / `getFloat`。

---

## 4. 依赖与防回归约束

- 仅 `CkMetricProjector` 可注入 `ckNamedParameterJdbcTemplate`，严格通过 `ARCH-08`。
- `CkColumnValidator` 在 CK 暂不可达（如纯单元测试环境）时需支持优雅降级或 Mock，不得阻塞 `mvn test`。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3B-2-1 | 传入未注册表名（如 `sys_user`）或含注入字符的列名（如 `NAV; DROP TABLE`） | 立即抛出 `BizException(ErrorCode.BAD_REQUEST)`，不发任何 SQL |
| T3B-2-2 | 仅勾选 2 列调用 `projectByDateBounds` | 生成 SQL 仅包含 `PORT_ID, VALID_DATE` 与该 2 列，无 `SELECT *`、`FINAL`、`JOIN` |
| T3B-2-3 | 调用 `POST /api/platform/metrics/refresh` | 清空目录缓存并返回 `MetricRefreshResultDto` |
| T3B-2-4 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈门禁与单测全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```