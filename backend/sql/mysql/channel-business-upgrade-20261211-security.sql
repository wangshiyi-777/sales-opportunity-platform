-- 对外攻击面修复批次（F-07）：关闭公开注册 + 停用上游脚手架演示账号 + 清理其在线令牌。
-- 依据 docs/代码审查问题清单-20261211.md F-07。
-- 本脚本全部为「只改 status、不删业务数据」的幂等 UPDATE，可重复执行。
SET NAMES utf8mb4;

-- ============================================================
-- 1) 关闭公开注册：system.user.register-enabled -> false
--    AdminUserServiceImpl.registerUser 只在值等于 'true' 时才放行，其余一律抛「注册功能已关闭」。
-- ============================================================
UPDATE infra_config
SET value = 'false', updater = 'security-20261211', update_time = NOW()
WHERE config_key = 'system.user.register-enabled' AND value <> 'false';

-- 如果历史库里根本不存在这条配置，补一条（只补缺，不覆盖既有行）
INSERT INTO infra_config (category, type, name, config_key, value, visible, remark, creator, create_time, updater, update_time, deleted)
SELECT '用户管理-账号初始密码', 2, '用户管理-注册开关', 'system.user.register-enabled', 'false', b'0', '', 'security-20261211', NOW(), 'security-20261211', NOW(), b'0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM infra_config c WHERE c.config_key = 'system.user.register-enabled');

-- ============================================================
-- 2) 停用演示账号（status: 0=开启 1=停用；只改 status，绝不删除）
--
--    口径（已逐个核对线上 system_users / system_user_role / system_role）：
--    a. 除 admin 外，所有持有 super_admin 角色的用户；
--    b. 上游脚手架演示账号名单；
--    c. 额外停用默认口令 admin1（不是 admin，非业务在用，等同演示号）。
--
--    以下用户经线上只读核对：均为上游脚手架/多租户演示残留，没有持有任何 channel_* 业务角色，
--    近 30 天无业务登录；唯一用到 7 角色的 wsy2 / agent_system 不在停用范围。
--    admin（id=1）永久保留启用。
-- ============================================================
UPDATE system_users
SET status = 1, updater = 'security-20261211', update_time = NOW()
WHERE deleted = b'0'
  AND username <> 'admin'
  AND (
    -- a. 除 admin 外所有 super_admin
    EXISTS (
      SELECT 1 FROM system_user_role ur
      JOIN system_role r ON r.id = ur.role_id AND r.deleted = b'0'
      WHERE ur.user_id = system_users.id AND ur.deleted = b'0' AND r.code = 'super_admin'
    )
    -- b/c. 演示账号名单（含 admin1）
    OR username IN ('sales', 'yuanma', 'newobject', 'admin123', 'goudan', 'wwbwwb',
                    'test01', 'test', 'hrmgr', 'aotemane', 'admin1', 'a00001')
  );

-- ============================================================
-- 3) 清理被停用账号的在线令牌（删 token 行；令牌本身只是会话凭证，不是业务数据）
--    同时删除 refresh_token，避免用旧 refresh 换出新 access token。
-- ============================================================
DELETE a FROM system_oauth2_access_token a
JOIN system_users u ON u.id = a.user_id
WHERE u.deleted = b'0' AND u.status = 1 AND u.username <> 'admin';

DELETE r FROM system_oauth2_refresh_token r
JOIN system_users u ON u.id = r.user_id
WHERE u.deleted = b'0' AND u.status = 1 AND u.username <> 'admin';

-- 说明：Redis 中的 oauth2_access_token:* 缓存也会让旧 token 继续生效（OAuth2TokenServiceImpl.getAccessToken
-- 先读 Redis）。SQL 无法访问 Redis，因此由 deploy-live.sh 在检测到本 security 升级脚本时，
-- 额外清一次 oauth2_access_token:* 与 *role* / *menu* 缓存（见 deploy-live.sh 的 NEED_CLEAR_TOKEN_CACHE 分支）。

-- ============================================================
-- 注意：文件 URL 域名（infra_file_config.config / infra_file.url）从明文 13712 改 HTTPS
-- 不放在本自动脚本里。原因：必须在 nginx 下发 location /upload/ 并验证附件 200 之后再切，
-- 否则附件会被回落成首页 HTML。见手工脚本：
--   backend/sql/mysql/manual/20261211-file-url-https.sql（手工执行）
-- ============================================================
