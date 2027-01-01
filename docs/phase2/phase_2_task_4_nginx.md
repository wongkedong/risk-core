# Phase 2 - Task 4：交易分析切片页面、Nginx 交付配置与联调收口

## 1. 任务目标与严格边界

### 做什么（In Scope）
1. 落地 **交易分析切片（`frontend/src/features/trade/`）**：
   - 对接 `GET /api/analytics/trades`，实现强制日期区间（校验 `startDate <= endDate` 且跨度 `<= 366` 天）+ 后端分页（`page`、`size` 支持 `20 / 50 / 100 / 200`）交易流水表。
2. 产出 `deploy/nginx/` 生产交付配置：
   - `deploy/nginx/nginx.conf`：托管 `frontend/dist/` 静态资源、配置 SPA `try_files` 回退、`/api/` 反向代理至后端 `8080`（带合理超时与请求头透传），同时适配 Docker 与裸机 Nginx。
   - `deploy/nginx/docker-compose.yml`：一键挂载 `frontend/dist` 与 `nginx.conf` 启动前端容器验证生产形态。
3. 编写仓库根目录 `README.md`，固化本机 MySQL 启动、后端配置测试 CK 启动、前端开发启动、Nginx 交付与全栈自检的完整命令手册。

### 不做什么（Out of Scope）
- 不做交易买卖汇总卡片、不做换手率计算、不做后端异步导出。
- 不修改 `backend/` 任何代码与配置。

---

## 2. 涉及文件清单

| 仓库相对路径 | 操作 | 说明 |
| :--- | :--- | :--- |
| `frontend/src/features/trade/types.ts` | 新增 | `TradeItemDto`、`TradeQueryParams` |
| `frontend/src/features/trade/api.ts` | 新增 | `fetchTrades` |
| `frontend/src/features/trade/TradePage.vue` | 新增 | 交易流水页（区间校验 + 分页表格 + 空态/加载态） |
| `frontend/src/router/index.ts` | 修改 | 将 `/trade` 指向 `TradePage.vue` |
| `deploy/nginx/nginx.conf` | 新增 | 静态托管 + SPA 回退 + `/api/` 反向代理配置 |
| `deploy/nginx/docker-compose.yml` | 新增 | 轻量 `nginx:1.27-alpine` 交付验证编排 |
| `README.md` | 新增 | 全栈启动、测试 CK 配置、打包部署与 `arch-check` 验收手册 |

---

## 3. 详细技术规格

### 3.1 交易分析切片（`features/trade/`）

- **日期区间前置校验**：
  - 监听 `context.selectedPortId` 与 `context.dateRange`；区间变更或组合变更时自动重置 `page = 1`。
  - 若区间跨度超过 `366` 天，前端直接拦截并弹出 `ElMessage.warning('查询区间不能超过 366 天')`，不触发后端请求。
- **表格列定义**：交易号（`tradeId`）、交易日期（`tranDate`）、证券代码（`secId`）、交易方向（`tranSide`）、数量（`longQuantity`）、全价（`fullPrice`）、成交金额（`longAmount`）、交易费用（`longTranFee`）、佣金（`tranCommision`）、交易状态（`tranStatus`）、经办机构（`dealDep`）。
- **分页规范**：使用 `el-pagination` 绑定 `page`、`size`、`total`，切换页码或每页条数时直接请求后端分页接口。

### 3.2 `deploy/nginx/nginx.conf` 交付规范

- 监听 `80` 端口，`root /usr/share/nginx/html;`，`index index.html;`。
- 静态资源路由：`location / { try_files $uri $uri/ /index.html; }`，并对 `/assets/` 开启长缓存头。
- API 反向代理：
  ```nginx
  location /api/ {
      proxy_pass http://host.docker.internal:8080/api/; # 裸机部署改为 http://127.0.0.1:8080/api/
      proxy_set_header Host $host;
      proxy_set_header X-Real-IP $remote_addr;
      proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
      proxy_read_timeout 30s;
  }
  ```

---

## 4. 依赖与防回归约束

- `features/trade/` 严禁引用 `overview` 或 `holding` 切片。
- `pnpm run build` 必须 0 错误生成 `frontend/dist/`。
- 全栈 `./scripts/arch-check.sh`（及 `.ps1`）必须全部通过。

---

## 5. 验收测试矩阵

| 编号 | 场景 | 预期结果 |
| :--- | :--- | :--- |
| T2-4-1 | 交易页选择合法区间与组合 | 正确渲染分页流水表与总条数 `total` |
| T2-4-2 | 交易页选择超过 366 天的区间 | 前端拦截并提示警告，不发无效请求 |
| T2-4-3 | 切换分页页码与每页条数（如 `20 -> 50`） | 正确携带 `page`、`size` 重新请求并刷新表格 |
| T2-4-4 | 执行 `cd frontend && pnpm run build` | 成功生成 `frontend/dist/index.html` 与静态资源 |
| T2-4-5 | 启动 Nginx 容器或裸机加载 `deploy/nginx/nginx.conf` | `nginx -t` 语法通过，访问首页与 `/api/health` 均正常 |

---

## 6. 完成定义（DoD）与可执行验收命令

```bash
# 1. 前端生产构建
cd frontend && pnpm run build

# 2. 全栈架构门禁与全量单元测试
cd .. && ./scripts/arch-check.sh

# Windows PowerShell
# powershell -ExecutionPolicy Bypass -File scripts/arch-check.ps1

# 3. 校验 Nginx 配置语法（需本机安装 Docker）
docker run --rm -v "$(pwd)/deploy/nginx/nginx.conf:/etc/nginx/conf.d/default.conf:ro" nginx:1.27-alpine nginx -t
```