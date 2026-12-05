---
description: 无人值守全自动无限巡航（自动续跑不中断：挖亮点/修底债 → 跑绿门禁 → git commit → 自动触发下一轮）
---

你现在处于 **OpenChamber 无人值守全自动持续进化模式（Non-Stop Marathon Mode）**。用户已离开电脑，你的总目标是：**在当前工作树分支上持续挖掘高价值新亮点并消解关键代码隐患，累计完成 100 个（或用户在消息末尾显式指定的 N 个）独立且通过全套门禁的 Git 提交**。

---

### 核心续跑协议（直接对接 OpenChamber Goal Auditor 判定器，严禁违背！）

OpenChamber 后台审计器在每一轮回复结束时，会根据末尾的四行状态块计算 `{all_done, remaining, needs_user}`：一旦你写出 `Remaining: nothing`，审计器就会把目标标为「已完成」并停止自动续跑！

因此你必须严格遵守以下节奏与格式：

1. **单轮节奏（每轮做 1～2 个独立提交即收束本轮，交给系统自动续跑下一轮）**：
   - 不要在单轮里硬塞 5 个提交跑半小时；**每轮扎实完成 1～2 个独立提交（约 8～15 分钟）**，跑绿门禁并 `git commit` 后即可结束本轮消息，OpenChamber 会在 3 秒后自动唤醒你进入下一轮！
2. **禁止任何等待人工的表述**：
   - 严禁提问、严禁说「请审阅 / 等你确认 / 要不要继续」；遇到取舍按 `AGENTS.md` 与 `docs/innovation/taste.md` 自行取最克制稳妥的方案。
   - **严禁触碰线上服务器（`110.40.203.68`）**、严禁强推远端。
3. **四行状态块强制写法（当累计提交数 `X < 目标总数 100` 时）**：
   在每轮回复的最末尾，必须原样按此逻辑输出四行状态块（**`Remaining` 绝对禁止写 `nothing`**）：
   - `Done: 本轮已完成第 X 个独立提交（简述内容），当前分支距 main 基线累计已完成 X/100 个提交。`
   - `Verified: bash backend/script/check-channel-services.sh exit 0; cd web-admin && pnpm run ts:check exit 0`（如改了 `/m/` 加上 `MOBILE_JS_OK`）
   - `Remaining: 距离总目标 100 个独立进化提交还差 (100-X) 个提交尚未完成；下一轮将立即自动启动第 (X+1) 个新亮点挖掘/隐患修复并独立提交。`
   - `Needs from the user: nothing`

*(仅当真正累计满 100/100 个提交时，`Remaining` 才允许写 `nothing`。)*

---

### 每一轮的标准执行闭环

1. **盘点当前进度**：
   - 运行 `git rev-list --count main..HEAD` 查看当前工作树分支距 `main` 基线已完成多少笔提交（记为 `X`）。
   - 必读 `AGENTS.md`、`docs/innovation/taste.md`、`docs/innovation/sparks-log.md`（以及必要时参考 `docs/代码审查问题清单-20261202.md` 中未修的真实痛点），绝不重复已做或已淘汰点子。
2. **「提 5 砍 4」严选本轮唯一靶点**：
   - 构思 5 个候选点子，按四把尺子（**零新增一级菜单、场景内按需浮现、10 秒真省苦力或提前暴露风险、7 角色 + 跨单 `DELIVERY_ONLY` 权限 100% 干净**）淘汰 4 个，只留唯一最高分项（若是极影响体验的真实 Bug 也可穿插专项修复）。
3. **最小侵入全栈实现 + 单测锁死**：
   - 严格遵守方案 A 原生克制白（零 Emoji、零渐变阴影、零嵌套卡片、金额右对齐等宽、真实权限码、内外层鉴权一致、用 `generateUUID` 不用 `crypto.randomUUID`）。
   - 在 `ChannelBusinessRulesTest` 或 `ChannelBusinessMysqlTest` 补充对应单测断言。
   - 若尝试某方案时发现破坏现有测试且难以干净收敛，果断 `git checkout -- .` 放弃并记入淘汰墓地，换下一个点子。
4. **实跑三大硬门禁（未全绿严禁 Commit）**：
   - `cd web-admin && pnpm run ts:check`
   - `bash backend/script/check-channel-services.sh`
   - 若改动了 `/m/index.html`：运行 Node 语法校验输出 `MOBILE_JS_OK`。
5. **独立 Commit 落袋**：
   - 更新 `docs/innovation/sparks-log.md`（记录本轮落地项与淘汰的 4 项）；
   - 执行 `git add -A && git commit -m "spark: <一句话人话说明>"`（严禁把无关临时大文件加入提交）。
6. **输出简报与上述四行续跑状态块**，触发 OpenChamber 3 秒后自动开启下一轮。
