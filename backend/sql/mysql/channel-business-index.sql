-- 渠道经营平台：高频逻辑外键索引补充
-- 说明：本脚本可重复执行（通过 information_schema.statistics 判断索引是否已存在）。
-- MySQL 不支持 CREATE INDEX IF NOT EXISTS，故使用存储过程做幂等判断。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS add_channel_index;
DELIMITER $$
CREATE PROCEDURE add_channel_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_columns VARCHAR(255))
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = p_table AND index_name = p_index) THEN
        SET @ddl = CONCAT('CREATE INDEX ', p_index, ' ON ', p_table, ' (', p_columns, ')');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

-- 应收计划按验收记录回填到期日
CALL add_channel_index('channel_receivable_plan', 'idx_receivable_acceptance', 'acceptance_id');
-- 提醒规则被引用校验与风险扫描
CALL add_channel_index('channel_task', 'idx_task_rule', 'rule_id');
-- 应收/到账催办任务按目标资源定位
CALL add_channel_index('channel_task', 'idx_task_target', 'tenant_id, target_type, target_id, status');
-- 上游合同被本方合同关联的反向查询
CALL add_channel_index('channel_contract_relation', 'idx_contract_relation_upstream', 'tenant_id, upstream_contract_id');
-- 外部消息草稿按来源待办定位
CALL add_channel_index('channel_notification_draft', 'idx_notification_task', 'tenant_id, task_id');
-- 合同参与方按主体反向查询
CALL add_channel_index('channel_contract_party', 'idx_contract_party_party', 'tenant_id, deleted, party_id');
-- 合同金额调整按来源变更定位
CALL add_channel_index('channel_contract_adjustment', 'idx_contract_adjustment_contract', 'tenant_id, deleted, contract_id, status');

DROP PROCEDURE IF EXISTS add_channel_index;
