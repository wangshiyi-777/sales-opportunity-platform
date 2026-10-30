-- ========================================================================
-- 融光接入 · 地基 2：模型的结构化输出能力档位
--   新增 afv_ai_model.structured_output_level：
--     json_schema / json_object / prompt_only（默认）
--   只在「配了 outputSchema 的智能体」上生效，决定怎么要求模型交 JSON。
--   幂等：重复执行安全。
-- ========================================================================

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name = 'afv_ai_model'
        AND column_name = 'structured_output_level'
    ),
    'SELECT ''afv_ai_model.structured_output_level 已存在，跳过'' AS note',
    'ALTER TABLE `afv_ai_model`
       ADD COLUMN `structured_output_level` varchar(16) NOT NULL DEFAULT ''prompt_only''
       COMMENT ''结构化输出能力：json_schema / json_object / prompt_only'' AFTER `context_window`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
