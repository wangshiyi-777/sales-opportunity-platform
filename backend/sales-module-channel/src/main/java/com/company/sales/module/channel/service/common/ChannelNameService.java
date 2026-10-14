package com.company.sales.module.channel.service.common;

import com.company.sales.module.channel.dal.mysql.acceptance.AcceptanceMapper;
import com.company.sales.module.channel.dal.mysql.change.ChangeMapper;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.invoice.InvoiceMapper;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.dal.mysql.party.PartyMapper;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.dal.mysql.quoteversion.QuoteVersionMapper;
import com.company.sales.module.channel.dal.mysql.receipt.ReceiptMapper;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 按编号批量解析业务对象的显示名称，供列表页把外键编号显示成名称。
 *
 * <p>走 MyBatis Mapper 查询，自动套用渠道数据权限：看不到的记录不会返回名称。
 * 替代前端「预拉前 100 条再本地查找」的做法，数据量增长后名称不会退化成数字编号。
 */
@Service
public class ChannelNameService {

    @Resource private PartyMapper partyMapper;
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ProjectMapper projectMapper;
    @Resource private SolutionVersionMapper solutionVersionMapper;
    @Resource private QuoteVersionMapper quoteVersionMapper;
    @Resource private AcceptanceMapper acceptanceMapper;
    @Resource private ChangeMapper changeMapper;
    @Resource private ReceiptMapper receiptMapper;
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private InvoiceMapper invoiceMapper;

    public Map<Long, String> names(String type, Collection<Long> ids) {
        Map<Long, String> result = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        switch (type) {
            case "party" -> partyMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "opportunity" -> opportunityMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "contract" -> contractMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "project" -> projectMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "solution" -> solutionVersionMapper.selectByIds(ids).forEach(row ->
                    result.put(row.getId(), "v" + row.getVersionNo() + " · " + (row.getTitle() == null ? "" : row.getTitle())));
            case "quote" -> quoteVersionMapper.selectByIds(ids).forEach(row ->
                    result.put(row.getId(), "v" + row.getVersionNo() + " · 结算" + amount(row.getChannelSettlementAmount())));
            case "acceptance" -> acceptanceMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "change" -> changeMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getTitle()));
            case "receipt" -> receiptMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getCode()));
            case "receivable-plan" -> receivablePlanMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "invoice" -> invoiceMapper.selectByIds(ids).forEach(row ->
                    result.put(row.getId(), row.getInvoiceNo() != null ? row.getInvoiceNo() : row.getCode()));
            default -> throw exception(INVALID_CONFIGURATION);
        }
        return result;
    }

    private String amount(BigDecimal value) {
        return value == null ? "未知" : value.toPlainString();
    }
}
