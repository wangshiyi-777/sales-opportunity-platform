#!/usr/bin/env bash
# 一键校验：后端编译打包、渠道模块回归测试、前端类型检查。
# 结果写入仓库根目录 .verify/（已加入 .gitignore），便于把日志交给他人或 AI 排查。
# 用法：bash backend/script/verify-all.sh
set -uo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
out_dir="${root_dir}/.verify"
mkdir -p "$out_dir"
summary="${out_dir}/summary.txt"
: > "$summary"

if [[ -z "${JAVA_HOME:-}" ]] && [[ -x /usr/libexec/java_home ]]; then
  export JAVA_HOME="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
fi
maven="${CHANNEL_MAVEN_BIN:-}"
if [[ -z "$maven" ]]; then
  if command -v mvn >/dev/null 2>&1; then maven="$(command -v mvn)";
  elif [[ -x "/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn" ]]; then
    maven="/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn"
  fi
fi

run_step() {
  local name="$1"; shift
  local log="${out_dir}/${name}.log"
  echo "==> ${name}"
  local start=$(date +%s)
  ( "$@" ) > "$log" 2>&1
  local code=$?
  local cost=$(( $(date +%s) - start ))
  echo "${name}: exit=${code} (${cost}s) log=.verify/${name}.log" | tee -a "$summary"
  return 0
}

cd "${root_dir}/backend"
run_step backend-package "$maven" -o -q -pl sales-server -am -DskipTests package
CHANNEL_MAVEN_BIN="$maven" run_step backend-tests bash script/check-channel-services.sh
run_step backend-rule-tests "$maven" -o -q -pl sales-module-channel -am -Dtest='ChannelBusinessRulesTest,ChannelMobileRulesTest' \
  -Dsurefire.failIfNoSpecifiedTests=false test

cd "${root_dir}/web-admin"
run_step web-typecheck corepack pnpm@10.6.2 run ts:check
run_step web-lint corepack pnpm@10.6.2 exec eslint src/views/channel src/api/channel
run_step web-format corepack pnpm@10.6.2 exec prettier --check "src/views/channel/**/*.{ts,vue}" "src/api/channel/**/*.ts" "public/m/index.html"

echo
echo "完成。汇总：.verify/summary.txt"
cat "$summary"
