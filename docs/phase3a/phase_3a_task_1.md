# Phase 3A - Task 1：批量组合权限校验与平台日更新接口加固

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `PortfolioAccessPolicy` 接口及 `DbPortfolioAccessPolicy` 实现中新增批量组合权限校验方法 `assertCanAccessAll(List<String> portIds)`，硬校验非空、单次上限 20 个组合、且全部在当前用户可读权限内。
2. 核验并加固 `MetaController` / `MetaService` 中的 `PUT /api/meta/platform-date`：确保其持久化更新 MySQL `sys_config.platform_date`、立即失效组合主数据缓存，并在 `MetaService` 中显式预留 `assertPlatformDateWritable()` 权限钩子（当前放行所有已登录用户，附带清晰注释标明后续接入 `ADMIN` 角色拦截点）。
3. 补充 `AuthAndPolicyTest.java` 与 `MetaServiceTest.java` 单元测试。

### 不做什么（Out of Scope）
- 不修改 `analytics/overview`（归属 Task 2）。
- 不修改 `frontend/`（归属 Task 3、4）。
- 不实现管理员角色管理页面或前端按钮显隐控制。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/auth/service/PortfolioAccessPolicy.java` | 修改 | 新增 `void assertCanAccessAll(List<String> portIds)` |
| `backend/src/main/java/com/risk/platform/auth/service/DbPortfolioAccessPolicy.java` | 修改 | 实现批量去重、空/超限校验（`<= 20`）与全量权限校验 |
| `backend/src/main/java/com/risk/platform/meta/service/MetaService.java` | 修改 | 加固 `updatePlatformDate` 并预留 `assertPlatformDateWritable()` 钩子 |
| `backend/src/test/java/com/risk/platform/auth/AuthAndPolicyTest.java` | 修改 | 补充批量鉴权正常、空列表 `400`、超 20 个 `400`、含越权项 `403` 单测 |
| `backend/src/test/java/com/risk/platform/meta/MetaServiceTest.java` | 修改 | 补充平台日更新持久化与缓存失效单测 |

---

## 3. 详细技术规格

### 3.1 `PortfolioAccessPolicy.assertCanAccessAll(List<String> portIds)`

- 常量 `MAX_BATCH_PORTFOLIOS = 20`。
- 校验顺序：
  1. `portIds == null || portIds.isEmpty()` 或包含空白 `portId` → 抛 `BizException(ErrorCode.BAD_REQUEST, "请至少选择一个有效组合")`。
  2. 去重后数量 `> 20` → 抛 `BizException(ErrorCode.BAD_REQUEST, "单次最多支持查询 20 个组合")`。
  3. 当前用户 `dataScope == "ALL"` 直接放行；`CUSTOM` 时查授权集合，任一 `portId` 不在集合内 → 抛 `BizException(ErrorCode.FORBIDDEN, "无权访问目标组合")`。

### 3.2 `MetaService.updatePlatformDate(LocalDate platformDate)`

- 入口调用私有方法 `assertPlatformDateWritable()`：当前仅校验 `RequestContext.get() != null`，保留 `TODO(auth): 后续管理权限阶段在此校验 ADMIN 角色` 钩子。
- 更新 `sys_config` 中 `config_key = 'platform_date'` 的值，立即失效组合主数据 Caffeine 缓存，并返回最新的 `SystemContextDto`。

---

## 4. 依赖与防回归约束

- 保持原有 `assertReadable(String portId)` 与 `filterReadable(Collection<String> portIds)` 签名与行为不变。
- 严格通过 `ArchitectureGuardTest` 与全栈 `scripts/arch-check`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3A-1-1 | `assertCanAccessAll` 传入空列表或 21 个组合 | 抛 `BizException(ErrorCode.BAD_REQUEST)` |
| T3A-1-2 | `CUSTOM` 用户传入 `[授权A, 未授权B]` | 抛 `BizException(ErrorCode.FORBIDDEN)` |
| T3A-1-3 | `ALL` 用户传入 5 个组合 | 正常通过 |
| T3A-1-4 | 登录用户调用 `PUT /api/meta/platform-date` | 更新 MySQL `sys_config` 并清空组合缓存，返回新 `SystemContextDto` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```