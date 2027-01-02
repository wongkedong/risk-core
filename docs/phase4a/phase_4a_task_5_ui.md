# Phase 4A - Task 5：「数据字典管理」前端 UI 与 Phase 4A 全栈闭环验收

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 完整实现 **「数据字典管理」**（`AdminDictPage.vue` + `DictFormModal.vue`，单文件均 $\le 260$ 行）：
   - 左侧字典类型分组列表（支持按 `dictType` 搜索与点击切换）；
   - 右侧该类型下的码值明细表（字典编码、中文标签、排序、启用状态、备注、操作），支持新增、编辑、启用/停用与删除；
   - 任意写操作成功后立即调用 `dictStore.reload()`，无需刷新浏览器，切回「投资分析」任意页面即刻生效。
2. 同步更新文档：
   - `docs/rules/frontend-dev-guide.md`：补充「投资分析 / 系统管理」导航分组规范、`stores/dict.ts` 渲染层翻译规范与无 403 死页的权限轻提示规范；
   - `README.md`：补充双测试账号（`tester`/`ADMIN` 与 `analyst`/`USER`）说明与管理后台功能概览。
3. 完成前端生产构建 `pnpm run build` 与全栈 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）
- 不修改 `backend/` 代码。
- 不修改 `features/overview/`、`features/holding/`、`features/trade/`。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/admin/DictFormModal.vue` | 新增 | 字典项新增/编辑表单弹窗 |
| `frontend/src/features/admin/AdminDictPage.vue` | 修改 | 完整实现「数据字典管理」左类型 + 右码值 CRUD 页面 |
| `docs/rules/frontend-dev-guide.md` | 修改 | 同步更新导航分组、字典翻译与 403 轻提示规范 |
| `README.md` | 修改 | 补充双角色账号与系统管理后台说明 |

---

## 3. 详细技术规格

### 3.1 `AdminDictPage.vue` 交互规范

- 支持在弹窗中直接选择已有 `dictType` 或输入新 `dictType` 创建新字典分组。
- 新增/编辑/删除成功后，并行刷新当前列表并调用 `await dictStore.reload()`，确保前端全局翻译映射即时同步。
- 删除操作使用确认弹窗防误删。

---

## 4. 依赖与防回归约束

- 所有文件严格控制在 300 行软上限内；零 `any`、零 Emoji、零深色主题。
- 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4A-5-1 | 以 `tester(ADMIN)` 在「数据字典管理」修改某 `TRAN_SIDE` 码值中文名 | 保存后切回「交易分析 / 资产交易明细」，该码值立即可见新中文名（无需 F5） |
| T4A-5-2 | 切至 `analyst(USER)` 登录 | 左侧抽屉仅见「投资分析 / 组合分析」，平台日只读；手动访问 `/admin/dicts` 弹出“权限不足”并回退产品总览 |
| T4A-5-3 | 以 `tester(ADMIN)` 在「指标库管理」上架新 CK 字段并在「产品总览」勾选查数 | 全程零代码、零重启完成新指标上架与查询 |
| T4A-5-4 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 |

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