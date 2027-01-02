# Phase 4B - Task 5：前端「全量导出」接入与 Phase 4B 全栈闭环验收

## 1. 任务目标与严格边界

### 做什么（In Scope）

1. 新增通用流式下载工具 `frontend/src/core/fileDownload.ts`（及 Vitest 单测）：

   * 封装带鉴权 Header 的 `fetch` / Axios `blob` 下载，自动解析 `Content-Disposition` 文件名并触发浏览器下载；

   * 统一解析后端错误响应（当返回 `400` 超 50,000 行、`403` 权限不足、`429` 并发限流时，自动读取 JSON 错误信息并弹出轻提示，绝不下载损坏的错误文件）。

2. 将以下 3 个核心模板页面的导出按钮统一升级为 **「全量导出」**（替换原前端当前页 CSV 导出，导出中按钮置为 `loading` 防连点）：

   * `frontend/src/features/overview/OverviewPage.vue` → 调用 `/api/analytics/overview/export`

   * `frontend/src/features/holding/FullAssetTab.vue` → 调用 `/api/analytics/holding/full-assets/export`

   * `frontend/src/features/trade/AssetTradeTab.vue` → 调用 `/api/analytics/trade/records/export`

   * 清理上述 3 个切片中不再使用的旧前端 CSV 拼接死代码及对应废弃单测（遵循“直接演进、严禁留死代码”原则）。

3. 同步更新 `docs/rules/frontend-dev-guide.md` 与 `README.md`，记录全量导出规范、权限与审计后台及生产护栏说明。

4. 完成前端生产构建 `pnpm run build` 与全栈 `scripts/arch-check` 终验。

### 不做什么（Out of Scope）

* 不修改 `backend/` 代码。

* 不修改「资产配置」「持仓时序」「持仓变动」「交易统计」的业务逻辑。

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 | 
| ----- | ----- | ----- | 
| `frontend/src/core/fileDownload.ts` | 新增 | 通用受控流式下载与 `400`/`403`/`429` 错误解析工具 | 
| `frontend/src/core/__tests__/fileDownload.spec.ts` | 新增 | 文件名解析与错误 Blob 拦截单测 | 
| `frontend/src/features/overview/OverviewPage.vue` | 修改 | 接入后端「全量导出」按钮与导出中防连点状态 | 
| `frontend/src/features/holding/FullAssetTab.vue` | 修改 | 接入后端「全量导出」按钮（透传穿透模式与模板 ID） | 
| `frontend/src/features/trade/AssetTradeTab.vue` | 修改 | 接入后端「全量导出」按钮（透传筛选条件与 `includeCancelled`） | 
| `frontend/src/features/holding/csvExport.ts` & `features/trade/csvExport.ts` | 删除 | 清理已替代的旧前端当前页导出死代码（连同对应旧单测） | 
| `docs/rules/frontend-dev-guide.md` & `README.md` | 修改 | 更新流式全量导出与权限审计治理说明 | 

## 3. 详细技术规格

### 3.1 `downloadBlobFile` 异常兜底规范

* 若响应 HTTP 状态码非 `2xx` 或 `Content-Type` 为 `application/json`，必须先 `await blob.text()` 解析 `{ message }` 并调用 `ElMessage.warning(message)`，严禁触发 `<a>` 下载；

* `429` 统一友好提示“当前导出任务较多，请稍后再试”。

## 4. 依赖与防回归约束

* 所有文件严格控制在 300 行软上限内；零 `any`、零 Emoji、零深色主题。

* 全栈 `scripts/arch-check` 与 `pnpm run build` 必须 0 错误通过。

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 | 
| ----- | ----- | ----- | 
| T4B-5-1 | 在总览、持仓全量资产、交易资产明细点击「全量导出」 | 成功下载 UTF-8 BOM CSV，Excel 打开不乱码，包含跨页全量数据且字典码值已翻译为中文 | 
| T4B-5-2 | 导出触发 50,000 行超限或并发 `429` | 弹出明确中文提示，不下载损坏文件 | 
| T4B-5-3 | 在「操作审计日志」查看刚才的查询与导出记录 | `QUERY` 与 `EXPORT` 记录均落盘，准确展示 `durationMs` 与脱敏参数摘要 | 
| T4B-5-4 | 执行 `pnpm run build` 与 `./scripts/arch-check.sh`（或 `.ps1`） | 全栈编译、单测、ArchUnit、SQL Lint、ESLint、行数检查全部通过 | 

## 6. 完成定义（DoD）与可执行验收命令

```
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量测试自检
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1

```