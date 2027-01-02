# Phase 4C - Task 1：台账双态表结构、`CkSqlLinter` 与管理端编排 API

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增幂等脚本 `12_sql_report_schema.sql`：
   - 建表 `sys_report_def`（工作草稿表：`report_code` 唯一主键、`report_name`、`sql_template`、`date_mode`、`enrichment_types_json`、`filters_json`、`columns_json`、`menu_config_json`、`status`（`DRAFT`/`PUBLISHED`/`DISABLED`）、`published_version_no`、`last_dry_run_hash`、`remark`、`updated_by`、`updated_at`）；
   - 建表 `sys_report_version`（不可变发布快照表：`id`、`report_code`、`version_no`、完整冻结的 `sql_template` 与各类 JSON 配置、`published_by`、`published_at`，唯一索引 `(report_code, version_no)`）；
   - 幂等灌入 2 张已发布标杆台账种子（默认挂载至 `INVESTMENT_ANALYSIS / ledger-reports`）：
     * `holding_valuation_ledger`（持仓估值核对台账，基于 `vw_tag_val_pt_detail`，`AS_OF_DATE` 截面日，内存补齐 `PORTFOLIO_NAME` + `ASSET_BASIC`）；
     * `trade_fee_audit_ledger`（成交与税费核对台账，基于 `dwd_trn_trade`，`DATE_RANGE` 区间，内存补齐 `PORTFOLIO_NAME` + `ASSET_BASIC`）。
2. 在 `com.risk.platform.report` 落地 `CkSqlLinter`：
   - 校验仅允许单条 `SELECT` 语句（禁止分号多语句、注释绕过与任何写入/DDL 关键字）；
   - 禁止 `FINAL`、`SELECT *` 及任何 `JOIN` 关键字；
   - 解析 `FROM` 目标表名，**强制校验命中 `RegisteredCkTable` 枚举白名单**；
   - 强制校验包含 `:portIds` 及对应 `date_mode` 的日期占位符（`AS_OF_DATE` 含 `:asOfDate`、`DATE_RANGE` 含 `:startDate` 与 `:endDate`）；
   - 放行合法标量函数、算术运算、条件表达式与显式 `AS` 列别名。
3. 落地管理端接口（全部走 `AdminAccessPolicy.assertAdmin()` 与 `@AuditLog(ADMIN_WRITE)`）：
   - 草稿 CRUD（`GET/POST /api/admin/reports`、`GET/PUT/DELETE /api/admin/reports/{reportCode}`），校验 `menuConfig.groupKey == 'INVESTMENT_ANALYSIS'` 且 `parentMenuKey` 为合法投资分析主菜单；
   - 试运行接口 `POST /api/admin/reports/{reportCode}/dry-run`：先过 `CkSqlLinter`，再用 1 个测试组合 + 1 天日期 + `LIMIT 5` 执行，返回前 5 行预览与从 `ResultSetMetaData` 自动推演的 `List<InferredColumnDto>`，并记录当前 SQL 摘要至 `last_dry_run_hash`；
   - 发布（强制要求当前 SQL 已通过试运行）、下线、版本历史查询与一键回滚接口。

### 不做什么（Out of Scope）
- 不实现 JSON 配置同步与 Diff 接口（归属 Task 2）。
- 不实现业务端查询、菜单下发与流式导出（归属 Task 3）。
- 不修改 `frontend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/12_sql_report_schema.sql` | 新增 | `sys_report_def`、`sys_report_version` 建表与 2 张标杆台账种子 |
| `backend/src/main/java/com/risk/platform/report/dto/ReportDateMode.java` | 新增 | 日期模式枚举（`AS_OF_DATE`, `DATE_RANGE`） |
| `backend/src/main/java/com/risk/platform/report/dto/ReportEnrichmentType.java` | 新增 | 声明式内存补齐枚举（`PORTFOLIO_NAME`, `ASSET_BASIC`） |
| `backend/src/main/java/com/risk/platform/report/dto/ReportConfigModels.java` | 新增 | 强类型 `ReportFilterDef`、`ReportColumnDef`、`ReportMenuConfig`、`InferredColumnDto`、`DryRunResultDto` |
| `backend/src/main/java/com/risk/platform/report/dto/AdminReportDto.java` | 新增 | 管理端台账详情与版本快照 DTO、保存入参 `SaveReportDraftRequest` |
| `backend/src/main/java/com/risk/platform/report/linter/CkSqlLinter.java` | 新增 | 静态 SQL 安全审计器（含 `RegisteredCkTable` 白名单强校验） |
| `backend/src/main/java/com/risk/platform/report/entity/SysReportDefEntity.java` | 新增 | `sys_report_def` 实体 |
| `backend/src/main/java/com/risk/platform/report/entity/SysReportVersionEntity.java` | 新增 | `sys_report_version` 实体 |
| `backend/src/main/java/com/risk/platform/report/mapper/mysql/ReportAdminMapper.java` | 新增 | 台账草稿与版本快照 MyBatis Mapper |
| `backend/src/main/resources/mapper/mysql/ReportAdminMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/report/service/ReportAdminService.java` | 新增 | 草稿 CRUD、试运行、发布快照、下线与回滚事务编排 |
| `backend/src/main/java/com/risk/platform/report/controller/ReportAdminController.java` | 新增 | 暴露 `/api/admin/reports/**` |
| `backend/src/test/java/com/risk/platform/report/CkSqlLinterTest.java` | 新增 | 白名单表、标量表达式放行及 `FINAL`/`JOIN`/`SELECT *`/缺占位符拦截单测 |
| `backend/src/test/java/com/risk/platform/report/ReportAdminServiceTest.java` | 新增 | 未试运行禁发布、双态隔离与一键回滚单测 |

---

## 3. 详细技术规格

### 3.1 双态隔离与发布校验规则

- 修改 `sys_report_def` 草稿绝不影响 `sys_report_version` 中正在生效的 `published_version_no`。
- 发布时校验 `sha256(sqlTemplate).equals(lastDryRunHash)`；若 SQL 修改后未重新试运行，抛 `BAD_REQUEST("SQL 已变更，请先执行试运行校验通过后再发布")`。
- 删除仅允许针对未发布（`published_version_no == null`）的草稿；已发布台账需先「下线」。

---

## 4. 依赖与防回归约束

- 严禁返回 `Map<String, Object>`（`ARCH-04`）；单文件严格控制在 300 行以内。
- 试运行查询强制受 15 秒执行超时保护。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-1-1 | 重复执行 `12_sql_report_schema.sql` 两次 | 幂等成功，2 张标杆台账默认处于 `PUBLISHED`（`version_no = 1`） |
| T4C-1-2 | 向 `CkSqlLinter` 提交含 `JOIN`、`FINAL`、`SELECT *` 或未注册表名的 SQL | 全部精准拦截并返回中文错误原因；含 `FULL_MV * 100 AS MV_PCT` 与 `replaceAll(...)` 的合法 SQL 顺利放行 |
| T4C-1-3 | 修改已发布台账草稿但未点发布，再执行回滚 | 线上发布版本不受草稿修改影响，回滚后草稿与发布指针同步恢复目标快照 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/12_sql_report_schema.sql
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```