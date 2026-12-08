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
awk '/^CREATE TABLE `(infra_file|system_tenant|system_users|system_role|system_user_role|system_dict_type|system_dict_data|system_menu|system_role_menu)`/ { emit = 1 }
     emit { print }
     emit && /^\).*;/ { emit = 0 }' "${task_backend_dir}/sql/mysql/channel-sales.sql" | task_mysql "$task_database"
# 一期：五类岗位与金额权限（B-23：必须先于 batch-d 的精细化收权，且自身已移除会覆盖 batch-d 的台账页直授）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261127-batch1-rbac.sql"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261128-batch2-finance.sql"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261129-batch3-change.sql"
# 二期第一批：收件箱 / 财务指令池 / 商机拿单作战卡
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261130-batch-a-inbox.sql"
# 二期第二批：交付修改池 / 范围门禁
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261201-batch-b-delivery.sql"
# 二期第三批：成员贡献与员工日成本
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261202-batch-c-member.sql"
# 三期：七角色与精细化权限矩阵
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261203-batch-d-rbac-fine.sql"
# 四期批次 1：菜单「极简 6 项」归并（收权发生在 batch-d 之后，顺序不能反）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261204-batch-e-slim-nav.sql"
# 四期：应付登记幂等键（D-6）+ 财务索引/指令唯一约束补强
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261202-batch-f-payable-idempotency.sql"
# 四期：AI 评审反馈按钮权限（AGENTS.md 要求的真实权限码）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261207-batch-g-ai-review-perm.sql"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261208-batch-h-risk-scoring.sql"
# afv_ 表（AI 模型 / API 配置等）：业务现在只认这套配置，测试要覆盖「选标了默认的那个模型」。
# 整份导入而不是只挑建表语句：后面的 ALTER 会补 auto_append_v1_path 等列，少了它查询会直接报错。
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/agent-module.sql"
# 权限码守卫：前端用到的 channel:* 必须都在迁移脚本里定义过（AGENTS.md 硬约束）
bash "${task_script_dir}/check-channel-permissions.sh"
cd "$task_backend_dir"
CHANNEL_TEST_JDBC_URL="jdbc:mysql://127.0.0.1:${task_port}/${task_database}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" \
CHANNEL_TEST_DB_PASSWORD="$task_password" \
CHANNEL_DEV_TOKEN_KEY="0123456789abcdef0123456789abcdef" \
"$task_maven" -q -pl sales-module-channel -am -Dtest=ChannelBusinessRulesTest,ChannelBusinessMysqlTest,AfvAiGuardTest,GuardedChatModelTest \
  -Dsurefire.failIfNoSpecifiedTests=false -Dnet.bytebuddy.experimental=true test

echo "---- 测试结果摘要 ----"
grep -h "Tests run" "${task_backend_dir}/sales-module-channel/target/surefire-reports/"*ChannelBusiness*Test.txt 2>/dev/null || true
