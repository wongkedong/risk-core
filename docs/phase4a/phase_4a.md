# Phase 4A Spec Overview：管理配置后台、数据字典翻译与 `ADMIN` 权限闭环

## 1. 背景与目标

本阶段承接 **Phase 3E（「组合分析」主菜单完整闭环）**，在 `PORTFOLIO` / `HOLDING` / `TRADE` / `ASSET` 四类指标粒度全部跑通验证的基础上，集中收口基础设施治理欠账，使系统具备面向业务试用的完整可配置性与权限安全性。

Phase 4A 核心目标：
1. **`ADMIN` 权限闭环与管理视角隔离**：后端落地 `AdminAccessPolicy.assertAdmin()`，正式激活 `PUT /api/meta/platform-date` 与全部 `/api/admin/**` 写接口的管理员权限锁（越权返回 HTTP `403`）；前端严禁跳转至孤立 403 报错页，通过轻提示“权限不足”+ 路由平滑回退保障体验。
2. **「投资分析 / 系统管理」导航分栏隔离**：左侧 `NavDrawer` 清晰分为 **「投资分析」**（下挂「组合分析」：产品总览 | 持仓分析 | 交易分析）与 **「系统管理」**（仅 `ADMIN` 可见，下挂「基础配置」：指标库管理 | 系统模板管理 | 数据字典管理，且 `contextMode: 'none'` 自动隐藏顶部组合/日期筛选栏）。
3. **统一数据字典与前端渲染层翻译**：新增 MySQL `sys_dict` 表与 `meta_metric.dict_type` 字段；前端 `stores/dict.ts` 一次性拉取强类型字典映射并在渲染层与 CSV 导出中统一翻译（空值 `--`，未命中回退原码值），零侵入现有后端业务查询 DTO。
4. **指标库与系统预置模板可视化配置后台**：支持探查已注册 `RegisteredCkTable` 与 ClickHouse `system.columns`、可视化增删改指标与模块粒度分配、维护 `SYSTEM` 系统预置模板，保存后前后端自动热刷新即时生效。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 4A，AI 编程工具**严禁**提前实现：
- **严禁做多角色复杂权限树（如菜单级/按钮级动态 RBAC 配置页）**：本阶段仅收口 `ADMIN` 与 `USER` 双角色闭环。
- **严禁在后端业务查询 DTO 中侵入式追加字典中文名字段**：统一走前端 `stores/dict.ts` 渲染层翻译。
- **严禁放开任意未注册 ClickHouse 物理表**：指标库后台仅允许从后端白名单枚举 `RegisteredCkTable` 中选表。
- **严禁实现通用台账报表引擎（留待 Phase 4B）**。

---

## 3. 跨 Task 共享契约

### 3.1 双角色账号与权限边界

| 账号 | 角色 (`role`) | 权限范围 |
| :--- | :--- | :--- |
| `tester` | `ADMIN` | 全部「投资分析」菜单 + 修改右上角平台日 + 「系统管理 / 基础配置」全部管理功能 |
| `analyst` | `USER` | 仅「投资分析」菜单 + 平台日只读展示；不可见「系统管理」，调用管理接口返回 `403` |

### 3.2 左侧抽屉导航层级（`core/navigation.ts`）

```text
[分组] 投资分析（所有登录用户可见，contextMode: 'portfolio'）
 └── 组合分析 → 顶部 Tab：产品总览 | 持仓分析 | 交易分析

[分组] 系统管理（requiresAdmin: true，contextMode: 'none'）
 └── 基础配置 → 顶部 Tab：指标库管理 | 系统模板管理 | 数据字典管理
```

### 3.3 后端新增接口总览

| 路径 | 方法 | 权限 | 职责 |
| :--- | :--- | :--- | :--- |
| `/api/meta/dicts` | `GET` | 已登录 | 返回强类型 `List<DictGroupDto>`（全量启用字典，短 TTL 缓存） |
| `/api/admin/dicts` | `GET` / `POST` | `ADMIN` | 字典项分页/按类型查询、新增（写后自动刷新缓存） |
| `/api/admin/dicts/{id}` | `PUT` / `DELETE` | `ADMIN` | 字典项修改、删除（写后自动刷新缓存） |
| `/api/admin/metrics/ck-tables` | `GET` | `ADMIN` | 返回 `RegisteredCkTable` 白名单及对应 `entity_grain` |
| `/api/admin/metrics/ck-tables/{tableName}/columns` | `GET` | `ADMIN` | 探查 CK `system.columns` 列名、类型、注释与是否已注册 |
| `/api/admin/metrics` | `GET` / `POST` | `ADMIN` | 指标库全量管理列表、新增指标（含模块分配与热刷新） |
| `/api/admin/metrics/{metricCode}` | `PUT` / `DELETE` | `ADMIN` | 修改/删除指标（校验未受保护引用 + 热刷新） |
| `/api/admin/system-templates` | `GET` / `POST` | `ADMIN` | 按模块查询/新增 `SYSTEM` 预置模板 |
| `/api/admin/system-templates/{id}` | `PUT` / `DELETE` | `ADMIN` | 修改/删除 `SYSTEM` 模板（强制每模块至少保留 1 套默认模板） |

---

## 4. 全局不变量与防回归红线

1. **绝不跳转孤立 403 报错页**：普通用户手动访问 `/admin/**` 时，路由守卫弹窗提示“权限不足，仅管理员可访问”并平滑回退 `/portfolio/overview`；HTTP 拦截器捕获 `403` 时弹窗提示“权限不足”，保持当前页面不崩溃。
2. **筛选参数保持原始码值**：前端翻译仅作用于展示标签、表格单元格与 CSV 导出文本；点击图表/分类行联动过滤或传参给后端时，必须继续传递原始 `rawCode`。
3. **全栈门禁与体积红线**：所有 `.java` / `.ts` / `.vue` 文件软上限 300 行、硬上限 500 行；零 `any`、零 `Map<String, Object>`、零 Emoji；每个 Task 交付前必须通过 `./scripts/arch-check.sh`（或 `.ps1`）。

---

## 5. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_4a_01_TASK1_ADMIN_RBAC_AND_DICT_BACKEND.md` | `AdminAccessPolicy` 与平台日权限锁；`sys_dict` 建表与种子、`meta_metric.dict_type` 迁移；`analyst` 账号种子；`platform/dict` 只读与管理 CRUD | Phase 3E 完成 |
| Task 2 | `phase_4a_02_TASK2_METRIC_AND_SYSTEM_TEMPLATE_ADMIN_BACKEND.md` | `platform/metric` 管理接口：CK 表/列探查、指标 CRUD 与粒度强校验、`SYSTEM` 模板 CRUD（留底护栏）及写后自动热刷新 | Task 1 |
| Task 3 | `phase_4a_03_TASK3_FRONTEND_DICT_TRANSLATION_AND_ADMIN_SHELL.md` | `stores/dict.ts` 与 `translateDict` 全站渲染层/CSV 接入；`NavDrawer`「投资分析/系统管理」分栏、平台日按角色显隐、路由与 403 轻提示拦截 | Task 2 |
| Task 4 | `phase_4a_04_TASK4_FRONTEND_METRIC_AND_TEMPLATE_ADMIN_UI.md` | `features/admin/` 落地「指标库管理」与「系统模板管理」页面与表单弹窗（写后自动失效前端指标缓存） | Task 3 |
| Task 5 | `phase_4a_05_TASK5_FRONTEND_DICT_ADMIN_AND_E2E.md` | `features/admin/` 落地「数据字典管理」（写后即时重载 `stores/dict.ts`）；更新文档与双角色全栈 `arch-check` 闭环验收 | Task 4 |