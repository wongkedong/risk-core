# Phase 0 - Task 3：CK Mapper SQL 静态扫描与跨平台一键自检脚本

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 编写 `CkMapperLintTest.java`，遍历 `backend/src/main/resources/mapper/ck/**/*.xml`，对所有 ClickHouse SQL 执行确定性静态扫描（`SQL-01`、`SQL-02`、`SQL-03`），并附带负向样本自测验证拦截能力。
2. 编写跨平台一键自检脚本 `scripts/arch-check.sh`（Linux/macOS）与 `scripts/arch-check.ps1`（Windows PowerShell），一键串联：
   - `backend` 架构与 SQL 门禁测试（`mvn test`）；
   - Java 源文件行数巡检（>300 行打印 `[WARN]`，>500 行打印 `[FAIL]` 并以非 0 退出码阻断）。

### 不做什么（Out of Scope）
- 不编写真实的业务 MyBatis XML（归属 Phase 1）。
- 不引入 Checkstyle/PMD/SpotBugs 等重型插件，保持门禁零额外学习成本、毫秒级执行。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/test/java/com/risk/arch/CkSqlLinter.java` | 新增 | 纯 Java XML/SQL 静态扫描工具类（解析 `<select>/<insert>/<update>/<delete>` 节点） |
| `backend/src/test/java/com/risk/arch/CkMapperLintTest.java` | 新增 | 扫描主目录 `mapper/ck/**/*.xml` + 负向违规 XML 字符串自测 |
| `scripts/arch-check.sh` | 新增 | Linux/macOS 一键自检脚本（赋予可执行权限） |
| `scripts/arch-check.ps1` | 新增 | Windows PowerShell 一键自检脚本 |

---

## 3. 详细技术规格

### 3.1 `CkSqlLinter.java` 静态扫描规则

使用 JDK 内置 `javax.xml.parsers.DocumentBuilderFactory` 解析 XML，提取所有 SQL 语句节点文本（去除 XML 注释与多余空白后做大小写不敏感匹配）：

1. **`SQL-01a`（严禁写操作）**：CK 目录下的 XML 中**严禁**出现 `<insert>`、`<update>`、`<delete>` 标签。
2. **`SQL-01b`（严禁 `SELECT *`）**：正则 `\bSELECT\s+\*` 或 `\bSELECT\s+[A-Za-z0-9_]+\.\*` 命中即报错。
3. **`SQL-01c`（严禁 `FINAL`）**：正则 `\bFINAL\b` 命中即报错。
4. **`SQL-02`（严禁未授权 `JOIN`）**：正则 `\bJOIN\b` 命中即报错，除非该 `<select>` 节点上方或内部显式包含白名单注释 `<!-- @allow-ck-join: <reason> -->`。
5. **`SQL-03`（无分区表 `dwd_trn_trade` 强制分页）**：当 SQL 文本包含 `\bdwd_trn_trade\b` 且不包含 `\bCOUNT\s*\(` 时，必须同时包含 `\bLIMIT\b`，否则报错。

### 3.2 `CkMapperLintTest.java` 验收用例要求

- 主扫描方法 `lintAllCkMappers()`：扫描 `src/main/resources/mapper/ck` 下全部 `.xml` 文件；若目录下暂无 `.xml` 文件，直接通过。
- 负向自测方法：使用内存 XML 字符串分别测试触发 `SQL-01a/b/c`、`SQL-02`（含带白名单注释放行用例）、`SQL-03`，确保每条规则都能精准返回违规列表。

### 3.3 一键自检脚本（`scripts/arch-check.sh` & `scripts/arch-check.ps1`）

脚本执行步骤严格如下：
1. **步骤 1（门禁与单元测试）**：进入 `backend/` 执行 `mvn test`；失败则立即退出并返回非 0。
2. **步骤 2（单文件行数巡检）**：遍历 `backend/src/main/java/**/*.java`：
   - 行数 `> 500`：输出 `[FAIL] <file> (<lines> lines > 500)`，标记失败；
   - 行数 `> 300` 且 `<= 500`：输出 `[WARN] <file> (<lines> lines > 300)`，不阻断；
   - 若存在任意 `[FAIL]`，脚本返回退出码 `1`。
3. **步骤 3（汇总输出）**：全部通过时输出 `[PASS] Architecture & SQL lint checks passed.` 并返回 `0`。

---

## 4. 依赖与防回归约束

- 严禁破坏 Task 2 的 `ArchitectureGuardTest` 与 `ArchitectureGuardSelfTest`。
- 脚本不得依赖外部非标工具（如 `jq`、`python`），仅依赖 POSIX Shell / PowerShell 与 `mvn`。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T0-3-1 | `mapper/ck/` 目录为空时运行 `CkMapperLintTest` | 绿灯通过 |
| T0-3-2 | 负向 XML 样本含 `SELECT *`、`FINAL`、`JOIN`、`dwd_trn_trade` 缺 `LIMIT` | 全部被 `CkSqlLinter` 精准检出 |
| T0-3-3 | 带 `<!-- @allow-ck-join: test -->` 注释的 `JOIN` 样本 | 被白名单放行，不报错 |
| T0-3-4 | 执行 `./scripts/arch-check.sh`（或 `.\scripts\arch-check.ps1`） | 串联运行全部门禁测试与行数巡检，输出 `[PASS]` 且退出码为 0 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 运行全部后端门禁测试
cd backend && mvn clean test

# 2. 运行一键自检脚本（Linux/macOS）
chmod +x scripts/arch-check.sh
./scripts/arch-check.sh

# Windows PowerShell 验收命令
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```