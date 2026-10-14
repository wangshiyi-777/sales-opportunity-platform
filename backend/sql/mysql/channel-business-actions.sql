SET NAMES utf8mb4;
START TRANSACTION;
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机创建', 'channel:opportunity:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机编辑', 'channel:opportunity:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机删除草稿', 'channel:opportunity:delete', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机阶段迁移', 'channel:opportunity:change-stage', 3, 13, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:change-stage');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '跟进创建', 'channel:follow-up:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/followup/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:follow-up:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '跟进编辑', 'channel:follow-up:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/followup/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:follow-up:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '跟进删除草稿', 'channel:follow-up:delete', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/followup/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:follow-up:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '需求创建', 'channel:requirement:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/requirement/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:requirement:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '需求编辑', 'channel:requirement:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/requirement/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:requirement:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '需求删除草稿', 'channel:requirement:delete', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/requirement/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:requirement:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '需求确认', 'channel:requirement:confirm', 3, 13, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/requirement/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:requirement:confirm');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '方案创建', 'channel:solution-version:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/solutionversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:solution-version:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '方案编辑', 'channel:solution-version:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/solutionversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:solution-version:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '方案状态迁移', 'channel:solution-version:change-status', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/solutionversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:solution-version:change-status');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '报价创建', 'channel:quote-version:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/quoteversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:quote-version:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '报价编辑', 'channel:quote-version:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/quoteversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:quote-version:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '报价状态迁移', 'channel:quote-version:change-status', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/quoteversion/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:quote-version:change-status');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同创建', 'channel:contract:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contract/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同编辑', 'channel:contract:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contract/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同删除草稿', 'channel:contract:delete', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contract/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同状态迁移', 'channel:contract:change-status', 3, 13, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contract/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract:change-status');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同合同关联', 'channel:contract:relate', 3, 14, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contract/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract:relate');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '应收计划创建', 'channel:receivable-plan:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receivableplan/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receivable-plan:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '应收计划编辑', 'channel:receivable-plan:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receivableplan/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receivable-plan:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '应收计划取消', 'channel:receivable-plan:cancel', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receivableplan/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receivable-plan:cancel');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '到账创建', 'channel:receipt:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receipt/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '到账编辑', 'channel:receipt:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receipt/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '到账确认', 'channel:receipt:confirm', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receipt/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt:confirm');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '到账作废', 'channel:receipt:void', 3, 13, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receipt/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt:void');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '核销核销', 'channel:receipt-allocation:allocate', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receiptallocation/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt-allocation:allocate');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '核销冲销', 'channel:receipt-allocation:reverse', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/receiptallocation/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:receipt-allocation:reverse');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '项目create', 'channel:project:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/project/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:project:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '项目update', 'channel:project:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/project/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:project:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '项目change-status', 'channel:project:change-status', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/project/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:project:change-status');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '变更create', 'channel:change:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/change/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:change:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '变更update', 'channel:change:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/change/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:change:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '变更change-status', 'channel:change:change-status', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/change/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:change:change-status');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '验收create', 'channel:acceptance:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/acceptance/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:acceptance:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '验收confirm', 'channel:acceptance:confirm', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/acceptance/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:acceptance:confirm');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同调整create', 'channel:contract-adjustment:create', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contractadjustment/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract-adjustment:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同调整update', 'channel:contract-adjustment:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contractadjustment/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract-adjustment:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合同调整confirm', 'channel:contract-adjustment:confirm', 3, 12, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/contractadjustment/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:contract-adjustment:confirm');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '内部待办scan', 'channel:task:scan', 3, 10, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/task/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:task:scan');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '内部待办update', 'channel:task:update', 3, 11, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/task/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:task:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机协作授权', 'channel:opportunity:share', 3, 15, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:share');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '商机参与方关联', 'channel:opportunity:relate', 3, 16, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:opportunity:relate');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '业务助手查询', 'channel:assistant:query', 3, 20, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/opportunity/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:assistant:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '外部消息审批', 'channel:notification-draft:approve', 3, 6, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/notificationdraft/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:notification-draft:approve');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '外部消息登记发送', 'channel:notification-draft:send', 3, 7, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component='channel/notificationdraft/index' AND parent.deleted=b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission='channel:notification-draft:send');
COMMIT;
