#!/usr/bin/env bash
set -euo pipefail

task_script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
task_sql_dir="${task_script_dir}/../sql/mysql"
task_container_name="channel-schema-check-$$"
task_image="mysql:8.4"

docker image inspect "$task_image" >/dev/null
trap 'docker rm -f "$task_container_name" >/dev/null 2>&1 || true' EXIT
docker run --detach --rm --name "$task_container_name" --network none \
  --tmpfs /var/lib/mysql -e MYSQL_ALLOW_EMPTY_PASSWORD=yes "$task_image" >/dev/null

task_mysql() {
  docker exec -i "$task_container_name" mysql --protocol=socket -uroot \
    --default-character-set=utf8mb4 --batch --skip-column-names "$@"
}

task_ready=0
for task_attempt in {1..45}; do
  task_logs="$(docker logs "$task_container_name" 2>&1)"
  if [[ "$task_logs" == *"port: 3306"* ]] && task_mysql -e 'SELECT 1' >/dev/null 2>&1; then
    task_ready=1
    break
  fi
  sleep 1
done
if [[ "$task_ready" != 1 ]]; then
  docker logs "$task_container_name"
  exit 1
fi

task_mysql -e 'CREATE DATABASE channel_check CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci'
task_mysql channel_check < "${task_sql_dir}/channel-business.sql"
task_mysql channel_check < "${task_sql_dir}/channel-business-init.sql"
task_mysql channel_check -e "UPDATE channel_reminder_rule SET threshold_days=12 WHERE code='stale_opportunity' AND tenant_id=1"
task_mysql channel_check < "${task_sql_dir}/channel-business-init.sql"
task_mysql channel_check < "${task_sql_dir}/channel-business-smoke.sql"

task_expect_constraint_failure() {
  local task_sql="$1"
  local task_constraint="$2"
  local task_error
  if task_error="$(task_mysql channel_check -e "$task_sql" 2>&1)"; then
    echo "Expected rejection by ${task_constraint}, but SQL succeeded" >&2
    exit 1
  fi
  if [[ "$task_error" != *"3819"* || "$task_error" != *"$task_constraint"* ]]; then
    echo "$task_error" >&2
    exit 1
  fi
}

task_expect_constraint_failure \
  "INSERT INTO channel_receipt (opportunity_id, code, request_key, payer_party_id, amount, received_time) VALUES (1, 'BAD-AMOUNT', 'bad-amount', 1, -1, NOW())" \
  "ck_receipt_amount"
task_expect_constraint_failure \
  "INSERT INTO channel_opportunity (code, name, owner_user_id, owner_dept_id, stage) VALUES ('BAD-STAGE', 'invalid', 1, 1, 'invalid')" \
  "ck_opportunity_stage"
task_expect_constraint_failure \
  "INSERT INTO channel_contract (opportunity_id, code, name, kind, owner_user_id, status) VALUES (1, 'BAD-SIGN', 'invalid', 'own', 1, 'signed')" \
  "ck_contract_signed"
task_expect_constraint_failure \
  "INSERT INTO channel_change (project_id, code, title, requested_time, owner_user_id, status, description) VALUES (1, 'BAD-CHANGE', 'invalid', NOW(), 1, 'confirmed', 'unconfirmed')" \
  "ck_change_confirmed"
task_expect_constraint_failure \
  "INSERT INTO channel_ai_tool_call (ai_run_id, sequence_no, tool_code, operation, input_snapshot, status, request_key) VALUES (1, 1, 'write_test', 'write', JSON_OBJECT(), 'succeeded', 'bad-tool')" \
  "ck_ai_tool_confirmation"
task_expect_constraint_failure \
  "INSERT INTO channel_receivable_plan (contract_id, installment_no, name, amount, trigger_type, owner_user_id, currency) VALUES (1, 1, 'invalid', 100, 'date', 1, 'USD')" \
  "ck_receivable_currency"

echo 'PASS: 29 tables, tenant/audit metadata, idempotent defaults, role/contract relations, partial payments, allocations, reversal and 6 CHECK rejections.'
