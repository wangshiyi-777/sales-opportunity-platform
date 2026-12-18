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
# 第 4 批：老板周报补「本周新签金额」（F-31），移动端「本周签约」不再读累计合同额
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261211-batch4-kpi-week-sign.sql"
# 第 8 批（数据 / 并发 / 导入导出）：软删占唯一码生成列、对账单号序列表、应付并发版本列
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261212-batch8-active-unique.sql"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261212-batch8-statement-seq.sql"
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261212-batch8-payable-lock-version.sql"
# 第 8 批（R2-10）：放宽开票「已开票必须有开票日」约束，允许开票日为空（原表未记录）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261212-batch8-invoice-date-nullable.sql"
# 第 8 批（R6-07 补充）：收件箱机器人去重键改生成列 active_external_msg_id，软删后可重投
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261212-batch8-inbox-active-msg.sql"
# 十期 Batch 1：主动推送端点与流水（幂等建表 + 真实权限码补授，不新建菜单/权限码）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261215-batch10-push.sql"
# 十期 Batch 2：个人随手记入站令牌 + 角色群零金额推送 + 收件箱幂等加列（必须紧跟 Batch 1）
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/channel-business-upgrade-20261216-batch10-part2.sql"
# afv_ 表（AI 模型 / API 配置等）：业务现在只认这套配置，测试要覆盖「选标了默认的那个模型」。
# 整份导入而不是只挑建表语句：后面的 ALTER 会补 auto_append_v1_path 等列，少了它查询会直接报错。
task_mysql "$task_database" < "${task_backend_dir}/sql/mysql/agent-module.sql"
# 权限码守卫：前端用到的 channel:* 必须都在迁移脚本里定义过（AGENTS.md 硬约束）
bash "${task_script_dir}/check-channel-permissions.sh"
cd "$task_backend_dir"
# 清理历史 surefire 报告：避免上次残留的报告混进本次「测试结果摘要」，让人误以为本次跑过
rm -rf sales-module-channel/target/surefire-reports sales-module-agent/target/surefire-reports
# 说明（R9-08）：本脚本是部署前本地门禁，deploy/deploy-live.sh 打包仍以 -DskipTests 跳过测试，
# 因此任何准备部署的改动都必须先在此跑通本脚本，不可只依赖 deploy-live.sh 的 skipTests 产物上线。
#
# 渠道核心用例（纯单测 + 连本地 MySQL 的集成用例），覆盖历史上被漏跑的 5 个单测类：
#   ChannelExcelImportLabelsTest / RemarkTimelineTest / RowValidatorTest / ChannelMobileRulesTest（原漏跑，均在 channel 模块）
# 以及第 10 批新增的研发/助手边界回归：DevErrorHintTest / RepoReadToolSliceTest /
#   ChannelDevRunLogServiceFillNamesTest / ChannelDevRepositoryServiceUpsertTest / ChannelAgentOperationsPermissionTest。
# 2026-12-15 自动化安全网批新增：ChannelDevSettingValidationTest（域名白名单 / 副本根目录越界）/
#   ChannelPriceMaskerTest（按单据关系脱敏不变量）/ AgentToolLimitsTest（工具条数与行数硬上限）/
#   ChannelDevSettingCryptoTest（令牌加解密回环，原先只在源码里、门禁从未跑到）。
CHANNEL_TEST_JDBC_URL="jdbc:mysql://127.0.0.1:${task_port}/${task_database}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" \
CHANNEL_TEST_DB_PASSWORD="$task_password" \
CHANNEL_DEV_TOKEN_KEY="0123456789abcdef0123456789abcdef" \
"$task_maven" -q -pl sales-module-channel -am \
  -Dtest=ChannelBusinessRulesTest,ChannelBusinessMysqlTest,AfvAiGuardTest,GuardedChatModelTest,ChannelExcelImportLabelsTest,RemarkTimelineTest,RowValidatorTest,ChannelMobileRulesTest,DevErrorHintTest,RepoReadToolSliceTest,ChannelDevRunLogServiceFillNamesTest,ChannelDevRepositoryServiceUpsertTest,ChannelAgentOperationsPermissionTest,ChannelDevSettingValidationTest,ChannelDevSettingCryptoTest,ChannelPriceMaskerTest,AgentToolLimitsTest,ChannelPushDigestTest,ChannelInboxAdoptExtraTest,ImportRowSourceStreamingTest,ChannelInboxInboundSupportTest,ChannelPushRoleGroupTest \
  -Dsurefire.failIfNoSpecifiedTests=false -Dnet.bytebuddy.experimental=true test

# Agent 模块用例（纯单测，redis 走 jedis-mock，不依赖 MySQL）：补充历史上仅在 agent 模块、门禁从未跑到的用例，
# 含原漏跑的 StrictJsonSchemaNormalizerTest 及 2026-12-11 后新增的预算闸门/权限/错误事件用例，
# 以及第 10 批新增的会话归属校验 AgentConversationServiceOwnershipTest。
"$task_maven" -q -pl sales-module-agent -am \
  -Dtest=StrictJsonSchemaNormalizerTest,ChannelPipelineBudgetTest,AgentScopePipelineRunServicePermitTest,AgentPipelineControllerErrorEventTest,AgentConversationServiceOwnershipTest,ChannelAssistantGenuiPromptTest,AgentPipelineControllerChannelRequestTest,AgentModelSelectorTest,AnthropicAiProviderOptionsTest \
  -Dsurefire.failIfNoSpecifiedTests=false -Dnet.bytebuddy.experimental=true test

echo "---- 测试结果摘要 ----"
grep -h "Tests run" \
  "${task_backend_dir}/sales-module-channel/target/surefire-reports/"*Test.txt \
  "${task_backend_dir}/sales-module-agent/target/surefire-reports/"*Test.txt 2>/dev/null || true

# P2-8：测试类数量下限。上面 -Dtest 列了 31 个类（channel 22 + agent 9），只要有一个类名被手滑改错、
# 或被 surefire 静默跳过，摘要就会少一行却仍然全绿——这里显式兜住。
task_class_count="$(grep -h "Tests run" \
  "${task_backend_dir}/sales-module-channel/target/surefire-reports/"*Test.txt \
  "${task_backend_dir}/sales-module-agent/target/surefire-reports/"*Test.txt 2>/dev/null | wc -l | tr -d ' ')"
if [[ "${task_class_count}" -lt 31 ]]; then
  echo "门禁失败：本次只跑了 ${task_class_count} 个测试类，少于预期的 31 个（检查 -Dtest 名单是否被改动或类名拼错）" >&2
  exit 1
fi
echo "测试类数量：${task_class_count} / 31 ok"

# P2-9：核心类必须真的产出报告且 0 失败 0 错误。只数行数挡不住「类跑过了但用例全红」。
task_channel_reports="${task_backend_dir}/sales-module-channel/target/surefire-reports"
task_agent_reports="${task_backend_dir}/sales-module-agent/target/surefire-reports"
task_check_report() {
  local name="$1" dir="$2" report
  report="$(find "$dir" -maxdepth 1 -name "*$name.txt" | head -1)"
  if [[ -z "$report" ]]; then
    echo "门禁失败：$name 没有产出 surefire 报告（类名拼错或被静默跳过）" >&2
    exit 1
  fi
  if ! grep -q "Failures: 0, Errors: 0" "$report"; then
    echo "门禁失败：$name 有用例失败（$(grep -h 'Tests run' "$report")）" >&2
    exit 1
  fi
  echo "  $name: $(grep -h 'Tests run' "$report")"
}
echo "---- 核心类逐个核对 ----"
task_check_report "ChannelBusinessMysqlTest" "$task_channel_reports"
task_check_report "ImportRowSourceStreamingTest" "$task_channel_reports"
task_check_report "ChannelDevSettingCryptoTest" "$task_channel_reports"
task_check_report "ChannelInboxInboundSupportTest" "$task_channel_reports"
task_check_report "ChannelPushRoleGroupTest" "$task_channel_reports"
task_check_report "ChannelAssistantGenuiPromptTest" "$task_agent_reports"
task_check_report "AgentPipelineControllerChannelRequestTest" "$task_agent_reports"
task_check_report "AgentModelSelectorTest" "$task_agent_reports"
task_check_report "AnthropicAiProviderOptionsTest" "$task_agent_reports"
echo "核心类核对：9 / 9 通过（0 失败 0 错误）"
