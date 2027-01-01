# Phase 3C - Task 2：`analytics/holding` 四态穿透、资产配置与全量资产接口

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.analytics.holding` 落地强类型枚举 `PenetrationMode`（`DIRECT`/`SELF_ONLY`/`OUTSOURCED_ONLY`/`FULL`）与 `AllocationDimension`（`SEC_TYPE`/`SEC_TYPE2`/`INDUSTRY_SW`/`ACCOUNT_CLASS_TYPE`/`CURRENCY`）。
2. 重构并直接演进 `HoldingController` / `HoldingService`（清理旧单组合 Demo 接口），提供 3 个生产级接口：
   - **卡片 a 汇总**：`GET /api/analytics/holding/allocation`（入参 `portIds`, `bizDate`, `penetrationMode`, `dimension`），返回各分类全价市值、占总持仓市值比、证券条数及总全价市值。
   - **卡片 a 明细**：`GET /api/analytics/holding/allocation/details`（入参 `portIds`, `bizDate`, `penetrationMode`, `dimension`, `category`(可选联动过滤), `page`, `size`），返回分页持仓详情，包含**占总持仓市值比（`mvRatio`）**与**占组合净资产比（`navRatio`）**。
   - **卡片 b 全量资产**：`GET /api/analytics/holding/full-assets`（入参 `portIds`, `startDate`, `endDate`, `penetrationMode`, `templateId`, `page`, `size`），通过 `CkMetricProjector` 实现模板驱动的 `产品 × 日期 × 资产` 分页动态投影（`HOLDING` + `ASSET` 内存按日拉链拼装）。
3. 抽离无状态纯计算类 `HoldingAllocationCalc`（全 `BigDecimal` 分类聚合与占比计算），补齐单测。

### 不做什么（Out of Scope）
- 不实现卡片 c（持仓时序）与卡片 d（持仓变动）接口（归属 Phase 3D）。
- 不修改 `frontend/` 代码（归属 Task 3、4）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/analytics/holding/dto/PenetrationMode.java` | 新增 | 四态穿透枚举及 `penetrateTypes()` 映射 |
| `backend/src/main/java/com/risk/analytics/holding/dto/AllocationDimension.java` | 新增 | 5 种资产分类维度枚举 |
| `backend/src/main/java/com/risk/analytics/holding/dto/AllocationSliceDto.java` | 新增 | 分类汇总项（`category`, `fullMv`, `mvRatio`, `holdingCount`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingAllocationDto.java` | 新增 | 资产配置汇总响应（`bizDate`, `penetrationMode`, `dimension`, `totalFullMv`, `slices`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/HoldingDetailRowDto.java` | 新增 | 持仓详情行（含 `portId`, `portName`, `secId`, `secName`, `category`, `accountClassType`, `penetrateType`, `holdingAmount`, `fullMv`, `fullCost`, `gainloss`, `mvRatio`, `navRatio`） |
| `backend/src/main/java/com/risk/analytics/holding/dto/FullAssetMetricRow.java` | 新增 | 卡片 b 动态模板行（`portId`, `portName`, `bizDate`, `secId`, `secName`, `items: List<MetricValueItem>`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingAllocationCalc.java` | 新增 | 纯计算类：拉链匹配、分类聚合、`mvRatio` 与 `navRatio` 精确 `BigDecimal` 计算 |
| `backend/src/main/java/com/risk/analytics/holding/mapper/ck/HoldingCkMapper.java` | 修改 | 升级为多组合四态穿透白名单查询 + 组合当日 `dwd_val_summary.NET_ASSET` 批量点查 |
| `backend/src/main/resources/mapper/ck/holding/HoldingCkMapper.xml` | 修改 | 白名单 SQL（全带 `_sign = 1`、无 `JOIN`、无 `FINAL`） |
| `backend/src/main/java/com/risk/analytics/holding/service/HoldingService.java` | 修改 | 实现 `getAllocation`、`getAllocationDetails`、`getFullAssets`（均走 `assertCanAccessAll`） |
| `backend/src/main/java/com/risk/analytics/holding/controller/HoldingController.java` | 修改 | 暴露上述 3 个接口 |
| `backend/src/test/java/com/risk/analytics/holding/HoldingAllocationCalcTest.java` | 新增 | 分类聚合、占比和为 1、净资产为空返回 `null` 单测 |

---

## 3. 详细技术规格

### 3.1 卡片 a：资产配置与联动持仓详情

- 权限与边界：`portfolioAccessPolicy.assertCanAccessAll(portIds)`（1~20 个组合）。
- 数据拼装流程（零 CK `JOIN`）：
  1. 查 `vw_tag_val_pt_detail` 当日该穿透模式下的持仓列表（白名单列）。
  2. 若 `dimension` 来自 `dwd_ast_info`（`SEC_TYPE` / `SEC_TYPE2` / `INDUSTRY_SW`），提取去重 `SEC_ID` 列表调用 `CkMetricProjector.projectAssetZipper(secIds, bizDate, bizDate, ...)` 内存匹配分类，空值统一归为 `"未分类"`。
  3. `/allocation`：调用 `HoldingAllocationCalc.aggregate(...)` 按 `fullMv` 降序汇总，分母为 `totalFullMv = SUM(FULL_MV)`。
  4. `/allocation/details`：先按 `category`（若非空）过滤，再批量查询各 `portId` 当日 `dwd_val_summary.NET_ASSET` 计算每行 `navRatio = fullMv / netAsset`（`RoundingMode.HALF_UP`, scale 6），内存分页返回 `PageResult<HoldingDetailRowDto>`。

### 3.2 卡片 b：全量资产（`GET /api/analytics/holding/full-assets`）

- 防守校验：`assertCanAccessAll(portIds)`、`startDate <= endDate` 且跨度 `<= 366` 天、`1 <= size <= 200`。
- 执行链路：
  1. `ResolvedTemplate tpl = metricTemplateService.resolveTemplate("holding", templateId)`。
  2. 按模板拆出 `HOLDING` 指标列与 `ASSET` 指标列，调用 `CkMetricProjector.countHoldingRows` 与 `projectHoldingPage` 获取当页持仓行。
  3. 仅当模板勾选了 `ASSET` 指标列时，提取当页去重 `secIds` 与 `[minDate, maxDate]` 调用 `CkMetricProjector.projectAssetZipper`，在 Java 内存按每行 `bizDate` 匹配 `startDate <= bizDate <= endDate` 并按模板顺序组装 `FullAssetMetricRow`。

---

## 4. 依赖与防回归约束

- 严禁 `analytics.holding` 导入 `analytics.overview` 或 `analytics.trade`（`ARCH-01`）。
- 严禁任何 `double`/`float` 或 `Map<String, Object>`（`ARCH-04`）。
- `HoldingCkMapper.xml` 必须 100% 通过 `CkMapperLintTest`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3C-2-1 | `PenetrationMode` 四态枚举映射验证 | 分别精确对应 `00/01/02`、`00/11/02`、`00/01/12`、`00/11/12` |
| T3C-2-2 | 调用 `/allocation` 切换 `SEC_TYPE` 与 `ACCOUNT_CLASS_TYPE` | 正确按维度汇总 `fullMv` 与 `mvRatio`，空分类归入 `"未分类"` |
| T3C-2-3 | 调用 `/allocation/details` 传入 `category` | 仅返回该分类持仓明细，且同时返回 `mvRatio` 与 `navRatio`（净资产缺失时 `navRatio == null`） |
| T3C-2-4 | 调用 `/full-assets` 使用仅含 `HOLDING` 列的模板 | 不触发 `dwd_ast_info` 拉链查询，正常分页返回 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```