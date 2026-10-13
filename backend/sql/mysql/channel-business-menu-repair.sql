-- ============================================================================
-- 渠道业务菜单 / 字典「中文乱码」修复脚本（可重复执行，幂等）
--
-- 背景：
--   channel-business-menu.sql、channel-business-dict.sql、channel-business-init.sql
--   早期缺少 `SET NAMES utf8mb4;`，若使用非 utf8mb4 会话（如 mysql 客户端默认
--   latin1 / gbk）导入，中文会写成乱码。由于这些脚本用 WHERE NOT EXISTS 保证幂等，
--   直接重导不会覆盖已经乱码的旧行，因此需要先按「纯 ASCII 条件」删除渠道菜单、
--   角色关联与渠道字典，再重新导入。
--
-- 定位条件（不依赖已乱码的 name）：
--   * system_menu.path      = '/channel'
--   * system_menu.component LIKE 'channel/%'
--   * system_menu.permission LIKE 'channel:%'
--   * 以及上述菜单通过 parent_id 关联的全部子菜单（分组 / 页面 / 按钮）
--   * system_dict_type.type / system_dict_data.dict_type 以 'channel_' 开头
-- 以上前缀在基础数据 ruoyi-vue-pro.sql 中均不存在，因此不会误删系统其它菜单/字典。
--
-- 使用方式（务必在 backend/sql/mysql 目录下用 mysql 命令行执行，脚本内 SOURCE
-- 使用相对路径；同时用 --default-character-set=utf8mb4 保证会话编码）：
--   cd backend/sql/mysql
--   mysql -uroot -p --default-character-set=utf8mb4 sales_platform \
--     < channel-business-menu-repair.sql
--
-- 注意：删除菜单会同时删除 system_role_menu 中对应关联，重导后菜单 id 会变化，
--       需要到「系统管理 - 角色管理」重新给角色勾选渠道菜单权限。
-- ============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

-- ---------------------------------------------------------------------------
-- 1) 收集所有渠道菜单 id（根菜单 + 分组 + 页面 + 按钮）
--    使用递归 CTE：先取 ASCII 锚点，再沿 parent_id 向下补齐分组等子菜单
-- ---------------------------------------------------------------------------
DROP TABLE IF EXISTS channel_menu_repair_tmp;
CREATE TABLE channel_menu_repair_tmp (
  id bigint NOT NULL PRIMARY KEY
) ENGINE = InnoDB;

INSERT IGNORE INTO channel_menu_repair_tmp (id)
WITH RECURSIVE menu_tree (id) AS (
    SELECT id
    FROM system_menu
    WHERE deleted = b'0'
      AND (path = '/channel'
           OR component LIKE 'channel/%'
           OR permission LIKE 'channel:%')
    UNION
    SELECT m.id
    FROM system_menu m
    JOIN menu_tree mt ON m.parent_id = mt.id
    WHERE m.deleted = b'0'
)
SELECT id FROM menu_tree;

-- ---------------------------------------------------------------------------
-- 2) 删除渠道菜单的角色关联，再删除渠道菜单本身（硬删除，清掉乱码旧行）
-- ---------------------------------------------------------------------------
DELETE FROM system_role_menu
WHERE menu_id IN (SELECT id FROM channel_menu_repair_tmp);

DELETE FROM system_menu
WHERE id IN (SELECT id FROM channel_menu_repair_tmp);

-- ---------------------------------------------------------------------------
-- 3) 删除渠道字典数据与字典类型（dict_type / type 以 channel_ 开头）
--    注意 dict_type LIKE 'channel_%' 中 '_' 是通配符，这里用 LEFT 精确匹配前缀
-- ---------------------------------------------------------------------------
DELETE FROM system_dict_data
WHERE LEFT(dict_type, 8) = 'channel_';

DELETE FROM system_dict_type
WHERE LEFT(type, 8) = 'channel_';

-- ---------------------------------------------------------------------------
-- 4) 提醒规则：已有行的中文名称直接 UPDATE 纠正（按 ASCII 的 code 定位）
--    缺失的行稍后由 channel-business-init.sql 幂等补插
-- ---------------------------------------------------------------------------
UPDATE channel_reminder_rule SET name = '商机停滞提醒' WHERE code = 'stale_opportunity';
UPDATE channel_reminder_rule SET name = '方案反馈提醒' WHERE code = 'solution_feedback';
UPDATE channel_reminder_rule SET name = '报价反馈提醒' WHERE code = 'quote_feedback';
UPDATE channel_reminder_rule SET name = '本方合同催签' WHERE code = 'own_contract_unsigned';
UPDATE channel_reminder_rule SET name = '逾期回款提醒' WHERE code = 'overdue_receivable';
UPDATE channel_reminder_rule SET name = '变更确认提醒' WHERE code = 'unconfirmed_change';

DROP TABLE IF EXISTS channel_menu_repair_tmp;

COMMIT;

-- ---------------------------------------------------------------------------
-- 5) 重新导入菜单 / 按钮权限 / 字典 / 提醒规则（各文件自带事务与幂等判断）
--    若当前客户端不支持 SOURCE，请改为依次手动执行以下命令：
--      mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-menu.sql
--      mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-actions.sql
--      mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-dict.sql
--      mysql -uroot -p --default-character-set=utf8mb4 sales_platform < channel-business-init.sql
-- ---------------------------------------------------------------------------
SOURCE channel-business-menu.sql;
SOURCE channel-business-actions.sql;
SOURCE channel-business-dict.sql;
SOURCE channel-business-init.sql;
