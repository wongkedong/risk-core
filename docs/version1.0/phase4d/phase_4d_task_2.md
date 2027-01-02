# Phase 4D - Task 2：前端全站合规体检、深浅双主题打磨与 Vite 分包优化

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. **全站组件体积与代码质量体检**：
   - 扫描 `frontend/src/` 下所有 `.vue` 与 `.ts` 文件，对逼近或超过 **300 行软上限** 的页面/弹窗（重点排查 Phase 4A–4C 新增的管理端与台账组件）进行合理拆薄；
   - 清查并消除残留的冗余/未引用文件、未清理的 ECharts 实例或事件监听；确保零 `any`、零 Emoji。
2. **深浅双主题全量视觉对齐**：
   - 巡检 Phase 4A–4C 全部新增视图（指标库管理、系统模板管理、数据字典管理、用户与组合授权、操作审计日志、台账报表视图、SQL 编排抽屉、版本回滚弹窗、`ReportSyncImportModal` Diff 对比弹窗），将硬编码背景色/边框色/字色统一替换为设计系统 CSS 变量，确保亮色与暗色终端主题下对比度清晰、无刺眼白块或不可读文本。
3. **Vite 生产构建分包优化**：
   - 在 `frontend/vite.config.ts` 中配置 `build.rollupOptions.output.manualChunks`，将 `element-plus`、`echarts` 与 `vue` 生态核心库拆分为独立缓存 chunk，消除单包过大警告，提升生产首次与二次加载速度。

### 不做什么（Out of Scope）
- 不改动任何业务功能交互、路由路径与 API 协议。
- 不修改 `backend/` 代码。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/vite.config.ts` | 修改 | 配置 `manualChunks` 生产分包策略 |
| `frontend/src/features/admin/*.vue` | 修改 | 双主题 CSS 变量对齐与超 300 行组件拆薄（如有） |
| `frontend/src/features/report/*.vue` | 修改 | 双主题 CSS 变量对齐与空态/加载态一致性修补 |
| `frontend/src/styles/*` | 修改 | 补齐 Diff 增删行高亮与状态标签在深浅双主题下的语义 CSS 变量 |

---

## 3. 详细技术规格

### 3.1 Diff 与状态标签双主题语义变量

- 在全局样式中定义 `--diff-add-bg`、`--diff-add-text`、`--diff-del-bg`、`--diff-del-text` 等语义变量，分别在亮色与暗色主题下提供舒适对比度，供 `ReportSyncImportModal.vue` 消费。

---

## 4. 依赖与防回归约束

- 严禁出现 `any`（`FE-01`）、严禁跨切片依赖（`FE-02`）、严禁 Emoji。
- `pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build` 必须 0 错误通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T4D-2-1 | 在「组合分析」「台账报表」「基础配置」「权限与审计」间切换亮色/暗色主题 | 表格、抽屉、SQL 编辑器与 Diff 弹窗均无硬编码白底/黑字断层 |
| T4D-2-2 | 执行 `pnpm run build` 检查产物 chunk | `element-plus`、`echarts`、`vue-vendor` 独立拆包，构建 0 报错 |
| T4D-2-3 | 执行 `./scripts/arch-check.sh`（或 `.ps1`） | 全量文件行数与前端静态门禁全部通过 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
cd frontend && pnpm run typecheck && pnpm run lint && pnpm run test && pnpm run build
cd .. && ./scripts/arch-check.sh
# Windows: powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1
```