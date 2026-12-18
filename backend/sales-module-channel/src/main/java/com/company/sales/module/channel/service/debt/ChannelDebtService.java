package com.company.sales.module.channel.service.debt;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionChannelRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtBatchResultVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtExemptReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.MissingPriceRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.RetainedEntrySaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.RetainedLedgerRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO;
import org.springframework.transaction.support.TransactionTemplate;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSimulateReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSimulateRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.DUPLICATE_BUSINESS_KEY;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.IDEMPOTENCY_CONFLICT;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 电信欠款：按项目三价算两项差额，加上电信还款，得出还欠多少。
 *
 * <ul>
 *   <li>成本价：商机上填写的优先，未填取最新确认报价的「我方成本」；</li>
 *   <li>约定价：商机上填写的优先，未填取最新确认报价的「给渠道结算价」；</li>
 *   <li>合同价：已签署（含已终止）本方合同的有效金额合计；</li>
 *   <li>开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价 − 签约时扣的通道费；</li>
 *   <li>通道费：经季总等回款通道回款时被扣的费用，单独留存，不计入任何人的欠款；回款时扣的从未收中扣除；</li>
 *   <li>正数计入欠款，负数单独列出、不与正数抵扣；电信还款只冲减欠款总额，不分摊到项目。</li>
 * </ul>
 * 计入范围：已赢单或已有已签本方合同的项目（丢单、仍在跟进的不计）。
 */
@Service
public class ChannelDebtService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Resource
    private com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService evidenceService;
    @Resource
    private com.company.sales.module.channel.service.opportunity.OpportunityService opportunityService;
    @Resource
    private com.company.sales.module.channel.service.partyrule.ChannelPartyRuleService ruleService;
    @Resource
    private ChannelPromiseSettlement promiseSettlement;

    public List<DebtProjectRespVO> projects() {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        return queryProjects();
    }

    /** 供系统任务（渠道画像等）使用，跳过登录用户权限校验 */
    public List<DebtProjectRespVO> projectsAsSystem() {
        return queryProjects();
    }

    /**
     * 同一次请求里多块数据（汇总、按渠道、按项目、账龄……）都要用全部项目的欠款明细，逐个调用会把同一份明细重算好几遍。
     * 在 {@link #withProjectCache} 里执行时，明细只算一次、块之间共用；块外的调用照常实时计算
     * （例如导入前后对比欠款，必须各算一次）。
     */
    private static final ThreadLocal<List<DebtProjectRespVO>> PROJECT_CACHE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PROJECT_CACHING = new ThreadLocal<>();

    /** 在一个只读块里共用同一份项目欠款明细 */
    public <T> T withProjectCache(java.util.function.Supplier<T> work) {
        boolean outer = PROJECT_CACHING.get() == null;
        if (outer) {
            PROJECT_CACHING.set(Boolean.TRUE);
        }
        try {
            return work.get();
        } finally {
            if (outer) {
                PROJECT_CACHING.remove();
                PROJECT_CACHE.remove();
            }
        }
    }

    List<DebtProjectRespVO> queryProjects() {
        if (PROJECT_CACHING.get() == null) {
            return loadProjects();
        }
        List<DebtProjectRespVO> cached = PROJECT_CACHE.get();
        if (cached == null) {
            cached = java.util.Collections.unmodifiableList(loadProjects());
            PROJECT_CACHE.set(cached);
        }
        return cached;
    }

    private List<DebtProjectRespVO> loadProjects() {
        String signedContract = "EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String quoteCost = "(SELECT q.our_cost_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String quoteAgreed = "(SELECT q.channel_settlement_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String sql = "SELECT op.id, op.name, op.stage, op.lock_version, op.cost_price, op.agreed_price, op.primary_channel_party_id,"
                + " op.settlement_method, op.collection_party_id, op.retained_profit, op.debt_since_date,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.collection_party_id AND p.tenant_id=op.tenant_id) AS collection_name,"
                // 渠道主联系人电话：逾期行可直接一点拨号（只给本单可见范围内的人）
                + " (SELECT pc.phone FROM channel_party_contact pc WHERE pc.party_id=op.primary_channel_party_id AND pc.tenant_id=op.tenant_id"
                + "   AND pc.deleted=0 AND pc.phone IS NOT NULL AND pc.phone<>''"
                + "   ORDER BY pc.is_primary DESC, pc.id LIMIT 1) AS contact_phone,"
                + " " + fee("contract") + " AS contract_fee, " + fee("receipt") + " AS receipt_fee,"
                + " " + quoteCost + " AS quote_cost, " + quoteAgreed + " AS quote_agreed,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " (SELECT SUM(" + CONTRACT_RECEIVED + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS received_amount,"
                + " (SELECT COALESCE(SUM(pc.amount),0) FROM channel_project_cost pc WHERE pc.opportunity_id=op.id AND pc.tenant_id=op.tenant_id"
                + "   AND pc.deleted=0) AS actual_cost,"
                + " (SELECT COALESCE(SUM(ec.amount),0) FROM channel_end_customer_payment ec WHERE ec.opportunity_id=op.id AND ec.tenant_id=op.tenant_id"
                + "   AND ec.deleted=0) AS end_customer_paid"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost' AND op.debt_exempt=0"
                + " AND (op.stage='won' OR " + signedContract + ") AND " + businessGuard.visibility("op", false)
                + " ORDER BY op.closed_time IS NULL, op.closed_time DESC, op.id DESC";
        List<DebtProjectRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            result.add(project(row));
        }
        var evidence = evidenceService.strongestAgreed(result.stream().map(DebtProjectRespVO::getOpportunityId).toList());
        for (DebtProjectRespVO project : result) {
            var best = evidence.get(project.getOpportunityId());
            if (best != null) {
                project.setAgreedEvidenceType(best.getEvidenceType());
                project.setAgreedEvidenceDate(best.getOccurredDate());
            }
        }
        return result;
    }

    /** 某种扣法的通道费合计，需配合别名 op */
    private static String fee(String mode) {
        return "(SELECT COALESCE(SUM(f.amount),0) FROM channel_collection_fee f WHERE f.opportunity_id=op.id AND f.tenant_id=op.tenant_id"
                + " AND f.deleted=0 AND f.deduct_mode='" + mode + "')";
    }

    static DebtProjectRespVO project(Map<String, Object> row) {
        DebtProjectRespVO vo = new DebtProjectRespVO();
        vo.setOpportunityId(((Number) row.get("id")).longValue());
        vo.setOpportunityName((String) row.get("name"));
        vo.setStage((String) row.get("stage"));
        vo.setChannelPartyId(row.get("primary_channel_party_id") == null ? null : ((Number) row.get("primary_channel_party_id")).longValue());
        vo.setChannelName((String) row.get("channel_name"));
        vo.setLockVersion(row.get("lock_version") == null ? null : ((Number) row.get("lock_version")).intValue());
        BigDecimal cost = decimal(row.get("cost_price"));
        vo.setCostPriceSource(cost != null ? "opportunity" : null);
        if (cost == null && decimal(row.get("quote_cost")) != null) {
            cost = decimal(row.get("quote_cost"));
            vo.setCostPriceSource("quote");
        }
        BigDecimal agreed = decimal(row.get("agreed_price"));
        vo.setAgreedPriceSource(agreed != null ? "opportunity" : null);
        if (agreed == null && decimal(row.get("quote_agreed")) != null) {
            agreed = decimal(row.get("quote_agreed"));
            vo.setAgreedPriceSource("quote");
        }
        BigDecimal contract = decimal(row.get("contract_amount"));
        vo.setCostPrice(cost);
        vo.setAgreedPrice(agreed);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(decimal(row.get("received_amount")));
        vo.setActualCost(zero(decimal(row.get("actual_cost"))));
        vo.setEndCustomerPaid(zero(decimal(row.get("end_customer_paid"))));
        vo.setCostGap(cost != null && agreed != null ? cost.subtract(agreed) : null);
        BigDecimal excelRetained = decimal(row.get("retained_profit"));
        if (excelRetained != null) {
            vo.setRetainedProfit(excelRetained);
            vo.setRetainedOrigin("excel");
        } else if (cost != null && agreed != null && agreed.compareTo(cost) > 0) {
            vo.setRetainedProfit(agreed.subtract(cost));
            vo.setRetainedOrigin("derived");
        }
        vo.setSettlementMethod((String) row.get("settlement_method"));
        vo.setDebtSinceDate(row.get("debt_since_date") == null ? null
                : ((java.sql.Date) row.get("debt_since_date")).toLocalDate());
        vo.setCollectionPartyId(row.get("collection_party_id") == null ? null : ((Number) row.get("collection_party_id")).longValue());
        vo.setCollectionPartyName((String) row.get("collection_name"));
        BigDecimal contractFee = zero(decimal(row.get("contract_fee")));
        BigDecimal receiptFee = zero(decimal(row.get("receipt_fee")));
        vo.setContractFeeAmount(contractFee);
        vo.setReceiptFeeAmount(receiptFee);
        vo.setContactPhone(StrUtil.blankToDefault((String) row.get("contact_phone"), null));
        List<String> missing = new ArrayList<>();
        if (agreed != null && contract != null) {
            BigDecimal raw = agreed.subtract(contract);
            BigDecimal gap = raw.subtract(contractFee);
            // 通道费只解释差额，不会让本来不欠的项目变成负数；超出时按 0 并提示核对
            if (contractFee.signum() > 0 && raw.signum() >= 0 && gap.signum() < 0) {
                gap = BigDecimal.ZERO;
                missing.add("通道费大于约定价与合同价之差，请核对");
            }
            vo.setCollectionGap(gap);
        }
        if (cost == null) {
            missing.add("成本价");
        }
        if (agreed == null) {
            missing.add("约定价");
        }
        if (contract == null) {
            missing.add("本方合同未签");
        }
        vo.setMissing(missing.isEmpty() ? null : String.join("、", missing));
        return vo;
    }

    public DebtSummaryRespVO summary() {
        DebtSummaryRespVO vo = summaryOf(projects());
        fillOverduePromise(vo, null);
        return vo;
    }

    /** 供系统任务与统一指标（老板四个数）使用，跳过登录用户权限校验；口径与 {@link #summary()} 完全相同 */
    public DebtSummaryRespVO summaryAsSystem() {
        DebtSummaryRespVO vo = summaryOf(queryProjects());
        fillOverduePromise(vo, null);
        return vo;
    }

    /**
     * 「已到期没还的承诺」金额与条数一次算清。
     *
     * <p>条数要和金额同一口径（承诺日已过、仍挂着 open/partial）：页面写的「其中已到期没还的承诺 X」
     * 如果只有金额，看不出一共几笔——一笔 5 万和十笔各 5 千，催法完全不同。
     */
    private void fillOverduePromise(DebtSummaryRespVO vo, Long channelPartyId) {
        BigDecimal[] result = overduePromise(channelPartyId);
        vo.setOverduePromiseAmount(result[0]);
        vo.setOverduePromiseCount(result[1].intValue());
    }

    /**
     * 已经到期、承诺过但还没还的钱：承诺日已过，且状态仍为 open / partial。
     * 金额按「承诺金额 − 已兑现」算；没写金额的承诺（如「年底前处理」）不参与求和，但会体现在 {@link #overduePromiseCount}。
     * 这部分钱本来就躺在「还欠」里，单独列出来是为了不让近期的一笔还款把它盖住。
     *
     * @param channelPartyId 渠道主体编号，null 表示全部；0 表示未指定渠道
     */
    private BigDecimal[] overduePromise(Long channelPartyId) {
        Long tenant = ChannelTenantContext.tenantId();
        StringBuilder sql = new StringBuilder("SELECT p.channel_party_id, p.amount, p.fulfilled_amount FROM channel_debt_promise p"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status IN ('open','partial') AND p.promised_date<=CURRENT_DATE");
        List<Object> args = new ArrayList<>();
        args.add(tenant);
        if (channelPartyId != null) {
            if (channelPartyId == 0L) {
                sql.append(" AND p.channel_party_id IS NULL");
            } else {
                sql.append(" AND p.channel_party_id=?");
                args.add(channelPartyId);
            }
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal count = BigDecimal.ZERO;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            count = count.add(BigDecimal.ONE);
            BigDecimal amount = decimal(row.get("amount"));
            if (amount == null) {
                continue;
            }
            // 兑现得比承诺还多时不能倒扣别的承诺，这一段按 0 计
            BigDecimal open = amount.subtract(zero(decimal(row.get("fulfilled_amount"))));
            if (open.signum() > 0) {
                total = total.add(open);
            }
        }
        return new BigDecimal[]{total, count};
    }

    private DebtSummaryRespVO summaryOf(List<DebtProjectRespVO> projects) {
        BigDecimal[] split = repaidSplit();
        DebtSummaryRespVO vo = summarize(projects, split[0].add(split[1]));
        applyRepaidSplit(vo, split);
        applyRepaidThisYear(vo, repaidSplitThisYear());
        BigDecimal[] manual = new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        retainedManual().values().forEach(item -> {
            manual[0] = manual[0].add(item[0]);
            manual[1] = manual[1].add(item[1]);
        });
        applyRetained(vo, manual);
        return vo;
    }

    private static void applyRepaidSplit(DebtSummaryRespVO vo, BigDecimal[] split) {
        vo.setCashRepaidAmount(split == null ? BigDecimal.ZERO : split[0]);
        vo.setOffsetRepaidAmount(split == null ? BigDecimal.ZERO : split[1]);
    }

    /** 留存利润手工记录按渠道汇总：渠道键 → [补记, 支出] */
    private Map<Long, BigDecimal[]> retainedManual() {
        Map<Long, BigDecimal[]> result = new java.util.HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT channel_party_id, direction, SUM(amount) AS amount"
                + " FROM channel_retained_profit_entry WHERE tenant_id=? AND deleted=0 GROUP BY channel_party_id, direction",
                ChannelTenantContext.tenantId())) {
            Long key = channelKey(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            BigDecimal[] pair = result.computeIfAbsent(key, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            int index = "in".equals(row.get("direction")) ? 0 : 1;
            pair[index] = pair[index].add(zero(decimal(row.get("amount"))));
        }
        return result;
    }

    private static void applyRetained(DebtSummaryRespVO vo, BigDecimal[] manual) {
        BigDecimal in = manual == null ? BigDecimal.ZERO : manual[0];
        BigDecimal out = manual == null ? BigDecimal.ZERO : manual[1];
        vo.setRetainedInAmount(in);
        vo.setRetainedOutAmount(out);
        vo.setRetainedBalance(zero(vo.getRetainedProjectAmount()).add(in).subtract(out));
    }

    /**
     * 单个渠道的欠款：只算主渠道为它的项目，减去登记到它名下的还款。
     *
     * @param channelPartyId 渠道主体编号；0 表示未指定渠道
     */
    public DebtSummaryRespVO summary(Long channelPartyId) {
        if (channelPartyId == null) {
            return summary();
        }
        DebtSummaryRespVO vo = byChannel().stream().filter(item -> channelPartyId.equals(item.getChannelPartyId())).findFirst()
                .orElseGet(() -> {
                    DebtSummaryRespVO empty = summarize(List.of(), BigDecimal.ZERO);
                    empty.setChannelPartyId(channelPartyId);
                    return empty;
                });
        fillOverduePromise(vo, channelPartyId);
        return vo;
    }

    public List<DebtProjectRespVO> projects(Long channelPartyId) {
        List<DebtProjectRespVO> all = projects();
        if (channelPartyId == null) {
            return all;
        }
        return all.stream().filter(project -> channelPartyId.equals(channelKey(project.getChannelPartyId()))).toList();
    }

    /** 按渠道汇总：项目按主渠道归属，还款按登记的渠道冲减；未指定渠道的单独一行（编号 0） */
    public List<DebtSummaryRespVO> byChannel() {
        return byChannelOf(projects());
    }

    /** 按渠道汇总（系统身份，跳过登录权限校验，供报告 / 备份 / 迁移对账用） */
    public List<DebtSummaryRespVO> byChannelAsSystem() {
        return byChannelOf(projectsAsSystem());
    }

    /** 单个渠道（或全部）的欠款汇总，跳过登录权限校验，供报告类服务使用；口径与欠款页相同 */
    public DebtSummaryRespVO summaryAsSystem(Long channelPartyId) {
        if (channelPartyId == null) {
            return summaryAsSystem();
        }
        return byChannelOf(queryProjects()).stream().filter(item -> channelPartyId.equals(item.getChannelPartyId())).findFirst()
                .orElseGet(() -> {
                    DebtSummaryRespVO empty = summarize(List.of(), BigDecimal.ZERO);
                    empty.setChannelPartyId(channelPartyId);
                    return empty;
                });
    }

    /**
     * 按渠道汇总（内部实现）。
     *
     * <p>还款口径（F-26）：只登记了金额、没选渠道的还款，若系统里只有一个渠道，直接计入该渠道
     * （避免「未指定渠道 −101 / 0 个项目」这种负数行把渠道账和总账拉开一分钱）；只有多个渠道时才单列
     * 「未分配到渠道的还款」（编号 0），并在前端说明。各渠道合计 + 未分配 = 总账，一分不差。
     */
    private List<DebtSummaryRespVO> byChannelOf(List<DebtProjectRespVO> all) {
        Map<Long, List<DebtProjectRespVO>> grouped = new java.util.LinkedHashMap<>();
        Map<Long, String> names = new java.util.HashMap<>();
        for (DebtProjectRespVO project : all) {
            Long key = channelKey(project.getChannelPartyId());
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(project);
            names.putIfAbsent(key, project.getChannelName());
        }
        // 先把全部年份 / 今年的还款按渠道键原样汇总（此时还不会把未分配还款并入任何渠道）
        Map<Long, BigDecimal[]> repaidRaw = aggregateRepaidByChannel(false, names);
        Map<Long, BigDecimal[]> repaidThisYearRaw = aggregateRepaidByChannel(true, null);
        // 真实渠道 = 项目里的渠道 ∪ 还款里的渠道（都不含未指定 0）：
        // 只有「恰好 1 个真实渠道」且没有未指定渠道的项目时，才把未分配还款并入这个唯一渠道，
        // 否则单列为 key 0。这样「渠道 1 有项目 + 渠道 30 只有还款」算 2 个真实渠道，NULL 还款不会被错并进渠道 1。
        java.util.Set<Long> realChannels = new java.util.HashSet<>();
        grouped.keySet().stream().filter(key -> key != 0L).forEach(realChannels::add);
        repaidRaw.keySet().stream().filter(key -> key != 0L).forEach(realChannels::add);
        boolean hasUnassignedProjects = grouped.containsKey(0L);
        Long soleChannelKey = (realChannels.size() == 1L && !hasUnassignedProjects)
                ? realChannels.iterator().next()
                : null;
        // 只有 1 个真实渠道：未分配（key 0）的还款与留存都并入该渠道，避免孤立的 key 0 行
        final Map<Long, BigDecimal[]> repaid = soleChannelKey != null
                ? foldUnassignedByChannel(repaidRaw, soleChannelKey) : repaidRaw;
        final Map<Long, BigDecimal[]> repaidThisYear = soleChannelKey != null
                ? foldUnassignedByChannel(repaidThisYearRaw, soleChannelKey) : repaidThisYearRaw;
        Map<Long, BigDecimal[]> retained = retainedManual();
        // 唯一渠道时，未分配到渠道的留存补记/支出也并入该渠道（与还款同口径，避免 key 0 孤行）
        if (soleChannelKey != null && retained.containsKey(0L)) {
            BigDecimal[] unassignedRetained = retained.remove(0L);
            BigDecimal[] target = retained.computeIfAbsent(soleChannelKey, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            target[0] = target[0].add(unassignedRetained[0]);
            target[1] = target[1].add(unassignedRetained[1]);
        }
        retained.keySet().forEach(key -> grouped.computeIfAbsent(key, k -> new ArrayList<>()));
        // 只有还款、没有可见项目的渠道（以及多渠道时 key 0 的未分配还款）也要成行，
        // 否则这些还款凭空消失、byChannel 合计 ≠ summary 总账（F-26）。
        repaid.keySet().forEach(key -> grouped.computeIfAbsent(key, k -> new ArrayList<>()));
        List<DebtSummaryRespVO> result = new ArrayList<>();
        grouped.forEach((key, projects) -> {
            BigDecimal[] split = repaid.getOrDefault(key, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            DebtSummaryRespVO vo = summarize(projects, split[0].add(split[1]));
            applyRepaidSplit(vo, split);
            applyRepaidThisYear(vo, repaidThisYear.getOrDefault(key, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO}));
            applyRetained(vo, retained.get(key));
            vo.setChannelPartyId(key);
            if (key == 0L) {
                // key 0 行按内容命名：有项目 → 「未指定渠道」；只有还款（无项目）→ 「未分配到渠道的还款」
                vo.setChannelName(projects.isEmpty() ? "未分配到渠道的还款" : "未指定渠道");
            } else {
                vo.setChannelName(StrUtil.blankToDefault(names.get(key), "渠道 " + key));
            }
            result.add(vo);
        });
        result.sort((a, b) -> b.getOutstandingAmount().compareTo(a.getOutstandingAmount()));
        return result;
    }

    private static Long channelKey(Long channelPartyId) {
        return channelPartyId == null ? 0L : channelPartyId;
    }

    /**
     * 接单影响预估（只读，不落库）：本项目两项差额、该渠道欠款接单前后、历史压价与回款周期、底线触线提示。
     */
    public DebtSimulateRespVO simulate(DebtSimulateReqVO request) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        DebtSimulateRespVO vo = new DebtSimulateRespVO();
        BigDecimal cost = request.getCostPrice();
        BigDecimal agreed = request.getAgreedPrice();
        BigDecimal contract = request.getExpectedContractAmount();
        BigDecimal costGap = cost != null && agreed != null ? cost.subtract(agreed) : null;
        BigDecimal collectionGap = agreed != null && contract != null ? agreed.subtract(contract) : null;
        vo.setCostGap(costGap);
        vo.setCollectionGap(collectionGap);
        BigDecimal projectGap = BigDecimal.ZERO;
        if (costGap != null && costGap.signum() > 0) {
            projectGap = projectGap.add(costGap);
        }
        if (collectionGap != null && collectionGap.signum() > 0) {
            projectGap = projectGap.add(collectionGap);
        }
        vo.setProjectGap(projectGap);

        BigDecimal currentDebt = zero(summary(request.getChannelPartyId()).getOwedAmount());
        vo.setCurrentDebt(currentDebt);
        BigDecimal afterDebt = currentDebt.add(projectGap);
        vo.setAfterDebt(afterDebt);

        List<DebtProjectRespVO> history = projects(request.getChannelPartyId()).stream()
                .filter(project -> request.getOpportunityId() == null || !request.getOpportunityId().equals(project.getOpportunityId()))
                .toList();
        BigDecimal cutSum = BigDecimal.ZERO;
        int cutCount = 0;
        for (DebtProjectRespVO project : history) {
            BigDecimal historyCost = project.getCostPrice();
            BigDecimal historyContract = project.getContractAmount();
            if (historyCost != null && historyCost.signum() > 0 && historyContract != null) {
                cutSum = cutSum.add(historyCost.subtract(historyContract).divide(historyCost, 6, RoundingMode.HALF_UP));
                cutCount++;
            }
        }
        if (cutCount > 0) {
            BigDecimal avg = cutSum.divide(BigDecimal.valueOf(cutCount), 6, RoundingMode.HALF_UP);
            vo.setAvgPriceCutRate(avg);
            if (agreed != null) {
                vo.setSuggestedContractAmount(agreed.multiply(BigDecimal.ONE.subtract(avg)).setScale(2, RoundingMode.HALF_UP));
            }
        }
        vo.setAvgCollectionDays(null);
        vo.setWarnings(ruleService.evaluate(request.getChannelPartyId(), cost, agreed, contract, projectGap, afterDebt));
        return vo;
    }

    static DebtSummaryRespVO summarize(List<DebtProjectRespVO> projects, BigDecimal repaid) {
        DebtSummaryRespVO vo = new DebtSummaryRespVO();
        BigDecimal costGap = BigDecimal.ZERO;
        BigDecimal costNegative = BigDecimal.ZERO;
        BigDecimal collectionGap = BigDecimal.ZERO;
        BigDecimal collectionNegative = BigDecimal.ZERO;
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        int costCount = 0;
        int collectionCount = 0;
        int missing = 0;
        BigDecimal missingContract = BigDecimal.ZERO;
        BigDecimal contractFee = BigDecimal.ZERO;
        BigDecimal receiptFee = BigDecimal.ZERO;
        BigDecimal retainedProject = BigDecimal.ZERO;
        for (DebtProjectRespVO project : projects) {
            retainedProject = retainedProject.add(zero(project.getRetainedProfit()));
            contractFee = contractFee.add(zero(project.getContractFeeAmount()));
            receiptFee = receiptFee.add(zero(project.getReceiptFeeAmount()));
            if (project.getCostGap() != null) {
                if (project.getCostGap().signum() > 0) {
                    costGap = costGap.add(project.getCostGap());
                    costCount++;
                } else {
                    costNegative = costNegative.add(project.getCostGap());
                }
            }
            if (project.getCollectionGap() != null) {
                if (project.getCollectionGap().signum() > 0) {
                    collectionGap = collectionGap.add(project.getCollectionGap());
                    collectionCount++;
                } else {
                    collectionNegative = collectionNegative.add(project.getCollectionGap());
                }
            }
            if (project.getCostPrice() == null || project.getAgreedPrice() == null) {
                missing++;
                if (project.getContractAmount() != null) {
                    missingContract = missingContract.add(project.getContractAmount());
                }
            }
            if (project.getContractAmount() != null) {
                contract = contract.add(project.getContractAmount());
            }
            if (project.getReceivedAmount() != null) {
                received = received.add(project.getReceivedAmount());
            }
        }
        BigDecimal owed = costGap.add(collectionGap);
        BigDecimal paid = repaid == null ? BigDecimal.ZERO : repaid;
        vo.setProjectCount(projects.size());
        vo.setCostGapAmount(costGap);
        vo.setCostGapCount(costCount);
        vo.setCollectionGapAmount(collectionGap);
        vo.setCollectionGapCount(collectionCount);
        vo.setOwedAmount(owed);
        vo.setRepaidAmount(paid);
        vo.setOutstandingAmount(owed.subtract(paid));
        vo.setCostGapNegativeAmount(costNegative);
        vo.setCollectionGapNegativeAmount(collectionNegative);
        vo.setMissingCount(missing);
        vo.setMissingContractAmount(missingContract);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(contract.subtract(received).subtract(receiptFee).max(BigDecimal.ZERO));
        vo.setContractFeeAmount(contractFee);
        vo.setReceiptFeeAmount(receiptFee);
        vo.setFeeAmount(contractFee.add(receiptFee));
        vo.setRetainedProjectAmount(retainedProject);
        applyRetained(vo, null);
        return vo;
    }

    // ============================== 还款 ==============================

    public List<DebtRepaymentRespVO> repayments() {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        return jdbcTemplate.query("SELECT r.id, r.channel_party_id, p.name AS party_name, r.amount, r.repaid_date, r.repay_kind,"
                        + " r.offset_opportunity_id, o.name AS offset_opportunity_name, r.remark, r.creator, r.create_time"
                        + " FROM channel_debt_repayment r LEFT JOIN channel_party p ON p.id=r.channel_party_id"
                        + " AND p.tenant_id=r.tenant_id LEFT JOIN channel_opportunity o ON o.id=r.offset_opportunity_id AND o.tenant_id=r.tenant_id"
                        + " WHERE r.tenant_id=? AND r.deleted=0 ORDER BY r.repaid_date DESC, r.id DESC",
                (rs, index) -> {
                    DebtRepaymentRespVO vo = new DebtRepaymentRespVO();
                    vo.setId(rs.getLong("id"));
                    long party = rs.getLong("channel_party_id");
                    vo.setChannelPartyId(rs.wasNull() ? null : party);
                    vo.setChannelPartyName(rs.getString("party_name"));
                    vo.setAmount(rs.getBigDecimal("amount"));
                    Date date = rs.getDate("repaid_date");
                    vo.setRepaidDate(date == null ? null : date.toLocalDate());
                    vo.setRepayKind(rs.getString("repay_kind"));
                    long offset = rs.getLong("offset_opportunity_id");
                    vo.setOffsetOpportunityId(rs.wasNull() ? null : offset);
                    vo.setOffsetOpportunityName(rs.getString("offset_opportunity_name"));
                    vo.setRemark(rs.getString("remark"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createRepayment(DebtRepaymentSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.amount(request.getAmount(), true);
        Long tenant = ChannelTenantContext.tenantId();
        String key = requireRequestKey(request.getRequestKey(), "还款登记");
        boolean offset = "offset".equals(request.getRepayKind());
        LocalDate date = request.getRepaidDate() == null ? LocalDate.now() : request.getRepaidDate();
        // R5-06：预查命中已存在的同 requestKey，也要比对载荷——一致按幂等返回，不一致明确报冲突
        Long replayed = idempotentRepayment(key, request, offset, date);
        if (replayed != null) {
            return replayed;
        }
        if (request.getChannelPartyId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getChannelPartyId(), tenant);
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
        if (offset) {
            if (request.getOffsetOpportunityId() == null) {
                throw exception(INVALID_REFERENCE);
            }
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getOffsetOpportunityId(), tenant);
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
        String actor = businessGuard.actor().toString();
        Long repaymentId;
        try {
            repaymentId = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_debt_repayment(channel_party_id, amount, repaid_date, repay_kind, non_cash,"
                            + " offset_opportunity_id, request_key, remark, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    request.getChannelPartyId(), request.getAmount(), Date.valueOf(date), offset ? "offset" : "cash", offset,
                    offset ? request.getOffsetOpportunityId() : null, key,
                    StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), actor, actor, tenant);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // R5-06：并发下两次相同 requestKey 同时进来，后到的那笔撞 uk_debt_repayment_request。
            // 回查已存在的那笔，比对金额/渠道/日期/方式，一致就按幂等返回，不一致明确报业务错误（而非当作成功）。
            return idempotentRepayment(key, request, offset, date);
        }
        // 还了钱自动兑现该渠道的承诺（按承诺日期先后）
        promiseSettlement.apply(repaymentId, request.getChannelPartyId(), request.getAmount(), date, actor);
        return repaymentId;
    }

    /** 撞幂等键时回查已落库的那笔，比对这次提交的载荷，一致返回其 id，不一致报「幂等键已用于不同业务内容」。 */
    /** 按 requestKey 回查已落库的那笔，比对载荷：一致返回其 id；不一致报冲突；不存在返回 null（交给调用方插入）。 */
    private Long idempotentRepayment(String key, DebtRepaymentSaveReqVO request, boolean offset, LocalDate date) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, channel_party_id, amount, repay_kind, offset_opportunity_id FROM channel_debt_repayment"
                        + " WHERE tenant_id=? AND request_key=? ORDER BY id LIMIT 1 FOR SHARE", ChannelTenantContext.tenantId(), key);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        BigDecimal amount = row.get("amount") instanceof BigDecimal value ? value : new BigDecimal(String.valueOf(row.get("amount")));
        Long party = row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue();
        Long offsetId = row.get("offset_opportunity_id") == null ? null : ((Number) row.get("offset_opportunity_id")).longValue();
        boolean sameParty = java.util.Objects.equals(party, request.getChannelPartyId());
        boolean sameKind = java.util.Objects.equals(String.valueOf(row.get("repay_kind")), offset ? "offset" : "cash");
        boolean sameOffset = java.util.Objects.equals(offsetId, offset ? request.getOffsetOpportunityId() : null);
        if (amount.compareTo(request.getAmount()) != 0 || !sameParty || !sameKind || !sameOffset) {
            throw new ServiceException(IDEMPOTENCY_CONFLICT.getCode(), "幂等键已用于不同业务内容");
        }
        return ((Number) row.get("id")).longValue();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRepayment(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        businessGuard.requirePermission("channel:finance:secret");
        String actor = businessGuard.actor().toString();
        int updated = jdbcTemplate.update("UPDATE channel_debt_repayment SET deleted=1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                actor, id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
        promiseSettlement.revert(id, actor);
    }

    /**
     * 已还按方式拆分：[现金, 项目抵债]，全部年份。
     *
     * <p>还欠 = 欠款合计 − 已还，这里的「已还」必须是全部年份，否则跨年后往年还款被剔除，
     * 还欠总额会凭空跳涨、和分渠道合计对不上。展示「今年已还」请用 {@link #repaidSplitThisYear()}。
     */
    private BigDecimal[] repaidSplit() {
        return repaidSplit(null);
    }

    /** 今年已还按方式拆分：[现金, 项目抵债]；只用于「今年已还」这一格展示 */
    private BigDecimal[] repaidSplitThisYear() {
        return repaidSplit(" AND YEAR(repaid_date)=YEAR(CURDATE())");
    }

    /**
     * 按渠道键原样汇总还款：[0]=现金, [1]=项目抵债。未指定渠道的还款停在 key 0，是否并入唯一渠道由调用方决定。
     *
     * @param thisYearOnly true 只统计当年 repaid_date（供「今年已还」）
     * @param namesOut     可选：把渠道名补进传入的 map（keyed by 渠道键）
     */
    private Map<Long, BigDecimal[]> aggregateRepaidByChannel(boolean thisYearOnly, Map<Long, String> namesOut) {
        Map<Long, BigDecimal[]> result = new java.util.HashMap<>();
        String sql = "SELECT r.channel_party_id, p.name, r.repay_kind, SUM(r.amount) AS amount"
                + " FROM channel_debt_repayment r LEFT JOIN channel_party p ON p.id=r.channel_party_id AND p.tenant_id=r.tenant_id"
                + " WHERE r.tenant_id=? AND r.deleted=0"
                + (thisYearOnly ? " AND YEAR(r.repaid_date)=YEAR(CURDATE())" : "")
                + " GROUP BY r.channel_party_id, p.name, r.repay_kind";
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            Long key = channelKey(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            BigDecimal[] pair = result.computeIfAbsent(key, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            int index = "offset".equals(row.get("repay_kind")) ? 1 : 0;
            pair[index] = pair[index].add(zero(decimal(row.get("amount"))));
            if (namesOut != null && row.get("name") instanceof String name && !name.isBlank()) {
                namesOut.putIfAbsent(key, name);
            }
        }
        return result;
    }

    /** 把 key 0（未指定渠道）的还款并入唯一渠道，返回新 map；key 0 无数据时原样返回 */
    private static Map<Long, BigDecimal[]> foldUnassignedByChannel(Map<Long, BigDecimal[]> byChannel, Long target) {
        BigDecimal[] unassigned = byChannel.get(0L);
        if (unassigned == null) {
            return byChannel;
        }
        Map<Long, BigDecimal[]> merged = new java.util.HashMap<>(byChannel);
        merged.remove(0L);
        BigDecimal[] dst = merged.computeIfAbsent(target, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        dst[0] = dst[0].add(unassigned[0]);
        dst[1] = dst[1].add(unassigned[1]);
        return merged;
    }

    private static void applyRepaidThisYear(DebtSummaryRespVO vo, BigDecimal[] split) {
        BigDecimal cash = split == null ? BigDecimal.ZERO : split[0];
        BigDecimal offset = split == null ? BigDecimal.ZERO : split[1];
        vo.setCashRepaidThisYearAmount(cash);
        vo.setOffsetRepaidThisYearAmount(offset);
        vo.setRepaidThisYearAmount(cash.add(offset));
    }

    private BigDecimal[] repaidSplit(String extraWhere) {
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal offset = BigDecimal.ZERO;
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT repay_kind, COALESCE(SUM(amount),0) AS amount"
                + " FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0" + (extraWhere == null ? "" : extraWhere)
                + " GROUP BY repay_kind", ChannelTenantContext.tenantId())) {
            BigDecimal amount = zero(decimal(row.get("amount")));
            if ("offset".equals(row.get("repay_kind"))) {
                offset = offset.add(amount);
            } else {
                cash = cash.add(amount);
            }
        }
        return new BigDecimal[]{cash, offset};
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    // ============================== 留存利润 ==============================

    /**
     * 留存利润台账：项目留存（原表值或约定价−成本价的正数部分，按主渠道归属）+ 手工补记 − 支出。
     * 留存是电信多给我们、存在我们公司的钱，单独列出，不抵扣欠款。
     *
     * @param channelPartyId 只看某个渠道；0 为未指定渠道；为空看全部
     */
    public RetainedLedgerRespVO retainedLedger(Long channelPartyId) {
        RetainedLedgerRespVO ledger = new RetainedLedgerRespVO();
        for (DebtProjectRespVO project : projects(channelPartyId)) {
            if (project.getRetainedProfit() == null || project.getRetainedProfit().signum() <= 0) {
                continue;
            }
            RetainedLedgerRespVO.ProjectItem item = new RetainedLedgerRespVO.ProjectItem();
            item.setOpportunityId(project.getOpportunityId());
            item.setOpportunityName(project.getOpportunityName());
            item.setChannelPartyId(project.getChannelPartyId());
            item.setChannelName(project.getChannelName());
            item.setCostPrice(project.getCostPrice());
            item.setAgreedPrice(project.getAgreedPrice());
            item.setAmount(project.getRetainedProfit());
            item.setOrigin(project.getRetainedOrigin());
            ledger.getProjects().add(item);
            ledger.setProjectAmount(ledger.getProjectAmount().add(project.getRetainedProfit()));
        }
        StringBuilder sql = new StringBuilder("SELECT e.*, p.name AS channel_name, op.name AS opportunity_name FROM channel_retained_profit_entry e"
                + " LEFT JOIN channel_party p ON p.id=e.channel_party_id AND p.tenant_id=e.tenant_id"
                + " LEFT JOIN channel_opportunity op ON op.id=e.opportunity_id AND op.tenant_id=e.tenant_id"
                + " WHERE e.tenant_id=? AND e.deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (channelPartyId != null) {
            sql.append(channelPartyId == 0L ? " AND e.channel_party_id IS NULL" : " AND e.channel_party_id=?");
            if (channelPartyId != 0L) {
                args.add(channelPartyId);
            }
        }
        sql.append(" ORDER BY e.occurred_date DESC, e.id DESC");
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            RetainedLedgerRespVO.Entry entry = new RetainedLedgerRespVO.Entry();
            entry.setId(((Number) row.get("id")).longValue());
            entry.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            entry.setChannelName((String) row.get("channel_name"));
            entry.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            entry.setOpportunityName((String) row.get("opportunity_name"));
            entry.setDirection((String) row.get("direction"));
            entry.setAmount(decimal(row.get("amount")));
            Object date = row.get("occurred_date");
            entry.setOccurredDate(date instanceof Date sqlDate ? sqlDate.toLocalDate() : date instanceof LocalDate local ? local : null);
            entry.setPurpose((String) row.get("purpose"));
            entry.setSource((String) row.get("source"));
            entry.setCreator((String) row.get("creator"));
            ledger.getEntries().add(entry);
            if ("in".equals(entry.getDirection())) {
                ledger.setInAmount(ledger.getInAmount().add(entry.getAmount()));
            } else {
                ledger.setOutAmount(ledger.getOutAmount().add(entry.getAmount()));
            }
        }
        ledger.setBalance(ledger.getProjectAmount().add(ledger.getInAmount()).subtract(ledger.getOutAmount()));
        return ledger;
    }

    /** 留存利润支出（如商务费）或补记 */
    @Transactional(rollbackFor = Exception.class)
    public Long createRetained(RetainedEntrySaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.amount(request.getAmount(), true);
        if (!List.of("in", "out").contains(request.getDirection())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "只能是支出或补记");
        }
        Long tenant = ChannelTenantContext.tenantId();
        String key = requireRequestKey(request.getRequestKey(), "留存利润");
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_retained_profit_entry WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        Long channel = request.getChannelPartyId();
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), true);
            if (channel == null) {
                channel = jdbcTemplate.queryForList("SELECT primary_channel_party_id FROM channel_opportunity WHERE id=? AND tenant_id=?",
                        Long.class, request.getOpportunityId(), tenant).stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
            }
        }
        if (channel != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, channel, tenant);
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
        String actor = businessGuard.actor().toString();
        LocalDate date = request.getOccurredDate() == null ? LocalDate.now() : request.getOccurredDate();
        Long id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_retained_profit_entry(channel_party_id, opportunity_id, direction, amount, occurred_date,"
                        + " purpose, source, request_key, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                channel, request.getOpportunityId(), request.getDirection(), request.getAmount(), Date.valueOf(date),
                StrUtil.maxLength(StrUtil.trimToNull(request.getPurpose()), 190), StrUtil.maxLength(StrUtil.trimToNull(request.getSource()), 990),
                key, actor, actor, tenant);
        if (request.getOpportunityId() != null) {
            businessGuard.record(request.getOpportunityId(), "retained_profit", id, "create", null,
                    Map.of("direction", request.getDirection(), "amount", request.getAmount()),
                    ("out".equals(request.getDirection()) ? "留存利润支出 " : "补记留存利润 ") + request.getAmount().stripTrailingZeros().toPlainString()
                            + " 元" + (StrUtil.isBlank(request.getPurpose()) ? "" : "（" + request.getPurpose().trim() + "）"));
        }
        return id;
    }

    public void deleteRetained(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        businessGuard.requirePermission("channel:finance:secret");
        int updated = jdbcTemplate.update("UPDATE channel_retained_profit_entry SET deleted=1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    // ============================== 补齐缺价格 ==============================

    /**
     * 缺价格的项目：计入欠款范围（已赢单或已签本方合同、未丢单）但有效成本价或约定价为空，或合同额为 0；
     * 同时列出已标记「不计欠款」的项目，便于恢复。
     *
     * @param channelPartyId 只看某个主渠道；0 表示未指定渠道；为空看全部
     */
    public List<MissingPriceRespVO> missingPrices(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        String signedContract = "EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String sql = "SELECT op.id, op.name, op.stage, op.lock_version, op.cost_price, op.agreed_price, op.primary_channel_party_id,"
                + " op.debt_exempt, op.debt_exempt_reason,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT q.our_cost_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + "   AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1) AS quote_cost,"
                + " (SELECT q.channel_settlement_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + "   AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1) AS quote_agreed,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost'"
                + " AND (op.stage='won' OR " + signedContract + ") AND " + businessGuard.visibility("op", false)
                + " ORDER BY op.debt_exempt, op.closed_time IS NULL, op.closed_time DESC, op.id DESC";
        List<MissingPriceRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            Long channel = row.get("primary_channel_party_id") == null ? null : ((Number) row.get("primary_channel_party_id")).longValue();
            if (channelPartyId != null && !channelPartyId.equals(channelKey(channel))) {
                continue;
            }
            BigDecimal cost = decimal(row.get("cost_price"));
            BigDecimal agreed = decimal(row.get("agreed_price"));
            BigDecimal quoteCost = decimal(row.get("quote_cost"));
            BigDecimal quoteAgreed = decimal(row.get("quote_agreed"));
            BigDecimal contract = decimal(row.get("contract_amount"));
            boolean exempt = bool(row.get("debt_exempt"));
            boolean missingCost = cost == null && quoteCost == null;
            boolean missingAgreed = agreed == null && quoteAgreed == null;
            boolean contractAbnormal = contract != null && contract.signum() == 0;
            if (!exempt && !missingCost && !missingAgreed && !contractAbnormal) {
                continue;
            }
            MissingPriceRespVO vo = new MissingPriceRespVO();
            vo.setOpportunityId(((Number) row.get("id")).longValue());
            vo.setOpportunityName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setLockVersion(((Number) row.get("lock_version")).intValue());
            vo.setChannelPartyId(channel);
            vo.setChannelName((String) row.get("channel_name"));
            vo.setCostPrice(cost);
            vo.setAgreedPrice(agreed);
            vo.setQuoteCost(quoteCost);
            vo.setQuoteAgreed(quoteAgreed);
            vo.setContractAmount(contract);
            vo.setMissingCost(missingCost);
            vo.setMissingAgreed(missingAgreed);
            vo.setContractAbnormal(contractAbnormal);
            vo.setExempt(exempt);
            vo.setExemptReason((String) row.get("debt_exempt_reason"));
            result.add(vo);
        }
        return result;
    }

    /** 批量保存三价：逐个独立提交，单个失败（如并发修改）不影响其他项目 */
    public List<DebtBatchResultVO> updatePricesBatch(List<OpportunityPriceReqVO> items) {
        businessGuard.requirePermission("channel:opportunity:update");
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        List<DebtBatchResultVO> results = new ArrayList<>();
        for (OpportunityPriceReqVO item : items) {
            DebtBatchResultVO result = new DebtBatchResultVO();
            result.setOpportunityId(item.getId());
            try {
                transaction.executeWithoutResult(status -> opportunityService.updatePrices(item));
                result.setSuccess(true);
            } catch (RuntimeException error) {
                result.setSuccess(false);
                result.setError(error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            }
            results.add(result);
        }
        return results;
    }

    /** 设置或取消「不计欠款」：标记后该项目不计入欠款，也不再提示缺价格 */
    @Transactional(rollbackFor = Exception.class)
    public void setExempt(DebtExemptReqVO request) {
        businessGuard.requirePermission("channel:opportunity:update");
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        businessGuard.lockOpportunity(request.getOpportunityId());
        boolean exempt = Boolean.TRUE.equals(request.getExempt());
        String reason = StrUtil.trimToNull(request.getReason());
        if (exempt && reason == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请填写不计欠款的原因");
        }
        Map<String, Object> current = jdbcTemplate.queryForMap("SELECT debt_exempt, debt_exempt_reason FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", request.getOpportunityId(), ChannelTenantContext.tenantId());
        jdbcTemplate.update("UPDATE channel_opportunity SET debt_exempt=?, debt_exempt_reason=?, lock_version=lock_version+1, updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", exempt, exempt ? reason : null, businessGuard.actor().toString(),
                request.getOpportunityId(), ChannelTenantContext.tenantId());
        Map<String, Object> before = new java.util.HashMap<>();
        before.put("debtExempt", bool(current.get("debt_exempt")));
        before.put("reason", current.get("debt_exempt_reason"));
        Map<String, Object> after = new java.util.HashMap<>();
        after.put("debtExempt", exempt);
        after.put("reason", exempt ? reason : null);
        businessGuard.record(request.getOpportunityId(), "opportunity", request.getOpportunityId(), "debt_exempt", before, after,
                exempt ? "标记不计欠款：" + reason : "恢复计入欠款");
    }

    private static boolean bool(Object value) {
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof byte[] bytes) {
            return bytes.length > 0 && bytes[0] != 0;
        }
        return value != null && "true".equalsIgnoreCase(value.toString());
    }

    // ============================== 回款通道费 ==============================

    /** 通道费明细；两个条件都为空时列出全部 */
    public List<CollectionFeeRespVO> fees(Long opportunityId, Long collectionPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        StringBuilder sql = new StringBuilder("SELECT f.*, op.name AS opportunity_name, p.name AS party_name FROM channel_collection_fee f"
                + " JOIN channel_opportunity op ON op.id=f.opportunity_id AND op.tenant_id=f.tenant_id"
                + " LEFT JOIN channel_party p ON p.id=f.collection_party_id AND p.tenant_id=f.tenant_id"
                + " WHERE f.tenant_id=? AND f.deleted=0 AND " + businessGuard.visibility("op", false));
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (opportunityId != null) {
            sql.append(" AND f.opportunity_id=?");
            args.add(opportunityId);
        }
        if (collectionPartyId != null) {
            sql.append(" AND f.collection_party_id=?");
            args.add(collectionPartyId);
        }
        sql.append(" ORDER BY f.occurred_date DESC, f.id DESC");
        return jdbcTemplate.query(sql.toString(), (rs, index) -> {
            CollectionFeeRespVO vo = new CollectionFeeRespVO();
            vo.setId(rs.getLong("id"));
            vo.setOpportunityId(rs.getLong("opportunity_id"));
            vo.setOpportunityName(rs.getString("opportunity_name"));
            vo.setCollectionPartyId(rs.getLong("collection_party_id"));
            vo.setCollectionPartyName(rs.getString("party_name"));
            vo.setDeductMode(rs.getString("deduct_mode"));
            vo.setRate(rs.getBigDecimal("rate"));
            vo.setBaseAmount(rs.getBigDecimal("base_amount"));
            vo.setAmount(rs.getBigDecimal("amount"));
            Date date = rs.getDate("occurred_date");
            vo.setOccurredDate(date == null ? null : date.toLocalDate());
            vo.setSource(rs.getString("source"));
            vo.setRemark(rs.getString("remark"));
            vo.setCreator(rs.getString("creator"));
            Timestamp created = rs.getTimestamp("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }, args.toArray());
    }

    /**
     * 登记通道费：按费率时金额 = 基数 × 费率（基数默认取约定价）；回款通道默认取商机上的回款通道。
     * 通道费单独留存，不计入欠款；签约时扣的从实际收款差额中扣除，回款时扣的从未收中扣除。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFee(CollectionFeeSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        Long tenant = ChannelTenantContext.tenantId();
        String key = requireRequestKey(request.getRequestKey(), "通道费");
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_collection_fee WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        if (!List.of("contract", "receipt").contains(request.getDeductMode())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "扣法只能是签约时扣或回款时扣");
        }
        Map<String, Object> opportunity = jdbcTemplate.queryForMap("SELECT op.collection_party_id, " + AGREED_PRICE + " AS agreed"
                + " FROM channel_opportunity op WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", request.getOpportunityId(), tenant);
        Long party = request.getCollectionPartyId() != null ? request.getCollectionPartyId()
                : opportunity.get("collection_party_id") == null ? null : ((Number) opportunity.get("collection_party_id")).longValue();
        if (party == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "该项目没有设置回款通道，请先设置（如季总）或在登记时指定");
        }
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                Integer.class, party, tenant);
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
        BigDecimal rate = request.getRate();
        if (rate != null && rate.compareTo(BigDecimal.ONE) >= 0) {
            // 「6 个点」常被写成 6，按百分数换算
            rate = rate.divide(new BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP);
        }
        if (rate != null && (rate.signum() <= 0 || rate.compareTo(BigDecimal.ONE) >= 0)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "费率应在 0 到 100% 之间");
        }
        BigDecimal base = request.getBaseAmount() != null ? request.getBaseAmount() : decimal(opportunity.get("agreed"));
        BigDecimal amount = request.getAmount();
        if (amount == null && rate != null) {
            if (base == null) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), "按费率计算需要约定价或计费基数");
            }
            amount = base.multiply(rate).setScale(2, java.math.RoundingMode.HALF_UP);
        }
        if (amount == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请填写通道费金额或费率");
        }
        businessGuard.amount(amount, true);
        String actor = businessGuard.actor().toString();
        LocalDate date = request.getOccurredDate() == null ? LocalDate.now() : request.getOccurredDate();
        Long id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_collection_fee(opportunity_id, collection_party_id, deduct_mode, rate, base_amount, amount,"
                        + " occurred_date, request_key, source, remark, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), party, request.getDeductMode(), rate, rate == null ? null : base, amount, Date.valueOf(date), key,
                StrUtil.maxLength(StrUtil.trimToNull(request.getSource()), 990), StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490),
                actor, actor, tenant);
        Map<String, Object> after = new java.util.HashMap<>();
        after.put("deductMode", request.getDeductMode());
        after.put("rate", rate);
        after.put("amount", amount);
        businessGuard.record(request.getOpportunityId(), "collection_fee", id, "create", null, after,
                "登记回款通道费 " + amount.stripTrailingZeros().toPlainString() + " 元（" + ("contract".equals(request.getDeductMode()) ? "签约时扣" : "回款时扣") + "，不计欠款）");
        return id;
    }

    public void deleteFee(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();
        List<Long> opportunities = jdbcTemplate.queryForList("SELECT opportunity_id FROM channel_collection_fee WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenant);
        if (opportunities.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.requireOpportunity(opportunities.get(0), true);
        jdbcTemplate.update("UPDATE channel_collection_fee SET deleted=1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, tenant);
        businessGuard.record(opportunities.get(0), "collection_fee", id, "delete", null, null, "删除回款通道费");
    }

    /** 按回款通道汇总：经它回款的项目、合同额、已收、通道费（含按年） */
    public List<CollectionChannelRespVO> collectionChannels() {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();
        String visible = businessGuard.visibility("op", false);
        Map<Long, CollectionChannelRespVO> result = new java.util.LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT op.collection_party_id AS party_id, p.name, COUNT(*) AS projects,"
                + " SUM((SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")) AS contract_amount,"
                + " SUM((SELECT COALESCE(SUM(" + CONTRACT_RECEIVED + "),0) FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")) AS received_amount"
                + " FROM channel_opportunity op LEFT JOIN channel_party p ON p.id=op.collection_party_id AND p.tenant_id=op.tenant_id"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.collection_party_id IS NOT NULL AND op.stage<>'lost' AND " + visible
                + " GROUP BY op.collection_party_id, p.name", tenant)) {
            CollectionChannelRespVO vo = channel(result, ((Number) row.get("party_id")).longValue(), (String) row.get("name"));
            vo.setProjectCount(((Number) row.get("projects")).intValue());
            vo.setContractAmount(zero(decimal(row.get("contract_amount"))));
            vo.setReceivedAmount(zero(decimal(row.get("received_amount"))));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT f.collection_party_id AS party_id, p.name, f.deduct_mode,"
                + " YEAR(f.occurred_date) AS y, SUM(f.amount) AS amount FROM channel_collection_fee f"
                + " JOIN channel_opportunity op ON op.id=f.opportunity_id AND op.tenant_id=f.tenant_id"
                + " LEFT JOIN channel_party p ON p.id=f.collection_party_id AND p.tenant_id=f.tenant_id"
                + " WHERE f.tenant_id=? AND f.deleted=0 AND " + visible
                + " GROUP BY f.collection_party_id, p.name, f.deduct_mode, YEAR(f.occurred_date) ORDER BY y DESC", tenant)) {
            CollectionChannelRespVO vo = channel(result, ((Number) row.get("party_id")).longValue(), (String) row.get("name"));
            BigDecimal amount = zero(decimal(row.get("amount")));
            if ("contract".equals(row.get("deduct_mode"))) {
                vo.setContractFeeAmount(vo.getContractFeeAmount().add(amount));
            } else {
                vo.setReceiptFeeAmount(vo.getReceiptFeeAmount().add(amount));
            }
            vo.setFeeAmount(vo.getFeeAmount().add(amount));
            int year = ((Number) row.get("y")).intValue();
            CollectionChannelRespVO.YearAmount bucket = vo.getYears().stream().filter(item -> item.getYear() == year).findFirst()
                    .orElseGet(() -> {
                        CollectionChannelRespVO.YearAmount created = new CollectionChannelRespVO.YearAmount();
                        created.setYear(year);
                        created.setAmount(BigDecimal.ZERO);
                        vo.getYears().add(created);
                        return created;
                    });
            bucket.setAmount(bucket.getAmount().add(amount));
        }
        return new ArrayList<>(result.values());
    }

    private static CollectionChannelRespVO channel(Map<Long, CollectionChannelRespVO> result, Long partyId, String name) {
        return result.computeIfAbsent(partyId, key -> {
            CollectionChannelRespVO vo = new CollectionChannelRespVO();
            vo.setCollectionPartyId(key);
            vo.setCollectionPartyName(StrUtil.blankToDefault(name, "主体 " + key));
            vo.setProjectCount(0);
            vo.setContractAmount(BigDecimal.ZERO);
            vo.setReceivedAmount(BigDecimal.ZERO);
            vo.setContractFeeAmount(BigDecimal.ZERO);
            vo.setReceiptFeeAmount(BigDecimal.ZERO);
            vo.setFeeAmount(BigDecimal.ZERO);
            return vo;
        });
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    /**
     * 四期（B-4）：写金额的操作必须带幂等键。
     *
     * <p>原来没传就随机生成一个 UUID——等于没有幂等：网络重试 / 双击都会落两笔。
     * 现在没传直接拒绝，由调用方（前端 / 移动端）生成一次并在重试时复用。
     */
    private static String requireRequestKey(String requestKey, String action) {
        if (StrUtil.isBlank(requestKey)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    action + "缺少幂等键（requestKey），请刷新页面后重试");
        }
        return requestKey.trim();
    }
}
