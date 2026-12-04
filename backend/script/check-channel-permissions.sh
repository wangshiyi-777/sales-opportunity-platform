#!/usr/bin/env bash
# 校验「前端用到的渠道权限码」都在数据库迁移脚本里有定义。
#
# 为什么要这个脚本：AGENTS.md 明确要求「只用库里真实存在的权限码，严禁臆造」。
# 靠人工比对 160 多个权限码迟早会漏，漏掉的表现是按钮永远不显示或永远 403，
# 而且只有在真实角色登录后才暴露。这里把它变成一条可重复执行的检查。
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "${script_dir}/../.." && pwd)"

fe_list="$(mktemp)"
db_list="$(mktemp)"
missing="$(mktemp)"
trap 'rm -f "$fe_list" "$db_list" "$missing"' EXIT

# 前端：单引号包裹的 channel:* 字面量（v-hasPermi / checkPermi / 常量）
grep -rhoE "'channel:[a-z0-9:-]+'" "${repo_root}/web-admin/src" --include=*.vue --include=*.ts \
  | tr -d "'" | sort -u > "$fe_list"

# 数据库：所有迁移脚本里出现的权限码
grep -rhoE "'channel:[a-z0-9:-]+'" "${repo_root}/backend/sql/mysql" --include=*.sql \
  | tr -d "'" | sort -u > "$db_list"

comm -23 "$fe_list" "$db_list" > "$missing"

if [[ -s "$missing" ]]; then
  echo "发现前端使用但数据库里没有定义的渠道权限码：" >&2
  sed 's/^/  - /' "$missing" >&2
  echo "请先在 backend/sql/mysql/ 的迁移脚本里补齐对应 system_menu 权限码。" >&2
  exit 1
fi

echo "权限码检查通过：前端使用 $(wc -l < "$fe_list" | tr -d ' ') 个，全部在数据库迁移中定义。"
