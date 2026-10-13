# 前端管理端镜像（web-admin）：多阶段构建静态资源 + Nginx 托管
#
# 构建上下文为「仓库根目录」：
#   docker build -f deploy/Dockerfile -t sales-admin .
# 或在仓库根使用 deploy/docker-compose.yml（compose 会自动设置该上下文）。
#
# 说明：为避免把宿主机的 web-admin/node_modules 拷入镜像，这里对源码做显式 COPY，
#       不使用 `COPY web-admin/ ./`。

# ---------- 构建阶段 ----------
FROM node:22-alpine AS build
WORKDIR /app

# 启用 package.json 中声明的 pnpm@10.6.2
RUN corepack enable

# 先装依赖，利用 Docker 层缓存
COPY web-admin/package.json web-admin/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

# 复制构建所需源码与配置（显式排除 node_modules / dist）
COPY web-admin/index.html ./
COPY web-admin/tsconfig.json web-admin/vite.config.ts web-admin/uno.config.ts \
     web-admin/postcss.config.js web-admin/eslint.config.mjs web-admin/prettier.config.js \
     web-admin/stylelint.config.js web-admin/web-types.json web-admin/.eslintrc-auto-import.json ./
COPY web-admin/.env.prod web-admin/.env.stage web-admin/.env.test web-admin/.env.channel \
     web-admin/.env.dev web-admin/.env.local ./
COPY web-admin/build ./build
COPY web-admin/src ./src
COPY web-admin/types ./types
COPY web-admin/public ./public

# 以 prod 模式构建（输出目录 dist-prod，见 web-admin/.env.prod）
RUN pnpm build:prod

# ---------- 运行阶段 ----------
FROM nginx:1.27-alpine
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist-prod /usr/share/nginx/html

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
