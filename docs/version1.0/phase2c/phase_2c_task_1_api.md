# Phase 2C - Task 1：指标库 4 张表与后端通用底座 `platform/metric`

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增 `03_metric_schema.sql` 与 `04_metric_seed.sql`（幂等 `CREATE TABLE IF NOT EXISTS` / `INSERT IGNORE`，同时支持全新容器初始化与已运行容器手动导入）。
2. 注册 `overview` 模块首批来自 `BASE_INFO`（`dwd_ptl_info`）与 `VAL_SUMMARY`（`dwd_val_summary`）的指标定义，并预置 3 套 `SYSTEM` 模板：“产品基本信息”“估值规模概览”“全部基础指标”。
3. 在 `backend/src/main/java/com/risk/platform/metric/` 下实现模块无关的指标目录查询、模板 CRUD、另存为副本、设个人默认接口及全量单元测试。

### 不做什么（Out of Scope）
- 不修改 `analytics/overview` 代码（归属 Task 2）。
- 不修改 `frontend/` 代码（归属 Task 3、4）。
- 不做指标定义（`meta_metric`）的增删改接口。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/03_metric_schema.sql` | 新增 | 4 张指标库与模板表 DDL |
| `deploy/mysql/init/04_metric_seed.sql` | 新增 | `overview` 首批指标定义、准入配置与 3 套 `SYSTEM` 模板种子 |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricDefDto.java` | 新增 | 指标元数据 DTO（含 `trendCapable`、`sourceGroup`、`formatType`） |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricTemplateDto.java` | 新增 | 模板出参 DTO（含 `isDefault`、`metricCodes`、`trendMetricCodes`） |
| `backend/src/main/java/com/risk/platform/metric/dto/SaveMetricTemplateRequest.java` | 新增 | 新建/更新模板入参 DTO |
| `backend/src/main/java/com/risk/platform/metric/dto/CopyMetricTemplateRequest.java` | 新增 | 另存为副本入参 DTO（`templateName`） |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricValueItem.java` | 新增 | 跨模块共享标量值 DTO（`BigDecimal` + `String`） |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricTrendSeries.java` | 新增 | 跨模块共享趋势序列 DTO（`List<BigDecimal>`） |
| `backend/src/main/java/com/risk/platform/metric/dto/ResolvedTemplate.java` | 新增 | 供 `analytics/*` 调用的已解析模板上下文（含有序 `metricDefs`、`trendMetricDefs`、`sourceGroups`） |
| `backend/src/main/java/com/risk/platform/metric/entity/MetaMetricEntity.java` | 新增 | `meta_metric` + `meta_module_metric` 联合查询行实体 |
| `backend/src/main/java/com/risk/platform/metric/entity/UserMetricTemplateEntity.java` | 新增 | `user_metric_template` 行实体 |
| `backend/src/main/java/com/risk/platform/metric/mapper/mysql/MetricMetadataMapper.java` | 新增 | MySQL 查模块可用指标目录 |
| `backend/src/main/java/com/risk/platform/metric/mapper/mysql/MetricTemplateMapper.java` | 新增 | MySQL 模板与个人默认映射 CRUD |
| `backend/src/main/resources/mapper/mysql/MetricMetadataMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/resources/mapper/mysql/MetricTemplateMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/metric/service/MetricTemplateService.java` | 新增 | 目录查询、模板校验/CRUD、解析有效模板供切片调用 |
| `backend/src/main/java/com/risk/platform/metric/controller/MetricPlatformController.java` | 新增 | `/api/platform/metrics/**` 7 个标准接口 |
| `backend/src/test/java/com/risk/platform/metric/MetricTemplateServiceTest.java` | 新增 | 权限拦截、白名单校验、`trend_capable` 与 6 上限单测 |

---

## 3. 详细技术规格

### 3.1 MySQL 4 张表 DDL（`03_metric_schema.sql`）

1. `meta_metric`：`metric_code (VARCHAR(64) PK)`, `metric_name (VARCHAR(64))`, `category_code (VARCHAR(32))`, `category_name (VARCHAR(64))`, `source_group (VARCHAR(32))`, `format_type (VARCHAR(16))`, `decimal_places (TINYINT DEFAULT 2)`, `unit (VARCHAR(16) DEFAULT '')`, `trend_capable (TINYINT DEFAULT 0)`, `description (VARCHAR(256) DEFAULT '')`, `status (TINYINT DEFAULT 1)`。
2. `meta_module_metric`：`id (BIGINT PK AI)`, `module_key (VARCHAR(32))`, `metric_code (VARCHAR(64))`, `default_visible (TINYINT DEFAULT 0)`, `default_trend (TINYINT DEFAULT 0)`, `sort_order (INT DEFAULT 0)`, `enabled (TINYINT DEFAULT 1)`，唯一索引 `uk_mod_metric (module_key, metric_code)`。
3. `user_metric_template`：`id (BIGINT PK AI)`, `module_key (VARCHAR(32))`, `template_name (VARCHAR(64))`, `scope (VARCHAR(16))` (`SYSTEM`/`PRIVATE`), `owner_user_id (BIGINT NULL)`, `is_system_default (TINYINT DEFAULT 0)`, `metric_codes_json (TEXT)`, `trend_metric_codes_json (TEXT)`, `created_at`, `updated_at`。
4. `user_metric_template_default`：`user_id (BIGINT)`, `module_key (VARCHAR(32))`, `template_id (BIGINT)`, `updated_at`，联合主键 `(user_id, module_key)`。

### 3.2 `overview` 首批种子指标与 3 套 `SYSTEM` 模板（`04_metric_seed.sql`）

- **`BASE_INFO` 分组（`category_code='BASE_INFO'`, `category_name='产品基本信息'`, `trend_capable=0`）**：
  - `port_id`（组合代码, `TEXT`）、`port_name`（组合名称, `TEXT`）、`port_type`（产品类型, `TEXT`）、`ccy`（币种, `TEXT`）、`managers`（投资经理, `TEXT`）、`deal_dept`（管理部门, `TEXT`）、`vdate`（成立日期, `DATE`）、`mdate`（到期日期, `DATE`）、`port_stat`（组合状态, `TEXT`）。
- **`VAL_SUMMARY` 分组（`category_code='VAL_SUMMARY'`, `category_name='估值与规模'`, `trend_capable=1` 除币种外）**：
  - `nav`（单位净值, `NAV`, 4位, `trend_capable=1`）、`lj_nav`（累计净值, `NAV`, 4位, `trend_capable=1`）、`net_asset`（资产净值, `AMOUNT`, 2位, `trend_capable=1`）、`total_asset`（资产总值, `AMOUNT`, 2位, `trend_capable=1`）、`total_liability`（总负债, `AMOUNT`, 2位, `trend_capable=1`）、`shares`（总份额, `NUMBER`, 2位, `trend_capable=1`）、`lever_ratio`（杠杆率, `RATIO`, 2位, `trend_capable=1`）。
- **3 套 `SYSTEM` 模板（`module_key = 'overview'`）**：
  1. `全部基础指标`（`is_system_default = 1`）：选中全部 16 个字段，`trend_metric_codes_json = ["nav","lj_nav"]`。
  2. `产品基本信息`：仅选中 `BASE_INFO` 9 个字段，`trend_metric_codes_json = []`。
  3. `估值规模概览`：仅选中 `VAL_SUMMARY` 7 个字段，`trend_metric_codes_json = ["nav","lj_nav","net_asset"]`。

### 3.3 接口与校验硬规则（`MetricPlatformController` & `MetricTemplateService`）

- 全部接口需 JWT，当前用户取自 `RequestContext.get()`：
  1. `GET /api/platform/metrics/catalog?moduleKey={moduleKey}`
  2. `GET /api/platform/metrics/templates?moduleKey={moduleKey}`（返回 `SYSTEM` + 本人 `PRIVATE`，按 `SYSTEM` 在前排序，并标注 `isDefault`）
  3. `POST /api/platform/metrics/templates`（新建 `PRIVATE` 模板）
  4. `PUT /api/platform/metrics/templates/{id}`（仅本人 `PRIVATE` 可改，否则 `403`）
  5. `DELETE /api/platform/metrics/templates/{id}`（仅本人 `PRIVATE` 可删，否则 `403`；若删除的是当前个人默认模板，同步清理 `user_metric_template_default`）
  6. `POST /api/platform/metrics/templates/{id}/copy`（基于任意可见模板另存为本人 `PRIVATE` 副本）
  7. `PUT /api/platform/metrics/templates/{id}/default`（写入/更新 `user_metric_template_default`）
- 校验铁律：
  - `metricCodes` 非空（至少 1 个），去重保序，且全部必须存在于该 `moduleKey` 已启用的 `meta_module_metric` 白名单中。
  - `trendMetricCodes` 允许为空，最多 **6** 个，且必须是 `metricCodes` 的子集、同时对应指标 `trend_capable == 1`。
  - 提供内部方法 `resolveTemplate(String moduleKey, Long templateId)` 供 `analytics/*` 调用：`templateId == null` 时按“个人默认 → 系统默认”解析；传入他人 `PRIVATE` 模板 ID 时抛 `FORBIDDEN`。

---

## 4. 依赖与防回归约束

- `com.risk.platform.metric` 严禁依赖 `com.risk.analytics.*`（`ARCH-01`），严禁依赖 `*.mapper.ck.*`。
- 所有 DTO 严禁使用 `Map<String, Object>` 与 `Double`/`Float`（`ARCH-04`）。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2C-1-1 | 执行 `03_metric_schema.sql` 与 `04_metric_seed.sql` | 4 张表创建成功，`overview` 16 个指标与 3 套 `SYSTEM` 模板写入 |
| T2C-1-2 | 新建模板传入未授权 `metricCode` 或非 `trend_capable` 字段作为趋势 | 抛 `BizException(ErrorCode.BAD_REQUEST)` |
| T2C-1-3 | 新建模板勾选 7 个趋势指标 | 抛 `BizException(ErrorCode.BAD_REQUEST)` |
| T2C-1-4 | 修改/删除 `SYSTEM` 模板或他人 `PRIVATE` 模板 | 抛 `BizException(ErrorCode.FORBIDDEN)` |
| T2C-1-5 | 另存为 `SYSTEM` 模板副本并设为个人默认 | 成功生成 `PRIVATE` 副本且 `resolveTemplate(moduleKey, null)` 返回该副本 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 导入新表与种子至本机 MySQL 8 容器（幂等）
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/03_metric_schema.sql
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/04_metric_seed.sql

# 2. 运行全栈门禁与单测
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```