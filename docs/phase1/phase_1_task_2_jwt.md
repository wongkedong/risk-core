# Phase 1 - Task 2：统一响应体系、标准 JWT 登录与组合权限守卫

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.common` 下落地零依赖原语：`Result<T>`、`PageResult<T>`、`ErrorCode`、`BizException`、`UserPrincipal`、`RequestContext`。
2. 在 `com.risk.platform.config` 下落地 `GlobalExceptionHandler`、`JwtProperties`、`JwtAuthFilter`。
3. 在 `com.risk.platform.auth` 下实现标准账号密码登录（BCrypt + HS256 JWT）：`POST /api/auth/login`、`GET /api/auth/me`。
4. 在 `com.risk.platform.auth.service` 下实现 `PortfolioAccessPolicy` 接口及基于 MySQL 的 `DbPortfolioAccessPolicy`（带 60 秒 Caffeine 缓存），精确满足 Phase 0 `ARCH-05` 门禁的契约类名。

### 不做什么（Out of Scope）
- 不做验证码、不做快捷登录/免密按钮、不做注册、不做修改密码、不做 Refresh Token。
- 不引入 `spring-boot-starter-security` 完整过滤链（仅引入 `spring-security-crypto` 使用 `BCryptPasswordEncoder`）。
- 不做用户管理增删改查接口。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/pom.xml` | 修改 | 引入 `spring-security-crypto` |
| `backend/src/main/java/com/risk/common/ErrorCode.java` | 新增 | 统一错误码枚举 |
| `backend/src/main/java/com/risk/common/Result.java` | 新增 | 统一响应体 `Result<T>` |
| `backend/src/main/java/com/risk/common/PageResult.java` | 新增 | 统一分页响应体 `PageResult<T>` |
| `backend/src/main/java/com/risk/common/BizException.java` | 新增 | 业务运行时异常 |
| `backend/src/main/java/com/risk/common/UserPrincipal.java` | 新增 | 当前用户不可变对象 |
| `backend/src/main/java/com/risk/common/RequestContext.java` | 新增 | `ThreadLocal<UserPrincipal>` 请求上下文 |
| `backend/src/main/java/com/risk/platform/config/GlobalExceptionHandler.java` | 新增 | 全局异常处理（含 CK 超时映射 HTTP 504） |
| `backend/src/main/java/com/risk/platform/config/JwtProperties.java` | 新增 | `@ConfigurationProperties("risk.jwt")` |
| `backend/src/main/java/com/risk/platform/config/JwtAuthFilter.java` | 新增 | `OncePerRequestFilter` 鉴权与上下文清理 |
| `backend/src/main/java/com/risk/platform/auth/mapper/mysql/SysUserMapper.java` | 新增 | MySQL Mapper（查用户、查授权组合） |
| `backend/src/main/resources/mapper/mysql/SysUserMapper.xml` | 新增 | 显式白名单 SQL |
| `backend/src/main/java/com/risk/platform/auth/dto/LoginRequest.java` | 新增 | 登录入参 DTO |
| `backend/src/main/java/com/risk/platform/auth/dto/LoginResponse.java` | 新增 | 登录出参 DTO |
| `backend/src/main/java/com/risk/platform/auth/service/JwtTokenService.java` | 新增 | HS256 JWT 签发与校验 |
| `backend/src/main/java/com/risk/platform/auth/service/AuthService.java` | 新增 | 登录校验逻辑 |
| `backend/src/main/java/com/risk/platform/auth/service/PortfolioAccessPolicy.java` | 新增 | 组合数据权限守卫接口（锚定 `ARCH-05`） |
| `backend/src/main/java/com/risk/platform/auth/service/DbPortfolioAccessPolicy.java` | 新增 | 基于 `data_scope` 与 `sys_user_portfolio` 的实现 |
| `backend/src/main/java/com/risk/platform/auth/controller/AuthController.java` | 新增 | `POST /api/auth/login`、`GET /api/auth/me` |
| `backend/src/test/java/com/risk/platform/auth/AuthAndPolicyTest.java` | 新增 | 登录、JWT、权限守卫单元测试 |

---

## 3. 详细技术规格

### 3.1 认证接口契约

1. **`POST /api/auth/login`**（白名单放行）
   - 入参：`LoginRequest(username, password)`（`@NotBlank`）。
   - 用户不存在或密码不匹配 → `BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误")`。
   - `status != 1` → `BizException(ErrorCode.FORBIDDEN, "账号已停用")`。
   - 成功返回 `Result<LoginResponse>`（含 `accessToken`, `tokenType="Bearer"`, `expiresIn`, `user`）。

2. **`GET /api/auth/me`**（需 JWT）
   - 返回 `Result<UserPrincipal>`。

### 3.2 `JwtAuthFilter` 规则

- 白名单：`POST /api/auth/login`、`GET /api/health`、`OPTIONS /**`。
- 其余请求必须携带有效 `Authorization: Bearer <token>`，否则直接写回 HTTP 401 + `Result.fail(ErrorCode.UNAUTHORIZED, ...)`。
- 必须在 `finally` 中调用 `RequestContext.clear()` 防止线程复用串号。

### 3.3 `PortfolioAccessPolicy` 契约

```java
package com.risk.platform.auth.service;

public interface PortfolioAccessPolicy {
    void assertReadable(String portId);
    Set<String> filterReadable(Collection<String> portIds);
}
```

- `dataScope == "ALL"`：直接放行。
- `dataScope == "CUSTOM"`：查 `sys_user_portfolio`（Caffeine 缓存 60s），无权时抛出 `BizException(ErrorCode.FORBIDDEN, "无权访问该组合: " + portId)`。

---

## 4. 依赖与防回归约束

- `com.risk.common` 下所有类严禁 import `com.risk.platform.*` 或 `com.risk.analytics.*`（`ARCH-01`）。
- `com.risk.platform.auth` 下严禁引用任何 `*.mapper.ck.*`（`ARCH-03`）。
- 保持 `GET /api/health` 免鉴权可用。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2-1 | 正确账号密码登录 | HTTP 200，返回合法 JWT 与用户信息 |
| T2-2 | 错误密码或不存在账号 | HTTP 401，`code == "UNAUTHORIZED"` |
| T2-3 | `status = 0` 停用账号登录 | HTTP 403，`code == "FORBIDDEN"` |
| T2-4 | 无 Token 访问 `GET /api/auth/me` | HTTP 401 |
| T2-5 | `data_scope = 'CUSTOM'` 校验未授权组合 | 抛出 `BizException(ErrorCode.FORBIDDEN)` |
| T2-6 | 执行 `./scripts/arch-check.sh` | ArchUnit 全部通过，无文件超 500 行 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
./scripts/arch-check.sh
```