-- ============================================================================
-- Agent 模型种子：把 AgentScope 运行层用到的默认对话模型指向 DeepSeek。
--
-- 前置：
--   1. 已导入 agent-module.sql（afv_* 表）
--   2. 已在「系统管理 → AI 大模型 → API 密钥」配置了一个可用的 API 密钥（ai_api_key）
-- 说明：
--   - 默认复用 ai_api_key 中的第一条启用密钥作为 DeepSeek 密钥。
--   - 可重复执行（幂等）。若需换模型/密钥，改这里的 code / modelName 或改 ai_api_key。
-- ============================================================================
SET NAMES utf8mb4;

-- 1. API 配置（复用 ai_api_key 的密钥）
INSERT INTO afv_api_config (name, platform, api_type, api_url, auto_append_v1_path, api_key, status, remark, deleted, create_time, update_time)
SELECT 'DeepSeek', 'openai_compatible', 1, 'https://api.deepseek.com', 1,
       (SELECT api_key FROM ai_api_key WHERE deleted = 0 AND status = 0 ORDER BY id LIMIT 1),
       1, 'DeepSeek 对话（复用 AI 密钥）', 0, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM afv_api_config WHERE name = 'DeepSeek' AND deleted = 0)
  AND EXISTS (SELECT 1 FROM ai_api_key WHERE deleted = 0 AND status = 0);

SET @cfg = (SELECT id FROM afv_api_config WHERE name = 'DeepSeek' AND deleted = 0 ORDER BY id DESC LIMIT 1);

-- 2. 默认对话模型
INSERT INTO afv_ai_model (name, code, model_type, model_protocol, status, default_model,
                          api_config_id, config, context_window, sort, description,
                          support_reasoning, multimodal_input_types, multimodal_input_transports,
                          reasoning_effort_levels, deleted, deleted_id, create_time, update_time)
SELECT 'DeepSeek Chat', 'deepseek-chat', 1, 'openai_compatible', 1, 1,
       @cfg, '{"modelName":"deepseek-chat"}', 65536, 1, 'DeepSeek 通用对话模型',
       0, '[]', '{}', '[]', 0, 0, NOW(), NOW()
WHERE @cfg IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM afv_ai_model WHERE code = 'deepseek-chat' AND deleted = 0);

SELECT @cfg AS api_config_id,
       (SELECT id FROM afv_ai_model WHERE code = 'deepseek-chat' AND deleted = 0 LIMIT 1) AS model_id;