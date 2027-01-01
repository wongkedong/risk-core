# Phase 3E - Task 2：`analytics/trade` 交易统计与模板明细接口重构

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 重构 `com.risk.analytics.trade`（清理 Phase 1 旧单组合 Demo 接口与冗余 DTO），落地 2 个生产级接口：
   - **卡片 a 交易统计**：`GET /api/analytics/trade/summary`（入参 `portIds`, `startDate`, `endDate`, `dimension`），恒定排除已撤销记录，返回核心 KPI 汇总（笔数、`SUM(LONG_AMOUNT)`、`SUM(LONG_TRAN_FEE + TRAN_COMMISION)`、涉及证券数）、按日成交走势与 5 维度分布（`TRAN_SIDE`、`TRADE_MARKET`、`COUNTER_PARTY`、`SEC_TYPE`、`INDUSTRY_SW`，高基数维度自动 **Top 10 + 其他**）。
   - **卡片 b 资产交易明细**：`GET /api/analytics/trade/records`（入参 `portIds`, `startDate`, `endDate`, `templateId`, `tranSides`, `secKeyword`, `counterParty`, `includeCancelled`, `page`, `size`），通过 `CkMetricProjector` 实现模板驱动动态分页投影 + `dwd_ast_info` 两步内存拼装（补齐 `secName` 与所选 `ASSET` 列）。
2. 抽离无状态纯计算类 `TradeSummaryCalc`（全 `BigDecimal` 汇总、占比计算与 Top-10「其他」归并），补齐单测。

### 不做什么（Out of Scope）
- 严禁调用 `com.risk.analytics.holding` 任何类（`ARCH-01`）。
- 不引入 `sys_dict` 字典翻译。
- 不修改 `frontend/` 代码（归属 Task 3、4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeSummaryDimension.java` | 新增 | 5 维分布枚举（`TRAN_SIDE`, `TRADE_MARKET`, `COUNTER_PARTY`, `SEC_TYPE`, `INDUSTRY_SW`） |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeDailyPointDto.java` | 新增 | 按日走势点（`tranDate`, `tradeCount`, `totalAmount`） |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeDistSliceDto.java` | 新增 | 分布汇总项（`category`, `tradeCount`, `totalAmount`, `totalFee`, `amountRatio`） |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeSummaryDto.java` | 新增 | 交易统计响应（`startDate`, `endDate`, `dimension`, `totalCount`, `totalAmount`, `totalFee`, `secCount`, `dailySeries`, `distributions`） |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeMetricRow.java` | 新增 | 卡片 b 模板明细行（`tradeId`, `portId`, `portName`, `tranDate`, `secId`, `secName`, `items: List<MetricValueItem>`） |
| `backend/src/main/java/com/risk/analytics/trade/service/TradeSummaryCalc.java` | 新增 | 纯计算类：KPI 汇总、内存分类归并、占比计算与 Top-10「其他」归并 |
| `backend/src/main/java/com/risk/analytics/trade/mapper/ck/TradeCkMapper.java` | 修改 | 升级为多组合统计聚合白名单查询（总 KPI、按日聚合、按维度/按 `SEC_ID` 聚合） |
| `backend/src/main/resources/mapper/ck/trade/TradeCkMapper.xml` | 修改 | 白名单聚合 SQL（全带 6 项固定过滤、无 `JOIN`、无 `FINAL`） |
| `backend/src/main/java/com/risk/analytics/trade/service/TradeService.java` | 修改 | 实现 `getTradeSummary` 与 `getTradeRecords`（均走 `assertCanAccessAll` 与 366 天护栏） |
| `backend/src/main/java/com/risk/analytics/trade/controller/TradeController.java` | 修改 | 暴露 `/summary` 与 `/records` |
| `backend/src/test/java/com/risk/analytics/trade/TradeSummaryCalcTest.java` | 新增 | 占比归一化、Top-10 归并与空数据单测 |

---

## 3. 详细技术规格

### 3.1 卡片 a `/summary` 内存归并规则

- 鉴权与护栏：`assertCanAccessAll(portIds)`（1~20 个组合）+ `startDate <= endDate` 且跨度 `<= 366` 天。
- 当 `dimension` 为 `TRAN_SIDE` / `TRADE_MARKET` / `COUNTER_PARTY` 时，直接由 `TradeCkMapper` 单表聚合后交 `TradeSummaryCalc` 计算占比与 Top-10 归并（零 `dwd_ast_info` 查询）。
- 当 `dimension` 为 `SEC_TYPE` / `INDUSTRY_SW` 时，先由 `TradeCkMapper` 按 `SEC_ID` 聚合 `(tradeCount, totalAmount, totalFee)`，再批量调用 `CkMetricProjector.projectAssetZipper` 获取 `dwd_ast_info` 分类并在 Java 内存归并（空值归 `"未分类"`）+ Top-10 归并。

### 3.2 卡片 b `/records` 两步拼装与 `secKeyword` 无 JOIN 预查

- 若传入非空 `secKeyword`：先调用 `CkMetricProjector.findSecIdsByKeyword(secKeyword, startDate, endDate)` 获取匹配 `SEC_ID` 集合（同时保留 `secKeyword` 本身以防代码未入维表）；若维表无匹配且关键字含非代码字符则按代码前缀安全过滤，全程零 CK `JOIN`。
- 调用 `CkMetricProjector.countTradeRows` 与 `projectTradePage` 获取当页 `TradeProjectedRow`。
- 提取当页去重 `secIds` 批量反查 `dwd_ast_info` 补齐 `secName`（缺失回退 `secId`）与模板勾选的 `ASSET` 指标列，按模板顺序组装 `TradeMetricRow` 返回 `PageResult`。

---

## 4. 依赖与防回归约束

- `TradeCkMapper.xml` 必须 100% 通过 `CkMapperLintTest`。
- 严禁出现 `double`/`float` 或 `Map<String, Object>`（`ARCH-04`），严禁引用 `analytics.holding`（`ARCH-01`）。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3E-2-1 | `TradeSummaryCalc` 输入 12 个交易对手聚合行 | 返回前 10 大对手 + `"其他"`，占比之和等于 `1` |
| T3E-2-2 | 调 `/summary` 选 `TRAN_SIDE` 与 `SEC_TYPE` | `TRAN_SIDE` 不查 `dwd_ast_info`；`SEC_TYPE` 内存归并正常返回 |
| T3E-2-3 | 调 `/records` 切换 `includeCancelled=false/true` | 正确控制已撤销记录过滤，且 `secName` 与 `ASSET` 列内存拼装准确 |
| T3E-2-4 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | ArchUnit、SQL Lint 与全量单测全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```