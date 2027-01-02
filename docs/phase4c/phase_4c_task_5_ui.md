# Phase 4C - Task 5：「台账报表管理」在线 SQL 编排、试运行与版本回滚前端 UI

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `core/navigation.ts` 与 `router/index.ts` 的「系统管理 → 基础配置」下挂载第 4 个顶部 Tab **`台账报表管理`**（`/admin/reports`，`requiresAdmin: true`, `contextMode: 'none'`）。
2. 在 `frontend/src/features/admin/` 新增台账管理强类型与 API（`reportTypes.ts`、`reportApi.ts`），对接 Task 1 与 Task 2 的全部 `/api/admin/reports/**` 接口。
3. 完整实现 **「台账报表管理」** 页面群（单文件严格 $\le 280$ 行）：
   - `AdminReportPage.vue`：台账列表（支持多选框预留给 Task 6 导出配置、状态标签 `草稿/已发布/已下线`、当前发布版本号、挂载位置）、新建/编辑/发布/下线/历史版本入口；
   - `ReportEditorDrawer.vue`：
     * **基础与菜单挂载区**：编码、名称、日期模式（`AS_OF_DATE`/`DATE_RANGE`）、内存补齐勾选（`PORTFOLIO_NAME`/`ASSET_BASIC`）、**挂载目标主菜单下拉**（动态列出「投资分析」下所有主菜单，默认「台账报表」，可选「组合分析」）、菜单名称、排序与权限码预览；
     * **受控 SQL 编排区**：提供已注册 `RegisteredCkTable` 表与 `system.columns` 只读参考下拉（复用 Phase 4A 接口防手敲出错）+ SQL 编辑框 + **「试运行校验（LIMIT 5）」** 按钮（展示前 5 行真实数据预览与 Linter 报错）；
     * **列与筛选配置区**：提供一键 **「按试运行结果同步列配置」** 按钮（自动补齐新增列、标记残留列），支持配置中文表头、格式类型、小数位、字典类型（下拉选择已有 `dictType`）与显隐；
   - `ReportVersionModal.vue`：展示不可变发布快照历史列表，支持点击 **「回滚至此版本」**（确认后调用回滚接口）。
4. 发布、下线或回滚成功后，自动调用 `navigationStore.reloadDynamicMenus()`，无需刷新浏览器，业务端菜单立即热更新。

### 不做什么（Out of Scope）
- 不实现配置同步导出与 `ReportSyncImportModal.vue` 差异对比弹窗（归属 Task 6）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/navigation.ts` & `router/index.ts` | 修改 | 「系统管理 → 基础配置」追加 `台账报表管理`（`/admin/reports`） |
| `frontend/src/features/admin/reportTypes.ts` | 新增 | 台账草稿、试运行、快照与配置同步强类型定义 |
| `frontend/src/features/admin/reportApi.ts` | 新增 | 封装 `/api/admin/reports/**` 全部管理与同步 API |
| `frontend/src/features/admin/reportColumnSync.ts` | 新增 | 纯函数：按试运行 `InferredColumnDto[]` 合并同步列配置（保留已有中文表头与字典绑定） |
| `frontend/src/features/admin/__tests__/reportColumnSync.spec.ts` | 新增 | 列自动同步纯函数单测 |
| `frontend/src/features/admin/ReportEditorDrawer.vue` | 新增 | SQL 编排、试运行预览、列/筛选与菜单挂载抽屉 |
| `frontend/src/features/admin/ReportVersionModal.vue` | 新增 | 不可变发布快照历史与一键回滚弹窗 |
| `frontend/src/features/admin/AdminReportPage.vue` | 新增 | 「台账报表管理」主页面 |

---

## 3. 详细技术规格

### 3.1 `mergeColumnsFromDryRun` 同步策略

- 对试运行新出现的列：自动追加至列配置末尾，按推演类型赋予默认 `formatType`；
- 对已存在的列：保留管理员已配好的中文表头、小数位、`dictType` 与显隐；
- 对 SQL 中已删除的旧列：标记为待移除或自动清理并给出提示，避免残留无效列。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖 `features/overview|holding|trade|report`（`FE-02`）、严禁 Emoji 与深色主题。
- 所有 `.vue` 与 `.ts` 文件严格控制在 300 行软上限内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4C-5-1 | 在「台账报表管理」给标杆台账 SQL 新增计算列 `FULL_MV * 100 AS FULL_MV_X100`，点试运行并同步列、点发布 | 试运行返回 5 行预览与新列，同步列保留原有中文表头，发布后切回业务端立即可见新列 |
| T4C-5-2 | 将某台账的挂载主菜单从「台账报表」改为「组合分析」并发布 | 无需 F5，切回「投资分析 → 组合分析」顶部 Tab 立即出现该台账 |
| T4C-5-3 | 打开历史版本弹窗点击「回滚至版本 1」 | 业务端菜单与列瞬间恢复版本 1 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```