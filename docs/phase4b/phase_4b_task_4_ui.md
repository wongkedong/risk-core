# Phase 4B - Task 4：「用户与组合授权」与「操作审计日志」管理后台前端 UI

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `frontend/src/core/navigation.ts` 与 `router/index.ts` 中，在「系统管理」分组下平级新增主菜单 **「权限与审计」**（`requiresAdmin: true`, `contextMode: 'none'`），包含 2 个顶部 Tab：
   - **`用户与组合授权`**（`/admin/users`）
   - **`操作审计日志`**（`/admin/audit-logs`）
2. 扩展 `frontend/src/features/admin/types.ts` 与 `api.ts`，对接 `/api/admin/users/**` 与 `/api/admin/audit-logs`。
3. 实现 **「用户与组合授权」**（`AdminUserPage.vue` + `UserFormModal.vue` + `UserPortfolioDrawer.vue`，单文件均 $\le 260$ 行）：
   - 账号列表（用户名、姓名、角色、数据范围 `全部组合/指定组合`、状态、操作）；
   - 新增/编辑账号弹窗、重置密码弹窗；当前登录管理员行禁用“停用/降级自己”防呆；
   - 「组合授权」侧边抽屉：支持切换 `ALL / ASSIGNED`，当选 `ASSIGNED` 时展示可选组合搜索勾选列表并一键保存。
4. 实现 **「操作审计日志」**（`AdminAuditLogPage.vue`，$\le 260$ 行）：
   - 筛选条：时间范围、操作人、动作分类（全部 / 登录认证 / 管理配置 / 全量导出 / 业务查询）、**「仅看慢查询（$\ge 3\text{s}$）」** 开关、**「仅看失败」** 开关；
   - 只读分页表格：时间、操作人、动作分类、动作名称、耗时 `durationMs`（慢查询醒目标记）、状态（成功/失败）、参数摘要与错误摘要（无任何修改/删除按钮）。

### 不做什么（Out of Scope）
- 不改造总览/持仓/交易的导出按钮（归属 Task 5）。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/core/navigation.ts` | 修改 | 「系统管理」下新增「权限与审计」（`用户与组合授权 \| 操作审计日志`） |
| `frontend/src/router/index.ts` | 修改 | 注册 `/admin/users` 与 `/admin/audit-logs`（带 `requiresAdmin: true`） |
| `frontend/src/features/admin/types.ts` | 修改 | 新增用户、组合授权与审计日志强类型定义 |
| `frontend/src/features/admin/api.ts` | 修改 | 新增用户 CRUD、重置密码、组合授权与审计查询 API |
| `frontend/src/features/admin/UserFormModal.vue` | 新增 | 用户新增/编辑弹窗 |
| `frontend/src/features/admin/UserPortfolioDrawer.vue` | 新增 | 组合授权抽屉（`ALL`/`ASSIGNED` + 组合勾选） |
| `frontend/src/features/admin/AdminUserPage.vue` | 新增 | 「用户与组合授权」主页面 |
| `frontend/src/features/admin/AdminAuditLogPage.vue` | 新增 | 「操作审计日志」只读查询页面 |
| `frontend/src/features/admin/__tests__/userAuthGuard.spec.ts` | 新增 | 防自锁按钮禁用与慢查询高亮纯函数单测 |

---

## 3. 详细技术规格

### 3.1 慢查询与失败直观标识

- `AdminAuditLogPage.vue` 中 `durationMs >= 3000` 显示橙/红高亮标签（如 `3,420 ms · 慢`），`status === 'FAILED'` 显示失败状态标签并支持悬浮/展开查看 `errorSummary`。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖 `features/overview|holding|trade`（`FE-02`）、严禁 Emoji 与深色主题。
- 所有 `.vue` 与 `.ts` 文件严格控制在 300 行软上限内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4B-4-1 | `tester(ADMIN)` 进入「权限与审计 / 用户与组合授权」给 `analyst` 仅勾 1 个组合 | 保存成功，`analyst` 登录后组合树立即仅见该 1 个组合 |
| T4B-4-2 | 进入「操作审计日志」勾选「仅看慢查询」与按 `QUERY` 筛选 | 准确过滤展示对应查询日志与毫秒耗时，页面无删改按钮 |
| T4B-4-3 | 执行 `pnpm run typecheck && pnpm run lint && pnpm run test` | 0 错误通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```