SET NAMES utf8mb4;
START TRANSACTION;
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '渠道经营', 1, 5, 0, '/channel', 'ep:briefcase', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=0 AND path='/channel');
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '经营看板', '', 2, 0, @channel_root_id,
    'dashboard', 'ep:data-analysis', 'channel/dashboard/index', 0, 'ChannelDashboard' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/dashboard/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/dashboard/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '经营看板查询', 'channel:dashboard:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:dashboard:query');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '参与方', 1, 1, @channel_root_id, 'party', 'ep:user', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='party');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='party' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '参与主体（个人或组织）管理', '', 2, 0, @channel_parent_id,
    'party', '', 'channel/party/index', 0, 'ChannelParty' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/party/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/party/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '参与主体（个人或组织）查询', 'channel:party:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '参与主体（个人或组织）创建', 'channel:party:create', 3, 2, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '参与主体（个人或组织）更新', 'channel:party:update', 3, 3, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '参与主体（个人或组织）删除', 'channel:party:delete', 3, 4, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '参与主体（个人或组织）导出', 'channel:party:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '主体联系人管理', '', 2, 0, @channel_parent_id,
    'party-contact', '', 'channel/partycontact/index', 0, 'ChannelPartyContact' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/partycontact/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/partycontact/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '主体联系人查询', 'channel:party-contact:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-contact:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '主体联系人创建', 'channel:party-contact:create', 3, 2, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-contact:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '主体联系人更新', 'channel:party-contact:update', 3, 3, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-contact:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '主体联系人删除', 'channel:party-contact:delete', 3, 4, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-contact:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '主体联系人导出', 'channel:party-contact:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-contact:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '商机管理', 1, 2, @channel_root_id, 'opportunity', 'ep:opportunity', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='opportunity');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='opportunity' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '业务时间线与关键状态事件管理', '', 2, 0, @channel_parent_id,
    'event', '', 'channel/event/index', 0, 0, 'ChannelEvent' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/event/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/event/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '业务时间线与关键状态事件查询', 'channel:event:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:event:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '业务时间线与关键状态事件导出', 'channel:event:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:event:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '商机跟进记录管理', '', 2, 0, @channel_parent_id,
    'follow-up', '', 'channel/followup/index', 0, 'ChannelFollowUp' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/followup/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/followup/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机跟进记录查询', 'channel:follow-up:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:follow-up:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机跟进记录导出', 'channel:follow-up:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:follow-up:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '渠道商机管理', '', 2, 0, @channel_parent_id,
    'opportunity', '', 'channel/opportunity/index', 0, 'ChannelOpportunity' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/opportunity/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/opportunity/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '渠道商机查询', 'channel:opportunity:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '渠道商机导出', 'channel:opportunity:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '商机协作成员授权管理', '', 2, 0, @channel_parent_id,
    'opportunity-member', '', 'channel/opportunitymember/index', 0, 0, 'ChannelOpportunityMember' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/opportunitymember/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/opportunitymember/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机协作成员授权查询', 'channel:opportunity-member:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity-member:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机协作成员授权导出', 'channel:opportunity-member:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity-member:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '商机参与方与角色管理', '', 2, 0, @channel_parent_id,
    'opportunity-party', '', 'channel/opportunityparty/index', 0, 0, 'ChannelOpportunityParty' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/opportunityparty/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/opportunityparty/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机参与方与角色查询', 'channel:opportunity-party:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity-party:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '商机参与方与角色导出', 'channel:opportunity-party:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity-party:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '需求与待确认问题管理', '', 2, 0, @channel_parent_id,
    'requirement', '', 'channel/requirement/index', 0, 'ChannelRequirement' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/requirement/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/requirement/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '需求与待确认问题查询', 'channel:requirement:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:requirement:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '需求与待确认问题导出', 'channel:requirement:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:requirement:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '方案报价', 1, 3, @channel_root_id, 'proposal', 'ep:document', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='proposal');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='proposal' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '分层报价明细快照管理', '', 2, 0, @channel_parent_id,
    'quote-item', '', 'channel/quoteitem/index', 0, 0, 'ChannelQuoteItem' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/quoteitem/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/quoteitem/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '分层报价明细快照查询', 'channel:quote-item:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:quote-item:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '分层报价明细快照导出', 'channel:quote-item:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:quote-item:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '分层报价版本管理', '', 2, 0, @channel_parent_id,
    'quote-version', '', 'channel/quoteversion/index', 0, 'ChannelQuoteVersion' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/quoteversion/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/quoteversion/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '分层报价版本查询', 'channel:quote-version:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:quote-version:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '分层报价版本导出', 'channel:quote-version:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:quote-version:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '版本化功能清单明细管理', '', 2, 0, @channel_parent_id,
    'solution-item', '', 'channel/solutionitem/index', 0, 0, 'ChannelSolutionItem' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/solutionitem/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/solutionitem/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '版本化功能清单明细查询', 'channel:solution-item:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:solution-item:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '版本化功能清单明细导出', 'channel:solution-item:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:solution-item:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '方案及功能清单版本管理', '', 2, 0, @channel_parent_id,
    'solution-version', '', 'channel/solutionversion/index', 0, 'ChannelSolutionVersion' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/solutionversion/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/solutionversion/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '方案及功能清单版本查询', 'channel:solution-version:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:solution-version:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '方案及功能清单版本导出', 'channel:solution-version:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:solution-version:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '合同管理', 1, 4, @channel_root_id, 'contract', 'ep:tickets', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='contract');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='contract' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '上游与本方合同管理', '', 2, 0, @channel_parent_id,
    'contract', '', 'channel/contract/index', 0, 'ChannelContract' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/contract/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/contract/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '上游与本方合同查询', 'channel:contract:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '上游与本方合同导出', 'channel:contract:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '合同金额调整确认记录管理', '', 2, 0, @channel_parent_id,
    'contract-adjustment', '', 'channel/contractadjustment/index', 0, 'ChannelContractAdjustment' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/contractadjustment/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/contractadjustment/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '合同金额调整确认记录查询', 'channel:contract-adjustment:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-adjustment:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '合同金额调整确认记录导出', 'channel:contract-adjustment:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-adjustment:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '合同参与主体管理', '', 2, 0, @channel_parent_id,
    'contract-party', '', 'channel/contractparty/index', 0, 0, 'ChannelContractParty' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/contractparty/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/contractparty/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '合同参与主体查询', 'channel:contract-party:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-party:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '合同参与主体导出', 'channel:contract-party:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-party:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '上游合同与本方合同对应关系管理', '', 2, 0, @channel_parent_id,
    'contract-relation', '', 'channel/contractrelation/index', 0, 0, 'ChannelContractRelation' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/contractrelation/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/contractrelation/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '上游合同与本方合同对应关系查询', 'channel:contract-relation:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-relation:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '上游合同与本方合同对应关系导出', 'channel:contract-relation:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:contract-relation:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '交付变更', 1, 5, @channel_root_id, 'delivery', 'ep:box', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='delivery');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='delivery' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '项目验收记录管理', '', 2, 0, @channel_parent_id,
    'acceptance', '', 'channel/acceptance/index', 0, 'ChannelAcceptance' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/acceptance/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/acceptance/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目验收记录查询', 'channel:acceptance:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:acceptance:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目验收记录导出', 'channel:acceptance:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:acceptance:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '项目需求变更单管理', '', 2, 0, @channel_parent_id,
    'change', '', 'channel/change/index', 0, 'ChannelChange' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/change/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/change/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目需求变更单查询', 'channel:change:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:change:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目需求变更单导出', 'channel:change:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:change:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '项目变更明细管理', '', 2, 0, @channel_parent_id,
    'change-item', '', 'channel/changeitem/index', 0, 0, 'ChannelChangeItem' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/changeitem/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/changeitem/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目变更明细查询', 'channel:change-item:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:change-item:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '项目变更明细导出', 'channel:change-item:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:change-item:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '交付项目管理', '', 2, 0, @channel_parent_id,
    'project', '', 'channel/project/index', 0, 'ChannelProject' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/project/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/project/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '交付项目查询', 'channel:project:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:project:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '交付项目导出', 'channel:project:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:project:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '已确认交付范围快照管理', '', 2, 0, @channel_parent_id,
    'project-scope', '', 'channel/projectscope/index', 0, 0, 'ChannelProjectScope' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/projectscope/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/projectscope/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '已确认交付范围快照查询', 'channel:project-scope:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:project-scope:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '已确认交付范围快照导出', 'channel:project-scope:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:project-scope:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '应收回款', 1, 6, @channel_root_id, 'finance', 'ep:money', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='finance');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='finance' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '实际到账流水管理', '', 2, 0, @channel_parent_id,
    'receipt', '', 'channel/receipt/index', 0, 'ChannelReceipt' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/receipt/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/receipt/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '实际到账流水查询', 'channel:receipt:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receipt:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '实际到账流水导出', 'channel:receipt:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receipt:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '到账与应收计划核销管理', '', 2, 0, @channel_parent_id,
    'receipt-allocation', '', 'channel/receiptallocation/index', 0, 'ChannelReceiptAllocation' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/receiptallocation/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/receiptallocation/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '到账与应收计划核销查询', 'channel:receipt-allocation:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receipt-allocation:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '到账与应收计划核销导出', 'channel:receipt-allocation:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receipt-allocation:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '本方合同应收计划管理', '', 2, 0, @channel_parent_id,
    'receivable-plan', '', 'channel/receivableplan/index', 0, 'ChannelReceivablePlan' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/receivableplan/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/receivableplan/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '本方合同应收计划查询', 'channel:receivable-plan:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receivable-plan:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '本方合同应收计划导出', 'channel:receivable-plan:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:receivable-plan:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '提醒待办', 1, 7, @channel_root_id, 'reminder', 'ep:bell', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='reminder');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='reminder' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT '待人工确认的外部消息管理', '', 2, 0, @channel_parent_id,
    'notification-draft', '', 'channel/notificationdraft/index', 0, 1, 'ChannelNotificationDraft' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/notificationdraft/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/notificationdraft/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '待人工确认的外部消息查询', 'channel:notification-draft:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:notification-draft:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '待人工确认的外部消息创建', 'channel:notification-draft:create', 3, 2, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:notification-draft:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '待人工确认的外部消息修改', 'channel:notification-draft:update', 3, 3, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:notification-draft:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '待人工确认的外部消息导出', 'channel:notification-draft:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:notification-draft:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '租户业务提醒规则管理', '', 2, 0, @channel_parent_id,
    'reminder-rule', '', 'channel/reminderrule/index', 0, 'ChannelReminderRule' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/reminderrule/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/reminderrule/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '租户业务提醒规则查询', 'channel:reminder-rule:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:reminder-rule:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '租户业务提醒规则创建', 'channel:reminder-rule:create', 3, 2, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:reminder-rule:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '租户业务提醒规则更新', 'channel:reminder-rule:update', 3, 3, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:reminder-rule:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '租户业务提醒规则删除', 'channel:reminder-rule:delete', 3, 4, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:reminder-rule:delete');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '租户业务提醒规则导出', 'channel:reminder-rule:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:reminder-rule:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, component_name) SELECT '内部跟进与催办待办管理', '', 2, 0, @channel_parent_id,
    'task', '', 'channel/task/index', 0, 'ChannelTask' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/task/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/task/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '内部跟进与催办待办查询', 'channel:task:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:task:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT '内部跟进与催办待办导出', 'channel:task:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:task:export');

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status) SELECT '业务助手', 1, 8, @channel_root_id, 'assistant', 'ep:chat-dot-round', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='assistant');
SET @channel_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='assistant' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT 'AI业务运行与人工采纳管理', '', 2, 0, @channel_parent_id,
    'ai-run', '', 'channel/airun/index', 0, 0, 'ChannelAiRun' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/airun/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/airun/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT 'AI业务运行与人工采纳查询', 'channel:ai-run:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:ai-run:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT 'AI业务运行与人工采纳导出', 'channel:ai-run:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:ai-run:export');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status, visible, component_name) SELECT 'AI受限工具调用及确认留痕管理', '', 2, 0, @channel_parent_id,
    'ai-tool-call', '', 'channel/aitoolcall/index', 0, 0, 'ChannelAiToolCall' WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/aitoolcall/index');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/aitoolcall/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT 'AI受限工具调用及确认留痕查询', 'channel:ai-tool-call:query', 3, 1, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:ai-tool-call:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id,
    path, icon, component, status) SELECT 'AI受限工具调用及确认留痕导出', 'channel:ai-tool-call:export', 3, 5, @parentId,
    '', '', '', 0 WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:ai-tool-call:export');

COMMIT;
