-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-12）
--   深度分析的「疑点」写库失败：Data too long for column 'title'
--   模型产出的疑点标题很长（500+ 字），varchar(500) 装不下，整轮推进抛异常卡住。
--   这里把标题与依据放宽到 varchar(1000)；代码侧同时按 800 截断留余量。
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

ALTER TABLE channel_dev_repo_concern
  MODIFY COLUMN title varchar(1000) NOT NULL COMMENT '疑点标题',
  MODIFY COLUMN evidence varchar(1000) NULL COMMENT '依据（文件:行）';
