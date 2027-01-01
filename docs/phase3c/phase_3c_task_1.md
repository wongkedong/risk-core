# Phase 3C - Task 1：多粒度指标库底座与 `CkMetricProjector` 持仓/资产投影扩展

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增幂等脚本 `07_metric_grain_schema.sql` 与 `08_holding_metric_seed.sql`：
   - 为 `meta_metric` 幂等新增 `entity_grain VARCHAR(16) NOT NULL DEFAULT 'PORTFOLIO'`，历史指标自动回填 `PORTFOLIO`；
   - 注册 `holding` 模块首批 `HOLDING`（来自 `vw_tag_val_pt_detail`）与 `ASSET`（来自 `dwd_ast_info`）精选指标（全部 `trend_capable = 0`），并预置 2 套 `SYSTEM` 模板：“持仓核心明细”“持仓与证券属性全览”。
2. 在 `RegisteredCkTable` 注册 `VW_TAG_VAL_PT_DETAIL`（`vw_tag_val_pt_detail`）与 `DWD_AST_INFO`（`dwd_ast_info`），在 `MetricTemplateService` 增加模块允许粒度校验（`overview -> {PORTFOLIO}`、`holding -> {HOLDING, ASSET}`），越界指标在刷新校验或保存模板时直接拦截。
3. 扩展 `CkMetricProjector`（继续作为唯一受 `ARCH-08` 放行的 CK 只读 `NamedParameterJdbcTemplate` 入口），新增：
   - 持仓事实分页与列投影方法（过滤 `PORT_ID IN (:portIds)`、`VALID_DATE BETWEEN :startDate AND :endDate`、`PENETRATE_TYPE IN (:penTypes)`、`_sign = 1`）；
   - 证券拉链维表批量投影方法（过滤 `SEC_ID IN (:secIds)`、`START_DATE <= :maxDate AND END_DATE >= :minDate`、`_sign = 1`），返回含 `(secId, startDate, endDate, items)` 的强类型行供上层按日精确匹配。
4. 补充单元测试覆盖粒度越界拦截、持仓投影 SQL 断言与拉链日期区间查询断言。

### 不做什么（Out of Scope）
- 不改造 `analytics/holding` 业务接口（归属 Task 2）。
- 不修改 `analytics/overview` 业务行为与 `frontend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/07_metric_grain_schema.sql` | 新增 | `meta_metric` 幂等新增 `entity_grain` 列 |
| `deploy/mysql/init/08_holding_metric_seed.sql` | 新增 | `holding` 首批 `HOLDING`/`ASSET` 指标、准入配置与 2 套 `SYSTEM` 模板 |
| `backend/src/main/java/com/risk/platform/metric/entity/MetaMetricEntity.java` | 修改 | 新增 `entityGrain` 字段 |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricDefDto.java` | 修改 | 新增 `entityGrain` 字段 |
| `backend/src/main/resources/mapper/mysql/MetricMetadataMapper.xml` | 修改 | 白名单 SQL 增加 `entity_grain` |
| `backend/src/main/java/com/risk/platform/metric/service/MetricTemplateService.java` | 修改 | 增加模块粒度白名单校验 |
| `backend/src/main/java/com/risk/platform/metric/projector/RegisteredCkTable.java` | 修改 | 新增 `VW_TAG_VAL_PT_DETAIL` 与 `DWD_AST_INFO` 枚举 |
| `backend/src/main/java/com/risk/platform/metric/projector/HoldingProjectedRow.java` | 新增 | 持仓事实投影强类型行（含 `portId`, `bizDate`, `secId`, `secName`, `planAstName`, `accountClassType`, `penetrateType`, `items`） |
| `backend/src/main/java/com/risk/platform/metric/projector/AssetZipperRow.java` | 新增 | `dwd_ast_info` 拉链投影强类型行（含 `secId`, `startDate`, `endDate`, `items`） |
| `backend/src/main/java/com/risk/platform/metric/projector/CkMetricProjector.java` | 修改 | 新增 `countHoldingRows`、`projectHoldingPage`、`projectAssetZipper`（若逼近 300 行，将持仓/资产投影拆至同包 helper `CkHoldingProjectorHelper` 或独立受控类，严格遵守 `ARCH-08`） |
| `backend/src/test/java/com/risk/platform/metric/CkMetricProjectorTest.java` | 修改 | 补充持仓与拉链维表投影 SQL 及强类型读取单测 |

---

## 3. 详细技术规格

### 3.1 `08_holding_metric_seed.sql` 首批精选指标（`module_key = 'holding'`, `trend_capable = 0`）

- **`HOLDING` 粒度（`source_table = 'vw_tag_val_pt_detail'`）**：
  - `HOLDING_BASIC`（持仓属性）：`penetrate_type`（穿透类型, `TEXT`）、`account_class_type`（会计分类, `TEXT`）、`plan_ast_name`（资管计划名称, `TEXT`）、`plan_ast_manager_name`（资管计划管理人, `TEXT`）、`currency`（币种, `TEXT`）。
  - `HOLDING_VAL`（持仓估值与损益）：`holding_amount`（持仓数量, `NUMBER`, 2位）、`full_mv`（全价市值, `AMOUNT`, 2位）、`net_mv`（净价市值, `AMOUNT`, 2位）、`full_cost`（全价成本, `AMOUNT`, 2位）、`net_cost`（净价成本, `AMOUNT`, 2位）、`full_price`（全价, `NAV`, 4位）、`net_price`（净价, `NAV`, 4位）、`interest`（应计利息, `AMOUNT`, 2位）、`gainloss`（估值增值, `AMOUNT`, 2位）、`total_gl`（总损益, `AMOUNT`, 2位）。
- **`ASSET` 粒度（`source_table = 'dwd_ast_info'`）**：
  - `ASSET_ATTR`（证券与分类属性）：`sec_type`（金融产品大类, `TEXT`）、`sec_type2`（二级分类, `TEXT`）、`industry_sw`（申万一级行业, `TEXT`）、`industry_zz`（中债主体行业, `TEXT`）、`customer_name`（发行人名称, `TEXT`）、`trade_market`（交易场所, `TEXT`）、`vdate`（起息日, `DATE`）、`mdate`（到期日, `DATE`）、`rate`（票面利率, `PERCENT`, 2位）。
- **2 套 `SYSTEM` 模板（`module_key = 'holding'`）**：
  1. `持仓核心明细`（`is_system_default = 1`）：`sec_type`、`account_class_type`、`penetrate_type`、`holding_amount`、`full_mv`、`full_cost`、`gainloss`、`total_gl`。
  2. `持仓与证券属性全览`：包含全部 24 个首批持仓与证券指标。

### 3.2 持仓分页稳定排序键

`projectHoldingPage` 强制使用确定性排序防止翻页漂移：
`ORDER BY VALID_DATE DESC, PORT_ID ASC, FULL_MV DESC, SEC_ID ASC, PLAN_AST_ID ASC, SUB_PORT_ID ASC, ACCOUNT_CLASS_TYPE ASC, PENETRATE_TYPE ASC LIMIT :size OFFSET :offset`。

---

## 4. 依赖与防回归约束

- 严禁破坏 `ARCH-08`（仍仅允许 `CkMetricProjector` 注入 `ckNamedParameterJdbcTemplate`）。
- 产品总览现有测试 100% 保持通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3C-1-1 | 重复执行 `07_metric_grain_schema.sql` 与 `08_holding_metric_seed.sql` | 幂等成功，`holding` 24 个指标与 2 套 `SYSTEM` 模板入库 |
| T3C-1-2 | 尝试在 `holding` 模板中传入 `PORTFOLIO` 粒度的 `nav` | 校验失败抛 `BAD_REQUEST` |
| T3C-1-3 | 调用 `projectHoldingPage` 与 `projectAssetZipper` | SQL 严格白名单裁剪且均带 `_sign = 1`，无 `SELECT *`、`FINAL`、`JOIN` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/07_metric_grain_schema.sql
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/08_holding_metric_seed.sql
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```