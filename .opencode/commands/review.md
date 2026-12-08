---
description: 按需呼叫真机像素探针 + @visual-eye 看图 + @chief-critic (zai-glm-5-3) 毒舌终审与下一批 3 项精品图纸设计（单次仅约 3000 Tokens）
---

请立即对当前线上真实站点执行一次**「0 额度真机截屏探针 + 双 AI 联合体检与图纸规划」**（全程严守 `zai-glm-5-3` 省额度红线，只调用 `@chief-critic` 1 次）：

1. **第一步（0 Token 真机截屏与像素几何测量）**：
   运行：
   ```bash
   node backend/script/probe-live-ui.mjs
   ```
   确认生成最新的 `.openchamber/screenshots/latest/{1-workbench,2-board,3-ledger,4-mobile}.png` 与 `.rvtmp/ui-xray-summary.txt`。

2. **第二步（Flash 视觉质检员 `@visual-eye` 真机看图）**：
   调用子智能体 `@visual-eye`，让它读取 `.openchamber/screenshots/latest/` 下的 4 张最新真机 PNG 截图，汇总所有肉眼可见的配色违和（如残留深绿大色块/嵌套底色卡）、文字截断、对齐偏差或拥挤问题。

3. **第三步（限量旗舰 `@chief-critic` `zai-glm-5-3` 终审 + 派发最多 3 项手术图纸）**：
   将 `@visual-eye` 的 5 行视觉发现作为简短文字附在提示词里，调用 **1 次** `@chief-critic`：
   - 明确指示它只读取 `.rvtmp/ui-xray-summary.txt` 与 `docs/innovation/epic-queue.md`（严禁读源码）；
   - 若用户输入 `/review plan` 或当前 `epic-queue.md` 已无 `待落地` 项，请它按 **场景 B** 输出 `CHIEF_VERDICT` + **最多 3 个** 严格遵循「加一必减一」的高价值课题（`NEXT_BATCH_SPECS`），并由你同步登记到 `docs/innovation/epic-queue.md` 末尾（状态设为 `待落地`）；
   - 若当前线上存在 `REWORK` 或 `VISUAL_VERDICT: FIX` 级别的明显丑点，你（主力 Flash 模型）直接按终审意见当场修好、跑过门禁并执行 `bash deploy/deploy-live.sh` 上线闭环！
