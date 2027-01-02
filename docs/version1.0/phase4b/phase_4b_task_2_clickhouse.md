# Phase 4B - Task 2：异步操作/查询审计、`duration_ms` 标记与 ClickHouse 生产护栏

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.audit` 落地异步审计体系：
   - 定义 `@AuditLog(category, action)` 注解与切面 `AuditLogAspect`：精确统计方法执行耗时 `durationMs`（毫秒）、自动标记 `isSlow = durationMs >= 3000`、记录 `status`（`SUCCESS`/`FAILED`）与截断后的 `errorSummary`、提取脱敏参数摘要（严禁落盘密码/Token）；
   - 配置有界异步线程池（如核心 2 线程、最大 4 线程、队列容量 500、拒绝策略 `DiscardPolicy` + `WARN` 日志），确保写库失败或满载**绝不阻塞、绝不影响业务接口响应**；
   - 覆盖 4 类动作：`AUTH`（登录/登出）、`ADMIN_WRITE`（平台日、指标、系统模板、字典、用户与授权写接口）、`EXPORT`（预留供 Task 3 导出端点挂接）以及 `QUERY`（`/api/analytics/**` 核心业务查询接口）；
   - 落地只读管理接口 `GET /api/admin/audit-logs`（`ADMIN` 鉴权，支持 `startTime`, `endTime`, `username`, `category`, `onlySlow`, `onlyFailed`, `page`, `size` 筛选分页）。
2. 落地 ClickHouse 生产护栏与导出限流：
   - 在 ClickHouse 数据源/连接配置中统一设置执行超时（`max_execution_time = 15` 秒）；
   - 在 `CkMetricProjector` 及 MyBatis CK 拦截器中增加耗时观测：单次 CK 查询耗时 $\ge 3000\text{ms}$ 输出结构化 `WARN` 慢查询日志（含 SQL 标识与耗时）；
   - 在 `com.risk.platform.export` 新增轻量并发信号量 `ExportConcurrencyGuard`（全局上限 3、单用户上限 1，超限抛 `BizException(ErrorCode.TOO_MANY_REQUESTS)` 映射 HTTP `429`）。

### 不做什么（Out of Scope）
- 不提供 `sys_audit_log` 的修改或删除接口。
- 不审计 `/api/meta/dicts`、导航/健康检查等静默高频读接口。
- 不实现具体流式 CSV 导出逻辑（归属 Task 3）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/audit/AuditCategory.java` | 新增 | 审计分类枚举（`AUTH`, `ADMIN_WRITE`, `EXPORT`, `QUERY`） |
| `backend/src/main/java/com/risk/platform/audit/AuditLog.java` | 新增 | `@AuditLog` 注解 |
| `backend/src/main/java/com/risk/platform/audit/entity/SysAuditLogEntity.java` | 新增 | `sys_audit_log` 实体（含 `durationMs`, `isSlow`, `status`, `errorSummary`, `paramsSummary`） |
| `backend/src/main/java/com/risk/platform/audit/dto/AuditLogDto.java` | 新增 | 审计日志查询响应 DTO |
| `backend/src/main/java/com/risk/platform/audit/mapper/mysql/SysAuditLogMapper.java` | 新增 | 插入与只读分页查询 Mapper |
| `backend/src/main/resources/mapper/mysql/SysAuditLogMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/audit/service/AuditLogAsyncWriter.java` | 新增 | 有界异步写库与降级丢弃保护 |
| `backend/src/main/java/com/risk/platform/audit/AuditLogAspect.java` | 新增 | 切面拦截、脱敏参数摘要提取、`durationMs` 与 `isSlow` 计算 |
| `backend/src/main/java/com/risk/platform/audit/controller/AuditLogAdminController.java` | 新增 | 只读接口 `GET /api/admin/audit-logs` |
| `backend/src/main/java/com/risk/platform/ck/CkSlowQueryInterceptor.java` | 新增 | MyBatis CK 慢查询（$\ge 3000\text{ms}$）结构化告警拦截器 |
| `backend/src/main/java/com/risk/platform/export/ExportConcurrencyGuard.java` | 新增 | 导出并发信号量（单用户 1、全局 3，超限返回 HTTP `429`） |
| `backend/src/main/resources/application.yml` | 修改 | ClickHouse 连接参数补充 `max_execution_time=15` |
| `backend/src/test/java/com/risk/platform/audit/AuditLogAspectTest.java` | 新增 | 脱敏、`isSlow` 标记与异常降级单测 |
| `backend/src/test/java/com/risk/platform/export/ExportConcurrencyGuardTest.java` | 新增 | 单用户与全局并发超限 `429` 单测 |

---

## 3. 详细技术规格

### 3.1 参数脱敏与长度截断

- 参数摘要生成时自动屏蔽字段名包含 `password`、`pwd`、`token`、`secret` 的值（替换为 `***`）；
- `params_summary` 截断至 `<= 500` 字符，`error_summary` 截断至 `<= 300` 字符，防止大入参撑爆单行。

### 3.2 `ErrorCode.TOO_MANY_REQUESTS` 映射

- 在 `ErrorCode` 与全局异常处理器中补充 `TOO_MANY_REQUESTS` 映射至 HTTP `429`，供 `ExportConcurrencyGuard` 复用。

---

## 4. 依赖与防回归约束

- 严禁在 `AuditLogAspect` 中吞掉业务方法原有异常：记录失败审计后必须原样重抛业务异常。
- 单文件严格控制在 300 行以内。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4B-2-1 | 模拟登录、修改字典、调用 `/api/analytics/overview` | `sys_audit_log` 异步落盘对应 `AUTH`/`ADMIN_WRITE`/`QUERY` 记录，密码已脱敏且 `duration_ms` 有值 |
| T4B-2-2 | 模拟方法耗时 3200ms 或抛出异常 | `is_slow = true`、`status = 'FAILED'` 且原业务异常正常抛出 |
| T4B-2-3 | 同一用户并发抢占 2 次 `ExportConcurrencyGuard` | 第 2 次立即抛 `TOO_MANY_REQUESTS`（HTTP `429`） |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```