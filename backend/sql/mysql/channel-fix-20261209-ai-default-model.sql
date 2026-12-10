-- 八期顺手修复：助手默认模型指向已失效的托管端点
-- 现象：助手任何对话都回「AI 调用已暂停（DeepSeek V4.1 Flash (Mistral Hosted)：连续 5 次失败：HTTP 422
--        extra_forbidden）」，待确认卡片永远出不来。
-- 原因：默认模型 api_config 指向 mymagive(https://sj.letoak.top:9443)，该网关当前拒收请求体（422）。
-- 处理：把默认模型切回能用的通道（id=1 DeepSeek Chat / api_config=1）。
-- 注意（2026-12-09 实测）：切到 DeepSeek Chat 后返回 402 Insufficient Balance，
--       即 DeepSeek 官方账号也欠费；因此本脚本作为「凭据/余额恢复后」的幂等回切脚本，
--       未在未验证的情况下批量执行。
-- 幂等：仅当默认模型仍是 5 时才切换。
UPDATE `afv_ai_model`
SET `default_model` = 0, `update_time` = NOW()
WHERE `id` = 5 AND `default_model` = 1;

UPDATE `afv_ai_model`
SET `default_model` = 1, `update_time` = NOW()
WHERE `id` = 1 AND NOT EXISTS (
    SELECT 1 FROM (SELECT `id` FROM `afv_ai_model` WHERE `default_model` = 1) t WHERE t.`id` = 1
);
