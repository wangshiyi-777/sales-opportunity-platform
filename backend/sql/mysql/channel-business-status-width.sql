SET NAMES utf8mb4;
ALTER TABLE channel_change MODIFY COLUMN status varchar(32) NOT NULL DEFAULT 'draft'
  COMMENT '状态：draft、assessing、pending_confirmation、confirmed、rejected、implemented、cancelled';
