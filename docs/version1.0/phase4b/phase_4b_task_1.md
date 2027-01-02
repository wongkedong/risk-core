# Phase 4B - Task 1：用户管理与组合数据权限实时治理后端

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增幂等脚本 `11_user_auth_and_audit_schema.sql`（用户与授权部分）：
   - 为 `sys_user` 幂等补齐 `data_scope VARCHAR(16) NOT NULL DEFAULT 'ASSIGNED'`、`enabled TINYINT(1) NOT NULL DEFAULT 1`、`updated_at DATETIME`；确保 `tester(ADMIN)` 为 `data_scope = 'ALL'`、`analyst(USER)` 为 `data_scope = 'ASSIGNED'`；
   - 确认或幂等建表 `sys_user_portfolio`（`user_id`, `port_id`, `created_at`，唯一索引 `(user_id, port_id)`）。
2. 在 `com.risk.platform.auth` 升级 `PortfolioAccessPolicy`：
   - 停用用户（`enabled = 0`）禁止登录且现有 Token 鉴权时立即拒绝（返回 `401`/`403`）；
   - `data_scope == 'ALL'` 时放行全部组合；`ASSIGNED` 时仅放行 `sys_user_portfolio` 授权集合；
   - 提供 `evictUserCache(Long userId)`，授权或状态变更后立即失效缓存。
3. 新增管理端接口（全部走 `AdminAccessPolicy.assertAdmin()`）：
   - `GET /api/admin/users`（分页 + 关键字/角色/状态筛选）、`POST /api/admin/users`、`PUT /api/admin/users/{id}`、`PUT /api/admin/users/{id}/reset-password`；
   - `GET /api/admin/users/{id}/portfolios`、`PUT /api/admin/users/{id}/portfolios`（覆盖更新授权组合并立即失效缓存）。
4. 编写单元测试覆盖防自锁（禁改自身角色/停用自身）、末位启用 `ADMIN` 保护、授权变更即时生效。

### 不做什么（Out of Scope）
- 不实现审计日志切面与流式导出（归属 Task 2、3）。
- 不修改 `frontend/` 代码（归属 Task 4、5）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/11_user_auth_and_audit_schema.sql` | 新增 | `sys_user` 幂等扩列、`sys_user_portfolio` 与 `sys_audit_log` 建表 |
| `backend/src/main/java/com/risk/platform/auth/dto/AdminUserDto.java` | 新增 | 管理端用户列表项 DTO（严禁包含密码哈希） |
| `backend/src/main/java/com/risk/platform/auth/dto/SaveUserRequest.java` | 新增 | 新增/修改用户强类型入参 |
| `backend/src/main/java/com/risk/platform/auth/dto/ResetPasswordRequest.java` | 新增 | 重置密码入参 |
| `backend/src/main/java/com/risk/platform/auth/dto/UserPortfolioAuthRequest.java` | 新增 | 组合授权保存入参（`dataScope`, `portIds`） |
| `backend/src/main/java/com/risk/platform/auth/mapper/mysql/UserAdminMapper.java` | 新增 | 用户与组合授权 MyBatis Mapper |
| `backend/src/main/resources/mapper/mysql/UserAdminMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/auth/PortfolioAccessPolicy.java` | 修改 | 支持 `ALL`/`ASSIGNED` 双模式与 `evictUserCache` |
| `backend/src/main/java/com/risk/platform/auth/service/UserAdminService.java` | 新增 | 用户 CRUD、重置密码、防自锁与末位管理员护栏、组合授权事务保存 |
| `backend/src/main/java/com/risk/platform/auth/controller/UserAdminController.java` | 新增 | 暴露 `/api/admin/users/**` |
| `backend/src/test/java/com/risk/platform/auth/UserAdminServiceTest.java` | 新增 | 防自锁、末位管理员拦截与授权缓存失效单测 |

---

## 3. 详细技术规格

### 3.1 账号与权限硬护栏

- 修改用户时若 `targetUserId.equals(currentUserId)` 且尝试将 `enabled` 设为 `false` 或将 `role` 降级为 `USER`，直接抛 `BAD_REQUEST("不可禁用或降级当前登录账号")`。
- 若尝试停用或降级某 `ADMIN` 账号，先统计当前 `role = 'ADMIN' AND enabled = 1` 的总数；若 `<= 1`，直接抛 `BAD_REQUEST("系统至少保留一个启用中的管理员账号")`。
- 新增用户默认 `ADMIN -> ALL`、`USER -> ASSIGNED`（若请求显式指定则按请求落库）；密码必须走现有加密器哈希存储。

---

## 4. 依赖与防回归约束

- 所有 DTO 严禁序列化 `passwordHash` 字段；严禁返回 `Map<String, Object>`（`ARCH-04`）。
- 既有 `overview`/`holding`/`trade`/`admin` 测试 100% 保持通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4B-1-1 | 重复执行 `11_user_auth_and_audit_schema.sql` 两次 | 幂等成功，表结构与默认 `data_scope` 就位 |
| T4B-1-2 | 管理员尝试禁用自己或停用全站唯一 `ADMIN` | 均被拦截抛 `BAD_REQUEST` |
| T4B-1-3 | 将 `analyst` 授权组合更新为仅 `[P001]` | 立即失效缓存，`analyst` 查 `P002` 返回 `403`，查 `P001` 正常通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/11_user_auth_and_audit_schema.sql
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```