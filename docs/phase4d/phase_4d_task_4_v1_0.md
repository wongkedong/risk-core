# Phase 4D - Task 4：v1.0 自动化黑盒冒烟脚本、交付文档与终验闭环

## 1. 任务目标与严格边界

### 做什么（In Scope）

1. 新增跨平台 v1.0 黑盒端到端冒烟脚本：

   * `scripts/smoke-v1.sh`（Linux/macOS）与 `scripts/smoke-v1.ps1`（Windows PowerShell），接收 `BASE_URL`（默认 `http://localhost:8080`），串联验证 8 个核心链路：

     1. `GET /api/health` 返回 `200` 且 `status == UP`；

     2. `tester(ADMIN)` 登录获取 Token；

     3. 拉取字典 `/api/meta/dicts`、指标元数据与已发布台账菜单 `/api/reports/menus`；

     4. 调产品总览、持仓资产配置、交易统计核心查询返回 `200`；

     5. 调已发布标杆台账 `/api/reports/holding_valuation_ledger/query` 返回 `200`；

     6. 调流式导出端点验证返回 `200` 且响应首 3 字节为 UTF-8 BOM（`EF BB BF`）；

     7. `analyst(USER)` 登录并尝试调用 `/api/admin/users` 验证准确拦截返回 `403`；

     8. `tester(ADMIN)` 查询 `/api/admin/audit-logs` 验证刚才的登录、查询与导出记录已异步落盘且带 `durationMs`。

2. 落地生产交付手册 `docs/v1.0/DEPLOYMENT_GUIDE.md`：

   * v1.0 架构与功能全景图（「投资分析」+「系统管理」）；

   * 环境变量清单与安全基线（含提示生产上线后立即通过后台重置 `tester` / `analyst` 默认密码）；

   * Docker 生产部署（外置库）与单机演示部署步骤；

   * x86_64 Linux 与 x64 Windows 裸机部署、升级与回滚指引；

   * 常见排障手册（JWT 密钥拦截、ClickHouse 超时/慢查询、Nginx 导出缓冲与 `429` 限流）。

3. 全面更新根目录 `README.md`，对齐 v1.0 真实目录结构、快速启动入口与交付文档索引。

4. 执行全栈 `pnpm run build` 与 `scripts/arch-check` 完成 v1.0 终验闭环。

### 不做什么（Out of Scope）

* 不修改 `backend/src/` 与 `frontend/src/` 业务代码。

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 | 
| ----- | ----- | ----- | 
| `scripts/smoke-v1.sh` & `scripts/smoke-v1.ps1` | 新增 | 跨平台 v1.0 全链路黑盒冒烟验证脚本 | 
| `docs/v1.0/DEPLOYMENT_GUIDE.md` | 新增 | v1.0 双形态（Docker + Linux/Windows 裸机）生产交付与运维手册 | 
| `README.md` | 修改 | 更新为 v1.0 全景说明、双角色测试账号与部署索引 | 

## 3. 详细技术规格

### 3.1 冒烟脚本幂等与无副作用规范

* 冒烟脚本全程仅执行只读查询、登录、流式导出与越权探测，**绝不修改或污染目标环境的业务数据、指标配置、字典或用户权限**，可安全在测试或预发环境反复执行。

## 4. 依赖与防回归约束

* 文档中引用的所有文件路径、接口路径、环境变量名与命令必须与仓库真实状态 100% 一致。

* 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 | 
| ----- | ----- | ----- | 
| T4D-4-1 | 对运行中的环境执行 `scripts/smoke-v1.sh`（或 `.ps1`） | 8 项黑盒检查全部 `PASS` 退出码为 `0` | 
| T4D-4-2 | 核对 `docs/v1.0/DEPLOYMENT_GUIDE.md` 与 `README.md` | Docker 生产/演示、Linux/Windows 裸机路径与环境变量 100% 对齐 | 
| T4D-4-3 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 | 

## 6. 完成定义（DoD）与可执行验收命令

```
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1

# 3. 对已启动服务执行 v1.0 黑盒冒烟
./scripts/smoke-v1.sh http://localhost:8080
# Windows: powershell -ExecutionPolicy Bypass -File scripts/smoke-v1.ps1 -BaseUrl http://localhost:8080
```