-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-25，菜单收拢：新功能并入原有页面）
--
-- 适用：已执行过 channel-business-upgrade-20261024-a7.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261025.sql
--
-- 阶段七～九的 37 个功能原来各占一个菜单页、按开发阶段分了 5 个新目录，和原有页面不相连。
-- 现在功能已并入原有页面（见 docs/product/优化路线图.md「阶段十：收拢」）：
--   商机详情抽屉：接单参考（报价建议/风险分/成本校准/底线/相似项目）、分享、确认函与存证（在价格凭证里）、背靠背应付
--   电信欠款页：健康度并入渠道画像；「更多」里按当前渠道打开年度复盘、交接包、底线规则、回款规律、上级汇总、情景推演、导出 Excel
--   经营看板：报告卡（今天/本周/月度/年度与结账/回看某天）、需要关注的项目、年度目标
--   业务助手：问答留痕（每条回答可「记入问答留痕」，顶部可查看）
-- 本脚本只把这些独立页面的菜单设为不可见（visible=0），不删除、不停用：
--   按钮权限照常生效，旧链接仍能打开；要恢复某个页面，把对应菜单 visible 改回 1 即可。
-- 税率口径移到「基础资料」下，作为唯一保留的设置页。
-- ============================================================================
SET NAMES utf8mb4;

SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/channel' AND deleted = b'0' LIMIT 1);
SET @party_group_id = (SELECT id FROM system_menu WHERE parent_id = @channel_root_id AND path = 'party' AND type = 1 AND deleted = b'0' LIMIT 1);

-- 1. 已并入原有页面、或不再单独使用的功能页：隐藏
UPDATE system_menu SET visible = b'0'
WHERE deleted = b'0' AND type = 2 AND component IN (
  -- 并入商机详情抽屉
  'channel/quoteadvice/index', 'channel/similarproject/index', 'channel/costcalibration/index',
  'channel/projectrisk/index', 'channel/priceconfirm/index', 'channel/evidenceproof/index',
  'channel/sharelink/index', 'channel/payable/index',
  -- 并入电信欠款页
  'channel/debtpromise/index', 'channel/partyhealth/index', 'channel/partyrule/index',
  'channel/annualreview/index', 'channel/handover/index', 'channel/paymentterm/index',
  'channel/budgetrhythm/index', 'channel/partyhierarchy/index', 'channel/scenario/index',
  'channel/export/index',
  -- 并入经营看板
  'channel/readonly/index', 'channel/dailybrief/index', 'channel/monthlyreview/index',
  'channel/yearsummary/index', 'channel/yearsnapshot/index', 'channel/stateat/index',
  'channel/annualtarget/index',
  -- 并入业务助手
  'channel/qalog/index', 'channel/nlquery/index',
  -- 与已有功能重复：缺价抽屉/导入结果已覆盖数据自检；合同、开票表单本身就能上传附件
  'channel/datacheck/index', 'channel/invoicerecognition/index', 'channel/contractarchive/index',
  -- 单人使用价值不大，按确认先隐藏
  'channel/performance/index', 'channel/timeentry/index', 'channel/negotiation/index',
  'channel/bidnotice/index', 'channel/bidcalendar/index'
);

-- 2. 税率口径移到「基础资料」
UPDATE system_menu SET parent_id = @party_group_id, sort = 90, name = '税率口径'
WHERE deleted = b'0' AND component = 'channel/tax/index' AND @party_group_id IS NOT NULL;

-- 3. 阶段七～九新增的目录：下面已没有可见页面，一并隐藏
UPDATE system_menu SET visible = b'0'
WHERE deleted = b'0' AND type = 1 AND parent_id = @channel_root_id
  AND path IN ('deal-insight', 'review', 'insight', 'tools', 'smart');
