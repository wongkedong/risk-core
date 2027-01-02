# Phase 3D - Task 1：卡片 c「持仓时序」后端聚合接口与 Top-10 归并引擎

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.analytics.holding` 落地 `GET /api/analytics/holding/series` 接口（入参 `portIds`, `startDate`, `endDate`, `penetrationMode`, `dimension`）。
2. 在 `HoldingCkMapper` / `HoldingCkMapper.xml` 新增按日聚合白名单查询：按 `(VALID_DATE, SEC_ID)`（或当维度为 `ACCOUNT_CLASS_TYPE` / `CURRENCY` 时直接按维度列）汇总 `vw_tag_val_pt_detail` 的 `FULL_MV`（过滤 `_sign = 1` 与四态 `PENETRATE_TYPE`）。
3. 新增无状态纯计算类 `HoldingSeriesCalc`：
   - 内存按日拉链匹配 `dwd_ast_info` 分类（缺失归 `"未分类"`）；
   - 计算每日总全价市值与各分类市值、占比（`BigDecimal`，scale 6）；
   - 按期末日（最后一个有数日期）市值降序保留 **Top 10** 分类，其余分类自动合并为 `"其他"`，输出对齐日期轴 `dates` 的强类型序列列表。
4. 编写 `HoldingSeriesCalcTest` 覆盖占比归一化、Top-10 归并、空数据短路与 366 天跨度拦截。

### 不做什么（Out of Scope）
- 不实现卡片 d（持仓变动与交易下钻，归属 Task 2）。
- 不修改 `frontend/` 代码（归属 Task 3、4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingSeriesDailyRow.java` | 新增 | CK 按日聚合行映射 DTO（`bizDate`, `secId`, `accountClassType`, `currency`, `fullMv`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingSeriesItemDto.java` | 新增 | 单分类时序序列 DTO（`category`, `mvValues: List<BigDecimal>`, `ratioValues: List<BigDecimal>`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingSeriesDto.java` | 新增 | 时序响应 DTO（`startDate`, `endDate`, `penetrationMode`, `dimension`, `dates`, `totalMvValues`, `series`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingSeriesCalc.java` | 新增 | 纯计算类：拉链分类映射、按日汇总、占比计算与 Top-10「其他」归并 |
| `backend/src/main/java/com/risk/analytics/holding/mapper/ck/HoldingCkMapper.java` | 修改 | 新增 `selectDailyMvForSeries` 方法 |
| `backend/src/main/resources/mapper/ck/holding/HoldingCkMapper.xml` | 修改 | 白名单聚合 SQL（`GROUP BY VALID_DATE, SEC_ID, ACCOUNT_CLASS_TYPE, CURRENCY`，带 `_sign = 1`、无 `JOIN`、无 `FINAL`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingService.java` | 修改 | 新增 `getHoldingSeries(...)`（鉴权 + 366 天护栏 + 按需反查 `dwd_ast_info` + 委派 `HoldingSeriesCalc`） |
| `backend/src/main/java/com/risk/analytics/holding/controller/HoldingController.java` | 修改 | 新增 `GET /api/analytics/holding/series` |
| `backend/src/test/java/com/risk/analytics/holding/HoldingSeriesCalcTest.java` | 新增 | 每日占比和为 1、超过 10 类自动归并「其他」、空输入短路单测 |

---

## 3. 详细技术规格

### 3.1 防守与查询链路

- 鉴权与护栏：`portfolioAccessPolicy.assertCanAccessAll(portIds)`（1~20 个组合）；校验 `startDate <= endDate` 且 `ChronoUnit.DAYS.between(startDate, endDate) <= 366`，否则抛 `BAD_REQUEST`。
- 查询 `HoldingCkMapper.selectDailyMvForSeries(portIds, startDate, endDate, penetrationMode.penetrateTypes())`；若返回为空，直接返回空 `dates` 与空 `series`。
- 仅当 `dimension` 来自 `dwd_ast_info`（`SEC_TYPE` / `SEC_TYPE2` / `INDUSTRY_SW`）时，提取去重 `secIds` 并调用 `CkMetricProjector.projectAssetZipper(secIds, startDate, endDate, ...)`；若为 `ACCOUNT_CLASS_TYPE` 或 `CURRENCY`，跳过 `dwd_ast_info` 查询。

### 3.2 `HoldingSeriesCalc` Top-10 归并规则

- 常量 `MAX_CATEGORIES = 10`、`OTHER_CATEGORY = "其他"`。
- 以全局升序唯一 `dates` 中最后一天各分类市值降序排序（若最后一天全为 0，则按全区间累计市值降序）：前 10 个分类保留原名，第 11 名及以后全部累加合并至 `"其他"`。
- 每日 `ratio = categoryMv / dayTotalMv`（`RoundingMode.HALF_UP`, scale 6；`dayTotalMv == 0` 时填 `BigDecimal.ZERO`）。

---

## 4. 依赖与防回归约束

- `HoldingCkMapper.xml` 必须 100% 通过 `CkMapperLintTest`（禁 `SELECT *`、`FINAL`、`JOIN`）。
- 严禁使用 `double`/`float` 或 `Map<String, Object>`（`ARCH-04`）。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3D-1-1 | 输入 12 个分类的多日数据给 `HoldingSeriesCalc` | 返回 11 条序列（前 10 类 + `"其他"`），每日各分类 `ratio` 之和等于 `1` |
| T3D-1-2 | 传入跨度 400 天或 21 个组合调 `/series` | 抛 `BizException(ErrorCode.BAD_REQUEST)` |
| T3D-1-3 | 使用 `CURRENCY` 维度调 `/series` | 不触发 `dwd_ast_info` 查询，正常返回各币种时序 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```