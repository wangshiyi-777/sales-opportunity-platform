-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-14）
--   界面优化方案：侧栏收敛。
--   侧栏顶层只保留「渠道经营」「研发空间」两个空间；
--   yudao 自带的四个模块（系统管理 1 / 基础设施 2 / 工作流程 1185 / AI 大模型 2758）
--   不再占顶层，统一收进「渠道经营 › 系统」；管理员从这里进（方案里的「设置 → 系统」）。
--
-- 为什么用「改挂父目录 + 相对路径」，而不是「visible=0」或「删 system_role_menu」：
--   * 超管绕过角色菜单：PermissionServiceImpl.getRoleMenuListByRoleId() 里，
--     只要角色是 super_admin 就直接返回全部菜单，删 system_role_menu 对超管无效。
--   * visible=b'0' 只让侧栏不渲染（web-admin routerHelper.ts: hidden = !visible），
--     路由仍然注册、可直达 URL；但它也因此无法作为一个「能点的入口」。
--   * 所以「从顶层收起来 + 留一个能点的入口」只能靠改 parent_id（+ 把 path 改成相对）。
--
-- 副作用（详见交付说明，执行前务必确认）：
--   * 四个模块的 URL 会变：
--       /system  -> /channel/sys/system
--       /infra   -> /channel/sys/infra
--       /bpm     -> /channel/sys/bpm
--       /ai      -> /channel/sys/ai
--   * 两处前端硬编码返回会失配（需另行改代码，本脚本不含）：
--       web-admin/src/views/infra/codegen/EditTable.vue:79        push('/infra/codegen')
--       web-admin/src/views/bpm/form/editor/index.vue:141         push('/bpm/manager/form')
--   * 菜单在登录时缓存（web-admin/src/store/modules/user.ts:70 → wsCache ROLE_ROUTERS），
--     执行后需要重新登录才能看到菜单变化。
--
-- 幂等：可重复执行。
-- 回滚：见文末。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新建目录「系统」，挂在「渠道经营」6735 下，排在「设置」6994 之后
--    （方案原文是「设置 → 系统」；但「设置」6994 本身是带组件的叶子页，
--      给它挂子节点会被前端当成目录、组件被忽略，见 20261110 脚本的说明。
--      所以这里把「系统」放在它旁边，作为同级入口。）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (7004, '系统', '', 1, 7, 6735, 'sys', 'ep:tools', NULL, NULL,
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  sort = VALUES(sort), type = 1, status = 0, visible = b'1', deleted = b'0';

-- ---------------------------------------------------------------------------
-- 2. 四个自带模块从顶层挪到「系统」下，并把 path 改成相对路径
--    （前端菜单地址 = pathResolve(父路径, 子 path)；若子 path 仍以 '/' 开头，
--      拼出来会是 /channel/sys/system 而真实路由在 /system，点击会 404，
--      所以必须改成相对：system / infra / bpm / ai。）
-- ---------------------------------------------------------------------------
UPDATE system_menu SET parent_id = 7004, path = 'system', sort = 1, type = 1, status = 0, visible = b'1'
WHERE id = 1;
UPDATE system_menu SET parent_id = 7004, path = 'infra',  sort = 2, type = 1, status = 0, visible = b'1'
WHERE id = 2;
UPDATE system_menu SET parent_id = 7004, path = 'bpm',    sort = 3, type = 1, status = 0, visible = b'1'
WHERE id = 1185;
UPDATE system_menu SET parent_id = 7004, path = 'ai',     sort = 4, type = 1, status = 0, visible = b'1'
WHERE id = 2758;

-- ---------------------------------------------------------------------------
-- 3. 备选方案：如果只想「原地隐藏、不要入口」（超管靠 URL 直达 /system/user）
--    就用下面这一条，代替第 1、2 节（与第 1、2 节二选一，不要同时执行）。
--    好处：零副作用、一条语句、完全可逆；代价：侧栏没有入口。
-- ---------------------------------------------------------------------------
-- UPDATE system_menu SET visible = b'0'
-- WHERE parent_id = 0 AND deleted = b'0' AND path IN ('/system', '/infra', '/bpm', '/ai');

-- ---------------------------------------------------------------------------
-- 4. 校验（可选）
-- ---------------------------------------------------------------------------
-- SELECT id, name, parent_id, path, visible, status FROM system_menu
-- WHERE id IN (1, 2, 1185, 2758, 7004) ORDER BY id;
--
-- -- 「系统」入口对普通角色是否可见：下面查出来为空，说明没有非超管角色被授予这些菜单
-- SELECT DISTINCT rm.role_id, r.name, r.code
-- FROM system_role_menu rm JOIN system_role r ON r.id = rm.role_id
-- WHERE rm.deleted = b'0' AND rm.menu_id IN (1, 2, 1185, 2758, 7004);

-- ============================================================================
-- 回滚 SQL（复制出来单独执行）
-- ----------------------------------------------------------------------------
-- -- 四个模块回顶层，恢复原来的绝对路径与排序
-- UPDATE system_menu SET parent_id = 0, path = '/system', sort = 10  WHERE id = 1;
-- UPDATE system_menu SET parent_id = 0, path = '/infra',  sort = 20  WHERE id = 2;
-- UPDATE system_menu SET parent_id = 0, path = '/bpm',    sort = 50  WHERE id = 1185;
-- UPDATE system_menu SET parent_id = 0, path = '/ai',     sort = 400 WHERE id = 2758;
-- -- 删掉「系统」目录（逻辑删除，便于本脚本重复执行时重新插入）
-- UPDATE system_menu SET deleted = b'1' WHERE id = 7004;
-- -- 若第 3 节用的是 visible=0 备选方案，则改回：
-- -- UPDATE system_menu SET visible = b'1'
-- -- WHERE parent_id = 0 AND deleted = b'0' AND path IN ('/system', '/infra', '/bpm', '/ai');
-- ============================================================================
