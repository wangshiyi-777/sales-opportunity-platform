#!/usr/bin/env bash
set -euo pipefail

task_script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
task_backend_dir="$(cd "${task_script_dir}/.." && pwd)"
task_container="${CHANNEL_TEST_MYSQL_CONTAINER:-local-mysql8}"
task_database="channel_service_test_$(date +%s)_$$"

task_resolve_maven() {
  if [[ -n "${CHANNEL_MAVEN_BIN:-}" ]]; then
    echo "$CHANNEL_MAVEN_BIN"
    return
  fi
  if command -v mvn >/dev/null 2>&1; then
    command -v mvn
    return
  fi
  local idea_mvn="/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn"
  if [[ -x "$idea_mvn" ]]; then
    echo "$idea_mvn"
    return
  fi
  echo "未找到 Maven：请安装 Maven，或设置 CHANNEL_MAVEN_BIN 指向 mvn 可执行文件" >&2
  exit 1
}
task_maven="$(task_resolve_maven)"

if [[ -z "${JAVA_HOME:-}" ]] && [[ -x /usr/libexec/java_home ]]; then
  export JAVA_HOME="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
fi

if ! docker inspect "$task_container" >/dev/null 2>&1; then
  echo "未找到测试用 MySQL 容器 '${task_container}'：请先启动，或用 CHANNEL_TEST_MYSQL_CONTAINER 指定容器名" >&2
  exit 1
fi
task_password="$(docker exec "$task_container" printenv MYSQL_ROOT_PASSWORD)"
task_port="$(docker port "$task_container" 3306/tcp | head -1 | awk -F: '{print $NF}')"
if [[ -z "$task_port" ]]; then
  echo "容器 '${task_container}' 未映射 3306 端口，无法从宿主机连接" >&2
  exit 1
fi

task_mysql() {
  docker exec -i "$task_container" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot "$@"' mysql "$@"
}

trap 'task_mysql -e "DROP DATABASE IF EXISTS ${task_database}" >/dev/null' EXIT
task_mysql -e "CREATE DATABASE ${task_database} CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business.sql"
sed -n '/^CREATE TABLE `infra_file`/,/^).*;/p' "${task_backend_dir}/sql/mysql/channel-sales.sql" | task_mysql "$task_database"
# afv_ 表（AI 模型 / API 配置等）：业务现在只认这套配置，测试要覆盖「选标了默认的那个模型」。
# 整份导入而不是只挑建表语句：后面的 ALTER 会补 auto_append_v1_path 等列，少了它查询会直接报错。
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/agent-module.sql"
cd "$task_backend_dir"
CHANNEL_TEST_JDBC_URL="jdbc:mysql://127.0.0.1:${task_port}/${task_database}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" \
CHANNEL_TEST_DB_PASSWORD="$task_password" \
CHANNEL_DEV_TOKEN_KEY="0123456789abcdef0123456789abcdef" \
"$task_maven" -o -q -pl sales-module-channel -am -Dtest=ChannelBusinessRulesTest,ChannelBusinessMysqlTest,AfvAiGuardTest,GuardedChatModelTest \
  -Dsurefire.failIfNoSpecifiedTests=false -Dnet.bytebuddy.experimental=true test

echo "---- 测试结果摘要 ----"
grep -h "Tests run" "${task_backend_dir}/sales-module-channel/target/surefire-reports/"*ChannelBusiness*Test.txt 2>/dev/null || true
