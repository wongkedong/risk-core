# Phase 3E - Task 1：`TRADE` 粒度扩展、`CkMetricProjector` 交易投影与指标种子

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增幂等脚本 `09_trade_metric_seed.sql`：
   - 注册约 22 个 `TRADE` 粒度精选指标（`source_table = 'dwd_trn_trade'`，`trend_capable = 0`）；
   - 将 Phase 3C 已入库的 `ASSET` 粒度指标（`sec_type`、`sec_type2`、`industry_sw`、`industry_zz`、`customer_name`、`trade_market`、`vdate`、`mdate`、`rate`）直接授权至 `meta_module_metric`（`module_key = 'trade'`，零重复定义）；
   - 预置 3 套 `SYSTEM` 模板（`module_key = 'trade'`）：“标准成交明细”（默认）、“债券收益与结算”、“税费成本拆解”。
2. 在 `RegisteredCkTable` 新增 `DWD_TRN_TRADE`（`dwd_trn_trade`），在 `MetricTemplateService` 的模块允许粒度白名单中新增 `trade -> {TRADE, ASSET}`。
3. 扩展 `CkMetricProjector`（保持 `ARCH-08` 唯一受控 `JdbcTemplate` 白名单），新增交易动态投影能力：
   - `countTradeRows(TradeProjectionQuery query)`
   - `projectTradePage(TradeProjectionQuery query, List<MetricDefDto> tradeMetrics, int page, int size)`
   - `findSecIdsByKeyword(String keyword, LocalDate minDate, LocalDate maxDate)`（供 `secKeyword` 模糊匹配 `dwd_ast_info` 证券代码/简称，严禁 CK `JOIN`）。
4. 补充单元测试覆盖 `trade` 模块粒度越界校验、`includeCancelled` 开关 SQL 断言与白名单列裁剪。

### 不做什么（Out of Scope）
- 不改造 `analytics/trade` 业务接口（归属 Task 2）。
- 不修改 `analytics/overview`、`analytics/holding` 与 `frontend/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/09_trade_metric_seed.sql` | 新增 | `TRADE` 粒度精选指标、`ASSET` 复用授权与 3 套 `SYSTEM` 模板 |
| `backend/src/main/java/com/risk/platform/metric/projector/RegisteredCkTable.java` | 修改 | 新增 `DWD_TRN_TRADE` 枚举 |
| `backend/src/main/java/com/risk/platform/metric/service/MetricTemplateService.java` | 修改 | 模块粒度白名单新增 `trade -> {TRADE, ASSET}` |
| `backend/src/main/java/com/risk/platform/metric/projector/TradeProjectionQuery.java` | 新增 | 强类型交易投影查询条件（`portIds`, `startDate`, `endDate`, `tranSides`, `matchedSecIds`, `counterPartyKeyword`, `includeCancelled`） |
| `backend/src/main/java/com/risk/platform/metric/projector/TradeProjectedRow.java` | 新增 | 交易投影强类型行（`tradeId`, `portId`, `tranDate`, `secId`, `items: List<MetricValueItem>`） |
| `backend/src/main/java/com/risk/platform/metric/projector/CkMetricProjector.java` | 修改 | 新增交易总数、分页动态投影与证券关键字预查（若逼近 300 行可抽纯 SQL 拼接 helper 至同包） |
| `backend/src/test/java/com/risk/platform/metric/CkMetricProjectorTest.java` | 修改 | 补充交易投影 SQL 断言、`includeCancelled` 开关与粒度拦截单测 |

---

## 3. 详细技术规格

### 3.1 `09_trade_metric_seed.sql` 首批 `TRADE` 精选指标（`source_table = 'dwd_trn_trade'`）

- **`TRADE_BASIC`（交易核心）**：`trade_id`（交易号, `TEXT`）、`settle_date`（结算日期, `DATE`）、`tran_side`（交易方向, `TEXT`）、`trade_market_trd`（交易场所, `TEXT`, 列 `TRADE_MARKET`）、`cur_code`（币种, `TEXT`）、`counter_party`（交易对手, `TEXT`）、`trader_name`（交易员, `TEXT`）、`is_cancel`（是否撤销, `TEXT`）。
- **`TRADE_EXEC`（成交与价格）**：`long_quantity`（交易数量, `NUMBER`, 2位）、`net_price`（交易净价, `NAV`, 4位）、`full_price`（交易全价, `NAV`, 4位）、`price_yield`（成交收益率, `PERCENT`, 4位）、`long_principal`（交易本金, `AMOUNT`, 2位）、`long_interest`（交易计提利息, `AMOUNT`, 2位）、`long_amount`（交易金额, `AMOUNT`, 2位）、`cprice_amt`（净价总额, `AMOUNT`, 2位）、`fprice_amt`（全价总额, `AMOUNT`, 2位）。
- **`TRADE_FEE`（费用与税费）**：`long_tran_fee`（买入交易费用, `AMOUNT`, 2位）、`tran_commision`（交易佣金, `AMOUNT`, 2位）、`f_yhs`（印花税, `AMOUNT`, 2位）、`f_jsf`（经手费, `AMOUNT`, 2位）、`f_ghf`（过户费, `AMOUNT`, 2位）、`f_jsfwf`（结算服务费, `AMOUNT`, 2位）。
- **3 套 `SYSTEM` 模板（`module_key = 'trade'`）**：
  1. `标准成交明细`（`is_system_default = 1`）：`tran_side`、`sec_type`、`long_quantity`、`full_price`、`long_amount`、`long_tran_fee`、`tran_commision`、`counter_party`、`settle_date`。
  2. `债券收益与结算`：`tran_side`、`sec_type`、`industry_zz`、`net_price`、`full_price`、`price_yield`、`long_principal`、`long_interest`、`long_amount`、`settle_date`、`counter_party`。
  3. `税费成本拆解`：`tran_side`、`long_amount`、`long_tran_fee`、`tran_commision`、`f_yhs`、`f_jsf`、`f_ghf`、`f_jsfwf`。

### 3.2 交易投影分页与过滤规范

- 固定前置条件：`PORT_ID IN (:portIds) AND TRAN_DATE BETWEEN :startDate AND :endDate AND _sign = 1 AND TRAN_SIDE LIKE 'T%' AND SEC_ID IS NOT NULL AND SEC_ID != ''`。
- `includeCancelled == false` 时追加 `AND (IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`。
- 固定排序：`ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT :size OFFSET :offset`。

---

## 4. 依赖与防回归约束

- 严格遵守 `ARCH-08`（仅 `CkMetricProjector` 可注入 `ckNamedParameterJdbcTemplate`）。
- 既有 `overview` 与 `holding` 测试 100% 保持通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3E-1-1 | 重复执行 `09_trade_metric_seed.sql` 两次 | 幂等成功，`trade` 模块含 `TRADE` + 复用 `ASSET` 指标与 3 套 `SYSTEM` 模板 |
| T3E-1-2 | 尝试在 `trade` 模板中传入 `PORTFOLIO` 粒度的 `nav` | 校验失败抛 `BAD_REQUEST` |
| T3E-1-3 | `includeCancelled = false` 与 `true` 分别调 `projectTradePage` | SQL 准确切换 `IS_CANCEL` 条件，严格白名单列裁剪且带 `LIMIT/OFFSET` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/09_trade_metric_seed.sql
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```