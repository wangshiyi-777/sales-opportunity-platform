#!/usr/bin/env bash
# 硬性约束门禁：拦截「蚊子肉凑数微调」、边缘页刷分与视觉/安全违禁写法
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

# 收集工作区与暂存区相对 HEAD 的实质业务代码变更（排除测试、文档、配置、锁文件）
changed_files="$( { git diff --name-only HEAD; git ls-files --others --exclude-standard; } | sort -u | grep -Ev '^(docs/|\.opencode/|AGENTS\.md|opencode\.json|backend/script/|deploy/|.*Test\.java$|.*pnpm-lock\.yaml$)' || true )"

if [[ -z "$changed_files" ]]; then
  echo "❌ [激进进化门禁拦截] 未检测到任何业务或界面源码改动！禁止空提交或纯文档提交凑数。" >&2
  exit 1
fi

# 1) 统计实质业务/UI 变更代码行数（新增 + 删除均计入，鼓励「断舍离删冗余 + 精修重构」，拦截三五行凑数微调）
tracked_changed="$(git diff HEAD --unified=0 -- 'web-admin/src' 'web-admin/public/m' 'backend/sales-module-channel/src/main' 'backend/sales-module-agent/src/main' \
  | grep -E '^(\+[^+]|-[^-])' | wc -l | tr -d ' ')"

untracked_added=0
while IFS= read -r f; do
  [[ -z "$f" ]] && continue
  if [[ "$f" == web-admin/src/* || "$f" == web-admin/public/m/* || "$f" == backend/sales-module-channel/src/main/* ]]; then
    if [[ -f "$f" ]]; then
      lines="$(wc -l < "$f" | tr -d ' ')"
      untracked_added=$((untracked_added + lines))
    fi
  fi
done < <(git ls-files --others --exclude-standard)

total_added=$((tracked_changed + untracked_added))
min_lines="${CHANNEL_MIN_BOLD_LINES:-30}"

if (( total_added < min_lines )); then
  echo "❌ [激进进化门禁拦截] 本轮实质业务/界面变更代码（增+删）仅 ${total_added} 行（最低要求 ${min_lines} 行）！" >&2
  echo "   禁止提交「加一行提示文字 / 补个统计小字」之类的蚊子肉微调！" >&2
  echo "   请对照 docs/innovation/epic-queue.md 落地完整的交互升级或断舍离精修后再提交。" >&2
  exit 1
fi

# 2) 检查若改了前端，是否命中高频核心战场（防止躲在冷门日志/设置边缘页刷分）
ui_files="$(echo "$changed_files" | grep -E '^web-admin/(src|public/m)/' || true)"
if [[ -n "$ui_files" ]]; then
  core_hit="$(echo "$ui_files" | grep -E 'styles/|views/channel/(dashboard|project|opportunity|finance|accounts|receivableledger|debt|ledger|reviewboard|inbox|contract|components)|layout/components/ToolHeader|public/m/index\.html' || true)"
  if [[ -z "$core_hit" ]]; then
    echo "❌ [激进进化门禁拦截] 本轮前端改动全部落在低频边缘页：" >&2
    echo "$ui_files" | sed 's/^/   - /' >&2
    echo "   请把火力集中在高频核心页面（工作台 / 项目看板 / 项目详情 / 财务与渠道对账 / 移动端 /m/ / 全局命令台）！" >&2
    exit 1
  fi
fi

# 3) 扫描本次新增行中的红线违禁写法（crypto.randomUUID / 虚构权限码 / linear-gradient / Emoji）
added_content="$( {
  git diff HEAD --unified=0 -- 'web-admin/src' 'web-admin/public/m' 'backend/sales-module-channel/src/main' | grep -E '^\+[^+]' || true
  git ls-files --others --exclude-standard -- 'web-admin/src' 'web-admin/public/m' 'backend/sales-module-channel/src/main' | xargs -I{} cat "{}" 2>/dev/null || true
} )"

if echo "$added_content" | grep -Fq "crypto.randomUUID"; then
  echo "❌ [门禁拦截] 新增代码中包含 crypto.randomUUID()（非 HTTPS 环境会直接报错），请改用 @/utils 的 generateUUID()！" >&2
  exit 1
fi

if echo "$added_content" | grep -Fq "channel:ledger:query"; then
  echo "❌ [门禁拦截] 新增代码中使用了库里不存在的权限码 channel:ledger:query，请改用 channel:debt:query 或 channel:finance:secret！" >&2
  exit 1
fi

if echo "$added_content" | grep -Eq "linear-gradient\s*\("; then
  echo "❌ [视觉门禁拦截] 新增代码中包含 linear-gradient 渐变背景，违反「方案 A · 原生克制白」四零禁令！" >&2
  exit 1
fi

if python3 -c '
import sys, re, glob
text = sys.stdin.read()
emoji_re = re.compile("[\U0001F300-\U0001FAFF\U00002702-\U000027B0]")
m = emoji_re.search(text)
if m:
    print(f"发现禁用 Emoji 字符: {m.group(0)}", file=sys.stderr)
    sys.exit(1)
# 全量扫描渠道模块 .vue <template> 是否存在写漏一半的 HTML 注释（如 --> 裸露在页面上变乱码）
for p in glob.glob("web-admin/src/views/channel/**/*.vue", recursive=True):
    s = open(p, "r", encoding="utf-8", errors="ignore").read()
    tm = re.search(r"<template[^>]*>([\s\S]*)</template>", s)
    if not tm:
        continue
    stripped = re.sub(r"<!--[\s\S]*?-->", "", tm.group(1))
    stripped_no_attr = re.sub(r"\"[^\"]*\"|\x27[^\x27]*\x27", "", stripped)
    if "-->" in stripped_no_attr or "<!--" in stripped_no_attr:
        print(f"发现残缺 HTML 注释裸露在模板正文中: {p}", file=sys.stderr)
        sys.exit(2)
' <<< "$added_content"; then
  :
else
  echo "❌ [视觉门禁拦截] 新增代码中混入了 Emoji 或 .vue 模板存在残缺 HTML 注释（--> 裸露乱码），请立即修复！" >&2
  exit 1
fi

echo "✅ [激进进化门禁通过] 本轮新增实质业务/UI 代码 ${total_added} 行，命中核心主战场，零视觉与权限违禁项。"
