# Phase 0 Spec Overview：架构宪法与自动化自检门禁基建

## 1. 背景与目标

本项目旨在重构风险绩效（投后分析）系统。为防止系统在长期迭代和高频 AI 编程协作中再次退化为耦合失控的“巨石”或“伪微服务”，Phase 0 先于任何业务代码落地，完成**架构分层定型**与**机器可执行的自动化自检门禁**建设。

Phase 0 核心目标：
1. 确立全新独立仓库的标准目录骨架与三层单向后端包结构（`com.risk.common`、`com.risk.platform.*`、`com.risk.analytics.*`）。
2. 编写精炼、无歧义的根目录架构宪法 `AGENTS.md`（及 `.cursor/rules/arch.mdc` 映射入口），供 AI 编程工具在每次会话启动时加载。
3. 落地后端自动化架构门禁 `ArchitectureGuardTest`（基于 ArchUnit），在编译测试期硬拦截违规跨层依赖、切片互调、双数据源混用、金融浮点字段与隐式 `Map` 契约。
4. 落地 ClickHouse Mapper 静态扫描门禁 `CkMapperLintTest`，硬拦截 `SELECT *`、`FINAL`、未授权 `JOIN` 及无分区表缺 `LIMIT`。
5. 提供一键自检脚本 `scripts/arch-check.sh` 与 `scripts/arch-check.ps1`，串联架构门禁、SQL 静态扫描与单文件行数巡检，作为后续所有 Phase 的统一验收关卡。

---

## 2. 非目标（Out-of-Scope，严禁 AI 越界实现）

以下内容明确不属于 Phase 0，AI 编程工具**严禁**提前实现：
- **严禁编写业务代码**：不写数据库建表脚本、不写 MySQL/CK 双数据源配置类、不写登录鉴权、不写平台日、不写组合分析任何接口（均归属重对齐后的 Phase 1）。
- **严禁初始化前端工程**：`frontend/` 仅保留 `.gitkeep` 与目录规范说明，前端工程与 ESLint 门禁归属 Phase 2。
- **严禁引入重型中间件或多余框架**：不引入 Redis、Nacos、MQ、MyBatis-Plus、Spring Security 完整过滤链。

---

## 3. 整体架构与分层规范

### 3.1 仓库顶层目录拓扑

```text
risk-analytics-mvp/
├── AGENTS.md                 # 全局架构宪法（AI 工具首读规则，<=120 行）
├── .cursor/
│   └── rules/
│       └── arch.mdc          # Cursor 规则薄入口（引用 AGENTS.md）
├── scripts/
│   ├── arch-check.sh         # Linux/macOS 一键自检脚本
│   └── arch-check.ps1        # Windows PowerShell 一键自检脚本
├── backend/                  # Spring Boot 3.2 模块化单体 (JDK 17 + Maven + 原生 MyBatis)
├── frontend/                 # Phase 2 Vue3+TS 前端占位目录
├── deploy/
│   └── mysql/                # Phase 1 本机 MySQL 8 容器编排占位目录
└── docs/
    └── phase_0/              # 本阶段规格文档
```

### 3.2 后端三层单向分层与包隔离规则

```text
com.risk
├── analytics                 # [业务垂直切片层] 同级切片严禁互相 import
│   ├── overview              # 产品总览切片（Controller + Service + mapper.ck + dto）
│   ├── holding               # 持仓分析切片
│   └── trade                 # 交易分析切片（后续可平行扩展 attribution / risk / limit）
│
├── platform                  # [稳态底座层] 稳定后默认冻结，供业务切片单向调用
│   ├── config                # 双数据源、MyBatis双Factory、Caffeine、JWT过滤器、全局异常
│   ├── auth                  # 登录、JWT、PortfolioAccessPolicy 组合权限守卫
│   ├── meta                  # platform_date、sys_dict、dwd_ptl_info 组合主数据缓存
│   └── compute               # 预留：未来对接存量 Python fin 服务的防腐层 (ACL)
│
└── common                    # [零依赖原语层] 严禁依赖 platform 或 analytics
                              # 仅放 Result / PageResult / ErrorCode / BizException / UserPrincipal / 纯工具类
```

### 3.3 业务切片内部微观分层（4 种固定角色）

每个 `com.risk.analytics.<domain>` 切片内部只允许包含：
1. `controller/*Controller.java`：参数校验、调用 `PortfolioAccessPolicy`、委派 Service、包装 `Result<T>`。
2. `service/*Service.java`（复杂纯计算可拆 `*Calc.java`）：业务编排、参数防守、纯金融计算。
3. `mapper/ck/*CkMapper.java` + `resources/mapper/ck/<domain>/*.xml`：显式白名单 SQL。
4. `dto/*`：强类型 Request/Response/Row DTO（`BigDecimal` 存金融数值，严禁 `Double`/`Float`/`Map`）。

---

## 4. 跨 Task 共享契约

### 4.1 自动化门禁规则总表

| 规则编号 | 规则名称 | 执行载体 | 触发时机 |
| :--- | :--- | :--- | :--- |
| `ARCH-01` | 三层单向依赖（`common` 零业务依赖；`platform` 禁依赖 `analytics`） | `ArchitectureGuardTest` | `mvn test` |
| `ARCH-02` | 同级业务切片零互调（`analytics.<A>` 禁依赖 `analytics.<B>`） | `ArchitectureGuardTest` | `mvn test` |
| `ARCH-03` | 双数据源物理隔离（`analytics` 禁依赖任何 `*.mapper.mysql.*`） | `ArchitectureGuardTest` | `mvn test` |
| `ARCH-04` | 金融零浮点与强类型契约（`analytics..dto..` 禁含 `Double/Float/double/float`；Controller 禁返回裸 `Map`） | `ArchitectureGuardTest` | `mvn test` |
| `ARCH-05` | 组合权限强制闭环（`analytics..controller..` 或其直接调用的 `service` 必须依赖 `PortfolioAccessPolicy`） | `ArchitectureGuardTest` | `mvn test` |
| `SQL-01` | CK XML 禁 `SELECT *` 与 `FINAL` | `CkMapperLintTest` | `mvn test` |
| `SQL-02` | CK XML 禁未白名单放行的 `JOIN` | `CkMapperLintTest` | `mvn test` |
| `SQL-03` | `dwd_trn_trade` 明细查询必须包含 `LIMIT`（`COUNT(*)` 统计除外） | `CkMapperLintTest` | `mvn test` |
| `SIZE-01` | 单个 Java 源文件行数软告警 `300` 行、硬阻断 `500` 行 | `arch-check.sh/.ps1` | 提交/验收前 |

### 4.2 自检脚本退出码契约

- `0`：全部门禁测试通过，且无超过硬上限（500 行）的源文件。
- 非 `0`：任意 ArchUnit 规则、SQL 扫描规则或文件行数硬上限失败，直接阻断验收。

---

## 5. 全局不变量与防回归红线

1. **门禁不得被静默跳过**：严禁在 `pom.xml` 中配置 `skipTests=true`，严禁在门禁测试类上添加 `@Disabled`。
2. **空包安全**：Phase 0 阶段尚无真实业务类与 XML 文件，ArchUnit 规则必须显式声明 `.allowEmptyShould(true)`，SQL 扫描在目录为空时必须安全通过，同时必须通过内置的**负向自测用例**验证门禁确实会拦截违规样本。
3. **无外部依赖**：Phase 0 的全部测试与脚本必须在无 Docker、无 MySQL、无 ClickHouse 的离线环境下 100% 通过。

---

## 6. Task 拆分与串行依赖清单

| 序号 | 文件名 | 核心交付 | 前置依赖 |
| :--- | :--- | :--- | :--- |
| Task 1 | `phase_0_01_TASK1_REPO_AND_AI_RULES.md` | 仓库骨架、后端最小 `pom.xml` 与三层包占位、`AGENTS.md` 与 `.cursor/rules/arch.mdc` | 无 |
| Task 2 | `phase_0_02_TASK2_ARCHUNIT_GUARD.md` | 引入 ArchUnit 5，落地 `ArchitectureGuardTest`（含 `ARCH-01`~`ARCH-05` 及负向验证测试） | Task 1 |
| Task 3 | `phase_0_03_TASK3_SQL_LINT_AND_CHECK_SCRIPT.md` | 落地 `CkMapperLintTest`（含 `SQL-01`~`SQL-03` 及负向样本测试）+ 跨平台一键自检脚本 `arch-check.sh/.ps1` | Task 2 |