-- 隐藏未启用的脚手架菜单（只改 visible，不删路由，旧书签仍能打开；可重复执行）。
-- 工作流程（BPM）：后端表结构未导入，13 个页面全部 501 报错；按 AGENTS 规定 BPM 模块不改动，只收起菜单。
-- AI 工作流 / 绘画 / 写作 / 音乐 / 思维导图：业务未使用，AI 工作流「新增」路由未注册是死按钮。
SET NAMES utf8mb4;
SET @sys_id = (SELECT id FROM system_menu WHERE path = 'sys' AND parent_id = (SELECT id FROM system_menu WHERE path = '/channel' AND parent_id = 0 AND deleted = b'0' LIMIT 1) AND deleted = b'0' LIMIT 1);
UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE deleted = b'0' AND visible = b'1' AND parent_id = @sys_id AND path = 'bpm';
SET @ai_id = (SELECT id FROM system_menu WHERE parent_id = @sys_id AND path = 'ai' AND deleted = b'0' LIMIT 1);
UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE deleted = b'0' AND visible = b'1' AND parent_id = @ai_id
  AND path IN ('workflow', 'image', 'write', 'music', 'mind-map');
