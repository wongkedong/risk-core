# Phase 4A - Task 2：指标库与 `SYSTEM` 预置模板管理后台接口

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.metric` 落地管理员专用的元数据探查与配置接口（全部走 `AdminAccessPolicy.assertAdmin()`）：
   - `GET /api/admin/metrics/ck-tables`：返回 `RegisteredCkTable` 白名单列表（表名、中文说明、锁定 `entityGrain`）。
   - `GET /api/admin/metrics/ck-tables/{tableName}/columns`：通过 `CkColumnValidator` / `CkMetricProjector` 探查 ClickHouse `system.columns`，返回物理列名、CK 类型、字段注释及“是否已注册为指标”标记。
   - `GET /api/admin/metrics`、`POST /api/admin/metrics`、`PUT /api/admin/metrics/{metricCode}`、`DELETE /api/admin/metrics/{metricCode}`：指标全生命周期 CRUD，支持同请求配置 `moduleKeys`（写入 `meta_module_metric`）与 `dictType`。
   - `GET /api/admin/system-templates`、`POST /api/admin/system-templates`、`PUT /api/admin/system-templates/{id}`、`DELETE /api/admin/system-templates/{id}`：按 `moduleKey` 维护 `SYSTEM` 预置模板（名称、列顺序、默认趋势列、是否默认模板）。
2. 所有写操作成功后自动触发 `MetricMetadataCache.refresh()`（热生效，无需重启）。
3. 编写单元测试覆盖非法 CK 列拦截、跨粒度模块分配拦截、删空最后一套 `SYSTEM` 默认模板拦截与写后缓存刷新。

### 不做什么（Out of Scope）
- 不修改 `analytics/*` 业务切片与 `frontend/` 代码。
- 不允许通过后台修改 `RegisteredCkTable` 物理表白名单枚举。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/metric/dto/CkTableInfoDto.java` | 新增 | 已注册 CK 表元信息 DTO（`tableName`, `label`, `entityGrain`） |
| `backend/src/main/java/com/risk/platform/metric/dto/CkColumnInfoDto.java` | 新增 | CK 物理列探查 DTO（`columnName`, `dataType`, `comment`, `registered`） |
| `backend/src/main/java/com/risk/platform/metric/dto/AdminMetricDto.java` | 新增 | 管理端指标详情 DTO（含 `moduleKeys: List<String>`） |
| `backend/src/main/java/com/risk/platform/metric/dto/SaveAdminMetricRequest.java` | 新增 | 指标新增/编辑强类型入参 |
| `backend/src/main/java/com/risk/platform/metric/dto/SaveSystemTemplateRequest.java` | 新增 | `SYSTEM` 模板新增/编辑强类型入参 |
| `backend/src/main/java/com/risk/platform/metric/projector/CkMetricProjector.java` | 修改 | 新增只读 `listTableColumns(RegisteredCkTable table)` 探查 `system.columns` |
| `backend/src/main/java/com/risk/platform/metric/mapper/mysql/MetricAdminMapper.java` | 新增 | 指标、`meta_module_metric` 与 `SYSTEM` 模板管理写 Mapper |
| `backend/src/main/resources/mapper/mysql/MetricAdminMapper.xml` | 新增 | MySQL 管理写 SQL |
| `backend/src/main/java/com/risk/platform/metric/service/MetricAdminService.java` | 新增 | 指标 CRUD、粒度校验、模块分配与自动热刷新 |
| `backend/src/main/java/com/risk/platform/metric/service/SystemTemplateAdminService.java` | 新增 | `SYSTEM` 模板 CRUD、留底护栏与默认模板唯一切换 |
| `backend/src/main/java/com/risk/platform/metric/controller/MetricAdminController.java` | 新增 | 暴露 `/api/admin/metrics/**` 与 `/api/admin/system-templates/**` |
| `backend/src/test/java/com/risk/platform/metric/MetricAdminServiceTest.java` | 新增 | 列名校验、粒度分配校验与系统模板留底护栏单测 |

---

## 3. 详细技术规格

### 3.1 指标配置强校验护栏

- `sourceTable` 必须在 `RegisteredCkTable` 枚举中；`entityGrain` 必须与该表锁定的粒度一致（例如 `dwd_ast_info` 必为 `ASSET`、`dwd_trn_trade` 必为 `TRADE`）。
- `sourceColumn` 必须通过 `CkColumnValidator` 校验真实存在于 `system.columns`。
- `moduleKeys` 中的每个模块必须满足允许粒度白名单（`overview -> {PORTFOLIO}`、`holding -> {HOLDING, ASSET}`、`trade -> {TRADE, ASSET}`），越界抛 `BAD_REQUEST`。
- 删除指标前校验：若该指标正被某套 `SYSTEM` 模板引用，抛 `BAD_REQUEST` 提示先从系统模板移除。

### 3.2 `SYSTEM` 系统预置模板护栏

- 所选 `metricCodes` 必须全部已分配给目标 `moduleKey`。
- `trendMetricCodes` 必须是 `metricCodes` 的子集，且对应指标的 `trendCapable == true`。
- **留底护栏**：每个 `moduleKey` 至少保留 1 套 `SYSTEM` 模板；若删除最后一套 `SYSTEM` 模板或尝试取消唯一默认模板的默认状态，直接抛 `BAD_REQUEST` 拦截；将某模板设为默认时，同事务清除该模块其他 `SYSTEM` 模板的默认标志。

---

## 4. 依赖与防回归约束

- 仍仅允许 `CkMetricProjector` 注入 `ckNamedParameterJdbcTemplate`（`ARCH-08`）。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4A-2-1 | `ADMIN` 调 `/ck-tables/dwd_trn_trade/columns` | 返回 `dwd_trn_trade` 的真实列清单、类型、注释与已注册标记 |
| T4A-2-2 | 提交不存在的 CK 列名或将 `PORTFOLIO` 指标分配给 `holding` | 拦截抛 `BAD_REQUEST` |
| T4A-2-3 | 尝试删除 `overview` 的最后一套 `SYSTEM` 模板 | 拦截抛 `BAD_REQUEST` |
| T4A-2-4 | `ADMIN` 新增指标并分配给 `overview` | 写库后自动刷新缓存，`GET /api/platform/metrics?moduleKey=overview` 立即包含新指标 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```