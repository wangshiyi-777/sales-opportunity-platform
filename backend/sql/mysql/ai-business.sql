-- ============================================================================
-- AI 模块基础表（ai_api_key、ai_model）
--
-- 背景：本项目基础库 ruoyi-vue-pro.sql 未包含 AI 模块建表；而「业务助手」接入
-- Yudao AI 模块需要 ai_model / ai_api_key 来配置并读取默认对话模型。
-- 可重复执行（IF NOT EXISTS）。
--
-- 配置方式：启动后进入「系统管理 → AI 大模型 → API 密钥」新增密钥，
--          再在「模型配置」新增一个“对话”模型并设为默认，助手即走大模型；
--          未配置时助手自动回退到规则引擎。
-- ============================================================================
SET NAMES utf8mb4;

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
