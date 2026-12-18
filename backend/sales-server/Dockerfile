## AdoptOpenJDK 停止发布 OpenJDK 二进制，而 Eclipse Temurin 是它的延伸，提供更好的稳定性
## 感谢复旦核博士的建议！灰子哥，牛皮！
FROM eclipse-temurin:25-jre

## F-35：研发模块的「本地代码副本」要用 git clone/fetch（Codeup HTTPS）。
## 注意：这个 Dockerfile 目前未被任何 compose / 脚本引用，只在手动 `docker build` 时使用。
## 线上实际用的是 deploy/server/Dockerfile.server（镜像 channel-sales-server:with-git，已装 git + ca-certificates），
## 不要在线上重建这个镜像；这里装 git 只是为了让手动构建出来的镜像也能用研发副本功能。
RUN apt-get update \
 && apt-get install -y --no-install-recommends git ca-certificates \
 && rm -rf /var/lib/apt/lists/*

## 创建目录，并使用它作为工作目录
RUN mkdir -p /sales-server
WORKDIR /sales-server
## 将后端项目的 Jar 文件，复制到镜像中
COPY ./target/sales-server.jar app.jar

## 设置 TZ 时区
ENV TZ=Asia/Shanghai
## 设置 JAVA_OPTS 环境变量，可通过 docker run -e "JAVA_OPTS=" 进行覆盖
ENV JAVA_OPTS="-Xms512m -Xmx512m -Djava.security.egd=file:/dev/./urandom"

## 应用参数
ENV ARGS=""

## 暴露后端项目的 48080 端口
EXPOSE 48080

## 启动后端项目
CMD java ${JAVA_OPTS} -jar app.jar $ARGS
