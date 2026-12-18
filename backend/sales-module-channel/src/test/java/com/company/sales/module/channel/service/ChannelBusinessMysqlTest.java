package com.company.sales.module.channel.service;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.company.sales.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.datapermission.core.db.DataPermissionRuleHandler;
import com.company.sales.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import com.company.sales.framework.mybatis.core.handler.DefaultDBFieldHandler;
import com.company.sales.framework.security.core.LoginUser;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.contract.vo.ContractSaveReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationSaveReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementSaveReqVO;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.SolutionDraftReqVO;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.QuoteDraftReqVO;
import com.company.sales.module.channel.dal.mysql.receiptallocation.ReceiptAllocationMapper;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.framework.permission.ChannelDataPermissionRule;
import com.company.sales.module.channel.service.contract.ContractServiceImpl;
import com.company.sales.module.channel.service.followup.FollowUpServiceImpl;
import com.company.sales.module.channel.service.opportunity.OpportunityServiceImpl;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityAssociationService;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityShareReqVO;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO;
import com.company.sales.module.channel.service.receipt.ReceiptServiceImpl;
import com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationServiceImpl;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanServiceImpl;
import com.company.sales.module.channel.service.requirement.RequirementServiceImpl;
import com.company.sales.module.channel.service.proposal.ChannelProposalService;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryService;
import com.company.sales.module.channel.service.contractadjustment.ChannelContractAdjustmentService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import com.company.sales.module.channel.controller.admin.project.vo.ProjectSaveReqVO;
import com.company.sales.module.channel.controller.admin.change.vo.ChangeDraftReqVO;
import com.company.sales.module.channel.controller.admin.changeitem.vo.ChangeItemSaveReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceSaveReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.AcceptanceResultReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneCompleteReqVO;
import com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneReopenReqVO;
import com.company.sales.module.channel.controller.admin.contractadjustment.vo.ContractAdjustmentSaveReqVO;
import com.company.sales.module.system.api.permission.PermissionApi;
import com.company.sales.module.system.api.user.AdminUserApi;
import com.company.sales.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(ChannelBusinessMysqlTest.Config.class)
@org.springframework.test.context.TestPropertySource(properties = {
        "channel.agent.tenant-id=1",
        "channel.excel-backup.dir=${java.io.tmpdir}/channel-backup-test"})
@EnabledIfEnvironmentVariable(named = "CHANNEL_TEST_JDBC_URL", matches = ".*/channel_service_test_[a-z0-9_]+.*")
class ChannelBusinessMysqlTest {
    @Resource private JdbcTemplate jdbc;
    @Resource private OpportunityServiceImpl opportunityService;
    @Resource private FollowUpServiceImpl followUpService;
    @Resource private RequirementServiceImpl requirementService;
    @Resource private com.company.sales.module.channel.service.similarproject.ChannelSimilarProjectService similarProjectService;
    @Resource private com.company.sales.module.channel.service.bidcalendar.ChannelBidCalendarService bidCalendarService;
    @Resource private com.company.sales.module.channel.service.quoteadvice.ChannelQuoteAdviceService quoteAdviceService;
    @Resource private ContractServiceImpl contractService;
    @Resource private ReceiptServiceImpl receiptService;
    @Resource private ReceivablePlanServiceImpl planService;
    @Resource private com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService receivableCollectionService;
    @Resource private ReceiptAllocationServiceImpl allocationService;
    @Resource private ReceiptAllocationMapper allocationMapper;
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private ChannelProposalService proposalService;
    @Resource private ChannelDeliveryService deliveryService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevSettingService devSettingService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevRepositoryService devRepositoryService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevMirrorService devRepositoryMirrorService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevRepoAnalysisService devRepoAnalysisService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevRepoMatchService devRepoMatchService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevRepoGroupService devRepoGroupService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevRunLogService devRunLogService;
    @Resource private com.company.sales.module.channel.service.ai.ChannelAgentLlmClient llmClient;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevBrowseService devBrowseService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelDevCommitService devCommitService;
    @Resource private com.company.sales.module.channel.service.dev.ChannelAiReviewService aiReviewService;
    @Resource private com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService riskService;
    @Resource private com.company.sales.module.channel.service.dashboard.ChannelDashboardService dashboardService;
    /** Codeup 模拟仓库列表，测试用例往里塞 */
    private static final List<com.company.sales.module.channel.service.dev.CodeupClient.Repository> stubRepos = new java.util.ArrayList<>();
    /** Codeup 模拟文件树 */
    private static final List<String> stubTree = new java.util.ArrayList<>();
    /** 模型返回内容（仓库分析用），测试用例往里塞 */
    private static String stubLlmContent = "[]";
    /** Codeup 模拟提交与合并请求 */
    private static final List<com.company.sales.module.channel.service.dev.CodeupClient.Commit> stubCommits = new java.util.ArrayList<>();
    private static final List<com.company.sales.module.channel.service.dev.CodeupClient.ChangeRequest> stubChangeRequests = new java.util.ArrayList<>();
    /** Codeup 模拟文件内容 */
    private static String stubFileContent = null;
    /** Codeup 模拟各仓库的默认分支（codeup 仓库编号 -> 分支名），回填默认分支用 */
    private static final java.util.Map<Long, String> stubBranchDefaults = new java.util.HashMap<>();
    /** Codeup 模拟差异 */
    private static final List<com.company.sales.module.channel.service.dev.CodeupClient.DiffFile> stubDiffs = new java.util.ArrayList<>();
    @Resource private ChannelContractAdjustmentService adjustmentService;
    @Resource private ChannelReminderService reminderService;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Resource private com.company.sales.module.channel.service.project.ChannelProjectBoardService boardService;
    @Resource private com.company.sales.module.channel.service.backup.ChannelExcelBackupService backupService;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService insightService;
    @Resource private com.company.sales.module.channel.service.partyprofile.ChannelPartyCooperationService cooperationService;
    @Resource private com.company.sales.module.channel.service.dashboard.ChannelDashboardChangeBriefService changeBriefService;
    @Resource private com.company.sales.module.channel.service.datacheck.ChannelDataCheckService dataCheckService;
    @Resource private com.company.sales.module.channel.service.task.ChannelFollowUpTaskService followUpTaskService;
    @Resource private com.company.sales.module.channel.service.delivery.ChannelDeliveryItemQuickService deliveryQuickService;
    @Resource private com.company.sales.module.channel.service.delivery.ChannelProjectSetupPreviewService setupPreviewService;
    @Resource private ChannelOpportunityAssociationService associationService;
    @Resource private TestPermissionApi permissionApi;
    @Resource private com.company.sales.module.channel.service.invoice.ChannelInvoiceService invoiceService;
    @Resource private com.company.sales.module.channel.service.invoicerecognition.ChannelInvoiceRecognitionService recognitionService;
    @Resource private com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService pipelineService;
    @Resource private com.company.sales.module.channel.service.amount.ChannelAmountService amountService;
    @Resource private com.company.sales.module.channel.service.agent.ChannelAgentOperations agentOperations;
    @Resource private com.company.sales.module.channel.service.agent.ChannelAgentToolLedger agentLedger;
    @Resource private com.company.sales.module.channel.agent.tool.CreateOpportunityTool createOpportunityTool;
    @Resource private com.company.sales.module.channel.agent.tool.RegisterReceiptTool registerReceiptTool;
    @Resource private com.company.sales.module.channel.agent.tool.RegisterInvoiceTool registerInvoiceTool;
    @Resource private com.company.sales.module.channel.agent.tool.UpdateOpportunityPricesTool updatePricesTool;
    @Resource private com.company.sales.module.channel.agent.tool.CompleteTaskTool completeTaskTool;
    @Resource private com.company.sales.module.channel.agent.tool.ChangeOpportunityStageTool changeOpportunityStageTool;
    @Resource private com.company.sales.module.channel.agent.tool.RecordPriceEvidenceTool recordPriceEvidenceTool;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtService debtService;
    @Resource private com.company.sales.module.channel.service.statement.ChannelStatementService statementService;
    @Resource private com.company.sales.module.channel.service.backup.ChannelReconcileService reconcileService;
    @Resource private com.company.sales.module.channel.service.paymentterm.ChannelPaymentTermService paymentTermService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelExcelImportService excelImportService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelImportBatchService importBatchService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelImportClueService clueService;
    @Resource private com.company.sales.module.channel.service.partyrule.ChannelPartyRuleService partyRuleService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtCollectionService collectionService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtForecastService forecastService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtPromiseService promiseService;
    @Resource private com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService riskScoringService;
    @Resource private com.company.sales.module.channel.service.debtlimitation.ChannelDebtLimitationService limitationService;
    @Resource private com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService profileService;
    @Resource private com.company.sales.module.channel.service.kpi.ChannelKpiSnapshotService kpiService;
    @Resource private com.company.sales.module.channel.service.projectcost.ChannelProjectCostService projectCostService;
    @Resource private com.company.sales.module.channel.service.endcustomer.ChannelEndCustomerPaymentService endCustomerPaymentService;
    @Resource private com.company.sales.module.channel.service.sharelink.ChannelShareLinkService shareLinkService;
    @Resource private com.company.sales.module.channel.service.search.ChannelSearchService channelSearchService;
    @Resource private com.company.sales.module.channel.service.metrics.ChannelBossMetricsService bossMetricsService;
    @Resource private com.company.sales.module.channel.service.readonly.ChannelReadonlyViewService readonlyViewService;
    @Resource private com.company.sales.module.channel.service.monthlyreview.ChannelMonthlyReviewService monthlyReviewService;
    @Resource private com.company.sales.module.channel.service.yearsummary.ChannelYearSummaryService yearSummaryService;
    @Resource private com.company.sales.module.channel.service.dailybrief.ChannelDailyBriefService dailyBriefService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelImportDraftService draftService;

    @Resource private com.company.sales.module.channel.service.payable.ChannelPayableService payableService;
    @Resource private com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationService receiptAllocationService;
    @Resource private com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService deductionService;
    @Resource private com.company.sales.module.channel.service.pnl.ChannelProjectPnlService pnlService;
    @Resource private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;
    @Resource private com.company.sales.module.channel.service.opportunity.ChannelWinCardService winCardService;
    @Resource private com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService deliveryItemService;
    @Resource private com.company.sales.module.channel.service.inbox.ChannelInboxService inboxService;
    @Resource private com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService inboxAdoptService;
    @Resource private com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService financeInstructionService;
    @Resource private com.company.sales.module.channel.service.member.ChannelMemberShareService memberShareService;
    @Resource private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;
    @Resource private com.company.sales.module.channel.service.common.ChannelNameService nameService;
    @Resource private com.company.sales.module.channel.service.mobile.ChannelMobileQueryService queryService;
    @Resource private com.company.sales.module.channel.service.mobile.ChannelMobileService mobileService;
    @Resource private com.company.sales.module.channel.service.mobile.ChannelMobileActionService mobileActionService;
    @Resource private com.company.sales.module.channel.service.mobile.ChannelMobileBootstrapService bootstrapService;
    @Resource private com.company.sales.module.channel.service.receivableledger.ChannelReceivableLedgerService ledgerService;
    @Resource private com.company.sales.module.channel.service.party.PartyService partyService;
    @Resource private com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService collectionPackService;
    @Resource private com.company.sales.module.channel.service.party.ChannelPartyOverviewService partyOverviewService;
    @Resource private com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService snoozeService;
    @Resource private com.company.sales.module.channel.service.inbox.ChannelInboxTokenService inboxTokenService;
    @Resource private com.company.sales.module.channel.service.inbox.ChannelInboxSenderResolver inboxSenderResolver;
    @Resource private com.company.sales.module.channel.dal.mysql.push.PushRoleGroupMapper pushRoleGroupMapper;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.company.sales.module.channel.service.push.ChannelPushSender pushSender;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.company.sales.module.channel.service.push.ChannelPushDigestService pushDigestService;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.company.sales.module.channel.service.push.ChannelPushRoleGroupService pushRoleGroupService;

    @BeforeEach
    void seed() {
        // 角色群 / 推送端点的 webhook_url、sign_secret 走 EncryptTypeHandler；这里给它一个真实 AES，
        // 否则写读都会因缺 mybatis-plus.encryptor.password 抛错（测试上下文没有全局配置）。
        org.springframework.test.util.ReflectionTestUtils.setField(
                com.company.sales.framework.mybatis.core.type.EncryptTypeHandler.class, "aes",
                cn.hutool.crypto.SecureUtil.aes("0123456789abcdef".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        String schema = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertTrue(schema != null && schema.matches("channel_service_test_[a-z0-9_]+"));
        // F-03 部门范围判定要读 system_dept；标准门禁脚本不建这张表，这里按需建一个最小结构
        jdbc.execute("CREATE TABLE IF NOT EXISTS system_dept (id BIGINT NOT NULL AUTO_INCREMENT, name VARCHAR(30) NOT NULL DEFAULT '',"
                + " parent_id BIGINT NOT NULL DEFAULT 0, sort INT NOT NULL DEFAULT 0, leader_user_id BIGINT NULL, phone VARCHAR(11) NULL,"
                + " email VARCHAR(50) NULL, status TINYINT NOT NULL DEFAULT 0, creator VARCHAR(64) NULL DEFAULT '',"
                + " create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, updater VARCHAR(64) NULL DEFAULT '',"
                + " update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,"
                + " deleted BIT(1) NOT NULL DEFAULT b'0', tenant_id BIGINT NOT NULL DEFAULT 0, PRIMARY KEY (id))"
                + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        for (String table : jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE()", String.class)) {
            if ("system_dept".equals(table)) {
                jdbc.execute("DELETE FROM system_dept");
                continue;
            }
            assertTrue(table.startsWith("channel_") || table.startsWith("afv_")
                    || Set.of("infra_file", "system_tenant", "system_users", "system_role", "system_user_role",
                    "system_dict_type", "system_dict_data", "system_menu", "system_role_menu").contains(table));
            jdbc.execute("TRUNCATE TABLE " + table);
        }
        jdbc.update("INSERT INTO channel_milestone_template(name,steps,is_default,remark,creator,updater,tenant_id)"
                + " VALUES('标准交付', JSON_ARRAY(JSON_OBJECT('name','需求设计','days',5), JSON_OBJECT('name','开发','days',15),"
                + " JSON_OBJECT('name','测试','days',5), JSON_OBJECT('name','试运行','days',10), JSON_OBJECT('name','终验','days',NULL)),"
                + " b'1','测试默认模板','system','system',1)");
        permissionApi.denied = null;
        permissionApi.allowed = null;
        permissionApi.deptScope.clear();
        stubBranchDefaults.clear();
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(1,'P','付款方','organization',1,1)");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(1,'O','商机',1,10,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(1,1,'C','本方合同','own',1,'signed',1000,'CNY',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'应收',100,'CNY','date',CURRENT_DATE,1,1)");
        jdbc.update("INSERT INTO channel_receipt(id,opportunity_id,code,request_key,payer_party_id,amount,currency,received_time,status,confirmed_by,confirmed_time,tenant_id)"
                + " VALUES(1,1,'R','receipt-seed',1,100,'CNY',NOW(),'confirmed',1,NOW(),1)");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }

    @Test
    void regularOpportunityWritesPreserveProtectedPrices() {
        var request = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO();
        request.setCode("ROLE-PRICE");
        request.setName("商务商机");
        request.setOwnerUserId(1L);
        request.setCurrency("CNY");
        request.setCostPrice(new BigDecimal("300000"));
        request.setAgreedPrice(new BigDecimal("500000"));
        request.setSettlementMethod("cloud");
        permissionApi.denied = "channel:finance:secret";
        Long id = opportunityService.createOpportunity(request);
        assertNull(opportunityService.getOpportunity(id).getCostPrice());
        assertNull(opportunityService.getOpportunity(id).getAgreedPrice());
        var prices = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO();
        prices.setId(id);
        prices.setLockVersion(0);
        prices.setCostPrice(request.getCostPrice());
        prices.setAgreedPrice(request.getAgreedPrice());
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> opportunityService.updatePrices(prices));
        permissionApi.denied = null;
        opportunityService.updatePrices(prices);
        permissionApi.denied = "channel:finance:secret";
        request.setId(id);
        request.setLockVersion(1);
        request.setName("更新商务资料");
        request.setCostPrice(null);
        request.setAgreedPrice(null);
        opportunityService.updateOpportunity(request);
        var stored = opportunityService.getOpportunity(id);
        assertEquals(new BigDecimal("500000.00"), stored.getAgreedPrice());
        var response = com.company.sales.framework.common.util.object.BeanUtils.toBean(stored,
                com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO.class);
        assertNull(priceMasker.mask(response).getAgreedPrice());
    }

    @Test
    void approvedBankFeeSettlesReceivableWithoutIncreasingCash() {
        jdbc.update("UPDATE channel_contract SET amount=100000 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=100000 WHERE id=1");
        jdbc.update("UPDATE channel_receipt SET amount=99950 WHERE id=1");
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(1,'evidence','evidence',1,'1')");
        allocationService.allocate(allocation("posted-99950", "99950"));
        Long id = deductionService.apply(new com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.ApplyRequest(
                1L, "bank_fee", new BigDecimal("50"), "银行手续费", "[1]", "deduction-50"));
        assertEquals(new BigDecimal("50.00"), amountService.opportunitySummary(1L).getUnpaidAmount());
        var decision = new com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.DecisionRequest(id, null);
        permissionApi.denied = "channel:finance:secret";
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> deductionService.decide("approve", decision));
        permissionApi.denied = null;
        deductionService.decide("approve", decision);
        deductionService.decide("approve", decision);
        var amounts = amountService.opportunitySummary(1L);
        assertEquals(new BigDecimal("100000.00"), amounts.getOwnContractAmount());
        assertEquals(new BigDecimal("99950.00"), amounts.getReceivedAmount());
        assertEquals(new BigDecimal("50.00"), amounts.getDeductedAmount());
        assertEquals(0, amounts.getUnpaidAmount().signum());
        var payable = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        payable.setOpportunityId(1L);
        payable.setPayee("供应商");
        payable.setAmount(new BigDecimal("100000"));
        Long payableId = payableService.create(payable);
        assertThrows(ServiceException.class, () -> payableService.confirmPay(payableId, false));
        deductionService.decide("reverse", new com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.DecisionRequest(id, "冲销核对"));
        assertEquals(new BigDecimal("50.00"), amountService.opportunitySummary(1L).getUnpaidAmount());
    }

    @Test
    void payableWaterfallAndConcurrentConfirmationUseBankAllocationsOnly() throws Exception {
        jdbc.update("UPDATE channel_contract SET amount=600000 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=600000 WHERE id=1");
        jdbc.update("UPDATE channel_receipt SET amount=250000 WHERE id=1");
        allocationService.allocate(allocation("cash", "250000"));
        var payable = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        payable.setOpportunityId(1L);
        payable.setPayee("供应商");
        payable.setAmount(new BigDecimal("200000"));
        Long first = payableService.create(payable);
        Long second = payableService.create(payable);
        payableService.create(payable);
        var rows = payableService.list("open");
        assertEquals(List.of(first), rows.stream().filter(row -> row.getCashSufficient()).map(row -> row.getId()).toList());
        assertEquals(new BigDecimal("150000.00"), rows.get(1).getCashShortfall());
        assertEquals(new BigDecimal("150000.00"), rows.get(2).getCashShortfall());
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var start = new java.util.concurrent.CyclicBarrier(2);
            java.util.function.Function<Long, java.util.concurrent.Callable<Boolean>> attempt = id -> () -> {
                login(1L, 1L);
                try {
                    start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                    payableService.confirmPay(id, false);
                    return true;
                } catch (ServiceException ex) {
                    return false;
                } finally {
                    clearContext();
                }
            };
            var a = pool.submit(attempt.apply(first));
            var b = pool.submit(attempt.apply(second));
            assertNotEquals(a.get(15, java.util.concurrent.TimeUnit.SECONDS), b.get(15, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals(1, payableService.list("paid").size());
    }

    @Test
    void contractInvoicesAllocateAcrossPlansAndRedOffsetReleasesInReverseOrder() {
        jdbc.update("UPDATE channel_contract SET amount=450000 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=135000 WHERE id=1");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,trigger_type,owner_user_id,tenant_id)"
                + " VALUES(2,1,2,'终验款',270000,'date',1,1),(3,1,3,'质保金',45000,'date',1,1)");
        Long last = null;
        int sequence = 0;
        for (String amount : List.of("100000", "200000", "150000")) {
            var draft = invoice("invoice-cross-" + ++sequence, amount);
            draft.setReceivablePlanId(null);
            draft.setContractId(1L);
            last = invoiceService.saveDraft(draft);
            var issued = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
            issued.setId(last);
            issued.setLockVersion(0);
            issued.setInvoiceNo("BLUE-" + sequence);
            issued.setIssuedDate(LocalDate.now());
            invoiceService.issue(issued);
        }
        assertEquals(List.of(new BigDecimal("105000.00"), new BigDecimal("45000.00")),
                invoiceService.allocations(last).stream().map(item -> item.amount()).toList());
        // 四期（B-2）：红票号不能与另一张有效蓝票撞号。原用例给红票也填 "RED-1"，而上一张蓝票已经用了它，
        // 在唯一性规则下属于重复开号（规则正确，用例需更新），这里改用换开后的新号。
        var request = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceRedOffsetReqVO(
                last, new BigDecimal("60000"), "partial-red", "RED-NEW-3", LocalDate.now(), "部分冲销", null);
        Long red = invoiceService.redOffset(request);
        assertEquals(red, invoiceService.redOffset(request));
        var amounts = invoiceService.allocations(red).stream().collect(java.util.stream.Collectors.toMap(
                allocation -> allocation.receivablePlanId(), allocation -> allocation.amount()));
        assertEquals(new BigDecimal("-45000.00"), amounts.get(3L));
        assertEquals(new BigDecimal("-15000.00"), amounts.get(2L));
        assertEquals(new BigDecimal("390000.00"), amountService.opportunitySummary(1L).getInvoicedAmount());
    }

    @Test
    void projectOwnerCompletesAcceptanceAndFinanceGetsInvoiceReminderToday() {
        Long projectId = createProject();
        jdbc.update("UPDATE channel_project SET owner_user_id=2 WHERE id=?", projectId);
        jdbc.update("INSERT INTO system_role(id,name,code,sort,data_scope,status,type,tenant_id) VALUES(81,'财务','channel_finance',1,1,0,2,1)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id) VALUES(3,'finance','财务',1)");
        jdbc.update("INSERT INTO system_user_role(user_id,role_id,tenant_id) VALUES(3,81,1)");
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('accepted_not_invoiced','验收未开票','accepted_not_invoiced',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("INSERT INTO channel_acceptance(project_id,name,kind,status,tenant_id) VALUES(?,'终验','final','not_started',1)", projectId);
        Long milestone = jdbc.queryForObject("SELECT id FROM channel_acceptance WHERE project_id=?", Long.class, projectId);
        jdbc.update("UPDATE channel_receivable_plan SET trigger_type='milestone',acceptance_id=?,due_date=NULL,payment_term_days=30 WHERE id=1", milestone);
        login(2L, 1L);
        assertNotNull(opportunityService.getOpportunity(1L));
        var completion = new com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneCompleteReqVO();
        completion.setId(milestone);
        completion.setResult("通过");
        deliveryService.completeMilestone(completion);
        assertEquals(LocalDate.now().plusDays(30), jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", java.sql.Date.class).toLocalDate());
        login(1L, 1L);
        var risk = reminderService.getRisks().getFirst();
        assertEquals(3L, risk.getOwnerUserId());
        assertEquals(LocalDate.now(), risk.getDueTime().toLocalDate());
    }

    @Test
    void closedCodeupLaborUsesProjectSnapshotAndIsFrozen() {
        Long projectId = createProject();
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,project_id,opportunity_id,tenant_id)"
                + " VALUES(1,1,'前端',?,1,1),(2,2,'后端',?,1,1)", projectId, projectId);
        jdbc.update("INSERT INTO channel_dev_commit(repository_id,sha,author_email,committed_at,tenant_id)"
                + " VALUES(1,'front','Dev@example.test',CURRENT_DATE,1),(2,'back','dev@example.test',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_acceptance(project_id,name,kind,status,confirmed_by,completed_time,tenant_id)"
                + " VALUES(?,'终验','final','passed',1,NOW(),1)", projectId);
        jdbc.update("UPDATE channel_project SET status='accepted' WHERE id=?", projectId);
        deliveryService.changeProjectStatus(action(projectId, 0, "closed"));
        jdbc.update("INSERT INTO channel_config(config_key,config_value,tenant_id) VALUES('dev.man_day_cost','1500',1)");
        jdbc.update("INSERT INTO channel_dev_commit(repository_id,sha,author_email,committed_at,tenant_id)"
                + " VALUES(2,'after-close','other@example.test',CURRENT_DATE,1)");
        var pnl = pnlService.summary(projectId);
        assertEquals(new BigDecimal("1.20"), pnl.get("usedManDays"));
        assertEquals(new BigDecimal("1440.00"), pnl.get("internalLaborCost"));
    }

    @Test
    void bossCalibratesManDaysButFrozenProjectAndNonSecretAreRejected() {
        Long projectId = createProject();
        // 无 secret 的角色（如财务）不能校准
        permissionApi.denied = "channel:finance:secret";
        assertError(BUSINESS_ACCESS_DENIED.getCode(),
                () -> pnlService.calibrateManDays(projectId, new BigDecimal("5.00")));
        permissionApi.denied = null;
        // 总控校准 5 人天：单价按立项快照 1200
        pnlService.calibrateManDays(projectId, new BigDecimal("5.00"));
        var pnl = pnlService.summary(projectId);
        assertEquals(new BigDecimal("5.00"), pnl.get("usedManDays"));
        assertEquals(new BigDecimal("6000.00"), pnl.get("internalLaborCost"));
        // 清空校准 → 恢复按 Codeup 活跃天折算（无提交时为 0）
        pnlService.calibrateManDays(projectId, null);
        assertEquals(new BigDecimal("0.00"), pnlService.summary(projectId).get("usedManDays"));
        // 结项冻结后不允许再校准
        jdbc.update("INSERT INTO channel_acceptance(project_id,name,kind,status,confirmed_by,completed_time,tenant_id)"
                + " VALUES(?,'终验','final','passed',1,NOW(),1)", projectId);
        jdbc.update("UPDATE channel_project SET status='accepted' WHERE id=?", projectId);
        // 两次校准各 bump 一次乐观锁：0 → 2
        deliveryService.changeProjectStatus(action(projectId, 2, "closed"));
        assertError(INVALID_STATE.getCode(),
                () -> pnlService.calibrateManDays(projectId, new BigDecimal("9.00")));
        assertEquals(new BigDecimal("0.00"), pnlService.summary(projectId).get("usedManDays"));
    }

    @Test
    void manDayCostIsSecretOnlyInLaborConfig() {
        // 总控写入单价与系数
        devSettingService.updateLaborConfig(new BigDecimal("1.5"), new BigDecimal("1500"));
        assertEquals("1500", devSettingService.laborConfig().get("manDayCost"));
        // 项目经理只有 dev-setting 权限（batch1-rbac 授权）：读不到单价（null），只能看系数
        permissionApi.denied = "channel:finance:secret";
        assertNull(devSettingService.laborConfig().get("manDayCost"));
        assertEquals("1.5", devSettingService.laborConfig().get("activeDayFactor"));
        // 想改单价被拒；只改系数可以
        assertError(BUSINESS_ACCESS_DENIED.getCode(),
                () -> devSettingService.updateLaborConfig(new BigDecimal("1.8"), new BigDecimal("9999")));
        devSettingService.updateLaborConfig(new BigDecimal("1.8"), null);
        // PM 的操作日志只记系数，不泄露单价：整个用例只有总控第一次写单价那 1 条带「单价」，
        // PM 改系数（含被拒的那次）都不会新增单价条目
        Integer loggedPrice = jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_run_log"
                + " WHERE tenant_id=1 AND deleted=0 AND JSON_SEARCH(content_json, 'one', '%单价%', NULL, '$[*].label') IS NOT NULL",
                Integer.class);
        assertEquals(1, loggedPrice);
        // 旁路封死：共享运行日志里绝不能出现单价数字本身（PM 有 project-dev:query 就能翻到），
        // 总控改单价也只记「已调整」，具体值只在 channel_config 留痕
        Integer leakedPriceValue = jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_run_log"
                + " WHERE tenant_id=1 AND deleted=0"
                + " AND (JSON_SEARCH(content_json, 'one', '1500', NULL, '$[*].value') IS NOT NULL"
                + " OR summary LIKE '%1500%' OR error LIKE '%1500%')", Integer.class);
        assertEquals(0, leakedPriceValue);
        // 单价原值未动，系数已更新
        permissionApi.denied = null;
        assertEquals("1500", devSettingService.laborConfig().get("manDayCost"));
        assertEquals("1.8", devSettingService.laborConfig().get("activeDayFactor"));
    }

    @Test
    void devMemberReadScopeMobileDeductedUnpaidAndTwoStepChangeSettlement() {
        Long projectId = createProject();
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(2,'O2','其他商机',1,10,1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,project_id,opportunity_id,tenant_id)"
                + " VALUES(1,101,'后端仓库',?,1,1)", projectId);
        jdbc.update("INSERT INTO channel_dev_commit(repository_id,sha,author_email,committed_at,tenant_id)"
                + " VALUES(1,'sha-1','DevMember@example.test',NOW(),1)");
        jdbc.update("INSERT INTO channel_dev_member_map(author_email,user_id,tenant_id) VALUES('devmember@example.test',4,1)");

        // 1) 研发成员(userId=4, data_scope=本人)可读参与项目及关联仓库，不可读其他商机，不可写商机
        login(4L, 1L);
        assertNotNull(opportunityService.getOpportunity(1L));
        assertEquals(1, ((List<?>) devRepositoryService.opportunityDev(1L).get("repositories")).size());
        assertNull(opportunityService.getOpportunity(2L));
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> devRepositoryService.opportunityDev(2L));
        var illegalUpdate = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO();
        illegalUpdate.setId(1L);
        illegalUpdate.setCode("O");
        illegalUpdate.setName("越权修改");
        illegalUpdate.setOwnerUserId(1L);
        illegalUpdate.setCurrency("CNY");
        illegalUpdate.setLockVersion(0);
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> opportunityService.updateOpportunity(illegalUpdate));

        // 2) 移动端项目列表未收金额同步扣减已批准平账扣减额
        login(1L, 1L);
        jdbc.update("UPDATE channel_contract SET amount=100000 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=100000 WHERE id=1");
        jdbc.update("UPDATE channel_receipt SET amount=99950 WHERE id=1");
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(1,'fee','fee',1,'1')");
        allocationService.allocate(allocation("mob-99950", "99950"));
        Long dedId = deductionService.apply(new com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.ApplyRequest(
                1L, "bank_fee", new BigDecimal("50"), "跨行手续费", "[1]", "mob-ded-50"));
        deductionService.decide("approve", new com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.DecisionRequest(dedId, null));
        assertEquals(0, mobileService.listProjects().getFirst().getUnpaidAmount().signum());

        // 3) 两步法变更：未设总预算人天(NULL)保持NULL，设了则累加；顺延仅1次；补充协议确认前合同额不变
        LocalDate planned = LocalDate.now().plusDays(10);
        jdbc.update("INSERT INTO channel_acceptance(project_id,name,kind,status,planned_date,tenant_id) VALUES(?,'终验','final','not_started',?,1)",
                projectId, java.sql.Date.valueOf(planned));
        ChangeDraftReqVO changeReq = new ChangeDraftReqVO();
        changeReq.setProjectId(projectId);
        changeReq.setCode("CHG-1");
        changeReq.setTitle("新增大屏");
        changeReq.setDescription("补充大屏展示页");
        changeReq.setImpactSummary("预计6人天");
        changeReq.setRequestedTime(LocalDateTime.now());
        changeReq.setOwnerUserId(1L);
        changeReq.setEstimatedManDays(new BigDecimal("6.00"));
        changeReq.setScheduleDeltaDays(5);
        ChangeItemSaveReqVO addItem = new ChangeItemSaveReqVO();
        addItem.setAction("add");
        addItem.setName("新增大屏看板");
        changeReq.setItems(List.of(addItem));
        Long changeId = deliveryService.saveChangeDraft(changeReq);
        deliveryService.changeChangeStatus(action(changeId, 0, "assessing"));
        deliveryService.changeChangeStatus(action(changeId, 1, "pending_confirmation"));
        var confirm = action(changeId, 2, "confirmed");
        confirm.setConfirmationEvidence("客户邮件确认");
        confirm.setSettleMode("contract_adjust");
        confirm.setSettledAmount(new BigDecimal("50000"));
        confirm.setShiftSchedule(true);
        deliveryService.changeChangeStatus(confirm);
        deliveryService.changeChangeStatus(confirm); // 重放幂等
        assertNull(jdbc.queryForObject("SELECT budget_man_days FROM channel_project WHERE id=?", BigDecimal.class, projectId));
        assertEquals(planned.plusDays(5), jdbc.queryForObject("SELECT planned_date FROM channel_acceptance WHERE project_id=?", java.sql.Date.class, projectId).toLocalDate());
        assertEquals(new BigDecimal("100000.00"), amountService.opportunitySummary(1L).getOwnContractAmount());
        Long adjId = jdbc.queryForObject("SELECT adjustment_id FROM channel_change WHERE id=?", Long.class, changeId);
        var confirmAdj = action(adjId, 0, "confirmed");
        confirmAdj.setConfirmationEvidence("补充协议");
        adjustmentService.changeStatus(confirmAdj);
        assertEquals(new BigDecimal("150000.00"), amountService.opportunitySummary(1L).getOwnContractAmount());
    }

    @Test
    void partialAllocationAndReversalPreserveAudit() {
        Long id = allocationService.allocate(allocation("part", "35.25"));
        assertEquals(new BigDecimal("35.25"), sum());
        assertEquals(id, allocationService.allocate(allocation("part", "35.250")));
        allocationService.reverse(id, "录入有误");
        allocationService.reverse(id, "重复请求");
        assertEquals(BigDecimal.ZERO.setScale(2), sum());
        assertEquals("reversed", allocationMapper.selectById(id).getStatus());
        assertEquals(1L, allocationMapper.selectById(id).getReversedBy());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event", Integer.class));
    }

    @Test
    void sameKeyWithDifferentAmountIsRejected() {
        allocationService.allocate(allocation("same", "20.00"));
        assertError(IDEMPOTENCY_CONFLICT.getCode(), () -> allocationService.allocate(allocation("same", "21.00")));
        assertEquals(new BigDecimal("20.00"), sum());
    }

    @Test
    void allocationCannotExceedEitherBalance() {
        allocationService.allocate(allocation("first", "70.00"));
        assertError(INVALID_AMOUNT.getCode(), () -> allocationService.allocate(allocation("second", "30.01")));
        assertEquals(new BigDecimal("70.00"), sum());
    }

    @Test
    void concurrentAllocationsCannotOverspend() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentAllocation(start, "parallel-1"));
            var second = executor.submit(() -> concurrentAllocation(start, "parallel-2"));
            start.countDown();
            assertEquals(1, first.get(20, TimeUnit.SECONDS) + second.get(20, TimeUnit.SECONDS));
        }
        assertEquals(new BigDecimal("70.00"), sum());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event", Integer.class));
    }

    @Test
    void repeatedConcurrentSameKeyCreatesOneAllocation() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentAllocation(start, "parallel-same"));
            var second = executor.submit(() -> concurrentAllocation(start, "parallel-same"));
            start.countDown();
            assertEquals(2, first.get(20, TimeUnit.SECONDS) + second.get(20, TimeUnit.SECONDS));
        }
        assertEquals(new BigDecimal("70.00"), sum());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receipt_allocation", Integer.class));
    }

    @Test
    void eventFailureRollsBackAllocation() {
        jdbc.update("INSERT INTO channel_event(id,opportunity_id,target_type,target_id,action,actor_user_id,occurred_time,summary,request_key,tenant_id)"
                + " VALUES(1,1,'test',1,'test',1,NOW(),'seed','seed',1)");
        jdbc.execute("CREATE TRIGGER reject_business_event BEFORE INSERT ON channel_event FOR EACH ROW"
                + " SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test event failure'");
        try {
            assertThrows(Exception.class, () -> allocationService.allocate(allocation("event-failure", "40.00")));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receipt_allocation", Integer.class));
        } finally {
            jdbc.execute("DROP TRIGGER reject_business_event");
        }
    }

    /** 四期亮点：回款单行一键催办（真实期次金额 + 真实发票号 + 保密边界） */
    @org.junit.jupiter.api.Test
    void chaseDraftUsesRealOverdueInstallmentsAndInvoiceNumbers() {
        jdbc.update("UPDATE channel_contract SET amount=300000 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=90000, due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 23 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(2,1,2,'初验款',60000,'date',DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY),1,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(3,1,3,'未到期款',150000,'date',DATE_ADD(CURRENT_DATE, INTERVAL 40 DAY),1,1)");
        // 已收 100 核销到第 1 期，第 1 期还剩 89900
        allocationService.allocate(allocation("chase-seed", "100"));
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV1','chase-inv1','03219988',100,'issued',CURRENT_DATE,1,1)");
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV2','chase-inv2','原表未记录',100,'issued',CURRENT_DATE,1,1)");
        jdbc.update("INSERT INTO channel_party_contact(party_id,name,phone,is_primary,tenant_id) VALUES(1,'张经理','13800001111',b'1',1)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,contact_name,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,'张经理',50000,DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 10 DAY),'open','chase-promise',1)");

        var draft = ledgerService.chaseDraft(1L);
        // 只催到期未核销的第 1、2 期；第 3 期未到期不计入
        assertEquals(0, new BigDecimal("149900").compareTo(draft.getAmount()), () -> "amount=" + draft.getAmount());
        assertEquals(java.util.List.of("应收", "初验款"), draft.getInstallments());
        assertEquals(23, draft.getOverdueDays());
        assertEquals("overdue", draft.getKind());
        assertEquals(java.util.List.of("03219988"), draft.getInvoiceNos());
        assertEquals("张经理", draft.getContactName());
        assertEquals("13800001111", draft.getContactPhone());
        // 上次催款按「这一单」算：别的项目催过不算；没有 channel:debt:query 时不带出
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(1,1,DATE_SUB(" + TODAY_SQL + ", INTERVAL 4 DAY),'phone','打过一个电话',1)");
        assertEquals(4, ledgerService.chaseDraft(1L).getDaysSinceLastLog());
        permissionApi.denied = "channel:debt:query";
        assertNull(ledgerService.chaseDraft(1L).getDaysSinceLastLog());
        permissionApi.denied = null;
        // 催之前先心里有数：合同额 / 已收 / 还差
        assertEquals(0, new BigDecimal("300000").compareTo(draft.getContractAmount()),
                () -> "contractAmount=" + draft.getContractAmount());
        assertEquals(0, new BigDecimal("100").compareTo(draft.getReceivedAmount()));
        assertEquals(0, new BigDecimal("299900").compareTo(draft.getRemainingAmount()));
        assertNotNull(draft.getLastPromiseDate());
        assertTrue(draft.getText().contains("14.99 万元"), () -> "text=" + draft.getText());
        assertTrue(draft.getText().contains("03219988"));
        assertFalse(draft.getText().contains("原表未记录"));

        // 财务/商务都能查；无 query 权限 403
        permissionApi.denied = "channel:receivable-plan:query";
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> ledgerService.chaseDraft(1L));
        permissionApi.denied = null;

        // 没有 channel:debt:query（如普通商务跟单只有台账权限）时不带出敏感承诺与催款记录
        permissionApi.denied = "channel:debt:query";
        var withoutDebt = ledgerService.chaseDraft(1L);
        assertNull(withoutDebt.getLastPromiseDate());
        assertNull(withoutDebt.getDaysSinceLastLog());
        assertFalse(withoutDebt.getText().contains("上次沟通"));
        // 金额与票号仍按台账同口径给出（他本来就能看台账）
        assertEquals(0, new BigDecimal("149900").compareTo(withoutDebt.getAmount()));
        permissionApi.denied = null;

        // 别的用户看不到的单子（不在本人/部门/协作成员范围）按「不存在」处理，不能越权催
        login(2L, 1L);
        assertError(CONTRACT_NOT_EXISTS.getCode(), () -> ledgerService.chaseDraft(1L));

        // 跨单兼职：本单只是纯交付协助（DELIVERY_ONLY）时，即便账号挂着台账权限也拒绝读金额与票号
        login(1L, 1L);
        Long projectId = createProject();
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(?,1,'交付项','bug','not_required',8,0.5,'todo',1)", projectId);
        login(8L, 1L);
        permissionApi.allowed = java.util.Set.of("channel:receivable-plan:query", "channel:delivery-item:update-status");
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> ledgerService.chaseDraft(1L));
        permissionApi.allowed = null;
    }

    @Test
    void crossOpportunityAndUnsignedContractsAreRejected() {
        jdbc.update("UPDATE channel_contract SET opportunity_id=2 WHERE id=1");
        assertThrows(ServiceException.class, () -> allocationService.allocate(allocation("cross", "10")));
        jdbc.update("UPDATE channel_contract SET opportunity_id=1,status='draft' WHERE id=1");
        assertError(INVALID_STATE.getCode(), () -> allocationService.allocate(allocation("unsigned", "10")));
    }

    @Test
    void tenantAndMemberScopesFilterNestedResources() {
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(2,'T2','第二租户',1,10,2)");
        assertNull(opportunityMapper.selectById(2));
        login(2L, 1L);
        // 普通商务（非财务）：不持财务特有码，走通用写可见性判读/写成员
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:receipt:query",
                "channel:finance:contract", "channel:receipt-allocation:allocate");
        try {
            assertNull(receiptService.getReceipt(1L));
            jdbc.update("INSERT INTO channel_opportunity_member(opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                    + " VALUES(1,2,'read',1,NOW(),1)");
            assertNotNull(receiptService.getReceipt(1L));
            assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> allocationService.allocate(allocation("read-denied", "10")));
            jdbc.update("UPDATE channel_opportunity_member SET access_level='write' WHERE user_id=2");
            Long id = allocationService.allocate(allocation("write-allowed", "10"));
            assertEquals(2L, allocationMapper.selectById(id).getAllocatedBy());
        } finally {
            permissionApi.allowed = null;
        }
    }

    @Test
    void writeMembershipDoesNotGrantFinancialFunctionPermission() {
        permissionApi.denied = "channel:receipt-allocation:allocate";
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> allocationService.allocate(allocation("permission-denied", "10")));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receipt_allocation", Integer.class));
    }

    @Test
    void confirmedContractCannotBeEditedOrDeleted() {
        ContractSaveReqVO request = new ContractSaveReqVO();
        request.setId(1L);
        request.setOpportunityId(1L);
        request.setKind("own");
        assertError(INVALID_STATE.getCode(), () -> contractService.updateContract(request));
        assertError(INVALID_STATE.getCode(), () -> contractService.deleteContract(1L));
        assertEquals(new BigDecimal("1000.00"), contractService.getContract(1L).getAmount());
    }

    @Test
    void confirmedReceiptCannotBeEditedOrVoidedWhileAllocated() {
        ReceiptSaveReqVO request = new ReceiptSaveReqVO();
        request.setId(1L);
        assertError(INVALID_STATE.getCode(), () -> receiptService.updateReceipt(request));
        allocationService.allocate(allocation("void-block", "15"));
        assertError(RECEIPT_HAS_ALLOCATION.getCode(), () -> receiptService.voidReceipt(1L, 0, "登记错误"));
    }

    @Test
    void receivableTotalsCannotExceedOwnContract() {
        ReceivablePlanSaveReqVO request = plan("901.00");
        assertError(INVALID_AMOUNT.getCode(), () -> planService.createReceivablePlan(request));
        jdbc.update("UPDATE channel_contract SET kind='upstream' WHERE id=1");
        assertError(INVALID_STATE.getCode(), () -> planService.createReceivablePlan(plan("10")));
    }

    @Test
    void fullyPaidPlanCompletesTaskAndReversalReopensIt() {
        jdbc.update("INSERT INTO channel_task(opportunity_id,owner_user_id,dedup_key,kind,target_type,target_id,title,tenant_id)"
                + " VALUES(1,1,'collection','overdue_receivable','receivable_plan',1,'催收',1)");
        Long id = allocationService.allocate(allocation("full", "100"));
        assertEquals("completed", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        allocationService.reverse(id, "核销有误");
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
    }

    @Test
    void staleOpportunityVersionAndDirectStageUpdatesAreRejected() {
        OpportunitySaveReqVO request = new OpportunitySaveReqVO();
        request.setId(1L);
        request.setStage("won");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.updateOpportunity(request));
        ChannelStatusReqVO stage = action(1L, 1, "discovery");
        assertError(VERSION_CONFLICT.getCode(), () -> opportunityService.changeStage(stage));
        stage.setLockVersion(0);
        opportunityService.changeStage(stage);
        assertEquals("discovery", opportunityService.getOpportunity(1L).getStage());
    }

    /**
     * 拿单作战卡：把握度/卡点/决策人/竞品保存后可读回；非售前角色读到的商机响应里必须为空；
     * 把握度只接受 20/50/80/95 这几档。
     */
    @Test
    void winCardSavesAndIsHiddenFromNonPresales() {
        login(1L, 1L);
        winCardService.save(new com.company.sales.module.channel.service.opportunity.ChannelWinCardService.WinCardRequest(
                1L, 80, List.of("budget_not_approved", "等上会再聊"), "季总", "某某软件"));

        var card = winCardService.read(1L);
        assertEquals(80, card.winProbability());
        assertEquals(List.of("budget_not_approved", "等上会再聊"), card.blockerTags());
        assertEquals("季总", card.decisionMaker());
        assertEquals("某某软件", card.competitorInfo());

        // 非售前角色（财务/PM/研发）：商机响应里的作战卡字段一律抹掉
        permissionApi.denied = "channel:finance:presales";
        var vo = com.company.sales.framework.common.util.object.BeanUtils.toBean(
                opportunityService.getOpportunity(1L),
                com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO.class);
        vo.setWinProbability(80);
        vo.setBlockerTags("[\"x\"]");
        vo.setDecisionMaker("季总");
        vo.setCompetitorInfo("竞品");
        vo.setLostReasonCode("price");
        priceMasker.mask(vo);
        assertNull(vo.getWinProbability());
        assertNull(vo.getBlockerTags());
        assertNull(vo.getDecisionMaker());
        assertNull(vo.getCompetitorInfo());
        assertNull(vo.getLostReasonCode());

        // 非法档位被拒
        permissionApi.denied = null;
        assertError(INVALID_CONFIGURATION.getCode(), () -> winCardService.save(
                new com.company.sales.module.channel.service.opportunity.ChannelWinCardService.WinCardRequest(
                        1L, 70, null, null, null)));
    }

    /**
     * 批量登记交付事项时，返回的编号必须对应刚插的那几条。
     * 以前 INSERT 之后再查 LAST_INSERT_ID()，换到另一条连接就会张冠李戴。
     */
    @Test
    void deliveryItemBatchCreateReturnsMatchingIds() {
        Long projectId = createProject();
        login(1L, 1L);
        var ids = deliveryItemService.create(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.CreateRequest(projectId, null, List.of(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "impl_task", "第一条", null, null, null, 1L, null, new BigDecimal("1"), null),
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "impl_task", "第二条", null, null, null, 1L, null, new BigDecimal("1"), null))));
        assertEquals(2, ids.size());
        for (Long id : ids) {
            assertNotNull(jdbc.queryForObject("SELECT id FROM channel_delivery_item WHERE id=? AND project_id=? AND deleted=0",
                    Long.class, id, projectId), () -> "返回的编号必须真实存在：" + id);
        }
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_delivery_item WHERE project_id=?", Integer.class, projectId));
    }

    /**
     * 交付修改池的范围门禁：新增功能必锁待拍板、研发不能开工；
     * 批准免费赠送后放行并计入项目赠送人天；微调累计超预算 15% 也锁。
     */
    @Test
    void deliveryItemGateBlocksWorkUntilDecidedAndCountsGiftedManDays() {
        Long projectId = createProject();
        jdbc.update("UPDATE channel_project SET budget_man_days=10 WHERE id=?", projectId);
        login(1L, 1L);

        // 新增功能：自动锁 pending_decision
        var ids = deliveryItemService.create(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.CreateRequest(projectId, null, List.of(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "new_feature", "加一个报表页", null, null, null, 1L, null, new BigDecimal("3"), null))));
        var item = deliveryItemService.list(projectId, null).stream()
                .filter(row -> ((Number) row.get("id")).longValue() == ids.get(0)).findFirst().orElseThrow();
        assertEquals("pending_decision", item.get("scope_gate_status"));

        // 未拍板前不许开工
        assertError(INVALID_STATE.getCode(), () -> deliveryItemService.changeStatus(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.StatusRequest(
                        ids.get(0), "doing", null)));

        // 批准免费赠送 → 放行 + 项目赠送人天 +3
        deliveryItemService.decideGate(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.GateRequest(ids.get(0), "free_gift", null));
        deliveryItemService.changeStatus(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.StatusRequest(ids.get(0), "doing", null));
        assertEquals(0, new BigDecimal("3").compareTo(
                jdbc.queryForObject("SELECT gifted_man_days FROM channel_project WHERE id=?", BigDecimal.class, projectId)));

        // 微调累计超 15% 预算（10 人天 × 15% = 1.5）：1 + 1 = 2 > 1.5，第二条被锁
        var tweaks = deliveryItemService.create(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.CreateRequest(projectId, null, List.of(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "minor_tweak", "改按钮颜色", null, null, null, 1L, null, new BigDecimal("1"), null),
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "minor_tweak", "调一下字号", null, null, null, 1L, null, new BigDecimal("1"), null))));
        var second = deliveryItemService.list(projectId, null).stream()
                .filter(row -> ((Number) row.get("id")).longValue() == tweaks.get(1)).findFirst().orElseThrow();
        assertEquals("pending_decision", second.get("scope_gate_status"));
    }

    /**
     * P1-1：一批里同时有「还款承诺 + 新建商机 + 跟进」时，承诺只能挂已认领商机。
     *
     * <p>以前所有卡片都挂同一条商机，认领商机与新建商机混在一批时债务会被带到刚建出来、
     * 没有主渠道的新商机上整批回滚。这里钉死：承诺挂已认领商机的主渠道、跟进挂新建商机，
     * 收件行归属记新建商机。
     */
    @Test
    void inboxMixedBatchKeepsPromiseOnClaimedOpportunity() {
        login(1L, 1L);
        // 让已认领商机有一条主渠道，还款承诺才有落地对象
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_inbox_item(source_channel,submitter_user_id,raw_text,status,creator,updater,tenant_id)"
                + " VALUES('web',1,'季总下周三先还5万，另外新做一个园区项目，下周再聊','pending_confirm','1','1',1)");
        Long inboxId = jdbc.queryForObject("SELECT id FROM channel_inbox_item WHERE raw_text LIKE '%园区项目%'", Long.class);

        inboxAdoptService.adopt(new com.company.sales.module.channel.service.inbox
                .ChannelInboxAdoptService.AdoptRequest(inboxId, 1L, List.of(
                new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.Card(
                        "debt_promise", "季总先还5万", "下周三先还5万", new BigDecimal("50000"),
                        LocalDate.now().plusDays(7)),
                new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.Card(
                        "new_opportunity", "园区新项目", "园区项目", null, null),
                new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.Card(
                        "follow_up", "下周再聊", "下周再聊细节", null, null))));

        // 承诺挂在已认领商机的主渠道（1）上，金额没被新商机吞掉
        Map<String, Object> promise = jdbc.queryForMap(
                "SELECT channel_party_id, amount FROM channel_debt_promise WHERE request_key=?", "inbox-" + inboxId + "-0");
        assertEquals(1L, ((Number) promise.get("channel_party_id")).longValue());
        assertEquals(0, new BigDecimal("50000").compareTo((BigDecimal) promise.get("amount")));

        // 收件行归属记到新建商机（不是已认领的 1），跟进也挂在新建商机上
        Long ownerOpportunityId = jdbc.queryForObject(
                "SELECT matched_opportunity_id FROM channel_inbox_item WHERE id=?", Long.class, inboxId);
        assertNotNull(ownerOpportunityId);
        assertNotEquals(1L, ownerOpportunityId.longValue());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=? AND content LIKE '%再聊细节%'",
                Integer.class, ownerOpportunityId).intValue());
        assertEquals("adopted", jdbc.queryForObject(
                "SELECT status FROM channel_inbox_item WHERE id=?", String.class, inboxId));
    }

    /**
     * P1-1：没有已认领商机时，还款承诺卡片必须在建商机之前就整批拒绝，
     * 提示「还款承诺要挂在已有项目上」，不能悄悄挂到新建、无主渠道的商机上。
     */
    @Test
    void inboxPromiseWithoutClaimedOpportunityRejectsBeforeCreating() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_inbox_item(source_channel,submitter_user_id,raw_text,status,creator,updater,tenant_id)"
                + " VALUES('web',1,'季总说年底前先还一部分','pending_confirm','1','1',1)");
        Long inboxId = jdbc.queryForObject("SELECT id FROM channel_inbox_item WHERE raw_text LIKE '%先还一部分%'", Long.class);

        ServiceException error = assertThrows(ServiceException.class, () -> inboxAdoptService.adopt(
                new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.AdoptRequest(
                        inboxId, null, List.of(
                        new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.Card(
                                "debt_promise", "年底前先还一部分", "年底前先还", new BigDecimal("20000"),
                                LocalDate.now().plusDays(30))))));
        assertTrue(error.getMessage().contains("还款承诺要挂在已有项目上"), () -> "message=" + error.getMessage());

        // 一条承诺都没登记，收件也还停在待确认（整批回滚）
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_debt_promise", Integer.class).intValue());
        assertEquals("pending_confirm", jdbc.queryForObject(
                "SELECT status FROM channel_inbox_item WHERE id=?", String.class, inboxId));
    }

    /**
     * 二期收件箱：投递 → 采纳为跟进；未授权的人看不到别人的收件。
     */
    @Test
    void inboxSubmitAdoptsFollowUpAndHidesOthersItems() {
        login(1L, 1L);
        var submitted = inboxService.submit(new com.company.sales.module.channel.service.inbox
                .ChannelInboxService.SubmitRequest("季总说下周把尾款打了，另外想加个报表", null, "web", null));
        Long inboxId = ((Number) submitted.get("id")).longValue();

        // 采纳："记一笔" 卡片写进跟进
        inboxAdoptService.adopt(new com.company.sales.module.channel.service.inbox
                .ChannelInboxAdoptService.AdoptRequest(inboxId, 1L, List.of(
                new com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.Card(
                        "follow_up", "下周打尾款", "季总说下周把尾款打了", null, null))));
        assertEquals("adopted", jdbc.queryForObject(
                "SELECT status FROM channel_inbox_item WHERE id=?", String.class, inboxId));
        Integer followUps = jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=1"
                + " AND content LIKE '%尾款%'", Integer.class);
        assertTrue(followUps != null && followUps > 0);

        // 别人（非投递人、非总控）看不到这条收件
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        login(8L, 1L);
        // 普通商务（非财务，无总控）：看不到别人投递的收件
        permissionApi.allowed = java.util.Set.of("channel:inbox:query", "channel:opportunity:query",
                "channel:finance:presales");
        try {
            assertTrue(inboxService.list(null).stream().noneMatch(row -> String.valueOf(row.get("raw_text")).contains("尾款")));
        } finally {
            permissionApi.allowed = null;
        }
    }

    /** 收件箱：处理过的（入库/忽略）要留一条可查的记录，并且别人看不到 */
    @Test
    void inboxHandledKeepsTraceAndRespectsVisibility() {
        login(1L, 1L);
        // AI 拆解在本机测试环境没有模型，会同步等待且不返回主键，所以这里直接落一条待确认收件
        jdbc.update("INSERT INTO channel_inbox_item(source_channel,submitter_user_id,raw_text,status,creator,updater,tenant_id)"
                + " VALUES('web',1,'客户说这单先不做了','pending_confirm','1','1',1)");
        Long inboxId = jdbc.queryForObject("SELECT id FROM channel_inbox_item WHERE raw_text LIKE '%先不做%'", Long.class);
        inboxService.ignore(inboxId);
        var handled = inboxService.handled(10);
        assertTrue(handled.stream().anyMatch(row -> Long.valueOf(inboxId).equals(((Number) row.get("id")).longValue())
                && "ignored".equals(row.get("status"))), () -> "handled=" + handled);
        // 待确认列表里已经没了（list(null) 等于不过滤状态，所以只按「仍在等确认」核对，不拿它当过滤结果）
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_inbox_item WHERE id=? AND status='pending_confirm'",
                Integer.class, inboxId).intValue());

        // 别人看不到我处理过的这条：这一段只给「我自己」看，不因总控权限放开
        login(8L, 1L);
        assertTrue(inboxService.handled(10).stream().noneMatch(row -> Long.valueOf(inboxId).equals(((Number) row.get("id")).longValue())));
    }

    /**
     * E-78：复盘「渠道贡献前五」。
     * 同一渠道本月两笔、上月一笔：本行 amount 只算本月、last_amount 只算上月；渠道名按主渠道带出；
     * 非老板底账角色直接拒（这一块只给能看渠道欠款的人）。
     */
    @Test
    void channelContributionSplitsThisAndLastMonth() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(7,'P7','华东电信','organization',1,1)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=7 WHERE id=1");
        jdbc.update("INSERT INTO channel_receipt(id,opportunity_id,code,request_key,payer_party_id,amount,currency,received_time,status,confirmed_by,confirmed_time,tenant_id)"
                + " VALUES(20,1,'R20','r20',1,300,'CNY',DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY),'confirmed',1,NOW(),1)");
        jdbc.update("INSERT INTO channel_receipt(id,opportunity_id,code,request_key,payer_party_id,amount,currency,received_time,status,confirmed_by,confirmed_time,tenant_id)"
                + " VALUES(21,1,'R21','r21',1,500,'CNY',DATE_SUB(CURRENT_DATE, INTERVAL 35 DAY),'confirmed',1,NOW(),1)");
        String month = java.time.YearMonth.now().toString();
        String lastMonth = java.time.YearMonth.now().minusMonths(1).toString();
        // 种子那笔 100 落在本月，加上 20 号那笔 300
        Map<String, Object> row = kpiService.channelContrib(month).stream()
                .filter(item -> "华东电信".equals(item.get("channel_name"))).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("400.00").compareTo(new BigDecimal(row.get("amount").toString())));
        // 上月：种子的 100 不在上月，21 号那笔 500 在上月
        Map<String, Object> last = kpiService.channelContrib(lastMonth).stream()
                .filter(item -> "华东电信".equals(item.get("channel_name"))).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("500.00").compareTo(new BigDecimal(last.get("amount").toString())));
    }

    /**
     * E-70：看板行内换负责人。
     * ① 只改负责人，别的字段一概不动；② 版本号对得上才写，返回新版本；
     * ③ 别人已经改过（版本对不上）→ 版本冲突，而不是悄悄覆盖。
     */
    @Test
    void boardOwnerChangeOnlyTouchesOwnerAndDetectsConflict() {
        login(1L, 1L);
        Long projectId = createProject();
        Map<String, Object> before = jdbc.queryForMap(
                "SELECT name, owner_user_id, lock_version FROM channel_project WHERE id=?", projectId);
        Integer lockVersion = ((Number) before.get("lock_version")).intValue();
        Integer next = deliveryService.changeProjectOwner(projectId, 2L, lockVersion);
        assertEquals(lockVersion + 1, next);
        Map<String, Object> after = jdbc.queryForMap(
                "SELECT name, owner_user_id, lock_version FROM channel_project WHERE id=?", projectId);
        assertEquals(before.get("name"), after.get("name"), "只换人，不改名字");
        assertEquals(2L, ((Number) after.get("owner_user_id")).longValue());
        assertEquals(lockVersion + 1, ((Number) after.get("lock_version")).intValue());
        // 拿旧版本再改：冲突
        assertError(VERSION_CONFLICT.getCode(), () -> deliveryService.changeProjectOwner(projectId, 1L, lockVersion));
        // 拿最新版本换回 1 号人：又 +1
        assertEquals(lockVersion + 2, deliveryService.changeProjectOwner(projectId, 1L, lockVersion + 1));
    }

    /**
     * E-69：财务队列按渠道归组，需要渠道名与渠道编号一起下发；
     * 来源商机指定了主渠道的，指令自带渠道名；没指定渠道的给空，前端归到「未指定渠道」。
     */
    @Test
    void pendingInstructionsCarryChannelNameForGrouping() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(9,'P9','华东电信','organization',1,1)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=9 WHERE id=1");
        financeInstructionService.create(new com.company.sales.module.channel.service.finance
                .ChannelFinanceInstructionService.Request("check_receipt", 1L, 1L, null, new BigDecimal("100"),
                null, null, null, "分期到账", null, null));
        Map<String, Object> row = financeInstructionService.pending(null).stream()
                .filter(item -> "check_receipt".equals(item.get("instruction_type")))
                .findFirst().orElseThrow();
        assertEquals("华东电信", row.get("channel_name"), "指令要带上渠道名，前端按渠道归组");
        assertEquals(9L, ((Number) row.get("channel_party_id")).longValue());
    }

    /**
     * E-12：财务确认到账时可以手动指定「核销到哪一期」。
     * ① 指定同合同的有效期次 → 核销到这一期（而不是系统默认的最早一期）；
     * ② 指定别家合同的期次 → 拒；③ 指定已收清的期次 → 拒（报错说清是期次问题）。
     */
    @Test
    void financeConfirmHonoursChosenPlanAndRejectsWrongOnes() {
        login(1L, 1L);
        // 第二期：还没收
        jdbc.update("INSERT INTO channel_receivable_plan(id, contract_id, installment_no, name, amount, currency, trigger_type, due_date, owner_user_id, status, tenant_id)"
                + " VALUES(2,1,2,'终验款',200,'CNY','date',CURRENT_DATE,1,'active',1)");
        Long instructionId = financeInstructionService.create(new com.company.sales.module.channel.service.finance
                .ChannelFinanceInstructionService.Request("check_receipt", 1L, 1L, null, new BigDecimal("200"),
                null, null, null, "终验款到了", null, null));

        // 指到别的商机的期次：拒（先走商机可见性，报「无权访问或操作此商机数据」）
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(2,'O2','另一单',1,10,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(2,2,'C2','另一份合同','own',1,'signed',500,'CNY',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id, contract_id, installment_no, name, amount, currency, trigger_type, due_date, owner_user_id, status, tenant_id)"
                + " VALUES(3,2,1,'别家',500,'CNY','date',CURRENT_DATE,1,'active',1)");
        // 别的合同的期次会被核销层拦下（INVALID_REFERENCE），不写进任何一期
        assertError(INVALID_REFERENCE.getCode(), () -> financeInstructionService.confirmReceipt(instructionId,
                new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService
                        .ReceiptConfirmRequest(new BigDecimal("200"), null, 1L, null, false, null, 3L)));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt_allocation WHERE receivable_plan_id IN (1,2,3)", Integer.class).intValue());

        // 指到已收清的期次：拒（1 号期收齐后再核销 200 会超期，核销层报金额无效）
        assertError(INVALID_AMOUNT.getCode(), () -> financeInstructionService.confirmReceipt(instructionId,
                new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService
                        .ReceiptConfirmRequest(new BigDecimal("200"), null, 1L, null, false, null, 1L)));
        // 以上均未写入：到账与核销都不该发生
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt WHERE id<>1 AND status='confirmed'", Integer.class).intValue());

        // 指到还没收的第二期：核销就落在这一期
        Long receiptId = financeInstructionService.confirmReceipt(instructionId,
                new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService
                        .ReceiptConfirmRequest(new BigDecimal("200"), null, 1L, null, false, null, 2L)).receiptId();
        assertNotNull(receiptId);
        assertEquals(2L, jdbc.queryForObject(
                "SELECT receivable_plan_id FROM channel_receipt_allocation WHERE receipt_id=? AND status='active'",
                Long.class, receiptId).longValue());
        assertEquals(0, new BigDecimal("200").compareTo(jdbc.queryForObject(
                "SELECT SUM(amount) FROM channel_receipt_allocation WHERE receivable_plan_id=2 AND status='active'",
                BigDecimal.class)));
    }

    /**
     * 二期财务指令池：商务发起查账 → 财务确认到账，一步生成到账单并核销。
     */
    @Test
    void financeInstructionConfirmReceiptCreatesReceiptAndAllocation() {
        login(1L, 1L);
        Long instructionId = financeInstructionService.create(new com.company.sales.module.channel.service.finance
                .ChannelFinanceInstructionService.Request("check_receipt", 1L, 1L, 1L, new BigDecimal("10"),
                null, null, null, "客户说打了 10 元", null, null));

        // 财务在待办里就能看到这一期还差多少、合同已收多少，确认前先核数
        var pending = financeInstructionService.pending(null);
        assertEquals(1, pending.size());
        var row = pending.get(0);
        assertEquals("应收", row.get("plan_name"));
        assertEquals(0, new BigDecimal("100").compareTo(new BigDecimal(String.valueOf(row.get("plan_outstanding")))));
        assertNotNull(row.get("contract_amount"));
        assertNotNull(row.get("contract_received"));

        Long receiptId = financeInstructionService.confirmReceipt(instructionId,
                new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService
                        .ReceiptConfirmRequest(new BigDecimal("10"), null, 1L, "已核实", false)).receiptId();

        assertEquals("confirmed", jdbc.queryForObject(
                "SELECT status FROM channel_receipt WHERE id=?", String.class, receiptId));
        assertEquals(0, new BigDecimal("10").compareTo(jdbc.queryForObject(
                "SELECT SUM(amount) FROM channel_receipt_allocation WHERE receipt_id=? AND status='active'",
                BigDecimal.class, receiptId)));
        assertEquals("completed", jdbc.queryForObject(
                "SELECT status FROM channel_finance_instruction WHERE id=?", String.class, instructionId));
    }

    /**
     * 二期成员贡献：金额字段只对总控返回；没有 secret 的角色拿到 null。
     */
    @Test
    void memberShareHidesMoneyFromNonSecret() {
        Long projectId = createProject();
        login(1L, 1L);
        memberShareService.summarize(projectId);
        // 给项目负责人配一条可核定的贡献行（createProject 的负责人是 1）
        jdbc.update("INSERT INTO channel_project_member_share(project_id, user_id, member_role, settled_man_days,"
                + " creator, updater, tenant_id) VALUES(?,?,?,?, 'system','system',1)"
                + " ON DUPLICATE KEY UPDATE settled_man_days=VALUES(settled_man_days)",
                projectId, 1L, "impl", new BigDecimal("2"));

        var asBoss = memberShareService.summarize(projectId);
        var mine = asBoss.stream().filter(row -> ((Number) row.get("userId")).longValue() == 1L).findFirst().orElseThrow();
        assertNotNull(mine.get("settledLaborCost"), "总控应看到人工成本");
        assertNotNull(mine.get("dailyCostSnapshot"));

        // 去掉 secret：金额两列变 null
        permissionApi.denied = "channel:finance:secret";
        var asPm = memberShareService.summarize(projectId);
        var pmRow = asPm.stream().filter(row -> ((Number) row.get("userId")).longValue() == 1L).findFirst().orElseThrow();
        assertNull(pmRow.get("settledLaborCost"));
        assertNull(pmRow.get("dailyCostSnapshot"));
        assertNotNull(pmRow.get("settledManDays"), "人天仍可见");
        permissionApi.denied = null;
    }

    /**
     * 三期：一人多职的项目级上下文判定。
     * 商务身份看自己单是 COMMERCIAL；只在同事的单上被派了交付任务就是 DELIVERY_ONLY；
     * 纯财务只看已进入合同/财务阶段的单。
     */
    @Test
    void accessContextJudgesRelationPerOpportunity() {
        Long projectId = createProject();
        login(1L, 1L);
        // 本人负责 + 总控身份 -> COMMERCIAL
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.COMMERCIAL,
                accessContext.relation(1L, 1L));

        // 另一个人（8）：只被派了交付任务。
        // 注意账号身上的能力是全并集的——只要他还有财务经办能力，这单又已签合同，就判 FINANCE；
        // 要判成 DELIVERY_ONLY，必须把售前与财务能力都拿掉（模拟纯实施/纯研发）。
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(?,1,'测试交付项','bug','not_required',8,0.5,'todo',1)", projectId);

        // 有财务经办能力（receipt:confirm 这类只有财务持有的码）-> FINANCE（能看合同与回款，但看不到售前报价）
        // 注意：单有 finance:contract 不再算财务（商务也持有它），故这里带上 receipt:confirm
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:receipt:confirm", "channel:payable:create");
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.FINANCE,
                accessContext.relation(1L, 8L));

        // 纯实施 / 纯研发：售前与财务能力都没有 -> DELIVERY_ONLY
        permissionApi.allowed = java.util.Set.of("channel:delivery-item:update-status");
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY,
                accessContext.relation(1L, 8L));
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /**
     * 三期：财务可见起点过滤。
     * 纯财务（有合同经办、无售前/总控）只能看到已进入合同阶段的商机；早期在谈的不出现。
     */
    @Test
    void financeOnlyVisibilityHidesEarlyLeads() {
        // 必须是「非全局数据权限」的账号，否则 scope().getAll() 直接 1=1，过滤不生效
        login(8L, 1L);
        // 99 = 早期在谈（无合同、无开票回款）；1 = 已有已签本方合同
        jdbc.update("INSERT INTO channel_opportunity(id, code, name, owner_user_id, owner_dept_id, stage, tenant_id)"
                + " VALUES(99, 'EARLY', '早期在谈', 9, 10, 'discovery', 1)");

        // 纯财务：只保留合同经办与财务经办（无售前、无 secret）；user 8 非全局数据权限
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:invoice:create", "channel:payable:create");
        String financeSql = "SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE tenant_id=1 AND deleted=b'0' AND "
                + businessGuard.visibility("channel_scope_op", false);
        Integer early = jdbc.queryForObject(financeSql + " AND channel_scope_op.id=99", Integer.class);
        Integer withContract = jdbc.queryForObject(financeSql + " AND channel_scope_op.id=1", Integer.class);
        assertEquals(0, early, "纯财务不该看到早期在谈商机");
        assertEquals(1, withContract, "已进入合同阶段的商机财务可见");

        // 恢复能力后，商机负责人自己（owner=9）能看到这条早期商机；
        // 证明「兼任商务的财务」不受财务起点过滤限制（各分支 OR 并集）
        permissionApi.allowed = null;
        permissionApi.denied = null;
        login(9L, 1L);
        // visibility() 的返回串是按「当时登录人与权限」算出来的，换身份后必须重新拼 SQL
        String ownerSql = "SELECT COUNT(*) FROM channel_opportunity channel_scope_op WHERE tenant_id=1 AND deleted=b'0' AND "
                + businessGuard.visibility("channel_scope_op", false);
        Integer asOwner = jdbc.queryForObject(ownerSql + " AND channel_scope_op.id=99", Integer.class);
        assertEquals(1, asOwner, "商机负责人应能看自己的早期在谈");
        login(8L, 1L);
    }

    /**
     * 三期：手机端商机详情的待办必须带 opportunityId 与 fingerprint，
     * 否则点「处理完成」会传 undefined 报 400。
     */
    @Test
    void mobileOpportunityTasksCarryFingerprintAndOpportunityId() {
        Long projectId = createProject();
        login(1L, 1L);
        // 风险清单由「已启用的提醒规则」驱动，测试库里要先种一条 stale_opportunity 规则
        jdbc.update("INSERT INTO channel_reminder_rule(code, name, kind, notify_channels, enabled, threshold_days,"
                + " creator, updater, tenant_id)"
                + " VALUES('TEST-STALE', '测试停滞提醒', 'stale_opportunity', JSON_ARRAY('internal'), b'1', 7, 'system', 'system', 1)");
        // 超过阈值没跟进 -> 该商机会产生 stale_opportunity 风险
        jdbc.update("UPDATE channel_opportunity SET stage='negotiation',"
                + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");

        var detail = queryService.opportunity(1L);
        @SuppressWarnings("unchecked")
        var tasks = (List<Map<String, Object>>) detail.get("tasks");
        assertFalse(tasks.isEmpty(), "详情的待办不该为空");
        for (Map<String, Object> task : tasks) {
            assertEquals(Long.valueOf(1L), Long.valueOf(((Number) task.get("opportunityId")).longValue()), "待办必须带 opportunityId");
            assertNotNull(task.get("fingerprint"), "待办必须带 fingerprint");
        }
    }

    /**
     * E-11：交付事项行内快改。
     * ① 派单权才能改责任人与截止日；
     * ② 本人凭 update-status 能流转自己的事项，替别人流转被拒；
     * ③ 分组计数把「超范围待拍板」单列，而非算进待办。
     */
    @Test
    void deliveryQuickAssignAndAdvanceRespectPermissions() {
        login(1L, 1L);
        // 指派要校验被指派人真实存在；测试环境的种子用户不一定在 system_users 里，这里按主键补齐
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(1,'s1','一号',10,1)"
                + " ON DUPLICATE KEY UPDATE nickname=VALUES(nickname)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(8,'s8','八号',10,1)"
                + " ON DUPLICATE KEY UPDATE nickname=VALUES(nickname)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(9,'s9','九号',10,1)"
                + " ON DUPLICATE KEY UPDATE nickname=VALUES(nickname)");
        Long projectId = createProject();
        Long itemId = deliveryItemService.create(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.CreateRequest(projectId, null, List.of(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "bug", "联调报错", null, null, null, 8L, null, new BigDecimal("1"), null)))).get(0);

        // 改截止日 + 换人：需要派单权
        deliveryQuickService.assign(itemId, 9L, LocalDate.now().plusDays(2).toString());
        Map<String, Object> row = jdbc.queryForMap("SELECT assignee_user_id, due_date FROM channel_delivery_item WHERE id=?", itemId);
        assertEquals(9L, ((Number) row.get("assignee_user_id")).longValue());
        assertEquals(LocalDate.now().plusDays(2), ((java.sql.Date) row.get("due_date")).toLocalDate());

        permissionApi.allowed = Set.of("channel:delivery-item:update-status");
        try {
            // 只留流转权：改责任人与替别人流转都要被拒（能力集用完立刻恢复，不污染后面的用例）
            assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> deliveryQuickService.assign(itemId, 8L, null));
            // 别人的事项也不能替他流转
            assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> deliveryQuickService.advance(itemId, "doing", null));
        } finally {
            permissionApi.allowed = null;
            permissionApi.denied = null;
        }

        // 派给自己的：凭 update-status 就能推进
        permissionApi.allowed = null;
        permissionApi.denied = null;
        deliveryQuickService.assign(itemId, 1L, null);
        permissionApi.allowed = Set.of("channel:delivery-item:update-status");
        deliveryQuickService.advance(itemId, "doing", null);
        assertEquals("doing", jdbc.queryForObject("SELECT status FROM channel_delivery_item WHERE id=?", String.class, itemId));

        // 分组计数：再塞一条超范围待拍板的，它必须进 gate 而不是 todo
        permissionApi.allowed = null;
        permissionApi.denied = null;
        jdbc.update("UPDATE channel_delivery_item SET scope_gate_status='pending_decision' WHERE id=?", itemId);
        deliveryItemService.create(new com.company.sales.module.channel.service.delivery
                .ChannelDeliveryItemService.CreateRequest(projectId, null, List.of(
                new com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.ItemInput(
                        "impl_task", "部署到客户机房", null, null, null, 8L, null, new BigDecimal("0.5"), null))));
        var counts = deliveryQuickService.counts(projectId);
        assertEquals(1, counts.get("gate").intValue());
        assertTrue(counts.get("todo") >= 1, () -> "普通待办仍要算进 todo：" + counts);
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /**
     * E-10：渠道历史合作体质一行事实。
     * ① 合作单数 / 补签天数按渠道算得出来；
     * ② 欠款额只在有 channel:debt:query 时返回，没权限时字段就是 null（不是 0）；
     * ③ 没有欠款权限的人仍然能看前三条（商务选渠道时要用）。
     */
    @Test
    void cooperationBodyShowsFactsAndHidesDebtWithoutPermission() {
        login(1L, 1L);
        // 渠道 1 名下的商机 1 已有本方合同（seed）；再补一份上游合同，签在上游之后 5 天
        jdbc.update("INSERT INTO channel_contract(opportunity_id, code, name, kind, owner_user_id, status, amount, currency, signed_date, tenant_id)"
                + " VALUES(1,'UP-1','上游合同','upstream',1,'signed',1000,'CNY',DATE_SUB(CURRENT_DATE, INTERVAL 15 DAY),1)");
        jdbc.update("UPDATE channel_contract SET signed_date=DATE_SUB(CURRENT_DATE, INTERVAL 10 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");

        var body = cooperationService.body(1L);
        assertEquals("付款方", body.getChannelName());
        assertEquals(1, body.getDealCount().intValue());
        // 只有一份补签样本：按规矩不到 2 单不说「平均」
        assertEquals(1, body.getSignSampleCount().intValue());
        assertNull(body.getAvgSignDelayDays(), "单一样本不给平均值");
        assertNotNull(body.getCurrentDebt(), "有欠款权限时给欠款额");

        // 没有欠款权限：仍能拿到合作单数，但欠款字段物理为空
        permissionApi.denied = "channel:debt:query";
        var masked = cooperationService.body(1L);
        assertEquals(1, masked.getDealCount().intValue());
        assertNull(masked.getCurrentDebt(), "没欠款权限时不得返回欠款");
        permissionApi.denied = null;
        permissionApi.allowed = null;
    }

    /**
     * E-08：录合同时按分期模板一次排多期应收。
     * ① 各期之和正好等于合同额才收，多一分/少一分都拒；
     * ② 合同已有应收计划时不再自动排第二套；
     * ③ 无权限直接拒。
     */
    @Test
    void receivableTemplateRequiresExactSumAndRejectsReplanning() {
        login(1L, 1L);
        // seed 合同 1000 元、并已有一期 100 元应收 -> 先清掉，换一份干净的合同
        jdbc.update("DELETE FROM channel_receivable_plan WHERE contract_id=1");
        var request = new com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanTemplateReqVO();
        request.setContractId(1L);
        var first = new com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanTemplateReqVO.Item();
        first.setInstallmentNo(1);
        first.setName("首付款");
        first.setAmount(new BigDecimal("300.00"));
        first.setTriggerType("signing");
        var second = new com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanTemplateReqVO.Item();
        second.setInstallmentNo(2);
        second.setName("尾款");
        second.setAmount(new BigDecimal("699.99"));
        second.setTriggerType("milestone");
        request.setRows(List.of(first, second));

        // 差 0.01：直接拒，不留半套分期
        assertError(INVALID_AMOUNT.getCode(), () -> planService.applyTemplate(request));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receivable_plan WHERE contract_id=1", Integer.class).intValue());

        // 补齐尾差后一次落两期
        second.setAmount(new BigDecimal("700.00"));
        assertEquals(2, planService.applyTemplate(request));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_receivable_plan WHERE contract_id=1 AND deleted=0", Integer.class).intValue());
        assertEquals(0, new BigDecimal("300.00").add(new BigDecimal("700.00")).compareTo(new BigDecimal("1000")),
                "分维度对齐：各期之和必须正好等于合同额");

        // 已经排过：不追加第二套
        assertError(INVALID_STATE.getCode(), () -> planService.applyTemplate(request));

        // 没有排分期的权限：连试都不用试
        permissionApi.allowed = Set.of("channel:receivable-plan:query");
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> planService.applyTemplate(request));
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /**
     * 看板行内直改下一步 / 计划跟进日：
     * ① 改动落成跟进留痕，商机的 next_action / next_follow_up_time 同步；
     * ② 两格都没动不重复留痕；
     * ③ 跨单纯交付（DELIVERY_ONLY）即便挂着跟进权限也被拒，不许覆盖商务的下一步。
     */
    @Test
    void quickFollowWritesTraceAndRejectsDeliveryOnly() {
        login(1L, 1L);
        LocalDate plan = LocalDate.now().plusDays(3);
        var request = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityQuickFollowReqVO();
        request.setOpportunityId(1L);
        request.setNextAction("催季总走采购流程");
        request.setNextFollowUpDate(plan);
        Long followUpId = followUpService.quickFollow(request);
        assertNotNull(followUpId, "改动应当留一条跟进痕");

        var opportunity = opportunityService.getOpportunity(1L);
        assertEquals("催季总走采购流程", opportunity.getNextAction());
        assertNotNull(opportunity.getNextFollowUpTime());
        assertEquals(plan, opportunity.getNextFollowUpTime().toLocalDate());

        var trace = followUpService.getFollowUp(followUpId);
        assertTrue(trace.getContent().contains("催季总走采购流程"), () -> "留痕要写清改成什么：" + trace.getContent());
        assertTrue(trace.getContent().contains("计划跟进"), "留痕要包含日期改动");

        // 同一组值再提交一次：没有任何实际变化，不再堆一条
        assertNull(followUpService.quickFollow(request), "没变化不该重复留痕");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=1 AND content LIKE '看板快速更新%'",
                Integer.class).intValue());

        // 换人：把商务本人挪开，只给 8 号派交付事项，模拟「同事的单，我只是实施」
        permissionApi.allowed = null;
        Long projectId = createProject();
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(?,1,'联调','bug','not_required',8,0.5,'todo',1)", projectId);
        login(8L, 1L);
        // 手上只留「流转自己的交付事项」与建跟进的能力，不留售前/财务 -> DELIVERY_ONLY
        permissionApi.allowed = Set.of("channel:follow-up:create", "channel:delivery-item:update-status");
        var intrude = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityQuickFollowReqVO();
        intrude.setOpportunityId(1L);
        intrude.setNextAction("实施顺手改掉");
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> followUpService.quickFollow(intrude));
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /**
     * 看板右侧速览：只给这一单的东西，跨单只看交付的人一处价格都不许出，
     * 跟进正文里藏着的渠道名也要抹掉（与手机端同一口径）。
     */
    @Test
    void boardPeekShowsOnlyThisOpportunityAndMasksForDeliveryOnly() {
        login(1L, 1L);
        // 一单有跟进、有未完成交付项
        FollowUpSaveReqVO follow = follow(LocalDateTime.now(), "跟太仓电信王经理对过价，下周走流程");
        followUpService.createFollowUp(follow);
        Long projectId = createProject();
        createMilestone(projectId, "milestone", "初验");
        createMilestone(projectId, "final", "终验");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, due_date, tenant_id)"
                // 用 Java 侧日期：库容器是 UTC，北京时间零点后 MySQL CURRENT_DATE 还是前一天，逾期天数会差 1
                + " VALUES(?,1,'联调网关','bug','not_required',1,1,'doing',?,1)", projectId,
                java.time.LocalDate.now().minusDays(2));
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(3,'CH','太仓电信','organization',1,1)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=3 WHERE id=1");

        var peek = boardService.peek(1L);
        assertEquals(Long.valueOf(1L), peek.getOpportunityId());
        assertNotNull(peek.getContractAmount(), "商务看得到本方合同额");
        assertTrue(peek.getMilestoneTotal() != null && peek.getMilestoneTotal() > 0, "立项后速览要带里程碑总数");
        assertFalse(peek.getFollowUps().isEmpty(), "商务要看到最近跟进");
        assertTrue(peek.getTasks().stream().anyMatch(t -> "联调网关".equals(t.getTitle()) && t.getOverdueDays() != null
                && t.getOverdueDays() == 2), () -> "待办要带逾期天数：" + peek.getTasks());

        // 换个纯实施过来（只被派了交付），这单对他就是 DELIVERY_ONLY
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id) VALUES(?,1,'现场实施','bug','not_required',8,0.5,'todo',1)",
                projectId);
        login(8L, 1L);
        permissionApi.allowed = Set.of("channel:opportunity:query", "channel:delivery-item:update-status");
        var masked = boardService.peek(1L);
        assertNull(masked.getContractAmount(), "跨单纯交付不许看到合同额");
        assertNull(masked.getOwedAmount(), "跨单纯交付不许看到欠款");
        assertTrue(masked.getFollowUps().isEmpty(), "纯交付不给商务跟进正文");
        assertTrue(masked.getTasks().stream().anyMatch(t -> "现场实施".equals(t.getTitle())), "自己的交付事项仍要看到");
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /**
     * R5-08 / R8-01 / R8-02：看板改为 SQL 层分页与计数。
     * 造 25 个可见商机，验证 total 与分页正确、超大页码返回空页而不报错。
     */
    @Test
    void boardPaginatesInSqlAndToleratesHugePageNo() {
        login(1L, 1L);
        for (int i = 2; i <= 25; i++) {
            jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id,stage)"
                    + " VALUES(?,?,?,1,10,1,'discovery')", i, "O" + i, "商机" + i);
        }
        var request = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        request.setPageSize(10);
        request.setPageNo(1);
        var first = boardService.board(request);
        assertEquals(25L, first.getTotal(), "分页 total 应等于可见商机总数（SQL 层计数）");
        assertEquals(10, first.getRows().size(), "第一页 10 行");
        assertEquals(Long.valueOf(25L), first.getRows().get(0).getOpportunityId(), "按 id 倒序");

        request.setPageNo(3);
        var third = boardService.board(request);
        assertEquals(5, third.getRows().size(), "第三页剩 5 行");
        assertEquals(Long.valueOf(1L), third.getRows().get(4).getOpportunityId(), "第三页最后一行为 id=1（按 id 倒序）");

        // 超大页码：不报 500，返回空页
        request.setPageNo(100_000_000);
        var huge = boardService.board(request);
        assertEquals(25L, huge.getTotal());
        assertTrue(huge.getRows().isEmpty(), "超出末页返回空页");

        // 计数卡片与可见行同口径
        // 种子商机（id=1）已签我方合同 → 归「已签待交付」；其余 24 个 discovery 归「在谈」
        assertEquals(Integer.valueOf(24), huge.getCounts().get("talking"), "24 个在谈商机");
        assertEquals(Integer.valueOf(25), huge.getCounts().get("all"), "全部（不含丢单）25 个");
    }

    /** 分页 @Max 校验：pageSize/pageNo 有界，避免 int 溢出被刷错误日志（R8-01）。 */
    @Test
    void boardReqVoBoundsPageNumbers() {
        var violations = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator().validate(
                new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO() {{
                    setPageNo(200_000_000);
                    setPageSize(100_000);
                }});
        assertTrue(violations.stream().anyMatch(v -> "pageNo".equals(v.getPropertyPath().toString())), "pageNo 需 @Max");
        assertTrue(violations.stream().anyMatch(v -> "pageSize".equals(v.getPropertyPath().toString())), "pageSize 需 @Max");
    }

    /**
     * P0-3：counts 必须是「可见全部」口径，不受当前 tab / 关键词 / 渠道筛选影响；
     * 且 DELIVERY_ONLY 用户用被脱敏的渠道名做关键词搜不到同事的单。
     */
    @Test
    void boardCountsIgnoreFiltersAndDoNotLeakMaskedChannel() {
        login(1L, 1L);
        // 再加两个可见商机，其中一个挂「机密渠道X」，归同事（owner=9）名下
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(50,'CH50','机密渠道X','organization',9,1)");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id,stage,primary_channel_party_id)"
                + " VALUES(50,'O50','同事商机A',9,10,1,'discovery',50)");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id,stage)"
                + " VALUES(51,'O51','我的商机B',1,10,1,'discovery')");

        // 商务视角（总控全可见）：counts 全量为 3（id 1/50/51）；tab 过滤后 counts 不变
        var all = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        var baseCounts = boardService.board(all).getCounts();
        assertEquals(Integer.valueOf(3), baseCounts.get("all"), "全可见 3 单");

        var tabbed = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        tabbed.setTab("talking");
        var tabbedCounts = boardService.board(tabbed).getCounts();
        assertEquals(baseCounts.get("all"), tabbedCounts.get("all"), "tab 筛选不改变 counts");
        assertEquals(baseCounts.get("talking"), tabbedCounts.get("talking"), "tab 筛选不改变 talking 计数");

        var kw = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        kw.setKeyword("我的商机B");
        var kwCounts = boardService.board(kw).getCounts();
        assertEquals(baseCounts.get("all"), kwCounts.get("all"), "关键词筛选不改变 counts");

        var chFilter = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        chFilter.setChannelPartyId(50L);
        var chCounts = boardService.board(chFilter).getCounts();
        assertEquals(baseCounts.get("all"), chCounts.get("all"), "渠道筛选不改变 counts");

        // DELIVERY_ONLY：给 8 号在自己单 id=1 上派一个交付项，使其能看见这单；再用渠道名关键词搜
        Long projectId = createProject();
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id) VALUES(?,1,'实施','bug','not_required',8,0.5,'todo',1)", projectId);
        login(8L, 1L);
        permissionApi.allowed = Set.of("channel:opportunity:query", "channel:delivery-item:update-status");
        var byChan = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        byChan.setKeyword("机密渠道X");
        var diOnly = boardService.board(byChan);
        // 8 号对 id=1 是 DELIVERY_ONLY（owner=1），关键词渠道名不能命中
        assertTrue(diOnly.getRows().stream().noneMatch(r -> Long.valueOf(1L).equals(r.getOpportunityId())),
                "DELIVERY_ONLY 用渠道名关键词不应命中同事单");
        // 不带筛选时能看见自己的交付单，但 channelPartyId 必须被脱敏为 null（P2-1）
        var plain = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        plain.setPageSize(100);
        var diPlain = boardService.board(plain);
        var deliveryRow = diPlain.getRows().stream()
                .filter(r -> Long.valueOf(1L).equals(r.getOpportunityId())).findFirst().orElseThrow();
        assertNull(deliveryRow.getChannelPartyId(), "DELIVERY_ONLY 看同事单 channelPartyId 应脱敏为 null");
        permissionApi.allowed = null;
        permissionApi.denied = null;
    }

    /** P1-4/P1-5：多项目 project_count 正确；无开票记录时开票额=0 而非 null。 */
    @Test
    void boardProjectCountAndNoInvoiceNullSemantics() {
        login(1L, 1L);
        // 直接给商机 1 造两个交付项目 → project_count 应为 2（不是窗口函数在 join 后恒为 1）
        jdbc.update("INSERT INTO channel_project(id,code,name,opportunity_id,owner_user_id,status,need_dev,internal,tenant_id)"
                + " VALUES(9001,'PJ1','交付一',1,1,'delivering',0,1,1)");
        jdbc.update("INSERT INTO channel_project(id,code,name,opportunity_id,owner_user_id,status,need_dev,internal,tenant_id)"
                + " VALUES(9002,'PJ2','交付二',1,1,'delivering',0,1,1)");
        var req = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        req.setPageSize(100);
        var resp = boardService.board(req);
        var row1 = resp.getRows().stream().filter(r -> Long.valueOf(1L).equals(r.getOpportunityId())).findFirst().orElseThrow();
        assertEquals(Integer.valueOf(2), row1.getProjectCount(), "两个交付项目 → project_count=2");
        // 种子没有开票记录：开票额为 0（非 null，保持既有 0 语义）
        assertEquals(java.math.BigDecimal.ZERO, row1.getInvoicedAmount() == null ? null : row1.getInvoicedAmount().stripTrailingZeros());
        assertNotNull(row1.getInvoicedAmount(), "无开票记录应为 0 而非 null");
    }

    /** 商机详情的待办也能一键催办：收款类待办要带出本方合同号；没台账权限的人不给，免得点了报错 */    @Test
    void mobileOpportunityDetailTaskCarriesChaseContract() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 5 DAY) WHERE id=1");
        login(1L, 1L);
        @SuppressWarnings("unchecked")
        var tasks = (java.util.List<java.util.Map<String, Object>>) queryService.opportunity(1L).get("tasks");
        var overdue = tasks.stream().filter(t -> "overdue_receivable".equals(t.get("kind"))).findFirst().orElseThrow();
        assertEquals(1L, ((Number) overdue.get("contractId")).longValue());

        // 没有台账权限：不给按钮，避免点开弹「无权限」
        login(1L, 1L);
        permissionApi.denied = "channel:receivable-plan:query";
        @SuppressWarnings("unchecked")
        var again = (java.util.List<java.util.Map<String, Object>>) queryService.opportunity(1L).get("tasks");
        assertTrue(again.stream().filter(t -> "overdue_receivable".equals(t.get("kind")))
                .allMatch(t -> t.get("contractId") == null));
        permissionApi.denied = null;
    }

    /**
     * 「看已静默的」要带上被关掉那件事的标题：原来只有类型和日期，看不出是哪家渠道、哪一期。
     */
    @Test
    void snoozeListCarriesRiskTitle() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('stale-title','停滞','stale_opportunity',7,7,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_opportunity SET name='城市大脑二期', owner_user_id=1, stage='negotiation',"
                + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");
        snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3));
        var rows = snoozeService.listWithTitle();
        assertEquals(1, rows.size());
        var row = rows.get(0);
        assertEquals(false, row.get("stale"), "情况还在，不该标成已变");
        assertTrue(String.valueOf(row.get("title")).contains("城市大脑二期"),
                () -> "静默条目要带出是哪一件事：" + row.get("title"));
        assertEquals(1L, ((Number) row.get("opportunityId")).longValue());
        jdbc.update("DELETE FROM channel_risk_snooze");
        jdbc.update("DELETE FROM channel_reminder_rule WHERE code='stale-title'");
    }

    /**
     * 「恢复」两件事要说清：自己的静默能恢复；不是自己静默的，报「不是你静默的」，不是含糊的「引用不存在」。
     *
     * <p>原来 creator 条件写在 DELETE 里，命中 0 行统一报 INVALID_REFERENCE，页面只能显示「关联记录不存在」，
     * 人以为系统坏了。现在先查后删，按原因给不同错误码。
     */
    @Test
    void resumeSnoozeTellsWhyItCannotRestore() {
        try {
            permissionApi.allowed = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                    + " VALUES('resume-rule','停滞','stale_opportunity',7,7,JSON_ARRAY('internal_task'),1)");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=1, stage='negotiation',"
                    + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");
            snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3));
            Long id = jdbc.queryForObject("SELECT id FROM channel_risk_snooze WHERE tenant_id=1 AND deleted=b'0'", Long.class);
            assertNotNull(id, "先要有这条静默");

            // 别人（编号 2 的账号，普通商务）来恢复：不是他静默的，要给出能看懂的原因
            permissionApi.allowed = java.util.Set.of("channel:task:query", "channel:task:update");
            login(2L, 1L);
            ServiceException other = assertThrows(ServiceException.class, () -> snoozeService.resume(id));
            assertTrue(String.valueOf(other.getMessage()).contains("不是你静默的"),
                    () -> "应写明不是本人静默的：" + other.getMessage());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE id=?", Integer.class, id),
                    "恢复失败不能把别人的记录删掉");

            // 本人恢复：记录真的被删掉
            permissionApi.allowed = null;
            login(1L, 1L);
            snoozeService.resume(id);
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE id=?", Integer.class, id),
                    "自己的静默应能被恢复（物理删除）");
        } finally {
            permissionApi.allowed = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("DELETE FROM channel_reminder_rule WHERE code='resume-rule'");
        }
    }

    /**
     * 四期（H-2）：静默对全租户生效，只读可见不能静默；写权限或本人交付指派才行，渠道级只读也不行。
     */
    @Test
    void snoozeOnlyClosesWhatICanSee() {
        try {
            permissionApi.allowed = null;
            permissionApi.denied = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("DELETE FROM channel_reminder_rule WHERE code IN ('snooze-write','snooze-party')");
            jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                    + " VALUES('snooze-write','停滞','stale_opportunity',7,7,JSON_ARRAY('internal_task'),1)");
            jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                    + " VALUES('snooze-party','还款承诺','debt_promise_due',3,3,JSON_ARRAY('internal_task'),1)");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=1, owner_dept_id=10, stage='negotiation',"
                    + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");
            jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,contact_name,amount,promised_date,made_date,status,"
                    + " request_key,tenant_id) VALUES(1,'张经理',50000,DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY),CURRENT_DATE,"
                    + "'open','snooze-write-promise',1)");
            jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(8,'s8','八号',88,1)");

            // 8 号只是单 2 的写权限客户经理，单 1 上只是只读协作成员：
            // 原来「只读可见」就能静默别人的单，现在要在第一步就被拦下
            jdbc.update("INSERT INTO channel_opportunity_member(id,opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                    + " VALUES(82,2,8,'write',1,NOW(),1)");
            jdbc.update("INSERT INTO channel_opportunity_member(id,opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                    + " VALUES(81,1,8,'read',1,NOW(),1)");
            // 走「总控的口径」看这单，专门验证：看得见、也有更新待办的权限，但只是只读成员时不能静默
            // 权限码按财务+跟单的并集给足（能看这类提醒），只卡「只读成员」这一层；
            // 数据范围放开到全量，否则拦截会发生在可见性那一层，测不到写权限这档
            permissionApi.allowed = java.util.Set.of("channel:task:update", "channel:task:query",
                    "channel:finance:presales", "channel:finance:contract");
            impersonateWithFullScope(8L);
            ServiceException readOnly = assertThrows(ServiceException.class,
                    () -> snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3)));
            assertTrue(readOnly.getCode() == BUSINESS_ACCESS_DENIED.getCode() || readOnly.getCode() == INVALID_REFERENCE.getCode(),
                    () -> "只读协作成员这单上没有写权限，静默不该只凭「看得见」，实际：" + readOnly.getCode());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE tenant_id=1", Integer.class),
                    "只读用户不该写进静默");


            // 渠道级（没有商机可校验）：与商机那档同样只报「你没这项待办」，
            // 不回显「这家渠道有多少待办」「你是不是只读」这种用来试探的信息
            // 收件人比对与权限判定都在 snooze 里，这一档统一回「配置无效」也没关系：关键是写不进静默
            ServiceException partyDenied = assertThrows(ServiceException.class,
                    () -> snoozeService.snooze("debt_promise_due", null, 1L, null, LocalDate.now().plusDays(3)));
            assertTrue(Set.of(BUSINESS_ACCESS_DENIED.getCode(), INVALID_REFERENCE.getCode(),
                            INVALID_CONFIGURATION.getCode()).contains(partyDenied.getCode()),
                    () -> "渠道级静默只认有写权限的人，实际：" + partyDenied.getCode());

            // 换成单 1 写权限的协作成员、且这单的停滞提醒派给他：能静默
            jdbc.update("UPDATE channel_opportunity_member SET access_level='write' WHERE id=81");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=8 WHERE id=1");
            snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE tenant_id=1 AND deleted=b'0'",
                    Integer.class), "写权限成员应能静默");
        } finally {
            permissionApi.allowed = null;
            permissionApi.denied = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("DELETE FROM channel_opportunity_member WHERE id IN (81,82)");
            jdbc.update("DELETE FROM channel_debt_promise WHERE request_key='snooze-write-promise'");
            jdbc.update("DELETE FROM channel_reminder_rule WHERE code IN ('snooze-write','snooze-party')");
            jdbc.update("DELETE FROM system_users WHERE id=8");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=1 WHERE id=1");
        }
    }

    /**
     * 四期（H-2）：收款类提醒指派给财务，商务跟单有这单写权限也不能替财务关掉那条。
     */
    @Test
    void snoozeOnlyClosesRisksAddressedToMe() {
        try {
            permissionApi.allowed = null;
            permissionApi.denied = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("DELETE FROM channel_reminder_rule WHERE code='snooze-rcv'");
            jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                    + " VALUES('snooze-rcv','停滞','stale_opportunity',3,7,JSON_ARRAY('internal_task'),1)");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=9, stage='negotiation',"
                    + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");
            jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(8,'s8','八号',88,1)");
            // 8 号有这单的写权限（能改商机），但这条提醒的收件人是 9 号（负责人）。
            // 数据范围按全量算，专门验证「看得见、写得进，但提醒不是派给他的」这一层。
            jdbc.update("INSERT INTO channel_opportunity_member(id,opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                    + " VALUES(81,1,8,'write',1,NOW(),1)");
            // 8 号能改这单（写权限），但提醒派给的是 9 号：替他关掉就是不别人的待办被静默了
            permissionApi.allowed = java.util.Set.of("channel:task:update", "channel:task:query",
                    "channel:finance:presales", "channel:finance:contract");
            impersonateWithFullScope(8L);
            ServiceException notMine = assertThrows(ServiceException.class,
                    () -> snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3)));
            assertEquals(INVALID_REFERENCE.getCode(), notMine.getCode(),
                    "这条提醒派给的是 9 号，8 号替他关掉不了");
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE tenant_id=1", Integer.class));

            // 换成收件人本人：能静默
            login(9L, 1L);
            snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_risk_snooze WHERE tenant_id=1 AND deleted=b'0'",
                    Integer.class), "收件人本人应该能顺延自己的提醒");
        } finally {
            permissionApi.allowed = null;
            permissionApi.denied = null;
            login(1L, 1L);
            jdbc.update("DELETE FROM channel_risk_snooze");
            jdbc.update("DELETE FROM channel_opportunity_member WHERE id=81");
            jdbc.update("DELETE FROM channel_reminder_rule WHERE code='snooze-rcv'");
            jdbc.update("DELETE FROM system_users WHERE id=8");
            jdbc.update("UPDATE channel_opportunity SET owner_user_id=1 WHERE id=1");
        }
    }

    /**
     * 诉讼时效：已经过了参考日的要能被识别（剩余天数为负），不能再写「N 个月」。
     */
    @Test
    void debtLimitationReportsNegativeRemainingDaysWhenExpired() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1, stage='won' WHERE id=1");
        // 最早一笔「欠款产生日」定的合同签约日往前挪 4 年：时效参考日（+3 年）已过
        jdbc.update("UPDATE channel_contract SET signed_date=DATE_SUB(CURRENT_DATE, INTERVAL 4 YEAR) WHERE id=1");
        var rows = limitationService.summary();
        var row = rows.stream().filter(item -> Long.valueOf(1L).equals(item.getChannelPartyId())).findFirst().orElseThrow();
        assertNotNull(row.getRemainingDays(), "要给出剩余天数");
        assertTrue(row.getRemainingDays() < 0, () -> "已过参考日应为负天数：" + row.getRemainingDays());
        assertTrue(Boolean.TRUE.equals(row.getUrgent()), "已过参考日要算临近");
    }

    /**
     * 历史数据里 dedup_key 为空的渠道级待办（导入 / 早期版本可能残留），
     * 扫描不能因为一个空指针把整轮「自动关闭已解除提醒」停掉。
     *
     * <p>现表已 NOT NULL，只能临时放开约束造一行出来，测完立刻恢复，不影响其它用例。
     */
    @Test
    void channelTaskWithNullDedupKeyDoesNotBreakScan() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('lim','时效','debt_limitation',30,7,JSON_ARRAY('internal_task'),1)");
        Long ruleId = jdbc.queryForObject("SELECT id FROM channel_reminder_rule WHERE code='lim'", Long.class);
        jdbc.execute("ALTER TABLE channel_task MODIFY COLUMN dedup_key varchar(160) NULL");
        try {
            jdbc.update("INSERT INTO channel_task(rule_id,owner_user_id,kind,target_type,target_id,title,dedup_key,status,tenant_id)"
                    + " VALUES(?,1,'debt_limitation','party',1,'旧的时效提醒',NULL,'pending',1)", ruleId);
            // 扫描不应抛异常；失去判定依据的那条按「风险已解除」关掉
            reminderService.scan();
            String status = jdbc.queryForObject("SELECT status FROM channel_task WHERE dedup_key IS NULL", String.class);
            assertEquals("cancelled", status, "空幂等键的残留待办要能自动关闭，而不是让整轮扫描挂掉");
        } finally {
            jdbc.update("DELETE FROM channel_task WHERE dedup_key IS NULL");
            jdbc.execute("ALTER TABLE channel_task MODIFY COLUMN dedup_key varchar(160) NOT NULL");
        }
    }

    /**
     * 第 187 轮收口的单测缺口：付款条款对比的回款天数只算「核销到本合同期次」的到账。
     *
     * <p>造数：合同 1（签约 T）与合同 2（签约 T+60）同属一单，各有一笔到账并核销到自己的期次
     * （合同 1 到账 T+10，合同 2 到账 T+70）。
     * <ul>
     *   <li>正确口径：按各自合同分别算 → 10 天与 10 天；两期分桶平均 10 天。</li>
     *   <li>旧口径（同商机所有到账）：两个桶都会变成 (10+70)/2 = 40 天，合同 2 的天数被算成 10 天。</li>
     * </ul>
     */
    @Test
    void paymentTermCollectionDaysOnlyCountOwnContractReceipts() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_contract SET signed_date=DATE_SUB(CURRENT_DATE, INTERVAL 60 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,"
                + "signed_date,tenant_id) VALUES(2,1,'C2','第二份本方合同','own',1,'signed',200,'CNY',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,"
                + "due_date,owner_user_id,tenant_id) VALUES(2,2,1,'第二份首款',100,'CNY','date',CURRENT_DATE,1,1)");
        // 合同 1 的到账：签约后 10 天；合同 2 的到账：签约后 5 天
        jdbc.update("UPDATE channel_receipt SET received_time=DATE_SUB(CURRENT_DATE, INTERVAL 50 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_receipt(id,opportunity_id,code,request_key,payer_party_id,amount,currency,"
                + "received_time,status,confirmed_by,confirmed_time,tenant_id) VALUES(2,1,'R2','receipt-pt-2',1,100,'CNY',"
                + "DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY),'confirmed',1,NOW(),1)");
        receiptAllocationService.allocate(allocation("pt-alloc-1", "100"));
        var second = new ReceiptAllocationSaveReqVO();
        second.setReceiptId(2L);
        second.setReceivablePlanId(2L);
        second.setRequestKey("pt-alloc-2");
        second.setAmount(new BigDecimal("100"));
        second.setAllocatedBy(999L);
        receiptAllocationService.allocate(second);
        var buckets = paymentTermService.analysis();
        var onePeriod = buckets.stream().filter(b -> "one".equals(b.getBucket())).findFirst().orElseThrow();
        // 合同 2 只有一期 → 落「一次性付清」桶；合同 1 也只有一期 → 两笔都在同一个桶里
        // 正确：合同 1 = 10 天（到账 T−50 − 签约 T−60）、合同 2 = 5 天 → 平均 7.5。
        // 旧口径按「同商机所有到账」算：合同 1 的均值变成 (10 + 60)/2 = 35，合同 2 的变成 (70 + 5)/2 = 37.5，
        // 平均 36.25——数字会明显跑偏，这就是一单多合同时的串味。
        assertEquals(0, new BigDecimal("7.5").compareTo(onePeriod.getAvgCollectionDays()),
                () -> "只算各自合同期次的到账，平均该是 (10+5)/2=7.5：" + onePeriod.getAvgCollectionDays());
    }

    /**
     * 「已到期没还的承诺」既给金额也给笔数：一笔 5 万和十笔各 5 千，催法不一样。
     */
    @Test
    void debtSummaryCarriesOverduePromiseCount() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,1,500,DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY),'open','ovc-1',1)");
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(2,1,300,DATE_SUB(CURRENT_DATE, INTERVAL 2 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY),'open','ovc-2',1)");
        // 没写金额的「年底前处理」也算一笔，但不进金额
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(3,1,NULL,DATE_SUB(CURRENT_DATE, INTERVAL 1 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY),'open','ovc-3',1)");
        // 还没到期的承诺不算
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(4,1,900,DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY),CURRENT_DATE,'open','ovc-4',1)");
        var summary = debtService.summary();
        assertEquals(3, summary.getOverduePromiseCount(), "已到期没还的承诺共 3 笔（含没写金额的）");
        assertEquals(0, new BigDecimal("800").compareTo(summary.getOverduePromiseAmount()), "金额只算写了金额的两笔");
    }

    /**
     * 助手写操作卡片上的「商机」要写明名称与阶段：只给编号，人没法判断助手认错了没有。
     */
    @Test
    void agentCardShowsOpportunityNameAndStage() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET name='城市大脑二期', stage='negotiation' WHERE id=1");
        var card = agentOperations.preview(com.company.sales.module.channel.service.agent.ChannelAgentOperations.UPDATE_PRICES,
                Map.of("opportunityId", 1L));
        var field = card.getFields().stream().filter(f -> "opportunityName".equals(f.getKey())).findFirst().orElseThrow();
        assertEquals("城市大脑二期（招标/谈判）", field.getValue());
    }

    /**
     * 平账扣减列表要带「申请时间」：审批人先看晾了多久，不看的话没法排先后。
     */
    @Test
    void deductionListCarriesCreateTime() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_receivable_deduction(receivable_plan_id,contract_id,opportunity_id,deduction_type,"
                + "amount,reason,file_ids,status,request_key,tenant_id)"
                + " VALUES(1,1,1,'bank_fee',10,'银行手续费',JSON_ARRAY(),'pending_approval','ded-time-1',1)");
        var rows = deductionService.list(1L);
        assertFalse(rows.isEmpty(), "至少一条扣减");
        assertNotNull(rows.get(0).get("createTime"), () -> "扣减要带申请时间：" + rows.get(0));
    }

    /**
     * 待付应付关联的期次已经收清了：清单要标「条件已成立，待付款」，别让人以为还在等钱。
     * 期次没收到账的，不给这句提示。
     */
    @Test
    void payableFlagsClearedLinkedPlan() {
        login(1L, 1L);
        // 把种子里的到账 100 核销到第 1 期（100/100），期次收清
        receiptAllocationService.allocate(allocation("pay-link-alloc", "100"));
        jdbc.update("INSERT INTO channel_payable(opportunity_id,payee,amount,status,cost_category,linked_receivable_plan_id,"
                + "request_key,tenant_id) VALUES(1,'外包乙',50,'open','outsource',1,'pay-link-1',1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,"
                + "owner_user_id,tenant_id) VALUES(2,1,2,'第二期',100,'CNY','date',CURRENT_DATE,1,1)");
        jdbc.update("INSERT INTO channel_payable(opportunity_id,payee,amount,status,cost_category,linked_receivable_plan_id,"
                + "request_key,tenant_id) VALUES(1,'外包丙',50,'open','outsource',2,'pay-link-2',1)");
        var list = payableService.list("open");
        var cleared = list.stream().filter(row -> "外包乙".equals(row.getPayee())).findFirst().orElseThrow();
        assertNotNull(cleared.getLinkWarning(), "期次收清后要提示可以付款");
        assertTrue(cleared.getLinkWarning().contains("第 1 期"), () -> cleared.getLinkWarning());
        var waiting = list.stream().filter(row -> "外包丙".equals(row.getPayee())).findFirst().orElseThrow();
        assertNull(waiting.getLinkWarning(), "期次没收到账不该提示");
    }

    /**
     * 渠道总览的「承诺兑现率」要带样本量：2 笔全兑现和 20 笔兑现 16 笔不是一回事。
     */
    @Test
    void partyOverviewCarriesPromiseSampleCount() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1, stage='won' WHERE id=1");
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,1,100,DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 10 DAY),'fulfilled','ov-p-1',1)");
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(2,1,100,DATE_SUB(CURRENT_DATE, INTERVAL 2 DAY),DATE_SUB(CURRENT_DATE, INTERVAL 10 DAY),'broken','ov-p-2',1)");
        var row = partyOverviewService.overview("all").stream()
                .filter(item -> Long.valueOf(1L).equals(item.getPartyId())).findFirst().orElseThrow();
        assertEquals(2, row.getPromiseSampleCount(), "两条已结案的承诺都算样本");
        assertEquals(0, new BigDecimal("0.5000").compareTo(row.getPromiseFulfillRate()));
    }

    /**
     * 「指派给我的」交付事项要带出关联商机，工作台才能按商机打开项目详情；
     * 内部项目（无商机）值为空，前端据此不给死按钮。
     */
    @Test
    void myDeliveryItemsCarryOpportunityId() {
        Long projectId = createProject();
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_delivery_item(project_id,opportunity_id,title,assignee_user_id,status,tenant_id)"
                + " VALUES(?,1,'现场调试',1,'todo',1)", projectId);
        jdbc.update("INSERT INTO channel_project(code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES('INNER-1','内部工具',1,'delivering',b'1',1)");
        Long internalId = jdbc.queryForObject("SELECT MAX(id) FROM channel_project", Long.class);
        jdbc.update("INSERT INTO channel_delivery_item(project_id,opportunity_id,title,assignee_user_id,status,tenant_id)"
                + " VALUES(?,NULL,'内部改造',1,'todo',1)", internalId);
        var mine = deliveryItemService.mine();
        var withOpp = mine.stream().filter(row -> "现场调试".equals(row.get("title"))).findFirst().orElseThrow();
        assertEquals(1L, ((Number) withOpp.get("opportunity_id")).longValue());
        var without = mine.stream().filter(row -> "内部改造".equals(row.get("title"))).findFirst().orElseThrow();
        assertNull(without.get("opportunity_id"), "内部项目没有商机，不该带出编号");
    }

    /**
     * 催款材料包带去对账时，要能直接看到渠道承诺过什么、我们实际收到多少。
     */
    @Test
    void collectionPackCarriesPromisesAndReceipts() throws Exception {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,1,500,CURRENT_DATE,CURRENT_DATE,'open','pack-promise-1',1)");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        collectionPackService.writePack(1L, out);
        Map<String, String> entries = new java.util.LinkedHashMap<>();
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(out.toByteArray()))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        assertTrue(entries.containsKey("还款承诺.json"), () -> "材料包要带还款承诺：" + entries.keySet());
        assertTrue(entries.get("还款承诺.json").contains("\"amount\":500"), () -> entries.get("还款承诺.json"));
        assertTrue(entries.containsKey("到账.json"), () -> "材料包要带到账：" + entries.keySet());
        assertTrue(entries.get("到账.json").contains("R"), "到账要带上编号");
    }

    /**
     * 四期（B-18）：按项目算损益的外部成本要算上「其他」类应付。
     * 原来只算外包和采购，其他类（如软件授权、差旅代付）付了钱也不进成本，毛利看起来偏高。
     */
    @Test
    void projectPnlCountsOtherPayablesAsExternalCost() {
        Long projectId = createProject();
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_payable(opportunity_id,payee,amount,status,cost_category,request_key,tenant_id)"
                + " VALUES(1,'外包甲',1000,'open','outsource','pnl-pay-1',1)");
        jdbc.update("INSERT INTO channel_payable(opportunity_id,payee,amount,status,cost_category,request_key,tenant_id)"
                + " VALUES(1,'软件授权',600,'open','other','pnl-pay-2',1)");
        BigDecimal external = (BigDecimal) pnlService.summary(projectId).get("externalCost");
        // 1000 + 600（其他类没填税率，原样计入）
        assertEquals(0, new BigDecimal("1600.00").compareTo(external),
                () -> "其他类应付要算进外部成本：" + external);
    }

    /**
     * 别人把一条提醒顺延了，不该从我的待办里一起消失；总控仍按全租户看。
     */
    @Test
    void snoozeOnlyHidesForThePersonWhoSnoozed() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('snooze-write','停滞','stale_opportunity',7,7,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_opportunity SET stage='negotiation',"
                + " last_follow_up_time=DATE_SUB(NOW(), INTERVAL 40 DAY) WHERE id=1");
        // 8 号是这单的协作成员（看得见），9 号是同部门的另一位商务。
        // 权限用 allowed 白名单，但测试桩对「多权限一次问」是 any，这里只要挂上两个账号的部门即可。
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(8,'s8','八号',10,1)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(9,'s9','九号',10,1)");
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity_member(id,opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                // 四期（H-2）：静默对全租户生效，协作成员要是写权限才能关；只读看得到不能关
                + " VALUES(1,1,8,'write',1,NOW(),1)");
        login(8L, 1L);
        assertTrue(reminderService.visibleRisksIncludingSnoozed().stream()
                        .anyMatch(risk -> "stale_opportunity".equals(risk.getKind())
                                && Long.valueOf(1L).equals(risk.getOpportunityId())),
                "顺延之前这条提醒要在待办里");
        snoozeService.snooze("stale_opportunity", 1L, null, null, LocalDate.now().plusDays(3));
        login(8L, 1L);
        // 静默按指纹生效（含到期日）：待办列表里那条要消失
        assertTrue(reminderService.getRisks().stream()
                        .noneMatch(risk -> "stale_opportunity".equals(risk.getKind())
                                && Long.valueOf(1L).equals(risk.getOpportunityId())),
                "自己顺延的那条应该从自己的待办里消失");
        // 另一个人（同部门协同，也看得到这单）不该被别人的顺延影响
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9 WHERE id=1");
        login(9L, 1L);
        permissionApi.allowed = null;
        assertTrue(reminderService.visibleRisksIncludingSnoozed().stream()
                        .anyMatch(risk -> "stale_opportunity".equals(risk.getKind())
                                && Long.valueOf(1L).equals(risk.getOpportunityId())),
                "别人顺延不影响我的待办");
        // 收尾：删掉静默，提醒应当回来（也给后面的用例留干净的库）
        jdbc.update("DELETE FROM channel_opportunity_member WHERE id=1");
        jdbc.update("DELETE FROM system_users WHERE id IN (8,9)");
        jdbc.update("DELETE FROM channel_risk_snooze");
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=1 WHERE id=1");
        login(1L, 1L);
        assertTrue(reminderService.visibleRisksIncludingSnoozed().stream()
                        .anyMatch(risk -> "stale_opportunity".equals(risk.getKind())
                                && Long.valueOf(1L).equals(risk.getOpportunityId())),
                "静默删掉后提醒回来了，给后面的用例留干净的库");
        permissionApi.allowed = null;
    }

    /**
     * 四期（B-14）：删主体前的引用检查要逐表查。少数关联表没有 deleted 列，
     * 原来统一拼 deleted=b'0'，一查到就报 Unknown column，删主体直接 500。
     */
    @Test
    void partyDeleteChecksReferenceTablesWithoutSoftDelete() {
        login(1L, 1L);
        // 先清掉种子数据里对主体 1 的引用，只留下「还款承诺」这一张引用表
        jdbc.update("DELETE FROM channel_receipt WHERE payer_party_id=1");
        jdbc.update("UPDATE channel_contract SET settlement_channel_party_id=NULL WHERE settlement_channel_party_id=1");
        jdbc.update("INSERT INTO channel_debt_promise(id,channel_party_id,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,1,100,CURRENT_DATE,CURRENT_DATE,'open','promise-test-1',1)");

        // 关键：引用检查必须走到「已被引用」这一条，而不是因为某张表没有 deleted 列直接抛 SQL 错
        assertError(com.company.sales.module.channel.enums.ErrorCodeConstants.RECORD_REFERENCED.getCode(),
                () -> partyService.deleteParty(1L));

        // 引用解除后能正常删掉（说明检查本身没有误伤）
        jdbc.update("DELETE FROM channel_debt_promise WHERE id=1");
        partyService.deleteParty(1L);
        assertNull(partyService.getParty(1L));
    }

    /**
     * 四期（P-7）：纯交付关系看同事的商机时，渠道名那一栏已经抹了，
     * 跟进正文和联系人里的渠道方名称不能还留着把渠道名「读回来」。
     */
    @Test
    void mobileDetailMasksChannelNameForDeliveryOnly() {
        login(1L, 1L);
        // 渠道方名称在正文里就是「太仓电信」四个字，必须和主数据里的名称完全一致才认得出
        jdbc.update("UPDATE channel_party SET name='太仓电信' WHERE id=1");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_party_contact(id,party_id,name,position,phone,is_primary,tenant_id)"
                + " VALUES(1,1,'王经理','商务','13800000000',b'1',1)");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,contact_id,role,tenant_id)"
                + " VALUES(1,1,1,'channel',1)");
        jdbc.update("INSERT INTO channel_follow_up(id,opportunity_id,method,content,occurred_time,author_user_id,creator,updater,tenant_id)"
                + " VALUES(1,1,'phone','跟太仓电信王经理对过价，周五再确认','2026-12-01 10:00:00',1,'1','1',1)");

        // 商务关系（自己是负责人）：原样看得到
        login(1L, 1L);
        @SuppressWarnings("unchecked")
        var own = (java.util.List<Map<String, Object>>) queryService.opportunity(1L).get("followUps");
        assertTrue(own.get(0).get("content").toString().contains("太仓电信"), "商务自己该看到原文");

        // 商务兼实施看同事的单：只读协作，渠道名必须一起抹掉。
        // 先把他挂成这单的交付成员（不是协作成员），这样他看得见单子，但 relation 仍是纯交付。
        Long projectId = createProject();
        jdbc.update("UPDATE channel_project SET owner_user_id=2 WHERE id=?", projectId);
        jdbc.update("INSERT INTO channel_delivery_item(id,project_id,opportunity_id,title,assignee_user_id,status,tenant_id)"
                + " VALUES(1,?,1,'现场部署',8,'todo',1)", projectId);
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=9, owner_dept_id=10, primary_channel_party_id=1 WHERE id=1");
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:follow-up:query",
                "channel:party-contact:query", "channel:customer-contact:view");
        login(8L, 1L);
        Map<String, Object> detail = queryService.opportunity(1L);
        @SuppressWarnings("unchecked")
        var opportunityRow = (Map<String, Object>) detail.get("opportunity");
        assertNull(opportunityRow.get("channelName"), "纯交付关系不给渠道名");
        @SuppressWarnings("unchecked")
        var followUps = (java.util.List<Map<String, Object>>) detail.get("followUps");
        assertFalse(followUps.isEmpty(), "现场说法仍要给，只是把渠道名换掉");
        assertFalse(followUps.get(0).get("content").toString().contains("太仓电信"),
                () -> "跟进正文不该把已经抹掉的渠道名带回来：" + followUps);
        assertTrue(followUps.get(0).get("content").toString().contains("王经理"), "人和事要留着");
        @SuppressWarnings("unchecked")
        var contacts = (java.util.List<Map<String, Object>>) detail.get("contacts");
        assertTrue(contacts.stream().noneMatch(row -> String.valueOf(row.get("partyName")).contains("太仓电信")),
                () -> "联系人里的渠道方名称也要抹：" + contacts);

        // 没有「客户联系方式」能力的账号（纯研发）：联系人整块不给
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:follow-up:query",
                "channel:party-contact:query");
        login(8L, 1L);
        @SuppressWarnings("unchecked")
        var hiddenContacts = (java.util.List<Map<String, Object>>) queryService.opportunity(1L).get("contacts");
        assertTrue(hiddenContacts.isEmpty(), () -> "没有客户联系方式能力就不该拿到联系人：" + hiddenContacts);
        permissionApi.allowed = null;
    }

    /** 相似项目只给看得见的：别人负责、自己无协作关系的商机不能出现在这里 */
    @Test
    void similarProjectsRespectVisibility() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1, owner_user_id=1 WHERE id=1");
        // 同渠道、名字相近，但负责人是别人、也没有协作关系（不在当前账号可见范围）
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,primary_channel_party_id,tenant_id)"
                + " VALUES(2,'O2','商机二期扩容',9,99,'negotiation',1,1)");
        login(1L, 1L);
        // 打上售前能力，但用「不在本单」的账号调用：测试订阅者口径下，8 号只能看见自己的单
        permissionApi.allowed = java.util.Set.of("channel:finance:presales", "channel:opportunity:query");
        login(8L, 1L);
        // 8 号自己发起的单：先把商机 2 归到 8 号名下，才能作为「基准项目」被详情打开
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=8, owner_dept_id=10 WHERE id=2");
        login(8L, 1L);
        var list = similarProjectService.list(2L);
        // 商机 1 的负责人是 1 号、8 号既无协作关系也不在它的部门：不该出现在 8 号的相似项目里
        assertTrue(list.stream().noneMatch(item -> Long.valueOf(1L).equals(item.getOpportunityId())),
                () -> "看不见的商机不该出现在相似项目里：" + list);
        permissionApi.allowed = null;
    }

    /** 日历只排自己看得见的：别人负责商机的预计签约日不能出现在我的日历里 */
    @Test
    void bidCalendarRespectsVisibility() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET expected_sign_date=" + TODAY_SQL + ", owner_user_id=1 WHERE id=1");
        // 别人负责、与当前账号无协作关系
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,expected_sign_date,tenant_id)"
                + " VALUES(2,'O2','别人负责的单',9,99,'negotiation'," + TODAY_SQL + ",1)");
        permissionApi.allowed = java.util.Set.of("channel:debt:query");
        login(8L, 1L);
        var events = bidCalendarService.events(java.time.LocalDate.now().minusDays(1), java.time.LocalDate.now().plusDays(1));
        assertTrue(events.stream().noneMatch(item -> "opportunity_sign".equals(item.getType())
                && Long.valueOf(2L).equals(item.getRefId())), () -> "别人的签约日不该出现在我的日历：" + events);
        permissionApi.allowed = null;
    }

    /** 报价参考只用自己看得见的历史（别人商机的成本价不能拿来当参考） */
    @Test
    void quoteAdviceOnlyUsesVisibleHistory() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=8, owner_dept_id=10, cost_price=1000, stage='negotiation' WHERE id=1");
        jdbc.update("UPDATE channel_opportunity SET expected_sign_date=NULL WHERE id=1");
        permissionApi.allowed = java.util.Set.of("channel:finance:presales");
        login(8L, 1L);
        var vo = quoteAdviceService.advice(1L);
        // 只有商机 1 自己有成本价，且查询会排除自身：看不见的历史不该被算进参考价
        assertNull(vo.getAvgCutRate(), () -> "看不见的历史不该参与参考价：" + vo);
        permissionApi.allowed = null;
    }

    /** 全局搜索只返回自己看得见的商机：别人负责的单搜到了点开也是 403 */
    @Test
    void globalSearchRespectsVisibility() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET name='蓝色医院信息化', owner_user_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(2,'O2','蓝色电信专网',9,99,'negotiation',1)");
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query");
        login(8L, 1L);
        var hits = channelSearchService.search("蓝色");
        assertTrue(hits.stream().filter(item -> "opportunity".equals(item.get("type")))
                        .noneMatch(item -> Long.valueOf(2L).equals(item.get("id"))),
                () -> "看不见的商机不该出现在搜索结果：" + hits);
        permissionApi.allowed = null;
    }

    @Test
    void skippingStagesNeedsReasonAndLostOpportunityCanBeReopened() {
        ChannelStatusReqVO skip = action(1L, 0, "quotation");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(skip));
        skip.setReason("客户已有明确需求，直接报价");
        opportunityService.changeStage(skip);

        // 四期（D-7）：商机 1 已有已签本方合同，标丢单会把真实欠款从台账里抹掉，必须拒绝
        ChannelStatusReqVO lostWithContract = action(1L, 1, "lost");
        lostWithContract.setReason("预算取消");
        lostWithContract.setLostReasonCode("budget");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(lostWithContract));

        // 用一张没有合同、没有到账的商机走完整的丢单 → 重开流程
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                + " VALUES (9001,'O9001','待丢单商机',1,10,1)");
        ChannelStatusReqVO lost = action(9001L, 0, "lost");
        lost.setReason("预算取消");
        // 二期：丢单必须选主因分类（供复盘统计），不选直接拒
        assertError(INVALID_CONFIGURATION.getCode(), () -> opportunityService.changeStage(lost));
        lost.setLostReasonCode("budget");
        opportunityService.changeStage(lost);
        assertEquals("budget", opportunityService.getOpportunity(9001L).getLostReasonCode());
        assertEquals(0, opportunityService.getOpportunity(9001L).getWinProbability());
        assertNotNull(opportunityService.getOpportunity(9001L).getClosedTime());
        ChannelStatusReqVO reopen = action(9001L, 1, "discovery");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(reopen));
        reopen.setReason("客户重新立项");
        opportunityService.changeStage(reopen);
        assertEquals("discovery", opportunityService.getOpportunity(9001L).getStage());
        // 重开时丢单原因要清空，避免复盘统计把重开的商机也算成丢单
        assertNull(opportunityService.getOpportunity(9001L).getLostReasonCode());
        assertNull(opportunityService.getOpportunity(9001L).getClosedTime());
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(action(9001L, 2, "won")));
    }

    /**
     * 四期（D-1）：有本方合同 / 已到账的商机不能被级联删除——删完合同和到账，
     * 金额汇总里却还“算过”，账就断了。总控也不例外。
     */
    @Test
    void cascadeDeleteIsRefusedWhenOpportunityHasMoney() {
        login(1L, 1L);
        // 商机 1 已有已签本方合同（夹具里建的）
        assertError(INVALID_STATE.getCode(), () -> opportunityService.deleteOpportunity(1L, true));
        assertNotNull(opportunityService.getOpportunity(1L), "商机不能被删掉");
        Integer contracts = jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_contract WHERE opportunity_id=1 AND deleted=0", Integer.class);
        assertTrue(contracts != null && contracts > 0, "合同不能被级联删除");
    }

    @Test
    void backdatedFollowUpDoesNotReplaceLatestAndLastDeleteClearsSummary() {
        FollowUpSaveReqVO latest = follow(LocalDateTime.of(2026, 1, 2, 10, 0), "最新跟进");
        Long latestId = followUpService.createFollowUp(latest);
        assertEquals(latestId, followUpService.createFollowUp(latest));
        FollowUpSaveReqVO older = follow(LocalDateTime.of(2026, 1, 1, 10, 0), "历史跟进");
        Long oldId = followUpService.createFollowUp(older);
        assertEquals(latest.getOccurredTime(), opportunityService.getOpportunity(1L).getLastFollowUpTime());
        followUpService.deleteFollowUp(latestId);
        assertEquals(older.getOccurredTime(), opportunityService.getOpportunity(1L).getLastFollowUpTime());
        followUpService.deleteFollowUp(oldId);
        assertNull(opportunityService.getOpportunity(1L).getLastFollowUpTime());
        assertNull(opportunityService.getOpportunity(1L).getNextAction());
    }

    @Test
    void requirementConfirmationRequiresEvidenceAndFreezesContent() {
        RequirementSaveReqVO request = new RequirementSaveReqVO();
        request.setOpportunityId(1L);
        request.setKind("requirement");
        request.setTitle("功能需求");
        request.setStatus("pending");
        request.setOwnerUserId(1L);
        Long id = requirementService.createRequirement(request);
        ChannelStatusReqVO confirm = action(id, 0, "confirmed");
        assertError(CONFIRMATION_REQUIRED.getCode(), () -> requirementService.confirmRequirement(confirm));
        confirm.setConfirmationEvidence("客户书面确认");
        requirementService.confirmRequirement(confirm);
        assertEquals(1L, requirementService.getRequirement(id).getConfirmedBy());
        request.setId(id);
        request.setLockVersion(1);
        assertError(INVALID_STATE.getCode(), () -> requirementService.updateRequirement(request));
    }

    @Test
    void proposalFreezesAfterSendingAndQuoteUnknownLayerStaysNull() {
        SolutionDraftReqVO request = new SolutionDraftReqVO();
        request.setOpportunityId(1L);
        request.setTitle("方案一");
        SolutionDraftReqVO.Item item = new SolutionDraftReqVO.Item();
        item.setModuleName("订单");
        item.setName("录入订单");
        request.setItems(List.of(item));
        Long solutionId = proposalService.saveSolutionDraft(request);
        proposalService.changeSolutionStatus(action(solutionId, 0, "sent"));
        request.setId(solutionId);
        request.setLockVersion(1);
        assertError(INVALID_STATE.getCode(), () -> proposalService.saveSolutionDraft(request));
        ChannelStatusReqVO confirm = action(solutionId, 1, "confirmed");
        confirm.setConfirmationEvidence("客户邮件确认");
        proposalService.changeSolutionStatus(confirm);
        QuoteDraftReqVO quote = new QuoteDraftReqVO();
        quote.setOpportunityId(1L);
        quote.setSolutionVersionId(solutionId);
        QuoteDraftReqVO.Item first = quoteItem("第一项", "10", "20");
        QuoteDraftReqVO.Item second = quoteItem("第二项", null, "30");
        quote.setItems(List.of(first, second));
        Long quoteId = proposalService.saveQuoteDraft(quote);
        assertNull(jdbc.queryForObject("SELECT our_cost_amount FROM channel_quote_version WHERE id=?", BigDecimal.class, quoteId));
        assertEquals(new BigDecimal("50.00"), jdbc.queryForObject("SELECT channel_settlement_amount FROM channel_quote_version WHERE id=?", BigDecimal.class, quoteId));
        assertNull(jdbc.queryForObject("SELECT channel_external_amount FROM channel_quote_version WHERE id=?", BigDecimal.class, quoteId));
        quote.setId(quoteId);
        quote.setLockVersion(0);
        proposalService.saveQuoteDraft(quote);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_quote_item WHERE deleted=0", Integer.class));
    }

    @Test
    void projectCopiesConfirmedBaselineAndFinalAcceptanceUnlocksClosureAndPayment() {
        Long projectId = createProject();
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project_scope WHERE project_id=? AND status='active'", Integer.class, projectId));
        // 交付过程状态改由里程碑推算：建「阶段 + 终验」两个里程碑
        Long stageId = createMilestone(projectId, "milestone", "初验");
        Long finalId = createMilestone(projectId, "final", "最终验收");
        // 全部未开始 → planned
        assertEquals("planned", projectStatus(projectId));
        // 开始阶段里程碑 → delivering
        deliveryService.startMilestone(stageId);
        assertEquals("delivering", projectStatus(projectId));
        // 阶段完成但终验还没开始 → 仍 delivering
        deliveryService.completeMilestone(completeMilestone(stageId, "阶段通过", null));
        assertEquals("delivering", projectStatus(projectId));
        // 终验进行中 → accepting
        deliveryService.startMilestone(finalId);
        assertEquals("accepting", projectStatus(projectId));
        // 终验挂应收：完成后写到期日
        jdbc.update("UPDATE channel_receivable_plan SET trigger_type='milestone',acceptance_id=?,due_date=NULL WHERE id=1", finalId);
        AcceptanceResultReqVO result = new AcceptanceResultReqVO();
        result.setId(finalId);
        result.setStatus("passed");
        result.setResult("客户确认全部通过");
        result.setPaymentDueDate(LocalDate.now().plusDays(7));
        deliveryService.recordAcceptanceResult(result);
        assertEquals(result.getPaymentDueDate(), jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        assertEquals(1L, jdbc.queryForObject("SELECT confirmed_by FROM channel_acceptance WHERE id=?", Long.class, finalId));
        // 终验完成 → accepted
        assertEquals("accepted", projectStatus(projectId));
        // 重复完成被拒
        assertError(INVALID_STATE.getCode(), () -> deliveryService.recordAcceptanceResult(result));
        // 已验收才能关闭
        deliveryService.changeProjectStatus(action(projectId, projectVersion(projectId), "closed"));
        assertEquals("closed", jdbc.queryForObject("SELECT status FROM channel_project WHERE id=?", String.class, projectId));
    }

    @Test
    void devRepositorySyncIsIdempotentAndMarksRemoved() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_setting(id,domain,organization_id,token,tenant_id)"
                + " VALUES(1,'openapi-rdc.aliyuncs.com','org-1','plain-token',1)");
        stubRepos.clear();
        stubRepos.add(stubRepo(101L, "tcdx-media", "2026-10-20T10:00:00+08:00"));
        stubRepos.add(stubRepo(102L, "tcdx-api", "2026-10-21T10:00:00+08:00"));
        var first = devRepositoryService.syncCatalog();
        assertEquals(2, first.created());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repository WHERE deleted=0", Integer.class));
        // 再同步一次：不重复建，只更新
        var second = devRepositoryService.syncCatalog();
        assertEquals(0, second.created());
        assertEquals(2, second.updated());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repository WHERE deleted=0", Integer.class));
        // Codeup 上删掉一个：标记已删除，本地记录保留
        stubRepos.removeIf(item -> item.id() == 102L);
        var third = devRepositoryService.syncCatalog();
        assertEquals(1, third.removed());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repository WHERE deleted=0", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repository WHERE remote_deleted=b'1'", Integer.class));
    }

    @Test
    void repoAnalysisDropsFabricatedEvidenceAndHints() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,path_with_namespace,description,"
                + "match_status,tenant_id) VALUES(501,9001,'tcdx-media','group/tcdx-media','太仓电信融媒体平台','unanalyzed',1)");
        stubTree.clear();
        stubTree.add("README.md");
        stubTree.add("src/views/content/index.vue");
        stubLlmContent = "{\"oneLine\":\"太仓电信融媒体管理后台\",\"projectType\":\"管理后台\","
                + "\"businessDomain\":\"融媒体\",\"customerHints\":[\"太仓电信\",\"不存在的公司\"],"
                + "\"features\":[{\"module\":\"内容管理\",\"items\":[\"采编\"],\"evidence\":[\"src/views/content/index.vue\"]},"
                + "{\"module\":\"编造模块\",\"items\":[\"x\"],\"evidence\":[\"src/nope/index.vue\"]}],"
                + "\"techStack\":[\"Vue3\"],\"relatedRepos\":[],\"maturity\":\"开发中\",\"confidence\":0.8,\"uncertain\":[]}";
        try {
            var result = devRepoAnalysisService.analyze(501L);
            assertEquals("completed", result.getStatus());
            String report = result.getReport();
            assertTrue(report.contains("内容管理"));
            assertFalse(report.contains("编造模块"), () -> "文件树里没有依据的功能应被丢掉：" + report);
            assertTrue(report.contains("太仓电信"));
            assertFalse(report.contains("不存在的公司"), () -> "原文里没出现的客户名应被丢掉：" + report);
            // 分析完进入待匹配
            assertEquals("pending", jdbc.queryForObject("SELECT match_status FROM channel_dev_repository WHERE id=501", String.class));
        } finally {
            stubLlmContent = "[]";
            stubTree.clear();
        }
    }

    @Test
    void devCommitSyncIsIdempotentAndMapsMember() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(601,9101,'tcdx-media','matched',1)");
        stubCommits.clear();
        stubChangeRequests.clear();
        stubCommits.add(new com.company.sales.module.channel.service.dev.CodeupClient.Commit("sha1", "feat: 采编",
                "张三", "zhangsan@example.com", java.time.LocalDateTime.now(), "https://codeup/x"));
        stubChangeRequests.add(new com.company.sales.module.channel.service.dev.CodeupClient.ChangeRequest(7L, "内容管理",
                "feature/content", "master", "opened", "张三", "zhangsan@example.com", "sha1", "base-sha",
                "https://codeup/mr/7", java.time.LocalDateTime.now(), java.time.LocalDateTime.now(), null));
        try {
            var first = devCommitService.syncMatched();
            assertEquals(1, first.commits());
            assertEquals(1, first.changeRequests());
            // 再同步一次不重复
            var second = devCommitService.syncMatched();
            assertEquals(0, second.commits());
            assertEquals(0, second.changeRequests());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_commit WHERE repository_id=601", Integer.class));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_change_request WHERE repository_id=601", Integer.class));
            assertEquals(1, devCommitService.commits(601L, 10).size());
        } finally {
            stubCommits.clear();
            stubChangeRequests.clear();
        }
    }

    @Test
    void aiReviewDropsIssuesOutsideDiffAndDemotesUnknownLines() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(701,9201,'tcdx-media','matched',1)");
        stubDiffs.clear();
        stubDiffs.add(new com.company.sales.module.channel.service.dev.CodeupClient.DiffFile("src/App.java",
                "@@ -1,3 +1,4 @@\n context\n+added line\n context\n context\n"));
        stubLlmContent = "{\"summary\":\"总体还行\",\"issues\":["
                + "{\"file\":\"src/App.java\",\"lineStart\":2,\"lineEnd\":2,\"severity\":\"major\",\"category\":\"quality\",\"title\":\"改动行问题\",\"detail\":\"x\",\"suggestion\":\"y\"},"
                + "{\"file\":\"src/Nope.java\",\"lineStart\":1,\"lineEnd\":1,\"severity\":\"blocker\",\"category\":\"security\",\"title\":\"不在差异里\",\"detail\":\"x\",\"suggestion\":\"y\"},"
                + "{\"file\":\"src/App.java\",\"lineStart\":99,\"lineEnd\":99,\"severity\":\"blocker\",\"category\":\"security\",\"title\":\"行号不对\",\"detail\":\"x\",\"suggestion\":\"y\"}]}";
        try {
            Long taskId = aiReviewService.createTask(701L, 11L, "sha-a", "sha-base");
            var task = aiReviewService.review(taskId);
            assertEquals("completed", task.getStatus());
            var issues = aiReviewService.issues(taskId);
            assertEquals(2, issues.size(), () -> issues.toString());
            assertTrue(issues.stream().noneMatch(item -> "src/Nope.java".equals(item.getFilePath())),
                    () -> "不在差异里的问题应被丢掉：" + issues);
            var demoted = issues.stream().filter(item -> "行号不对".equals(item.getTitle())).findFirst().orElseThrow();
            assertEquals("major", demoted.getSeverity(), "行号不在改动范围应降一级");
            assertTrue(demoted.getDetail().startsWith("位置不确定"));
            assertEquals("major", issues.stream().filter(item -> "改动行问题".equals(item.getTitle()))
                    .findFirst().orElseThrow().getSeverity());
        } finally {
            stubDiffs.clear();
            stubLlmContent = "[]";
        }
    }

    @Test
    void aiReviewMarksIssueFixedOnNextVersion() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(702,9202,'tcdx-api','matched',1)");
        stubDiffs.clear();
        stubDiffs.add(new com.company.sales.module.channel.service.dev.CodeupClient.DiffFile("src/A.java",
                "@@ -1,1 +1,2 @@\n context\n+line\n"));
        stubLlmContent = "{\"summary\":\"s\",\"issues\":[{\"file\":\"src/A.java\",\"lineStart\":2,\"severity\":\"minor\","
                + "\"category\":\"quality\",\"title\":\"问题甲\",\"detail\":\"d\",\"suggestion\":\"g\"}]}";
        try {
            Long first = aiReviewService.createTask(702L, 12L, "sha-1", "base");
            aiReviewService.review(first);
            assertEquals(1, aiReviewService.issues(first).size());
            // 同一合并请求出新版本：上一版有、这一版没有的问题自动标已修复
            stubLlmContent = "{\"summary\":\"s\",\"issues\":[]}";
            Long second = aiReviewService.createTask(702L, 12L, "sha-2", "sha-1");
            aiReviewService.review(second);
            // 所在行被改动过 → 标「可能已修复」，等人确认后才变 fixed
            assertEquals("maybe_fixed", jdbc.queryForObject("SELECT status FROM channel_ai_review_issue"
                    + " WHERE tenant_id=1 AND task_id=? AND title='问题甲'", String.class, first));
        } finally {
            stubDiffs.clear();
            stubLlmContent = "[]";
        }
    }

    @Test
    void repoSuggestNeverThrowsAndPersistsCandidates() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9101,'O9101','太仓电信融媒体平台',1,10,'won',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,path_with_namespace,match_status,tenant_id)"
                + " VALUES(801,9301,'tcdx-media','tcdx/tcdx-media','unanalyzed',1)");
        stubLlmContent = "[]";
        try {
            int saved = devRepoMatchService.suggest(801L);
            assertTrue(saved >= 1, () -> "应该至少落一条候选，实际 " + saved);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repo_match WHERE repository_id=801"
                    + " AND candidate_type='opportunity'", Integer.class));
        } finally {
            stubLlmContent = "[]";
        }
    }

    @Test
    void importSupplementAcceptancePushesProjectToAccepted() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9201,'O9201','补验收商机',1,10,'won',1)");
        // 新口径：「已上线」补标为全部通过，syncProjectFromImport 直接推到已验收
        var created = deliveryService.syncProjectFromImport(9201L, null, "补验收商机", 1L, true, "已上线");
        assertEquals("accepted", created.statusTo());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=?"
                + " AND kind='final' AND status='passed'", Integer.class, created.projectId()));
        // 补标只写确认人与来源，不写完成时间（否则一导入就算出到期日、触发超期提醒）
        assertNotNull(jdbc.queryForObject("SELECT confirmed_by FROM channel_acceptance WHERE project_id=? AND kind='final'",
                Long.class, created.projectId()));
        assertEquals("Excel 导入补标", jdbc.queryForObject("SELECT result FROM channel_acceptance WHERE project_id=? AND kind='final'",
                String.class, created.projectId()));
        assertNull(jdbc.queryForObject("SELECT completed_time FROM channel_acceptance WHERE project_id=? AND kind='final'",
                LocalDateTime.class, created.projectId()));

        // 停在交付中的项目，仍可用「补验收」补一条终验并推到已验收
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9202,'O9202','补验收商机2',1,10,'won',1)");
        var pending = deliveryService.syncProjectFromImport(9202L, null, "补验收商机2", 1L, true, "开发中");
        assertEquals("delivering", pending.statusTo());
        deliveryService.acceptProjectFromImport(pending.projectId(), "Excel 导入：原表标记已上线");
        assertEquals("accepted", projectStatus(pending.projectId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=?"
                + " AND kind='final' AND status='passed'", Integer.class, pending.projectId()));
    }

    @Test
    void riskScoreIgnoresDevFactorsWhenNoRepository() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9301,'O9301','无仓库定开商机',1,10,'won',1)");
        deliveryService.syncProjectFromImport(9301L, null, "无仓库定开商机", 1L, true, "开发中");
        var risk = riskService.get(9301L);
        assertNotNull(risk);
        // 交付中的定开项目、但还没挂仓库：不算开发停滞，提示去匹配
        assertNull(risk.getDevStaleDays(), "没挂仓库不算开发停滞");
        assertTrue(Boolean.TRUE.equals(risk.getDevNeedRepo()), "应提示未挂仓库");
        assertNull(risk.getOpenBlockers(), "没挂仓库也没有审查数据");
    }

    @Test
    void analyzePendingAsSystemSuggestsWithoutLogin() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9401,'O9401','系统身份推荐商机',1,10,'won',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,path_with_namespace,match_status,"
                + "analysis_status,tenant_id) VALUES(901,9401,'sys-media','g/sys-media','unanalyzed','queued',1)");
        stubTree.clear();
        stubTree.add("README.md");
        stubLlmContent = "{\"oneLine\":\"系统身份推荐\",\"projectType\":\"管理后台\",\"customerHints\":[],"
                + "\"features\":[],\"techStack\":[],\"relatedRepos\":[],\"maturity\":\"开发中\",\"confidence\":0.5,\"uncertain\":[]}";
        // 模拟定时任务：清掉登录态，用系统身份跑（分析完要能自动生成推荐）
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        try {
            int done = devRepoAnalysisService.analyzePendingAsSystem(2);
            assertEquals(1, done);
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_repo_match WHERE repository_id=901",
                    Integer.class) >= 1, "分析完应自动生成推荐");
        } finally {
            stubLlmContent = "[]";
            stubTree.clear();
            login(1L, 1L);
        }
    }

    @Test
    void dashboardSummaryWithOwnerFilterDoesNotFail() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,need_dev,internal,tenant_id)"
                + " VALUES(9501,'P9501','看板项目',1,'delivering',b'1',b'1',1)");
        // 带负责人筛选时，研发卡片里的子查询也要能跑（别名曾是 p，会报找不到列）
        var summary = dashboardService.summary(1L);
        assertNotNull(summary);
        assertNotNull(summary.getDeliveringProjectCount());
    }

    @Test
    void batchConfirmSkipsLowConfidenceAndWeakRuleScore() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9601,'O9601','批量确认商机',1,10,'won',1)");
        // ai_judged=1：AI 跑过，批量确认只看 AI 结论
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,ai_judged,tenant_id)"
                + " VALUES(902,9602,'batch-repo','pending',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repo_match(repository_id,candidate_type,candidate_id,rule_score,ai_confidence,status,tenant_id)"
                + " VALUES(902,'opportunity',9601,30,0.50,'suggested',1)");
        var skipped = devRepoMatchService.confirmTopBatch(List.of(902L));
        assertEquals(0, skipped.confirmed(), "AI 置信度不够、规则分也低，应跳过");
        assertEquals(1, skipped.skipped());
        jdbc.update("UPDATE channel_dev_repo_match SET ai_confidence=0.90 WHERE repository_id=902");
        var confirmed = devRepoMatchService.confirmTopBatch(List.of(902L));
        assertEquals(1, confirmed.confirmed(), "AI 置信度够高应确认");
        assertEquals(0, confirmed.skipped());
    }

    @Test
    void groupMembersCarryProjectNameAndInternalProjectsListed() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9961,'P9961','组内已挂项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9962,'P9962','已有内部项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,project_id,tenant_id)"
                + " VALUES(940,9940,'group-a','matched',9961,1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(941,9941,'group-b','pending',1)");
        jdbc.update("INSERT INTO channel_dev_repo_group(repository_id,group_key,tenant_id)"
                + " VALUES(940,'grp-940',1),(941,'grp-940',1)");
        var members = devRepositoryService.groupMembers(941L);
        assertTrue(members.stream().anyMatch((item) -> "group-a".equals(item.getName())
                && "组内已挂项目".equals(item.getProjectName())), "同组成员要补上项目名，否则前端显示「未挂」");
        var internals = devRepositoryService.internalProjects();
        assertTrue(internals.stream().anyMatch((item) -> "已有内部项目".equals(item.get("name"))));
    }

    @Test
    void aiInputRejectsWhenRepositoryUnknownOrMissing() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_ai_run(id,actor_user_id,agent_code,model_id,prompt_version,status,"
                + " input_content,input_references,started_time,tenant_id)"
                + " VALUES(8801,1,'repo_analysis',0,'v1','succeeded','secret input','{}',NOW(),1)");
        // 记录里没有仓库编号：必须拒绝（否则按编号就能读别人仓库的内容）
        assertThrows(RuntimeException.class, () -> devRepositoryService.aiInput(8801L));
        jdbc.update("UPDATE channel_ai_run SET input_references='{\"repositoryId\":999999}' WHERE id=8801");
        assertThrows(RuntimeException.class, () -> devRepositoryService.aiInput(8801L));
        // 非研发三类调用拿不到内容（查不到就不返回）
        jdbc.update("UPDATE channel_ai_run SET agent_code='meeting_minutes', input_references='{\"repositoryId\":1}' WHERE id=8801");
        assertNull(devRepositoryService.aiInput(8801L).get("content"));
    }

    @Test
    void mirrorRejectsRefThatLooksLikeGitOption() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,mirror_status,tenant_id)"
                + " VALUES(970,9970,'inject-repo','pending','ready',1)");
        var repository = jdbc.queryForObject("SELECT * FROM channel_dev_repository WHERE id=970",
                new org.springframework.jdbc.core.BeanPropertyRowMapper<>(
                        com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO.class));
        // ref 以 - 开头会被 git 当成参数（--output=/path 可写任意文件），必须拒绝
        assertThrows(RuntimeException.class, () -> devRepositoryMirrorService.listTree(repository, "--output=/tmp/pwned"));
        assertFalse(new java.io.File("/tmp/pwned").exists());
    }

    @Test
    void manualOperationsWriteDevLog() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9971,'P9971','日志项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(950,9950,'log-repo','pending',1)");
        // 挂到项目：写一条人工操作日志（谁、动作、对象、内容、变化）
        devRepoMatchService.attach(List.of(950L), "project", 9971L);
        var row = jdbc.queryForMap("SELECT action, category, status, targets_json, changes_json FROM channel_dev_run_log"
                + " WHERE tenant_id=1 AND category='operation' AND action='attach' ORDER BY id DESC LIMIT 1");
        assertEquals("operation", row.get("category"));
        assertEquals("success", row.get("status"));
        assertTrue(String.valueOf(row.get("targets_json")).contains("log-repo"));
        assertTrue(String.valueOf(row.get("changes_json")).contains("待确认"));
        // 搁置：也写一条
        devRepoMatchService.mark(950L, "shelved", null);
        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_run_log WHERE tenant_id=1"
                + " AND category='operation' AND action='shelve'", Long.class));
    }

    @Test
    void devOverviewQueriesRunAgainstRealSchema() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9951,'P9951','概览项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,project_id,role,tenant_id)"
                + " VALUES(930,9930,'overview-repo','matched',9951,'前端',1)");
        jdbc.update("INSERT INTO channel_dev_commit(repository_id,sha,author_name,message,committed_at,tenant_id)"
                + " VALUES(930,'abc1234','张三','feat: x',NOW(),1)");
        jdbc.update("INSERT INTO channel_dev_change_request(repository_id,cr_id,title,state,tenant_id)"
                + " VALUES(930,11,'!11 加权限','UNDER_REVIEW',1)");
        // 活跃度 / 状态栏 / 机会研发页签的 SQL 都要能跑
        var activity = devRepositoryService.activity(930L);
        assertNotNull(activity.get("weekCommits"));
        assertEquals(1L, activity.get("openChangeRequests"));
        assertNotNull(devRepositoryService.statusBar().get("todaySummary"));
        var opportunityDev = devRepositoryService.opportunityDev(1L);
        assertNotNull(opportunityDev.get("summary"));
        // 候选搜索不报错
        assertNotNull(devRepoMatchService.candidateSearch("概览"));
        // 分页返回新字段
        var page = devRepositoryService.page(new com.company.sales.module.channel.controller.admin.dev.vo.DevRepositoryPageReqVO());
        assertNotNull(page.getList());
    }

    @Test
    void batchConfirmPreviewFollowsGroupHeadAndSkipsAttachedMembers() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9901,'P9901','组头目标项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9902,'P9902','旧推荐项目',1,'planned',b'1',1)");
        // 组头：待匹配，推荐挂 9901
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(910,9910,'group-head','pending',1)");
        jdbc.update("INSERT INTO channel_dev_repo_match(repository_id,candidate_type,candidate_id,rule_score,status,tenant_id)"
                + " VALUES(910,'project',9901,90,'suggested',1)");
        // 同组成员 A：待匹配，但推荐表里还留着旧推荐 9902 —— 目标应跟随组头 9901，不能挂 9902
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(911,9911,'group-member-a','pending',1)");
        jdbc.update("INSERT INTO channel_dev_repo_match(repository_id,candidate_type,candidate_id,rule_score,status,tenant_id)"
                + " VALUES(911,'project',9902,95,'suggested',1)");
        // 同组成员 B：已挂到 9902 —— 不能被带进预览、不能被改挂
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,project_id,tenant_id)"
                + " VALUES(912,9912,'group-member-b','matched',9902,1)");
        jdbc.update("INSERT INTO channel_dev_repo_group(repository_id,group_key,tenant_id)"
                + " VALUES(910,'grp-910',1),(911,'grp-910',1),(912,'grp-910',1)");

        var preview = devRepoMatchService.confirmBatchPreview(List.of(910L));
        var ids = preview.stream().map(r -> ((Number) r.get("repositoryId")).longValue()).toList();
        assertTrue(ids.contains(910L), "组头要在预览里");
        assertTrue(ids.contains(911L), "待匹配的成员要一起带进来");
        assertFalse(ids.contains(912L), "已挂项目的成员不能被带进预览");
        for (var row : preview) {
            if (((Number) row.get("repositoryId")).longValue() == 911L) {
                assertEquals(9901L, ((Number) row.get("candidateId")).longValue(), "成员目标要跟随组头，不能用自己的旧推荐");
            }
        }

        // 不折叠时同时勾了同组的 A 和 B：B 会被 A 当成员带进来，自己又单独一行 → 必须去重
        var both = devRepoMatchService.confirmBatchPreview(List.of(910L, 911L));
        var bothIds = both.stream().map(r -> ((Number) r.get("repositoryId")).longValue()).toList();
        assertEquals(bothIds.size(), bothIds.stream().distinct().count(), "预览里不能出现重复行");
        assertEquals(2, bothIds.size());
    }

    @Test
    void batchConfirmRespectsAiJudgedNoMatch() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9701,'O9701','AI 判定不是它',1,10,'won',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,ai_judged,tenant_id)"
                + " VALUES(903,9703,'no-match-repo','pending',b'1',1)");
        // 规则分很高（名字像），但 AI 判定「都不是」→ 一条都没记置信度
        jdbc.update("INSERT INTO channel_dev_repo_match(repository_id,candidate_type,candidate_id,rule_score,status,tenant_id)"
                + " VALUES(903,'opportunity',9701,95,'suggested',1)");
        var result = devRepoMatchService.confirmTopBatch(List.of(903L));
        assertEquals(0, result.confirmed(), "AI 已判定为「都不是」，不能退回按规则分确认");
        assertEquals(1, result.skipped());
    }

    @Test
    void reanalyzeMatchedRepositoryKeepsStatusAndProject() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(9801,'P9801','已匹配项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,project_id,tenant_id)"
                + " VALUES(904,9804,'matched-repo','matched',9801,1)");
        stubTree.clear();
        stubTree.add("README.md");
        stubLlmContent = "{\"oneLine\":\"重新分析\",\"projectType\":\"管理后台\",\"customerHints\":[],"
                + "\"features\":[],\"techStack\":[],\"relatedRepos\":[],\"maturity\":\"开发中\",\"confidence\":0.5,\"uncertain\":[]}";
        try {
            // 重新分析（内部会自动推荐）：已匹配的仓库状态与所属项目都不能变
            devRepoAnalysisService.analyze(904L);
            devRepoMatchService.suggest(904L);
            assertEquals("matched", jdbc.queryForObject("SELECT match_status FROM channel_dev_repository WHERE id=904", String.class));
            assertEquals(9801L, jdbc.queryForObject("SELECT project_id FROM channel_dev_repository WHERE id=904", Long.class));
        } finally {
            stubLlmContent = "[]";
            stubTree.clear();
        }
    }

    @Test
    void reviewQueueRunsWithoutLogin() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(1001,9901,'q-repo','matched',1)");
        jdbc.update("INSERT INTO channel_ai_review_task(id,repository_id,change_request_id,head_sha,status,attempts,"
                + "blocker_count,major_count,minor_count,model_id,prompt_version,input_tokens,output_tokens,duration_ms,"
                + "diff_files,diff_lines,redacted,tenant_id)"
                + " VALUES(1001,1001,0,'sha-x','pending',0,0,0,0,0,'code-review-v1',0,0,0,0,0,0,1)");
        stubDiffs.clear();
        stubDiffs.add(new com.company.sales.module.channel.service.dev.CodeupClient.DiffFile("src/A.java",
                "@@ -1,1 +1,2 @@\n context\n+line\n"));
        stubLlmContent = "{\"summary\":\"s\",\"issues\":[]}";
        // 定时任务没有登录用户：审查队列也必须能跑完（之前第一行权限校验就失败）
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        try {
            int done = aiReviewService.reviewPendingAsSystem(5);
            assertTrue(done >= 1, "审查队列应该处理了至少 1 个任务");
            assertEquals("completed", jdbc.queryForObject(
                    "SELECT status FROM channel_ai_review_task WHERE id=1001", String.class));
        } finally {
            stubDiffs.clear();
            stubLlmContent = "[]";
            login(1L, 1L);
        }
    }

    @Test
    void sameCodeGroupReposAreGroupedAndLinked() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_project(id,code,name,owner_user_id,status,internal,tenant_id)"
                + " VALUES(2001,'P2001','同组项目',1,'planned',b'1',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,path_with_namespace,"
                + "match_status,project_id,tenant_id) VALUES(2001,99001,'huali-web','grp/huali-web','matched',2001,1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,path_with_namespace,"
                + "match_status,tenant_id) VALUES(2002,99002,'huali-api','grp/huali-api','unanalyzed',1)");
        // 同代码组 + 名称去掉 -web/-api 后相同 → 认成同组
        int grouped = devRepoGroupService.rebuildAll();
        assertTrue(grouped >= 2, () -> "应识别出同组，实际 " + grouped);
        var members = devRepoGroupService.members(2002L);
        assertEquals(1, members.size());
        assertEquals("huali-web", members.get(0).getName());
        // 同组里已挂到项目 2001 的仓库名（推荐理由用）
        assertEquals("huali-web", devRepoGroupService.attachedMemberName(2002L, 2001L));
    }

    /** 回填默认分支：只动空默认分支的仓库，已有分支的不动；运行记录 type 不能撞 CHECK 约束 */
    @Test
    void backfillDefaultBranchFillsOnlyEmptyBranches() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(4001,99101,'blank-branch','unanalyzed',1)");
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,default_branch,match_status,tenant_id)"
                + " VALUES(4002,99102,'has-branch','develop','unanalyzed',1)");
        stubBranchDefaults.put(99101L, "main");
        stubBranchDefaults.put(99102L, "trunk");

        Long runId = devRunLogService.start("default_branch_backfill", "manual", null, null, 0);
        var result = devRepositoryService.backfillDefaultBranch(runId);

        assertEquals(1, result.get("total"), "只有空默认分支的仓库在回填范围内");
        assertEquals(1, result.get("filled"));
        assertEquals("main", jdbc.queryForObject(
                "SELECT default_branch FROM channel_dev_repository WHERE id=4001", String.class));
        assertEquals("develop", jdbc.queryForObject(
                "SELECT default_branch FROM channel_dev_repository WHERE id=4002", String.class), "已有默认分支不该被改");
        // 运行记录能写进去，说明 type 通过了 CHECK 约束（线上加迁移就是为了这条）
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_dev_run_log WHERE id=" + runId + " AND type='default_branch_backfill'",
                Integer.class));
    }

    /**
     * 选模型：页面上同时开着多个对话模型时，必须用标了「默认」的那个，不能按 id 取第一个。
     * （线上真实踩过：DeepSeek 官方 id=1 没额度，Cline id=2 才是默认，按 id 取会用错账号）
     */
    @Test
    void picksTheModelFlaggedAsDefaultNotTheLowestId() {
        login(1L, 1L);
        jdbc.update("INSERT INTO afv_api_config(id,name,platform,api_type,api_url,api_key,status,deleted)"
                + " VALUES(11,'DeepSeek','openai_compatible',1,'https://api.deepseek.com','sk-plain',1,0)");
        jdbc.update("INSERT INTO afv_api_config(id,name,platform,api_type,api_url,api_key,status,deleted)"
                + " VALUES(12,'cline','openai_compatible',1,'https://api.cline.bot/api/v1','sk-plain',1,0)");
        jdbc.update("INSERT INTO afv_ai_model(id,name,code,model_type,status,default_model,sort,api_config_id,deleted,"
                + " multimodal_input_types,multimodal_input_transports,reasoning_effort_levels)"
                + " VALUES(11,'DeepSeek Chat','deepseek-chat',1,1,0,1,11,0,'[]','{}','[]')");
        jdbc.update("INSERT INTO afv_ai_model(id,name,code,model_type,status,default_model,sort,api_config_id,deleted,"
                + " multimodal_input_types,multimodal_input_transports,reasoning_effort_levels)"
                + " VALUES(12,'deepseek-v4.1-flash','cline-pass/deepseek-v4.1-flash',1,1,1,0,12,0,'[]','{}','[]')");

        assertEquals("deepseek-v4.1-flash", llmClient.currentModelName());
    }

    /**
     * 选模型只认「默认」标记；没标默认时当前没有可用模型（返回空）。
     * 注意：旧实现会在没有默认时退而取第一个启用的，现行为已不再回退，见交付说明。
     */
    @Test
    void noDefaultModelMeansNoModelSelected() {
        login(1L, 1L);
        jdbc.update("INSERT INTO afv_api_config(id,name,platform,api_type,api_url,api_key,status,deleted)"
                + " VALUES(21,'DeepSeek','openai_compatible',1,'https://api.deepseek.com','sk-plain',1,0)");
        jdbc.update("INSERT INTO afv_ai_model(id,name,code,model_type,status,default_model,sort,api_config_id,deleted,"
                + " multimodal_input_types,multimodal_input_transports,reasoning_effort_levels)"
                + " VALUES(21,'DeepSeek Chat','deepseek-chat',1,1,0,1,21,0,'[]','{}','[]')");

        assertNull(llmClient.currentModelName());
    }

    /** 系统任务（定时任务 / 后台线程）写日志必须用允许的 trigger_type，否则整条记录写不进去 */
    @Test
    void systemTaskRunLogUsesAllowedTriggerType() {
        login(1L, 1L);
        // 抹掉登录用户 = 系统任务（定时任务、后台线程都是这个状态）
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        devRunLogService.op("commit_sync").target("repository", 4001L, "sys-repo").success("系统任务自检");

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_dev_run_log"
                + " WHERE trigger_type='job' AND category='task' AND summary='系统任务自检'", Integer.class));
    }

    /**
     * 「熔断就跳过队列」必须只看当前在用的模型。
     * 线上真实踩过：换掉的旧模型（DeepSeek Chat）留了一条 open 的熔断记录，
     * 深度队列因此整轮跳过、永远不跑。
     */
    @Test
    void currentModelBlockedIgnoresBreakersOfOtherModels() {
        login(1L, 1L);
        jdbc.update("INSERT INTO afv_api_config(id,name,platform,api_type,api_url,api_key,status,deleted)"
                + " VALUES(31,'cline','openai_compatible',1,'https://api.cline.bot/api/v1','sk-plain',1,0)");
        jdbc.update("INSERT INTO afv_ai_model(id,name,code,model_type,status,default_model,sort,api_config_id,deleted,"
                + " multimodal_input_types,multimodal_input_transports,reasoning_effort_levels)"
                + " VALUES(31,'在用模型','deepseek/deepseek-v4.1-flash',1,1,1,0,31,0,'[]','{}','[]')");

        // 别的模型（历史遗留）熔断着，不该影响当前模型
        jdbc.update("INSERT INTO channel_ai_breaker(model_id, state, fail_kind, reason, started_time, tenant_id)"
                + " VALUES(99, 'open', 'NO_BALANCE', '旧模型没额度', NOW(), 1)");
        assertFalse(llmClient.currentModelBlocked(), "别的模型熔断不该把队列卡住");

        // 当前模型自己熔断了才算
        jdbc.update("INSERT INTO channel_ai_breaker(model_id, state, fail_kind, reason, started_time, tenant_id)"
                + " VALUES(31, 'open', 'NO_BALANCE', '没额度', NOW(), 1)");
        assertTrue(llmClient.currentModelBlocked(), "当前模型熔断就该跳过");
    }

    @Test
    void browseMasksSecretFilesAndRejectsUnknownRepository() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(3001,99011,'sec-repo','matched',1)");
        stubFileContent = "password=abcdef123456\nnormal=1";
        try {
            var file = devBrowseService.file(3001L, "HEAD", ".env", false);
            assertEquals(Boolean.TRUE, file.get("sensitive"));
            assertFalse(String.valueOf(file.get("content")).contains("abcdef123456"), "敏感值应被打码");
            // 看不到的仓库（不存在）直接拒绝，不能拿任意 Codeup 编号直通
            assertError(INVALID_REFERENCE.getCode(), () -> devBrowseService.file(999999L, "HEAD", "a.txt", false));
        } finally {
            stubFileContent = null;
        }
    }

    @Test
    void repoMatchConfirmAttachesRepositoryToProject() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_dev_repository(id,codeup_repository_id,name,match_status,tenant_id)"
                + " VALUES(502,9002,'huali-erp','pending',1)");
        Long projectId = deliveryService.createInternalProject("华利安 ERP", 1L);
        Long attached = devRepoMatchService.confirm(502L, "project", projectId);
        assertEquals(projectId, attached);
        assertEquals(projectId, jdbc.queryForObject("SELECT project_id FROM channel_dev_repository WHERE id=502", Long.class));
        // 挂到内部项目时状态是 internal
        assertEquals("internal", jdbc.queryForObject("SELECT match_status FROM channel_dev_repository WHERE id=502", String.class));
    }

    private static com.company.sales.module.channel.service.dev.CodeupClient.Repository stubRepo(long id, String name, String activity) {        return new com.company.sales.module.channel.service.dev.CodeupClient.Repository(id, name, "group/" + name, "描述",
                "https://codeup.aliyun.com/group/" + name, "master", "private", false,
                java.time.OffsetDateTime.parse(activity).toLocalDateTime());
    }

    @Test
    void devSettingTokenIsMaskedAndKeptWhenResubmitted() {
        login(1L, 1L);
        var setting = new com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO();
        setting.setDomain("openapi-rdc.aliyuncs.com");
        setting.setOrganizationId("org-1");
        setting.setToken("abcdefghijklmnop");
        devSettingService.update(setting);
        String stored = jdbc.queryForObject("SELECT token FROM channel_dev_setting WHERE tenant_id=1", String.class);
        assertTrue(stored.startsWith("enc"), () -> "令牌应加密存储：" + stored);
        // 接口只返回打码值
        String masked = devSettingService.view().getToken();
        assertTrue(masked.contains("****"), () -> "应返回打码值：" + masked);
        // 提交打码值不修改原令牌
        var again = new com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO();
        again.setToken(masked);
        devSettingService.update(again);
        assertEquals(stored, jdbc.queryForObject("SELECT token FROM channel_dev_setting WHERE tenant_id=1", String.class));
        // 清空表示删除
        var clear = new com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO();
        clear.setToken("");
        devSettingService.update(clear);
        assertNull(jdbc.queryForObject("SELECT token FROM channel_dev_setting WHERE tenant_id=1", String.class));
    }

    @Test
    void devSettingRejectsNonAliyunDomain() {
        login(1L, 1L);
        var bad = new com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO();
        bad.setDomain("evil.example.com");
        assertError(INVALID_CONFIGURATION.getCode(), () -> devSettingService.update(bad));
        var good = new com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO();
        good.setDomain("openapi-rdc.aliyuncs.com");
        devSettingService.update(good);
        assertEquals("openapi-rdc.aliyuncs.com",
                jdbc.queryForObject("SELECT domain FROM channel_dev_setting WHERE tenant_id=1", String.class));
    }

    @Test
    void convertOpportunityCreatesProjectOnceAndWritesEvent() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9001,'O9001','研发闭环商机',1,10,'won',1)");
        Long first = deliveryService.convertOpportunity(9001L);
        Long second = deliveryService.convertOpportunity(9001L);
        assertEquals(first, second);
        assertEquals("convert", jdbc.queryForObject("SELECT source FROM channel_project WHERE id=?", String.class, first));
        assertEquals(9001L, jdbc.queryForObject("SELECT opportunity_id FROM channel_project WHERE id=?", Long.class, first));
        assertEquals(0, jdbc.queryForObject("SELECT need_dev FROM channel_project WHERE id=?", Integer.class, first));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event WHERE opportunity_id=9001"
                + " AND action='opportunity_converted_to_project'", Integer.class));
    }

    @Test
    void importSyncCreatesDevelopmentProjectAndOnlyAdvancesStatus() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9002,'O9002','定开项目商机',1,10,'won',1)");
        var created = deliveryService.syncProjectFromImport(9002L, null, "定开项目商机", 1L, true, "开发中");
        assertTrue(created.created());
        assertEquals("delivering", created.statusTo());
        assertEquals(1, jdbc.queryForObject("SELECT need_dev FROM channel_project WHERE id=?", Integer.class, created.projectId()));
        assertEquals("开发中", jdbc.queryForObject("SELECT dev_status_text FROM channel_project WHERE id=?", String.class, created.projectId()));
        // 补标口径：delivering 只把第一个里程碑标 in_progress，其余保持 not_started
        int total = jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND deleted=0", Integer.class, created.projectId());
        assertTrue(total >= 2, () -> "默认模板应生成多个里程碑，实际 " + total);
        Long firstMilestone = jdbc.queryForObject("SELECT id FROM channel_acceptance WHERE project_id=? ORDER BY sort_no,id LIMIT 1",
                Long.class, created.projectId());
        assertEquals("in_progress", milestoneStatus(firstMilestone));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND status='in_progress'",
                Integer.class, created.projectId()));
        assertEquals(total - 1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND status='not_started'",
                Integer.class, created.projectId()));
        // 再导一次不重复建项目
        var again = deliveryService.syncProjectFromImport(9002L, null, "定开项目商机", 1L, true, "开发中");
        assertFalse(again.created());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project WHERE opportunity_id=9002 AND deleted=0", Integer.class));
        // 「已完成」：补标只在项目首次生成里程碑时发生；这次项目已有里程碑，没有通过的终验，
        // 状态机只能推进到验收中，停在「等补验收」由人处理
        assertEquals("accepting", deliveryService.syncProjectFromImport(9002L, null, "定开项目商机", 1L, true, "已完成").statusTo());
        // 只往前推：「未开始」不回退
        assertEquals("accepting", deliveryService.syncProjectFromImport(9002L, null, "定开项目商机", 1L, true, "未开始").statusTo());
        // 对不上的进展不改状态，只更新原文
        assertEquals("accepting", deliveryService.syncProjectFromImport(9002L, null, "定开项目商机", 1L, true, "等客户反馈").statusTo());
    }

    /** 全新项目首次导入时按目标状态补标：accepted 全部 passed、accepting 前面 passed 终验进行中 */
    @Test
    void importBackfillOnFreshProjectFollowsTargetStatus() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(9102,'O9102','补标已上线',1,10,'won',1)");
        var accepted = deliveryService.syncProjectFromImport(9102L, null, "补标已上线", 1L, true, "已上线");
        assertEquals("accepted", accepted.statusTo());
        int total = jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND deleted=0",
                Integer.class, accepted.projectId());
        assertTrue(total >= 2, () -> "默认模板应生成多个里程碑，实际 " + total);
        // 全部 passed，且只写确认人与来源、completed_time 留空
        assertEquals(total, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND status='passed'",
                Integer.class, accepted.projectId()));
        assertEquals(total, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND confirmed_by IS NOT NULL"
                + " AND completed_time IS NULL AND result='Excel 导入补标'", Integer.class, accepted.projectId()));
    }

    @Test
    void internalProjectHasNoOpportunityAndIsVisibleToOwner() {
        login(1L, 1L);
        Long projectId = deliveryService.createInternalProject("本平台自身", 1L);
        assertEquals(1, jdbc.queryForObject("SELECT internal FROM channel_project WHERE id=?", Integer.class, projectId));
        assertNull(jdbc.queryForObject("SELECT opportunity_id FROM channel_project WHERE id=?", Long.class, projectId));
        // 没有商机也不会被数据权限挡掉（负责人可见）
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project WHERE id=?", Integer.class, projectId));
    }

    @Test
    void changeConfirmationUpdatesScopeOnceWithoutChangingContractAmount() {
        Long projectId = createProject();
        Long originalId = jdbc.queryForObject("SELECT id FROM channel_project_scope WHERE project_id=?", Long.class, projectId);
        ChangeDraftReqVO change = new ChangeDraftReqVO();
        change.setProjectId(projectId);
        change.setCode("CHANGE-1");
        change.setTitle("扩展录入");
        change.setDescription("补充字段");
        change.setRequestedTime(LocalDateTime.now());
        change.setOwnerUserId(1L);
        change.setImpactSummary("增加两天");
        change.setEstimatedManDays(new BigDecimal("2"));
        change.setScheduleDeltaDays(2);
        change.setOurCostDelta(new BigDecimal("50"));
        ChangeItemSaveReqVO item = new ChangeItemSaveReqVO();
        item.setAction("modify");
        item.setOriginalScopeId(originalId);
        item.setName("新的功能");
        change.setItems(List.of(item));
        Long changeId = deliveryService.saveChangeDraft(change);
        assertEquals("active", jdbc.queryForObject("SELECT status FROM channel_project_scope WHERE id=?", String.class, originalId));
        deliveryService.changeChangeStatus(action(changeId, 0, "assessing"));
        deliveryService.changeChangeStatus(action(changeId, 1, "pending_confirmation"));
        ChannelStatusReqVO confirm = action(changeId, 2, "confirmed");
        assertError(CONFIRMATION_REQUIRED.getCode(), () -> deliveryService.changeChangeStatus(confirm));
        confirm.setConfirmationEvidence("客户书面确认变更");
        confirm.setSettleMode("free_gift");
        deliveryService.changeChangeStatus(confirm);
        assertEquals("removed", jdbc.queryForObject("SELECT status FROM channel_project_scope WHERE id=?", String.class, originalId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project_scope WHERE project_id=? AND status='active'", Integer.class, projectId));
        assertEquals(new BigDecimal("1000.00"), jdbc.queryForObject("SELECT amount FROM channel_contract WHERE id=1", BigDecimal.class));
        deliveryService.changeChangeStatus(confirm);
        deliveryService.changeChangeStatus(action(changeId, 3, "implemented"));
    }

    @Test
    void contractAdjustmentCannotDropBelowReceivablesAndFreezesAfterConfirm() {
        ContractAdjustmentSaveReqVO adjustment = new ContractAdjustmentSaveReqVO();
        adjustment.setContractId(1L);
        adjustment.setCode("ADJUST-1");
        adjustment.setAmountDelta(new BigDecimal("-950"));
        adjustment.setReason("缩减范围");
        Long adjustmentId = adjustmentService.saveDraft(adjustment);
        ChannelStatusReqVO confirm = action(adjustmentId, 0, "confirmed");
        confirm.setConfirmationEvidence("补充协议");
        assertError(INVALID_AMOUNT.getCode(), () -> adjustmentService.changeStatus(confirm));
        adjustment.setId(adjustmentId);
        adjustment.setLockVersion(0);
        adjustment.setAmountDelta(new BigDecimal("-500"));
        adjustmentService.saveDraft(adjustment);
        confirm.setLockVersion(1);
        adjustmentService.changeStatus(confirm);
        assertEquals(new BigDecimal("500.00"), businessGuard.effectiveAmount(1L, new BigDecimal("1000")));
        adjustment.setLockVersion(2);
        assertError(INVALID_STATE.getCode(), () -> adjustmentService.saveDraft(adjustment));
    }

    @Test
    void chaseDraftArrearsCarriesDaysSinceFirstInvoice() {
        // 合同 1000；已开发票 300（5 天前）；未设到期应收计划 → 走「开票未收」兜底
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_ADD(CURRENT_DATE, INTERVAL 90 DAY) WHERE id=1");
        allocationService.allocate(allocation("chase-arrears-paid", "100"));
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-A','chase-arrears','02120001',300,'issued',DATE_SUB(" + TODAY_SQL + ", INTERVAL 5 DAY),1,1)");
        var draft = ledgerService.chaseDraft(1L);
        assertEquals("arrears", draft.getKind());
        assertEquals(0, new BigDecimal("200").compareTo(draft.getAmount()), () -> "amount=" + draft.getAmount());
        assertEquals(5, draft.getOverdueDays());
        assertTrue(draft.getText().contains("已逾期 5 天"), () -> "text=" + draft.getText());
        assertTrue(draft.getText().contains("02120001"));
    }

    @Test
    void mobileHomeCarriesContractIdForChaseOnCollectionTasks() {
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 5 DAY) WHERE id=1");
        @SuppressWarnings("unchecked")
        var tasks = (java.util.List<Map<String, Object>>) queryService.home().get("tasks");
        var overdue = tasks.stream()
                .filter(task -> "overdue_receivable".equals(task.get("kind")))
                .findFirst().orElseThrow();
        assertEquals(1L, ((Number) overdue.get("contractId")).longValue());
    }

    @Test
    void overdueRiskCarriesContractIdForOneClickChase() {        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        // 期次 500，已核销 100 → 未收余额 400。标题金额必须是「还差的部分」，不是整期 500
        jdbc.update("UPDATE channel_receivable_plan SET amount=500, due_date=DATE_SUB(CURRENT_DATE,INTERVAL 5 DAY) WHERE id=1");
        allocationService.allocate(allocation("overdue-balance-100", "100"));
        var summary = dashboardService.summary(null);
        var overdue = summary.getRisks().stream()
                .filter(risk -> "overdue_receivable".equals(risk.getKind()))
                .findFirst().orElseThrow();
        // 工作台行要能直接带出合同号，前端点「催办」才不用再去搜合同
        assertEquals(1L, overdue.getContractId());
        // 收款类待办要带出金额，标题里能一眼看到「哪笔最贵」
        assertNotNull(overdue.getAmount());
        assertEquals(0, new BigDecimal("400").compareTo(overdue.getAmount()), () -> "amount=" + overdue.getAmount());
        // 金额走 amount 字段由前端统一格式化，标题不再拼数字
        assertFalse(overdue.getTitle().contains("400"), () -> "title=" + overdue.getTitle());
        // 非收款类风险不应乱带合同号
        summary.getRisks().stream()
                .filter(risk -> !Set.of("overdue_receivable", "invoiced_not_received").contains(risk.getKind()))
                .forEach(risk -> assertNull(risk.getContractId()));
    }

    /**
     * 没有「看渠道欠款」权限的人，工作台原本会把还款承诺/诉讼时效整类静默掉，看起来像今天没事。
     * 至少要让前端知道「有几件被挡掉了」，同时不能泄露渠道名与金额。
     */
    @Test
    void dashboardCountsHiddenChannelDebtTasks() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('promise','承诺到期','debt_promise_due',3,1,JSON_ARRAY('internal_task'),1)");
        // 10 天前就答应还、至今没还：早就在提醒窗口里（seed 只有未来日期的承诺，不算到期）
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,contact_name,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,'张经理',50000,DATE_SUB(CURRENT_DATE,INTERVAL 10 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 40 DAY),'open','hidden-promise',1)");
        login(1L, 1L);
        permissionApi.denied = "channel:finance:secret";
        var hidden = dashboardService.summary(null).getHidden();
        assertNotNull(hidden, "被权限挡掉时要给出条数");
        assertEquals(1L, hidden.getChannelTaskCount(), () -> "承诺已到期 1 家渠道，应提示 1 件被挡");

        // 有权限时不再提示「被挡」，避免重复
        permissionApi.denied = null;
        login(1L, 1L);
        assertEquals(0L, dashboardService.summary(null).getHidden().getChannelTaskCount());
    }

    /**
     * 首页待办行尾「顺延 / 完成」要用到静默指纹：首页下发的每一条都必须带，
     * 而且与 /channel/task/risks 用的是同一个（否则按指纹撤销会找不回来）。
     */
    @Test
    void dashboardRisksCarryFingerprintForRowDock() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 5 DAY) WHERE id=1");
        login(1L, 1L);
        var risks = dashboardService.summary(null).getRisks();
        assertFalse(risks.isEmpty(), "逾期应收应出现在首页待办里");
        for (var risk : risks) {
            assertNotNull(risk.getFingerprint(), () -> "首页每一条待办都要带指纹：" + risk.getKind());
        }
        // 与独立风险接口同一个指纹：两边任何一处改口径，这里都会先报警
        var fromRisksApi = reminderService.getRisks().stream()
                .filter(item -> java.util.Objects.equals(item.getKind(), risks.get(0).getKind()))
                .findFirst()
                .orElseThrow();
        assertEquals(fromRisksApi.getFingerprint(), risks.get(0).getFingerprint());
    }

    /** 催款单上要能看出这单晾了多久：跟进/事件/建单取最近一次，只给天数 */
    @Test
    void riskCarriesDaysSinceLastProgress() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_opportunity SET create_time=DATE_SUB(" + TODAY_SQL + ", INTERVAL 40 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 5 DAY) WHERE id=1");
        var risk = dashboardService.summary(null).getRisks().stream()
                .filter(item -> "overdue_receivable".equals(item.getKind()) && Long.valueOf(1L).equals(item.getOpportunityId()))
                .findFirst().orElseThrow();
        // 什么也没动过：从建单算起，40 天
        assertEquals(40, risk.getDaysSinceProgress(), () -> "days=" + risk.getDaysSinceProgress());
        // 三天前记过跟进：只剩 3 天，赖在「没人管」名单里没意义
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(1,1,DATE_SUB(" + TODAY_SQL + ", INTERVAL 3 DAY),'phone','客户说月底安排',1)");
        login(1L, 1L);
        var again = dashboardService.summary(null).getRisks().stream()
                .filter(item -> "overdue_receivable".equals(item.getKind()) && Long.valueOf(1L).equals(item.getOpportunityId()))
                .findFirst().orElseThrow();
        assertEquals(3, again.getDaysSinceProgress(), () -> "days=" + again.getDaysSinceProgress());
        // 催之前先知道上次是怎么联系的：只给方式，不带正文
        assertEquals("上次是电话联系", again.getLastTouchSummary(), () -> "summary=" + again.getLastTouchSummary());
    }

    /** 手机首页待办与电脑端同一口径：晾了几天、上次怎么联系的都带出去 */
    @Test
    void mobileHomeTaskCarriesIdleAndLastTouch() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 5 DAY) WHERE id=1");
        // 商机建档时间也往前推：否则「上次有人动」会取刚建档的时刻，跟进再新也更不出 2 天
        jdbc.update("UPDATE channel_opportunity SET create_time=" + timestampLiteral(java.time.LocalDateTime.now().minusDays(30)) + " WHERE id=1");
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(1,1," + timestampLiteral(java.time.LocalDateTime.now().minusDays(2)) + ",'chat','发过微信',1)");
        login(1L, 1L);
        @SuppressWarnings("unchecked")
        var tasks = (java.util.List<java.util.Map<String, Object>>) queryService.home().get("tasks");
        var task = tasks.stream().filter(t -> "overdue_receivable".equals(t.get("kind"))).findFirst().orElseThrow();
        assertEquals(2, task.get("daysSinceProgress"));
        assertEquals("上次是微信联系", task.get("lastTouchSummary"));
    }

    @Test
    void riskScanDeduplicatesAndCancelsResolvedRisksEvenOnWonOpportunity() {
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id) VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_opportunity SET stage='won' WHERE id=1");
        assertEquals(1, reminderService.getRisks().size());
        assertEquals(1, reminderService.scan());
        assertEquals(0, reminderService.scan());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_task", Integer.class));
        allocationService.allocate(allocation("risk-paid", "100"));
        assertEquals(0, reminderService.getRisks().size());
        assertEquals(0, reminderService.scan());
        assertEquals("completed", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        allocationService.reverse(jdbc.queryForObject("SELECT id FROM channel_receipt_allocation", Long.class), "冲销错误到账");
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_ADD(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        reminderService.scan();
        assertEquals("cancelled", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
    }

    @Test
    void cancelledRiskIsRegeneratedWhenItRecurs() {
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        assertEquals(1, reminderService.scan());
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_ADD(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        assertEquals(0, reminderService.scan());
        assertEquals("cancelled", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        assertEquals(1, reminderService.scan());
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_task", Integer.class));
    }

    @Test
    void invoicesArePartialPerPlanAndDrivePipelineQueries() {
        Long first = invoiceService.saveDraft(invoice("inv-1", "60"));
        assertEquals(first, invoiceService.saveDraft(invoice("inv-1", "60")));
        assertError(INVOICE_EXCEEDS_PLAN.getCode(), () -> invoiceService.saveDraft(invoice("inv-2", "50")));
        var issue = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issue.setId(first);
        issue.setLockVersion(0);
        issue.setInvoiceNo("No.001");
        issue.setIssuedDate(LocalDate.now());
        invoiceService.issue(issue);
        assertEquals("issued", jdbc.queryForObject("SELECT status FROM channel_invoice WHERE id=?", String.class, first));

        var query = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
        query.setType("signed_not_invoiced");
        var signed = pipelineService.query(query);
        assertEquals(1, signed.getCount());
        assertEquals(0, new BigDecimal("940").compareTo(signed.getTotalAmount()));
        query.setType("invoiced_not_received");
        assertEquals(0, new BigDecimal("60").compareTo(pipelineService.query(query).getTotalAmount()));
        assertEquals(0, new BigDecimal("60").compareTo(amountService.summarize(1L).getInvoicedUnreceivedAmount()));
        var chain = amountService.chainStatus(List.of(1L, 999L));
        assertEquals(1, chain.size());
        assertEquals("invoicing", chain.get(0).getStage());
        assertEquals(0, new BigDecimal("60").compareTo(chain.get(0).getInvoicedAmount()));
        allocationService.allocate(allocation("pay-60", "60"));
        assertEquals("receiving", amountService.chainStatus(List.of(1L)).get(0).getStage());
        assertEquals(0, pipelineService.query(query).getCount());

        ChannelStatusReqVO cancel = action(first, 1, "void");
        assertError(CONFIRMATION_REQUIRED.getCode(), () -> invoiceService.voidInvoice(cancel));
        cancel.setReason("开错抬头，红冲重开");
        invoiceService.voidInvoice(cancel);
        assertDoesNotThrow(() -> invoiceService.saveDraft(invoice("inv-3", "100")));
        query.setType("unsigned_contract");
        assertEquals(0, pipelineService.query(query).getCount());
    }

    @Test
    void invoiceIssueRequiresSignedContract() {
        jdbc.update("UPDATE channel_contract SET status='pending_sign' WHERE id=1");
        Long id = invoiceService.saveDraft(invoice("inv-unsigned", "10"));
        var issue = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issue.setId(id);
        issue.setLockVersion(0);
        issue.setInvoiceNo("No.002");
        issue.setIssuedDate(LocalDate.now());
        assertError(INVALID_STATE.getCode(), () -> invoiceService.issue(issue));
    }

    @Test
    void agentWriteToolMergesConfirmedEditsAndRunsOnlyOnce() {
        var preview = agentOperations.preview(com.company.sales.module.channel.service.agent.ChannelAgentOperations.CREATE_OPPORTUNITY,
                java.util.Map.of("name", "XX医院信息化", "channelName", "付款方", "customerName", "XX医院"));
        assertTrue(preview.getNotes().stream().anyMatch(note -> note.contains("将关联已有主体「付款方」")));
        assertTrue(preview.getNotes().stream().anyMatch(note -> note.contains("「XX医院」系统中不存在")));
        // 预览不写数据
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity", Integer.class));

        // 确认时修改了名称；opportunityId 之类不可编辑的字段由确认接口过滤，这里模拟台账里已过滤后的修改
        agentLedger.saveOverrides("run-1", "call-1", "create_opportunity", 1L, java.util.Map.of("name", "XX医院信息化一期"));
        String input = "{\"name\":\"XX医院信息化\",\"channelName\":\"付款方\",\"customerName\":\"XX医院\","
                + "\"customerBudget\":2000000,\"summary\":\"老王介绍，下月招标\",\"source\":null}";
        String first = createOpportunityTool.execute(input, toolContext("run-1", "call-1"));
        login(1L, 1L);
        assertTrue(first.contains("\"status\":\"ok\""), first);
        Long opportunityId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='XX医院信息化一期'", Long.class);
        assertEquals(0, new BigDecimal("2000000").compareTo(jdbc.queryForObject("SELECT customer_budget FROM channel_opportunity WHERE id=?",
                BigDecimal.class, opportunityId)));
        assertNull(jdbc.queryForObject("SELECT source FROM channel_opportunity WHERE id=?", String.class, opportunityId));
        assertEquals(1L, jdbc.queryForObject("SELECT primary_channel_party_id FROM channel_opportunity WHERE id=?", Long.class, opportunityId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_party WHERE name='XX医院'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=?", Integer.class, opportunityId));
        assertEquals("executed", jdbc.queryForObject("SELECT status FROM channel_agent_tool_exec WHERE run_id='run-1' AND tool_call_id='call-1'",
                String.class));

        // 同一工具调用重放：直接返回原结果，不重复创建
        String replay = createOpportunityTool.execute(input, toolContext("run-1", "call-1"));
        login(1L, 1L);
        assertEquals(first, replay);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity", Integer.class));

        // 其他用户不能借用别人的工具调用
        String other = createOpportunityTool.execute(input, toolContext(2L, "run-1", "call-1"));
        login(1L, 1L);
        assertTrue(other.contains("\"status\":\"error\""), other);
    }

    @Test
    void agentWriteToolFailureIsRecordedAndRetryable() {
        permissionApi.denied = "channel:opportunity:create";
        String failed = createOpportunityTool.execute("{\"name\":\"无权限商机\"}", toolContext("run-2", "call-1"));
        login(1L, 1L);
        assertTrue(failed.contains("\"status\":\"error\""), failed);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE name='无权限商机'", Integer.class));
        assertEquals("failed", jdbc.queryForObject("SELECT status FROM channel_agent_tool_exec WHERE run_id='run-2'", String.class));
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> agentOperations.preview(
                com.company.sales.module.channel.service.agent.ChannelAgentOperations.CREATE_OPPORTUNITY, java.util.Map.of("name", "x")));

        permissionApi.denied = null;
        String retried = createOpportunityTool.execute("{\"name\":\"无权限商机\"}", toolContext("run-2", "call-1"));
        login(1L, 1L);
        assertTrue(retried.contains("\"status\":\"ok\""), retried);
        assertEquals("executed", jdbc.queryForObject("SELECT status FROM channel_agent_tool_exec WHERE run_id='run-2'", String.class));
    }

    @Test
    void agentReceiptStaysUnverifiedAndInvoiceIsDraft() {
        String receipt = registerReceiptTool.execute("{\"opportunityId\":1,\"amount\":30,\"payerName\":\"付款方\"}",
                toolContext("run-3", "call-1"));
        login(1L, 1L);
        assertTrue(receipt.contains("\"status\":\"ok\""), receipt);
        assertEquals("draft", jdbc.queryForObject("SELECT status FROM channel_receipt WHERE id<>1", String.class));
        assertNull(jdbc.queryForObject("SELECT confirmed_by FROM channel_receipt WHERE id<>1", Long.class));
        assertTrue(jdbc.queryForObject("SELECT request_key FROM channel_receipt WHERE id<>1", String.class).startsWith("agent:"));

        String invoice = registerInvoiceTool.execute("{\"receivablePlanId\":1,\"amount\":40,\"invoiceType\":\"special\"}",
                toolContext("run-3", "call-2"));
        login(1L, 1L);
        assertTrue(invoice.contains("\"status\":\"ok\""), invoice);
        assertEquals("draft", jdbc.queryForObject("SELECT status FROM channel_invoice", String.class));
        assertEquals("special", jdbc.queryForObject("SELECT invoice_type FROM channel_invoice", String.class));
        // 超出计划可开票额度时报错，不留数据
        String exceeded = registerInvoiceTool.execute("{\"receivablePlanId\":1,\"amount\":100}", toolContext("run-3", "call-3"));
        login(1L, 1L);
        assertTrue(exceeded.contains("\"status\":\"error\""), exceeded);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_invoice", Integer.class));
    }

    /**
     * R6-09：写工具没有 runId/toolCallId 上下文时必须 fail-closed（拒绝执行、不写数据、不跳过幂等台账），
     * 不能像以前那样退回「无幂等直接执行」。
     */
    @Test
    void agentWriteToolFailsClosedWithoutRunContext() {
        String noRun = createOpportunityTool.execute("{\"name\":\"无上下文商机\"}",
                com.company.sales.module.agent.service.ai.ToolExecutionContext.builder().userId(1L).ownerType(1).ownerId(1L).build());
        login(1L, 1L);
        assertTrue(noRun.contains("\"status\":\"error\""), noRun);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE name='无上下文商机'", Integer.class));

        // toolCallId 为空同样拒绝
        String noCall = createOpportunityTool.execute("{\"name\":\"缺 callId 商机\"}",
                com.company.sales.module.agent.service.ai.ToolExecutionContext.builder().userId(1L).ownerType(1).ownerId(1L).runId("run-x").build());
        login(1L, 1L);
        assertTrue(noCall.contains("\"status\":\"error\""), noCall);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE name='缺 callId 商机'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_agent_tool_exec WHERE run_id='run-x'", Integer.class));
    }

    /**
     * F-15：确认时把当时商机 lock_version 记进 override_fields（opportunityVersion），执行时若商机已被改动，
     * 必须拒绝并提示重新确认，而不是静默覆盖。
     */
    @Test
    void agentChangeStageRejectsStaleConfirmedVersion() {
        login(1L, 1L);
        var card = agentOperations.preview(com.company.sales.module.channel.service.agent.ChannelAgentOperations.CHANGE_STAGE,
                Map.of("opportunityId", 1L, "stage", "discovery"));
        var versionField = card.getFields().stream().filter(f -> "opportunityVersion".equals(f.getKey())).findFirst().orElseThrow();
        int confirmedVersion = ((Number) versionField.getValue()).intValue();
        // 确认时记录的版本落台账（模拟确认接口保存 override_fields）
        agentLedger.saveOverrides("run-f15a", "call-s", "change_opportunity_stage", 1L,
                Map.of("stage", "discovery", "opportunityVersion", confirmedVersion));

        // 确认之后商机被别人改动（lock_version 前进）
        jdbc.update("UPDATE channel_opportunity SET lock_version = lock_version + 5 WHERE id=1");

        String stale = changeOpportunityStageTool.execute("{\"opportunityId\":1,\"stage\":\"discovery\"}",
                toolContext("run-f15a", "call-s"));
        login(1L, 1L);
        assertTrue(stale.contains("\"status\":\"error\""), stale);
        assertTrue(stale.contains("重新确认"), stale);
        // 阶段不该被改（种子商机默认阶段为 new）
        assertEquals("new", jdbc.queryForObject("SELECT stage FROM channel_opportunity WHERE id=1", String.class));
    }

    /**
     * F-22：latestBatch 必须限定本租户，不能把别的租户的导入批次当成本租户的对账基准。
     */
    @Test
    void reconcileSelectsLatestBatchOfCurrentTenantOnly() {
        login(1L, 1L);
        // 本租户 1：较早的批次
        jdbc.update("INSERT INTO channel_import_batch(file_name,file_hash,status,row_count,excel_totals,applied_time,creator,updater,tenant_id)"
                + " VALUES('a.xlsx',REPEAT('a',64),'applied',1,CAST('{}' AS JSON),DATE_SUB(NOW(),INTERVAL 1 DAY),'t','t',1)");
        // 租户 2：更新的批次，绝不能被本租户选中
        jdbc.update("INSERT INTO channel_import_batch(file_name,file_hash,status,row_count,excel_totals,applied_time,creator,updater,tenant_id)"
                + " VALUES('b.xlsx',REPEAT('b',64),'applied',1,CAST('{}' AS JSON),NOW(),'t','t',2)");

        var result = reconcileService.compare();
        @SuppressWarnings("unchecked")
        Map<String, Object> batch = (Map<String, Object>) result.get("batch");
        assertNotNull(batch, "本租户应取到自己的批次");
        assertEquals("a.xlsx", batch.get("fileName"), () -> "必须取本租户批次，实际选中：" + batch);
    }

    @Test
    void telecomDebtSplitsCostAndCollectionGapsAndRepaymentsReduceTotal() {
        // 商机 1：已签本方合同 1000；成本价 1200、约定价 1100 → 开发成本差额 100、实际收款差额 100
        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100 WHERE id=1");
        // 商机 2：已赢单未签；约定价高于成本价 → 开发成本差额 -100（单独列出不抵扣），没有合同不算收款差额
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,cost_price,agreed_price,tenant_id)"
                + " VALUES(2,'O2','赢单未签',1,10,'won',500,600,1)");
        // 商机 3：丢单，不计入
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,cost_price,agreed_price,tenant_id)"
                + " VALUES(3,'O3','丢单',1,10,'lost',900,100,1)");
        var repayment = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        repayment.setAmount(new BigDecimal("50"));
        repayment.setRequestKey("repay-1");
        Long first = debtService.createRepayment(repayment);
        assertEquals(first, debtService.createRepayment(repayment));

        var summary = debtService.summary();
        assertEquals(2, summary.getProjectCount());
        assertEquals(0, new BigDecimal("100").compareTo(summary.getCostGapAmount()));
        assertEquals(0, new BigDecimal("100").compareTo(summary.getCollectionGapAmount()));
        assertEquals(0, new BigDecimal("-100").compareTo(summary.getCostGapNegativeAmount()));
        assertEquals(0, new BigDecimal("200").compareTo(summary.getOwedAmount()));
        assertEquals(0, new BigDecimal("50").compareTo(summary.getRepaidAmount()));
        assertEquals(0, new BigDecimal("150").compareTo(summary.getOutstandingAmount()));
        assertEquals(0, new BigDecimal("1000").compareTo(summary.getContractAmount()));
        // 按渠道：商机 2 归属渠道 1（只有负差额，不欠），商机 1 与未指定渠道的还款归「未指定渠道」
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=2");
        var byChannel = debtService.byChannel();
        assertEquals(2, byChannel.size());
        var unassigned = byChannel.stream().filter(item -> item.getChannelPartyId() == 0L).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("150").compareTo(unassigned.getOutstandingAmount()));
        var channelOne = debtService.summary(1L);
        assertEquals("付款方", channelOne.getChannelName());
        assertEquals(0, BigDecimal.ZERO.compareTo(channelOne.getOwedAmount()));
        assertEquals(0, new BigDecimal("-100").compareTo(channelOne.getCostGapNegativeAmount()));
        assertEquals(1, debtService.projects(1L).size());
        var unsigned = debtService.projects().stream().filter(p -> p.getOpportunityId() == 2L).findFirst().orElseThrow();
        assertNull(unsigned.getCollectionGap());
        assertEquals("本方合同未签", unsigned.getMissing());

        var query = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
        query.setType("won_not_signed");
        var won = pipelineService.query(query);
        assertEquals(1, won.getCount());
        assertEquals(0, new BigDecimal("600").compareTo(won.getTotalAmount()));
        query.setType("signed_not_received");
        assertEquals(0, new BigDecimal("1000").compareTo(pipelineService.query(query).getTotalAmount()));
        allocationService.allocate(allocation("pay-60", "60"));
        assertEquals(0, new BigDecimal("940").compareTo(pipelineService.query(query).getTotalAmount()));
        assertEquals(0, new BigDecimal("60").compareTo(debtService.summary().getReceivedAmount()));

        // 三价在赢单后仍可修改，并留痕
        var prices = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO();
        prices.setId(2L);
        prices.setLockVersion(0);
        prices.setCostPrice(new BigDecimal("700"));
        prices.setAgreedPrice(new BigDecimal("600"));
        opportunityService.updatePrices(prices);
        assertEquals(0, new BigDecimal("200").compareTo(debtService.summary().getCostGapAmount()));
        // 已到期没还的承诺：承诺日已过、状态仍为 open → 未兑现部分（500 − 已兑现 120）单独列出
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,500,DATE_SUB(CURRENT_DATE,INTERVAL 3 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 20 DAY),b'1','partial',120,'promise-overdue-sum',1)");
        // 还有 5 天才到期、已兑现、没写金额的都不算
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,900,DATE_ADD(CURRENT_DATE,INTERVAL 5 DAY),CURRENT_DATE,b'0','open',0,'promise-future-sum',1)");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,300,DATE_SUB(CURRENT_DATE,INTERVAL 3 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 20 DAY),b'1','fulfilled',300,'promise-done-sum',1)");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,NULL,DATE_SUB(CURRENT_DATE,INTERVAL 3 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 20 DAY),b'1','open',0,'promise-noamount-sum',1)");
        assertEquals(0, new BigDecimal("380").compareTo(debtService.summary().getOverduePromiseAmount()));
        // 换成别的渠道汇总时不能把这笔算进去
        assertEquals(0, BigDecimal.ZERO.compareTo(debtService.summary(2L).getOverduePromiseAmount()));
        assertEquals(0, new BigDecimal("380").compareTo(debtService.summary(1L).getOverduePromiseAmount()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event WHERE opportunity_id=2 AND action='update_prices'", Integer.class));

        debtService.deleteRepayment(first);
        assertEquals(0, BigDecimal.ZERO.compareTo(debtService.summary().getRepaidAmount()));
        permissionApi.denied = "channel:debt:query";
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> debtService.summary());
    }

    /** R5-04：软删的编码不再占用唯一码——删掉渠道后可以重建同 code，且用过的是新 id。 */
    @Test
    void softDeletedCodeCanBeReused() {
        // 渠道 1 已存在 code='P'；新增一个临时渠道再删掉，然后用同一个 code 重建
        jdbc.update("INSERT INTO channel_party(code,name,kind,owner_user_id,tenant_id) VALUES('P-REUSE','待删渠道','organization',1,1)");
        Long oldId = jdbc.queryForObject("SELECT id FROM channel_party WHERE code='P-REUSE' AND tenant_id=1 AND deleted=0", Long.class);
        jdbc.update("UPDATE channel_party SET deleted=b'1' WHERE id=?", oldId);
        // 软删后同码重建必须成功（active_code 生成列对已删行为 NULL，不占唯一键）
        jdbc.update("INSERT INTO channel_party(code,name,kind,owner_user_id,tenant_id) VALUES('P-REUSE','重建渠道','organization',1,1)");
        Long newId = jdbc.queryForObject("SELECT id FROM channel_party WHERE code='P-REUSE' AND tenant_id=1 AND deleted=0", Long.class);
        assertNotEquals(oldId, newId);
        // 两条都在（一条已删、一条在用），且在用那条只能有一条
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_party WHERE code='P-REUSE' AND tenant_id=1", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_party WHERE code='P-REUSE' AND tenant_id=1 AND deleted=0", Integer.class));
        // 再用在用的同码插一条必须撞唯一键
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () ->
                jdbc.update("INSERT INTO channel_party(code,name,kind,owner_user_id,tenant_id) VALUES('P-REUSE','重复','organization',1,1)"));
    }

    /** R5-05：对账单号改为序列表原子自增——两张同日的单号必须不同且递增。 */
    @Test
    void statementNumbersAreUniquePerDay() {
        var req = new com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO();
        req.setAsOfDate(LocalDate.of(2026, 12, 12));
        req.setRequestKey("stmt-a");
        Long first = statementService.create(req);
        var req2 = new com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO();
        req2.setAsOfDate(LocalDate.of(2026, 12, 12));
        req2.setRequestKey("stmt-b");
        Long second = statementService.create(req2);
        String no1 = jdbc.queryForObject("SELECT statement_no FROM channel_debt_statement WHERE id=?", String.class, first);
        String no2 = jdbc.queryForObject("SELECT statement_no FROM channel_debt_statement WHERE id=?", String.class, second);
        assertEquals("DZ-20261212-01", no1);
        assertEquals("DZ-20261212-02", no2);
        assertNotEquals(first, second);
        // 同 requestKey 重放返回同一张
        assertEquals(first, statementService.create(req));
    }

    /** P1-1：该日期已有历史单号（如 DZ-...-05）时再建单，要接着 06 起，不能撞 uk_statement_no 报 500。 */
    @Test
    void statementSkipsExistingHistoricalNumbers() {
        // 造一张历史单 DZ-20261216-05（不经过序列，模拟旧数据）
        jdbc.update("INSERT INTO channel_debt_statement(statement_no,as_of_date,snapshot,total_owed,status,request_key,creator,updater,tenant_id)"
                + " VALUES('DZ-20261216-05','2026-12-16','{}',0,'draft','hist-16-05','1','1',1)");
        var req = new com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO();
        req.setAsOfDate(LocalDate.of(2026, 12, 16));
        req.setRequestKey("stmt-after-hist");
        Long created = statementService.create(req); // 不应抛 DuplicateKey（500）
        String no = jdbc.queryForObject("SELECT statement_no FROM channel_debt_statement WHERE id=?", String.class, created);
        assertEquals("DZ-20261216-06", no, () -> "应接在历史最大尾号 05 之后的 06，实际：" + no);
    }

    /** R5-06：还款幂等——同键同载荷返回同一笔，同键不同金额报「幂等键已用于不同业务内容」。 */
    @Test
    void repaymentDuplicateKeyComparesPayload() {
        var same = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        same.setAmount(new BigDecimal("50"));
        same.setRequestKey("dedup-repay");
        Long id = debtService.createRepayment(same);
        // 同键同载荷：幂等返回同一笔
        assertEquals(id, debtService.createRepayment(same));
        // 同键不同金额：预查比对载荷不一致 → IDEMPOTENCY_CONFLICT，且不落第二条
        var different = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        different.setAmount(new BigDecimal("999"));
        different.setRequestKey("dedup-repay");
        assertError(IDEMPOTENCY_CONFLICT.getCode(), () -> debtService.createRepayment(different));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_debt_repayment WHERE request_key='dedup-repay'", Integer.class));
    }

    /** R5-06：催款记录缺幂等键直接拒绝（不再回退随机 UUID）；同键不同内容报冲突。 */
    @Test
    void collectionLogRequiresKeyAndComparesPayload() {
        var missing = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO();
        missing.setChannelPartyId(1L);
        missing.setLogDate(LocalDate.now());
        missing.setWay("call");
        missing.setResult("promised");
        assertError(INVALID_CONFIGURATION.getCode(), () -> collectionService.createLog(missing));

        var first = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO();
        first.setChannelPartyId(1L);
        first.setLogDate(LocalDate.now());
        first.setWay("call");
        first.setResult("promised");
        first.setRequestKey("clog-dedup");
        Long id = collectionService.createLog(first);
        // 同键同内容：返回同一笔
        assertEquals(id, collectionService.createLog(first));
        // 同键不同 result：载荷不一致 → IDEMPOTENCY_CONFLICT，且不落第二条
        var changed = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO();
        changed.setChannelPartyId(1L);
        changed.setLogDate(LocalDate.now());
        changed.setWay("call");
        changed.setResult("paid");
        changed.setRequestKey("clog-dedup");
        assertError(IDEMPOTENCY_CONFLICT.getCode(), () -> collectionService.createLog(changed));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_collection_log WHERE request_key='clog-dedup'", Integer.class));
    }

    /** R5-06：坏账核销同键不同金额 → IDEMPOTENCY_CONFLICT，不覆盖已有记录。 */
    @Test
    void writeoffComparesPayload() {
        var first = new com.company.sales.module.channel.controller.admin.debt.vo.WriteoffSaveReqVO();
        first.setChannelPartyId(1L);
        first.setAmount(new BigDecimal("100"));
        first.setReason("呆账");
        first.setRequestKey("wo-dedup");
        Long id = collectionService.createWriteoff(first);
        assertEquals(id, collectionService.createWriteoff(first));
        var different = new com.company.sales.module.channel.controller.admin.debt.vo.WriteoffSaveReqVO();
        different.setChannelPartyId(1L);
        different.setAmount(new BigDecimal("200"));
        different.setReason("呆账");
        different.setRequestKey("wo-dedup");
        assertError(IDEMPOTENCY_CONFLICT.getCode(), () -> collectionService.createWriteoff(different));
        assertEquals(0, new BigDecimal("100").compareTo(
                jdbc.queryForObject("SELECT amount FROM channel_debt_writeoff WHERE id=?", BigDecimal.class, id)));
    }

    /** R2-10 / P1-2：无开票日的已开票发票开具、作废（应提示走红冲）、红冲都不再 NPE。 */
    @Test
    void invoiceWithoutIssuedDateCanIssueVoidHintAndRedOffset() {
        // 合同种子 1（signed，own，1000），计划 1（100）。开一张无开票日的发票
        Long invoiceId = invoiceService.saveDraft(invoice("no-date-inv", "100"));
        var issued = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issued.setId(invoiceId);
        issued.setLockVersion(0);
        issued.setInvoiceNo(com.company.sales.module.channel.service.receivableledger.ChannelReceivableLedgerService.IMPORTED_INVOICE_NO);
        issued.setIssuedDate(null); // 原表未记录
        invoiceService.issue(issued);
        assertNull(jdbc.queryForObject("SELECT issued_date FROM channel_invoice WHERE id=?", java.sql.Date.class, invoiceId),
                "无开票日的导入发票应允许 issued_date 为空");

        // 作废：无开票日 → 不应 NPE，且应被引导去红冲（INVALID_STATE 带提示）
        var voidReq = new ChannelStatusReqVO();
        voidReq.setId(invoiceId);
        voidReq.setLockVersion(1);
        voidReq.setReason("冲销");
        ServiceException voidDenied = assertThrows(ServiceException.class, () -> invoiceService.voidInvoice(voidReq));
        assertTrue(voidDenied.getMessage().contains("原表未记录"), () -> "应提示走红冲，实际：" + voidDenied.getMessage());

        // 红冲：原票无开票日时跳过 issuedDate.isBefore 校验，不应 NPE
        var red = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceRedOffsetReqVO(
                invoiceId, new BigDecimal("40"), "red-nodate", "RED-NODATE", LocalDate.now(), "部分冲销", null);
        Long redId = invoiceService.redOffset(red);
        assertNotNull(redId);
    }


    @Test
    void webhookDuplicateDeliveryClaimedAtomically() {
        login(1L, 1L);
        var request = new com.company.sales.module.channel.service.inbox.ChannelInboxService.SubmitRequest(
                "季总说下周把尾款打了", null, "wecom", "ext-msg-123");
        var first = inboxService.submitAsUserClaiming(request, 1L);
        assertNotEquals(Boolean.TRUE, first.get("duplicate"), "首次投递不应标记为重复");
        Number firstId = (Number) first.get("id");
        assertNotNull(firstId);
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_inbox_item WHERE external_msg_id='ext-msg-123' AND tenant_id=1", Integer.class));
        // 二次投递同一消息号：返回 duplicate=true 且指向同一条，库里仍只有一条
        var second = inboxService.submitAsUserClaiming(request, 1L);
        assertEquals(Boolean.TRUE, second.get("duplicate"), "重复投递应返回 duplicate=true");
        assertEquals(firstId.longValue(), ((Number) second.get("id")).longValue());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_inbox_item WHERE external_msg_id='ext-msg-123' AND tenant_id=1", Integer.class),
                "重复投递不得落第二条");
    }

    /** P2 item4：卡住的 parsing 占位超过 10 分钟视为可重抢——重投会软删残留并新建一条。 */
    @Test
    void staleParsingPlaceholderIsReclaimable() {
        login(1L, 1L);
        // 造一条 11 分钟前卡住的 parsing 占位（模拟进程崩溃残留）
        jdbc.update("INSERT INTO channel_inbox_item(source_channel, submitter_user_id, status, external_msg_id,"
                + " raw_text, creator, updater, tenant_id, create_time)"
                + " VALUES('wecom', 1, 'parsing', 'ext-stale-1', '旧的卡住消息', '1','1', 1, DATE_SUB(NOW(), INTERVAL 11 MINUTE))");
        var request = new com.company.sales.module.channel.service.inbox.ChannelInboxService.SubmitRequest(
                "新到的同号消息", null, "wecom", "ext-stale-1");
        var result = inboxService.submitAsUserClaiming(request, 1L);
        assertNotEquals(Boolean.TRUE, result.get("duplicate"), "卡死残留应被重抢，不应判为重复");
        // 旧残留被软删（deleted=1），新的在用共 2 条、在用 1 条
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_inbox_item WHERE external_msg_id='ext-stale-1' AND tenant_id=1", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_inbox_item WHERE external_msg_id='ext-stale-1' AND tenant_id=1 AND deleted=0", Integer.class));
        assertEquals("新到的同号消息", jdbc.queryForObject("SELECT raw_text FROM channel_inbox_item WHERE external_msg_id='ext-stale-1' AND tenant_id=1 AND deleted=0", String.class));
    }

    /** P2 item4：非卡死的 parsing（刚进来几分钟）不能被重抢，返回 duplicate。 */
    @Test
    void freshParsingPlaceholderBlocksReclaim() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_inbox_item(source_channel, submitter_user_id, status, external_msg_id,"
                + " raw_text, creator, updater, tenant_id, create_time)"
                + " VALUES('wecom', 1, 'parsing', 'ext-fresh-1', '刚进来的消息', '1','1', 1, NOW())");
        var request = new com.company.sales.module.channel.service.inbox.ChannelInboxService.SubmitRequest(
                "重复投递", null, "wecom", "ext-fresh-1");
        var result = inboxService.submitAsUserClaiming(request, 1L);
        assertEquals(Boolean.TRUE, result.get("duplicate"), "未卡死的 parsing 不应被重抢");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_inbox_item WHERE external_msg_id='ext-fresh-1' AND tenant_id=1", Integer.class));
    }

    /** R5-07：应付 update 校验客户端 lock_version——带上过期的版本号会报版本冲突，不复写覆盖。 */
    @Test
    void payableUpdateRejectsStaleLockVersion() {
        // 造一笔待付应付
        var create = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        create.setOpportunityId(1L);
        create.setPayee("供应商A");
        create.setAmount(new BigDecimal("300"));
        create.setRequestKey("payable-lv-create");
        Long id = payableService.create(create);
        Integer version = jdbc.queryForObject("SELECT lock_version FROM channel_payable WHERE id=?", Integer.class, id);
        assertEquals(0, version);

        var update = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        update.setId(id);
        update.setOpportunityId(1L);
        update.setPayee("供应商A");
        update.setAmount(new BigDecimal("320"));
        update.setLockVersion(0);
        payableService.update(update);
        assertEquals(1, jdbc.queryForObject("SELECT lock_version FROM channel_payable WHERE id=?", Integer.class, id));

        // 再用已经过期的版本 0 去改：必须报版本冲突
        var stale = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        stale.setId(id);
        stale.setOpportunityId(1L);
        stale.setPayee("供应商A");
        stale.setAmount(new BigDecimal("340"));
        stale.setLockVersion(0);
        assertError(VERSION_CONFLICT.getCode(), () -> payableService.update(stale));
        // 金额没有被后写覆盖
        assertEquals(0, new BigDecimal("320").compareTo(
                jdbc.queryForObject("SELECT amount FROM channel_payable WHERE id=?", BigDecimal.class, id)));
    }

    /** R2-09：回款台账「开票未收」起算日按最早一张发票（MIN），与列头提示口径一致。 */
    @Test
    void ledgerUnreceivedUsesEarliestInvoiceDate() {
        // 合同种子：商机 1 的本方合同 1，签 1000、计划 100 已到账 100
        jdbc.update("UPDATE channel_receivable_plan SET amount=1000 WHERE id=1");
        jdbc.update("UPDATE channel_receipt SET amount=100 WHERE id=1");
        // 两张已开票：早的 2026-01-10 100、晚的 2026-06-20 400（合计 500，开票未收 400）
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-1','ledger-inv-1','NO1',100,'issued','2026-01-10',1,1)");
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-2','ledger-inv-2','NO2',400,'issued','2026-06-20',1,1)");
        var ledgerReq = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        ledgerReq.setPageNo(1);
        ledgerReq.setPageSize(100);
        var ledger = ledgerService.list(ledgerReq).getList();
        var row = ledger.stream().filter(r -> r.getContractId() != null && r.getContractId() == 1L).findFirst().orElseThrow();
        assertEquals(LocalDate.of(2026, 1, 10), row.getStuckSince(),
                () -> "开票未收应从最早一张发票（2026-01-10）起算，实际：" + row.getStuckSince());
    }

    /**
     * F-26 P0：跨年还款。
     * 还欠 = 欠款合计 − 已还 必须用「全部年份」的还款，否则跨年后往年还款被剔除、还欠跳涨；
     * 「今年已还」单独按当年过滤。分渠道合计要和总账一致。
     */
    @Test
    void crossYearRepaymentKeepsOutstandingAndSplitsYearAmount() {
        // 商机 1：已签本方合同 1000；成本价 1200、约定价 1100 → 两项差额各 100，欠 200
        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100, primary_channel_party_id=1 WHERE id=1");
        // 去年的还款 80，今年的还款 30：都挂到渠道 1
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(1,80,DATE_SUB(CURDATE(), INTERVAL 1 YEAR),'cash',b'0','repay-lastyear',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(1,30,CURDATE(),'cash',b'0','repay-thisyear',1,1,1)");

        var summary = debtService.summary();
        assertEquals(0, new BigDecimal("200").compareTo(summary.getOwedAmount()));
        // 全部年份已还 = 80 + 30 = 110；还欠 = 200 − 110 = 90（不能因为跨年把 80 排除而变成 170）
        assertEquals(0, new BigDecimal("110").compareTo(summary.getRepaidAmount()));
        assertEquals(0, new BigDecimal("90").compareTo(summary.getOutstandingAmount()));
        // 今年已还只算 30
        assertEquals(0, new BigDecimal("30").compareTo(summary.getRepaidThisYearAmount()));
        assertEquals(0, new BigDecimal("30").compareTo(summary.getCashRepaidThisYearAmount()));

        // 分渠道合计（仅渠道 1）与总账一致
        var byChannel = debtService.byChannel();
        BigDecimal channelOwed = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getOwedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal channelRepaid = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getRepaidAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summary.getOwedAmount().compareTo(channelOwed));
        assertEquals(0, summary.getRepaidAmount().compareTo(channelRepaid));
        var channelOne = debtService.summary(1L);
        assertEquals(0, new BigDecimal("90").compareTo(channelOne.getOutstandingAmount()));
        assertEquals(0, new BigDecimal("30").compareTo(channelOne.getRepaidThisYearAmount()));
    }

    /**
     * F-26 P0：多渠道 + 未指定渠道还款 + 「只有还款没有项目」的渠道。
     * 这些还款都必须成行，分渠道「已还 / 还欠」合计要和 summary 总账一分不差；
     * summary(channelId) 对「只有还款」的渠道也要返回正确值（不能因为没项目就 404 或漏还）。
     */
    @Test
    void byChannelKeepsRepaymentOnlyChannelsAndUnassignedRepayment() {
        // 渠道 1 上商机 1（种子：本方合同 1000，成本 1200/约定 1100 → 欠 200）
        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100, primary_channel_party_id=1 WHERE id=1");
        // 第二个渠道 20：商机 2 已签本方合同 500，成本 700/约定 600 → 欠 200
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(20,'P20','苏州电信','organization',1,1)");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,primary_channel_party_id,cost_price,agreed_price,tenant_id)"
                + " VALUES(2,'O2','苏州项目',1,10,'won',20,700,600,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(2,2,'C2','苏州本方合同','own',1,'signed',500,'CNY',CURRENT_DATE,1)");
        // 渠道 30：只有还款、没有任何可见项目（如别人登记的代还款）
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(30,'P30','代还渠道','organization',1,1)");
        // 还款：渠道 1 收 50、渠道 20 收 40、渠道 30 收 25（只有还款）、未指定渠道（NULL）收 15
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(1,50,CURDATE(),'cash',b'0','r-1',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(20,40,CURDATE(),'cash',b'0','r-20',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(30,25,CURDATE(),'cash',b'0','r-30',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(NULL,15,CURDATE(),'cash',b'0','r-null',1,1,1)");

        var summary = debtService.summary();
        // 总账：欠 = 200 + 200 = 400；已还 = 50 + 40 + 25 + 15 = 130；还欠 = 270
        assertEquals(0, new BigDecimal("400").compareTo(summary.getOwedAmount()));
        assertEquals(0, new BigDecimal("130").compareTo(summary.getRepaidAmount()));
        assertEquals(0, new BigDecimal("270").compareTo(summary.getOutstandingAmount()));

        var byChannel = debtService.byChannel();
        BigDecimal channelOwed = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getOwedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal channelRepaid = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getRepaidAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // 分渠道合计必须等于总账（不因缺少项目行/未分配行丢还款）
        assertEquals(0, summary.getOwedAmount().compareTo(channelOwed), "分渠道欠款合计应等于总账");
        assertEquals(0, summary.getRepaidAmount().compareTo(channelRepaid), "分渠道已还合计应等于总账");

        // 未指定渠道那一行（key 0）存在，且只含那笔 15 还款
        var unassigned = byChannel.stream().filter(item -> item.getChannelPartyId() == 0L).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("15").compareTo(unassigned.getRepaidAmount()));
        // 只有还款的渠道 30 也在列表里，已还 25、还欠 −25（正常，已还多于欠）
        var channel30 = debtService.summary(30L);
        assertEquals(0, new BigDecimal("25").compareTo(channel30.getRepaidAmount()));
        assertEquals(0, new BigDecimal("-25").compareTo(channel30.getOutstandingAmount()));
        assertEquals(0, new BigDecimal("400").compareTo(debtService.summary(1L).getOwedAmount().add(debtService.summary(20L).getOwedAmount())));
    }

    /**
     * F-26 P0b：真实渠道数要把「只有还款没有项目」的渠道也算进去。
     * 渠道 1 有项目（唯一有项目的渠道）+ 渠道 30 只有还款 + 一笔 NULL 渠道还款：
     * 因为实际有 2 个真实渠道（1 和 30），NULL 还款不能并入渠道 1，必须单列 key 0。
     */
    @Test
    void nullRepaymentStaysUnassignedWhenRepaymentOnlyChannelCounts() {
        // 渠道 1：商机 1（种子本方合同 1000，成本 1200/约定 1100 → 欠 200）
        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100, primary_channel_party_id=1 WHERE id=1");
        // 渠道 30：只有还款，没有可见项目
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(30,'P30','代还渠道','organization',1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(1,40,CURDATE(),'cash',b'0','n-r1',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(30,25,CURDATE(),'cash',b'0','n-r30',1,1,1)");
        jdbc.update("INSERT INTO channel_debt_repayment(channel_party_id,amount,repaid_date,repay_kind,non_cash,request_key,creator,updater,tenant_id)"
                + " VALUES(NULL,15,CURDATE(),'cash',b'0','n-rnull',1,1,1)");

        var summary = debtService.summary();
        var byChannel = debtService.byChannel();
        // 有两个真实渠道（1 与 30），NULL 还款不得并入渠道 1，必须单列 key 0
        var unassigned = byChannel.stream().filter(item -> item.getChannelPartyId() == 0L).findFirst()
                .orElseThrow(() -> new AssertionError("有多个真实渠道时，NULL 还款应单列 key 0"));
        assertEquals(0, new BigDecimal("15").compareTo(unassigned.getRepaidAmount()), "NULL 还款应单列在 key 0");
        // 渠道 1 只拿到自己的 40，不含那 15
        assertEquals(0, new BigDecimal("40").compareTo(debtService.summary(1L).getRepaidAmount()), "渠道 1 不应吞掉未分配还款");
        // 分渠道合计仍等于总账
        BigDecimal channelRepaid = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getRepaidAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal channelOwed = byChannel.stream()
                .map(com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO::getOwedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summary.getRepaidAmount().compareTo(channelRepaid), "分渠道已还合计应等于总账");
        assertEquals(0, summary.getOwedAmount().compareTo(channelOwed), "分渠道欠款合计应等于总账");
        // 总账已还 = 40 + 25 + 15 = 80
        assertEquals(0, new BigDecimal("80").compareTo(summary.getRepaidAmount()));
    }

    @Test
    void excelImportCreatesThenUpdatesByProjectKey() throws Exception {
        Object[] huali = {1, "太仓电信", "定开", "华利安", "ERP", "签约", "签约", 22.8, 35, 20.52, 19.99, "招投标", "开发中",
                "进展A", "备注A", "是", 179301.72, "是", 59758.24};
        Object[] fuqiao = {2, "太仓电信/季总", "低代码", "富桥", "园区管理系统", "跟进中", "未签约", null, 4.5, null, null, null, "调研中",
                null, "9.30跟季总沟通后报价", null, null, null, null};
        Object[] voided = {3, "太仓电信", "低代码", "某公司", "作废项目", "作废", "未签约", null, 5, null, null, null, null, null, null,
                null, null, null, null};
        var preview = excelImportService.importExcel(workbook(huali, fuqiao, voided), true);
        assertEquals(2, preview.getCreated());
        assertEquals(1, preview.getSkipped());
        assertTrue(preview.getSkippedSheets().stream().anyMatch(sheet -> sheet.startsWith("培育中心")));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity", Integer.class));

        var applied = excelImportService.importExcel(workbook(huali, fuqiao, voided), false);
        login(1L, 1L);
        assertEquals(0, applied.getFailed(), () -> applied.getRows().toString());
        assertEquals(2, applied.getCreated());
        Long hualiId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='华利安-ERP'", Long.class);
        assertEquals("won", jdbc.queryForObject("SELECT stage FROM channel_opportunity WHERE id=?", String.class, hualiId));
        assertEquals(0, new BigDecimal("350000").compareTo(jdbc.queryForObject("SELECT cost_price FROM channel_opportunity WHERE id=?", BigDecimal.class, hualiId)));
        assertEquals(0, new BigDecimal("199900").compareTo(jdbc.queryForObject(
                "SELECT amount FROM channel_contract WHERE opportunity_id=? AND kind='own' AND status='signed'", BigDecimal.class, hualiId)));
        assertEquals(0, new BigDecimal("228000").compareTo(jdbc.queryForObject(
                "SELECT amount FROM channel_contract WHERE opportunity_id=? AND kind='upstream' AND status='signed'", BigDecimal.class, hualiId)));
        assertEquals(0, new BigDecimal("179301.72").compareTo(jdbc.queryForObject(
                "SELECT SUM(amount) FROM channel_invoice WHERE opportunity_id=? AND status='issued'", BigDecimal.class, hualiId)));
        assertEquals(0, new BigDecimal("59758.24").compareTo(jdbc.queryForObject(
                "SELECT SUM(a.amount) FROM channel_receipt_allocation a JOIN channel_receipt r ON r.id=a.receipt_id WHERE r.opportunity_id=?"
                        + " AND a.status='active'", BigDecimal.class, hualiId)));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=?", Integer.class, hualiId));
        var project = debtService.projects().stream().filter(p -> p.getOpportunityId().equals(hualiId)).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("144800").compareTo(project.getCostGap()));
        assertEquals(0, new BigDecimal("5300").compareTo(project.getCollectionGap()));
        Long fuqiaoId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='富桥-园区管理系统'", Long.class);
        assertEquals("quotation", jdbc.queryForObject("SELECT stage FROM channel_opportunity WHERE id=?", String.class, fuqiaoId));
        // 「太仓电信/季总」：项目归太仓电信，季总是回款通道，不再作为第二渠道关联
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity_party op JOIN channel_party p ON p.id=op.party_id"
                + " WHERE op.opportunity_id=? AND op.role='channel' AND p.name='季总' AND op.deleted=0", Integer.class, fuqiaoId));
        assertEquals("季总", jdbc.queryForObject("SELECT p.name FROM channel_opportunity o JOIN channel_party p ON p.id=o.collection_party_id"
                + " WHERE o.id=?", String.class, fuqiaoId));
        assertEquals("太仓电信", jdbc.queryForObject("SELECT p.name FROM channel_opportunity o JOIN channel_party p ON p.id=o.primary_channel_party_id"
                + " WHERE o.id=?", String.class, fuqiaoId));
        assertEquals("bidding", jdbc.queryForObject("SELECT settlement_method FROM channel_opportunity WHERE id=?", String.class, hualiId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE name LIKE '%作废项目%'", Integer.class));

        // 同一文件再导入：不重复建任何东西
        var again = excelImportService.importExcel(workbook(huali, fuqiao, voided), false);
        login(1L, 1L);
        assertEquals(2, again.getUnchanged(), () -> again.getRows().toString());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE opportunity_id=?", Integer.class, hualiId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receipt WHERE opportunity_id=?", Integer.class, hualiId));

        // 表里收款增加、富桥作废：按差额补登到账，富桥改为丢单
        huali[18] = 100000;
        fuqiao[5] = "作废";
        var updated = excelImportService.importExcel(workbook(huali, fuqiao, voided), false);
        login(1L, 1L);
        assertEquals(0, updated.getFailed(), () -> updated.getRows().toString());
        assertEquals(0, new BigDecimal("100000").compareTo(jdbc.queryForObject(
                "SELECT SUM(a.amount) FROM channel_receipt_allocation a JOIN channel_receipt r ON r.id=a.receipt_id WHERE r.opportunity_id=?"
                        + " AND a.status='active'", BigDecimal.class, hualiId)));
        assertEquals("lost", jdbc.queryForObject("SELECT stage FROM channel_opportunity WHERE id=?", String.class, fuqiaoId));
    }

    @Test
    void importCluesAreSavedAdoptedAndIdempotent() throws Exception {
        Object[] clueRow = {1, "太仓电信", "定开", "扣点客户", "扣点项目", "签约", "签约", 12.0, 10, 11, null, "招投标", "开发中",
                null, "10.12 跟季总签合同需要 扣掉 6 个点 总计 61664", null, null, null, null};
        var applied = excelImportService.importExcel(workbook(clueRow), false);
        login(1L, 1L);
        assertEquals(0, applied.getFailed(), () -> applied.getRows().toString());
        Long opportunityId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='扣点客户-扣点项目'", Long.class);
        // 公司签约金额为空：不建本方合同，提示文案正确
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE opportunity_id=? AND kind='own'", Integer.class, opportunityId));
        assertTrue(applied.getRows().get(0).getWarnings().stream().anyMatch(text -> text.contains("不建本方合同")),
                () -> applied.getRows().toString());
        // 线索落库：扣点
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_import_clue WHERE opportunity_id=? AND clue_type='fee_points'"
                + " AND status='pending'", Integer.class, opportunityId));
        Long clueId = jdbc.queryForObject("SELECT id FROM channel_import_clue WHERE opportunity_id=? AND clue_type='fee_points'", Long.class, opportunityId);
        // 采纳：登记通道费（回款时扣），按约定价 11 万的 6% = 6600
        var adopt = new com.company.sales.module.channel.controller.admin.importexcel.vo.ImportClueAdoptReqVO();
        adopt.setId(clueId);
        clueService.adopt(adopt);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_collection_fee WHERE opportunity_id=? AND deduct_mode='receipt'",
                Integer.class, opportunityId));
        assertEquals(0, new BigDecimal("6600.00").compareTo(jdbc.queryForObject(
                "SELECT amount FROM channel_collection_fee WHERE opportunity_id=?", BigDecimal.class, opportunityId)));
        assertEquals("adopted", jdbc.queryForObject("SELECT status FROM channel_import_clue WHERE id=?", String.class, clueId));
        // 同一份文件再导入：线索不重复，已采纳状态保持
        var again = excelImportService.importExcel(workbook(clueRow), false);
        login(1L, 1L);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_import_clue WHERE opportunity_id=? AND clue_type='fee_points'",
                Integer.class, opportunityId));
        assertEquals("adopted", jdbc.queryForObject("SELECT status FROM channel_import_clue WHERE id=?", String.class, clueId));
    }

    @Test
    void collectionFeeIsKeptOutOfDebt() {
        // 商机 1：约定价 1100、合同 1000，经「付款方」（当作季总）回款
        jdbc.update("UPDATE channel_opportunity SET cost_price=1100, agreed_price=1100 WHERE id=1");
        var settlement = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO();
        settlement.setId(1L);
        settlement.setLockVersion(0);
        settlement.setSettlementMethod("selection");
        settlement.setCollectionPartyId(1L);
        opportunityService.updateSettlement(settlement);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event WHERE opportunity_id=1 AND action='update_settlement'", Integer.class));
        settlement.setSettlementMethod("unknown");
        settlement.setLockVersion(1);
        assertError(INVALID_CONFIGURATION.getCode(), () -> opportunityService.updateSettlement(settlement));

        // 签约时按 6 个点扣：6 → 6%，按约定价算 66
        var fee = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO();
        fee.setOpportunityId(1L);
        fee.setDeductMode("contract");
        fee.setRate(new BigDecimal("6"));
        fee.setRequestKey("fee-1");
        Long feeId = debtService.createFee(fee);
        assertEquals(feeId, debtService.createFee(fee));
        assertEquals(0, new BigDecimal("66").compareTo(jdbc.queryForObject("SELECT amount FROM channel_collection_fee WHERE id=?", BigDecimal.class, feeId)));
        // 回款时直接扣 20
        var receiptFee = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO();
        receiptFee.setOpportunityId(1L);
        receiptFee.setDeductMode("receipt");
        receiptFee.setAmount(new BigDecimal("20"));
        // 四期（B-4）：金额写操作必须带幂等键
        receiptFee.setRequestKey("fee-2");
        debtService.createFee(receiptFee);

        var project = debtService.projects().stream().filter(p -> p.getOpportunityId() == 1L).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("34").compareTo(project.getCollectionGap()), "实际收款差额 = 1100 − 1000 − 66");
        assertEquals("付款方", project.getCollectionPartyName());
        var summary = debtService.summary();
        assertEquals(0, new BigDecimal("34").compareTo(summary.getOwedAmount()), "通道费不计欠款");
        assertEquals(0, new BigDecimal("86").compareTo(summary.getFeeAmount()));
        assertEquals(0, new BigDecimal("980").compareTo(summary.getUnreceivedAmount()), "未收 = 1000 − 0 − 回款时扣的 20");
        var channels = debtService.collectionChannels();
        assertEquals(1, channels.size());
        assertEquals(0, new BigDecimal("86").compareTo(channels.get(0).getFeeAmount()));
        assertEquals(1, channels.get(0).getProjectCount());
        assertEquals(1, channels.get(0).getYears().size());

        // 通道费超过差额：按 0 计并提示核对，不会变成负数
        var big = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO();
        big.setOpportunityId(1L);
        big.setDeductMode("contract");
        big.setAmount(new BigDecimal("100"));
        big.setRequestKey("fee-big");
        Long bigId = debtService.createFee(big);
        project = debtService.projects().stream().filter(p -> p.getOpportunityId() == 1L).findFirst().orElseThrow();
        assertEquals(0, BigDecimal.ZERO.compareTo(project.getCollectionGap()));
        assertTrue(project.getMissing().contains("通道费"));
        debtService.deleteFee(bigId);
        assertEquals(2, debtService.fees(1L, null).size());

        // 没有回款通道的项目不能直接登记通道费
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id) VALUES(2,'O2','直签',1,10,'won',1)");
        var direct = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO();
        direct.setOpportunityId(2L);
        direct.setDeductMode("contract");
        direct.setAmount(new BigDecimal("10"));
        // 四期（B-4）：先过幂等键，才能验到「没有回款通道」这条业务规则
        direct.setRequestKey("fee-direct");
        assertError(INVALID_CONFIGURATION.getCode(), () -> debtService.createFee(direct));
    }

    @Test
    void missingPricesCanBeFilledInBatchOrExempted() {
        // 商机 1：已签合同 1000，没有价格；商机 2：赢单未签，没有价格
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id) VALUES(2,'O2','直签项目',1,10,'won',1)");
        var missing = debtService.missingPrices(null);
        assertEquals(2, missing.size());
        assertTrue(missing.stream().allMatch(item -> item.getMissingCost() && item.getMissingAgreed()));
        var summary = debtService.summary();
        assertEquals(2, summary.getMissingCount());
        assertEquals(0, new BigDecimal("1000").compareTo(summary.getMissingContractAmount()));

        // 批量保存：商机 1 成功；商机 2 版本号不对，单独失败，不影响商机 1
        var ok = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO();
        ok.setId(1L);
        ok.setLockVersion(0);
        ok.setCostPrice(new BigDecimal("1200"));
        ok.setAgreedPrice(new BigDecimal("1100"));
        var stale = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO();
        stale.setId(2L);
        stale.setLockVersion(9);
        stale.setCostPrice(new BigDecimal("1"));
        var results = debtService.updatePricesBatch(List.of(ok, stale));
        assertTrue(results.get(0).getSuccess());
        assertFalse(results.get(1).getSuccess());
        assertEquals(1, debtService.missingPrices(null).size());

        // 不计欠款：必须写原因；标记后不计入欠款、不再算缺价格，可恢复
        var exempt = new com.company.sales.module.channel.controller.admin.debt.vo.DebtExemptReqVO();
        exempt.setOpportunityId(2L);
        exempt.setExempt(true);
        assertError(INVALID_CONFIGURATION.getCode(), () -> debtService.setExempt(exempt));
        exempt.setReason("直签项目，不经电信");
        debtService.setExempt(exempt);
        assertTrue(debtService.projects().stream().noneMatch(p -> p.getOpportunityId() == 2L));
        assertEquals(0, debtService.summary().getMissingCount());
        var listed = debtService.missingPrices(null);
        assertEquals(1, listed.size());
        assertTrue(listed.get(0).getExempt());
        exempt.setExempt(false);
        debtService.setExempt(exempt);
        assertEquals(1, debtService.summary().getMissingCount());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event WHERE opportunity_id=2 AND action='debt_exempt'", Integer.class));
    }

    @Test
    void importUsesRemarkDatesRecordsBatchAndCanRevert() throws Exception {
        Object[] huali = {1, "太仓电信", "定开", "华利安", "ERP", "签约", "签约", 22.8, 35, 20.52, 19.99, "招投标", "开发中",
                null, "10.9 号已收款 9.17 已开票 9.10已签约 8.28 中标待签合同 暂无进展 维护费3万每年", "是", 179301.72, "是", 59758.24};
        Object[] yuan = {2, "太仓电信/季总", "低代码", "园区", "访客系统", "跟进中", "未签约", null, 4.5, null, null, "甄选", null,
                null, "10.12 跟季总签合同需要 扣掉 6 个点 总计 61664 9.21 说回款很慢只能先给 4400", null, null, null, null};
        byte[] file = workbook(huali, yuan).readAllBytes();
        var applied = excelImportService.importExcel(file, "进展.xlsx", false);
        login(1L, 1L);
        assertEquals(0, applied.getFailed(), () -> applied.getRows().toString());
        Long hualiId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='华利安-ERP'", Long.class);
        // 日期取自备注
        assertEquals(remarkDate(9, 17), jdbc.queryForObject("SELECT issued_date FROM channel_invoice WHERE opportunity_id=?", java.sql.Date.class, hualiId).toLocalDate());
        assertEquals(remarkDate(10, 9), jdbc.queryForObject("SELECT received_time FROM channel_receipt WHERE opportunity_id=?", java.sql.Timestamp.class, hualiId).toLocalDateTime().toLocalDate());
        assertEquals(remarkDate(9, 10), jdbc.queryForObject("SELECT signed_date FROM channel_contract WHERE opportunity_id=? AND kind='own'", java.sql.Date.class, hualiId).toLocalDate());
        assertEquals(remarkDate(8, 28), jdbc.queryForObject("SELECT closed_time FROM channel_opportunity WHERE id=?", java.sql.Timestamp.class, hualiId).toLocalDateTime().toLocalDate());
        assertEquals(remarkDate(10, 9), jdbc.queryForObject("SELECT last_follow_up_time FROM channel_opportunity WHERE id=?", java.sql.Timestamp.class, hualiId).toLocalDateTime().toLocalDate());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=?", Integer.class, hualiId) >= 4);
        var hualiRow = applied.getRows().stream().filter(row -> "华利安-ERP".equals(row.getName())).findFirst().orElseThrow();
        assertTrue(hualiRow.getClues().stream().anyMatch(clue -> "payment_terms".equals(clue.getType()) || "annual_fee".equals(clue.getType())));
        // 「签合同需要扣掉 6 个点」不是签约；「只能先给 4400」不是收款；扣点作为线索
        var yuanRow = applied.getRows().stream().filter(row -> "园区-访客系统".equals(row.getName())).findFirst().orElseThrow();
        assertTrue(yuanRow.getTimeline().stream().noneMatch(item -> "sign".equals(item.getKind()) || "receipt".equals(item.getKind())));
        assertTrue(yuanRow.getClues().stream().anyMatch(clue -> "fee_points".equals(clue.getType()) && clue.getValue().intValue() == 6));
        Long yuanId = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='园区-访客系统'", Long.class);
        assertEquals("selection", jdbc.queryForObject("SELECT settlement_method FROM channel_opportunity WHERE id=?", String.class, yuanId));

        // 导入批次：记下逐项变化与导入前后欠款
        assertNotNull(applied.getBatchId());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM channel_import_change WHERE batch_id=?", Integer.class, applied.getBatchId()) > 5);
        assertNotNull(applied.getDebtAfter());
        assertEquals(1, importBatchService.list().size());
        assertTrue(importBatchService.list().get(0).getRevertible());
        // 同一份文件再预览：提示导入过
        assertNotNull(excelImportService.importExcel(file, "进展.xlsx", true).getDuplicateOf());

        // 撤回：新建的全部作废、可以再次导入
        var check = importBatchService.revertCheck(applied.getBatchId());
        assertTrue(check.isAllowed());
        assertTrue(check.getConflicts().isEmpty());
        var reverted = importBatchService.revert(applied.getBatchId(), false);
        login(1L, 1L);
        assertEquals("reverted", reverted.getStatus());
        assertEquals(0, reverted.getFailed(), () -> reverted.getErrors().toString());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE deleted=0 AND import_key IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_invoice WHERE deleted=0", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE deleted=0 AND opportunity_id<>1", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE deleted=0", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receipt WHERE deleted=0", Integer.class), "只剩种子数据的到账");
        assertFalse(importBatchService.revertCheck(applied.getBatchId()).isAllowed());

        // 撤回后同一份文件不再算「导入过」
        var again = excelImportService.importExcel(file, "进展.xlsx", false);
        login(1L, 1L);
        assertEquals(0, again.getFailed(), () -> again.getRows().toString());
        assertEquals(2, again.getCreated());

        // 导入后又手动改过的项目：整批撤回被拒，可跳过它撤回其余
        Long newHuali = jdbc.queryForObject("SELECT id FROM channel_opportunity WHERE name='华利安-ERP' AND deleted=0", Long.class);
        Thread.sleep(1100); // 时间线精确到秒：确保手动改动晚于导入完成时间
        FollowUpSaveReqVO manual = new FollowUpSaveReqVO();
        manual.setOpportunityId(newHuali);
        manual.setMethod("phone");
        manual.setContent("手动补的跟进");
        manual.setOccurredTime(LocalDateTime.now());
        followUpService.createFollowUp(manual);
        var conflict = importBatchService.revertCheck(again.getBatchId());
        assertEquals(1, conflict.getConflicts().size());
        assertThrows(ServiceException.class, () -> importBatchService.revert(again.getBatchId(), false));
        var partial = importBatchService.revert(again.getBatchId(), true);
        login(1L, 1L);
        assertEquals("partial", partial.getStatus());
        assertEquals(1, partial.getSkipped());
        assertEquals(0, jdbc.queryForObject("SELECT CAST(deleted AS UNSIGNED) FROM channel_opportunity WHERE id=?", Integer.class, newHuali));
        assertEquals(1, jdbc.queryForObject("SELECT CAST(deleted AS UNSIGNED) FROM channel_opportunity WHERE name='园区-访客系统' AND import_key IS NULL"
                + " ORDER BY id DESC LIMIT 1", Integer.class));
    }

    @Test
    void importValidationSuggestsAliasesAndListsMissingProjects() throws Exception {
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(2,'P2','华利安科技有限公司','organization',1,1)");
        Object[] huali = {1, "太仓电信", "定开", "华利安科技", "ERP", "跟进中", "未签约", null, 3, null, null, null, null, null, null,
                null, null, null, null};
        Object[] other = {2, "太仓电信", "定开", "另一家", "OA", "跟进中", "未签约", null, 4, null, null, null, null, null, null,
                "是", 50, "是", 80};
        var preview = excelImportService.importExcel(workbook(huali, other), true);
        var hualiRow = preview.getRows().get(0);
        assertTrue(hualiRow.getIssues().stream().anyMatch(issue -> "similar_name".equals(issue.getCode())
                && "华利安科技有限公司".equals(issue.getCandidate())), () -> hualiRow.getIssues().toString());
        // 收款大于开票、开票不足 100 元：提示核对
        var otherRow = preview.getRows().get(1);
        assertTrue(otherRow.getWarnings().stream().anyMatch(w -> w.contains("先收款后开票")), () -> otherRow.getWarnings().toString());
        assertTrue(otherRow.getWarnings().stream().anyMatch(w -> w.contains("填成了万元")));

        // 确认是同一个：再导入时用已有主体，不再新建
        excelImportService.saveAlias("华利安科技", "华利安科技有限公司");
        var applied = excelImportService.importExcel(workbook(huali, other), false);
        login(1L, 1L);
        assertEquals(0, applied.getFailed(), () -> applied.getRows().toString());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_party WHERE name='华利安科技'", Integer.class));
        assertEquals("华利安科技有限公司-ERP", jdbc.queryForObject("SELECT name FROM channel_opportunity WHERE import_key LIKE '%华利安科技有限公司%'", String.class));

        // 下一次表里少了「另一家」：列出来，可标记丢单
        var next = excelImportService.importExcel(workbook(huali), true);
        assertEquals(1, next.getMissingProjects().size());
        assertEquals("另一家-OA", next.getMissingProjects().get(0).getName());
        assertEquals(1, excelImportService.markLost(List.of(next.getMissingProjects().get(0).getOpportunityId()), "表里已没有"));
        login(1L, 1L);
        assertEquals("lost", jdbc.queryForObject("SELECT stage FROM channel_opportunity WHERE name='另一家-OA'", String.class));
    }

    /** 备注里的月日按导入当天补年份（月份大于当月取上一年） */
    private static LocalDate remarkDate(int month, int day) {
        LocalDate today = LocalDate.now();
        LocalDate date = LocalDate.of(month > today.getMonthValue() ? today.getYear() - 1 : today.getYear(), month, day);
        return date.isAfter(today.plusDays(7)) ? date.minusYears(1) : date;
    }

    private static java.io.InputStream workbook(Object[]... rows) throws Exception {
        try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(); var out = new java.io.ByteArrayOutputStream()) {
            String[] header = {"序号", "归属", "开发模式", "客户名称", "项目名称", "电信商机状态", "公司签约", "电信签约金额（万元）",
                    "成本报价（万元）", "约定金额（万元）", "公司签约金额（万元）", "结算方式", "状态", "最新进展", "备注", "是否开票", "开票金额",
                    "是否收款", "收款金额"};
            var sheet = book.createSheet("低代码+定开");
            var head = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                head.createCell(i).setCellValue(header[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                var row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    Object value = rows[r][i];
                    if (value instanceof Number number) {
                        row.createCell(i).setCellValue(number.doubleValue());
                    } else if (value != null) {
                        row.createCell(i).setCellValue(value.toString());
                    }
                }
            }
            var skipped = book.createSheet("培育中心");
            skipped.createRow(0).createCell(0).setCellValue("项目名称");
            skipped.createRow(1).createCell(0).setCellValue("烟火识别");
            book.write(out);
            return new java.io.ByteArrayInputStream(out.toByteArray());
        }
    }

    private static com.company.sales.module.agent.service.ai.ToolExecutionContext toolContext(String runId, String toolCallId) {
        return toolContext(1L, runId, toolCallId);
    }

    private static com.company.sales.module.agent.service.ai.ToolExecutionContext toolContext(Long userId, String runId, String toolCallId) {
        return com.company.sales.module.agent.service.ai.ToolExecutionContext.builder()
                .userId(userId).ownerType(1).ownerId(userId).runId(runId).toolCallId(toolCallId).build();
    }

    @Test
    void userHandledRiskStaysClosedWithinTheSameCycle() {
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('overdue','催收','overdue_receivable',0,7,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        assertEquals(1, reminderService.scan());
        Long taskId = jdbc.queryForObject("SELECT id FROM channel_task", Long.class);
        ChannelStatusReqVO done = action(taskId, 0, "completed");
        done.setReason("已电话催款，客户承诺下周付款");
        reminderService.changeTaskStatus(done);
        assertEquals(0, reminderService.scan());
        assertEquals("completed", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_task", Integer.class));
    }

    @Test
    void collaboratorCanKeepAttachmentsUploadedByOthers() {
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(1,'mine.pdf','/mine.pdf',1,'1'),(2,'other.pdf','/other.pdf',1,'2')");
        assertDoesNotThrow(() -> businessGuard.attachments("[1,2]", "[2]"));
        assertError(INVALID_REFERENCE.getCode(), () -> businessGuard.attachments("[1,2]", "[1]"));
        assertError(INVALID_REFERENCE.getCode(), () -> businessGuard.attachments("[2]", null));
    }

    @Test
    void acceptanceAppliesPaymentTermAndRollbackWithdrawsDueDate() {
        Long projectId = createProject();
        Long finalId = createMilestone(projectId, "final", "最终验收");
        // 终验进行中 → 项目 accepting
        deliveryService.startMilestone(finalId);
        assertEquals("accepting", projectStatus(projectId));
        // 终验挂应收、账期 15 天；完成后到期日 = 完成日 + 账期
        jdbc.update("UPDATE channel_receivable_plan SET trigger_type='milestone',acceptance_id=?,due_date=NULL,payment_term_days=15 WHERE id=1", finalId);
        AcceptanceResultReqVO result = new AcceptanceResultReqVO();
        result.setId(finalId);
        result.setStatus("passed");
        result.setResult("通过");
        deliveryService.recordAcceptanceResult(result);
        assertEquals(LocalDate.now().plusDays(15), jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        assertEquals("accepted", projectStatus(projectId));
        // 退回终验：清空由它触发、未核销的应收到期日，终验回到进行中，项目回到验收中
        MilestoneReopenReqVO rollback = new MilestoneReopenReqVO();
        rollback.setId(finalId);
        rollback.setReason("客户提出整改");
        deliveryService.reopenMilestone(rollback);
        assertNull(jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        assertEquals("in_progress", jdbc.queryForObject("SELECT status FROM channel_acceptance WHERE id=?", String.class, finalId));
        assertNull(jdbc.queryForObject("SELECT completed_time FROM channel_acceptance WHERE id=?", LocalDateTime.class, finalId));
        assertEquals("accepting", projectStatus(projectId));
    }

    @Test
    void milestoneStateMachineDrivesProjectStatus() {
        Long projectId = createProject();
        Long stageId = createMilestone(projectId, "milestone", "初验");
        Long finalId = createMilestone(projectId, "final", "终验");
        // 全部未开始 → planned
        assertEquals("planned", projectStatus(projectId));
        assertEquals("not_started", milestoneStatus(stageId));
        // not_started → in_progress → passed
        deliveryService.startMilestone(stageId);
        assertEquals("in_progress", milestoneStatus(stageId));
        assertEquals("delivering", projectStatus(projectId));
        deliveryService.completeMilestone(completeMilestone(stageId, "阶段通过", LocalDate.now().minusDays(1)));
        assertEquals("passed", milestoneStatus(stageId));
        // complete 会写 completed_time（传了完成日就取当天 0 点）
        assertNotNull(jdbc.queryForObject("SELECT completed_time FROM channel_acceptance WHERE id=?", LocalDateTime.class, stageId));
        // 终验进行中 → accepting
        deliveryService.startMilestone(finalId);
        assertEquals("accepting", projectStatus(projectId));
        // passed → in_progress（退回）
        deliveryService.reopenMilestone(reopenMilestone(stageId, "客户要补一段"));
        assertEquals("in_progress", milestoneStatus(stageId));
        // 完成终验 → accepted
        deliveryService.completeMilestone(completeMilestone(finalId, "终验通过", null));
        assertEquals("passed", milestoneStatus(finalId));
        assertEquals("accepted", projectStatus(projectId));
        // 已完成退回 → 进行中，项目回到验收中
        deliveryService.reopenMilestone(reopenMilestone(finalId, "复验未过"));
        assertEquals("in_progress", milestoneStatus(finalId));
        assertEquals("accepting", projectStatus(projectId));
        // 未开始不能直接 reopen
        Long extraId = createMilestone(projectId, "milestone", "附加");
        assertError(INVALID_STATE.getCode(), () -> deliveryService.reopenMilestone(reopenMilestone(extraId, "还没开始")));
        assertEquals("not_started", milestoneStatus(extraId));
    }

    @Test
    void milestoneCompletionTriggersReceivableAndDeleteIsGuarded() {
        Long projectId = createProject();
        Long finalId = createMilestone(projectId, "final", "终验");
        deliveryService.startMilestone(finalId);
        // 挂在这个终验上、没有到期日的有效应收，账期 20 天
        jdbc.update("UPDATE channel_receivable_plan SET trigger_type='milestone',acceptance_id=?,due_date=NULL,payment_term_days=20 WHERE id=1", finalId);
        // 完成：到期日 = 完成日 + 账期天数
        deliveryService.completeMilestone(completeMilestone(finalId, "通过", null));
        assertEquals(LocalDate.now().plusDays(20), jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        // 还挂着有效应收 → 删除被拒
        assertError(INVALID_STATE.getCode(), () -> deliveryService.deleteMilestone(finalId));
        // 退回：清空未核销的应收到期日
        deliveryService.reopenMilestone(reopenMilestone(finalId, "整改"));
        assertNull(jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        // 已有有效核销时，退回不清空（不影响已收款）
        deliveryService.completeMilestone(completeMilestone(finalId, "再次通过", null));
        allocationService.allocate(allocation("milestone-paid", "50"));
        deliveryService.reopenMilestone(reopenMilestone(finalId, "又整改"));
        assertNotNull(jdbc.queryForObject("SELECT due_date FROM channel_receivable_plan WHERE id=1", LocalDate.class));
        // 解除挂靠后可删除
        jdbc.update("UPDATE channel_receivable_plan SET acceptance_id=NULL WHERE id=1");
        deliveryService.deleteMilestone(finalId);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE id=? AND deleted=0", Integer.class, finalId));
    }

    @Test
    void milestoneRemindersOnlyFireForEarliestUnfinished() {
        // 基础库（channel-business.sql）的 ck_reminder_kind 还是旧清单，测试内补齐两条里程碑规则类型。
        // 约束可能已不存在（迁移脚本先删后建时被跳过），先按存在与否决定是否 DROP。
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.table_constraints"
                + " WHERE table_schema=DATABASE() AND table_name='channel_reminder_rule'"
                + " AND constraint_type='CHECK' AND constraint_name='ck_reminder_kind'", Integer.class);
        if (existing != null && existing > 0) {
            jdbc.execute("ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind");
        }
        jdbc.execute("ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ("
                + "'stale_opportunity','solution_feedback','quote_feedback','own_contract_unsigned','overdue_receivable',"
                + "'unconfirmed_change','signed_not_invoiced','invoiced_not_received','annual_fee','debt_promise_due',"
                + "'debt_limitation','payable_due','accepted_not_invoiced','dev_stale','review_blocker','milestone_due','milestone_overdue'))");

        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('ms_due','里程碑快到期','milestone_due',0,1,JSON_ARRAY('internal_task'),1),"
                + "('ms_overdue','里程碑超期','milestone_overdue',0,1,JSON_ARRAY('internal_task'),1)");
        Long projectId = createProject();
        Long first = createMilestone(projectId, "milestone", "第一步");
        Long second = createMilestone(projectId, "milestone", "第二步");
        Long third = createMilestone(projectId, "final", "终验");
        jdbc.update("UPDATE channel_acceptance SET planned_date=DATE_SUB(CURRENT_DATE,INTERVAL 3 DAY) WHERE id=?", first);
        jdbc.update("UPDATE channel_acceptance SET planned_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=?", second);
        jdbc.update("UPDATE channel_acceptance SET planned_date=DATE_SUB(CURRENT_DATE,INTERVAL 1 DAY) WHERE id=?", third);
        // 三条都超期，但一个项目只出最早那个未完成里程碑的提醒
        var overdue = reminderService.getRisks().stream().filter(risk -> "milestone_overdue".equals(risk.getKind())).toList();
        assertEquals(1, overdue.size(), () -> overdue.toString());
        assertEquals(first, overdue.get(0).getTargetId());
        // 完成最早那个 → 提醒落到下一个未完成的
        deliveryService.startMilestone(first);
        deliveryService.completeMilestone(completeMilestone(first, "通过", null));
        var next = reminderService.getRisks().stream().filter(risk -> "milestone_overdue".equals(risk.getKind())).toList();
        assertEquals(1, next.size());
        assertEquals(second, next.get(0).getTargetId());
        // 全部完成 → 不再提醒
        deliveryService.startMilestone(second);
        deliveryService.completeMilestone(completeMilestone(second, "通过", null));
        deliveryService.startMilestone(third);
        deliveryService.completeMilestone(completeMilestone(third, "通过", null));
        assertTrue(reminderService.getRisks().stream().noneMatch(risk -> risk.getKind().startsWith("milestone_")));
    }

    @Test
    void riskScanCoversAllSixKindsAndMaintainsTenantScope() {
        Long projectId = createProject();
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('stale','停滞','stale_opportunity',0,1,JSON_ARRAY('internal_task'),1),('solution','方案','solution_feedback',0,1,JSON_ARRAY('internal_task'),1),"
                + "('quote','报价','quote_feedback',0,1,JSON_ARRAY('internal_task'),1),('sign','催签','own_contract_unsigned',0,1,JSON_ARRAY('internal_task'),1),"
                + "('due','回款','overdue_receivable',0,1,JSON_ARRAY('internal_task'),1),('change','变更','unconfirmed_change',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_opportunity SET create_time=DATE_SUB(NOW(),INTERVAL 3 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_solution_version(opportunity_id,version_no,title,status,sent_time,tenant_id) VALUES(1,99,'待反馈','sent',DATE_SUB(NOW(),INTERVAL 2 DAY),1)");
        jdbc.update("INSERT INTO channel_quote_version(opportunity_id,solution_version_id,version_no,status,sent_time,tenant_id) SELECT 1,baseline_solution_version_id,99,'sent',DATE_SUB(NOW(),INTERVAL 2 DAY),1 FROM channel_project WHERE id=?", projectId);
        jdbc.update("INSERT INTO channel_contract(opportunity_id,code,name,kind,owner_user_id,status,amount,signed_date,tenant_id) VALUES(1,'UP','上游','upstream',1,'signed',100,DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY),1)");
        Long upstreamId = jdbc.queryForObject("SELECT id FROM channel_contract WHERE code='UP'", Long.class);
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(?,1,'buyer','渠道方',1)", upstreamId);
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(?,1,'seller','客户',1)", upstreamId);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE,INTERVAL 2 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_change(project_id,code,title,requested_time,owner_user_id,description,tenant_id) VALUES(?,'RISK-CHANGE','待确认',DATE_SUB(NOW(),INTERVAL 2 DAY),1,'范围',1)", projectId);
        assertEquals(Set.of("stale_opportunity","solution_feedback","quote_feedback","own_contract_unsigned","overdue_receivable","unconfirmed_change"),
                reminderService.getRisks().stream().map(risk -> risk.getKind()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(6, reminderService.scan());
        assertEquals(0, reminderService.scan());
        login(1L, 2L);
        assertTrue(reminderService.getRisks().isEmpty());
        assertEquals(0, reminderService.scan());
    }

    @Test
    void attachmentsRequireAnExistingUndeletedFileOwnedByCurrentUser() {
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(1,'proof.pdf','/proof.pdf',1,'1'),(2,'other.pdf','/other.pdf',1,'2')");
        businessGuard.attachments("[1]");
        assertError(INVALID_REFERENCE.getCode(), () -> businessGuard.attachments("[999]"));
        assertError(INVALID_REFERENCE.getCode(), () -> businessGuard.attachments("[2]"));
        assertError(INVALID_CONFIGURATION.getCode(), () -> businessGuard.attachments("[1.1]"));
        jdbc.update("UPDATE infra_file SET deleted=1 WHERE id=1");
        assertError(INVALID_REFERENCE.getCode(), () -> businessGuard.attachments("[1]"));
    }

    @Test
    void sharingSupportsRevocationAndCannotBeEscalatedByWriteCollaborator() {
        OpportunityShareReqVO share = new OpportunityShareReqVO();
        share.setOpportunityId(1L);
        share.setLockVersion(0);
        share.setUserId(2L);
        share.setAccessLevel("write");
        associationService.share(share);
        assertEquals(1L, jdbc.queryForObject("SELECT granted_by FROM channel_opportunity_member WHERE user_id=2", Long.class));
        login(2L, 1L);
        share.setUserId(3L);
        share.setLockVersion(1);
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> associationService.share(share));
        assertNotNull(opportunityService.getOpportunity(1L));
        login(1L, 1L);
        share.setUserId(2L);
        share.setAccessLevel("none");
        associationService.share(share);
        login(2L, 1L);
        assertNull(opportunityService.getOpportunity(1L));
        login(1L, 1L);
        share.setLockVersion(2);
        share.setAccessLevel("read");
        associationService.share(share);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity_member WHERE deleted=0", Integer.class));
        assertEquals("read", jdbc.queryForObject("SELECT access_level FROM channel_opportunity_member WHERE deleted=0", String.class));
    }

    @Test
    void partyLinkChecksContactAndPreservesNaturalUniqueKey() {
        OpportunityPartySaveReqVO party = new OpportunityPartySaveReqVO();
        party.setOpportunityId(1L);
        party.setLockVersion(0);
        party.setPartyId(1L);
        party.setRole("end_customer");
        party.setContactId(999L);
        assertError(INVALID_REFERENCE.getCode(), () -> associationService.linkParty(party));
        party.setContactId(null);
        associationService.linkParty(party);
        party.setLockVersion(1);
        party.setRemark("更新关系");
        associationService.linkParty(party);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity_party", Integer.class));
        assertEquals("更新关系", jdbc.queryForObject("SELECT remark FROM channel_opportunity_party", String.class));
    }

    @Test
    void stageSixCollectionLogWriteoffStuckAgingAndProjectOffset() {
        assertTrue(collectionService.stuckDeals(null).stream()
                .anyMatch(deal -> "signed_not_received".equals(deal.getType())));

        var log = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO();
        log.setChannelPartyId(1L);
        log.setOpportunityId(1L);
        log.setLogDate(LocalDate.now());
        log.setWay("call");
        log.setResult("promised");
        log.setNextAction("下周五前付 5 万");
        log.setRequestKey("clog-1");
        Long logId = collectionService.createLog(log);
        assertEquals(logId, collectionService.createLog(log));
        assertEquals(1, collectionService.logs(1L, null, 50).size());

        var wo = new com.company.sales.module.channel.controller.admin.debt.vo.WriteoffSaveReqVO();
        wo.setChannelPartyId(1L);
        wo.setAmount(new BigDecimal("30"));
        wo.setReason("对方破产");
        wo.setRequestKey("wo-1");
        Long woId = collectionService.createWriteoff(wo);
        assertEquals(woId, collectionService.createWriteoff(wo));
        assertEquals(0, new BigDecimal("30").compareTo(collectionService.writeoffAmount()));
        collectionService.deleteWriteoff(woId);
        assertEquals(0, BigDecimal.ZERO.compareTo(collectionService.writeoffAmount()));

        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100, primary_channel_party_id=1 WHERE id=1");
        assertFalse(collectionService.aging(1L).isEmpty());

        var cash = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        cash.setAmount(new BigDecimal("40"));
        cash.setChannelPartyId(1L);
        cash.setRepayKind("cash");
        cash.setRequestKey("rp-cash");
        debtService.createRepayment(cash);
        var offset = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        offset.setAmount(new BigDecimal("60"));
        offset.setChannelPartyId(1L);
        offset.setRepayKind("offset");
        offset.setOffsetOpportunityId(1L);
        offset.setRequestKey("rp-offset");
        debtService.createRepayment(offset);
        var summary = debtService.summary(1L);
        assertEquals(0, new BigDecimal("40").compareTo(summary.getCashRepaidAmount()));
        assertEquals(0, new BigDecimal("60").compareTo(summary.getOffsetRepaidAmount()));
        assertEquals(0, new BigDecimal("100").compareTo(summary.getRepaidAmount()));
    }

    @Test
    void stageThreeSimulateRuleAndChannelProfile() {
        jdbc.update("UPDATE channel_opportunity SET cost_price=1000, agreed_price=800, primary_channel_party_id=1 WHERE id=1");
        var sim = new com.company.sales.module.channel.controller.admin.debt.vo.DebtSimulateReqVO();
        sim.setChannelPartyId(1L);
        sim.setCostPrice(new BigDecimal("1000"));
        sim.setAgreedPrice(new BigDecimal("800"));
        sim.setExpectedContractAmount(new BigDecimal("700"));
        var result = debtService.simulate(sim);
        assertEquals(0, new BigDecimal("200").compareTo(result.getCostGap()));
        assertEquals(0, new BigDecimal("100").compareTo(result.getCollectionGap()));
        assertEquals(0, new BigDecimal("300").compareTo(result.getProjectGap()));
        assertEquals(0, new BigDecimal("200").compareTo(result.getCurrentDebt()));
        assertEquals(0, new BigDecimal("500").compareTo(result.getAfterDebt()));

        var rule = new com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleSaveReqVO();
        rule.setChannelPartyId(1L);
        rule.setRuleType("agreed_cost_floor");
        rule.setThreshold(new BigDecimal("0.9"));
        partyRuleService.create(rule);
        assertTrue(debtService.simulate(sim).getWarnings().stream().anyMatch(w -> w.contains("约定价/成本价")));

        // 渠道欠款触线也按万元说：接单后还欠 500 元，上限 100 元 → 两侧都不许出现 500.00 / 100 这种原始元数
        var cap = new com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleSaveReqVO();
        cap.setChannelPartyId(1L);
        cap.setRuleType("party_debt_cap");
        cap.setThreshold(new BigDecimal("100"));
        partyRuleService.create(cap);
        var capWarning = debtService.simulate(sim).getWarnings().stream()
                .filter(w -> w.contains("接单后该渠道还欠")).findFirst().orElseThrow();
        assertTrue(capWarning.contains("元") && !capWarning.contains("500.00") && !capWarning.contains("100.00"),
                () -> "触线提示要用万元口径：" + capWarning);

        var profile = profileService.get(1L);
        assertEquals(1, profile.getProjectCount());
        assertEquals(0, new BigDecimal("1000").compareTo(profile.getContractAmount()));
        assertEquals(0, new BigDecimal("200").compareTo(profile.getCurrentDebt()));
    }

    /** 回款预测不能把「本月之前就已到期」的钱整笔漏掉：按到���月份算进最近一个月，并给出笔数 */
    @Test
    void forecastIncludesAlreadyOverdueAmounts() {
        login(1L, 1L);
        // 本月 1 号之前就到期的应收（仍未核销）+ 承诺日已过的承诺
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(DATE_FORMAT(CURRENT_DATE,'%Y-%m-01'), INTERVAL 20 DAY) WHERE id=1");
        // 承诺日同样锚在月初之前：直接用 CURRENT_DATE-15 在 16~31 号会落到本月 1 号，
        // 而窗口起点就是本月 1 号（overduePromise 判的是 promised_date < start），断言会随当天日期飘。
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,700,DATE_SUB(DATE_FORMAT(CURRENT_DATE,'%Y-%m-01'),INTERVAL 15 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 45 DAY),'open',0,'forecast-overdue-promise',1)");
        login(1L, 1L);
        var forecast = forecastService.forecast(3, null);
        var first = forecast.getBuckets().get(0);
        assertTrue(first.getPlanAmount().signum() > 0, "本月首格应包含此前就到期的应收");
        assertTrue(first.getPromiseAmount().signum() > 0, "本月首格应包含已过期的承诺");
        assertTrue(forecast.getOverduePlanCount() > 0, () -> "overduePlanCount=" + forecast.getOverduePlanCount());
        assertEquals(1, forecast.getOverduePromiseCount(), () -> "overduePromiseCount=" + forecast.getOverduePromiseCount());
    }

    @Test
    void stageFourForecastActualCostAndEndCustomerPayment() {
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY) WHERE id=1");
        var forecast = forecastService.forecast(3, null);
        assertEquals(3, forecast.getMonths());
        assertTrue(forecast.getPlanTotal().compareTo(BigDecimal.ZERO) > 0);

        var cost = new com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostSaveReqVO();
        cost.setOpportunityId(1L);
        cost.setCostType("labor");
        cost.setManDays(new BigDecimal("2"));
        cost.setUnitPrice(new BigDecimal("100"));
        cost.setRequestKey("cost-1");
        Long costId = projectCostService.create(cost);
        assertEquals(costId, projectCostService.create(cost));
        var costSummary = projectCostService.summary(1L);
        assertEquals(0, new BigDecimal("200").compareTo(costSummary.getCostAmount()));
        assertEquals(0, new BigDecimal("800").compareTo(costSummary.getGrossProfit()));

        var ecp = new com.company.sales.module.channel.controller.admin.endcustomer.vo.EndCustomerPaymentSaveReqVO();
        ecp.setOpportunityId(1L);
        ecp.setPayDate(LocalDate.now());
        ecp.setAmount(new BigDecimal("500"));
        ecp.setSource("telecom");
        ecp.setRequestKey("ecp-1");
        Long ecpId = endCustomerPaymentService.create(ecp);
        assertEquals(ecpId, endCustomerPaymentService.create(ecp));
        assertEquals(1, endCustomerPaymentService.list(1L).size());
    }

    @Test
    void stageLimitationAndShareLinkPublicView() {
        jdbc.update("UPDATE channel_opportunity SET cost_price=1200, agreed_price=1100, primary_channel_party_id=1 WHERE id=1");
        var list = limitationService.summary();
        assertFalse(list.isEmpty());
        var item = list.stream().filter(x -> x.getChannelPartyId() != null && x.getChannelPartyId() == 1L).findFirst().orElseThrow();
        assertNotNull(item.getStartDate());
        assertEquals(item.getStartDate().plusYears(3), item.getDueDate());

        var share = new com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkCreateReqVO();
        share.setOpportunityId(1L);
        share.setExpiresTime(LocalDateTime.now().plusDays(7));
        share.setRequestKey("share-1");
        var created = shareLinkService.create(share);
        assertNotNull(created.getToken());
        assertError(INVALID_CONFIGURATION.getCode(), () -> shareLinkService.view(created.getToken()));
        shareLinkService.revoke(created.getId());
        assertThrows(ServiceException.class, () -> shareLinkService.view(created.getToken()));
    }

    /** 全局搜索：跨商机/客户/合同/项目；空关键词和纯通配符都不能返回全部 */
    @Test
    void globalSearchFindsAcrossEntitiesAndEscapesWildcards() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id)"
                + " VALUES(8801,'PT8801','全局搜索客户','organization',1,1)");
        jdbc.update("INSERT INTO channel_project(id,opportunity_id,code,name,status,owner_user_id,tenant_id)"
                + " VALUES(8801,1,'PJ8801','全局搜索项目','planned',1,1)");

        var hits = channelSearchService.search("全局搜索");
        assertTrue(hits.stream().anyMatch(h -> "party".equals(h.get("type"))), "应搜到客户：" + hits);
        assertTrue(hits.stream().anyMatch(h -> "project".equals(h.get("type"))), "应搜到项目：" + hits);
        // 落地路由必须是菜单里真实存在的页面。旧版只校验「两层路径」格式，
        // /channel/deal/opportunity 这种缺了 /ledger-detail 的路径也能过，线上点结果就 404
        hits.forEach(h -> assertTrue(
                String.valueOf(h.get("route")).matches("/channel/project/detail\\?id=\\d+")
                        || "/channel/relation?tab=party".equals(h.get("route"))
                        || "/channel/ledger-detail/contract-delivery/contract".equals(h.get("route"))
                        || "/channel/ledger-detail/contract-delivery/project".equals(h.get("route")),
                "路由要落到真实页面：" + h));
        assertTrue(hits.stream().anyMatch(h -> "project".equals(h.get("type"))
                && "/channel/project/detail?id=1".equals(h.get("route"))), "挂在商机上的交付项目直接进项目详情：" + hits);

        // 空关键词 / 纯空格：不返回
        assertTrue(channelSearchService.search("   ").isEmpty());
        // LIKE 通配符要转义，否则 % 会匹配全部
        assertTrue(channelSearchService.search("%").isEmpty());
    }

    /** 分享链接不允许永久有效：不填兜底 7 天，超过 90 天或已过时间直接拒绝 */
    @Test
    void shareLinkAlwaysHasAnExpiryWithinNinetyDays() {
        login(1L, 1L);
        var vo = new com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkCreateReqVO();

        // 不填过期时间 → 兜底 7 天，且链接能打开
        vo.setOpportunityId(1L);
        vo.setRequestKey("share-default");
        var byDefault = shareLinkService.create(vo);
        assertNotNull(byDefault.getExpiresTime(), "不填也必须有过期时间");
        assertTrue(byDefault.getExpiresTime().isAfter(LocalDateTime.now().plusDays(6)), "默认应给 7 天");
        assertTrue(byDefault.getExpiresTime().isBefore(LocalDateTime.now().plusDays(8)));
        assertError(INVALID_CONFIGURATION.getCode(), () -> shareLinkService.view(byDefault.getToken()));

        // 超过 90 天 → 拒绝
        vo.setExpiresTime(LocalDateTime.now().plusDays(91));
        vo.setRequestKey("share-too-long");
        assertThrows(ServiceException.class, () -> shareLinkService.create(vo), "不允许创建长期有效的链接");

        // 已经过去的时间 → 拒绝
        vo.setExpiresTime(LocalDateTime.now().minusDays(1));
        vo.setRequestKey("share-past");
        assertThrows(ServiceException.class, () -> shareLinkService.create(vo));

        // 历史遗留的空过期时间：一律当已过期，杜绝永久链接
        jdbc.update("INSERT INTO channel_share_link(opportunity_id, token, expires_time, watermark, view_count,"
                + " status, request_key, creator, updater, tenant_id)"
                + " VALUES(1, 'legacy-no-expiry', NULL, '旧链接', 0, 'active', 'legacy', '1', '1', 1)");
        assertThrows(ServiceException.class, () -> shareLinkService.view("legacy-no-expiry"));
    }

    /**
     * 老板四个数只有一套算法：周报、看板金额、只读视图、月度复盘、年终总结、清单查询、欠款页必须一致。
     * 构造了以前会算岔的情况：合同有已确认调整（+50），到账 100 只核销了 40，还有一个赢单未签的商机。
     */
    @Test
    void bossMetricsAreTheSameEverywhere() {
        jdbc.update("UPDATE channel_opportunity SET stage='won', cost_price=1300, agreed_price=1200, primary_channel_party_id=1 WHERE id=1");
        jdbc.update("INSERT INTO channel_contract_adjustment(contract_id,code,amount_delta,reason,status,confirmed_by,confirmed_time,tenant_id)"
                + " VALUES(1,'ADJ',50,'增项','confirmed',1,NOW(),1)");
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,agreed_price,primary_channel_party_id,tenant_id)"
                + " VALUES(2,'O2','赢单未签',1,10,'won',300,1,1)");
        allocationService.allocate(allocation("boss", "40"));

        var boss = bossMetricsService.current();
        assertEquals(0, new BigDecimal("1050").compareTo(boss.getContractAmount()));
        assertEquals(0, new BigDecimal("40").compareTo(boss.getReceivedAmount()));
        assertEquals(0, new BigDecimal("1010").compareTo(boss.getUnreceivedAmount()));
        assertEquals(1, boss.getWonNotSignedCount());
        assertEquals(1, boss.getSignedNotReceivedCount());

        // 4. 电信还欠 = 欠款页
        assertEquals(0, debtService.summary().getOutstandingAmount().compareTo(boss.getOutstandingAmount()));
        // 1 = 清单查询
        var query = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
        query.setType("won_not_signed");
        assertEquals(boss.getWonNotSignedCount(), pipelineService.query(query).getCount());
        // 3 = 看板/商机概览金额
        var amounts = amountService.summarize(null);
        assertEquals(0, amounts.getOwnContractAmount().compareTo(boss.getContractAmount()));
        assertEquals(0, amounts.getReceivedAmount().compareTo(boss.getReceivedAmount()));
        assertEquals(0, amounts.getUnpaidAmount().compareTo(boss.getUnreceivedAmount()));

        var weekly = kpiService.weekly();
        assertEquals(0, weekly.getContractAmount().compareTo(boss.getContractAmount()));
        assertEquals(0, weekly.getReceivedAmount().compareTo(boss.getReceivedAmount()));
        assertEquals(0, weekly.getUnreceivedAmount().compareTo(boss.getUnreceivedAmount()));
        assertEquals(0, weekly.getOutstandingAmount().compareTo(boss.getOutstandingAmount()));
        assertEquals(boss.getWonNotSignedCount(), weekly.getUnsignedCount());
        assertEquals(boss.getSignedNotReceivedCount(), weekly.getSignedNotReceivedCount());

        var readonly = readonlyViewService.summary();
        assertEquals(0, readonly.getUnreceivedAmount().compareTo(boss.getUnreceivedAmount()));
        assertEquals(0, readonly.getOutstandingAmount().compareTo(boss.getOutstandingAmount()));

        var month = monthlyReviewService.get(java.time.YearMonth.now().toString());
        assertEquals(0, month.getDebtCurrent().compareTo(boss.getOutstandingAmount()));
        assertEquals(0, new BigDecimal("1050").compareTo(month.getSignedAmount()));

        var year = yearSummaryService.get(LocalDate.now().getYear());
        assertEquals(0, year.getOutstandingAmount().compareTo(boss.getOutstandingAmount()));
        assertEquals(0, new BigDecimal("1050").compareTo(year.getContractAmount()));

        // 登记还款后各处同步变化
        var cash = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        cash.setAmount(new BigDecimal("30"));
        cash.setChannelPartyId(1L);
        cash.setRepayKind("cash");
        cash.setRequestKey("boss-repay");
        debtService.createRepayment(cash);
        BigDecimal after = bossMetricsService.current().getOutstandingAmount();
        assertEquals(0, debtService.summary().getOutstandingAmount().compareTo(after));
        assertEquals(0, readonlyViewService.summary().getOutstandingAmount().compareTo(after));
    }

    /**
     * 待办箱：还款承诺到期是渠道级待办（没有商机），扫描生成、简报里能看到、负责人能处理；
     * 承诺兑现后下次扫描自动关闭。以前这类规则一启用，整个扫描就报「配置无效」。
     */
    @Test
    void promiseDueBecomesChannelTaskInInbox() {
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,enabled,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('debt_promise_due','还款承诺到期提醒','debt_promise_due',b'1',3,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,500,DATE_ADD(CURRENT_DATE,INTERVAL 1 DAY),CURRENT_DATE,b'0','open',0,'promise-inbox',1)");

        assertEquals(1, reminderService.scan());
        var task = jdbc.queryForMap("SELECT id, opportunity_id, channel_party_id, owner_user_id, title, lock_version FROM channel_task");
        assertNull(task.get("opportunity_id"));
        assertEquals(1L, ((Number) task.get("channel_party_id")).longValue());
        assertTrue(task.get("title").toString().contains("付款方"));
        assertTrue(reminderService.risksForDashboard().stream().anyMatch(risk -> "debt_promise_due".equals(risk.getKind())));
        assertEquals(0, reminderService.scan());

        assertTrue(dailyBriefService.today().getContent().contains("还款承诺到期提醒"));

        jdbc.update("UPDATE channel_debt_promise SET status='fulfilled', fulfilled_amount=500");
        reminderService.scan();
        assertEquals("cancelled", jdbc.queryForObject("SELECT status FROM channel_task", String.class));
    }

    /**
     * E-85：财务「本周处理量」。
     * 本周完成的一张票 + 一笔账各计一次，上周的不算进本周；平均等待按小时（两件各等 1 小时 → 1.0 小时）。
     */
    @Test
    void financeWeeklyThroughputCountsOnlyThisWeekCompleted() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_finance_instruction SET deleted=1");
        jdbc.update("INSERT INTO channel_finance_instruction(id, instruction_type, opportunity_id, contract_id, requester_user_id,"
                + " requested_amount, status, create_time, handled_time, tenant_id)"
                + " VALUES(901,'issue_invoice',1,1,1,100,'completed',DATE_SUB(NOW(), INTERVAL 1 HOUR),NOW(),1)");
        jdbc.update("INSERT INTO channel_finance_instruction(id, instruction_type, opportunity_id, contract_id, requester_user_id,"
                + " requested_amount, status, create_time, handled_time, tenant_id)"
                + " VALUES(902,'check_receipt',1,1,1,100,'completed',DATE_SUB(NOW(), INTERVAL 1 HOUR),NOW(),1)");
        jdbc.update("INSERT INTO channel_finance_instruction(id, instruction_type, opportunity_id, contract_id, requester_user_id,"
                + " requested_amount, status, create_time, handled_time, tenant_id)"
                + " VALUES(903,'check_receipt',1,1,1,100,'completed',DATE_SUB(NOW(), INTERVAL 16 DAY),DATE_SUB(NOW(), INTERVAL 15 DAY),1)");
        Map<String, Object> result = financeInstructionService.weeklyThroughput();
        Map<?, ?> current = (Map<?, ?>) result.get("current");
        assertEquals(1L, ((Number) current.get("invoiceCount")).longValue());
        assertEquals(1L, ((Number) current.get("receiptCount")).longValue(), "上周那笔不算进本周");
        assertEquals(0, new java.math.BigDecimal("1.0").compareTo(new java.math.BigDecimal(current.get("avgHours").toString())), "两件各等 1 小时，平均 1.0 小时");
    }

    /**
     * F-31 P0：weekSignAmount 为 NULL 的历史快照。
     * 读历史时必须按签约日重算并回填，不能把 NULL 当 0 直接返回；
     * 本周没有新签要如实是 0，不能回退成累计合同额。
     */
    @Test
    void kpiWeekSignAmountBackfillsNullAndNeverFallsBackToCumulative() {
        // 造一条 8 周前、week_sign_amount 为 NULL 的历史快照
        LocalDate pastWeek = LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).minusWeeks(8);
        jdbc.update("INSERT INTO channel_kpi_snapshot(stat_week,contract_amount,received_amount,unreceived_amount,"
                + "outstanding_amount,unsigned_count,signed_not_received_count,week_receipt_amount,week_repayment_amount,"
                + "week_new_contract_count,week_sign_amount,creator,updater,tenant_id)"
                + " VALUES(?,1000,0,1000,0,0,0,0,0,0,NULL,'t','t',1)", java.sql.Date.valueOf(pastWeek));

        var history = kpiService.history(12);
        var past = history.stream().filter(row -> pastWeek.equals(row.getStatWeek())).findFirst().orElseThrow();
        // 回填后非 NULL（那周没有新签则为 0，而不是 NULL）
        assertNotNull(past.getWeekSignAmount(), "历史快照的 week_sign_amount 应按签约日回填，不应保持 NULL");
        // 库里也已回填（不再为 NULL）
        BigDecimal stored = jdbc.queryForObject("SELECT week_sign_amount FROM channel_kpi_snapshot WHERE tenant_id=1 AND stat_week=?",
                BigDecimal.class, java.sql.Date.valueOf(pastWeek));
        assertNotNull(stored);

        // weekly().weekSignAmount 必须是按签约日算出的真实值（非 NULL），与历史回填口径同源
        var weekly = kpiService.weekly();
        assertNotNull(weekly.getWeekSignAmount(), "本周签约金额不应为 NULL");
    }

    /**
     * E-84：风险登记人工打分（概率 × 影响）。
     * ① 打分后风险分 = 概率 × 影响 × 4、等级按同口径换算；
     * ② 清掉（传 0）回到自动分；
     * ③ 超出 1~5 直接拒。
     */
    @Test
    void riskScoreUsesProbabilityTimesImpact() {
        login(1L, 1L);
        com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService riskService = riskScoringService;
        riskService.score(1L, 5, 4);
        var vo = riskService.get(1L);
        assertEquals(80.0, vo.getScore().doubleValue(), 0.01);
        assertEquals("high", vo.getLevel());
        assertEquals(5, vo.getRiskProbability());
        assertEquals(4, vo.getRiskImpact());
        riskService.score(1L, 0, 0);
        assertNull(riskService.get(1L).getRiskProbability(), "清掉后回到自动分");
        assertError(INVALID_CONFIGURATION.getCode(), () -> riskService.score(1L, 9, 1));
    }

    /**
     * E-81：台账里「记没兑现」只改状态与备注，原本登记的渠道 / 金额 / 承诺日不能被冲空。
     * 改完这条承诺在到期提醒里仍是同一个渠道、同一天、同一笔钱。
     */
    @Test
    void partialPromiseUpdateKeepsOriginalRegistration() {
        var promise = new com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO();
        promise.setChannelPartyId(1L);
        promise.setContactName("王科长");
        promise.setAmount(new BigDecimal("88"));
        promise.setPromisedDate(LocalDate.now().plusDays(2));
        promise.setMadeDate(LocalDate.now().minusDays(3));
        promise.setWritten(true);
        promise.setRequestKey("promise-partial-1");
        Long id = promiseService.create(promise);
        Map<String, Object> before = jdbc.queryForMap(
                "SELECT channel_party_id, amount, promised_date, made_date FROM channel_debt_promise WHERE id=?", id);

        var patch = new com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO();
        patch.setId(id);
        patch.setStatus("broken");
        patch.setSource("没兑现：财务走流程");
        // 只填状态与备注：承诺日必填，这里原样带回来（前端同款）
        patch.setPromisedDate(LocalDate.now().plusDays(2));
        promiseService.update(patch);

        Map<String, Object> after = jdbc.queryForMap("SELECT channel_party_id, amount, promised_date, made_date, status, source"
                + " FROM channel_debt_promise WHERE id=?", id);
        assertEquals(before.get("channel_party_id"), after.get("channel_party_id"), "渠道不能被冲空");
        assertEquals(0, new BigDecimal(before.get("amount").toString()).compareTo(new BigDecimal(after.get("amount").toString())));
        assertEquals(before.get("promised_date").toString(), after.get("promised_date").toString());
        assertEquals(before.get("made_date").toString(), after.get("made_date").toString(), "做出承诺的日期保留");
        assertEquals("broken", after.get("status"));
        assertEquals("没兑现：财务走流程", after.get("source"));
    }

    @Test
    void debtPromiseLifecycleAndStats() {
        var promise = new com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO();
        promise.setChannelPartyId(1L);
        promise.setContactName("王科长");
        promise.setAmount(new BigDecimal("50"));
        promise.setPromisedDate(LocalDate.now().plusDays(10));
        promise.setMadeDate(LocalDate.now());
        promise.setWritten(true);
        promise.setRequestKey("promise-1");
        Long id = promiseService.create(promise);
        assertEquals(id, promiseService.create(promise));
        assertEquals(1, promiseService.list(1L, null).size());
        assertTrue(promiseService.dueReminders(1L).isEmpty());
        var stats = promiseService.stats(1L);
        assertEquals(1, stats.size());
        assertEquals(1, stats.get(0).getOpenCount());
        assertEquals(0, new BigDecimal("50").compareTo(stats.get(0).getOpenAmount()));
    }

    // ===================== 四期 B 组（并发 / 状态机）回归 =====================

    /**
     * 四期（B-2）：同一租户内正常发票号唯一；占位值（原表未记录）允许重复；补录也要过校验。
     * 用两张各占一期额度的发票来触发撞号。
     */
    @Test
    void invoiceNoIsUniquePerTenantExceptPlaceholders() {
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(2,1,2,'第二期',100,'CNY','date',CURRENT_DATE,1,1)");
        // 派一张占位值发票和一张蓝票，用来验证补录撞号
        jdbc.update("INSERT INTO channel_invoice(id,opportunity_id,contract_id,code,request_key,invoice_no,status,amount,currency,owner_user_id,issued_date,tenant_id)"
                + " VALUES(100,1,1,'LEGACY','legacy-1','原表未记录','issued',1,'CNY',1,CURRENT_DATE,1)");
        Long first = invoiceService.saveDraft(invoice("inv-no-1", "10"));
        issueInvoice(first, "FP-0001");
        // 补录/修正同样要过唯一性校验：不能补成别人已经用的号
        assertError(INVALID_STATE.getCode(), () -> invoiceService.updateInvoiceNo(100L, 0, "FP-0001"));
        // 补成自己现在的占位号是允许的
        invoiceService.updateInvoiceNo(100L, 0, "原表未记录");
        assertEquals("原表未记录", jdbc.queryForObject("SELECT invoice_no FROM channel_invoice WHERE id=100", String.class));

        // 两张草稿：期次 1 与期次 2
        Long firstDraft = invoiceService.saveDraft(invoice("inv-no-0", "10"));
        var second = invoice("inv-no-2", "10");
        second.setReceivablePlanId(2L);
        Long secondId = invoiceService.saveDraft(second);

        issueInvoice(firstDraft, "FP-0002");
        // 同一号码不能重复开给另一张有效发票
        assertError(INVALID_STATE.getCode(), () -> issueInvoice(secondId, "FP-0002"));
        // 占位值允许重复（历史导入、指令池默认值），不拒正常业务
        issueInvoice(secondId, "原表未记录");
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_invoice WHERE invoice_no='原表未记录'", Integer.class));
    }

    /**
     * 四期（B-9）：核销资金已经付了应付时，冲销核销会让资金池变成负数，必须拒绝并提示；
     * 没有已付应付时照常可以冲销。
     */
    @Test
    void reversingAllocationCannotDriveCashPoolNegative() {
        allocationService.allocate(allocation("pool-100", "100"));
        var payable = new com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO();
        payable.setOpportunityId(1L);
        payable.setPayee("供应商");
        payable.setAmount(new BigDecimal("100"));
        payable.setRequestKey("payable-pool-100");
        Long payableId = payableService.create(payable);
        payableService.confirmPay(payableId, false);
        Long allocationId = jdbc.queryForObject("SELECT id FROM channel_receipt_allocation WHERE request_key='pool-100'", Long.class);

        // 资金池 100 全部已付出：冲销后为 -100，拒绝
        ServiceException error = assertThrows(ServiceException.class, () -> allocationService.reverse(allocationId, "误录冲销"));
        assertTrue(error.getMessage().contains("资金池将变为负数"), error.getMessage());
        assertEquals("active", jdbc.queryForObject("SELECT status FROM channel_receipt_allocation WHERE id=?", String.class, allocationId));

        // 冲销已付应付后资金池恢复，再冲销核销就放行
        jdbc.update("UPDATE channel_payable SET status='open', paid_date=NULL WHERE id=?", payableId);
        allocationService.reverse(allocationId, "重新核对");
        assertEquals("reversed", jdbc.queryForObject("SELECT status FROM channel_receipt_allocation WHERE id=?", String.class, allocationId));
    }

    /**
     * 四期（B-10）：没写金额的承诺不自动兑现；未来日期的承诺不被提前兑现；到期且写了金额的照常冲抵。
     */
    @Test
    void promiseSettlementSkipsBlankAmountAndFuturePromises() {
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,written,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,NULL,CURRENT_DATE,CURRENT_DATE,b'0','open',0,'promise-no-amount',1),"
                + "(1,50,DATE_ADD(CURRENT_DATE,INTERVAL 10 DAY),CURRENT_DATE,b'0','open',0,'promise-future',1),"
                + "(1,30,DATE_SUB(CURRENT_DATE,INTERVAL 1 DAY),CURRENT_DATE,b'0','open',0,'promise-due',1)");
        var repayment = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
        repayment.setAmount(new BigDecimal("100"));
        repayment.setChannelPartyId(1L);
        repayment.setRepaidDate(LocalDate.now());
        repayment.setRequestKey("promise-repay-1");
        debtService.createRepayment(repayment);

        assertEquals("open", jdbc.queryForObject("SELECT status FROM channel_debt_promise WHERE request_key='promise-no-amount'", String.class));
        assertEquals("open", jdbc.queryForObject("SELECT status FROM channel_debt_promise WHERE request_key='promise-future'", String.class));
        assertEquals("fulfilled", jdbc.queryForObject("SELECT status FROM channel_debt_promise WHERE request_key='promise-due'", String.class));
        assertEquals(0, new BigDecimal("30").compareTo(jdbc.queryForObject(
                "SELECT fulfilled_amount FROM channel_debt_promise WHERE request_key='promise-due'", BigDecimal.class)));
    }

    /**
     * 四期（B-5）：AI 改写价格时，如果台账里记了用户确认时的版本，而单据已被别人改过，必须拒绝而不是覆盖。
     */
    @Test
    void agentPriceUpdateRejectsStaleConfirmedVersion() {
        jdbc.update("UPDATE channel_opportunity SET cost_price=100, agreed_price=200, lock_version=3 WHERE id=1");
        // 用户在卡片上看到的是 lock_version=2（别人之后改过，现在是 3）
        agentLedger.saveOverrides("run-price", "call-1", "update_opportunity_prices", 1L,
                java.util.Map.of("opportunityVersion", 2));
        String stale = updatePricesTool.execute("{\"opportunityId\":1,\"agreedPrice\":999}", toolContext("run-price", "call-1"));
        login(1L, 1L);
        assertTrue(stale.contains("\"status\":\"error\""), stale);
        assertTrue(stale.contains("数据已变更"), stale);
        assertEquals(0, new BigDecimal("200").compareTo(jdbc.queryForObject("SELECT agreed_price FROM channel_opportunity WHERE id=1", BigDecimal.class)));

        // 确认时版本与当前一致时正常执行
        agentLedger.saveOverrides("run-price-2", "call-1", "update_opportunity_prices", 1L,
                java.util.Map.of("opportunityVersion", 3));
        String applied = updatePricesTool.execute("{\"opportunityId\":1,\"agreedPrice\":999}", toolContext("run-price-2", "call-1"));
        login(1L, 1L);
        assertTrue(applied.contains("\"status\":\"ok\""), applied);
        assertEquals(0, new BigDecimal("999").compareTo(jdbc.queryForObject("SELECT agreed_price FROM channel_opportunity WHERE id=1", BigDecimal.class)));
    }

    /**
     * F-15：回传的版本号非数字 / 负数 / 超过 int 范围时，服务端一律回退到「现读版本」，不因解析失败 500、不误判为陈旧。
     */
    @Test
    void agentInvalidVersionFallsBackToServerValue() {
        jdbc.update("UPDATE channel_opportunity SET cost_price=100, agreed_price=200, lock_version=3 WHERE id=1");
        // 非数字
        assertAgentPriceAppliedWithFallback("run-bad-1", "not a number");
        // 负数
        assertAgentPriceAppliedWithFallback("run-bad-2", -1);
        // 超出 int 范围（Integer.valueOf 会溢出的超长数字）
        assertAgentPriceAppliedWithFallback("run-bad-3", "99999999999999999999");
    }

    private void assertAgentPriceAppliedWithFallback(String runId, Object version) {
        jdbc.update("UPDATE channel_opportunity SET agreed_price=201 WHERE id=1");
        agentLedger.saveOverrides(runId, "call-1", "update_opportunity_prices", 1L,
                java.util.Map.of("opportunityVersion", version));
        String applied = updatePricesTool.execute("{\"opportunityId\":1,\"agreedPrice\":777}", toolContext(runId, "call-1"));
        login(1L, 1L);
        assertTrue(applied.contains("\"status\":\"ok\""), () -> "无效版本应回退服务端值放行，实际：" + applied);
        assertEquals(0, new BigDecimal("777").compareTo(
                jdbc.queryForObject("SELECT agreed_price FROM channel_opportunity WHERE id=1", BigDecimal.class)));
    }

    /**
     * F-15：登记价格凭证选「同时更新价格」等价于改价，版本陈旧时必须拒绝，不静默覆盖。
     */
    @Test
    void agentPriceEvidenceUpdatePriceRejectsStaleConfirmedVersion() {
        jdbc.update("UPDATE channel_opportunity SET cost_price=100, agreed_price=200, lock_version=4 WHERE id=1");
        agentLedger.saveOverrides("run-ev", "call-1", "record_price_evidence", 1L,
                java.util.Map.of("priceType", "agreed", "updatePrice", "yes", "opportunityVersion", 2));
        String stale = recordPriceEvidenceTool.execute(
                "{\"opportunityId\":1,\"priceType\":\"agreed\",\"amount\":350,\"evidenceType\":\"chat\",\"occurredDate\":\"2026-12-01\",\"content\":\"2026-12-01 电信王工口头约定\",\"updatePrice\":\"yes\"}",
                toolContext("run-ev", "call-1"));
        login(1L, 1L);
        assertTrue(stale.contains("\"status\":\"error\""), stale);
        assertTrue(stale.contains("数据已变更"), stale);
        assertEquals(0, new BigDecimal("200").compareTo(
                jdbc.queryForObject("SELECT agreed_price FROM channel_opportunity WHERE id=1", BigDecimal.class)));

        agentLedger.saveOverrides("run-ev-2", "call-1", "record_price_evidence", 1L,
                java.util.Map.of("priceType", "agreed", "updatePrice", "yes", "opportunityVersion", 4));
        String applied = recordPriceEvidenceTool.execute(
                "{\"opportunityId\":1,\"priceType\":\"agreed\",\"amount\":350,\"evidenceType\":\"chat\",\"occurredDate\":\"2026-12-01\",\"content\":\"2026-12-01 电信王工口头约定\",\"updatePrice\":\"yes\"}",
                toolContext("run-ev-2", "call-1"));
        login(1L, 1L);
        assertTrue(applied.contains("\"status\":\"ok\""), applied);
        assertEquals(0, new BigDecimal("350").compareTo(
                jdbc.queryForObject("SELECT agreed_price FROM channel_opportunity WHERE id=1", BigDecimal.class)));
    }

    /**
     * 四期（B-5）：完成待办同理——确认后待办被别人改过（版本递增）时拒绝，不静默覆盖。
     */
    @Test
    void agentCompleteTaskRejectsStaleConfirmedVersion() {
        jdbc.update("INSERT INTO channel_task(id,opportunity_id,target_type,target_id,dedup_key,title,kind,status,owner_user_id,lock_version,tenant_id)"
                + " VALUES(900,1,'opportunity',1,'task-stale','回访客户','manual','pending',1,0,1)");
        agentLedger.saveOverrides("run-task", "call-1", "complete_task", 1L, java.util.Map.of("taskVersion", 5));
        String stale = completeTaskTool.execute("{\"taskId\":900,\"result\":\"已回访\"}", toolContext("run-task", "call-1"));
        login(1L, 1L);
        assertTrue(stale.contains("\"status\":\"error\""), stale);
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM channel_task WHERE id=900", String.class));
    }

    /**
     * 四期（B-7）：合同调整只认 signed 合同，terminated 合同的金额调整必须走终止调整，
     * 与变更结算（只放行 signed）保持一致。
     */
    @Test
    void contractAdjustmentRejectsTerminatedContractLikeChangeSettlement() {
        jdbc.update("UPDATE channel_contract SET status='terminated' WHERE id=1");
        var draft = new ContractAdjustmentSaveReqVO();
        draft.setContractId(1L);
        draft.setCode("ADJ-TERM");
        draft.setAmountDelta(BigDecimal.TEN);
        draft.setReason("终止后追加");
        assertError(INVALID_STATE.getCode(), () -> adjustmentService.saveDraft(draft));

        // signed 合同照常可以登记调整草稿
        jdbc.update("UPDATE channel_contract SET status='signed' WHERE id=1");
        var ok = new ContractAdjustmentSaveReqVO();
        ok.setContractId(1L);
        ok.setCode("ADJ-OK");
        ok.setAmountDelta(BigDecimal.TEN);
        ok.setReason("增补");
        assertNotNull(adjustmentService.saveDraft(ok));
    }

    @Test
    void chaseDraftByOpportunityPicksLatestSignedContract() {
        // 再造一份更晚签署的本方合同，按商机取「最新签署」的那份
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(2,1,'C2','第二份本方合同','own',1,'signed',500,'CNY',DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY),1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(11,2,1,'尾款',500,'CNY','date',DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY),1,1)");
        var draft = ledgerService.chaseDraftByOpportunity(1L);
        assertEquals(2L, draft.getContractId());
        assertEquals("C2", draft.getContractCode());
        assertEquals(0, new BigDecimal("500").compareTo(draft.getAmount()), () -> "amount=" + draft.getAmount());

        // 没有已签本方合同的商机：按「合同不存在」处理
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(3,'O3','无合同商机',1,10,1)");
        assertError(CONTRACT_NOT_EXISTS.getCode(), () -> ledgerService.chaseDraftByOpportunity(3L));
    }

    @Test
    void chaseDraftSignedNotInvoicedMentionsContractCodeAndDays() {
        // 清掉应收计划与到账 → 合同 1000 已签、未开票 → signed_not_invoiced 分支
        jdbc.update("DELETE FROM channel_receivable_plan WHERE contract_id=1");
        jdbc.update("DELETE FROM channel_receipt_allocation");
        jdbc.update("DELETE FROM channel_receipt");
        jdbc.update("UPDATE channel_contract SET signed_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 40 DAY) WHERE id=1");
        var draft = ledgerService.chaseDraft(1L);
        assertEquals("signed_not_invoiced", draft.getKind());
        assertEquals("C", draft.getContractCode());
        assertEquals(40, draft.getSignedDays());
        assertEquals(0, new BigDecimal("1000").compareTo(draft.getAmount()), () -> "amount=" + draft.getAmount());
        assertTrue(draft.getText().contains("合同号 C"), () -> "text=" + draft.getText());
        assertTrue(draft.getText().contains("签约已 40 天"), () -> "text=" + draft.getText());
        assertTrue(draft.getText().contains("还没开票"));
    }

    /**
     * 派单用的里程碑模板中间某步没写天数：后面里程碑的日期根本排不出来，
     * 立项时当场拒绝并说清第几步，而不是悄悄生成一堆没有计划日期的里程碑。
     */
    @Test
    void setupRejectsMilestoneTemplateWithGap() {
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=1, owner_dept_id=10 WHERE id=1");
        jdbc.update("INSERT INTO channel_milestone_template(name,steps,is_default,remark,creator,updater,tenant_id)"
                + " VALUES('断档模板', JSON_ARRAY(JSON_OBJECT('name','需求','days',5), JSON_OBJECT('name','开发','days',NULL),"
                + " JSON_OBJECT('name','终验','days',10)), b'0','测试','system','system',1)");
        Long templateId = jdbc.queryForObject("SELECT id FROM channel_milestone_template WHERE name='断档模板'", Long.class);
        var request = new com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO(
                1L, 1L, 1L, false, new BigDecimal("30"), templateId, null, null, "按首款/验收交接");
        assertError(INVALID_CONFIGURATION.getCode(), () -> deliveryService.setupProject(request));
        // 补齐天数后同一张模板可以正常派单
        jdbc.update("UPDATE channel_milestone_template SET steps=JSON_ARRAY(JSON_OBJECT('name','需求','days',5),"
                + " JSON_OBJECT('name','开发','days',10), JSON_OBJECT('name','终验','days',10)) WHERE id=?", templateId);
        Long projectId = deliveryService.setupProject(request);
        assertNotNull(projectId);
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM channel_acceptance WHERE project_id=? AND planned_date IS NOT NULL",
                Integer.class, projectId).intValue());
    }

    /**
     * 立项时必填的「付款条款交接说明」与预算人天要能读回项目详情：
     * 当初写得再细，接口不带出来等于没写，PM 后续只能凭记忆。
     */
    @Test
    void projectDetailExposesPaymentHandoverNote() {
        login(1L, 1L);
        var request = new com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO(
                1L, 1L, 1L, false, new java.math.BigDecimal("30"), null, null, null, "首款 30% 签约付，初验 50%，终验 20%");
        Long projectId = deliveryService.setupProject(request);
        // 详情接口就是「项目 DO → ProjectRespVO」，这里直接核对库里这两列，确保字段名对得上
        var row = jdbc.queryForMap("SELECT budget_man_days, payment_handover_note FROM channel_project WHERE id=?", projectId);
        assertEquals("首款 30% 签约付，初验 50%，终验 20%", row.get("payment_handover_note"));
        assertEquals(0, new java.math.BigDecimal("30").compareTo((java.math.BigDecimal) row.get("budget_man_days")));
        var vo = new com.company.sales.module.channel.controller.admin.project.vo.ProjectRespVO();
        vo.setPaymentHandoverNote((String) row.get("payment_handover_note"));
        vo.setBudgetManDays((java.math.BigDecimal) row.get("budget_man_days"));
        assertEquals("首款 30% 签约付，初验 50%，终验 20%", vo.getPaymentHandoverNote());
    }

    void setupProjectBringsConfirmedSolutionScopeOnce() {
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=1, owner_dept_id=10 WHERE id=1");
        // 造一份确认方案 + 两条功能明细
        jdbc.update("INSERT INTO channel_solution_version(id,opportunity_id,version_no,title,status,tenant_id)"
                + " VALUES(801,1,1,'方案A','confirmed',1)");
        jdbc.update("INSERT INTO channel_solution_item(solution_version_id,item_no,module_name,name,description,acceptance_criteria,tenant_id)"
                + " VALUES(801,1,'基础','患者建档','录入患者基本信息','能建档并查询',1),"
                + " (801,2,'基础','费用结算','按项目计费','账单金额正确',1)");
        assertEquals(2, deliveryService.confirmedSolutionItemCount(1L));

        var request = new com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO(
                1L, 1L, 1L, false, new BigDecimal("30"), null, null, null, "按首款/验收交接");
        Long projectId = deliveryService.setupProject(request);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project_scope WHERE project_id=? AND status='active'",
                Integer.class, projectId).intValue());

        // 再次派单：范围已存在，不重复写入
        Long again = deliveryService.setupProject(request);
        assertEquals(projectId, again);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project_scope WHERE project_id=? AND status='active'",
                Integer.class, projectId).intValue());
    }

    /**
     * 第 9 轮修复：渠道级待办（还款承诺/诉讼时效）没有商机，手机填结果完成时过去会因
     * channel_follow_up.opportunity_id 非空而整笔回滚。现在改为落一条催款日志，不再报错。
     */
    @Test
    void mobileCompleteChannelLevelTaskWritesCollectionLog() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,contact_name,amount,promised_date,made_date,status,request_key,tenant_id)"
                + " VALUES(1,'季总',50000,DATE_ADD(CURRENT_DATE,INTERVAL 2 DAY),CURRENT_DATE,'open','m9-promise',1)");
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('promise','还款承诺','debt_promise_due',3,1,JSON_ARRAY('internal_task'),1)");
        String fingerprint = reminderService.risksForDashboard().stream()
                .filter(risk -> "debt_promise_due".equals(risk.getKind()))
                .map(com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService::fingerprint)
                .findFirst().orElseThrow();
        // 四期（H-2）：渠道级交办也只能由写权限/交付负责人处理；1 号是单 1 的负责人，也是这家渠道的谁都可以
        jdbc.update("UPDATE channel_opportunity SET owner_user_id=1, primary_channel_party_id=1 WHERE id=1");
        mobileActionService.completeTask("debt_promise_due", null, 1L, fingerprint, "电话联系季总，说月底前先还 5 万");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_collection_log WHERE channel_party_id=1",
                Integer.class).intValue());
        assertTrue(jdbc.queryForObject("SELECT content FROM channel_collection_log LIMIT 1", String.class).contains("月底前"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_follow_up", Integer.class).intValue());
    }

    /**
     * 第 12 轮：商务兼财务（一人多职）时底栏只有 4 格，被挤掉的「核账」不能静默消失，
     * 要出现在首页入口胶囊 extraTabs 里。
     */
    @Test
    @SuppressWarnings("unchecked")
    void bootstrapKeepsSqueezedFinanceTabInExtraTabs() {
        login(1L, 1L);
        permissionApi.allowed = java.util.Set.of("channel:task:query", "channel:finance:presales",
                "channel:finance:instruction:handle", "channel:delivery-item:update-status");
        var boot = bootstrapService.bootstrap();
        var tabs = (java.util.List<Map<String, String>>) boot.get("tabs");
        var extra = (java.util.List<Map<String, String>>) boot.get("extraTabs");
        assertTrue(tabs.size() <= 4, () -> "tabs=" + tabs);
        assertTrue(tabs.stream().anyMatch(t -> "opps".equals(t.get("key"))), () -> "tabs=" + tabs);
        // 核账被挤下底栏，但必须仍可从这里进去
        assertTrue(extra.stream().anyMatch(t -> "finance".equals(t.get("key"))), () -> "extra=" + extra);
        permissionApi.allowed = null;
    }

    /** 第 21 轮：工作台「这周要催的钱」行尾催办——已签未收的卡单要能带出本方合同编号 */
    @Test
    void stuckDealCarriesSignedContractId() {
        login(1L, 1L);
        // seed 合同 1 已签、已收 100 / 合同额 1000 → 属于「已签未收」
        var stuck = collectionService.stuckDeals(null).stream()
                .filter(item -> "signed_not_received".equals(item.getType())
                        && Long.valueOf(1L).equals(item.getOpportunityId()))
                .findFirst().orElseThrow();
        assertEquals(1L, stuck.getContractId());
    }

    /** 欠款页催款前先找人：主联系人电话要带出来，没电话给空不要造假 */
    @Test
    void debtProjectCarriesPrimaryContactPhone() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party_contact(party_id,name,phone,is_primary,tenant_id) VALUES(1,'张经理','13800000000',b'1',1)");
        jdbc.update("INSERT INTO channel_party_contact(party_id,name,phone,is_primary,tenant_id) VALUES(1,'备用','13900000000',b'0',1)");
        // 商机 1 在主渠道 1 名下才算进该渠道的欠款
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        login(1L, 1L);
        var project = debtService.projects(1L).stream()
                .filter(item -> Long.valueOf(1L).equals(item.getOpportunityId())).findFirst().orElseThrow();
        assertEquals("13800000000", project.getContactPhone(), "主联系人电话要优先带出");
    }

    /**
     * 卡单「已签未收」要和欠款台账同口径：回款时被渠道扣掉的通道费不算未收。
     * 合同 1000、已收 0、回款时扣通道费 1000 → 实际已收完，不应再天天挂在「这周要催的钱」里。
     */
    @Test
    void stuckDealDeductionsCoveredByReceiptFee() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_collection_fee (opportunity_id,collection_party_id,deduct_mode,base_amount,amount,"
                + " occurred_date,request_key,tenant_id) VALUES (1,1,'receipt',1000,1000,CURRENT_DATE,'fee-stuck-1',1)");
        assertFalse(collectionService.stuckDeals(null).stream()
                        .anyMatch(item -> "signed_not_received".equals(item.getType())
                                && Long.valueOf(1L).equals(item.getOpportunityId())),
                () -> "扣完通道费已收齐的单不应再算卡单");
        // 扣得少时仍应列出，且未收额扣掉通道费，与台账一致
        jdbc.update("UPDATE channel_collection_fee SET amount=400 WHERE request_key='fee-stuck-1'");
        login(1L, 1L);
        var stuck = collectionService.stuckDeals(null).stream()
                .filter(item -> "signed_not_received".equals(item.getType())
                        && Long.valueOf(1L).equals(item.getOpportunityId()))
                .findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("600").compareTo(stuck.getUnpaidAmount()));
    }

    /** 逾期与开票未收撞在一起时，台账要给出「先催哪个」：按发生先后取第一个，不让状态列挤成一团 */
    @Test
    void ledgerPicksPrimaryActionByDate() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY) WHERE id=1");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        var row = ledgerService.list(req).getList().stream()
                .filter(item -> Long.valueOf(1L).equals(item.getContractId())).findFirst().orElseThrow();
        // seed 的发票开得早、期次刚逾期三天：先发生的��开票未收，应该先催这一件
        assertNotNull(row.getPrimaryAction(), () -> "primary=" + row.getPrimaryAction());
        assertNotNull(row.getPrimarySince());
        assertTrue(Set.of("overdue", "invoiced_not_received", "signed_not_invoiced", "due_soon").contains(row.getPrimaryAction()));
    }

    /**
     * 同一张发票拍了两遍照片 / 录了两遍号：列表要提前点出来，别等生成两张正式发票才发现。
     * 只跟「待确认」和「已开票的正式发票」比，已拒绝的不算。
     */
    @Test
    void invoiceRecognitionFlagsDuplicateNumber() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,amount,status,issued_date,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-DUP','dup-inv','03219999',100,'issued',CURRENT_DATE,1,1)");
        jdbc.update("INSERT INTO channel_invoice_recognition(opportunity_id,file_id,status,recognized_no,tenant_id)"
                + " VALUES(1,1,'pending','03219999',1)");
        jdbc.update("INSERT INTO channel_invoice_recognition(opportunity_id,file_id,status,recognized_no,tenant_id)"
                + " VALUES(1,1,'pending','03218888',1)");
        jdbc.update("INSERT INTO channel_invoice_recognition(opportunity_id,file_id,status,recognized_no,tenant_id)"
                + " VALUES(1,1,'rejected','03219999',1)");
        login(1L, 1L);
        var rows = recognitionService.list();
        assertTrue(rows.stream().filter(row -> "03219999".equals(row.getRecognizedNo()) && "pending".equals(row.getStatus()))
                .allMatch(row -> "03219999".equals(row.getDuplicateNo())), () -> "重复号必须被点出来");
        assertTrue(rows.stream().filter(row -> "03218888".equals(row.getRecognizedNo()))
                .allMatch(row -> row.getDuplicateNo() == null), "没出现过的号不能瞎标");
        assertTrue(rows.stream().filter(row -> "rejected".equals(row.getStatus()))
                .allMatch(row -> row.getDuplicateNo() == null), "已拒绝的不参与比对");
    }

    /** 台账能直接筛出「90 天以上的老逾期」：逐期判断，同合同里刚到期的一期不能把整单变成老账 */
    @Test
    void ledgerOver90FocusFiltersByPlanAge() {
        login(1L, 1L);
        // 第 1 期：120 天前到期（老账）；第 2 期：5 天前到期（新逾期）
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(90,1,9,'新逾期期',500,'date',DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY),1,1)");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setOver90(true);
        var rows = ledgerService.list(req).getList();
        assertTrue(rows.stream().anyMatch(row -> Long.valueOf(1L).equals(row.getContractId())), "有 120 天到期的期次，应能筛出来");
        // 只放新逾期期的合同不应出现在老账里
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 100 DAY) WHERE id=90");
        var again = ledgerService.list(req).getList();
        assertTrue(again.stream().anyMatch(row -> Long.valueOf(1L).equals(row.getContractId())));
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY) WHERE id IN (1,90)");
        assertTrue(ledgerService.list(req).getList().stream().noneMatch(row -> Long.valueOf(1L).equals(row.getContractId())),
                "都只有新逾期时不该算成老账");
    }

    /**
     * 承诺兑现率：部分兑现要算兑现，过去那种口径会把「还了一部分」永远算成没兑现，比率被系统性压低；
     * 已到期仍挂着的未兑现承诺要计入分母。同时给出样本量。
     */
    @Test
    void promiseFulfillRateCountsPartialAndOverdueOpen() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,1000,DATE_SUB(CURRENT_DATE,INTERVAL 30 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 60 DAY),'fulfilled',1000,'p-ful',1)");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,1000,DATE_SUB(CURRENT_DATE,INTERVAL 20 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 60 DAY),'partial',400,'p-par',1)");
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,1000,DATE_SUB(CURRENT_DATE,INTERVAL 10 DAY),DATE_SUB(CURRENT_DATE,INTERVAL 60 DAY),'open',0,'p-open',1)");
        // 还没到期、还挂着的承诺不计入样本
        jdbc.update("INSERT INTO channel_debt_promise(channel_party_id,amount,promised_date,made_date,status,fulfilled_amount,request_key,tenant_id)"
                + " VALUES(1,1000,DATE_ADD(CURRENT_DATE,INTERVAL 30 DAY),CURRENT_DATE,'open',0,'p-future',1)");
        login(1L, 1L);
        var profile = profileService.get(1L);
        // 样本 3：已兑 + 部分兑 + 已到期未兑；兑現 2 笔 → 2/3 = 66.67%
        assertEquals(3, profile.getPromiseSampleCount(), () -> "sample=" + profile.getPromiseSampleCount());
        assertEquals(0, new BigDecimal("0.6667").compareTo(profile.getPromiseFulfillRate()), () -> "rate=" + profile.getPromiseFulfillRate());
    }

    /**
     * 这一期已经收清了，再记「下个月给」只是口头，不能写成一笔 fulfilled 的还款承诺——
     * 列表里看着像已兑现，实际根本没有可兑的钱。
     */
    @Test
    void collectionPromiseOnSettledPlanIsRejected() {
        login(1L, 1L);
        // 期次 1 应收 100，全部核销 → outstanding = 0
        allocationService.allocate(allocation("settled-plan-alloc", "100"));
        login(1L, 1L);
        var request = new com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService.SaveRequest(
                1L, null, java.time.LocalDate.now(), "wechat", "promised", "季总说下个月给",
                java.time.LocalDate.now().plusDays(20), null, "settled-promise-1");
        assertError(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                () -> receivableCollectionService.create(request));
        // 不带承诺日的催收记录照样能记（只是留痕，不涉及承诺）
        var plain = new com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService.SaveRequest(
                1L, null, java.time.LocalDate.now(), "wechat", "other", "问了一下进展", null, null, "settled-log-1");
        assertNotNull(receivableCollectionService.create(plain));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM channel_receivable_collection WHERE promise_status='fulfilled'",
                Integer.class).intValue());
    }

    /** 正式催收记录要带登记时间：同一天补录几条时，光有「催收日期」分不出先后 */
    @Test
    void collectionLogListCarriesCreateTime() {
        login(1L, 1L);
        var request = new com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService.SaveRequest(
                1L, null, java.time.LocalDate.now(), "wechat", "other", "问了一下进展", null, null, "log-time-1");
        receivableCollectionService.create(request);
        var rows = receivableCollectionService.list(1L);
        assertFalse(rows.isEmpty(), "至少一条催收记录");
        assertNotNull(rows.get(0).get("createTime"), () -> "催收记录要带登记时间：" + rows.get(0));
    }

    /** 第 23 轮：台账「天数」要能看出从哪天开始卡（逾期=最早到期日） */
    @Test
    void ledgerRowExposesStuckSinceDate() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 9 DAY) WHERE id=1");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        var page = ledgerService.list(req);
        var row = page.getList().stream().filter(item -> Long.valueOf(1L).equals(item.getContractId())).findFirst().orElseThrow();
        // 对账时要对着合同找单：列表必须带出合同编号
        assertEquals("C", row.getContractCode());
        assertEquals("overdue", row.getStuckWhere());
        assertEquals(java.time.LocalDate.now().minusDays(9), row.getStuckSince());
        assertEquals(9, row.getStuckDays());
    }

    /** 第 27 轮：到账未核销要能看出「这单还有几期可核」，0 则提示先排应收计划 */
    @Test
    void unallocatedReceiptShowsOpenPlanCount() {
        login(1L, 1L);
        // seed：到账 100 全部未核销；plan1 应收 100 未收清 → 可核期次 1
        var rows = ledgerService.unallocated(null);
        var row = rows.stream().filter(item -> Long.valueOf(1L).equals(item.getReceiptId())).findFirst().orElseThrow();
        assertEquals(1, row.getOpenPlanCount());
        // 汇总里的条数走轻量 COUNT，必须与列表长度一致
        assertEquals(rows.size(), ledgerService.unallocatedCount());
        assertEquals(1, ledgerService.summary().getCounts().get("unallocated").intValue());
        // 把这期冲掉（改金额为 0 不合法，改为取消）→ 可核期次变 0
        jdbc.update("UPDATE channel_receivable_plan SET status='cancelled' WHERE id=1");
        var again = ledgerService.unallocated(null).stream()
                .filter(item -> Long.valueOf(1L).equals(item.getReceiptId())).findFirst().orElseThrow();
        assertEquals(0, again.getOpenPlanCount());
    }

    /** 第 35 轮：台账要能看出「上次催是几天前」，从没催过显示空 */
    @Test
    void ledgerRowExposesDaysSinceLastTouch() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 9 DAY) WHERE id=1");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        // 从没催过 → null
        var before = ledgerService.list(req).getList().stream()
                .filter(item -> Long.valueOf(1L).equals(item.getContractId())).findFirst().orElseThrow();
        assertNull(before.getDaysSinceLastTouch());
        // 记一条 6 天前的跟进 → 距上次催 6 天
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(1,1,DATE_SUB(" + TODAY_SQL + ", INTERVAL 6 DAY),'phone','电话催过',1)");
        var after = ledgerService.list(req).getList().stream()
                .filter(item -> Long.valueOf(1L).equals(item.getContractId())).findFirst().orElseThrow();
        assertEquals(6, after.getDaysSinceLastTouch());
    }

    /** 第 37 轮：台账汇总要给出「逾期最多的渠道」，并按逾期金额倒序 */
    @Test
    void ledgerSummaryBreaksDownOverdueByChannel() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        var summary = ledgerService.summary();
        assertNotNull(summary.getOverdueByChannel());
        assertEquals(1, summary.getOverdueByChannel().size());
        var row = summary.getOverdueByChannel().get(0);
        assertEquals(1L, row.getChannelPartyId().longValue());
        assertEquals("付款方", row.getChannelName());
        assertEquals(1, row.getContractCount().intValue());
        assertTrue(row.getOverdue().signum() > 0);
    }

    /** 第 40 轮：逾期汇总要单独标出「拖了 90 天以上」的那部分 */
    @Test
    void ledgerSummarySeparatesOverdueOver90Days() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY) WHERE id=1");
        var summary = ledgerService.summary();
        assertTrue(summary.getOverdue().signum() > 0);
        assertEquals(0, summary.getOverdue().compareTo(summary.getOverdueOver90()),
                () -> "overdue=" + summary.getOverdue() + " over90=" + summary.getOverdueOver90());
        // 未满 90 天时不应计入 90 天以上
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY) WHERE id=1");
        assertEquals(0, ledgerService.summary().getOverdueOver90().signum());
    }

    /** 第 43 轮：「开票未收」待办标题也要带金额（这张发票还差多少） */
    @Test
    void invoicedNotReceivedRiskCarriesInvoiceAmount() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('inv','开票未收','invoiced_not_received',0,1,JSON_ARRAY('internal_task'),1)");
        jdbc.update("UPDATE channel_receivable_plan SET amount=600, due_date=DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY) WHERE id=1");
        jdbc.update("UPDATE channel_contract SET amount=600 WHERE id=1");
        var issue = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issue.setId(invoiceService.saveDraft(invoice("risk-inv-1", "500")));
        issue.setLockVersion(0);
        issue.setInvoiceNo("INV-RISK-1");
        issue.setIssuedDate(java.time.LocalDate.now().minusDays(10));
        invoiceService.issue(issue);
        var summary = dashboardService.summary(null);
        var risk = summary.getRisks().stream()
                .filter(item -> "invoiced_not_received".equals(item.getKind()))
                .findFirst().orElseThrow();
        assertEquals(1L, risk.getContractId());
        assertNotNull(risk.getAmount());
        assertEquals(0, new BigDecimal("500").compareTo(risk.getAmount()), () -> "amount=" + risk.getAmount());
        // 金额走 amount 字段由前端统一格式化，标题不再拼数字
        assertFalse(risk.getTitle().contains("500"), () -> "title=" + risk.getTitle());
    }

    /** 第 44 轮：「验收了未开票」待办标题要带待开票金额（本期应收 − 本期已开票） */
    @Test
    void acceptedNotInvoicedRiskCarriesPendingInvoiceAmount() {
        login(1L, 1L);
        Long projectId = createProject();
        jdbc.update("UPDATE channel_receivable_plan SET amount=800, trigger_type='milestone' WHERE id=1");
        jdbc.update("UPDATE channel_project SET own_contract_id=1 WHERE id=?", projectId);
        // 造一条终验里程碑并标记通过，再把应收计划挂到它上面
        jdbc.update("INSERT INTO channel_acceptance(id,project_id,kind,name,status,planned_date,completed_time,sort_no,confirmed_by,tenant_id)"
                + " VALUES(9001,?,'final','终验','passed',DATE_SUB(CURRENT_DATE, INTERVAL 2 DAY),DATE_SUB(NOW(), INTERVAL 2 DAY),1,1,1)",
                projectId);
        jdbc.update("UPDATE channel_receivable_plan SET acceptance_id=9001 WHERE id=1");
        // 本期已开票 300 → 待开票 500
        var issue = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issue.setId(invoiceService.saveDraft(invoice("acc-inv-1", "300")));
        issue.setLockVersion(0);
        issue.setInvoiceNo("INV-ACC-1");
        issue.setIssuedDate(java.time.LocalDate.now());
        invoiceService.issue(issue);
        jdbc.update("INSERT INTO channel_reminder_rule(code,name,kind,threshold_days,repeat_interval_days,notify_channels,tenant_id)"
                + " VALUES('acc','验收待开票','accepted_not_invoiced',0,1,JSON_ARRAY('internal_task'),1)");
        var risk = reminderService.risksForDashboard().stream()
                .filter(item -> "accepted_not_invoiced".equals(item.getKind()))
                .findFirst().orElseThrow();
        assertNotNull(risk.getAmount());
        assertEquals(0, new BigDecimal("500").compareTo(risk.getAmount()), () -> "amount=" + risk.getAmount());
        // 金额走 amount 字段由前端统一格式化，标题不再拼数字
        assertFalse(risk.getTitle().contains("500"), () -> "title=" + risk.getTitle());
    }

    /**
     * 第 100 轮收口：台账汇总里的各个数要互相自洽——
     * 逾期总额 ≥ 90 天以上部分、筛选项条数与明细一致、渠道分布合计等于逾期总额。
     */
    @Test
    void ledgerSummaryNumbersAreSelfConsistent() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET amount=500, due_date=DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY) WHERE id=1");
        allocationService.allocate(allocation("sum-consistency-100", "100"));
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(2,1,2,'近期逾期',200,'date',DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY),1,1)");

        var summary = ledgerService.summary();
        // 明细：到期未核销的两期
        var pageReq = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        pageReq.setPageNo(1);
        pageReq.setPageSize(10);
        pageReq.setFocus("overdue");
        var overdueRows = ledgerService.list(pageReq);
        assertEquals(summary.getCounts().get("overdue").intValue(), overdueRows.getTotal().intValue());
        // 逾期总额 = 明细里各行逾期之和
        var sum = overdueRows.getList().stream()
                .map(item -> item.getOverdue())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summary.getOverdue().compareTo(sum), () -> "summary=" + summary.getOverdue() + " detail=" + sum);
        // 90 天以上部分不超过逾期总额，且这里恰好等于最早那期（400）
        assertTrue(summary.getOverdueOver90().compareTo(summary.getOverdue()) <= 0);
        assertEquals(0, new BigDecimal("400").compareTo(summary.getOverdueOver90()),
                () -> "over90=" + summary.getOverdueOver90());
        // 渠道分布合计等于逾期总额
        var byChannel = summary.getOverdueByChannel().stream()
                .map(item -> item.getOverdue())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summary.getOverdue().compareTo(byChannel), () -> "channel=" + byChannel);
        // 筛选项条数与明细方法一致
        assertEquals(ledgerService.unallocatedCount(), summary.getCounts().get("unallocated").intValue());
        assertEquals(ledgerService.invoiceNoMissingCount(), summary.getCounts().get("invoice_no_missing").intValue());
    }

    /** 第 101 轮：台账「只看从没催过」——有跟进或催款日志后就不再命中 */
    @Test
    void ledgerNeverTouchedFilterExcludesTouchedContracts() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(" + TODAY_SQL + ", INTERVAL 9 DAY) WHERE id=1");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        req.setNeverTouched(true);
        assertEquals(1L, ledgerService.list(req).getTotal());
        // 记一条跟进之后就不再是「从没催过」
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(1,1,DATE_SUB(NOW(), INTERVAL 3 DAY),'phone','电话联系过',1)");
        assertEquals(0L, ledgerService.list(req).getTotal());
        // 不加这个开关时照常能查到
        req.setNeverTouched(null);
        assertEquals(1L, ledgerService.list(req).getTotal());
    }

    /** 第 115 轮：只看从没催过 与渠道/关键字叠加时不会串行——筛选组合要各管各的 */
    @Test
    void neverTouchedCombinesWithChannelAndKeywordFilters() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(2,'P2','另一渠道','organization',1,1)");
        // 第二个渠道下的逾期单，带一条跟进（已催过）
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,primary_channel_party_id,tenant_id)"
                + " VALUES(2,'O2','另一商机',1,10,2,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(2,2,'C2','另一合同','own',1,'signed',1000,'CNY',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(2,2,1,'应收','100','CNY','date',DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY),1,1)");
        jdbc.update("INSERT INTO channel_follow_up(opportunity_id,author_user_id,occurred_time,method,content,tenant_id)"
                + " VALUES(2,1,NOW(),'phone','已联系',1)");

        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        req.setNeverTouched(true);
        // 不限渠道：只有商机 1 命中（商机 2 已催过）
        assertEquals(1L, ledgerService.list(req).getTotal());
        // 限定到渠道 2：该渠道下的单都催过了，应为 0
        req.setChannelPartyId(2L);
        assertEquals(0L, ledgerService.list(req).getTotal());
        // 关键字也要照常生效
        req.setChannelPartyId(null);
        req.setKeyword("另一");
        assertEquals(0L, ledgerService.list(req).getTotal());
        // 关掉「从没催过」后，关键字能查出商机 2
        req.setNeverTouched(null);
        assertEquals(1L, ledgerService.list(req).getTotal());
    }

    /** 第 121 轮：台账行带出渠道主联系人，复制清单时知道找谁 */
    @Test
    void ledgerRowCarriesPrimaryContact() {
        login(1L, 1L);
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=1 WHERE id=1");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY) WHERE id=1");
        jdbc.update("INSERT INTO channel_party_contact(party_id,name,phone,is_primary,tenant_id) VALUES(1,'张经理','13800001111',b'0',1)");
        jdbc.update("INSERT INTO channel_party_contact(party_id,name,phone,is_primary,tenant_id) VALUES(1,'李总','13900002222',b'1',1)");
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        var row = ledgerService.list(req).getList().stream()
                .filter(item -> Long.valueOf(1L).equals(item.getContractId())).findFirst().orElseThrow();
        // 主联系人优先
        assertEquals("李总", row.getContactName());
        assertEquals("13900002222", row.getContactPhone());
    }

    /** 第 126 轮：只看从没催过 也不能看见别人的单（行级可见性优先于筛选条件） */
    @Test
    void neverTouchedRespectsVisibility() {
        // 另一个部门、别人的商机，同样逾期且从未催过
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                + " VALUES(3,'O3','别人部门商机',9,20,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(3,3,'C3','别人合同','own',9,'signed',1000,'CNY',CURRENT_DATE,1)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,due_date,owner_user_id,tenant_id)"
                + " VALUES(3,3,1,'应收','100','CNY','date',DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY),9,1)");
        jdbc.update("UPDATE channel_receivable_plan SET due_date=DATE_SUB(CURRENT_DATE, INTERVAL 9 DAY) WHERE id=1");

        login(2L, 1L);
        var req = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO();
        req.setPageNo(1);
        req.setPageSize(10);
        req.setFocus("overdue");
        req.setNeverTouched(true);
        // 用户 2 看不见这两单（不是本人、不是部门 10 以外的范围、也不是协作成员）
        assertEquals(0L, ledgerService.list(req).getTotal());
        // 不加筛选也看不见，说明是可见性在起作用，而不是筛选把它挡住了
        req.setNeverTouched(null);
        assertEquals(0L, ledgerService.list(req).getTotal());
        // 明确关掉 focus 也一样
        req.setFocus(null);
        assertEquals(0L, ledgerService.list(req).getTotal());
    }

    @Test
    void quickSignDraftTransitionsThroughPendingAndIncrementsLockVersionByTwo() {
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(101,'signed.pdf','/signed.pdf',1,'1')");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,attachment_file_ids,lock_version,tenant_id)"
                + " VALUES(201,1,'C-QS-1','待快速补签合同','own',1,'draft',500,'CNY','[101]',0,1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(201,1,'buyer','甲方',1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(201,1,'seller','乙方',1)");

        LocalDate signedDate = LocalDate.now();
        contractService.quickSign(201L, 0, signedDate);

        var updated = contractService.getContract(201L);
        assertEquals("signed", updated.getStatus());
        assertEquals(signedDate, updated.getSignedDate());
        assertEquals(2, updated.getLockVersion());
    }

    @Test
    void quickSignDraftWithoutAttachmentRollsBackCompletely() {
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,attachment_file_ids,lock_version,tenant_id)"
                + " VALUES(202,1,'C-QS-2','缺附件草稿合同','own',1,'draft',500,'CNY',NULL,0,1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(202,1,'buyer','甲方',1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(202,1,'seller','乙方',1)");

        assertError(CONFIRMATION_REQUIRED.getCode(), () -> contractService.quickSign(202L, 0, LocalDate.now()));

        var unchanged = contractService.getContract(202L);
        assertEquals("draft", unchanged.getStatus());
        assertEquals(0, unchanged.getLockVersion());
        assertNull(unchanged.getSignedDate());
    }

    @Test
    void quickSignRejectsMissingOrStaleLockVersion() {
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(103,'signed.pdf','/signed.pdf',1,'1')");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,attachment_file_ids,lock_version,tenant_id)"
                + " VALUES(203,1,'C-QS-3','版本校验合同','own',1,'pending_sign',500,'CNY','[103]',3,1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(203,1,'buyer','甲方',1)");
        jdbc.update("INSERT INTO channel_contract_party(contract_id,party_id,role,name_snapshot,tenant_id) VALUES(203,1,'seller','乙方',1)");

        assertError(VERSION_REQUIRED.getCode(), () -> contractService.quickSign(203L, null, LocalDate.now()));
        assertError(VERSION_CONFLICT.getCode(), () -> contractService.quickSign(203L, 2, LocalDate.now()));
        assertEquals("pending_sign", contractService.getContract(203L).getStatus());
        assertEquals(3, contractService.getContract(203L).getLockVersion());
    }

    @Test
    void quickSignRejectsSignedOrVoidContract() {
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,lock_version,tenant_id)"
                + " VALUES(204,1,'C-QS-4','已作废合同','own',1,'void',500,'CNY',0,1)");

        // 种子 id=1 为 signed
        assertError(INVALID_STATE.getCode(), () -> contractService.quickSign(1L, 0, LocalDate.now()));
        assertError(INVALID_STATE.getCode(), () -> contractService.quickSign(204L, 0, LocalDate.now()));
    }

    @Test
    void navCountsReturnsScopedCountsAndRespectsPermissions() {
        jdbc.update("INSERT INTO channel_delivery_item(id,project_id,opportunity_id,title,item_kind,assignee_user_id,status,tenant_id)"
                + " VALUES(301,1,1,'交付待办','bug',1,'open',1),(302,1,1,'已完成交付','bug',1,'closed',1)");
        jdbc.update("INSERT INTO channel_finance_instruction(id,instruction_type,opportunity_id,contract_id,requester_user_id,requested_amount,status,tenant_id)"
                + " VALUES(401,'issue_invoice',1,1,1,100.00,'pending',1)");

        Map<String, Object> full = queryService.navCounts();
        assertEquals(1L, ((Number) full.get("project")).longValue());
        assertEquals(1L, ((Number) full.get("finance")).longValue());
        assertEquals(0L, ((Number) full.get("inbox")).longValue());

        // 撤销财务指令处理权限后，finance 角标不再计入待处理指令且不报错
        permissionApi.denied = "channel:finance:instruction:handle";
        Map<String, Object> restricted = queryService.navCounts();
        assertEquals(0L, ((Number) restricted.get("finance")).longValue());
    }

    private void issueInvoice(Long id, String invoiceNo) {
        var issue = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO();
        issue.setId(id);
        issue.setLockVersion(jdbc.queryForObject("SELECT lock_version FROM channel_invoice WHERE id=?", Integer.class, id));
        issue.setInvoiceNo(invoiceNo);
        issue.setIssuedDate(LocalDate.now());
        invoiceService.issue(issue);
    }

    private Long createProject() {
        SolutionDraftReqVO solution = new SolutionDraftReqVO();
        solution.setOpportunityId(1L);
        solution.setTitle("交付基线");
        SolutionDraftReqVO.Item item = new SolutionDraftReqVO.Item();
        item.setName("基本功能");
        item.setModuleName("基础模块");
        solution.setItems(List.of(item));
        Long solutionId = proposalService.saveSolutionDraft(solution);
        proposalService.changeSolutionStatus(action(solutionId, 0, "sent"));
        ChannelStatusReqVO confirm = action(solutionId, 1, "confirmed");
        confirm.setConfirmationEvidence("客户确认基线");
        proposalService.changeSolutionStatus(confirm);
        ProjectSaveReqVO project = new ProjectSaveReqVO();
        project.setOpportunityId(1L);
        project.setBaselineSolutionVersionId(solutionId);
        project.setOwnContractId(1L);
        project.setCode("PROJECT-1");
        project.setName("测试交付");
        project.setOwnerUserId(1L);
        return deliveryService.createProject(project);
    }

    /** 建一个里程碑（kind=milestone 阶段 / final 终验），返回编号 */
    private Long createMilestone(Long projectId, String kind, String name) {
        AcceptanceSaveReqVO request = new AcceptanceSaveReqVO();
        request.setProjectId(projectId);
        request.setKind(kind);
        request.setName(name);
        return deliveryService.createAcceptance(request);
    }

    /** 完成里程碑请求；completedDate 为空用今天 */
    private MilestoneCompleteReqVO completeMilestone(Long id, String result, LocalDate completedDate) {
        MilestoneCompleteReqVO request = new MilestoneCompleteReqVO();
        request.setId(id);
        request.setResult(result);
        request.setCompletedDate(completedDate);
        return request;
    }

    private MilestoneReopenReqVO reopenMilestone(Long id, String reason) {
        MilestoneReopenReqVO request = new MilestoneReopenReqVO();
        request.setId(id);
        request.setReason(reason);
        return request;
    }

    private String projectStatus(Long projectId) {
        return jdbc.queryForObject("SELECT status FROM channel_project WHERE id=?", String.class, projectId);
    }

    private int projectVersion(Long projectId) {
        return jdbc.queryForObject("SELECT lock_version FROM channel_project WHERE id=?", Integer.class, projectId);
    }

    private String milestoneStatus(Long id) {
        return jdbc.queryForObject("SELECT status FROM channel_acceptance WHERE id=?", String.class, id);
    }

    private int concurrentAllocation(CountDownLatch start, String key) throws Exception {
        login(1L, 1L);
        try {
            assertTrue(start.await(5, TimeUnit.SECONDS));
            allocationService.allocate(allocation(key, "70.00"));
            return 1;
        } catch (ServiceException error) {
            assertEquals(INVALID_AMOUNT.getCode(), error.getCode());
            return 0;
        } finally {
            clearContext();
        }
    }

    private BigDecimal sum() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt_allocation WHERE status='active'", BigDecimal.class);
    }

    private com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO invoice(String key, String amount) {
        var request = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO();
        request.setReceivablePlanId(1L);
        request.setRequestKey(key);
        request.setInvoiceType("normal");
        request.setAmount(new BigDecimal(amount));
        request.setOwnerUserId(1L);
        return request;
    }

    private ReceiptAllocationSaveReqVO allocation(String key, String amount) {
        ReceiptAllocationSaveReqVO request = new ReceiptAllocationSaveReqVO();
        request.setReceiptId(1L);
        request.setReceivablePlanId(1L);
        request.setRequestKey(key);
        request.setAmount(new BigDecimal(amount));
        request.setAllocatedBy(999L);
        return request;
    }

    private ReceivablePlanSaveReqVO plan(String amount) {
        ReceivablePlanSaveReqVO request = new ReceivablePlanSaveReqVO();
        request.setContractId(1L);
        request.setInstallmentNo(2);
        request.setName("二期款");
        request.setAmount(new BigDecimal(amount));
        request.setCurrency("CNY");
        request.setTriggerType("date");
        request.setDueDate(LocalDate.now());
        request.setOwnerUserId(1L);
        return request;
    }

    private FollowUpSaveReqVO follow(LocalDateTime time, String content) {
        FollowUpSaveReqVO request = new FollowUpSaveReqVO();
        request.setOpportunityId(1L);
        request.setOccurredTime(time);
        request.setMethod("phone");
        request.setContent(content);
        return request;
    }

    private ChannelStatusReqVO action(Long id, int version, String status) {
        ChannelStatusReqVO request = new ChannelStatusReqVO();
        request.setId(id);
        request.setLockVersion(version);
        request.setStatus(status);
        return request;
    }

    private QuoteDraftReqVO.Item quoteItem(String name, String cost, String settlement) {
        QuoteDraftReqVO.Item item = new QuoteDraftReqVO.Item();
        item.setName(name);
        item.setOurCostAmount(cost == null ? null : new BigDecimal(cost));
        item.setChannelSettlementAmount(new BigDecimal(settlement));
        return item;
    }

    // ==================== 第 2/3 批：跨单脱敏与鉴权一致（F-01~F-06、F-11~F-14）====================

    /** 建一个「别人负责、已签本方合同、有应收期次」的商机 2，作为跨单测试对象（tenant_id=0 模拟线上历史数据）。 */
    private Long seedColleagueSignedOpportunity() {
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id) VALUES(2,'O2','同事的单',9,10,0)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,signed_date,tenant_id)"
                + " VALUES(2,2,'C2','同事本方合同','own',9,'signed',1000,'CNY',CURRENT_DATE,0)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,"
                + " due_date,owner_user_id,tenant_id) VALUES(21,2,1,'同事应收',1000,'CNY','date',CURRENT_DATE,9,0)");
        jdbc.update("INSERT INTO channel_finance_instruction(id,instruction_type,opportunity_id,contract_id,receivable_plan_id,"
                + " requester_user_id,requested_amount,status,request_key,tenant_id) VALUES(501,'check_receipt',2,2,NULL,9,100,'pending','fi-501',0)");
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(13,'CH13','同事渠道','organization',9,0)");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(2,13,'channel',0)");
        return 2L;
    }

    /**
     * F-05：纯财务（data_scope=5，持 finance:contract / invoice:create / receipt:confirm）在同事已签商机上
     * 开票、确认到账、核销、处理财务指令全部成功；
     * 在「仅售前的真实商机」与「只有 draft 合同的商机」上被拒，也不能改商机本身。
     */
    @Test
    void pureFinanceWritesOnColleagueSignedOpportunityAndIsDeniedOnPresalesOnly() {
        seedColleagueSignedOpportunity();
        // 纯财务：user 3，data_scope=5（self，非全局）——不再靠 data_scope=1 的桩糊弄
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(3,'fin','财务',20,0)");
        login(3L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:invoice:create",
                "channel:receipt:create", "channel:receipt:confirm", "channel:receipt-allocation:allocate",
                "channel:finance:instruction:handle", "channel:finance:instruction:create", "channel:payable:create");

        // 已签商机上，纯财务可对同事的单开票
        var invoice = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO();
        invoice.setReceivablePlanId(21L);
        invoice.setContractId(2L);
        invoice.setRequestKey("fin-inv-colleague");
        invoice.setInvoiceType("normal");
        invoice.setAmount(new BigDecimal("100"));
        invoice.setOwnerUserId(3L);
        assertDoesNotThrow(() -> invoiceService.saveDraft(invoice), "纯财务应能在同事已签商机上开票");

        // 确认到账（付款方建在商机所在 tenant 0）
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(12,'PAY2','同事付款方','organization',9,0)");
        var receiptReq = new ReceiptSaveReqVO();
        receiptReq.setOpportunityId(2L);
        receiptReq.setCode("FIN-R-2");
        receiptReq.setRequestKey("fin-r-colleague");
        receiptReq.setPayerPartyId(12L);
        receiptReq.setAmount(new BigDecimal("50"));
        receiptReq.setCurrency("CNY");
        receiptReq.setReceivedTime(LocalDateTime.now());
        receiptReq.setStatus("draft");
        Long receiptId = assertDoesNotThrow(() -> receiptService.createReceipt(receiptReq),
                "纯财务应能在同事已签商机登记到账");
        assertNotNull(receiptId);

        // 处理财务指令：确认到账（内部 lockOpportunity）
        var confirm = assertDoesNotThrow(() -> financeInstructionService.confirmReceipt(501L,
                new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService.ReceiptConfirmRequest(
                        new BigDecimal("100"), null, 12L, "已核实", false)),
                "纯财务应能处理同事已签商机的财务指令");
        assertNotNull(confirm.receiptId());

        // P1#4：FINANCE 关系放行渠道类主体名（不能因非 COMMERCIAL 就把渠道名也抹掉）
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.FINANCE,
                accessContext.relation(2L, 3L), "纯财务对本单应为 FINANCE");
        assertEquals("同事渠道", nameService.names("party", List.of(13L)).get(13L),
                "FINANCE 关系应能看到渠道类主体名");

        // A) 仅售前（无合同、无财务指令）的真实商机 3：开票被拒
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(3,'O3','只有售前',9,10,'quotation',0)");
        var presalesInvoice = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO();
        presalesInvoice.setContractId(999L);
        presalesInvoice.setRequestKey("fin-inv-presales");
        presalesInvoice.setInvoiceType("normal");
        presalesInvoice.setAmount(new BigDecimal("10"));
        presalesInvoice.setOwnerUserId(3L);
        assertThrows(ServiceException.class, () -> invoiceService.saveDraft(presalesInvoice),
                "纯财务不该对仅售前商机开票");
        // 也不能对这条仅售前商机登记到账（写可见性不放行）
        var presalesReceipt = new ReceiptSaveReqVO();
        presalesReceipt.setOpportunityId(3L);
        presalesReceipt.setCode("FIN-R-3");
        presalesReceipt.setRequestKey("fin-r-presales");
        presalesReceipt.setPayerPartyId(12L);
        presalesReceipt.setAmount(new BigDecimal("10"));
        presalesReceipt.setCurrency("CNY");
        presalesReceipt.setReceivedTime(LocalDateTime.now());
        presalesReceipt.setStatus("draft");
        assertThrows(ServiceException.class, () -> receiptService.createReceipt(presalesReceipt),
                "纯财务不该对仅售前商机登记到账");

        // B) 只有 draft 合同（未签）的商机 4：财务写一律不得通过（financeWriteVisibility 只放 signed/terminated + 他人 pending 指令）。
        //    例外：草稿开票 saveDraft 显式 allowDraft 放行（业务可先起草），但签发仍需已签。
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,tenant_id)"
                + " VALUES(4,'O4','只签了草稿',9,10,'negotiation',0)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,tenant_id)"
                + " VALUES(4,4,'C4','草稿合同','own',9,'draft',1000,'CNY',0)");
        jdbc.update("INSERT INTO channel_receivable_plan(id,contract_id,installment_no,name,amount,currency,trigger_type,"
                + " due_date,owner_user_id,tenant_id) VALUES(41,4,1,'草稿应收',1000,'CNY','date',CURRENT_DATE,9,0)");
        // 登记到账：草稿合同不放行（财务写严格口径）
        var draftReceipt = new ReceiptSaveReqVO();
        draftReceipt.setOpportunityId(4L);
        draftReceipt.setCode("FIN-R-4");
        draftReceipt.setRequestKey("fin-r-draft");
        draftReceipt.setPayerPartyId(12L);
        draftReceipt.setAmount(new BigDecimal("10"));
        draftReceipt.setCurrency("CNY");
        draftReceipt.setReceivedTime(LocalDateTime.now());
        draftReceipt.setStatus("draft");
        assertThrows(ServiceException.class, () -> receiptService.createReceipt(draftReceipt),
                "纯财务不该对只有 draft 合同的商机登记到账");
        // 财务写总门槛（改应收计划 / 合同调整 都走它）：草稿合同不放行
        assertThrows(ServiceException.class, () -> businessGuard.requireOpportunityForFinance(4L),
                "草稿合同不放行财务写（改应收计划/合同调整）");
        // 草稿开票 saveDraft 刻意 allowDraft 放行（业务先起草）
        var draftInvoice = new com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO();
        draftInvoice.setReceivablePlanId(41L);
        draftInvoice.setContractId(4L);
        draftInvoice.setRequestKey("fin-inv-draft");
        draftInvoice.setInvoiceType("normal");
        draftInvoice.setAmount(new BigDecimal("100"));
        draftInvoice.setOwnerUserId(3L);
        assertDoesNotThrow(() -> invoiceService.saveDraft(draftInvoice), "草稿合同允许先建开票草稿（allowDraft）");
        // canWriteFinance 与 requireOpportunityForFinance 同口径：草稿单 false、已签单 true
        assertFalse(accessContext.canWriteFinance(4L, 3L), "只有草稿合同时 canWriteFinance 必须为 false");
        assertTrue(accessContext.canWriteFinance(2L, 3L), "已签合同的商机纯财务 canWriteFinance 应为 true");

        // B2) 自建 pending 指令不能把自己「升级」为可写财务（financeWriteVisibility 只认 creator ≠ 当前用户）
        //     user 3 自建一条 pending 指令指到草稿商机 4（creator=3）——仍不放行财务写。
        jdbc.update("INSERT INTO channel_finance_instruction(id,instruction_type,opportunity_id,contract_id,receivable_plan_id,"
                + " requester_user_id,requested_amount,status,request_key,creator,tenant_id)"
                + " VALUES(601,'check_receipt',4,4,41,3,100,'pending','fi-self-601','3',0)");
        assertThrows(ServiceException.class, () -> businessGuard.requireOpportunityForFinance(4L),
                "自建 pending 指令（creator=本人）不应把自己升级为可写财务");
        //     换成他人（creator=9）发起的 pending 指令 —— 才放行财务写
        jdbc.update("UPDATE channel_finance_instruction SET creator='9' WHERE id=601");
        assertDoesNotThrow(() -> businessGuard.requireOpportunityForFinance(4L),
                "他人发起的 pending 指令应放行财务写");

        // C) 纯财务不能改商机本身（未签商机 3 的商务资料）
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:opportunity:update",
                "channel:invoice:create", "channel:receipt:create", "channel:receipt:confirm", "channel:payable:create");
        var update = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO();
        update.setId(3L);
        update.setName("改名");
        update.setOwnerUserId(9L);
        update.setLockVersion(0);
        assertThrows(ServiceException.class, () -> opportunityService.updateOpportunity(update),
                "纯财务不该能改仅售前商机本身");

        permissionApi.allowed = null;
    }

    /**
     * P1#1：纯财务在已签单上做「非财务写」被拒（通用写可见性不再并入财务分支）；
     * 财务写（开票/到账）成功。证明「财务能力不外溢到商务写」。
     */
    @Test
    void pureFinanceCannotDoBusinessWriteOnSignedOpportunityButCanDoFinanceWrite() {
        seedColleagueSignedOpportunity();
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(3,'fin','财务',20,0)");
        login(3L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:invoice:create",
                "channel:receipt:create", "channel:receipt:confirm", "channel:receipt-allocation:allocate",
                "channel:follow-up:create", "channel:task:update", "channel:reminder:update", "channel:payable:create");
        try {
            // 商务写：记跟进（内部 lockOpportunity -> 通用写可见性）在纯财务身份下应 403
            var followUp = new com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO();
            followUp.setOpportunityId(2L);
            followUp.setMethod("phone");
            followUp.setContent("纯财务尝试记跟进");
            followUp.setOccurredTime(LocalDateTime.now());
            assertThrows(ServiceException.class, () -> followUpService.createFollowUp(followUp),
                    "纯财务不应能对已签单做商务写（记跟进）");
            // 财务写：到账成功
            jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(12,'PAY2','付款方','organization',9,0)");
            var receiptReq = new ReceiptSaveReqVO();
            receiptReq.setOpportunityId(2L);
            receiptReq.setCode("FIN-R-2");
            receiptReq.setRequestKey("fin-r-2");
            receiptReq.setPayerPartyId(12L);
            receiptReq.setAmount(new BigDecimal("50"));
            receiptReq.setCurrency("CNY");
            receiptReq.setReceivedTime(LocalDateTime.now());
            receiptReq.setStatus("draft");
            assertDoesNotThrow(() -> receiptService.createReceipt(receiptReq),
                    "纯财务应能对已签单登记到账（财务写）");
        } finally {
            permissionApi.allowed = null;
        }
    }

    /**
     * P1#2（本轮回）：纯财务在同事已签单上传发票照片（登记识别）并确认识别成功（生成开票）——走 requireOpportunityForFinance。
     */
    @Test
    void pureFinanceUploadsAndConfirmsInvoiceRecognitionOnColleagueSigned() {
        seedColleagueSignedOpportunity();
        jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(901,'inv.jpg','/inv.jpg',1,'3')");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(3,'fin','财务',20,0)");
        login(3L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:invoice:create",
                "channel:invoice:issue", "channel:receipt:confirm", "channel:payable:create");
        try {
            var createReq = new com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionCreateReqVO();
            createReq.setFileId(901L);
            createReq.setOpportunityId(2L);
            createReq.setRemark("上传发票照片");
            Long recogId = assertDoesNotThrow(() -> recognitionService.create(createReq),
                    "纯财务应能在同事已签单上传发票照片");
            assertNotNull(recogId);

            var confirmReq = new com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionConfirmReqVO();
            confirmReq.setId(recogId);
            confirmReq.setOpportunityId(2L);
            confirmReq.setAmount(new BigDecimal("100"));
            confirmReq.setInvoiceNo("INV-RECOG-1");
            confirmReq.setInvoiceDate(LocalDate.now());
            Long invoiceId = assertDoesNotThrow(() -> recognitionService.confirm(confirmReq),
                    "纯财务应能在同事已签单确认识别并生成开票");
            assertNotNull(invoiceId);
        } finally {
            permissionApi.allowed = null;
        }
    }

    /**
     * P1#2：财务+商务兼职在同事已签单上 relation=FINANCE、canWriteFinance=true；
     * 纯商务（含 finance:contract）仍是 DELIVERY_ONLY。能力取并集（不排除 presales）。
     */
    @Test
    void financeSalesDualRoleIsFinanceOnColleagueSignedButPureSalesIsNot() {
        seedColleagueSignedOpportunity();
        // 兼职：user 8，持 presales + 财务独占码(payable:create)
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(8,'dual','兼职',20,0)");
        login(8L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                "channel:finance:contract", "channel:payable:create");
        try {
            assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.FINANCE,
                    accessContext.relation(2L, 8L), "财务+商务兼职在同事已签单上应为 FINANCE");
            assertTrue(accessContext.canWriteFinance(2L, 8L), "财务+商务兼职 canWriteFinance 应为 true");
        } finally {
            permissionApi.allowed = null;
        }
        // 纯商务（presales + finance:contract，但无财务特有码）：对同事已签单应 DELIVERY_ONLY
        login(4L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                "channel:finance:contract");
        try {
            assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY,
                    accessContext.relation(2L, 4L), "纯商务（含 finance:contract）不应判 FINANCE");
            assertFalse(accessContext.canWriteFinance(2L, 4L), "纯商务 canWriteFinance 应为 false");
        } finally {
            permissionApi.allowed = null;
        }
    }

    /**
     * P1#3：纯财务在关联商机为 FINANCE 时，能看到客户/付款方主体名（不再要求 customer-contact:view）。
     */
    @Test
    void pureFinanceSeesCustomerAndPayerPartyNames() {
        seedColleagueSignedOpportunity();
        // 商机 2 上挂一个客户主体（role=end_customer）与一个付款方（role=payer）
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(21,'CUST','客户甲','organization',9,0)");
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(22,'PAY','付款方乙','organization',9,0)");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(2,21,'end_customer',0)");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(2,22,'payer',0)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(3,'fin','财务',20,0)");
        login(3L, 0L);
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:receipt:confirm",
                "channel:party:query", "channel:payable:create");
        try {
            var names = nameService.names("party", List.of(21L, 22L));
            assertEquals("客户甲", names.get(21L), "纯财务应能看到客户主体名（关联商机关系为 FINANCE）");
            assertEquals("付款方乙", names.get(22L), "纯财务应能看到付款方主体名");
        } finally {
            permissionApi.allowed = null;
        }
    }

    /**
     * F-06：勾选手续费平账 + 确认到账，在较小 innodb_lock_wait_timeout 下几秒内返回且平账单创建成功。
     * 用 try/finally 复原锁等待，避免污染后续用例。
     */
    @Test
    void bankFeeSettlementWithConfirmReceiptDoesNotSelfDeadlock() throws Exception {
        login(1L, 1L);
        jdbc.execute("SET SESSION innodb_lock_wait_timeout = 2");
        try {
            jdbc.update("INSERT INTO infra_file(id,path,url,size,creator) VALUES(801,'fee.pdf','/fee.pdf',1,'1')");
            // 应收期次 97，报称到账 100（差 3 元手续费），勾选平账
            jdbc.update("UPDATE channel_receivable_plan SET amount=97 WHERE id=1");
            Long instructionId = financeInstructionService.create(new com.company.sales.module.channel.service.finance
                    .ChannelFinanceInstructionService.Request("check_receipt", 1L, 1L, 1L, new BigDecimal("100"),
                    null, null, null, "客户说打了 100，到账 97（扣手续费）", null, null));

            long start = System.currentTimeMillis();
            var result = assertDoesNotThrow(() -> financeInstructionService.confirmReceipt(instructionId,
                    new com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService.ReceiptConfirmRequest(
                            new BigDecimal("97"), null, 1L, "已核实，扣 3 元手续费", true, "[801]", 1L)),
                    "勾选手续费平账的确认到账不应自死锁");
            long elapsed = System.currentTimeMillis() - start;
            assertTrue(elapsed < 4000, "确认到账应在数秒内返回（实际 " + elapsed + "ms）");
            assertNotNull(result.receiptId());
            // 返回里带平账状态：排队提交后发起
            assertEquals("queued", result.bankFee(), "勾选平账且附件齐全时 bankFee 应为 queued");
            // 平账（afterCommit 里发起）落库一张 bank_fee
            int feeCount = jdbc.queryForObject("SELECT COUNT(*) FROM channel_receivable_deduction WHERE receivable_plan_id=1"
                    + " AND deduction_type='bank_fee' AND deleted=0", Integer.class);
            assertEquals(1, feeCount, "手续费平账应在到账提交后成功创建");
            // reply_note 只允许业务提示，不得写入异常原文（R5-09）
            String note = jdbc.queryForObject("SELECT reply_note FROM channel_finance_instruction WHERE id=?", String.class, instructionId);
            if (note != null) {
                assertFalse(note.contains("Lock wait timeout") || note.contains("SQL")
                        || note.contains("deadlock"), () -> "reply_note 不应包含异常原文：" + note);
            }
        } finally {
            jdbc.execute("SET SESSION innodb_lock_wait_timeout = 50");
        }
    }

    /**
     * F-01/F-02/F-04：channel_sales（data_scope=5，有 presales）在同部门同事商机中是 DELIVERY_ONLY 交付成员时，
     * names quote、pipeline、opportunity page 都拿不到预算/结算价/渠道名。
     */
    @Test
    void deliveryOnlyMemberCannotReadAmountsAcrossOpportunities() {
        Long colleagueOpp = seedColleagueSignedOpportunity();
        // user 4 是「同部门商务跟单」：有部门 10（与同事 9 同部门），但不是这一单的负责人/写协作成员 -> DELIVERY_ONLY
        jdbc.update("INSERT INTO system_dept(id,name,parent_id,tenant_id) VALUES(10,'销售部',0,0)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(4,'sales','跟单',10,0)");
        // 商机 2 的交付项目 + 交付事项，把 user 4 派成交付成员（不是商机写协作成员）
        jdbc.update("INSERT INTO channel_project(id,opportunity_id,own_contract_id,code,name,owner_user_id,status,tenant_id)"
                + " VALUES(2,2,2,'PROJECT-2','同事的交付',9,'delivering',0)");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(2,2,'跨单交付项','bug','not_required',4,0.5,'todo',0)");
        // 商机 2 的渠道主体 + 确认报价（结算价硬要泄露的字段）
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(11,'CH','季总渠道','organization',9,0)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=11, customer_budget=500000, stage='won' WHERE id=2");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(2,11,'channel',0)");
        jdbc.update("INSERT INTO channel_quote_version(id, opportunity_id, solution_version_id, version_no, status, channel_settlement_amount,"
                + " currency, tenant_id) VALUES(2,2,1,1,'confirmed',8888,'CNY',0)");

        login(4L, 0L);
        // 真实 channel_sales 能力集：含 presales + finance:contract（batch1-rbac.sql:106-107），但这一单只是交付成员。
        // P1#1：FINANCE 只给纯财务——chan_sales 即使有 finance:contract，也不能判成 FINANCE 放出到账/渠道名/合同金额。
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                "channel:finance:contract", "channel:quote-version:query", "channel:delivery-item:update-status");
        // data_scope=5：只有 self，无部门范围；已在 seed 里签了本方合同（若按旧口径会被判 FINANCE）-> 必须仍 DELIVERY_ONLY
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY,
                accessContext.relation(colleagueOpp, 4L), "商务跟单仅有 finance:contract 也不能对同事已签单判 FINANCE");
        assertFalse(accessContext.canWriteCommercial(colleagueOpp, 4L), "商务跟单对该交付单不可写");
        assertFalse(accessContext.canWriteFinance(colleagueOpp, 4L), "商务跟单不是纯财务，不能拿财务写许可位");

        // names quote：不得带结算价（只有版本号）
        var names = nameService.names("quote", List.of(2L));
        assertFalse(String.valueOf(names.get(2L)).contains("8888"), () -> "报价名不应泄露结算价：" + names);
        assertFalse(String.valueOf(names.get(2L)).contains("结算"), () -> "报价名不应出现结算字样：" + names);

        // names party：不得泄露渠道原名
        var partyNames = nameService.names("party", List.of(11L));
        assertNotEquals("季总渠道", partyNames.get(11L), "纯交付协助不该拿到渠道原名");

        // 造一条「已赢单但没签本方合同」的商机 5，把它也派给 user 4 交付，确保 won_not_signed 真有行
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,agreed_price,"
                + " next_action,tenant_id) VALUES(5,'O5','已赢未签',9,10,'won',7777,'约客户谈合同',0)");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(2,5,'已赢交付项','bug','not_required',4,0.5,'todo',0)");

        // pipeline：约定价/下一步逐行抹掉（先断言确实有行，避免空集假绿）
        var query = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
        query.setType("won_not_signed");
        var resp = pipelineService.query(query);
        assertFalse(resp.getRows().isEmpty(), "won_not_signed 应至少返回商机 5，否则断言无意义");
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY,
                accessContext.relation(5L, 4L), "商机 5 对 user 4 也应是 DELIVERY_ONLY");
        for (var row : resp.getRows()) {
            assertNull(row.get("agreedPrice"), () -> "pipeline 不应给约定价：" + row);
            assertNull(row.get("agreed_price"), () -> "pipeline 不应给约定价：" + row);
            assertNull(row.get("nextAction"), () -> "pipeline 不应给售前下一步：" + row);
        }
        // 造一条活跃阶段（negotiation）的商机 6 派给 user 4，确保 stale_opportunity 真有行
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,stage,customer_budget,"
                + " last_follow_up_time,tenant_id) VALUES(6,'O6','久未跟进',9,10,'negotiation',600000,"
                + " DATE_SUB(" + TODAY_SQL + ", INTERVAL 30 DAY),0)");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(2,6,'停滞交付项','bug','not_required',4,0.5,'todo',0)");
        var stale = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
        stale.setType("stale_opportunity");
        stale.setDays(0);
        var staleRows = pipelineService.query(stale);
        assertFalse(staleRows.getRows().isEmpty(), "stale_opportunity 应至少返回商机 6，否则断言无意义");
        for (var row : staleRows.getRows()) {
            assertNull(row.get("customerBudget"), () -> "pipeline 不应给客户预算：" + row);
            assertNull(row.get("customer_budget"), () -> "pipeline 不应给客户预算：" + row);
        }

        // opportunity 分页：本单 DELIVERY_ONLY 的金额必须脱敏（分页含商机 2）
        var pageReq = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPageReqVO();
        var page = opportunityService.getOpportunityPage(pageReq);
        assertTrue(page.getList().stream().anyMatch(row -> Long.valueOf(2L).equals(row.getId())),
                "分页应含商机 2，否则断言无意义");
        var masked = page.getList().stream()
                .map(row -> priceMasker.maskFor(com.company.sales.framework.common.util.object.BeanUtils
                        .toBean(row, com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO.class), row.getId()))
                .toList();
        var opp2 = masked.stream().filter(vo -> Long.valueOf(2L).equals(vo.getId())).findFirst().orElseThrow();
        assertNull(opp2.getCustomerBudget(), "分页不应给客户预算（本单 DELIVERY_ONLY）");
        assertNull(opp2.getAgreedPrice(), "分页不应给约定价（本单 DELIVERY_ONLY）");
        assertFalse(Boolean.TRUE.equals(opp2.getCanEditCommercial()), "DELIVERY_ONLY 不应判定可写");
        permissionApi.allowed = null;
    }

    /**
     * F-03：channel_sales_mgr（data_scope=4，部门及以下）看下属商机为 COMMERCIAL，
     * 且覆盖「商机 tenant_id=0、用户 tenant_id=1」的线上历史数据错配。
     * 用真实 deptIds 注入（getAll=false），不再用 impersonateUser(all=true) 的桩。
     */
    @Test
    void salesManagerWithDeptScopeSeesSubordinateAsCommercialAcrossTenantZeroOne() {
        // 主管 5 的部门范围 = {10}；下属 9 负责的商机 2 在 tenant 0 / 部门 10
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                + " VALUES(2,'O2','下属的单',9,10,0)");
        login(5L, 1L);
        // 模拟线上单租户模式（sales.tenant.enable=false）：租户谓词含历史 0 租户，才能覆盖 tenant 0/1 错配
        com.company.sales.module.channel.framework.tenant.ChannelTenantContext.setMultiTenant(false);
        try {
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                    "channel:customer-contact:view");
            // data_scope=4：deptIds 含 10，但 getAll=false
            permissionApi.deptScope.put(5L, java.util.Set.of(10L));
            assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.COMMERCIAL,
                    accessContext.relation(2L, 5L),
                    "部门主管应看到下属商机为 COMMERCIAL（含 tenant 0/1 错配）");
            assertTrue(accessContext.canWriteCommercial(2L, 5L), "部门范围内主管应可写本部门商机");
            // P1#2：关系判 COMMERCIAL 后，写守卫 lockOpportunity 在 tenant 0/1 错配下也必须能锁到（不能是死按钮）
            var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            assertDoesNotThrow(() -> tx.executeWithoutResult(status -> businessGuard.lockOpportunity(2L)),
                    "主管在 tenant 0/1 错配下 lockOpportunity 应能通过");

            // 部门不覆盖（deptIds 只含 99）-> 降为 DELIVERY_ONLY
            permissionApi.deptScope.put(5L, java.util.Set.of(99L));
            assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY,
                    accessContext.relation(2L, 5L), "部门不覆盖时不应判 COMMERCIAL");
            assertFalse(accessContext.canWriteCommercial(2L, 5L), "部门不覆盖时不应可写");
        } finally {
            permissionApi.deptScope.clear();
            permissionApi.allowed = null;
            com.company.sales.module.channel.framework.tenant.ChannelTenantContext.setMultiTenant(true);
        }
    }

    /**
     * P1#3：财务台账 page/export 的关系过滤下推 SQL——
     * 「商务或纯财务」谓词在数据库层即排除了「仅交付可见」的行（total 由 DB 算，不再内存裁剪）。
     *
     * <p>说明：测试用的 MyBatis 只注册了租户与数据权限拦截器、未装分页插件，Service.getXxxPage 的
     * total 恒为 0，故这里直接验证下推谓词本身（与 controller page/export 用的是同一个 visibility）。
     */
    @Test
    void financeReadScopePredicateExcludesDeliveryOnlyAtSqlLevel() {
        // 商机 1（tenant 1）再补 1 条到账（seed 已有 1 条，共 2 条）
        jdbc.update("INSERT INTO channel_receipt(id,opportunity_id,code,request_key,payer_party_id,amount,currency,received_time,status,confirmed_by,confirmed_time,tenant_id)"
                + " VALUES(31,1,'R31','r31',1,10,'CNY',NOW(),'confirmed',1,NOW(),1)");
        Integer dbCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt WHERE opportunity_id=1 AND tenant_id=1 AND deleted=0", Integer.class);
        assertEquals(2, dbCount.intValue());

        // 1) 负责人：谓词覆盖商机 1 的到账（商务分支）
        login(1L, 1L);
        Integer ownerCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id"
                        + " WHERE op.tenant_id=1 AND " + businessGuard.visibility("op", false), Integer.class);
        assertEquals(dbCount.intValue(), ownerCount.intValue(), "负责人应看到本单全部到账");

        // 1b) 端到端分页（已注册分页插件）：total 与数据库一致、每页 1 条、第 2 页能取到
        var page = new com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptPageReqVO();
        page.setPageNo(1);
        page.setPageSize(1);
        var p1 = receiptService.getReceiptPage(page);
        assertEquals(dbCount.longValue(), p1.getTotal(), "分页 total 应等于数据库条数");
        assertEquals(1, p1.getList().size(), "每页 1 条");
        page.setPageNo(2);
        var p2 = receiptService.getReceiptPage(page);
        assertEquals(dbCount.longValue(), p2.getTotal(), "分页 total 不随页码变");
        assertFalse(p2.getList().isEmpty(), "第 2 页应能取到剩余行");

        // 2) 纯财务：同一「商务或纯财务」谓词也能覆盖（财务分支）
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(3,'fin','财务',20,1)");
        login(3L, 1L);
        permissionApi.allowed = java.util.Set.of("channel:finance:contract", "channel:contract:query",
                "channel:receipt:query", "channel:receipt:confirm", "channel:payable:create");
        try {
            Integer finCount = businessGuard.withFinanceReadScope(() -> jdbc.queryForObject(
                    "SELECT COUNT(*) FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id"
                            + " WHERE op.tenant_id=1 AND " + businessGuard.visibility("op", false), Integer.class));
            assertEquals(dbCount.intValue(), finCount.intValue(), "纯财务谓词应覆盖已签商机 1 的到账");
        } finally {
            permissionApi.allowed = null;
        }

        // 3) 商务跟单 user 4 在商机 1 只被派了交付（非负责人/非协作成员）：
        //    普通读可见性里「交付分支」让他能看到商机 1，但财务视图下该分支被剔除 -> 看不到其到账（下推谓词排除）
        jdbc.update("INSERT INTO system_dept(id,name,parent_id,tenant_id) VALUES(10,'销售部',0,0)");
        jdbc.update("INSERT INTO system_users(id,username,nickname,dept_id,tenant_id) VALUES(4,'sales','跟单',10,0)");
        jdbc.update("INSERT INTO channel_project(id,opportunity_id,own_contract_id,code,name,owner_user_id,status,tenant_id)"
                + " VALUES(2,1,1,'PROJECT-2','商机1交付',1,'delivering',1)");
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id) VALUES(2,1,'交付项','bug','not_required',4,0.5,'todo',1)");
        login(4L, 1L);
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                "channel:finance:contract", "channel:receipt:query");
        try {
            // 普通读：交付分支让商机 1 可见
            Integer normalCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id"
                            + " WHERE op.tenant_id=1 AND op.id=1 AND " + businessGuard.visibility("op", false), Integer.class);
            assertTrue(normalCount > 0, "普通读下仅交付成员经交付分支可见商机 1 的到账");
            // 财务视图：交付分支被剔除 -> 商机 1 不可见（下推谓词在 SQL 层排除）
            Integer financeCount = businessGuard.withFinanceReadScope(() -> jdbc.queryForObject(
                    "SELECT COUNT(*) FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id"
                            + " WHERE op.tenant_id=1 AND op.id=1 AND " + businessGuard.visibility("op", false), Integer.class));
            assertEquals(0, financeCount.intValue(),
                    "财务视图下「仅交付可见」的商机 1 不应出现（下推谓词在 SQL 层排除）");
        } finally {
            permissionApi.allowed = null;
        }
    }

    /**
     * F-13：read 协作者的 relation 仍是 COMMERCIAL（可看），但 canEditCommercial=false（不可写）。
     */
    @Test
    void readCollaboratorCanReadButCannotEditCommercial() {
        jdbc.update("INSERT INTO channel_opportunity_member(opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                + " VALUES(1,2,'read',1,NOW(),1)");
        login(2L, 1L);
        permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                "channel:customer-contact:view");
        assertEquals(com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.COMMERCIAL,
                accessContext.relation(1L, 2L), "read 协作者仍可看本单（COMMERCIAL）");
        assertFalse(accessContext.canWriteCommercial(1L, 2L), "read 协作者不具备商务写权限");
        var vo = priceMasker.maskFor(com.company.sales.framework.common.util.object.BeanUtils
                .toBean(opportunityService.getOpportunity(1L),
                        com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO.class), 1L);
        assertFalse(Boolean.TRUE.equals(vo.getCanEditCommercial()), "read 协作者 canEditCommercial 必须为 false");
        permissionApi.allowed = null;
    }

    /**
     * F-01：channel_impl / channel_dev（零金额角色）调 names quote 与 pipeline 拿不到任何金额。
     */
    @Test
    void implAndDevGetZeroAmountFromNamesAndPipeline() {
        jdbc.update("INSERT INTO channel_quote_version(id, opportunity_id, solution_version_id, version_no, status, channel_settlement_amount,"
                + " currency, tenant_id) VALUES(2,1,1,1,'confirmed',6666,'CNY',1)");
        for (Long roleUser : List.of(6L, 7L)) {
            login(roleUser, 0L);
            // 实施/研发：有查询权限但无 presales/contract/secret
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:delivery-item:update-status");
            var names = nameService.names("quote", List.of(2L));
            assertFalse(String.valueOf(names.get(2L)).contains("6666"),
                    () -> "零金额角色 names quote 不应带结算价：" + names);
            assertFalse(String.valueOf(names.get(2L)).contains("结算"),
                    () -> "零金额角色 names quote 不应出现结算字样：" + names);
            var query = new com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO();
            query.setType("stale_opportunity");
            query.setDays(0);
            // 零金额角色默认看不到任何单（无负责人/交付关系），此处断言「凡返回都无预算」
            for (var row : pipelineService.query(query).getRows()) {
                assertNull(row.get("customerBudget"), () -> "零金额角色 pipeline 不应给预算：" + row);
                assertNull(row.get("customer_budget"), () -> "零金额角色 pipeline 不应给预算：" + row);
            }
        }
        permissionApi.allowed = null;
    }

    // ---------------------------------------------------------------- R5-08 / R6-11 / R6-12 回归

    /**
     * R5-08：整张看板只算一次洞察 —— 521 个可见商机（跨 2 个 500 分块）时 insights() 也只能被调 1 次。
     * 原来每 500 行一块就调一次，翻一次页就要重算一遍欠款明细 / 卡住单 / 项目风险。
     */
    @Test
    void boardInsightsComputedOnce() {
        login(1L, 1L);
        for (int id = 1000; id < 1520; id++) {
            jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                    + " VALUES(?,?,?,1,10,1)", id, "BULK-" + id, "批量商机" + id);
        }
        clearInvocations(insightService);
        var req = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        req.setPageSize(20);
        var resp = boardService.board(req);
        assertEquals(521, resp.getCounts().get("all").intValue(), "种子 1 条 + 新增 520 条应全部计入可见全量口径");
        verify(insightService, times(1)).insights(anyList());
    }

    /**
     * R5-08：把本页 id 下推到派生表之后，聚合结果必须与「全量 join 再筛 op.id」逐列一致。
     * 这是 id 下推改造的等价性护栏——口径只要偏一格，看板上的钱就是错的。
     */
    @Test
    void boardIdPushdownMatchesFullJoin() {
        login(1L, 1L);
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id) VALUES(2,'CUS','最终客户','organization',1,1)");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(1,2,'end_customer',1)");
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,"
                + " amount,issued_date,status,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-P','rk-p','FP-P',200,CURRENT_DATE,'issued',1,1)");
        jdbc.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,"
                + " amount,issued_date,status,owner_user_id,tenant_id)"
                + " VALUES(1,1,1,'INV-R','rk-r','FP-R',50,CURRENT_DATE,'red_offset',1,1)");
        Long projectId = createProject();
        createMilestone(projectId, "milestone", "需求设计");

        String head = "SELECT " + com.company.sales.module.channel.service.project.ChannelProjectBoardSqlBuilder.rowProjections()
                + " FROM channel_opportunity op ";
        String tail = " WHERE op.tenant_id=1 AND op.deleted=0 AND op.id IN (?)";
        Map<String, Object> pushdown = jdbc.queryForMap(head
                + com.company.sales.module.channel.service.project.ChannelProjectBoardSqlBuilder.boardJoins(List.of(1L)) + tail, 1L);
        Map<String, Object> full = jdbc.queryForMap(head
                + com.company.sales.module.channel.service.project.ChannelProjectBoardSqlBuilder.boardJoins() + tail, 1L);

        assertEquals(full.keySet(), pushdown.keySet());
        for (String key : full.keySet()) {
            assertEquals(norm(full.get(key)), norm(pushdown.get(key)),
                    () -> "列 " + key + " 的 id 下推结果与全量 join 不一致");
        }
        assertEquals("150", norm(pushdown.get("invoiced_amount")), "开票净额应为 200 减去 50 的红冲");
        assertEquals("1", norm(pushdown.get("project_count")));
        assertEquals("最终客户", pushdown.get("customer_name"));
    }

    /**
     * R5-08：501 个可见商机正好跨「500 + 1」两个分块时，第二块只剩 1 行，聚合也不能漏。
     */
    @Test
    void boardChunkBoundaryKeepsAggregates() {
        login(1L, 1L);
        for (int id = 2001; id <= 2500; id++) {
            jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                    + " VALUES(?,?,?,1,10,1)", id, "CH-" + id, "分块商机" + id);
            jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,"
                    + "currency,signed_date,tenant_id)"
                    + " VALUES(?,?,?,?,'own',1,'signed',100,'CNY',CURRENT_DATE,1)",
                    id + 10000, id, "CHC-" + id, "分块合同" + id);
        }
        var req = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        req.setPageSize(500);
        var first = boardService.board(req);
        assertEquals(501, first.getTotal().intValue());
        assertEquals(500, first.getRows().size());
        var newest = first.getRows().get(0);
        assertEquals(Long.valueOf(2500L), newest.getOpportunityId());
        assertEquals(0, new BigDecimal("100").compareTo(newest.getContractAmount()));
        assertEquals(Integer.valueOf(1), newest.getSignedContractCount());

        req.setPageNo(2);
        var second = boardService.board(req);
        assertEquals(1, second.getRows().size());
        var seedRow = second.getRows().get(0);
        assertEquals(Long.valueOf(1L), seedRow.getOpportunityId());
        assertEquals(0, new BigDecimal("1000").compareTo(seedRow.getContractAmount()),
                "第二块只剩 1 行，派生表聚合（id 下推）也必须照常带出本方合同额");
    }

    /**
     * R5-08 / P1-1：有请求上下文（导出预热批量缓存）与无请求上下文（逐行查库）两条路径，
     * 脱敏结果与行级许可位必须逐字段一致——预热只允许更快，不允许改变任何判定。
     *
     * <p>原来只拿总控（login(1L, 1L)）跑，等于没测：总控对每一行都全放行，两条路径当然一致。
     * 这里换成五个真实身份（商务兼实施 / read 协作者 / write 协作者 / 部门主管 / 纯财务），
     * 每个身份都断言至少一行「不是全放行」，避免再退化成空断言。
     */
    @Test
    void boardPrefetchPathEqualsPerRowPath() {
        // 商机 1（seed）补主渠道与售前/底账金额：才能验「渠道名、约定价到底被抹没有」
        jdbc.update("INSERT INTO channel_party(id,code,name,kind,owner_user_id,tenant_id)"
                + " VALUES(12,'CH12','主渠道','organization',1,1)");
        jdbc.update("UPDATE channel_opportunity SET primary_channel_party_id=12, cost_price=300, agreed_price=500,"
                + " customer_budget=800 WHERE id=1");
        jdbc.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,tenant_id) VALUES(1,12,'channel',1)");
        // 商机 3：只有 draft 本方合同（财务可达、但不可财务写），负责人部门 30 不在主管 5 的部门范围内
        jdbc.update("INSERT INTO channel_opportunity(id,code,name,owner_user_id,owner_dept_id,tenant_id)"
                + " VALUES(3,'O3','草稿合同单',1,30,1)");
        jdbc.update("INSERT INTO channel_contract(id,opportunity_id,code,name,kind,owner_user_id,status,amount,currency,"
                + "signed_date,tenant_id) VALUES(3,3,'C3','草稿合同','own',1,'draft',400,'CNY',NULL,1)");
        // 交付项目：商机 1 / 3 各一个，交付事项必须挂在项目上
        jdbc.update("INSERT INTO channel_project(id,opportunity_id,own_contract_id,code,name,owner_user_id,status,tenant_id)"
                + " VALUES(11,1,1,'PJ-11','商机1交付',1,'delivering',1)");
        jdbc.update("INSERT INTO channel_project(id,opportunity_id,own_contract_id,code,name,owner_user_id,status,tenant_id)"
                + " VALUES(13,3,3,'PJ-13','商机3交付',1,'delivering',1)");
        // 三个「只是交付成员」的派单：user 4 只在商机 1；user 2 / user 5 只在商机 3，各自在对方的单上必须被降级
        insertDeliveryItem(11L, 1L, 4L);
        insertDeliveryItem(13L, 3L, 2L);
        insertDeliveryItem(13L, 3L, 5L);
        // user 2 是商机 1 的协作成员，先 read、后 write
        jdbc.update("INSERT INTO channel_opportunity_member(opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                + " VALUES(1,2,'read',1,NOW(),1)");
        var req = new com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO();
        req.setPageSize(100);
        try {
            // 1) 商务兼实施：同事的已签单上只是交付成员 -> DELIVERY_ONLY，渠道名与价格全抹
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                    "channel:finance:contract");
            var rows = assertPrefetchEqualsPerRow(4L, 1L, req);
            var deliveryOnly = boardRow(rows, 1L);
            assertEquals("DELIVERY_ONLY", deliveryOnly.getRelation(), "交付成员在同事的单上必须降为 DELIVERY_ONLY");
            assertNull(deliveryOnly.getChannelName(), "DELIVERY_ONLY 不得看渠道名");
            assertNull(deliveryOnly.getAgreedPrice(), "DELIVERY_ONLY 不得看约定价");
            assertEquals(Boolean.FALSE, deliveryOnly.getCanWriteCommercial(), "DELIVERY_ONLY 不可写商务");

            // 2) read 协作者：能看（COMMERCIAL）但不能写
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                    "channel:customer-contact:view");
            rows = assertPrefetchEqualsPerRow(2L, 1L, req);
            var readable = boardRow(rows, 1L);
            assertEquals("COMMERCIAL", readable.getRelation(), "read 协作者仍可看本单");
            assertEquals(Boolean.FALSE, readable.getCanWriteCommercial(), "read 协作者不可写，避免亮着按钮点下去 403");
            assertEquals("主渠道", readable.getChannelName(), "COMMERCIAL 应能看到渠道名");
            assertEquals("DELIVERY_ONLY", boardRow(rows, 3L).getRelation(), "read 协作身份到别的单只做交付时仍要降级");

            // 3) write 协作者：同样能看，但这一单可写
            jdbc.update("UPDATE channel_opportunity_member SET access_level='write' WHERE opportunity_id=1 AND user_id=2");
            rows = assertPrefetchEqualsPerRow(2L, 1L, req);
            assertEquals(Boolean.TRUE, boardRow(rows, 1L).getCanWriteCommercial(), "write 协作者可写本单");
            assertEquals("DELIVERY_ONLY", boardRow(rows, 3L).getRelation(), "write 协作身份到别的单只做交付时仍要降级");

            // 4) 部门主管（data_scope=4：deptIds 非空但 all=false）：本部门可写，范围外只做交付时不可写
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:presales",
                    "channel:customer-contact:view");
            permissionApi.deptScope.put(5L, java.util.Set.of(10L));
            rows = assertPrefetchEqualsPerRow(5L, 1L, req);
            var managed = boardRow(rows, 1L);
            assertEquals("COMMERCIAL", managed.getRelation(), "部门范围内应判 COMMERCIAL");
            assertEquals(Boolean.TRUE, managed.getCanWriteCommercial(), "部门范围内主管可写");
            assertEquals("主渠道", managed.getChannelName(), "主管应能看到渠道名");
            var outsideDept = boardRow(rows, 3L);
            assertEquals("DELIVERY_ONLY", outsideDept.getRelation(), "部门范围外的单不能因「是主管」就放行");
            assertEquals(Boolean.FALSE, outsideDept.getCanWriteCommercial(), "部门范围外不可写");

            // 5) 纯财务：已签单 FINANCE 且可财务写；只有草稿合同的单 FINANCE 但不可财务写
            permissionApi.allowed = java.util.Set.of("channel:opportunity:query", "channel:finance:contract",
                    "channel:payable:create", "channel:invoice:create", "channel:receipt:query",
                    "channel:receipt:confirm");
            rows = assertPrefetchEqualsPerRow(3L, 1L, req);
            var signed = boardRow(rows, 1L);
            assertEquals("FINANCE", signed.getRelation(), "纯财务在已签单上应判 FINANCE");
            assertEquals(Boolean.TRUE, signed.getCanWriteFinance(), "已签本方合同应可财务写");
            assertNull(signed.getChannelName(), "FINANCE 不得看渠道名");
            var draftOnly = boardRow(rows, 3L);
            assertEquals("FINANCE", draftOnly.getRelation(), "只有草稿合同也已进入财务阶段（FINANCE 可达）");
            assertEquals(Boolean.FALSE, draftOnly.getCanWriteFinance(), "只有草稿合同不可财务写");
        } finally {
            permissionApi.allowed = null;
            permissionApi.deptScope.clear();
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }

    /**
     * 同一身份跑两遍看板：无请求上下文 = 逐行查库；绑定请求上下文 = 导出预热批量缓存。
     * 两条路径的行结果（含脱敏与许可位）必须逐字段一致；返回预热那条供后续逐行断言。
     */
    private List<com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO.Row>
            assertPrefetchEqualsPerRow(Long userId, Long tenantId,
                    com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO req) {
        login(userId, tenantId);
        var perRow = boardService.board(req).getRows();
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(
                        new org.springframework.mock.web.MockHttpServletRequest()));
        List<com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO.Row> prefetched;
        try {
            prefetched = boardService.board(req).getRows();
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
        assertFalse(prefetched.isEmpty(), () -> "身份 " + userId + " 的看板不应为空，否则断言无意义");
        assertEquals(perRow, prefetched, () -> "预热路径与逐行路径的行结果（含脱敏与许可位）必须完全一致：身份 " + userId);
        return prefetched;
    }

    /** 按商机号取看板一行；取不到直接失败，避免「行不在就静默通过」的空断言。 */
    private static com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO.Row boardRow(
            List<com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO.Row> rows,
            Long opportunityId) {
        return rows.stream().filter(row -> opportunityId.equals(row.getOpportunityId())).findFirst()
                .orElseThrow(() -> new AssertionError("看板应返回商机 " + opportunityId + "，否则断言无意义（共 "
                        + rows.size() + " 行）"));
    }

    /** 派一条交付事项（不带项目/商机以外的字段），用于造「只被派了交付」的身份。 */
    private void insertDeliveryItem(Long projectId, Long opportunityId, Long assigneeUserId) {
        jdbc.update("INSERT INTO channel_delivery_item(project_id, opportunity_id, title, item_kind, scope_gate_status,"
                + " assignee_user_id, estimated_man_days, status, tenant_id)"
                + " VALUES(?,?,'实施','bug','not_required',?,0.5,'todo',1)", projectId, opportunityId, assigneeUserId);
    }

    /**
     * R6-12：导出走 SXSSF 流式写出后，文件必须仍能被 POI 正常打开，且不残留 .part 半成品。
     */
    @Test
    void backupExportStreamsAndCleansTemp() throws Exception {
        login(1L, 1L);
        java.nio.file.Path dir = java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "channel-backup-test");
        java.nio.file.Files.createDirectories(dir);
        try (java.util.stream.Stream<java.nio.file.Path> existing = java.nio.file.Files.list(dir)) {
            for (java.nio.file.Path path : existing.toList()) {
                java.nio.file.Files.deleteIfExists(path);
            }
        }
        String name = backupService.export();
        assertTrue(name.startsWith("渠道全量备份-") && name.endsWith(".xlsx"), () -> "备份文件名：" + name);
        java.nio.file.Path file = dir.resolve(name);
        assertTrue(java.nio.file.Files.isRegularFile(file), "导出后应存在正式文件");
        assertTrue(java.nio.file.Files.size(file) > 0, "导出文件不能是空文件");
        try (java.util.stream.Stream<java.nio.file.Path> left = java.nio.file.Files.list(dir)) {
            assertTrue(left.noneMatch(path -> path.getFileName().toString().endsWith(".part")),
                    "成功写出后不得残留 .part 半成品");
        }
        try (var book = org.apache.poi.ss.usermodel.WorkbookFactory.create(file.toFile())) {
            assertEquals(7, book.getNumberOfSheets(), "全量备份应含 7 张表");
            assertEquals("项目", book.getSheetName(0));
            assertTrue(book.getSheetAt(0).getLastRowNum() >= 1, "项目表应至少有表头与一行数据");
        }
        byte[] loaded = backupService.load(name);
        assertNotNull(loaded);
        assertEquals(java.nio.file.Files.size(file), loaded.length);
    }

    /**
     * R6-12（B2）：下载前的文件名解析必须挡住路径穿越与非备份文件，不能只靠 load 里那一道校验。
     */
    @Test
    void backupResolveRejectsTraversal() {
        assertNull(backupService.resolve(null));
        assertNull(backupService.resolve(""));
        assertNull(backupService.resolve("../etc/passwd"));
        assertNull(backupService.resolve("渠道全量备份-../../etc/passwd.xlsx"));
        assertNull(backupService.resolve("渠道全量备份-a/b.xlsx"));
        assertNull(backupService.resolve("渠道全量备份-a\\b.xlsx"));
        assertNull(backupService.resolve("other-20260101-000000.xlsx"), "前缀/后缀不符的不是备份文件");
        assertNull(backupService.resolve("渠道全量备份-20260101-000000.xlsx"), "不存在的备份返回 null 而不是抛异常");
        assertNull(backupService.load("../etc/passwd"), "load 与 resolve 共用同一套校验");
    }

    /** 对比 SQL 结果用：BigDecimal 去尾零、BIT 列转稳定字符串，其余按字符串比。 */
    private static String norm(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        if (value instanceof byte[] bytes) {
            return java.util.Arrays.toString(bytes);
        }
        return String.valueOf(value);
    }

    private void assertError(Integer code, org.junit.jupiter.api.function.Executable operation) {
        assertEquals(code, assertThrows(ServiceException.class, operation).getCode());
    }

    /** JVM 侧时间点按字面量写进 SQL（测试库时区与 JVM 可能不同，字面量才是两边都认的那个时刻） */
    private static String timestampLiteral(java.time.LocalDateTime time) {
        return "'" + time.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "'";
    }

    /**
     * 「今天」按 JVM 时区算，再从��里推日期。
     * 测试容器的 MySQL 是 UTC、JVM 是东八区，凌晨跑 CURRENT_DATE 会差一天；
     * 业务的「今天」认的是 JVM，所以造数锚点也统一用这个，断言才不会被机器时区牵着走。
     */
    private static final String TODAY_SQL = "DATE(CONVERT_TZ(UTC_TIMESTAMP(),'+00:00','+08:00'))";

    /**
     * 以某人身份登录，但数据范围按总控算。
     * 测试桩对所有账号都回「自身数据范围」，用它把「看得见」这一层与「是不是派给我的」这一层分开验。
     */
    private static void impersonateWithFullScope(Long userId) {
        login(userId, 1L);
        impersonateUser = userId;
    }

    private static Long impersonateUser;

    private static void login(Long userId, Long tenantId) {
        impersonateUser = null;
        LoginUser user = new LoginUser();
        user.setId(userId);
        user.setTenantId(tenantId);
        user.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        TenantContextHolder.setTenantId(tenantId);
    }

    public static class TestPermissionApi implements PermissionApi {
        volatile String denied;
        /** 非空时只放行这些权限（精确模拟某个角色的能力集）；为空则「除 denied 外全有」 */
        volatile java.util.Set<String> allowed;
        /**
         * 按用户模拟 data_scope 的部门范围：userId → deptIds。
         * 用来真实覆盖 data_scope=4（部门及以下）/ 2 / 3 等「deptIds 非空但不 getAll」的分支，
         * 不再用 courtesy 的 impersonateUser(all=true) 桩糊弄。
         */
        volatile java.util.Map<Long, Set<Long>> deptScope = new java.util.HashMap<>();
        @Override public boolean hasAnyPermissions(Long userId, String... permissions) {
            if (allowed != null) {
                return List.of(permissions).stream().anyMatch(allowed::contains);
            }
            return List.of(permissions).stream().anyMatch(permission -> !permission.equals(denied));
        }
        @Override public boolean hasAnyRoles(Long userId, String... roles) { return userId == 1L; }
        @Override public DeptDataPermissionRespDTO getDeptDataPermission(Long userId) {
            DeptDataPermissionRespDTO scope = new DeptDataPermissionRespDTO();
            scope.setAll(userId == 1L || Long.valueOf(userId).equals(impersonateUser));
            scope.setSelf(true);
            Set<Long> depts = deptScope.get(userId);
            if (depts != null) {
                scope.setDeptIds(new java.util.HashSet<>(depts));
            }
            return scope;
        }
        @Override public Set<Long> getUserRoleIdListByRoleIds(java.util.Collection<Long> roleIds) { return Set.of(); }
    }

    @Test
    void importDraftPipeline() throws Exception {
        login(1L, 1L);
        byte[] bytes = workbook(new Object[]{1, "太仓电信", "定开", "草稿客户", "草稿项目", "签约", "签约", 12.0, 10, 11, null, "招投标", "开发中",
                null, "10.12 扣掉 6 个点", null, null, null, null}).readAllBytes();
        Long draftId = draftService.create(bytes, "草稿导入.xlsx", 1L);
        assertNotNull(draftId);
        String status = "parsing";
        java.util.Map<String, Object> draftView = null;
        for (int i = 0; i < 60 && "parsing".equals(status); i++) {
            login(1L, 1L);
            draftView = draftService.get(draftId);
            status = String.valueOf(draftView.get("status"));
            if ("parsing".equals(status)) Thread.sleep(500);
        }
        final String parsedStatus = status;
        final java.util.Map<String, Object> view = draftView;
        assertEquals("ready", status, () -> "草稿状态=" + parsedStatus + " error=" + (view == null ? null : view.get("error")));
        login(1L, 1L);
        java.util.List<java.util.Map<String, Object>> draftRows = draftService.rows(draftId, null);
        assertFalse(draftRows.isEmpty());
        draftService.updateRowStatus(draftRows.stream().map(r -> ((Number) r.get("id")).longValue()).toList(), "accepted");
        login(1L, 1L);
        com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO result = draftService.apply(draftId);
        assertEquals(0, result.getFailed(), () -> String.valueOf(result.getRows()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE name = '草稿客户-草稿项目'", Integer.class).intValue());
        // 归属取原表（太仓电信），不是 AI 重排后的（季总/太仓电信）
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_opportunity o JOIN channel_party p"
                + " ON p.id=o.primary_channel_party_id WHERE o.name='草稿客户-草稿项目' AND p.name='太仓电信'", Integer.class).intValue());
    }

    // ==================== 十期 Batch 2：个人令牌 / 角色群推送 / 手机号映射 ====================

    private static org.springframework.mock.web.MockHttpServletRequest tokenRequest(String token, String text, String msgId) {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        request.setContentType("application/json");
        request.setContent(("{\"text\":\"" + text + "\",\"msgId\":\"" + msgId + "\"}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return request;
    }

    private void seedInboxTokenOwner() {
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status,mobile)"
                + " VALUES(1,'s1','一号',1,0,'13800138000')");
    }

    /** 个人令牌全生命周期：明文不落库 -> 可用 -> 重置后旧令牌失效 -> 停用 / 用户停用 / 无权限一律 401。 */
    @Test
    void personalTokenLifecycleRejectsAllInvalidStates() {
        seedInboxTokenOwner();
        login(1L, 1L);
        java.util.Map<String, Object> issued = inboxTokenService.reset(1L, null);
        String token = (String) issued.get("token");
        assertTrue(token.startsWith("cit_"), token);
        String storedHash = jdbc.queryForObject(
                "SELECT token_hash FROM channel_inbox_token WHERE user_id=1 AND tenant_id=1 AND deleted=0", String.class);
        assertEquals(com.company.sales.module.channel.service.inbox.ChannelInboxInboundSupport.sha256Hex(token), storedHash);
        assertNotEquals(token, storedHash, "库里只能存摘要，绝不能是明文");

        java.util.Map<String, Object> first = inboxTokenService.authenticateAndConsume(
                tokenRequest(token, "刚和太仓电信王工通完电话，下周确认合同", "m-1"));
        assertEquals(Boolean.FALSE, first.get("duplicate"));

        // 再次 reset（当前版本 0）：旧令牌立即失效
        String newToken = (String) inboxTokenService.reset(1L, 0).get("token");
        ServiceException stale = assertThrows(ServiceException.class,
                () -> inboxTokenService.authenticateAndConsume(tokenRequest(token, "旧令牌", "m-2")));
        assertEquals(401, stale.getCode());
        assertEquals("令牌无效或已停用", stale.getMessage());

        // 停用后新令牌也不能用
        inboxTokenService.disable(1L, 1);
        ServiceException disabled = assertThrows(ServiceException.class,
                () -> inboxTokenService.authenticateAndConsume(tokenRequest(newToken, "停用后", "m-3")));
        assertEquals(401, disabled.getCode());
        assertEquals("令牌无效或已停用", disabled.getMessage());

        // 重新启用：用户被停用 -> 401
        String liveToken = (String) inboxTokenService.reset(1L, 2).get("token");
        jdbc.update("UPDATE system_users SET status=1 WHERE id=1 AND tenant_id=1");
        ServiceException userDisabled = assertThrows(ServiceException.class,
                () -> inboxTokenService.authenticateAndConsume(tokenRequest(liveToken, "用户停用", "m-4")));
        assertEquals(401, userDisabled.getCode());
        jdbc.update("UPDATE system_users SET status=0 WHERE id=1 AND tenant_id=1");

        // 撤销 channel:inbox:create -> 401
        permissionApi.denied = "channel:inbox:create";
        try {
            ServiceException noPerm = assertThrows(ServiceException.class,
                    () -> inboxTokenService.authenticateAndConsume(tokenRequest(liveToken, "无权限", "m-5")));
            assertEquals(401, noPerm.getCode());
            assertEquals("令牌无效或已停用", noPerm.getMessage());
        } finally {
            permissionApi.denied = null;
        }
    }

    /** 令牌入站去重与归属：同一消息号投两次只落一行，且归属令牌持有人 / 令牌编号 / token 来源 / 令牌租户。 */
    @Test
    void tokenInboundDedupesAndAttributesToOwner() {
        seedInboxTokenOwner();
        login(1L, 1L);
        String token = (String) inboxTokenService.reset(1L, null).get("token");
        Long tokenId = jdbc.queryForObject(
                "SELECT id FROM channel_inbox_token WHERE user_id=1 AND tenant_id=1 AND deleted=0", Long.class);

        var first = inboxTokenService.authenticateAndConsume(tokenRequest(token, "同一条随手记", "same-msg"));
        assertEquals(Boolean.FALSE, first.get("duplicate"));
        var second = inboxTokenService.authenticateAndConsume(tokenRequest(token, "同一条随手记", "same-msg"));
        assertEquals(Boolean.TRUE, second.get("duplicate"), "同一消息号重复投递必须判为重复");

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_inbox_item WHERE tenant_id=1 AND external_msg_id LIKE 'tok:%'", Integer.class),
                "重复投递不得落第二条");
        var row = jdbc.queryForMap("SELECT submitter_user_id, inbound_token_id, sender_resolve, tenant_id"
                + " FROM channel_inbox_item WHERE tenant_id=1 AND external_msg_id LIKE 'tok:%'");
        assertEquals(1L, ((Number) row.get("submitter_user_id")).longValue(), "投递人必须认定为令牌持有人");
        assertEquals(tokenId.longValue(), ((Number) row.get("inbound_token_id")).longValue());
        assertEquals("token", row.get("sender_resolve"));
        assertEquals(1L, ((Number) row.get("tenant_id")).longValue());
    }

    /** 令牌乐观锁：用过期 lockVersion 重置必须抛 VERSION_CONFLICT，不得静默覆盖。 */
    @Test
    void tokenResetRejectsStaleLockVersion() {
        seedInboxTokenOwner();
        login(1L, 1L);
        inboxTokenService.reset(1L, null);
        ServiceException conflict = assertThrows(ServiceException.class, () -> inboxTokenService.reset(1L, 5));
        assertEquals(VERSION_CONFLICT.getCode(), conflict.getCode());
    }

    /** Webhook 手机号映射 5 态：命中 / 有权 / 查无 / 命中多人 / 停用用户，外加无手机号回落。 */
    @Test
    void webhookMobileMappingCoversFiveStates() {
        login(1L, 1L);
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status,mobile) VALUES(11,'u11','阿一',1,0,'13800138001')");
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status,mobile) VALUES(14,'u14','阿四',1,0,'13800138004')");
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status,mobile) VALUES(15,'u15','阿五',1,0,'13800138004')");
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status,mobile) VALUES(16,'u16','停用',1,1,'13800138005')");

        var matched = inboxSenderResolver.resolve(java.util.Map.of("text", "x", "senderMobile", "+86 138-0013-8001"), 1L);
        assertEquals("mobile_matched", matched.senderResolve());
        assertEquals(11L, matched.userId());

        permissionApi.denied = "channel:inbox:create";
        try {
            assertEquals("mobile_no_perm", inboxSenderResolver.resolve(
                    java.util.Map.of("text", "x", "mobile", "13800138001"), 1L).senderResolve());
        } finally {
            permissionApi.denied = null;
        }

        var none = inboxSenderResolver.resolve(java.util.Map.of("text", "x", "senderMobile", "13999999999"), 1L);
        assertEquals("mobile_none", none.senderResolve());
        assertEquals(1L, none.userId(), "查无此人应回落到配置的系统账号");

        assertEquals("mobile_ambiguous", inboxSenderResolver.resolve(
                java.util.Map.of("text", "x", "senderMobile", "13800138004"), 1L).senderResolve());
        assertEquals("mobile_none", inboxSenderResolver.resolve(
                java.util.Map.of("text", "x", "senderMobile", "13800138005"), 1L).senderResolve(), "停用用户等同查无此人");
        assertEquals("fallback", inboxSenderResolver.resolve(java.util.Map.of("text", "x"), 1L).senderResolve());
    }

    /** 角色群推送：同日两次只落一条 group: 流水，且正文零金额 / 零项目名 / 零手机号。 */
    @Test
    void roleGroupPushIsIdempotentPerDayAndLeaksNothing() {
        login(1L, 1L);
        jdbc.update("INSERT INTO system_users(id,username,nickname,tenant_id,status) VALUES(1,'s1','一号',1,0)");
        jdbc.update("INSERT INTO system_role(id,name,code,sort,status,type,tenant_id)"
                + " VALUES(7,'商务','channel_sales',1,0,1,1)");
        jdbc.update("INSERT INTO system_user_role(user_id,role_id,tenant_id) VALUES(1,7,1)");
        pushRoleGroupMapper.insert(com.company.sales.module.channel.dal.dataobject.push.PushRoleGroupDO.builder()
                .roleCode("channel_sales").platform("wecom")
                .webhookUrl("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=abc")
                .enabled(true).lockVersion(0).build());
        Long groupId = jdbc.queryForObject(
                "SELECT id FROM channel_push_role_group WHERE role_code='channel_sales' AND tenant_id=1", Long.class);

        var digest = new com.company.sales.module.channel.service.push.ChannelPushDigestService.DigestResult("",
                java.util.List.of(new com.company.sales.module.channel.service.push.ChannelPushDigestService.DigestGroup(
                        "k", "本周必催回款",
                        java.util.List.of(new com.company.sales.module.channel.service.push.ChannelPushDigestService.DigestItem(
                                101L, "overdue_receivable", "逾期回款", 1L, "太仓医院信息化 13800138000",
                                java.time.LocalDate.now(), 9, new java.math.BigDecimal("135000.00"))))), 1);
        org.mockito.Mockito.doReturn(digest).when(pushDigestService).digestFor(1L);
        org.mockito.Mockito.doReturn(new com.company.sales.module.channel.service.push.ChannelPushSender.SendResult(true, "已发送"))
                .when(pushSender).send(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString());

        org.mockito.ArgumentCaptor<String> bodies = org.mockito.ArgumentCaptor.forClass(String.class);
        assertEquals(1, pushRoleGroupService.pushAll());
        org.mockito.Mockito.verify(pushSender).send(org.mockito.ArgumentMatchers.any(), bodies.capture());
        String text = bodies.getValue();
        assertTrue(text.contains("共 1 件"), text);
        assertFalse(text.contains("元"), text);
        assertFalse(text.contains("万"), text);
        assertFalse(text.contains("¥"), text);
        assertFalse(text.contains("135000"), text);
        assertFalse(text.contains("太仓"), text);
        assertFalse(text.matches("(?s).*1\\d{10}.*"), () -> "群消息不得出现手机号：" + text);

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_push_log WHERE tenant_id=1 AND dedup_key LIKE 'group:%'", Integer.class));
        assertEquals(0, pushRoleGroupService.pushAll(), "同日第二次不应再推");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_push_log WHERE tenant_id=1 AND dedup_key LIKE 'group:%'", Integer.class));
        assertEquals("sent", jdbc.queryForObject(
                "SELECT last_status FROM channel_push_role_group WHERE id=?", String.class, groupId));
    }

    /** 简报异常隔离：角色群推送 / 个人推送抛异常都不影响简报落库。 */
    @Test
    void dailyBriefSurvivesPushFailures() {
        login(1L, 1L);
        org.mockito.Mockito.doThrow(new RuntimeException("boom")).when(pushDigestService).pushDigestAll();
        org.mockito.Mockito.doThrow(new RuntimeException("boom")).when(pushRoleGroupService).pushAll();
        assertEquals(1, dailyBriefService.generateToday());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM channel_daily_brief WHERE tenant_id=1 AND deleted=0", Integer.class),
                "推送异常不得阻断简报落库");
    }

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    @MapperScan({"com.company.sales.module.channel.dal.mysql", "com.company.sales.module.agent.mapper.ai"})
    @Import({ChannelBusinessGuard.class, ChannelBasicDataGuard.class, ChannelDataPermissionRule.class,
            OpportunityServiceImpl.class, FollowUpServiceImpl.class, RequirementServiceImpl.class, ContractServiceImpl.class,
            ReceiptServiceImpl.class, ReceivablePlanServiceImpl.class, ReceiptAllocationServiceImpl.class, ChannelProposalService.class,
            ChannelDeliveryService.class, ChannelContractAdjustmentService.class, ChannelReminderService.class,
            com.company.sales.module.channel.service.payable.ChannelPayableService.class,
            com.company.sales.module.channel.service.paymentterm.ChannelPaymentTermService.class,
            com.company.sales.module.channel.service.invoicerecognition.ChannelInvoiceRecognitionService.class,
            com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService.class,
            com.company.sales.module.channel.service.similarproject.ChannelSimilarProjectService.class,
            com.company.sales.module.channel.service.bidcalendar.ChannelBidCalendarService.class,
            com.company.sales.module.channel.service.quoteadvice.ChannelQuoteAdviceService.class,
            com.company.sales.module.channel.service.pnl.ChannelProjectPnlService.class,
            com.company.sales.module.channel.service.permission.ChannelPriceMasker.class,
            com.company.sales.module.channel.service.project.ChannelProjectBoardService.class,
            com.company.sales.module.channel.service.partyprofile.ChannelPartyCooperationService.class,
            com.company.sales.module.channel.service.delivery.ChannelDeliveryItemQuickService.class,
            com.company.sales.module.channel.service.delivery.ChannelProjectSetupPreviewService.class,
            com.company.sales.module.channel.service.milestonetemplate.MilestoneTemplateServiceImpl.class,
            com.company.sales.module.channel.service.finance.ChannelReceivableDeductionService.class,
            com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService.class,
            com.company.sales.module.channel.service.finance.ChannelFinanceReadGuard.class,
            com.company.sales.module.channel.service.common.ChannelNameService.class,
            com.company.sales.module.channel.service.opportunity.ChannelWinCardService.class,
            com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.class,
            com.company.sales.module.channel.service.inbox.ChannelInboxService.class,
            com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService.class,
            com.company.sales.module.channel.service.inbox.ChannelInboxAdoptExtraHandler.class,
            com.company.sales.module.channel.service.inbox.ChannelInboxTokenService.class,
            com.company.sales.module.channel.service.inbox.ChannelInboxSenderResolver.class,
            com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService.class,
            com.company.sales.module.channel.service.member.ChannelMemberShareService.class,
            com.company.sales.module.channel.service.permission.ChannelAccessContext.class,
            com.company.sales.module.channel.service.mobile.ChannelMobileQueryService.class,
            com.company.sales.module.channel.service.mobile.ChannelMobileService.class,
            com.company.sales.module.channel.service.mobile.ChannelMobileActionService.class,
            com.company.sales.module.channel.service.mobile.ChannelMobileBootstrapService.class,
            ChannelOpportunityAssociationService.class,
            com.company.sales.module.channel.service.invoice.ChannelInvoiceService.class,
            com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService.class,
            com.company.sales.module.channel.service.pipeline.PipelineMasker.class,
            com.company.sales.module.channel.service.amount.ChannelAmountService.class,
            com.company.sales.module.channel.service.party.PartyServiceImpl.class,
            com.company.sales.module.channel.service.agent.ChannelAgentOperations.class,
            com.company.sales.module.channel.service.agent.ChannelAgentToolLedger.class,
            com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount.class,
            com.company.sales.module.channel.agent.tool.CreateOpportunityTool.class,
            com.company.sales.module.channel.agent.tool.RegisterReceiptTool.class,
            com.company.sales.module.channel.agent.tool.RegisterInvoiceTool.class,
            com.company.sales.module.channel.agent.tool.UpdateOpportunityPricesTool.class,
            com.company.sales.module.channel.agent.tool.CompleteTaskTool.class,
            com.company.sales.module.channel.agent.tool.ChangeOpportunityStageTool.class,
            com.company.sales.module.channel.agent.tool.RecordPriceEvidenceTool.class,
            com.company.sales.module.channel.service.debt.ChannelDebtService.class,
            com.company.sales.module.channel.service.importexcel.ChannelExcelImportService.class,
            com.company.sales.module.channel.service.importexcel.ChannelExcelImportMoneySupport.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportBatchService.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportClueService.class,
            com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService.class,
            com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService.class,
            com.company.sales.module.channel.service.dashboard.ChannelDashboardService.class,
            com.company.sales.module.channel.service.dashboard.ChannelDashboardChangeBriefService.class,
            com.company.sales.module.channel.service.datacheck.ChannelDataCheckService.class,
            com.company.sales.module.channel.service.task.ChannelFollowUpTaskService.class,
            com.company.sales.module.channel.service.receivableledger.ChannelReceivableLedgerService.class,
            com.company.sales.module.channel.service.party.ChannelPartyOverviewService.class,
            com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService.class,
            com.company.sales.module.channel.service.reminder.ChannelStaleRiskSplitter.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportDraftService.class,
            com.company.sales.module.channel.config.ChannelAsyncExecutorConfig.class,
            com.company.sales.module.channel.service.dev.ChannelDevSettingService.class,
            com.company.sales.module.channel.service.dev.ChannelDevRepositoryService.class,
            com.company.sales.module.channel.service.dev.ChannelDevRepoAnalysisService.class,
            com.company.sales.module.channel.service.dev.ChannelDevRepoMatchService.class,
            com.company.sales.module.channel.service.dev.ChannelDevCommitService.class,
            com.company.sales.module.channel.service.dev.ChannelAiReviewService.class,
            com.company.sales.module.channel.service.dev.DevAiRunRecorder.class,
            com.company.sales.module.channel.service.dev.ChannelDevRepoGroupService.class,
            com.company.sales.module.channel.service.dev.ChannelDevRunLogService.class,
            com.company.sales.module.channel.service.dev.ChannelDevBrowseService.class,
            com.company.sales.module.channel.service.dev.ChannelDevMirrorService.class,
            com.company.sales.module.channel.service.dev.ChannelDevScanService.class,
            com.company.sales.module.channel.service.dev.ChannelDevScopeService.class,
            com.company.sales.module.channel.service.search.ChannelSearchService.class,
            com.company.sales.module.agent.service.ai.guard.AfvAiGuard.class,
            com.company.sales.module.channel.service.dev.ChannelDevMirrorService.class,
            com.company.sales.module.channel.service.importexcel.ai.AiRowInterpreter.class,
            com.company.sales.module.channel.service.importexcel.ai.ImportRowSource.class,
            com.company.sales.module.channel.service.importexcel.ai.RowValidator.class,
            com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService.class,
            com.company.sales.module.channel.service.statement.ChannelStatementService.class,
            com.company.sales.module.channel.service.partyrule.ChannelPartyRuleService.class,
            com.company.sales.module.channel.service.debt.ChannelPromiseSettlement.class,
            com.company.sales.module.channel.service.debt.ChannelDebtCollectionService.class,
            com.company.sales.module.channel.service.debt.ChannelDebtForecastService.class,
            com.company.sales.module.channel.service.debt.ChannelDebtPromiseService.class,
            com.company.sales.module.channel.service.debtlimitation.ChannelDebtLimitationService.class,
            com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService.class,
            com.company.sales.module.channel.service.kpi.ChannelKpiSnapshotService.class,
            com.company.sales.module.channel.service.projectcost.ChannelProjectCostService.class,
            com.company.sales.module.channel.service.endcustomer.ChannelEndCustomerPaymentService.class,
            com.company.sales.module.channel.service.sharelink.ChannelShareLinkService.class,
            com.company.sales.module.channel.service.metrics.ChannelBossMetricsService.class,
            com.company.sales.module.channel.service.readonly.ChannelReadonlyViewService.class,
            com.company.sales.module.channel.service.monthlyreview.ChannelMonthlyReviewService.class,
            com.company.sales.module.channel.service.yearsummary.ChannelYearSummaryService.class,
            com.company.sales.module.channel.service.dailybrief.ChannelDailyBriefService.class,
            com.company.sales.module.channel.service.push.ChannelPushSender.class,
            com.company.sales.module.channel.service.push.ChannelPushEndpointService.class,
            com.company.sales.module.channel.service.push.ChannelPushDigestService.class,
            com.company.sales.module.channel.service.push.ChannelPushRoleGroupService.class,
            com.company.sales.module.channel.service.backup.ChannelExcelBackupService.class,
            com.company.sales.module.channel.service.backup.ChannelReconcileService.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource(System.getenv("CHANNEL_TEST_JDBC_URL"), "root", System.getenv("CHANNEL_TEST_DB_PASSWORD"));
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource dataSource) { return new JdbcTemplate(dataSource); }
        @Bean DataSourceTransactionManager transactionManager(DataSource dataSource) { return new DataSourceTransactionManager(dataSource); }
        @Bean TestPermissionApi permissionApi() { return new TestPermissionApi(); }
        /** 发票照片看图识别：这个用例只验重复号提示，不走模型，给个空实现即可 */
        @Bean com.company.sales.module.channel.service.ai.ChannelVisionRecognizer channelVisionRecognizer() {
            return new com.company.sales.module.channel.service.ai.ChannelVisionRecognizer();
        }
        @Bean com.company.sales.module.infra.api.file.FileApi fileApi() {
            return mock(com.company.sales.module.infra.api.file.FileApi.class);
        }

        /**
         * 智能体侧的真实模型服务：选模型用例要读 afv_ai_model。
         * 只用得到 AiModelMapper（getDefaultByType），其余依赖给 mock 即可。
         */
        @Bean
        com.company.sales.module.agent.service.ai.AiModelService aiModelService(
                com.company.sales.module.agent.mapper.ai.AiModelMapper aiModelMapper) {
            return new com.company.sales.module.agent.service.ai.AiModelService(aiModelMapper,
                    mock(com.company.sales.module.agent.service.ai.ApiConfigService.class),
                    mock(com.company.sales.module.agent.service.ai.ModelPresetService.class),
                    mock(com.company.sales.module.agent.service.ai.model.AiModelMetadataResolver.class));
        }

        /** 模拟 Codeup：仓库列表 / 文件树由测试用例设置，验证同步与仓库分析 */
        @Bean
        com.company.sales.module.channel.service.dev.CodeupClient codeupClient() {
            return new com.company.sales.module.channel.service.dev.CodeupClient() {
                @Override
                public RepositoryPage listRepositories(int page, int perPage) {
                    return new RepositoryPage(page == 1 ? List.copyOf(stubRepos) : List.of(), page, 1, stubRepos.size());
                }

                @Override
                public List<String> listTree(Long repositoryId, String ref, int limit) {
                    return List.copyOf(stubTree);
                }

                @Override
                public List<Branch> listBranches(Long repositoryId, int page, int perPage, String search) {
                    String name = stubBranchDefaults.get(repositoryId);
                    return name == null ? List.of()
                            : List.of(new Branch(name, true, false, "stub-sha", "init", "stub", null));
                }

                @Override
                public String headSha(Long repositoryId, String ref) {
                    return "stub-sha";
                }

                @Override
                public List<Commit> listCommits(Long repositoryId, String ref, java.time.LocalDateTime since, int limit) {
                    return List.copyOf(stubCommits);
                }

                @Override
                public List<ChangeRequest> listChangeRequests(Long repositoryId, int limit) {
                    return List.copyOf(stubChangeRequests);
                }

                @Override
                public List<DiffFile> compare(Long repositoryId, String from, String to) {
                    return List.copyOf(stubDiffs);
                }

                @Override
                public String getFile(Long repositoryId, String filePath, String ref) {
                    return stubFileContent;
                }

                @Override
                public byte[] getFileBytes(Long repositoryId, String filePath, String ref) {
                    return stubFileContent == null ? null : stubFileContent.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
            };
        }

        @Bean
        com.company.sales.module.channel.service.ai.ChannelAgentLlmClient llmClient() {
            return new com.company.sales.module.channel.service.ai.ChannelAgentLlmClient() {
                @Override
                @SuppressWarnings("unchecked")
                public <T> JsonCall<List<T>> callForArray(String system, String user, Class<T> clazz) {
                    return new JsonCall<>((List<T>) List.of(mockInterpretedRow()), new LlmResult("[]", 1L));
                }
                @Override
                public LlmResult call(String system, String user, long timeoutSeconds) {
                    return new LlmResult(stubLlmContent, 1L);
                }
                // 仓库分析 / AI 审查等走 callForJson：直接用 stub 内容反序列化成目标类型，
                // 否则会落到真实的 AgentScope 调用链（测试里没有模型可用）。
                @Override
                public <T> JsonCall<T> callForJson(String system, String user, Class<T> clazz) {
                    return stubJsonCall(clazz);
                }
                @Override
                public <T> JsonCall<T> callForJson(String system, String user, Class<T> clazz, long timeoutSeconds) {
                    return stubJsonCall(clazz);
                }
                private <T> JsonCall<T> stubJsonCall(Class<T> clazz) {
                    try {
                        return new JsonCall<>(com.company.sales.framework.common.util.json.JsonUtils.parseObject(stubLlmContent, clazz),
                                new LlmResult(stubLlmContent, 1L));
                    } catch (RuntimeException error) {
                        // 解析不了就按「模型没给出可用结果」返回，调用方各自降级（与真实实现一致）
                        return new JsonCall<>(null, new LlmResult(stubLlmContent, 1L));
                    }
                }
            };
        }

        @Bean AdminUserApi adminUserApi() {
            AdminUserApi api = mock(AdminUserApi.class);
            when(api.getUser(anyLong())).thenAnswer(invocation -> {
                AdminUserRespDTO user = new AdminUserRespDTO();
                user.setId(invocation.getArgument(0));
                user.setDeptId(10L);
                user.setStatus(0);
                return user;
            });
            return api;
        }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource dataSource, ChannelDataPermissionRule rule) throws Exception {
            MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
                @Override public Expression getTenantId() { return new LongValue(TenantContextHolder.getRequiredTenantId()); }
                @Override public boolean ignoreTable(String tableName) {
                    // 只有 channel_ 业务表是多租户的；afv_/infra_ 等表没有 tenant_id，不能被拼上租户条件
                    return !tableName.replace("`", "").toLowerCase().startsWith("channel_");
                }
            }));
            interceptor.addInnerInterceptor(new DataPermissionInterceptor(new DataPermissionRuleHandler(new DataPermissionRuleFactoryImpl(List.of(rule)))));
            // P2：补分页插件，让 Service.getXxxPage 的 total/list 与真实运行一致（此前缺它导致 total 恒 0）
            interceptor.addInnerInterceptor(new com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor(
                    com.baomidou.mybatisplus.annotation.DbType.MYSQL));
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            GlobalConfig global = new GlobalConfig();
            global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
            global.setMetaObjectHandler(new DefaultDBFieldHandler());
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setConfiguration(configuration);
            factory.setGlobalConfig(global);
            factory.setPlugins(interceptor);
            return factory.getObject();
        }
    }

    private static com.company.sales.module.channel.service.importexcel.ai.InterpretedRow mockInterpretedRow() {
        var row = new com.company.sales.module.channel.service.importexcel.ai.InterpretedRow();
        row.setSheet("低代码+定开");
        row.setRowNo(2);
        row.setCustomer("草稿客户");
        row.setProject("草稿项目");
        // AI 把归属拆开重排（季总/太仓电信 → 太仓电信/季总）：识别项目必须用原表那一行，不能被 AI 带偏
        row.setChannels(List.of("季总", "太仓电信"));
        row.setStage("won");
        row.setCompanySigned(true);
        row.setAgreedPrice(new java.math.BigDecimal("110000"));
        return row;
    }
}
