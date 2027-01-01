# Phase 3D - Task 2：卡片 d「持仓变动」双截面 Diff 与直投交易下钻接口

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.analytics.holding` 落地卡片 d 上半区接口 `GET /api/analytics/holding/changes`（入参 `portIds`, `startDate`, `endDate`, `penetrationMode`, `dimension`）：
   - 分别查询 `startDate` 与 `endDate` 两个截面的持仓数据，内存匹配分类属性后，由纯计算类 `HoldingChangeCalc` 计算每类资产的期初市值/占比、期末市值/占比、市值变动、变动幅度与占比变动（全 `BigDecimal`），默认按市值变动绝对值降序排列。
2. 在 `com.risk.analytics.holding` 内部新增独立只读 `HoldingTradeCkMapper` + `HoldingTradeCkMapper.xml`（**绝不引用 `analytics.trade`**），落地卡片 d 下半区接口 `GET /api/analytics/holding/change-trades`（入参 `portIds`, `startDate`, `endDate`, `dimension`, `category`, `page`, `size`）：
   - 严格过滤闭区间 `[startDate, endDate]`、`_sign = 1`、`TRAN_SIDE LIKE 'T%'`、`SEC_ID IS NOT NULL AND SEC_ID != ''`、`(IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`；
   - 两步内存分类路由（零 CK `JOIN`），并顺带回填 `dwd_ast_info` 证券名称（缺失回退 `SEC_ID`），交易方向/市场/币种码值直出，强制 `LIMIT/OFFSET` 分页。
3. 编写 `HoldingChangeCalcTest` 与更新 `AnalyticsSlicesTest`，覆盖双截面 Diff 精度、空 `matchedSecIds` 短路、撤销记录排除与 `ArchUnit` 零跨切片验证。

### 不做什么（Out of Scope）
- 不引入 `sys_dict` 字典翻译与 MySQL 迁移脚本（码值直出）。
- 不修改 `analytics/trade` 与 `frontend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingChangeItemDto.java` | 新增 | 单分类变动 DTO（`category`, `startMv`, `startRatio`, `endMv`, `endRatio`, `mvChange`, `mvChangePct`, `ratioChange`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingChangeDto.java` | 新增 | 变动汇总响应 DTO（`startDate`, `endDate`, `penetrationMode`, `dimension`, `totalStartMv`, `totalEndMv`, `totalMvChange`, `items`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingChangeTradeRowDto.java` | 新增 | 直投交易下钻行 DTO（`tradeId`, `portId`, `portName`, `secId`, `secName`, `tranDate`, `settleDate`, `tranSide`, `tradeMarket`, `curCode`, `longQuantity`, `netPrice`, `fullPrice`, `longAmount`, `longTranFee`, `tranCommision`, `counterParty`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingChangeCalc.java` | 新增 | 纯计算类：双截面按分类内存 Diff（`BigDecimal` 精度与除零保护） |
| `backend/src/main/java/com/risk/analytics/holding/mapper/ck/HoldingTradeCkMapper.java` | 新增 | 切片内独立只读交易 Mapper（去重 `SEC_ID` 查询、总数统计与分页明细） |
| `backend/src/main/resources/mapper/ck/holding/HoldingTradeCkMapper.xml` | 新增 | 白名单 SQL（全带 6 项固定过滤、强制 `LIMIT/OFFSET`、无 `JOIN`、无 `FINAL`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingChangeService.java` | 新增 | 独立 Service 承接 `/changes` 与 `/change-trades`，防止 `HoldingService` 突破 300 行软上限 |
| `backend/src/main/java/com/risk/analytics/holding/controller/HoldingController.java` | 修改 | 注入 `HoldingChangeService`，暴露 `/changes` 与 `/change-trades` |
| `backend/src/test/java/com/risk/analytics/holding/HoldingChangeCalcTest.java` | 新增 | 双截面新增/清仓分类、除零保护与排序单测 |

---

## 3. 详细技术规格

### 3.1 `HoldingChangeCalc` 变动计算口径

- 对期初与期末并集中的所有分类逐项计算：
  - `mvChange = endMv - startMv`
  - `mvChangePct = startMv.compareTo(ZERO) == 0 ? null : mvChange / startMv`（scale 6，`HALF_UP`；期初为 0 时返回 `null`，前端展示 `--`）
  - `ratioChange = endRatio - startRatio`（scale 6）
- 默认按 `mvChange.abs()` 降序排列。

### 3.2 `HoldingTradeCkMapper.xml` 白名单列与分页排序

- 查询列严格锚定 `dwd_trn_trade` 真实 DDL：`TRADE_ID, PORT_ID, SEC_ID, TRAN_DATE, SETTLE_DATE, TRAN_SIDE, TRADE_MARKET, CUR_CODE, LONG_QUANTITY, NET_PRICE, FULL_PRICE, LONG_AMOUNT, LONG_TRAN_FEE, TRAN_COMMISION, COUNTER_PARTY`。
- 固定前置 `WHERE` 条件：`PORT_ID IN (...) AND TRAN_DATE BETWEEN #{startDate} AND #{endDate} AND _sign = 1 AND TRAN_SIDE LIKE 'T%' AND SEC_ID IS NOT NULL AND SEC_ID != '' AND (IS_CANCEL IS NULL OR IS_CANCEL NOT IN ('1', 'Y'))`。
- 分页排序：`ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT #{size} OFFSET #{offset}`。
- 两步分类过滤后若 `matchedSecIds` 为空，直接返回 `PageResult.empty(page, size)`，不发分页 SQL。

---

## 4. 依赖与防回归约束

- 严禁 `analytics.holding` 出现任何 `com.risk.analytics.trade` 导入（`ARCH-01`）。
- `HoldingTradeCkMapper.xml` 必须 100% 通过 `CkMapperLintTest`。
- 严格通过 `PortfolioAccessPolicy.assertCanAccessAll(portIds)` 与 `<= 366` 天跨度校验。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3D-2-1 | 期初有 A 类、期末新增 B 类且清仓 A 类 | `HoldingChangeCalc` 正确输出 A/B 两行，B 类 `mvChangePct == null`，按变动绝对值降序 |
| T3D-2-2 | 调 `/change-trades` 匹配到 0 只证券 | 直接短路返回空页，不触发明细分页 SQL |
| T3D-2-3 | 调 `/change-trades` 查 `SEC_TYPE` 分类 | 返回过滤后 `TRAN_SIDE LIKE 'T%'` 且排除撤销的直投交易，回填 `secName`（缺失回退 `secId`） |
| T3D-2-4 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | ArchUnit 切片隔离、SQL Lint 与全量单测全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```