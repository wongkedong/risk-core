# Phase 3B - Task 1：架构白名单演进、指标库物理绑定扩展与首批生产种子

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 同步更新 `AGENTS.md` 与 `.codebuddy/rules/arch.mdc`，新增极窄显式条款：仅允许 `com.risk.platform.metric.projector.CkMetricProjector` 使用 ClickHouse 只读 `NamedParameterJdbcTemplate` 执行受控列投影，其他所有类严禁使用 `JdbcTemplate`。
2. 在 `ArchitectureGuardTest.java` 新增 ArchUnit 规则（`ARCH-08`），强制拦截除 `CkMetricProjector` 之外任何类对 `JdbcTemplate` / `NamedParameterJdbcTemplate` 的依赖。
3. 在 `deploy/mysql/init/` 新增幂等脚本 `05_metric_binding_schema.sql` 与 `06_metric_prod_seed.sql`：
   - 为 `meta_metric` 新增 `metric_kind`、`source_table`、`source_column`、`value_type` 列，并回填 Phase 2C 已有 16 个指标的物理绑定；
   - 精选注册首批约 45 个生产级指标（涵盖 `tag_ptl_info`、`tag_ptl_perform_daily`、`tag_ptl_risk_daily`、`tag_ptl_fin_daily`、`tag_ptl_asset_allt`，百分比默认按小数型 `PERCENT` 配置），并新增 3 套 `SYSTEM` 模板：“收益业绩透视”“风险与久期监控”“大类资产配置”。

### 不做什么（Out of Scope）
- 不实现 `CkMetricProjector` 与 `CkColumnValidator`（归属 Task 2）。
- 不修改 `analytics/overview` 与 `frontend/`（归属 Task 3、4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `AGENTS.md` | 修改 | 在 §3 追加 `CkMetricProjector` 唯一白名单条款 |
| `.codebuddy/rules/arch.mdc` | 修改 | 同步追加受控列投影白名单摘要 |
| `backend/src/test/java/com/risk/arch/ArchitectureGuardTest.java` | 修改 | 新增 `ARCH-08` 规则，禁止非 `CkMetricProjector` 类依赖 `JdbcTemplate` / `NamedParameterJdbcTemplate` |
| `deploy/mysql/init/05_metric_binding_schema.sql` | 新增 | 幂等扩展 `meta_metric` 4 列并回填原有 16 个指标物理绑定 |
| `deploy/mysql/init/06_metric_prod_seed.sql` | 新增 | 幂等插入首批生产宽表指标、`meta_module_metric` 准入与 3 套新 `SYSTEM` 模板 |
| `backend/src/main/java/com/risk/platform/metric/entity/MetaMetricEntity.java` | 修改 | 补充 `metricKind`、`sourceTable`、`sourceColumn`、`valueType` 字段 |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricDefDto.java` | 修改 | 补充 `metricKind`、`sourceTable`、`sourceColumn`、`valueType` 字段 |
| `backend/src/main/resources/mapper/mysql/MetricMetadataMapper.xml` | 修改 | 白名单 SQL 补充查询上述 4 列 |

---

## 3. 详细技术规格

### 3.1 `05_metric_binding_schema.sql` 幂等扩展规范

- 使用存储过程或 `INFORMATION_SCHEMA.COLUMNS` 条件判断安全执行 `ALTER TABLE meta_metric ADD COLUMN`（确保重复执行不报错）：
  - `metric_kind VARCHAR(16) NOT NULL DEFAULT 'DIRECT_COLUMN'`
  - `source_table VARCHAR(64) NOT NULL DEFAULT ''`
  - `source_column VARCHAR(64) NOT NULL DEFAULT ''`
  - `value_type VARCHAR(16) NOT NULL DEFAULT 'DECIMAL'`
- 回填 Phase 2C 已有 16 个指标：
  - `BASE_INFO` 9 列：`source_table = 'dwd_ptl_info'`，对应 `PORT_ID`、`PORT_NAME`、`PORT_TYPE`、`CCY`、`MANAGERS`、`DEAL_DEPT`、`VDATE`、`MDATE`、`PORT_STAT`（`value_type` 为 `TEXT` 或 `DATE`）。
  - `VAL_SUMMARY` 7 列：`source_table = 'dwd_val_summary'`，对应 `NAV`、`LJ_NAV`、`NET_ASSET`、`TOTAL_ASSET`、`TOTAL_LIABILITY`、`SHARES`、`LEVER_RATIO`（`value_type = 'DECIMAL'`）。

### 3.2 `06_metric_prod_seed.sql` 首批精选生产指标（默认小数型 `PERCENT`）

- **`PTL_INFO`（`tag_ptl_info`，`category_name='产品期限与费率'`）**：
  - `ptl_term`（产品期限, `NUMBER`）、`rem_term`（剩余期限, `NUMBER`）、`next_open_days`（距下一开放日天数, `NUMBER`）、`mgt_fee_rate`（管理费率, `PERCENT`）、`custody_fee_rate`（托管费率, `PERCENT`）。
- **`PERF_DAILY`（`tag_ptl_perform_daily`，`category_name='收益与业绩'`，均 `trend_capable=1`）**：
  - `port_return_1d`（当日收益率, `PERCENT`）、`total_return`（当日总收益, `AMOUNT`）、`port_return_1m`（近1月收益率, `PERCENT`）、`port_return_3m`（近3月收益率, `PERCENT`）、`port_return_6m`（近6月收益率, `PERCENT`）、`port_return_1y`（今年以来收益率, `PERCENT`）、`port_return_b`（成立以来收益率, `PERCENT`）、`s_benchmark_return_1y`（今年以来市场基准, `PERCENT`）、`s_excess_return_1y`（今年以来超额收益, `PERCENT`）、`sharpe_1y`（今年以来夏普比, `RATIO`）、`calmar_1y`（今年以来卡玛比, `RATIO`）。
- **`RISK_DAILY`（`tag_ptl_risk_daily`，`category_name='风险与久期'`，均 `trend_capable=1`）**：
  - `ptl_duration`（组合平均久期, `RATIO`）、`dv01`（基点价值 DV01, `AMOUNT`）、`convexity`（凸性, `RATIO`）、`beta`（Beta, `RATIO`）、`max_drawdown_1m`（近1月最大回撤, `PERCENT`）、`max_drawdown_3m`（近3月最大回撤, `PERCENT`）、`max_drawdown_1y`（今年以来最大回撤, `PERCENT`）、`max_drawdown_b`（成立以来最大回撤, `PERCENT`）、`std_1y_n`（今年以来年化波动率, `PERCENT`）、`win_rate_1y`（今年以来胜率, `PERCENT`）。
- **`ALLOC_FIN`（`tag_ptl_fin_daily`，`category_name='大类资产配置(标准)'`，均 `trend_capable=1`）**：
  - `stock_percent`（股票占比, `PERCENT`）、`bond_percent`（债券占比, `PERCENT`）、`fund_percent`（基金占比, `PERCENT`）、`cash_percent`（现金占比, `PERCENT`）、`non_std_percent`（非标占比, `PERCENT`）、`repo_percent`（回购占比, `PERCENT`）。
- **`ALLOC_ALLT`（`tag_ptl_asset_allt`，`category_name='大类资产配置(穿透)'`，仅一级汇总项，`trend_capable=1`）**：
  - `allt_cash_ratio`（现金及活期占比, `PERCENT`）、`allt_deposit_ratio`（定期存款占比, `PERCENT`）、`allt_ncd_ratio`（同业存单占比, `PERCENT`）、`allt_bond_ratio`（债券汇总占比, `PERCENT`）、`allt_non_std_ratio`（非标占比, `PERCENT`）、`allt_equity_ratio`（权益汇总占比, `PERCENT`）、`allt_fund_ratio`（公募基金汇总占比, `PERCENT`）。
  *(注：执行时请对照本机测试 CK `system.columns` 核准上述物理列名，确保 `source_column` 与真实库列名 100% 一致。)*
- **新增 3 套 `SYSTEM` 模板（`module_key = 'overview'`）**：
  1. `收益业绩透视`：选中 `PERF_DAILY` 全部指标，默认趋势 `["port_return_1d","port_return_1y"]`。
  2. `风险与久期监控`：选中 `RISK_DAILY` 全部指标，默认趋势 `["ptl_duration","max_drawdown_1y"]`。
  3. `大类资产配置`：选中 `ALLOC_FIN` 全部指标，默认趋势 `["bond_percent","stock_percent","cash_percent"]`。

---

## 4. 依赖与防回归约束

- `ArchitectureGuardTest` 新增的 `ARCH-08` 必须严格限定包路径与类名，严禁放宽对 `analytics` 或其他 `platform` 类的限制。
- 现有 `MetricTemplateServiceTest` 与全部后端测试必须保持全绿。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3B-1-1 | 重复执行 `05_metric_binding_schema.sql` 与 `06_metric_prod_seed.sql` 两次 | 幂等成功无报错，`meta_metric` 全量含物理绑定，新增 3 套 `SYSTEM` 模板 |
| T3B-1-2 | 运行 `ArchitectureGuardTest` | `ARCH-08` 通过；若临时在任意 Controller/Service 注入 `JdbcTemplate` 会立即失败 |
| T3B-1-3 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈门禁通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 幂等导入 MySQL 迁移与生产种子
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/05_metric_binding_schema.sql
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/06_metric_prod_seed.sql

# 2. 全栈门禁自检
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```