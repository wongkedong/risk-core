# Phase 1 Spec Overview：风险绩效系统 MVP 最小底座与组合分析基础 Demo（对齐 Phase 0 架构）

## 1. 背景与目标

本阶段承接 **Phase 0（架构宪法与自动化自检门禁）**，在已建立的三层单向架构与 `ArchUnit` / `CkSqlLinter` 门禁保护下，完成生产级后端底座建设，并打通“组合分析”三个独立业务切片的单表基础查数闭环。

Phase 1 核心目标：
1. 通过本机 Docker Compose 拉起全新极简 MySQL 8（库名 `risk_mvp`，仅 4 张表），彻底甩掉老 `cebrisk` 历史包袱。
2. 外部化配置直连现有测试 ClickHouse 业务库（不改动 CK 表结构，不引入额外中间件），实现双数据源物理隔离与 CK 只读/超时/行数防雪崩保护。
3. 在 `com.risk.platform.auth` 下完成标准账号密码登录（BCrypt + JWT，无验证码、无快捷后门）与 `PortfolioAccessPolicy` 组合数据权限守卫。
4. 在 `com.risk.platform.meta` 下完成系统平台日（`platform_date`）、静态字典（`sys_dict`）与 `dwd_ptl_info` 组合主数据 Caffeine 缓存接口。
5. 在 `com.risk.analytics` 下按**垂直切片**落地三个独立 Demo：`overview`（`dwd_val_summary`）、`holding`（`vw_tag_val_pt_detail`）、`trade`（`dwd_trn_trade`）。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 1，AI 编程工具**严禁**引入或提前实现：
- **严禁引入未批准中间件**：禁止引入 Redis、Nacos、Eureka、Kafka、RabbitMQ、DolphinScheduler、XXL-JOB、MyBatis-Plus、Spring Security 完整过滤链。
- **严禁复用老 MySQL 表**：禁止连接老 `cebrisk` 库，禁止引入工作流、`cjc_*`、`jxd_*`、`adpt_*`、`li_*` 等历史表。
- **严禁对接存量服务**：不接入 `datamid`、`fin`、`ycbatch`（`com.risk.platform.compute` 仅保留空包占位）。
- **严禁做复杂业务计算与多表关联**：首期不做 4 表并发聚合、不做 `dwd_ast_info`/`tag_ast_info` 跨表拼装、不做多维分组汇总、不做买卖汇总统计、不做 CSV/Excel 导出。
- **严禁开发前端页面**：前端实现归属 Phase 2。
- **严禁绕过或修改 Phase 0 门禁**：严禁删除、注释或放宽 `ArchitectureGuardTest`、`CkMapperLintTest` 及 `scripts/arch-check.*` 中的任何规则。

---

## 3. 整体架构与包结构锚点（严格对齐 Phase 0）

```text
com.risk
├── common                        # [零依赖原语层] Result / PageResult / ErrorCode / BizException / UserPrincipal / RequestContext
├── platform                      # [稳态底座层]
│   ├── config                    # MysqlDataSourceConfig / ClickHouseDataSourceConfig / GlobalExceptionHandler / JwtAuthFilter / HealthController
│   ├── auth                      # controller / service (含 PortfolioAccessPolicy) / mapper.mysql
│   ├── meta                      # controller / service / dto / mapper.mysql / mapper.ck
│   └── compute                   # 预留空包（未来对接 fin 防腐层）
└── analytics                     # [业务垂直切片层] 同级切片严禁互调，严禁访问 mysqlDs
    ├── overview                  # controller / service / mapper.ck / dto (直查 dwd_val_summary)
    ├── holding                   # controller / service / mapper.ck / dto (直查 vw_tag_val_pt_detail)
    └── trade                     # controller / service / mapper.ck / dto (直查 dwd_trn_trade)
```

---

## 4. 跨 Task 共享契约

### 4.1 统一 HTTP 响应体 `Result<T>`

除 `GET /api/health` 外，所有后端接口必须返回：

```json
{
  "code": "OK",
  "message": "success",
  "data": {},
  "timestamp": "2027-01-01T09:00:00Z"
}
```

### 4.2 统一分页结构 `PageResult<T>`

```json
{
  "items": [],
  "page": 1,
  "size": 50,
  "total": 120
}
```

### 4.3 统一错误码枚举 `ErrorCode`

| Enum 名称 | HTTP 状态码 | `code` 字符串 | 使用场景 |
| :--- | :--- | :--- | :--- |
| `OK` | 200 | `OK` | 正常返回 |
| `BAD_REQUEST` | 400 | `BAD_REQUEST` | 参数校验失败、日期区间非法、分页超限 |
| `UNAUTHORIZED` | 401 | `UNAUTHORIZED` | 未登录、JWT 缺失/过期/签名非法、账号密码错误 |
| `FORBIDDEN` | 403 | `FORBIDDEN` | 账号已停用、无权访问目标 `portId` |
| `NOT_FOUND` | 404 | `NOT_FOUND` | 配置项或资源不存在 |
| `QUERY_TIMEOUT` | 504 | `QUERY_TIMEOUT` | ClickHouse 查询超时 |
| `INTERNAL_ERROR` | 500 | `INTERNAL_ERROR` | 未预期系统异常 |

### 4.4 数值与日期序列化规范

- **日期格式**：所有入参和出参日期统一使用 ISO-8601 字符串 `yyyy-MM-dd`（Java 类型 `LocalDate`）。
- **高精度数值**：CK 的 `Decimal(30, 4)`、`Decimal(30, 14)` 统一映射为 `BigDecimal`，严禁使用 `Double` / `Float`（由 `ARCH-04` 自动拦截）。

---

## 5. 全局不变量与防回归红线

1. **所有 Task 交付必须通过 Phase 0 一键自检**：`./scripts/arch-check.sh`（或 `.\scripts\arch-check.ps1`）退出码必须为 `0`。
2. **双数据源硬隔离**：MySQL Mapper 必须位于 `*.mapper.mysql` 包并扫描 `mapper/mysql/**/*.xml`；CK Mapper 必须位于 `*.mapper.ck` 包并扫描 `mapper/ck/**/*.xml`。
3. **权限前置闭环**：`com.risk.analytics.<domain>.service.*Service` 必须注入 `com.risk.platform.auth.service.PortfolioAccessPolicy` 并在查库前调用 `assertReadable(portId)`（由 `ARCH-05` 自动校验）。
4. **离线单测独立运行**：所有单元测试不得依赖外部测试 CK，`mvn test` 必须在离线环境下 100% 通过。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_1_01_TASK1_INFRA_DB.md` | 本机 MySQL 8 Docker Compose 与 4 表初始化/种子脚本、双数据源隔离配置与 `/api/health` | Phase 0 完成 |
| Task 2 | `phase_1_02_TASK2_AUTH_GUARD.md` | `common` 统一响应/异常体系、`platform.auth` 标准 JWT 登录与 `PortfolioAccessPolicy` | Task 1 |
| Task 3 | `phase_1_03_TASK3_META_CONFIG.md` | `platform.meta` 平台日配置读写、`sys_dict` 静态字典、`dwd_ptl_info` 组合主数据 Caffeine 缓存 | Task 2 |
| Task 4 | `phase_1_04_TASK4_DEMO_ANALYTICS.md` | `analytics.overview` / `analytics.holding` / `analytics.trade` 三个独立垂直切片 Demo | Task 3 |