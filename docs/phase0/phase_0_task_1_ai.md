# Phase 0 - Task 1：仓库骨架、最小 Maven 工程与 AI 架构宪法

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 初始化全新独立仓库的顶层目录结构与 `.gitignore`。
2. 初始化 `backend/pom.xml`（Spring Boot 3.2.x 父工程 + JDK 17 + JUnit 5 基础依赖）以及 `com.risk.common`、`com.risk.platform`、`com.risk.analytics` 三层包目录占位。
3. 编写仓库根目录 `AGENTS.md`（精炼、确定性、不超过 120 行）与 `.cursor/rules/arch.mdc`（薄入口文件），作为所有 AI 编程工具的常驻架构宪法。

### 不做什么（Out of Scope）
- 不编写 ArchUnit 测试代码（归属 Task 2）。
- 不编写 SQL 扫描测试与 Shell/PowerShell 脚本（归属 Task 3）。
- 不编写 MySQL/CK 数据源配置、Docker Compose 或任何业务代码（归属 Phase 1）。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `.gitignore` | 新增 | 忽略 `target/`、`application-local.yml`、`.env`、`node_modules/`、`dist/`、IDE 目录 |
| `AGENTS.md` | 新增 | 全局架构宪法（目录规范、三层依赖、禁令清单、黄金切片约定、自检命令） |
| `.cursor/rules/arch.mdc` | 新增 | Cursor 自动加载规则文件（`alwaysApply: true`，指向并摘要 `AGENTS.md`） |
| `frontend/.gitkeep` | 新增 | Phase 2 前端占位 |
| `deploy/mysql/.gitkeep` | 新增 | Phase 1 本机 MySQL 编排占位 |
| `backend/pom.xml` | 新增 | 最小 Spring Boot 3.2.x + JDK 17 Maven 工程骨架 |
| `backend/src/main/java/com/risk/common/.gitkeep` | 新增 | 零依赖原语层占位 |
| `backend/src/main/java/com/risk/platform/.gitkeep` | 新增 | 稳态底座层占位 |
| `backend/src/main/java/com/risk/analytics/.gitkeep` | 新增 | 业务垂直切片层占位 |
| `backend/src/main/resources/mapper/ck/.gitkeep` | 新增 | CK MyBatis XML 目录占位 |
| `backend/src/main/resources/mapper/mysql/.gitkeep` | 新增 | MySQL MyBatis XML 目录占位 |

---

## 3. 详细技术规格

### 3.1 `AGENTS.md` 编写规范（严格 <= 120 行）

内容必须确定、无废话，固定包含以下 5 个小节：
1. **技术栈与目录锚点**：明确 JDK 17、Spring Boot 3.2、原生 MyBatis（XML 白名单 SQL）、MySQL 8（仅配置）+ ClickHouse（只读业务）。
2. **后端三层单向架构**：贴出 `analytics -> platform -> common` 依赖图，明确 `analytics.<domain>` 同级切片严禁互调。
3. **开发红线（禁止清单）**：
   - 严禁 `SELECT *`、严禁 CK `FINAL`、严禁 CK 未授权大表 `JOIN`、严禁 `dwd_trn_trade` 缺 `LIMIT`。
   - 严禁在金融 DTO 中使用 `double`/`float`/`Double`/`Float`，必须使用 `BigDecimal`。
   - 严禁接口层使用 `Map<String, Object>`。
   - 严禁引入 Redis/Nacos/MQ/MyBatis-Plus 等未批准中间件。
   - 严禁在 `analytics` 中注入任何 `*.mapper.mysql.*`。
   - 严禁跳过 `PortfolioAccessPolicy` 权限校验。
4. **单文件体积约束**：Java 源文件软上限 300 行、硬上限 500 行；Controller 方法只做参数校验、权限守卫与 Service 委派。
5. **每次交付必跑命令**：显式写出 `./scripts/arch-check.sh`（Windows 下 `.\scripts\arch-check.ps1`），未通过禁止声明完成。

### 3.2 `.cursor/rules/arch.mdc` 规范

使用 Cursor 标准 Frontmatter：
```markdown
---
description: Risk Analytics MVP 架构分层与编码红线约束
globs: ["backend/**/*", "frontend/**/*"]
alwaysApply: true
---
```
正文简明要求 AI 在修改任何代码前先遵循根目录 `AGENTS.md`，并在修改完成后执行自检脚本。

### 3.3 `backend/pom.xml` 规范

- `parent`：`org.springframework.boot:spring-boot-starter-parent:3.2.5`
- `groupId`：`com.risk`，`artifactId`：`risk-core`，`version`：`0.1.0-SNAPSHOT`
- `java.version`：`17`
- 依赖先只引入 `spring-boot-starter-web` 与 `spring-boot-starter-test`（`scope=test`），确保 `mvn test-compile` 可快速离线/在线跑通。

---

## 4. 依赖与防回归约束

- `AGENTS.md` 行数必须控制在 120 行以内，防止挤占 AI 上下文窗口。
- 不得在 `backend/src/main/java` 下创建任何带有临时硬编码数据的业务类。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T0-1-1 | 检查仓库目录与 `.gitignore` | 所有占位目录存在，`application-local.yml` 与 `target/` 在忽略规则中 |
| T0-1-2 | 检查 `AGENTS.md` 行数与核心要素 | `wc -l AGENTS.md` 小于等于 120 行，包含三层架构、禁令清单与自检命令 |
| T0-1-3 | 执行 `cd backend && mvn test-compile` | 编译成功，退出码为 0 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 校验 AGENTS.md 行数 <= 120
wc -l AGENTS.md

# 2. 校验 Maven 骨架可编译
cd backend && mvn clean test-compile
```