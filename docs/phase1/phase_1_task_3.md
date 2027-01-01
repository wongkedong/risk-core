# Phase 1 - Task 3：系统平台日、静态字典与组合主数据缓存

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `com.risk.platform.meta` 下实现 MySQL `sys_config` 读写，提供系统平台日（`platform_date`）与默认区间天数查询及平台日更新接口。
2. 实现 MySQL `sys_dict` 只读查询接口（Caffeine 缓存）。
3. 实现 ClickHouse `dwd_ptl_info` 组合主数据只读服务：按当前 `platform_date` 截取有效拉链快照，加载至 Caffeine 本地缓存（TTL 10 分钟），并结合 `PortfolioAccessPolicy` 过滤后返回。
4. 更新 `platform_date` 时自动清空组合主数据缓存。

### 不做什么（Out of Scope）
- 不在 MySQL 中复制或存储组合主数据。
- 不做组合树汇总计算（首期返回扁平列表，保留 `parentPortId` 字段）。
- 不做字典后台增删改管理接口。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `backend/src/main/java/com/risk/platform/meta/mapper/mysql/SysConfigMapper.java` | 新增 | MySQL 读写 `sys_config` |
| `backend/src/main/resources/mapper/mysql/SysConfigMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/meta/mapper/mysql/SysDictMapper.java` | 新增 | MySQL 查询 `sys_dict` |
| `backend/src/main/resources/mapper/mysql/SysDictMapper.xml` | 新增 | 白名单 SQL |
| `backend/src/main/java/com/risk/platform/meta/mapper/ck/PortfolioMetaCkMapper.java` | 新增 | CK 只读查询 `dwd_ptl_info` |
| `backend/src/main/resources/mapper/ck/meta/PortfolioMetaCkMapper.xml` | 新增 | 白名单 SQL（遵守 `SQL-01`~`SQL-02`） |
| `backend/src/main/java/com/risk/platform/meta/dto/SystemContextDto.java` | 新增 | `platformDate`, `defaultDateRangeDays` |
| `backend/src/main/java/com/risk/platform/meta/dto/UpdatePlatformDateRequest.java` | 新增 | 平台日更新入参 |
| `backend/src/main/java/com/risk/platform/meta/dto/PortfolioItemDto.java` | 新增 | 组合选择器基础 DTO |
| `backend/src/main/java/com/risk/platform/meta/dto/DictItemDto.java` | 新增 | 字典项 DTO |
| `backend/src/main/java/com/risk/platform/meta/service/MetaService.java` | 新增 | 平台日读写、字典、组合主数据缓存与权限过滤 |
| `backend/src/main/java/com/risk/platform/meta/controller/MetaController.java` | 新增 | `/api/meta/**` 接口暴露 |
| `backend/src/test/java/com/risk/platform/meta/MetaServiceTest.java` | 新增 | 平台日失效缓存与权限过滤单测 |

---

## 3. 详细技术规格

### 3.1 CK `dwd_ptl_info` 白名单查询规则

- 白名单列：`PORT_ID`, `PORT_NAME`, `PORT_RE`, `PORT_TYPE`, `CCY`, `MANAGERS`, `DEAL_DEPT`, `VDATE`, `MDATE`, `PARENT_PORT_ID`, `PORT_STAT`。
- 过滤条件：
  ```sql
  WHERE START_DATE <= #{platformDate}
    AND (END_DATE IS NULL OR END_DATE >= #{platformDate})
  ORDER BY PORT_ID ASC
  ```
- 若同一 `PORT_ID` 存在重叠拉链行，在 Java 层按 `PORT_ID` 去重保留最后一条。

### 3.2 接口契约（全部需 JWT）

1. **`GET /api/meta/system-context`** → `Result<SystemContextDto>`
2. **`PUT /api/meta/platform-date`** → 入参 `UpdatePlatformDateRequest(LocalDate platformDate)`，更新 `sys_config` 并**立即失效组合缓存**，返回 `Result<SystemContextDto>`。
3. **`GET /api/meta/portfolios?keyword={可选}`** → 读 Caffeine 缓存 → 经 `portfolioAccessPolicy.filterReadable(...)` 过滤 → 应用 `keyword` 模糊匹配 → 返回 `Result<List<PortfolioItemDto>>`。
4. **`GET /api/meta/dicts?dictType={必填}`** → 返回 `sys_dict` 中 `status = 1` 的有序 `Result<List<DictItemDto>>`。

---

## 4. 依赖与防回归约束

- `PortfolioMetaCkMapper.xml` 严禁出现 `SELECT *`、`FINAL`、`JOIN`（由 `CkMapperLintTest` 自动拦截）。
- `platform.meta` 严禁依赖 `com.risk.analytics.*`（`ARCH-01`）。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T3-1 | `GET /api/meta/system-context` | 返回预置 `platformDate` 与 `defaultDateRangeDays` |
| T3-2 | `PUT /api/meta/platform-date` 更新合法日期 | 更新成功且触发组合缓存失效 |
| T3-3 | `PUT /api/meta/platform-date` 传非法日期格式 | HTTP 400，`code == "BAD_REQUEST"` |
| T3-4 | `CUSTOM` 用户查 `GET /api/meta/portfolios` | 仅返回已授权组合 |
| T3-5 | 执行 `./scripts/arch-check.sh` | 全部门禁与单测通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
./scripts/arch-check.sh
```