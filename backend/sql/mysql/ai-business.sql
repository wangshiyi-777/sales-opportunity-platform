-- ============================================================================
-- AI 模块基础表（sales-module-ai 全量 14 张表）
--
-- 背景：本项目基础库 channel-sales.sql 未包含 AI 模块建表；而「业务助手 / Agent」
-- 接入 渠道商机管理平台 AI 模块需要这些表。缺少任意一张，AI 相关页面会报「表结构未导入」。
-- 可重复执行（CREATE TABLE IF NOT EXISTS）。DDL 依据本项目 sales-module-ai 的 DO 重建。
--
-- 配置方式：启动后进入「系统管理 → AI 大模型 → API 密钥」新增密钥，
--          再在「模型配置」新增一个“对话”模型并设为默认，助手即走大模型；
--          未配置时助手自动回退到规则引擎。
-- ============================================================================
SET NAMES utf8mb4;

-- 1. AI API 密钥
CREATE TABLE IF NOT EXISTS `ai_api_key` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '名称',
  `api_key` varchar(1024) NOT NULL DEFAULT '' COMMENT '密钥',
  `platform` varchar(64) NOT NULL DEFAULT '' COMMENT '平台',
  `url` varchar(255) NULL DEFAULT NULL COMMENT '自定义 URL',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（0开启 1禁用）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI API 密钥表';

-- 2. AI 模型
CREATE TABLE IF NOT EXISTS `ai_model` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `key_id` bigint NULL DEFAULT NULL COMMENT 'API 密钥编号',
  `name` varchar(64) NOT NULL DEFAULT '' COMMENT '名称',
  `model` varchar(64) NOT NULL DEFAULT '' COMMENT '模型标识',
  `platform` varchar(64) NOT NULL DEFAULT '' COMMENT '平台',
  `type` tinyint NOT NULL DEFAULT 1 COMMENT '类型（1对话 2图像 3音频 4视频 5向量）',
  `sort` int NOT NULL DEFAULT 0 COMMENT '排序',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（0开启 1禁用）',
  `temperature` double NULL DEFAULT NULL COMMENT '温度参数',
  `max_tokens` int NULL DEFAULT NULL COMMENT '最大 token 数',
  `max_contexts` int NULL DEFAULT NULL COMMENT '最大上下文数',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_model_status_type` (`status`, `type`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 模型表';

-- 3. AI 对话会话
CREATE TABLE IF NOT EXISTS `ai_chat_conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `title` varchar(255) NOT NULL DEFAULT '' COMMENT '对话标题',
  `pinned` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否置顶',
  `pinned_time` datetime NULL DEFAULT NULL COMMENT '置顶时间',
  `role_id` bigint NULL DEFAULT NULL COMMENT '角色编号',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `system_message` text NULL COMMENT '角色设定',
  `temperature` double NULL DEFAULT NULL COMMENT '温度参数',
  `max_tokens` int NULL DEFAULT NULL COMMENT '最大 token 数',
  `max_contexts` int NULL DEFAULT NULL COMMENT '最大上下文数',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_conversation_user` (`user_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 对话会话表';

-- 4. AI 对话消息
CREATE TABLE IF NOT EXISTS `ai_chat_message` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `conversation_id` bigint NOT NULL COMMENT '对话编号',
  `reply_id` bigint NULL DEFAULT NULL COMMENT '回复消息编号',
  `type` varchar(32) NOT NULL COMMENT '消息类型',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `role_id` bigint NULL DEFAULT NULL COMMENT '角色编号',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `content` longtext NULL COMMENT '消息内容',
  `reasoning_content` longtext NULL COMMENT '推理内容',
  `use_context` bit(1) NULL DEFAULT NULL COMMENT '是否使用上下文',
  `segment_ids` varchar(500) NULL DEFAULT NULL COMMENT '引用知识库段落编号数组（逗号分隔）',
  `web_search_pages` json NULL COMMENT '联网搜索网页数组',
  `attachment_urls` varchar(500) NULL DEFAULT NULL COMMENT '附件 URL 数组（逗号分隔）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_message_conversation` (`conversation_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 对话消息表';

-- 5. AI 聊天角色
CREATE TABLE IF NOT EXISTS `ai_chat_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '角色名称',
  `avatar` varchar(512) NULL DEFAULT NULL COMMENT '角色头像',
  `category` varchar(255) NULL DEFAULT NULL COMMENT '角色分类',
  `description` varchar(1024) NULL DEFAULT NULL COMMENT '角色描述',
  `system_message` text NULL COMMENT '角色设定',
  `user_id` bigint NULL DEFAULT NULL COMMENT '用户编号',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `knowledge_ids` varchar(500) NULL DEFAULT NULL COMMENT '知识库编号数组（逗号分隔）',
  `tool_ids` varchar(500) NULL DEFAULT NULL COMMENT '工具编号数组（逗号分隔）',
  `mcp_client_names` varchar(500) NULL DEFAULT NULL COMMENT 'MCP 客户端名字数组（逗号分隔）',
  `public_status` bit(1) NULL DEFAULT NULL COMMENT '是否公开',
  `sort` int NULL DEFAULT NULL COMMENT '排序',
  `status` tinyint NULL DEFAULT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 聊天角色表';

-- 6. AI 绘画
CREATE TABLE IF NOT EXISTS `ai_image` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `prompt` text NULL COMMENT '提示词',
  `platform` varchar(64) NOT NULL COMMENT '平台',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `width` int NULL DEFAULT NULL COMMENT '宽度',
  `height` int NULL DEFAULT NULL COMMENT '高度',
  `status` tinyint NOT NULL COMMENT '状态',
  `finish_time` datetime NULL DEFAULT NULL COMMENT '完成时间',
  `error_message` varchar(255) NULL DEFAULT NULL COMMENT '错误信息',
  `pic_url` varchar(1024) NULL DEFAULT NULL COMMENT '图片 URL',
  `public_status` bit(1) NULL DEFAULT NULL COMMENT '是否公开',
  `options` json NULL COMMENT '绘制参数',
  `buttons` json NULL COMMENT 'Midjourney 按钮',
  `task_id` varchar(255) NULL DEFAULT NULL COMMENT '任务编号',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_image_user` (`user_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 绘画表';

-- 7. AI 知识库
CREATE TABLE IF NOT EXISTS `ai_knowledge` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '知识库名称',
  `description` varchar(1024) NULL DEFAULT NULL COMMENT '知识库描述',
  `embedding_model_id` bigint NULL DEFAULT NULL COMMENT '向量模型编号',
  `embedding_model` varchar(64) NULL DEFAULT NULL COMMENT '向量模型标识',
  `top_k` int NULL DEFAULT NULL COMMENT 'topK',
  `similarity_threshold` double NULL DEFAULT NULL COMMENT '相似度阈值',
  `status` tinyint NOT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 知识库表';

-- 8. AI 知识库文档
CREATE TABLE IF NOT EXISTS `ai_knowledge_document` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `knowledge_id` bigint NOT NULL COMMENT '知识库编号',
  `name` varchar(255) NOT NULL COMMENT '文档名称',
  `url` varchar(1024) NOT NULL COMMENT '文档 URL',
  `content` longtext NULL COMMENT '文档内容',
  `content_length` int NULL DEFAULT NULL COMMENT '文档长度',
  `tokens` int NULL DEFAULT NULL COMMENT 'token 数量',
  `segment_max_tokens` int NULL DEFAULT NULL COMMENT '分片最大 token 数',
  `retrieval_count` int NULL DEFAULT NULL COMMENT '检索次数',
  `status` tinyint NOT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_document_knowledge` (`knowledge_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 知识库文档表';

-- 9. AI 知识库段落
CREATE TABLE IF NOT EXISTS `ai_knowledge_segment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `knowledge_id` bigint NOT NULL COMMENT '知识库编号',
  `document_id` bigint NOT NULL COMMENT '文档编号',
  `content` longtext NOT NULL COMMENT '段落内容',
  `content_length` int NOT NULL COMMENT '段落长度',
  `vector_id` varchar(255) NULL DEFAULT NULL COMMENT '向量编号',
  `tokens` int NULL DEFAULT NULL COMMENT 'token 数量',
  `retrieval_count` int NULL DEFAULT NULL COMMENT '检索次数',
  `status` tinyint NOT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_segment_knowledge` (`knowledge_id`),
  KEY `idx_segment_document` (`document_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 知识库段落表';

-- 10. AI 思维导图
CREATE TABLE IF NOT EXISTS `ai_mind_map` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `platform` varchar(64) NOT NULL COMMENT '平台',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `prompt` text NULL COMMENT '提示词',
  `generated_content` longtext NULL COMMENT '生成内容',
  `error_message` varchar(255) NULL DEFAULT NULL COMMENT '错误信息',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_mindmap_user` (`user_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 思维导图表';

-- 11. AI 音乐
CREATE TABLE IF NOT EXISTS `ai_music` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `title` varchar(255) NULL DEFAULT NULL COMMENT '音乐标题',
  `lyric` text NULL COMMENT '歌词',
  `image_url` varchar(1024) NULL DEFAULT NULL COMMENT '封面 URL',
  `audio_url` varchar(1024) NULL DEFAULT NULL COMMENT '音频 URL',
  `video_url` varchar(1024) NULL DEFAULT NULL COMMENT '视频 URL',
  `status` tinyint NOT NULL COMMENT '状态',
  `generate_mode` tinyint NULL DEFAULT NULL COMMENT '生成模式',
  `description` text NULL COMMENT '描述',
  `platform` varchar(64) NULL DEFAULT NULL COMMENT '平台',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `tags` json NULL COMMENT '标签数组',
  `duration` double NULL DEFAULT NULL COMMENT '时长',
  `public_status` bit(1) NULL DEFAULT NULL COMMENT '是否公开',
  `task_id` varchar(255) NULL DEFAULT NULL COMMENT '任务编号',
  `error_message` varchar(255) NULL DEFAULT NULL COMMENT '错误信息',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_music_user` (`user_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 音乐表';

-- 12. AI 工具
CREATE TABLE IF NOT EXISTS `ai_tool` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '工具名称',
  `description` varchar(1024) NULL DEFAULT NULL COMMENT '工具描述',
  `status` tinyint NOT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 工具表';

-- 13. AI 工作流
CREATE TABLE IF NOT EXISTS `ai_workflow` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` varchar(255) NOT NULL DEFAULT '' COMMENT '工作流名称',
  `code` varchar(255) NOT NULL DEFAULT '' COMMENT '工作流标识',
  `graph` longtext NULL COMMENT '工作流图',
  `remark` varchar(1024) NULL DEFAULT NULL COMMENT '备注',
  `status` tinyint NOT NULL COMMENT '状态',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 工作流表';

-- 14. AI 写作
CREATE TABLE IF NOT EXISTS `ai_write` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `type` tinyint NOT NULL COMMENT '写作类型',
  `platform` varchar(64) NULL DEFAULT NULL COMMENT '平台',
  `model_id` bigint NULL DEFAULT NULL COMMENT '模型编号',
  `model` varchar(64) NULL DEFAULT NULL COMMENT '模型标识',
  `prompt` text NULL COMMENT '提示词',
  `generated_content` longtext NULL COMMENT '生成内容',
  `original_content` longtext NULL COMMENT '原文内容',
  `length` tinyint NULL DEFAULT NULL COMMENT '长度',
  `format` tinyint NULL DEFAULT NULL COMMENT '格式',
  `tone` tinyint NULL DEFAULT NULL COMMENT '语气',
  `language` tinyint NULL DEFAULT NULL COMMENT '语言',
  `error_message` varchar(255) NULL DEFAULT NULL COMMENT '错误信息',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_write_user` (`user_id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 写作表';

-- ============================================================================
-- 修正：LongListTypeHandler / StringListTypeHandler 对应的是 varchar（逗号分隔），
-- 不是 json。若早期版本把这些列建成了 json，插入空列表会报
-- "Invalid JSON text: The document is empty"，这里统一 MODIFY 回 varchar。
-- 可重复执行（MODIFY 到相同类型为空操作）。
-- ============================================================================
ALTER TABLE `ai_chat_message` MODIFY COLUMN `segment_ids` varchar(500) NULL DEFAULT NULL COMMENT '引用知识库段落编号数组（逗号分隔）';
ALTER TABLE `ai_chat_message` MODIFY COLUMN `attachment_urls` varchar(500) NULL DEFAULT NULL COMMENT '附件 URL 数组（逗号分隔）';
ALTER TABLE `ai_chat_role` MODIFY COLUMN `knowledge_ids` varchar(500) NULL DEFAULT NULL COMMENT '知识库编号数组（逗号分隔）';
ALTER TABLE `ai_chat_role` MODIFY COLUMN `tool_ids` varchar(500) NULL DEFAULT NULL COMMENT '工具编号数组（逗号分隔）';
ALTER TABLE `ai_chat_role` MODIFY COLUMN `mcp_client_names` varchar(500) NULL DEFAULT NULL COMMENT 'MCP 客户端名字数组（逗号分隔）';
