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
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(ChannelBusinessMysqlTest.Config.class)
@org.springframework.test.context.TestPropertySource(properties = "channel.agent.tenant-id=1")
@EnabledIfEnvironmentVariable(named = "CHANNEL_TEST_JDBC_URL", matches = ".*/channel_service_test_[a-z0-9_]+.*")
class ChannelBusinessMysqlTest {
    @Resource private JdbcTemplate jdbc;
    @Resource private OpportunityServiceImpl opportunityService;
    @Resource private FollowUpServiceImpl followUpService;
    @Resource private RequirementServiceImpl requirementService;
    @Resource private ContractServiceImpl contractService;
    @Resource private ReceiptServiceImpl receiptService;
    @Resource private ReceivablePlanServiceImpl planService;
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
    @Resource private ChannelOpportunityAssociationService associationService;
    @Resource private TestPermissionApi permissionApi;
    @Resource private com.company.sales.module.channel.service.invoice.ChannelInvoiceService invoiceService;
    @Resource private com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService pipelineService;
    @Resource private com.company.sales.module.channel.service.amount.ChannelAmountService amountService;
    @Resource private com.company.sales.module.channel.service.agent.ChannelAgentOperations agentOperations;
    @Resource private com.company.sales.module.channel.service.agent.ChannelAgentToolLedger agentLedger;
    @Resource private com.company.sales.module.channel.agent.tool.CreateOpportunityTool createOpportunityTool;
    @Resource private com.company.sales.module.channel.agent.tool.RegisterReceiptTool registerReceiptTool;
    @Resource private com.company.sales.module.channel.agent.tool.RegisterInvoiceTool registerInvoiceTool;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtService debtService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelExcelImportService excelImportService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelImportBatchService importBatchService;
    @Resource private com.company.sales.module.channel.service.importexcel.ChannelImportClueService clueService;
    @Resource private com.company.sales.module.channel.service.partyrule.ChannelPartyRuleService partyRuleService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtCollectionService collectionService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtForecastService forecastService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtPromiseService promiseService;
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

    @BeforeEach
    void seed() {
        String schema = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertTrue(schema != null && schema.matches("channel_service_test_[a-z0-9_]+"));
        for (String table : jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE()", String.class)) {
            assertTrue(table.startsWith("channel_") || table.startsWith("afv_") || table.equals("infra_file"));
            jdbc.execute("TRUNCATE TABLE " + table);
        }
        // 里程碑模板表只在增量脚本里（channel-business.sql 还没并进去），测试内补建并写一套默认模板，
        // 否则 generateMilestones 查询模板会直接报表不存在。
        jdbc.execute("CREATE TABLE IF NOT EXISTS channel_milestone_template ("
                + "id bigint NOT NULL AUTO_INCREMENT, name varchar(100) NOT NULL, steps json NOT NULL,"
                + " is_default bit(1) NOT NULL DEFAULT b'0', remark varchar(500) NULL,"
                + " creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + " updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,"
                + " deleted bit(1) NOT NULL DEFAULT b'0', tenant_id bigint NOT NULL DEFAULT 0, PRIMARY KEY (id),"
                + " KEY idx_milestone_template_default (tenant_id, deleted, is_default))"
                + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        jdbc.update("INSERT INTO channel_milestone_template(name,steps,is_default,remark,creator,updater,tenant_id)"
                + " VALUES('标准交付', JSON_ARRAY(JSON_OBJECT('name','需求设计','days',5), JSON_OBJECT('name','开发','days',15),"
                + " JSON_OBJECT('name','测试','days',5), JSON_OBJECT('name','试运行','days',10), JSON_OBJECT('name','终验','days',NULL)),"
                + " b'1','测试默认模板','system','system',1)");
        permissionApi.denied = null;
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
        assertNull(receiptService.getReceipt(1L));
        jdbc.update("INSERT INTO channel_opportunity_member(opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id)"
                + " VALUES(1,2,'read',1,NOW(),1)");
        assertNotNull(receiptService.getReceipt(1L));
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> allocationService.allocate(allocation("read-denied", "10")));
        jdbc.update("UPDATE channel_opportunity_member SET access_level='write' WHERE user_id=2");
        Long id = allocationService.allocate(allocation("write-allowed", "10"));
        assertEquals(2L, allocationMapper.selectById(id).getAllocatedBy());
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

    @Test
    void skippingStagesNeedsReasonAndLostOpportunityCanBeReopened() {
        ChannelStatusReqVO skip = action(1L, 0, "quotation");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(skip));
        skip.setReason("客户已有明确需求，直接报价");
        opportunityService.changeStage(skip);
        ChannelStatusReqVO lost = action(1L, 1, "lost");
        lost.setReason("预算取消");
        opportunityService.changeStage(lost);
        assertNotNull(opportunityService.getOpportunity(1L).getClosedTime());
        ChannelStatusReqVO reopen = action(1L, 2, "discovery");
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(reopen));
        reopen.setReason("客户重新立项");
        opportunityService.changeStage(reopen);
        assertEquals("discovery", opportunityService.getOpportunity(1L).getStage());
        assertNull(opportunityService.getOpportunity(1L).getClosedTime());
        assertError(INVALID_STATE.getCode(), () -> opportunityService.changeStage(action(1L, 3, "won")));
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
        deliveryService.changeChangeStatus(confirm);
        assertEquals("removed", jdbc.queryForObject("SELECT status FROM channel_project_scope WHERE id=?", String.class, originalId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_project_scope WHERE project_id=? AND status='active'", Integer.class, projectId));
        assertEquals(new BigDecimal("1000.00"), jdbc.queryForObject("SELECT amount FROM channel_contract WHERE id=1", BigDecimal.class));
        assertError(VERSION_CONFLICT.getCode(), () -> deliveryService.changeChangeStatus(confirm));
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
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM channel_event WHERE opportunity_id=2 AND action='update_prices'", Integer.class));

        debtService.deleteRepayment(first);
        assertEquals(0, BigDecimal.ZERO.compareTo(debtService.summary().getRepaidAmount()));
        permissionApi.denied = "channel:debt:query";
        assertError(BUSINESS_ACCESS_DENIED.getCode(), () -> debtService.summary());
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
        // 基础库（channel-business.sql）的 ck_reminder_kind 还是旧清单，测试内补齐两条里程碑规则类型
        jdbc.execute("ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind");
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

        var profile = profileService.get(1L);
        assertEquals(1, profile.getProjectCount());
        assertEquals(0, new BigDecimal("1000").compareTo(profile.getContractAmount()));
        assertEquals(0, new BigDecimal("200").compareTo(profile.getCurrentDebt()));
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
        var view = shareLinkService.view(created.getToken());
        assertEquals(1L, view.getOpportunityId());
        assertEquals(1, view.getViewCount());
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
        // 落地路由必须真的能落到页面上：要么是完整两层路径（/channel/<分组>/<页面>），
        // 要么是合并页（/channel/<合并页>?tab=<页签>）。写错前端就匹配不到路由、内容区空白
        hits.forEach(h -> assertTrue(
                String.valueOf(h.get("route")).matches("/channel/[a-z-]+/[a-z-]+")
                        || String.valueOf(h.get("route")).matches("/channel/[a-z-]+\\?tab=[a-z-]+"),
                "路由要能落到页面（两层路径或合并页页签）：" + h));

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
        assertEquals(1L, shareLinkService.view(byDefault.getToken()).getOpportunityId());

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

    private void assertError(Integer code, org.junit.jupiter.api.function.Executable operation) {
        assertEquals(code, assertThrows(ServiceException.class, operation).getCode());
    }

    private static void login(Long userId, Long tenantId) {
        LoginUser user = new LoginUser();
        user.setId(userId);
        user.setTenantId(tenantId);
        user.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        TenantContextHolder.setTenantId(tenantId);
    }

    public static class TestPermissionApi implements PermissionApi {
        volatile String denied;
        @Override public boolean hasAnyPermissions(Long userId, String... permissions) {
            return List.of(permissions).stream().anyMatch(permission -> !permission.equals(denied));
        }
        @Override public boolean hasAnyRoles(Long userId, String... roles) { return userId == 1L; }
        @Override public DeptDataPermissionRespDTO getDeptDataPermission(Long userId) {
            DeptDataPermissionRespDTO scope = new DeptDataPermissionRespDTO();
            scope.setAll(userId == 1L);
            scope.setSelf(true);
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

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    @MapperScan({"com.company.sales.module.channel.dal.mysql", "com.company.sales.module.agent.mapper.ai"})
    @Import({ChannelBusinessGuard.class, ChannelBasicDataGuard.class, ChannelDataPermissionRule.class,
            OpportunityServiceImpl.class, FollowUpServiceImpl.class, RequirementServiceImpl.class, ContractServiceImpl.class,
            ReceiptServiceImpl.class, ReceivablePlanServiceImpl.class, ReceiptAllocationServiceImpl.class, ChannelProposalService.class,
            ChannelDeliveryService.class, ChannelContractAdjustmentService.class, ChannelReminderService.class,
            ChannelOpportunityAssociationService.class,
            com.company.sales.module.channel.service.invoice.ChannelInvoiceService.class,
            com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService.class,
            com.company.sales.module.channel.service.amount.ChannelAmountService.class,
            com.company.sales.module.channel.service.party.PartyServiceImpl.class,
            com.company.sales.module.channel.service.agent.ChannelAgentOperations.class,
            com.company.sales.module.channel.service.agent.ChannelAgentToolLedger.class,
            com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount.class,
            com.company.sales.module.channel.agent.tool.CreateOpportunityTool.class,
            com.company.sales.module.channel.agent.tool.RegisterReceiptTool.class,
            com.company.sales.module.channel.agent.tool.RegisterInvoiceTool.class,
            com.company.sales.module.channel.service.debt.ChannelDebtService.class,
            com.company.sales.module.channel.service.importexcel.ChannelExcelImportService.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportBatchService.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportClueService.class,
            com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService.class,
            com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService.class,
            com.company.sales.module.channel.service.dashboard.ChannelDashboardService.class,
            com.company.sales.module.channel.service.receivableledger.ChannelReceivableLedgerService.class,
            com.company.sales.module.channel.service.party.ChannelPartyOverviewService.class,
            com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService.class,
            com.company.sales.module.channel.service.importexcel.ChannelImportDraftService.class,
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
            com.company.sales.module.channel.service.dailybrief.ChannelDailyBriefService.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource(System.getenv("CHANNEL_TEST_JDBC_URL"), "root", System.getenv("CHANNEL_TEST_DB_PASSWORD"));
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource dataSource) { return new JdbcTemplate(dataSource); }
        @Bean DataSourceTransactionManager transactionManager(DataSource dataSource) { return new DataSourceTransactionManager(dataSource); }
        @Bean TestPermissionApi permissionApi() { return new TestPermissionApi(); }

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
