# Phase 4C - Task 6：台账配置同步 Diff 前端 UI 与 Phase 4C 全栈闭环验收

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `frontend/src/features/admin/` 落地跨环境 JSON 配置同步交互（单文件严格 $\le 280$ 行）：
   - `reportDiffHelper.ts`（纯函数 + Vitest 单测）：实现轻量行级 SQL 文本差异比对（标注 `ADDED` / `REMOVED` / `SAME` 行），无需引入重型第三方 Diff 编辑器；
   - `ReportSyncImportModal.vue`：
     * 步骤 1：选择本地 `.json` 配置文件并调用 `/api/admin/reports/sync/preview` 执行目标环境无副作用预检；
     * 步骤 2：左右双栏展示——左侧为带状态标签（`新增 NEW` / `有变更 CHANGED` / `无变更 UNCHANGED` / `校验失败 INVALID`）的台账复选列表（`NEW` 与 `CHANGED` 默认勾选，`UNCHANGED` 默认不勾，`INVALID` 锁定禁选并展示红标）；右侧分 Tab 清晰展示 **SQL 行级差异对比** 与 **基础/列/筛选/菜单配置差异表**（`INVALID` 项置顶展示目标环境拦截原因）；
     * 步骤 3：点击「导入选中项至草稿」调用 `/api/admin/reports/sync/apply`，明确提示“已导入工作草稿，请试运行验证后发布”，并刷新台账列表。
2. 在 `AdminReportPage.vue` 顶部工具栏接入 **「导出选中配置」**（触发 JSON 文件下载）与 **「导入同步配置」** 按钮。
3. 同步更新 `docs/rules/frontend-dev-guide.md` 与 `README.md`，记录统一动态菜单合并规范、受控台账引擎与 JSON 配置同步工作流。
4. 完成前端生产构建 `pnpm run build` 与全栈 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）
- 不修改 `backend/` 代码。
- 不修改 `features/overview/`、`features/holding/`、`features/trade/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/admin/reportDiffHelper.ts` | 新增 | 轻量 SQL 行级差异计算纯函数 |
| `frontend/src/features/admin/__tests__/reportDiffHelper.spec.ts` | 新增 | SQL 新增/删除/不变行 Diff 单测 |
| `frontend/src/features/admin/ReportSyncImportModal.vue` | 新增 | 配置同步上传预检、状态筛选勾选与 SQL/配置 Diff 对比弹窗 |
| `frontend/src/features/admin/AdminReportPage.vue` | 修改 | 接入多选「导出配置」与「导入同步」按钮 |
| `docs/rules/frontend-dev-guide.md` & `README.md` | 修改 | 补充统一菜单模型、台账报表引擎与配置同步说明 |

---

## 3. 详细技术规格

### 3.1 `ReportSyncImportModal.vue` 防误操作规范

- 勾选计数实时显示（如“已选 2 项导入草稿，1 项校验失败不可选”）；若选中数为 0 则禁用「导入」按钮。
- 导出配置 JSON 文件名格式：`report-configs-YYYYMMDD-HHmmss.json`，确保可重复归档与 Git 留存。

---

## 4. 依赖与防回归约束

- 所有文件严格控制在 300 行软上限内；零 `any`、零 Emoji、零深色主题。
- 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-6-1 | 勾选 2 张标杆台账点击「导出配置」，手工修改其中 1 张 SQL 并塞入 1 张非法表台账，点「导入同步」 | 左侧精准显示 1 个 `UNCHANGED`、1 个 `CHANGED`、1 个 `INVALID`（锁定禁选），右侧清晰高亮 SQL 增删行与字段差异 |
| T4C-6-2 | 勾选 `CHANGED` 项确认导入草稿 | 列表更新草稿但原线上发布版本不受影响；试运行通过后点发布，业务端热生效 |
| T4C-6-3 | 进入「操作审计日志」查看刚才的台账查询、导出、发布、回滚与配置同步记录 | 全部 `ADMIN_WRITE`、`QUERY`、`EXPORT` 记录完整落盘并带精确 `durationMs` |
| T4C-6-4 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```