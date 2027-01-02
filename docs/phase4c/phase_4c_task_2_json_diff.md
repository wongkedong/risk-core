# Phase 4C - Task 2：台账 JSON 配置同步、目标环境预检与 Diff 引擎

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.report.sync` 落地强类型配置同步协议（零 `Map<String, Object>`）：
   - `ReportSyncPackageDto`：`schemaVersion`（固定 `"1.0"`）、`exportedAt`、`List<ReportPortableConfigDto> reports`；
   - `ReportPortableConfigDto`：仅包含可移植字段（`reportCode`, `reportName`, `sqlTemplate`, `dateMode`, `enrichmentTypes`, `filters`, `columns`, `menuConfig`, `remark`），严格剥离环境 ID、操作人、版本号与历史快照。
2. 落地 3 个管理员专用同步接口（均走 `AdminAccessPolicy.assertAdmin()`）：
   - `POST /api/admin/reports/sync/export`（`@AuditLog(ADMIN_WRITE)`）：按勾选 `reportCodes` 导出标准 JSON 包（优先取已发布快照，未发布则取当前工作草稿并标记 `sourceState`）；
   - `POST /api/admin/reports/sync/preview`（只读无副作用）：逐条在目标环境重跑 `CkSqlLinter`（含 `RegisteredCkTable` 白名单与菜单挂载校验），并与当前环境 `sys_report_def` 比对，输出强类型 `List<ReportSyncDiffItemDto>`：
     * `status` 枚举：`NEW` / `CHANGED` / `UNCHANGED` / `INVALID`；
     * `validationErrors: List<String>`（`INVALID` 时给出明确拦截原因）；
     * `fieldDiffs: List<ReportFieldDiffDto>`（展示基础属性、筛选、列配置、菜单挂载的旧值/新值差异）；
     * `oldSql` / `newSql`（供前端渲染 SQL 文本行级 Diff）。
   - `POST /api/admin/reports/sync/apply`（`@AuditLog(ADMIN_WRITE)`）：接收用户勾选的 `selectedReportCodes` 与配置包，在单事务内复跑校验（防绕过预览），批量新增或更新 `sys_report_def` 工作草稿（**绝不修改 `published_version_no` 或直接发布**，并清空 `last_dry_run_hash` 强制目标环境试运行后再发布）。
3. 编写单元测试覆盖 4 种 Diff 状态归类、违规 SQL 标 `INVALID` 与选择性导入事务回滚。

### 不做什么（Out of Scope）
- 不实现自动发布选项（导入严格落工作草稿）。
- 不修改 `frontend/` 代码（归属 Task 6）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/report/sync/ReportSyncStatus.java` | 新增 | `NEW`, `CHANGED`, `UNCHANGED`, `INVALID` 枚举 |
| `backend/src/main/java/com/risk/platform/report/sync/ReportSyncDtos.java` | 新增 | `ReportSyncPackageDto`、`ReportPortableConfigDto`、`ReportFieldDiffDto`、`ReportSyncDiffItemDto`、`ReportSyncApplyRequest`、`ReportSyncApplyResultDto` |
| `backend/src/main/java/com/risk/platform/report/sync/ReportDiffCalculator.java` | 新增 | 纯计算类：结构化比对基础属性、SQL、筛选、列与菜单配置差异 |
| `backend/src/main/java/com/risk/platform/report/sync/ReportSyncService.java` | 新增 | 导出、无副作用预检与事务性选择性导入草稿 |
| `backend/src/main/java/com/risk/platform/report/controller/ReportSyncController.java` | 新增 | 暴露 `/api/admin/reports/sync/**` |
| `backend/src/test/java/com/risk/platform/report/sync/ReportSyncServiceTest.java` | 新增 | 4 类状态归类、非法表拦截与选择性导入草稿单测 |

---

## 3. 详细技术规格

### 3.1 `apply` 防绕过与幂等护栏

- `apply` 必须对 `selectedReportCodes` 中的每一项重新执行 `CkSqlLinter` 与菜单合法性校验；若存在任意 `INVALID` 项，整批事务回滚并抛 `BAD_REQUEST`。
- 导入更新已有台账时，仅覆盖 `sys_report_def` 的草稿字段并将 `last_dry_run_hash` 置空，**绝对保留原有的 `published_version_no` 与线上运行状态**。

---

## 4. 依赖与防回归约束

- 严禁返回 `Map<String, Object>`（`ARCH-04`）；单文件严格控制在 300 行以内。
- 非管理员调用任何 `/api/admin/reports/sync/**` 接口必须返回 `403`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-2-1 | 导出 2 张台账 JSON 后修改其中 1 张的 SQL 并新增 1 张非法 `JOIN` 台账，调 `/preview` | 精准返回 1 个 `UNCHANGED`、1 个 `CHANGED`（含 `fieldDiffs` 与 `oldSql`/`newSql`）、1 个 `INVALID` |
| T4C-2-2 | 勾选 `CHANGED` 项调 `/apply` | 仅更新目标台账草稿并清空 `last_dry_run_hash`，原线上已发布版本纹丝不动 |
| T4C-2-3 | 绕过前端直接将 `INVALID` 项传入 `/apply` | 服务端拦截并整批回滚，抛 `BAD_REQUEST` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```