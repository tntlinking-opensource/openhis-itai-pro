# OpenHIS 前端镜像：仅托管已构建的静态资源
# 使用前把 pnpm build:ele 的产物（apps/web-ele/dist/*）放到本目录 dist/ 下

FROM nginx:1.27-alpine

ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY dist/ /usr/share/nginx/html/

EXPOSE 80
