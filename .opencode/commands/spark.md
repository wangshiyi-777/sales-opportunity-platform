---
description: 单轮全流程四分工视觉驱动升级（@coder 探针采图 → @vision 识图挑刺 → @chief-critic 定案 → @coder 施工上线 → @vision+@chief-critic 闭环总审）
---

请按 **「`zai-glm-5-3` 主控 → `@coder`（`deepseek-v4-1-flash-1017`） → `@vision`（`zai-glm-5-3-flash`） → `@chief-critic`（`zai-glm-5-3`）」** 四分工闭环，完成 1 轮高质感升级并验证 `PASS`：

> **硬约束**：主对话（`zai-glm-5-3`）不亲自批量改代码、不直接读 `.png`；改码/跑测/部署/截屏交 `@coder`，看图找茬交 `@vision`（禁判 `PASS`），出图与终审裁决归 `@chief-critic`。

1. **真机采图 + `@vision` 挑刺 + `@chief-critic` 定设计方案**：
   - 派 `@coder` 运行 `node backend/script/probe-live-ui.mjs` 更新全站页面、弹窗与经典老版真机截图（产出 `.rvtmp/ui-xray-summary.txt` 与 `.openchamber/screenshots/latest/*.png`）；
   - 派 `@vision` 读取最新截图并对照 `docs/product/design-refs/ref-1{a,b}-{day,night}.png`，写出《真机视觉观察与找茬清单》；
   - 将 X 光报告与 `@vision` 清单提交 `@chief-critic`（`steps: 20`）结合 `web-admin/src/styles/`、`layout/`、`public/m/index.html` 或目标 `.vue` 源码，定下本轮最具视觉提升价值的 **1 份精确设计图**（写明必拆旧冗余 + `<ChInsetGroup>` / CSS / 移动端重构规格 + 日/夜定向截屏验收命令）。
2. **派 `@coder` 全栈编码、跑绿门禁并自动部署上线**：
   - 按设计图精准落地（严守八期/七期 `1A + 1B` 日/夜双模规范、老版零污染、零 Emoji、零渐变、零嵌套白卡、7 角色并集与跨单脱敏、`generateUUID()`）；
   - `@coder` 实跑 `check-ux-boldness.sh`、`pnpm run ts:check`、`check-channel-services.sh`（及 `/m/` 语法检查），执行 `bash deploy/deploy-live.sh` 部署上线；
   - `@coder` 运行 `node backend/script/probe-live-ui.mjs --extra "<本轮改动路由>|<验收名>|<若改了弹窗则填点击打开选择器>"`（同步采日间与 `|dark` 夜间态，涉及移动端加 `--strict-mobile`）。
3. **`@vision` 复看挑刺 + `@chief-critic` 四重总审闭环**：
   - 派 `@vision` 逐图审阅新截图更新《真机视觉观察与找茬清单》；
   - 连同 `git diff`、`.rvtmp/ui-xray-summary.txt` 与 `@vision` 清单提交 `@chief-critic` 总审；若返回 `POLISH_AGAIN`，立即派 `@coder` 当场二次精修并重发上线复审，直到 **`PASS`**！
4. **登记与汇报**：
   - 总审 `PASS` 后由 `@coder` 登记 `docs/innovation/sparks-log.md`，主控向用户汇报前后视觉与 X 光指标对比。
