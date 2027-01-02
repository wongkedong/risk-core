# Phase 4D - Task 1：后端生产加固、健康探针与 MySQL 从零空库幂等初始化

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 新增 `backend/src/main/resources/application-prod.yml`：
   - 全部敏感与环境相关项（MySQL、ClickHouse、JWT 密钥、CORS、端口、导出上限）严格外部化为环境变量占位；
   - 关闭开发期冗余 SQL 控制台打印，收口连接池与 ClickHouse `max_execution_time=15` 护栏。
2. 落地 `ProdSecurityStartupValidator`（`@Profile("prod")`）：
   - 启动期校验 `app.jwt.secret` 非空、长度 $\ge 32$ 字符且不等于任何已知开发默认值；不满足则直接抛出 `IllegalStateException` 阻断启动。
3. 落地受控只读健康探针 `GET /api/health`（匿名可访问，供 Docker `healthcheck` 与 Nginx/运维监控使用）：
   - 返回强类型 `HealthStatusDto`（`status`: `UP`/`DOWN`、`mysql`: `UP`/`DOWN`、`clickhouse`: `UP`/`DOWN`、`timestamp`），内部执行轻量 `SELECT 1`（带短超时），**严禁向响应体暴露异常堆栈或数据库连接串**。
4. 新增生产级日志配置 `backend/src/main/resources/logback-spring.xml`：按天/大小滚动归档（默认保留 30 天），确保密码与 Token 绝不落盘。
5. 梳理 `deploy/mysql/init/` 下 Phase 1–4C 全部初始化与迁移脚本，新增一键按序执行脚本 `deploy/mysql/init-all.sh` 与 `deploy/mysql/init-all.ps1`（保留现有 `tester`/`ADMIN` 与 `analyst`/`USER` 初始账号），并在全新空库上验证“首次执行成功 + 二次重跑 100% 幂等”。
6. 补充单元测试覆盖弱密钥启动阻断与 `/api/health` 正常/降级响应。

### 不做什么（Out of Scope）
- 不修改任何业务查询逻辑、接口契约与现有初始账号密码。
- 不修改 `frontend/` 代码（归属 Task 2）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/resources/application-prod.yml` | 新增 | 生产 Profile 外部化环境变量配置 |
| `backend/src/main/resources/logback-spring.xml` | 新增 | 结构化滚动日志配置（按天/大小切分） |
| `backend/src/main/java/com/risk/platform/config/ProdSecurityStartupValidator.java` | 新增 | `prod` Profile 下 JWT 强密钥启动门禁 |
| `backend/src/main/java/com/risk/platform/health/HealthStatusDto.java` | 新增 | 强类型健康探针响应 DTO |
| `backend/src/main/java/com/risk/platform/health/HealthController.java` | 新增 | `GET /api/health` 受控探针（检测 MySQL 与 CK 连通性，不暴露敏感信息） |
| `deploy/mysql/init-all.sh` & `deploy/mysql/init-all.ps1` | 新增 | 跨平台按序执行全量 MySQL 初始化脚本 |
| `backend/src/test/java/com/risk/platform/config/ProdSecurityStartupValidatorTest.java` | 新增 | 弱密钥/默认密钥阻断与合法密钥放行单测 |
| `backend/src/test/java/com/risk/platform/health/HealthControllerTest.java` | 新增 | 健康探针 UP/DOWN 状态与零敏感信息泄露单测 |

---

## 3. 详细技术规格

### 3.1 `/api/health` 安全规范

- 在鉴权拦截器/白名单中放行 `GET /api/health`；不触发 `@AuditLog` 以防探针刷爆审计表。
- 当 MySQL 或 ClickHouse 任一探活失败时，返回 HTTP `503` 与 `status = "DOWN"`（不输出 SQL 异常详情）。

---

## 4. 依赖与防回归约束

- 严禁破坏 `dev` 默认启动体验（未开启 `prod` Profile 时保持开发开箱即用）。
- 全量后端单测、`ArchUnit` 与 `CkMapperLintTest` 必须 100% 通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4D-1-1 | `ProdSecurityStartupValidator` 传入空值或 16 位弱密钥 | 抛 `IllegalStateException` 阻断启动；传入 32 位以上随机密钥正常放行 |
| T4D-1-2 | 匿名请求 `GET /api/health` | 正常返回 `200` 与 `UP` 状态，不触发审计落库、不泄露敏感信息 |
| T4D-1-3 | 在全新空库按序执行 `init-all` 两次 | 首次建库灌数成功，二次重跑 0 报错且 `tester`/`analyst` 账号完整就位 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```