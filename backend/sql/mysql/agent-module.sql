SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS agent_module_migrate;
DELIMITER //
CREATE PROCEDURE agent_module_migrate()
BEGIN
  IF (SELECT COUNT(*) FROM information_schema.tables
        WHERE table_schema = DATABASE() AND table_name = 'afv_ai_model') = 0 THEN








  CREATE TABLE IF NOT EXISTS `afv_agent_conversation`  (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `conversation_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对话唯一标识（UUID）',
    `user_id` bigint NULL DEFAULT NULL COMMENT '所属用户ID',
    `project_id` bigint NULL DEFAULT NULL COMMENT '关联项目ID',
    `context_type` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '上下文类型（project/script/storyboard）',
    `agent_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT 'Agent类型（script_parser/storyboard_creator）',
    `category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '对话分类标签',
    `context_id` bigint NULL DEFAULT NULL COMMENT '上下文对象ID',
    `title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT '新对话' COMMENT '对话标题',
    `message_count` int NULL DEFAULT 0 COMMENT '消息总数',
    `last_message_time` datetime NULL DEFAULT NULL COMMENT '最后消息时间',
    `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '对话状态：active/closed',
    `deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除标志',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE INDEX `conversation_id`(`conversation_id` ASC) USING BTREE,
    INDEX `idx_conv_project_context`(`project_id` ASC, `context_type` ASC, `context_id` ASC) USING BTREE,
    INDEX `idx_conv_user`(`user_id` ASC) USING BTREE
  ) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'Agent对话索引表' ROW_FORMAT = Dynamic;

  CREATE TABLE IF NOT EXISTS `afv_agent_message`  (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `conversation_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '所属对话ID（UUID）',
    `role` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '消息角色：user/assistant/system/tool',
    `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '消息文本内容',
    `references_json` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '引用资源JSON',
    `tool_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '工具调用名称（role=tool时）',
    `tool_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '工具执行状态：running/success/error',
    `tool_call_id` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '工具调用ID（关联同一次调用的发起和结果）',
    `parent_tool_call_id` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '父级工具调用ID（子Agent事件归属到父工具调用）',
    `reasoning_content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT 'AI推理过程内容（思维链）',
    `reasoning_duration_ms` bigint NULL DEFAULT NULL COMMENT 'AI推理耗时（毫秒）',
    `message_order` int NOT NULL COMMENT '消息排列顺序',
    `deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除标志',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    INDEX `idx_msg_conversation`(`conversation_id` ASC) USING BTREE,
    INDEX `idx_msg_conv_order`(`conversation_id` ASC, `message_order` ASC) USING BTREE
  ) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'Agent消息表' ROW_FORMAT = Dynamic;

  CREATE TABLE IF NOT EXISTS `afv_ai_model`  (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型显示名称',
    `code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型代码标识（如 deepseek-chat、qwen-vl-max）',
    `model_type` int NOT NULL COMMENT '模型类型：1-文本对话 2-图片生成 3-视频生成',
    `icon` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '模型图标URL',
    `description` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '模型描述说明',
    `sort` int NULL DEFAULT 0 COMMENT '排列顺序',
    `status` int NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    `config` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '模型特定配置JSON（temperature、top_p等）',
    `default_model` tinyint NULL DEFAULT 0 COMMENT '是否为默认模型',
    `max_concurrency` int NULL DEFAULT 5 COMMENT '最大并发请求数',
    `api_config_id` bigint NULL DEFAULT NULL COMMENT '关联API配置ID',
    `support_vision` tinyint NULL DEFAULT 0 COMMENT '是否支持视觉理解（传图片）',
    `support_reasoning` tinyint NULL DEFAULT 0 COMMENT '是否支持深度思考（reasoning）',
    `context_window` int NULL DEFAULT NULL COMMENT '上下文窗口大小（token数）',
    `structured_output_level` varchar(16) NOT NULL DEFAULT 'prompt_only' COMMENT '结构化输出能力：json_schema / json_object / prompt_only',
    `deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除标志',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE INDEX `code`(`code` ASC) USING BTREE
  ) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI模型表' ROW_FORMAT = Dynamic;

  CREATE TABLE IF NOT EXISTS `afv_api_config`  (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '配置名称',
    `platform` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '平台标识：deepseek/dashscope/openai_compatible/ollama/anthropic/vertex_ai',
    `api_type` int NULL DEFAULT NULL COMMENT 'API类型：1-文本对话 2-图片生成 3-视频生成',
    `api_url` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT 'API接口地址',
    `api_key` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT 'API密钥',
    `app_id` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '应用ID（部分平台需要）',
    `app_secret` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '应用密钥（部分平台需要）',
    `model_id` bigint NULL DEFAULT NULL COMMENT '关联模型ID',
    `status` int NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-启用',
    `remark` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '备注说明',
    `deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除标志',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE
  ) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'API配置表' ROW_FORMAT = Dynamic;

  CREATE TABLE IF NOT EXISTS `afv_system_config`  (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `config_key` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '配置键',
    `config_value` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '配置值',
    `remark` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '备注',
    `deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除标志',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE INDEX `uk_config_key`(`config_key` ASC) USING BTREE
  ) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '系统配置表' ROW_FORMAT = Dynamic;

  ALTER TABLE `afv_ai_model`
    DROP INDEX `code`,
    ADD UNIQUE INDEX `uk_api_config_code`(`api_config_id` ASC, `code` ASC) USING BTREE;

  ALTER TABLE `afv_ai_model`
    ADD COLUMN `deleted_id` bigint NOT NULL DEFAULT 0 COMMENT '逻辑删除隔离标识，0-未删除，删除后为记录ID' AFTER `deleted`;

  ALTER TABLE `afv_ai_model`
    DROP INDEX `uk_api_config_code`,
    ADD UNIQUE INDEX `uk_api_config_code`(`api_config_id` ASC, `code` ASC, `deleted_id` ASC) USING BTREE;

  ALTER TABLE `afv_api_config`
    ADD COLUMN `auto_append_v1_path` tinyint NOT NULL DEFAULT 1 COMMENT 'OpenAI兼容请求是否自动补充/v1路径' AFTER `api_url`;

  ALTER TABLE `afv_api_config`
    ADD COLUMN `proxy_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '出站代理类型：none/http/socks5' AFTER `auto_append_v1_path`,
    ADD COLUMN `proxy_host` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '出站代理主机' AFTER `proxy_type`,
    ADD COLUMN `proxy_port` int NULL DEFAULT NULL COMMENT '出站代理端口' AFTER `proxy_host`;

  ALTER TABLE `afv_api_config`
    ADD COLUMN `proxy_username` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '出站代理认证用户名' AFTER `proxy_port`,
    ADD COLUMN `proxy_password` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '出站代理认证密码' AFTER `proxy_username`;

  ALTER TABLE `afv_agent_message`
    MODIFY COLUMN `content` MEDIUMTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '消息文本内容';

  ALTER TABLE `afv_ai_model`
    ADD COLUMN `model_family` VARCHAR(64) NULL DEFAULT NULL COMMENT '模型家族标识' AFTER `code`,
    ADD COLUMN `model_protocol` VARCHAR(64) NULL DEFAULT NULL COMMENT '模型协议标识' AFTER `model_family`;

  ALTER TABLE afv_agent_message
      MODIFY message_order BIGINT NOT NULL,
      ADD run_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
      ADD projection_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
      DROP INDEX idx_msg_conv_order,
      ADD UNIQUE KEY uk_agent_message_conv_order(conversation_id, message_order),
      ADD UNIQUE KEY uk_agent_message_projection_key(projection_key),
      ADD KEY idx_agent_message_conv_run_order(conversation_id, run_id, message_order);

  ALTER TABLE afv_agent_conversation
      ADD next_message_order BIGINT NOT NULL DEFAULT 1;

  CREATE TABLE IF NOT EXISTS `afv_agent_run` (
      id BIGINT NOT NULL AUTO_INCREMENT,
      run_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      conversation_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      user_id BIGINT NOT NULL,
      project_id BIGINT NULL,
      agent_type VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
      parent_run_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
      parent_tool_call_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      agent_name VARCHAR(128) NULL,
      kernel_fingerprint VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      agent_definition_snapshot_json MEDIUMTEXT NOT NULL,
      agent_state_session_id VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      status VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      owner_instance_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      owner_epoch BIGINT NOT NULL DEFAULT 0,
      lease_until DATETIME(3) NULL,
      next_sequence BIGINT NOT NULL DEFAULT 1,
      terminal_sequence BIGINT NULL,
      terminal_output_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
      cancel_requested_at DATETIME(3) NULL,
      cancel_broadcast_at DATETIME(3) NULL,
      cancel_acknowledged_at DATETIME(3) NULL,
      cancel_next_attempt_at DATETIME(3) NULL,
      waiting_reply_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      waiting_tool_call_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      waiting_tool_name VARCHAR(128) NULL,
      wait_expires_at DATETIME(3) NULL,
      paused_through_sequence BIGINT NULL,
      deadline_at DATETIME(3) NOT NULL,
      started_at DATETIME(3) NOT NULL,
      heartbeat_at DATETIME(3) NULL,
      finished_at DATETIME(3) NULL,
      error_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
      error_message TEXT NULL,
      usage_settled TINYINT NOT NULL DEFAULT 0,
      usage_settled_at DATETIME(3) NULL,
      projected_through_sequence BIGINT NOT NULL DEFAULT 0,
      projection_completed_at DATETIME(3) NULL,
      active_conversation_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin
          GENERATED ALWAYS AS (
              CASE
                  WHEN parent_run_id IS NULL
                      AND status IN (
                          'RUNNING',
                          'WAITING_CONFIRMATION',
                          'WAITING_EXTERNAL',
                          'CANCEL_REQUESTED')
                  THEN conversation_id
              END
          ) STORED,
      create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
          ON UPDATE CURRENT_TIMESTAMP(3),
      PRIMARY KEY (id),
      UNIQUE KEY uk_agent_run_id(run_id),
      UNIQUE KEY uk_agent_run_active(active_conversation_id),
      UNIQUE KEY uk_agent_run_parent_tool(parent_run_id, parent_tool_call_id),
      KEY idx_agent_run_conversation_status(conversation_id, status, id),
      KEY idx_agent_run_parent_status(parent_run_id, status, id),
      KEY idx_agent_run_user_status(user_id, status, update_time),
      KEY idx_agent_run_lease(status, lease_until),
      KEY idx_agent_run_status_deadline(status, deadline_at, id),
      KEY idx_agent_run_cancel(status, cancel_next_attempt_at),
      CONSTRAINT chk_agent_run_parent_identity CHECK (
          (parent_run_id IS NULL AND parent_tool_call_id IS NULL)
          OR (parent_run_id IS NOT NULL
              AND parent_tool_call_id IS NOT NULL
              AND agent_name IS NOT NULL)),
      CONSTRAINT chk_agent_run_status CHECK (
          status IN (
              'RUNNING',
              'WAITING_CONFIRMATION',
              'WAITING_EXTERNAL',
              'CANCEL_REQUESTED',
              'COMPLETED',
              'FAILED',
              'CANCELLED')),
      CONSTRAINT chk_agent_run_usage_settled CHECK (usage_settled IN (0, 1))
  ) ENGINE = InnoDB
    CHARACTER SET = utf8mb4
    COLLATE = utf8mb4_unicode_ci
    COMMENT = 'AgentScope V2 durable run';

  CREATE TABLE IF NOT EXISTS `afv_agent_event` (
      id BIGINT NOT NULL AUTO_INCREMENT,
      run_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      sequence_no BIGINT NOT NULL,
      schema_version INT NOT NULL DEFAULT 1,
      raw_event_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      raw_event_type VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      source VARCHAR(255) NULL,
      reply_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      block_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      tool_call_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      parent_tool_call_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      agent_name VARCHAR(128) NULL,
      output_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
      payload_json MEDIUMTEXT NOT NULL,
      event_created_at DATETIME(3) NULL,
      redis_published_at DATETIME(3) NULL,
      publish_required TINYINT NOT NULL,
      publish_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      publish_claim_owner VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      publish_claim_until DATETIME(3) NULL,
      next_publish_attempt_at DATETIME(3) NULL,
      last_publish_error VARCHAR(1024) NULL,
      publish_attempts INT NOT NULL DEFAULT 0,
      create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      PRIMARY KEY (id),
      UNIQUE KEY uk_agent_event_sequence(run_id, sequence_no),
      KEY idx_agent_event_projection(run_id, output_type, sequence_no),
      KEY idx_agent_event_publish(publish_status, next_publish_attempt_at, id),
      KEY idx_agent_event_raw(run_id, raw_event_id),
      CONSTRAINT chk_agent_event_publish_state CHECK (
          (publish_required = 0 AND publish_status = 'NOT_REQUIRED')
          OR (publish_required = 1
              AND publish_status IN ('PENDING', 'CLAIMED', 'PUBLISHED'))),
      CONSTRAINT chk_agent_event_publish_attempts CHECK (publish_attempts >= 0),
      CONSTRAINT chk_agent_event_sequence CHECK (sequence_no >= 1),
      CONSTRAINT chk_agent_event_schema_version CHECK (schema_version >= 1)
  ) ENGINE = InnoDB
    CHARACTER SET = utf8mb4
    COLLATE = utf8mb4_unicode_ci
    COMMENT = 'AgentScope V2 committed event journal';

  CREATE TABLE IF NOT EXISTS `afv_agent_model_call_usage` (
      id BIGINT NOT NULL AUTO_INCREMENT,
      run_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      model_call_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      provider VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      model_code VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      input_tokens BIGINT NULL,
      output_tokens BIGINT NULL,
      reasoning_tokens BIGINT NULL,
      cache_tokens BIGINT NULL,
      usage_json MEDIUMTEXT NULL,
      settlement_status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
      settlement_attempts INT NOT NULL DEFAULT 0,
      next_settlement_attempt_at DATETIME(3) NULL,
      settlement_claim_owner VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      settlement_claim_until DATETIME(3) NULL,
      downstream_settlement_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
      last_settlement_error VARCHAR(1024) NULL,
      started_at DATETIME(3) NOT NULL,
      finished_at DATETIME(3) NULL,
      create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
          ON UPDATE CURRENT_TIMESTAMP(3),
      PRIMARY KEY (id),
      UNIQUE KEY uk_agent_usage_call(run_id, model_call_id),
      KEY idx_agent_usage_settlement(
          settlement_status, next_settlement_attempt_at, id),
      KEY idx_agent_usage_run_status(run_id, status, id),
      CONSTRAINT chk_agent_usage_status CHECK (
          status IN ('STARTED', 'COMPLETED', 'FAILED', 'CANCELLED')),
      CONSTRAINT chk_agent_usage_settlement CHECK (
          settlement_status IN ('PENDING', 'CLAIMED', 'SETTLED')),
      CONSTRAINT chk_agent_usage_settlement_attempts CHECK (settlement_attempts >= 0),
      CONSTRAINT chk_agent_usage_tokens CHECK (
          (input_tokens IS NULL OR input_tokens >= 0)
          AND (output_tokens IS NULL OR output_tokens >= 0)
          AND (reasoning_tokens IS NULL OR reasoning_tokens >= 0)
          AND (cache_tokens IS NULL OR cache_tokens >= 0))
  ) ENGINE = InnoDB
    CHARACTER SET = utf8mb4
    COLLATE = utf8mb4_unicode_ci
    COMMENT = 'AgentScope V2 model-call usage ledger';

  ALTER TABLE `afv_api_config`
    ADD COLUMN `text_protocol` VARCHAR(64) NULL DEFAULT NULL COMMENT '文本模型默认请求协议' AFTER `platform`,
    ADD COLUMN `image_protocol` VARCHAR(64) NULL DEFAULT NULL COMMENT '图片模型默认请求协议' AFTER `text_protocol`,
    ADD COLUMN `video_protocol` VARCHAR(64) NULL DEFAULT NULL COMMENT '视频模型默认请求协议' AFTER `image_protocol`;

  ALTER TABLE `afv_ai_model`
    ADD COLUMN `capability_preset_code` VARCHAR(128) NULL DEFAULT NULL
      COMMENT '模型能力预设代码；NULL 表示自定义能力配置'
      AFTER `model_protocol`;

  ALTER TABLE `afv_ai_model`
    DROP COLUMN `model_family`;

  CREATE TABLE IF NOT EXISTS `afv_agent_workspace_config` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `backend_type` varchar(32) NOT NULL DEFAULT 'database' COMMENT 'database/local/object_storage',
    `storage_config_id` bigint DEFAULT NULL COMMENT '对象存储配置 ID',
    `local_path` varchar(512) DEFAULT NULL COMMENT '本地工作空间根目录',
    `migration_status` varchar(32) NOT NULL DEFAULT 'idle' COMMENT 'idle/copying/verifying/cutover/failed',
    `active_migration_id` bigint DEFAULT NULL COMMENT '当前迁移任务 ID',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` bit(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (`id`),
    KEY `idx_agent_workspace_storage_config` (`storage_config_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体工作空间配置';

  CREATE TABLE IF NOT EXISTS `afv_agent_workspace_entry` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `namespace_hash` char(64) NOT NULL COMMENT '命名空间 SHA-256',
    `namespace_key` varchar(1024) NOT NULL COMMENT 'AgentScope 命名空间',
    `item_hash` char(64) NOT NULL COMMENT '文件键 SHA-256',
    `item_key` varchar(2048) NOT NULL COMMENT '工作空间文件键',
    `backend_type` varchar(32) NOT NULL COMMENT '正文所在后端',
    `storage_config_id` bigint DEFAULT NULL COMMENT '正文所在对象存储配置 ID',
    `local_path` varchar(512) DEFAULT NULL COMMENT '正文所在本地存储根目录',
    `content_ref` varchar(1024) DEFAULT NULL COMMENT '本地相对路径或对象键',
    `payload` longtext COMMENT '数据库后端正文 JSON',
    `content_sha256` char(64) NOT NULL COMMENT '正文 SHA-256',
    `content_size` bigint NOT NULL DEFAULT 0 COMMENT '正文字节数',
    `version` bigint NOT NULL DEFAULT 1 COMMENT 'CAS 版本',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` bit(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_workspace_entry` (`namespace_hash`, `item_hash`, `deleted`),
    KEY `idx_agent_workspace_namespace` (`namespace_hash`, `id`),
    KEY `idx_agent_workspace_backend` (`backend_type`, `storage_config_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体工作空间条目';

  CREATE TABLE IF NOT EXISTS `afv_agent_workspace_migration` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `source_backend_type` varchar(32) NOT NULL,
    `source_storage_config_id` bigint DEFAULT NULL,
    `source_local_path` varchar(512) DEFAULT NULL,
    `target_backend_type` varchar(32) NOT NULL,
    `target_storage_config_id` bigint DEFAULT NULL,
    `target_local_path` varchar(512) DEFAULT NULL,
    `status` varchar(32) NOT NULL COMMENT 'copying/verifying/cutover/completed/failed/rolled_back',
    `total_count` bigint NOT NULL DEFAULT 0,
    `copied_count` bigint NOT NULL DEFAULT 0,
    `failed_count` bigint NOT NULL DEFAULT 0,
    `error_message` text,
    `started_at` datetime DEFAULT NULL,
    `finished_at` datetime DEFAULT NULL,
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` bit(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (`id`),
    KEY `idx_agent_workspace_migration_status` (`status`, `id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体工作空间迁移任务';

  CREATE TABLE IF NOT EXISTS `afv_agent_workspace_migration_item` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `migration_id` bigint NOT NULL,
    `entry_id` bigint NOT NULL,
    `source_backend_type` varchar(32) NOT NULL,
    `source_storage_config_id` bigint DEFAULT NULL,
    `source_local_path` varchar(512) DEFAULT NULL,
    `source_content_ref` varchar(1024) DEFAULT NULL,
    `source_payload` longtext,
    `target_backend_type` varchar(32) NOT NULL,
    `target_storage_config_id` bigint DEFAULT NULL,
    `target_local_path` varchar(512) DEFAULT NULL,
    `target_content_ref` varchar(1024) DEFAULT NULL,
    `target_payload` longtext,
    `content_sha256` char(64) NOT NULL,
    `content_size` bigint NOT NULL DEFAULT 0,
    `status` varchar(32) NOT NULL DEFAULT 'copied',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` bit(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_workspace_migration_item` (`migration_id`, `entry_id`, `deleted`),
    KEY `idx_agent_workspace_migration_item_entry` (`entry_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体工作空间迁移明细';

  CREATE TABLE IF NOT EXISTS `afv_agent_mcp_server` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` bigint NOT NULL COMMENT '所属用户',
    `name` varchar(128) NOT NULL COMMENT '服务名称',
    `transport` varchar(32) NOT NULL COMMENT 'http/sse',
    `url` varchar(2048) NOT NULL COMMENT 'MCP 地址',
    `headers_json` text COMMENT '请求头 JSON',
    `query_params_json` text COMMENT '查询参数 JSON',
    `enabled_tools_json` text COMMENT '启用工具 JSON',
    `protocol_versions_json` text COMMENT '协议版本 JSON',
    `timeout_seconds` int NOT NULL DEFAULT 120,
    `initialization_timeout_seconds` int NOT NULL DEFAULT 30,
    `status` int NOT NULL DEFAULT 1 COMMENT '0 禁用 1 启用',
    `last_test_status` varchar(32) DEFAULT NULL,
    `last_test_message` varchar(1024) DEFAULT NULL,
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` bit(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (`id`),
    KEY `idx_agent_mcp_user_status` (`user_id`, `status`, `id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户自定义 MCP 服务';

  ALTER TABLE `afv_ai_model`
    ADD COLUMN `multimodal_input_types` json NULL COMMENT '支持的多模态输入类型：image/video/audio/file' AFTER `support_vision`,
    ADD COLUMN `multimodal_input_transports` json NULL COMMENT '各输入类型支持的传输方式：url/base64' AFTER `multimodal_input_types`;

  ALTER TABLE `afv_ai_model`
    MODIFY COLUMN `multimodal_input_types` json NOT NULL COMMENT '支持的多模态输入类型：image/video/audio/file',
    MODIFY COLUMN `multimodal_input_transports` json NOT NULL COMMENT '各输入类型支持的传输方式：url/base64';

  ALTER TABLE `afv_ai_model`
      ADD COLUMN `reasoning_effort_levels` json NULL COMMENT '思考等级列表，按能力从高到低排序'
          AFTER `support_reasoning`;

  ALTER TABLE `afv_ai_model`
      MODIFY COLUMN `reasoning_effort_levels` json NOT NULL COMMENT '思考等级列表，按能力从高到低排序';

  CREATE TABLE IF NOT EXISTS `afv_agent_state` (
      session_id VARCHAR(255) NOT NULL,
      state_key VARCHAR(255) NOT NULL,
      item_index INT NOT NULL DEFAULT 0,
      state_data LONGTEXT NOT NULL,
      created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
          ON UPDATE CURRENT_TIMESTAMP(3),
      PRIMARY KEY (session_id, state_key, item_index),
      KEY idx_agent_state_updated_at (updated_at)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

  ALTER TABLE afv_agent_conversation
      ADD agent_state_last_active_at DATETIME(3) NULL,
      ADD agent_state_expired_at DATETIME(3) NULL,
      ADD KEY idx_agent_conversation_state_retention (
          agent_state_expired_at,
          agent_state_last_active_at,
          id
      );

  CREATE TABLE IF NOT EXISTS `afv_agent_state_cleanup_policy` (
      id BIGINT NOT NULL,
      cleanup_interval_days INT NOT NULL DEFAULT 1,
      retention_days INT NOT NULL DEFAULT 30,
      next_cleanup_at DATETIME(3) NOT NULL,
      cleanup_lease_owner VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NULL,
      cleanup_lease_until DATETIME(3) NULL,
      last_cleanup_at DATETIME(3) NULL,
      create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
          ON UPDATE CURRENT_TIMESTAMP(3),
      PRIMARY KEY (id),
      CONSTRAINT chk_agent_state_cleanup_interval
          CHECK (cleanup_interval_days BETWEEN 1 AND 365),
      CONSTRAINT chk_agent_state_retention_days
          CHECK (retention_days BETWEEN 1 AND 3650)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

  ALTER TABLE `afv_ai_model`
    ADD COLUMN `comfyui_workflow_id` bigint DEFAULT NULL COMMENT '关联的 ComfyUI 工作流标识' AFTER `api_config_id`,
    ADD KEY `idx_ai_model_comfyui_workflow` (`comfyui_workflow_id`);

  END IF;
END//
DELIMITER ;
CALL agent_module_migrate();
DROP PROCEDURE IF EXISTS agent_module_migrate;

-- ============================================================================
-- 种子数据（幂等）：Agent 运行层所需的最小初始化数据
-- ============================================================================
-- AgentState 清理策略（保留期清理调度依赖；缺失会导致运行时报错）
INSERT INTO `afv_agent_state_cleanup_policy` (id, cleanup_interval_days, retention_days, next_cleanup_at)
SELECT 1, 1, 30, UTC_TIMESTAMP(3)
WHERE NOT EXISTS (SELECT 1 FROM `afv_agent_state_cleanup_policy` WHERE id = 1);

-- 系统配置：默认不允许公开注册
INSERT INTO `afv_system_config` (config_key, config_value, remark, deleted, create_time, update_time)
SELECT 'allow_register', 'false', '是否允许公开注册', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `afv_system_config` WHERE config_key = 'allow_register');
