DELIMITER $$
CREATE PROCEDURE channel_assert(IN condition_value BOOLEAN, IN error_message VARCHAR(255))
BEGIN
  IF condition_value IS NULL OR NOT condition_value THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = error_message;
  END IF;
END$$
DELIMITER ;

CALL channel_assert((SELECT COUNT(*) = 29 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name LIKE 'channel_%'), 'Expected 29 business tables');
CALL channel_assert((SELECT COUNT(*) = 174 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name LIKE 'channel_%' AND column_name IN ('creator', 'create_time', 'updater', 'update_time', 'deleted', 'tenant_id')), 'Missing tenant or audit fields');
CALL channel_assert((SELECT COUNT(*) = 0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name LIKE 'channel_%' AND column_comment=''), 'Missing column comments');
CALL channel_assert((SELECT COUNT(*) = 0 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name LIKE 'channel_%' AND (table_comment='' OR table_collation<>'utf8mb4_unicode_ci')), 'Missing table comments or incorrect collation');
CALL channel_assert((SELECT COUNT(*) = 6 FROM channel_reminder_rule WHERE tenant_id=1), 'Reminder defaults duplicated or missing');
CALL channel_assert((SELECT threshold_days = 12 FROM channel_reminder_rule WHERE tenant_id=1 AND code='stale_opportunity'), 'Default initialization overwrote configured value');
CALL channel_assert((SELECT COUNT(*) = 6 FROM channel_reminder_rule WHERE tenant_id=1 AND notify_channels=JSON_ARRAY('internal_task')), 'Default notifications must be internal');

START TRANSACTION;

INSERT INTO channel_party (code, name, kind, owner_user_id, tenant_id)
VALUES ('TEST-CHANNEL', '测试渠道', 'organization', 1, 1);
SET @channel_party_id = LAST_INSERT_ID();
INSERT INTO channel_party (code, name, kind, owner_user_id, tenant_id)
VALUES ('TEST-CUSTOMER', '测试客户', 'organization', 1, 1);
SET @customer_party_id = LAST_INSERT_ID();
INSERT INTO channel_opportunity (code, name, owner_user_id, owner_dept_id, primary_channel_party_id, tenant_id)
VALUES ('TEST-OPPORTUNITY', '测试商机', 1, 1, @channel_party_id, 1);
SET @opportunity_id = LAST_INSERT_ID();
INSERT INTO channel_opportunity_party (opportunity_id, party_id, role, tenant_id)
VALUES (@opportunity_id, @channel_party_id, 'channel', 1),
       (@opportunity_id, @channel_party_id, 'payer', 1),
       (@opportunity_id, @customer_party_id, 'end_customer', 1);
CALL channel_assert((SELECT COUNT(*)=2 FROM channel_opportunity_party WHERE party_id=@channel_party_id AND opportunity_id=@opportunity_id), 'One party must support multiple roles');
CALL channel_assert((SELECT customer_budget IS NULL AND awarded_amount IS NULL FROM channel_opportunity WHERE id=@opportunity_id), 'Unknown money must remain NULL');

INSERT INTO channel_contract (opportunity_id, code, name, kind, settlement_channel_party_id, owner_user_id, status, amount, signed_date, tenant_id)
VALUES (@opportunity_id, 'TEST-UPSTREAM', '客户渠道合同', 'upstream', @channel_party_id, 1, 'signed', 4000, CURRENT_DATE, 1);
SET @upstream_contract_id = LAST_INSERT_ID();
INSERT INTO channel_contract (opportunity_id, code, name, kind, settlement_channel_party_id, owner_user_id, status, amount, signed_date, tenant_id)
VALUES (@opportunity_id, 'TEST-OWN-1', '本方合同一', 'own', @channel_party_id, 1, 'signed', 1000, CURRENT_DATE, 1);
SET @own_contract_id = LAST_INSERT_ID();
INSERT INTO channel_contract (opportunity_id, code, name, kind, settlement_channel_party_id, owner_user_id, status, amount, signed_date, tenant_id)
VALUES (@opportunity_id, 'TEST-OWN-2', '本方合同二', 'own', @channel_party_id, 1, 'signed', 500, CURRENT_DATE, 1);
SET @second_own_contract_id = LAST_INSERT_ID();
INSERT INTO channel_contract_relation (upstream_contract_id, own_contract_id, tenant_id)
VALUES (@upstream_contract_id, @own_contract_id, 1),
       (@upstream_contract_id, @second_own_contract_id, 1);
CALL channel_assert((SELECT COUNT(*)=2 FROM channel_contract_relation WHERE upstream_contract_id=@upstream_contract_id), 'Upstream contract must support multiple own contracts');
CALL channel_assert((SELECT SUM(amount)=1500 FROM channel_contract WHERE opportunity_id=@opportunity_id AND kind='own' AND status='signed'), 'Own amount must exclude upstream reference amount');
CALL channel_assert((SELECT SUM(amount)=1500 FROM channel_contract WHERE settlement_channel_party_id=@channel_party_id AND opportunity_id=@opportunity_id AND kind='own'), 'Channel aggregation must count contracts once');

INSERT INTO channel_receivable_plan (contract_id, installment_no, name, amount, trigger_type, due_date, owner_user_id, tenant_id)
VALUES (@own_contract_id, 1, '首付款', 400, 'signing', CURRENT_DATE, 1, 1);
SET @first_plan_id = LAST_INSERT_ID();
INSERT INTO channel_receivable_plan (contract_id, installment_no, name, amount, trigger_type, due_date, owner_user_id, tenant_id)
VALUES (@own_contract_id, 2, '验收尾款', 600, 'acceptance', NULL, 1, 1);
SET @second_plan_id = LAST_INSERT_ID();

INSERT INTO channel_receipt (opportunity_id, code, request_key, payer_party_id, amount, received_time, status, confirmed_by, confirmed_time, tenant_id)
VALUES (@opportunity_id, 'TEST-RECEIPT-1', 'test-receipt-1', @channel_party_id, 300, NOW(), 'confirmed', 1, NOW(), 1);
SET @first_receipt_id = LAST_INSERT_ID();
INSERT INTO channel_receipt (opportunity_id, code, request_key, payer_party_id, amount, received_time, status, confirmed_by, confirmed_time, tenant_id)
VALUES (@opportunity_id, 'TEST-RECEIPT-2', 'test-receipt-2', @channel_party_id, 200, NOW(), 'confirmed', 1, NOW(), 1);
SET @second_receipt_id = LAST_INSERT_ID();
INSERT INTO channel_receipt_allocation (receipt_id, receivable_plan_id, amount, allocated_by, allocated_time, request_key, tenant_id)
VALUES (@first_receipt_id, @first_plan_id, 200, 1, NOW(), 'test-allocation-1', 1);
CALL channel_assert((SELECT p.amount-COALESCE(SUM(a.amount),0)=200 FROM channel_receivable_plan p LEFT JOIN channel_receipt_allocation a ON a.receivable_plan_id=p.id AND a.status='active' AND a.tenant_id=p.tenant_id AND a.deleted=b'0' WHERE p.id=@first_plan_id GROUP BY p.id,p.amount), 'Partial receipt balance incorrect');
INSERT INTO channel_receipt_allocation (receipt_id, receivable_plan_id, amount, allocated_by, allocated_time, request_key, tenant_id)
VALUES (@first_receipt_id, @first_plan_id, 100, 1, NOW(), 'test-allocation-2', 1),
       (@second_receipt_id, @first_plan_id, 100, 1, NOW(), 'test-allocation-3', 1),
       (@second_receipt_id, @second_plan_id, 100, 1, NOW(), 'test-allocation-4', 1);
CALL channel_assert((SELECT SUM(amount)=400 FROM channel_receipt_allocation WHERE receivable_plan_id=@first_plan_id AND status='active'), 'Multiple receipts must settle one plan');
CALL channel_assert((SELECT COUNT(DISTINCT receivable_plan_id)=2 FROM channel_receipt_allocation WHERE receipt_id=@second_receipt_id), 'One receipt must allocate across plans');
CALL channel_assert((SELECT SUM(amount)=500 FROM channel_receipt WHERE opportunity_id=@opportunity_id AND status='confirmed'), 'Receipts must not multiply with allocation join');
CALL channel_assert((SELECT COUNT(*)=0 FROM channel_receivable_plan WHERE id=@second_plan_id AND due_date<CURRENT_DATE), 'Untriggered plan must not be overdue');

UPDATE channel_receipt_allocation
SET status='reversed', reversed_by=1, reversed_time=NOW(), reversal_reason='测试冲销'
WHERE request_key='test-allocation-4' AND tenant_id=1;
CALL channel_assert((SELECT COALESCE(SUM(amount),0)=400 FROM channel_receipt_allocation WHERE receipt_id IN (@first_receipt_id,@second_receipt_id) AND status='active'), 'Reversed allocation must not count');
CALL channel_assert((SELECT (SELECT SUM(amount) FROM channel_receivable_plan WHERE contract_id=@own_contract_id)-(SELECT COALESCE(SUM(amount),0) FROM channel_receipt_allocation WHERE receivable_plan_id IN (@first_plan_id,@second_plan_id) AND status='active')=600), 'Outstanding amount after reversal incorrect');
CALL channel_assert((SELECT (SELECT amount FROM channel_receipt WHERE id=@second_receipt_id)-(SELECT COALESCE(SUM(amount),0) FROM channel_receipt_allocation WHERE receipt_id=@second_receipt_id AND status='active')=100), 'Unallocated receipt amount incorrect');

INSERT INTO channel_party (code, name, kind, owner_user_id, tenant_id)
VALUES ('TEST-CHANNEL', '另一租户主体', 'organization', 1, 2);
CALL channel_assert((SELECT COUNT(*)=2 FROM channel_party WHERE code='TEST-CHANNEL'), 'Business codes must be unique per tenant');

ROLLBACK;
DROP PROCEDURE channel_assert;
