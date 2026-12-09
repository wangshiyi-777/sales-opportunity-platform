-- 八期顺手修复：移动端 / 助手默认模型指向已失效的托管端点
-- 现象：助手任何对话都回「AI 调用已暂停（DeepSeek V4.1 Flash (Mistral Hosted)：连续 5 次失败：HTTP 422
--        extra_forbidden）」，待确认卡片永远出不来。
-- 原因：默认模型的 api_config 指向 mymagive(https://sj.letoak.top:9443)，该网关的 /v1/chat/completions
--        未接受当前请求体（422）。
-- 处理：把默认模型切回 DeepSeek 官方通道（api_config_id=1，directDeepSeek），不改任何业务数据。
-- 幂等：仅在「默认模型仍是 5」时切换，可重复执行。
UPDATE `channel_ai_model`
SET `default_model` = 0, `updater` = 'system', `update_time` = NOW()
WHERE `id` = 5 AND `default_model` = 1 AND `tenant_id` = 1;

UPDATE `channel_ai_model`
SET `default_model` = 1, `updater` = 'system', `update_time` = NOW()
WHERE `id` = 1 AND `tenant_id` = 1
  AND NOT EXISTS (SELECT 1 FROM (SELECT `id` FROM `channel_ai_model` WHERE `default_model` = 1 AND `tenant_id` = 1) t WHERE t.`id` = 1);
