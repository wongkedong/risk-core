# syntax=docker/dockerfile:1
# 前端生产镜像：Node 20 + pnpm 构建静态产物 -> Nginx Alpine 托管
FROM node:20-alpine AS build
WORKDIR /app

RUN corepack enable && corepack prepare pnpm@10.30.2 --activate

COPY frontend/package.json frontend/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

COPY frontend/index.html frontend/tsconfig.json frontend/vite.config.ts \
     frontend/eslint.config.js frontend/tailwind.config.js frontend/postcss.config.js ./
COPY frontend/src ./src
RUN pnpm run build

FROM nginx:1.27-alpine
COPY deploy/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -O - http://127.0.0.1/ >/dev/null || exit 1

CMD ["nginx", "-g", "daemon off;"]
