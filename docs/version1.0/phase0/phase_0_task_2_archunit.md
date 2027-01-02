# Phase 0 - Task 2：ArchUnit 自动化架构门禁测试

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `backend/pom.xml` 中引入 `com.tngtech.archunit:archunit-junit5`（`scope=test`）。
2. 编写主门禁测试 `ArchitectureGuardTest.java`，将 `ARCH-01` 至 `ARCH-05` 固化为 JUnit 5 自动执行规则。
3. 编写门禁自身的负向验证测试 `ArchitectureGuardSelfTest.java`（使用测试包内的违规样本类，验证 ArchUnit 规则确实能精准抓出违规代码，而非“永远绿灯的假测试”）。

### 不做什么（Out of Scope）
- 不编写 CK XML 静态扫描（归属 Task 3）。
- 不编写 Shell/PowerShell 脚本（归属 Task 3）。
- 不在 `src/main/java` 下编写任何业务实现。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/pom.xml` | 修改 | 新增 `archunit-junit5` 测试依赖（版本 `1.3.0`） |
| `backend/src/test/java/com/risk/arch/ArchitectureRules.java` | 新增 | 抽离可复用的 5 条 `ArchRule` 定义，供主门禁与负向自测共同调用 |
| `backend/src/test/java/com/risk/arch/ArchitectureGuardTest.java` | 新增 | 扫描 `com.risk` 主代码路径，执行全部 5 条 `ArchRule` |
| `backend/src/test/java/com/risk/arch/ArchitectureGuardSelfTest.java` | 新增 | 构造内存/测试违规类，断言每条 `ArchRule` 在违规时均抛出 `AssertionError` |

---

## 3. 详细技术规格

### 3.1 `ArchitectureRules.java` 必须实现的 5 条确定性规则

所有规则均需附加 `.allowEmptyShould(true)`（确保 Phase 0 空包时不误报），但一旦 `src/main/java` 中出现对应类即立刻生效：

1. **`ARCH-01`：三层单向依赖**
   - `com.risk.common..` 中的类**严禁**依赖 `com.risk.platform..` 或 `com.risk.analytics..`。
   - `com.risk.platform..` 中的类**严禁**依赖 `com.risk.analytics..`。
2. **`ARCH-02`：同级业务切片零互调**
   - 使用 `SlicesRuleDefinition.slices().matching("com.risk.analytics.(*)..").should().notDependOnEachOther()`。
   - 保证 `analytics.overview`、`analytics.holding`、`analytics.trade` 等任意同级切片之间零交叉引用。
3. **`ARCH-03`：双数据源物理隔离**
   - `com.risk.analytics..` 中的类**严禁**依赖 `..mapper.mysql..`。
   - `com.risk.platform.auth..` 中的类**严禁**依赖 `..mapper.ck..`。
4. **`ARCH-04`：金融零浮点与强类型契约**
   - `com.risk.analytics..dto..` 中的所有类的字段类型**严禁**为 `double.class`、`float.class`、`Double.class`、`Float.class`。
   - 带有 `@RestController` 注解的类，其 `public` 方法的返回类型（含泛型参数）**严禁**为 `java.util.Map`（通过自定义 `ArchCondition<JavaMethod>` 检查原始返回类型及泛型实参）。
5. **`ARCH-05`：组合权限强制闭环**
   - `com.risk.analytics..service..` 中类名以 `Service` 结尾的类，必须依赖 `com.risk.platform.auth.service.PortfolioAccessPolicy`（在 Phase 0 阶段可通过全限定类名字符串匹配，避免强编译依赖尚未创建的 `PortfolioAccessPolicy` 类）。

### 3.2 `ArchitectureGuardTest.java` 扫描范围

- 仅导入主代码类：`new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages("com.risk")`。
- 逐一执行 `ArchitectureRules` 中的 5 条规则。

### 3.3 `ArchitectureGuardSelfTest.java` 负向自测要求

- 在 `com.risk.arch.fixtures`（仅存在于 `src/test/java`）中构造违规测试类，例如：
  - 含 `Double` 字段的 DTO 样本；
  - 返回 `Map<String, Object>` 的 Controller 样本；
  - 跨切片互相引用的两个模拟切片类；
- 使用 `assertThrows(AssertionError.class, () -> rule.check(importedFixtureClasses))` 逐条验证规则拦截有效。

---

## 4. 依赖与防回归约束

- `ArchitectureGuardTest` 必须排除测试目录（`DO_NOT_INCLUDE_TESTS`），防止 `ArchitectureGuardSelfTest` 中的故意违规样本污染主门禁。
- 不得在 `pom.xml` 中修改或移除 Task 1 已有的编译配置。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T0-2-1 | `src/main/java` 为空时执行 `ArchitectureGuardTest` | 5 条规则全部绿灯通过（`allowEmptyShould(true)` 生效） |
| T0-2-2 | 执行 `ArchitectureGuardSelfTest` | 所有负向违规样本均被精准拦截并抛出 `AssertionError`，测试全部通过 |
| T0-2-3 | 临时在 `src/main/java/com/risk/common` 放一个依赖 `platform` 的类（手工抽检后删除） | `ArchitectureGuardTest` 立即红灯失败并报出精确类名 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd backend && mvn clean test -Dtest=ArchitectureGuardTest,ArchitectureGuardSelfTest
```