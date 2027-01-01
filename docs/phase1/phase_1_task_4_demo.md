# Phase 1 - Task 4：组合分析三垂直切片基础 Demo（overview / holding / trade）

## 1. 任务目标与严格边界

### 做什么（In Scope）
严格按照 Phase 0 的**业务垂直切片规范**，在 `com.risk.analytics` 下创建三个互相完全隔离的独立切片，完成组合分析单表基础查数 Demo：
1. **产品总览切片（`com.risk.analytics.overview`）**：直查 `dwd_val_summary`，提供单日基础净值/规模卡片 + 区间净值序列。
2. **持仓分析切片（`com.risk.analytics.holding`）**：直查 `vw_tag_val_pt_detail`，提供单日基础持仓明细 + `PENETRATE_TYPE` 真实枚举探测。
3. **交易分析切片（`com.risk.analytics.trade`）**：直查 `dwd_trn_trade`，提供强制组合 + 日期区间 + 分页保护的基础交易流水。

### 不做什么（Out of Scope）
- 三个切片之间**严禁任何互相 import**（由 `ARCH-02` 自动拦截）。
- 不查 `tag_ptl_perform_daily`、`tag_ptl_risk_daily`、`tag_ptl_fin_daily`、`tag_ptl_asset_allt`。
- 不做 `dwd_ast_info`/`tag_ast_info` 跨表拼装、多维分组汇总、买卖汇总与导出。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/overview/dto/OverviewSummaryDto.java` | 新增 | 产品总览单日 DTO（全 `BigDecimal`） |
| `backend/src/main/java/com/risk/analytics/overview/dto/NavPointDto.java` | 新增 | 净值序列单点 DTO |
| `backend/src/main/java/com/risk/analytics/overview/mapper/ck/OverviewCkMapper.java` | 新增 | `dwd_val_summary` CK Mapper |
| `backend/src/main/resources/mapper/ck/overview/OverviewCkMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/analytics/overview/service/OverviewService.java` | 新增 | 权限校验 + 参数防守 + 查询编排 |
| `backend/src/main/java/com/risk/analytics/overview/controller/OverviewController.java` | 新增 | `/api/analytics/overview/**` |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingItemDto.java` | 新增 | 持仓明细 DTO（全 `BigDecimal`） |
| `backend/src/main/java/com/risk/analytics/holding/mapper/ck/HoldingCkMapper.java` | 新增 | `vw_tag_val_pt_detail` CK Mapper |
| `backend/src/main/resources/mapper/ck/holding/HoldingCkMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingService.java` | 新增 | 权限校验 + 参数防守 + 查询编排 |
| `backend/src/main/java/com/risk/analytics/holding/controller/HoldingController.java` | 新增 | `/api/analytics/holdings/**` |
| `backend/src/main/java/com/risk/analytics/trade/dto/TradeItemDto.java` | 新增 | 交易流水 DTO（全 `BigDecimal`） |
| `backend/src/main/java/com/risk/analytics/trade/mapper/ck/TradeCkMapper.java` | 新增 | `dwd_trn_trade` CK Mapper |
| `backend/src/main/resources/mapper/ck/trade/TradeCkMapper.xml` | 新增 | 白名单 SQL（强制 `LIMIT` + `TRAN_DATE IS NOT NULL`） |
| `backend/src/main/java/com/risk/analytics/trade/service/TradeService.java` | 新增 | 权限校验 + 区间与分页防守 + 查询编排 |
| `backend/src/main/java/com/risk/analytics/trade/controller/TradeController.java` | 新增 | `/api/analytics/trades` |
| `backend/src/test/java/com/risk/analytics/AnalyticsSlicesTest.java` | 新增 | 三切片参数边界、权限拦截、正常/空返回单测 |

---

## 3. 详细技术规格

### 3.1 切片一：产品总览（`analytics.overview` → `dwd_val_summary`）

1. **`GET /api/analytics/overview/summary?portId={portId}&bizDate={yyyy-MM-dd}`**
   - `OverviewService` 前置调用 `portfolioAccessPolicy.assertReadable(portId)`。
   - 白名单列：`PORT_ID`, `VALID_DATE`, `NAV`, `LJ_NAV`, `NET_ASSET`, `TOTAL_ASSET`, `TOTAL_LIABILITY`, `SHARES`, `LEVER_RATIO`, `CCY`。
   - 条件：`WHERE PORT_ID = #{portId} AND VALID_DATE = #{bizDate} LIMIT 1`；无数据时返回 `Result.ok(null)`。
2. **`GET /api/analytics/overview/nav-series?portId={portId}&startDate={yyyy-MM-dd}&endDate={yyyy-MM-dd}`**
   - 校验：`startDate <= endDate` 且跨度 `<= 1096` 天，否则抛 `BizException(ErrorCode.BAD_REQUEST, ...)`。
   - 白名单列：`VALID_DATE`, `NAV`, `LJ_NAV`, `NET_ASSET`，按 `VALID_DATE ASC` 排序。

### 3.2 切片二：持仓分析（`analytics.holding` → `vw_tag_val_pt_detail`）

1. **`GET /api/analytics/holdings/penetrate-types?portId={portId}&bizDate={yyyy-MM-dd}`**
   - `HoldingService` 前置调用 `portfolioAccessPolicy.assertReadable(portId)`。
   - SQL：`SELECT DISTINCT PENETRATE_TYPE FROM vw_tag_val_pt_detail WHERE PORT_ID = #{portId} AND VALID_DATE = #{bizDate} ORDER BY PENETRATE_TYPE ASC`。
2. **`GET /api/analytics/holdings?portId={portId}&bizDate={yyyy-MM-dd}&penetrateType={可选}`**
   - 白名单列：`PORT_ID`, `VALID_DATE`, `SEC_ID`, `SEC_NAME`, `PENETRATE_TYPE`, `ACCOUNT_CLASS_TYPE`, `HOLDING_AMOUNT`, `FULL_PRICE`, `FULL_MV`, `NET_COST`, `TOTAL_GL`, `UR_GL`, `R_GL`, `CCY`。
   - 条件：`WHERE PORT_ID = #{portId} AND VALID_DATE = #{bizDate}`（`penetrateType` 非空时追加过滤），按 `FULL_MV DESC LIMIT 5000`。

### 3.3 切片三：交易分析（`analytics.trade` → `dwd_trn_trade`）

1. **`GET /api/analytics/trades?portId={portId}&startDate={yyyy-MM-dd}&endDate={yyyy-MM-dd}&page=1&size=50`**
   - `TradeService` 前置调用 `portfolioAccessPolicy.assertReadable(portId)`。
   - 参数防守：`startDate <= endDate` 且跨度 `<= 366` 天；`page >= 1` 且 `1 <= size <= 200`，违规则抛 `BAD_REQUEST`。
   - 白名单列：`TRADE_ID`, `PORT_ID`, `TRAN_DATE`, `SEC_ID`, `TRAN_SIDE`, `LONG_QUANTITY`, `FULL_PRICE`, `LONG_AMOUNT`, `LONG_TRAN_FEE`, `TRAN_COMMISION`, `TRAN_STATUS`, `DEAL_DEP`。
   - 过滤条件：`WHERE PORT_ID = #{portId} AND TRAN_DATE IS NOT NULL AND TRAN_DATE >= #{startDate} AND TRAN_DATE <= #{endDate}`。
   - 明细 SQL 必须包含 `ORDER BY TRAN_DATE DESC, TRADE_ID DESC LIMIT #{size} OFFSET #{offset}`（遵守 `SQL-03`），返回 `Result<PageResult<TradeItemDto>>`。

---

## 4. 依赖与防回归约束

- 三个切片必须独立通过 `ARCH-02`（切片零互调）、`ARCH-03`（禁连 MySQL）、`ARCH-04`（零浮点/禁返 `Map`）、`ARCH-05`（注入 `PortfolioAccessPolicy`）与 `SQL-01`~`SQL-03` 全部门禁检查。
- 单个源文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4-1 | 无权 `portId` 调用任意切片接口 | 抛出 `BizException(ErrorCode.FORBIDDEN)`，不触发 CK Mapper |
| T4-2 | 产品总览单日无数据 | HTTP 200，`data == null` |
| T4-3 | 净值曲线跨度 > 1096 天 | HTTP 400，`BAD_REQUEST` |
| T4-4 | 持仓明细传/不传 `penetrateType` | 均正常返回按 `FULL_MV DESC` 排序列表 |
| T4-5 | 交易流水跨度 > 366 天或 `size > 200` | HTTP 400，`BAD_REQUEST` |
| T4-6 | 执行 `./scripts/arch-check.sh` | 全部单测 + ArchUnit + CK SQL Lint + 行数检查全绿通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 运行 Phase 0 一键架构与全量测试自检
./scripts/arch-check.sh

# 2. 启动服务并连接测试 CK 后执行端到端冒烟（替换 TOKEN、PORT_ID、BIZ_DATE）
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/meta/portfolios"
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/analytics/overview/summary?portId=$PORT_ID&bizDate=$BIZ_DATE"
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/analytics/holdings?portId=$PORT_ID&bizDate=$BIZ_DATE"
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/analytics/trades?portId=$PORT_ID&startDate=2026-01-01&endDate=$BIZ_DATE&page=1&size=20"
```