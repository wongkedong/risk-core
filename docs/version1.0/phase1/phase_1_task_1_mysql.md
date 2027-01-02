# Phase 1 - Task 1：本机 MySQL 容器与双数据源物理隔离底座

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/` 下编写 `docker-compose.yml` 与自动初始化脚本 `01_schema.sql`、`02_seed.sql`，拉起本机 MySQL 8 容器并创建 `risk_mvp` 库及 4 张极简表。
2. 在 Phase 0 已有 `backend/pom.xml` 基础上补充 MyBatis、MySQL 驱动、ClickHouse JDBC、Caffeine、JJWT、Validation、H2（测试用）依赖。
3. 在 `com.risk.platform.config` 下实现 **MySQL 读写数据源 (`mysqlDs`)** 与 **ClickHouse 只读数据源 (`ckDs`)** 的物理隔离（双 `DataSource` + 双 `SqlSessionFactory` + 双 `@MapperScan`）。
4. 提供 `GET /api/health` 接口，探测双源连通性（支持 CK 暂未配置时延迟探测，不阻塞应用启动）。

### 不做什么（Out of Scope）
- 不实现登录、JWT、权限拦截器与 `GlobalExceptionHandler`（归属 Task 2）。
- 不实现平台日、字典、组合分析接口（归属 Task 3/4）。
- 不修改 ClickHouse 任何表结构，不修改 Phase 0 门禁规则。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/docker-compose.yml` | 新增 | 本机 MySQL 8.0 容器编排（映射 `${MYSQL_PORT:-3307}:3306`） |
| `deploy/mysql/init/01_schema.sql` | 新增 | `risk_mvp` 4 张表 DDL（`sys_user`, `sys_user_portfolio`, `sys_config`, `sys_dict`） |
| `deploy/mysql/init/02_seed.sql` | 新增 | 预置业务测试账号（BCrypt）、初始 `platform_date`、默认区间天数 |
| `backend/pom.xml` | 修改 | 补充 MyBatis、MySQL、ClickHouse JDBC、Caffeine、JJWT、Validation、H2 依赖 |
| `backend/src/main/java/com/risk/RiskCoreApplication.java` | 新增 | 启动类（排除 `DataSourceAutoConfiguration`、`MybatisAutoConfiguration`） |
| `backend/src/main/java/com/risk/platform/config/MysqlDataSourceConfig.java` | 新增 | `mysqlDs` + `mysqlSqlSessionFactory` + `@MapperScan("com.risk.**.mapper.mysql")` |
| `backend/src/main/java/com/risk/platform/config/ClickHouseDataSourceConfig.java` | 新增 | `ckDs` + `ckSqlSessionFactory` + `@MapperScan("com.risk.**.mapper.ck")` |
| `backend/src/main/java/com/risk/platform/config/HealthController.java` | 新增 | `GET /api/health` 双源连通性探针 |
| `backend/src/main/resources/application.yml` | 新增 | 基础配置与环境变量占位符（含 CK 只读/超时/行数参数） |
| `backend/src/main/resources/application-local.yml.example` | 新增 | 本地配置模板（供复制为 `application-local.yml` 填入测试 CK 凭据） |
| `backend/src/test/java/com/risk/RiskCoreApplicationTests.java` | 新增 | Spring 上下文加载与双数据源 Bean 隔离验证测试 |

---

## 3. 详细技术规格

### 3.1 本机 MySQL 容器与 4 张表 DDL（`deploy/mysql/init/01_schema.sql`）

- 4 张表结构严格锁定：
  1. `sys_user`：`id (BIGINT PK AI)`, `username (VARCHAR(64) UK)`, `password_hash (VARCHAR(100))`, `real_name (VARCHAR(64))`, `role_code (VARCHAR(16) DEFAULT 'USER')`, `data_scope (VARCHAR(16) DEFAULT 'CUSTOM')` (`ALL` / `CUSTOM`), `status (TINYINT DEFAULT 1)`, `created_at`, `updated_at`。
  2. `sys_user_portfolio`：`id (BIGINT PK AI)`, `user_id (BIGINT)`, `port_id (VARCHAR(64))`, `created_at`，唯一索引 `uk_user_port (user_id, port_id)`。
  3. `sys_config`：`config_key (VARCHAR(64) PK)`, `config_value (VARCHAR(256))`, `description (VARCHAR(256))`, `updated_at`。
  4. `sys_dict`：`id (BIGINT PK AI)`, `dict_type (VARCHAR(64))`, `item_code (VARCHAR(64))`, `item_label (VARCHAR(128))`, `sort_order (INT DEFAULT 0)`, `status (TINYINT DEFAULT 1)`，唯一索引 `uk_type_code (dict_type, item_code)`。

### 3.2 种子数据（`deploy/mysql/init/02_seed.sql`）

- 默认测试用户：`username = 'tester'`，密码 `Risk@123456` 的标准 BCrypt 哈希，`role_code = 'USER'`，`data_scope = 'ALL'`，`status = 1`。
- 系统参数：`platform_date = '2026-12-31'`、`default_date_range_days = '90'`。

### 3.3 双数据源隔离与 CK 防护规范

- **MySQL (`mysqlDs`)**：`@Primary`，Mapper XML 路径 `classpath*:mapper/mysql/**/*.xml`，开启 `mapUnderscoreToCamelCase = true`。
- **ClickHouse (`ckDs`)**：
  - 使用 `com.clickhouse:clickhouse-jdbc`（0.6.x，classifier `all`）+ HikariCP。
  - `initializationFailTimeout = -1`（允许测试 CK 暂未配置时应用正常启动）。
  - JDBC URL 默认拼接：`?readonly=1&max_execution_time=15&max_result_rows=50000&socket_timeout=20000`。
  - Mapper XML 路径 `classpath*:mapper/ck/**/*.xml`，开启 `mapUnderscoreToCamelCase = true`。

### 3.4 健康检查接口契约

- `GET /api/health`：返回强类型 `HealthStatusDto`（严禁返回 `Map<String, Object>`，遵守 `ARCH-04`），包含 `status`、`mysql`（`status`, `error`）、`clickhouse`（`status`, `error`），各自执行 `SELECT 1`（3 秒超时保护）。

---

## 4. 依赖与防回归约束

- `HealthController` 必须返回强类型 DTO，严禁返回 `Map`。
- `application.yml` 中严禁硬编码真实 CK 地址或密码，必须使用 `${CK_URL:...}` 等环境变量占位。
- 必须保持 Phase 0 的 `ArchitectureGuardTest` 与 `CkMapperLintTest` 全部绿色通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T1-1 | 执行 `docker compose -f deploy/mysql/docker-compose.yml up -d` | MySQL 8 容器健康启动，`risk_mvp` 4 张表及种子数据完整 |
| T1-2 | 离线执行 `./scripts/arch-check.sh` | 上下文加载、双数据源 Bean 隔离、ArchUnit、SQL 扫描、行数巡检全部通过 |
| T1-3 | 配置测试 CK 后请求 `GET /api/health` | `mysql.status == "UP"` 且 `clickhouse.status == "UP"` |
| T1-4 | 故意填错 CK 端口后请求 `GET /api/health` | 应用正常启动，`clickhouse.status == "DOWN"` 且返回错误摘要 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 启动本机 MySQL 8 容器并校验
docker compose -f deploy/mysql/docker-compose.yml up -d
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root -e "USE risk_mvp; SHOW TABLES; SELECT username, data_scope FROM sys_user; SELECT * FROM sys_config;"

# 2. 执行 Phase 0 一键自检（含单测 + ArchUnit + SQL Lint + 行数检查）
./scripts/arch-check.sh
```