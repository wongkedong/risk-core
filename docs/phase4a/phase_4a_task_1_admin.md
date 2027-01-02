# Phase 4A - Task 1：`ADMIN` 权限闭环、双角色种子与 `platform/dict` 后端

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 在 `deploy/mysql/init/` 新增幂等脚本 `10_rbac_and_dict_schema.sql`：
   - 确保测试账号 `tester` 为 `ADMIN` 角色，幂等新增普通账号 `analyst`（`USER` 角色，密码与测试环境约定一致并授权测试组合）；
   - 建表 `sys_dict`（`id`, `dict_type`, `dict_code`, `dict_label`, `sort_order`, `enabled`, `remark`, `updated_at`，唯一索引 `(dict_type, dict_code)`），灌入首批金融高频码值种子（`TRAN_SIDE`、`TRADE_MARKET`、`CUR_CODE`、`ACCOUNT_CLASS_TYPE`、`PENETRATE_TYPE`、`IS_CANCEL`）；
   - 为 `meta_metric` 幂等新增可空列 `dict_type VARCHAR(64) NULL`，并为已有码值类指标（如 `tran_side`, `trade_market`, `trade_market_trd`, `cur_code`, `currency`, `account_class_type`, `penetrate_type`, `is_cancel`）回填对应 `dict_type`。
2. 在 `com.risk.platform.auth` 落地 `AdminAccessPolicy.assertAdmin()`，正式激活 `PUT /api/meta/platform-date` 的 `ADMIN` 权限校验（非管理员抛 `BizException(ErrorCode.FORBIDDEN)` 返回 HTTP `403`），并确保登录/当前用户信息返回明确 `role` 字段。
3. 在 `com.risk.platform.dict` 落地统一数据字典模块：
   - `GET /api/meta/dicts`（已登录可调）：返回强类型 `List<DictGroupDto>`（仅含 `enabled = 1`，带内存短 TTL 缓存）；
   - `GET /api/admin/dicts`、`POST /api/admin/dicts`、`PUT /api/admin/dicts/{id}`、`DELETE /api/admin/dicts/{id}`（全部走 `AdminAccessPolicy.assertAdmin()`，写操作后立即失效缓存）。
4. 更新 `MetaMetricEntity`、`MetricDefDto` 与 `MetricMetadataMapper.xml`，透出 `dictType` 字段供前端使用。

### 不做什么（Out of Scope）
- 不实现指标库与系统模板管理 CRUD 接口（归属 Task 2）。
- 不修改 `analytics/*` 任何业务查询 DTO 与 `frontend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `deploy/mysql/init/10_rbac_and_dict_schema.sql` | 新增 | 双角色种子、`sys_dict` 建表与码值种子、`meta_metric.dict_type` 迁移回填 |
| `backend/src/main/java/com/risk/platform/auth/AdminAccessPolicy.java` | 新增 | 统一管理员鉴权策略（非 `ADMIN` 抛 `FORBIDDEN`） |
| `backend/src/main/java/com/risk/platform/meta/controller/MetaController.java` | 修改 | `PUT /api/meta/platform-date` 接入 `adminAccessPolicy.assertAdmin()` |
| `backend/src/main/java/com/risk/platform/dict/entity/SysDictEntity.java` | 新增 | `sys_dict` 实体 |
| `backend/src/main/java/com/risk/platform/dict/dto/DictItemDto.java` | 新增 | 强类型字典项 DTO |
| `backend/src/main/java/com/risk/platform/dict/dto/DictGroupDto.java` | 新增 | 强类型字典分组 DTO（`dictType`, `items`） |
| `backend/src/main/java/com/risk/platform/dict/dto/SaveDictRequest.java` | 新增 | 新增/修改字典入参校验 DTO |
| `backend/src/main/java/com/risk/platform/dict/mapper/mysql/SysDictMapper.java` | 新增 | MyBatis Mapper |
| `backend/src/main/resources/mapper/mysql/SysDictMapper.xml` | 新增 | `sys_dict` 白名单 SQL |
| `backend/src/main/java/com/risk/platform/dict/service/DictService.java` | 新增 | 缓存读取 + 管理 CRUD + 写后失效缓存 |
| `backend/src/main/java/com/risk/platform/dict/controller/DictController.java` | 新增 | 暴露 `/api/meta/dicts` 与 `/api/admin/dicts/**` |
| `backend/src/main/java/com/risk/platform/metric/entity/MetaMetricEntity.java` | 修改 | 新增 `dictType` |
| `backend/src/main/java/com/risk/platform/metric/dto/MetricDefDto.java` | 修改 | 新增 `dictType` |
| `backend/src/main/resources/mapper/mysql/MetricMetadataMapper.xml` | 修改 | 白名单 SQL 补充 `dict_type` |
| `backend/src/test/java/com/risk/platform/dict/DictServiceTest.java` | 新增 | 权限拦截 `403`、分组输出与缓存失效单测 |

---

## 3. 详细技术规格

### 3.1 `AdminAccessPolicy` 鉴权契约

- 从当前登录上下文获取用户角色，仅当 `"ADMIN".equalsIgnoreCase(role)` 时放行；否则抛出 `new BizException(ErrorCode.FORBIDDEN, "权限不足，仅管理员可操作")`。
- 全局异常处理器将 `ErrorCode.FORBIDDEN` 稳定映射为 HTTP 状态码 `403`。

### 3.2 `sys_dict` 首批种子范围

- 至少覆盖 `PENETRATE_TYPE`（`00` 直投不可穿透 / `01` 直投自主专户 / `02` 直投委外专户 / `11` 自主专户穿透 / `12` 委外专户穿透）、`IS_CANCEL`（`0`/`N` 正常、`1`/`Y` 已撤销）、`CUR_CODE`（`CNY` 人民币 / `USD` 美元 / `HKD` 港币）、`ACCOUNT_CLASS_TYPE`、`TRAN_SIDE`、`TRADE_MARKET` 常用码值；所有脚本必须幂等（`ON DUPLICATE KEY UPDATE`）。

---

## 4. 依赖与防回归约束

- 严禁返回 `Map<String, Object>`（`ARCH-04`），`/api/meta/dicts` 必须返回强类型 `List<DictGroupDto>`。
- 既有 `overview`、`holding`、`trade` 全部单测 100% 保持通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4A-1-1 | 重复执行 `10_rbac_and_dict_schema.sql` 两次 | 幂等成功，`tester(ADMIN)`、`analyst(USER)` 与 `sys_dict` 种子就位 |
| T4A-1-2 | 以 `analyst` 调用 `PUT /api/meta/platform-date` 或 `POST /api/admin/dicts` | 返回 HTTP `403` 及“权限不足”提示 |
| T4A-1-3 | 调用 `GET /api/meta/dicts` | 返回按 `dictType` 分组的强类型 `List<DictGroupDto>` |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
docker exec -i risk-mvp-mysql mysql -uroot -prisk_mvp_root risk_mvp < deploy/mysql/init/10_rbac_and_dict_schema.sql
./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```