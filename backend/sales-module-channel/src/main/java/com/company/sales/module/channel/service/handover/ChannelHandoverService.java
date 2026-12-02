package com.company.sales.module.channel.service.handover;

import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverContactVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverDebtVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverPackageRespVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverPromiseVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverStatusVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 一键交接包：把一个渠道（或全部渠道）的现状、欠款、未兑现承诺、对接人、近期催款日志聚合成一个只读包，
 * 便于人员交接与对外对账。全部按租户隔离，不落库。
 */
@Service
public class ChannelHandoverService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public HandoverPackageRespVO handover(Long channelPartyId) {
        businessGuard.requirePermission("channel:handover:query");
        return build(channelPartyId);
    }

    /** 供导出接口使用，校验导出权限而非查询权限 */
    public HandoverPackageRespVO handoverForExport(Long channelPartyId) {
        businessGuard.requirePermission("channel:handover:export");
        return build(channelPartyId);
    }

    private HandoverPackageRespVO build(Long channelPartyId) {
        Long tenant = ChannelTenantContext.tenantId();
        // 四期（P-4）：交接包原来接受任意渠道编号，直接取出该渠道的联系人电话/邮箱、
        // 欠款明细和催收记录。先确认这个主体在当前账号的可见范围内。
        requirePartyVisible(channelPartyId);
        HandoverPackageRespVO pack = new HandoverPackageRespVO();
        pack.setChannelPartyId(channelPartyId);
        pack.setChannelName(channelName(tenant, channelPartyId));
        pack.setAsOfDate(LocalDate.now());

        List<DebtProjectRespVO> projects = filter(debtService.projectsAsSystem(), channelPartyId);
        List<HandoverDebtVO> debts = new ArrayList<>();
        BigDecimal costGap = BigDecimal.ZERO;
        BigDecimal collectionGap = BigDecimal.ZERO;
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        for (DebtProjectRespVO project : projects) {
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                costGap = costGap.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                collectionGap = collectionGap.add(project.getCollectionGap());
            }
            if (project.getContractAmount() != null) {
                contract = contract.add(project.getContractAmount());
            }
            if (project.getReceivedAmount() != null) {
                received = received.add(project.getReceivedAmount());
            }
            HandoverDebtVO debt = new HandoverDebtVO();
            debt.setOpportunityName(project.getOpportunityName());
            debt.setCostPrice(project.getCostPrice());
            debt.setAgreedPrice(project.getAgreedPrice());
            debt.setContractAmount(project.getContractAmount());
            debt.setCostGap(project.getCostGap());
            debt.setCollectionGap(project.getCollectionGap());
            debt.setReceivedAmount(project.getReceivedAmount());
            debt.setRetainedProfit(project.getRetainedProfit());
            debt.setMissing(project.getMissing());
            debts.add(debt);
        }
        pack.setDebts(debts);

        List<HandoverPromiseVO> promises = promises(tenant, channelPartyId);
        pack.setPromises(promises);
        pack.setContacts(contacts(tenant, channelPartyId));
        pack.setRecentLogs(logs(tenant, channelPartyId, 20));

        BigDecimal owed = costGap.add(collectionGap);
        BigDecimal repaid = repaid(tenant, channelPartyId);
        HandoverStatusVO status = new HandoverStatusVO();
        status.setChannelName(pack.getChannelName());
        status.setAsOfDate(pack.getAsOfDate());
        status.setProjectCount(projects.size());
        status.setContractAmount(contract);
        status.setReceivedAmount(received);
        status.setUnreceivedAmount(contract.subtract(received).max(BigDecimal.ZERO));
        status.setCostGapAmount(costGap);
        status.setCollectionGapAmount(collectionGap);
        status.setOwedAmount(owed);
        status.setRepaidAmount(repaid);
        status.setOutstandingAmount(owed.subtract(repaid));
        status.setOpenPromiseCount(promises.size());
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            pack.setDebts(List.of());
            pack.setPromises(List.of());
            pack.setRecentLogs(List.of());
            status.setCostGapAmount(null);
            status.setCollectionGapAmount(null);
            status.setOwedAmount(null);
            status.setRepaidAmount(null);
            status.setOutstandingAmount(null);
            status.setOpenPromiseCount(null);
        }
        if (!businessGuard.hasPermission("channel:finance:contract")) {
            status.setContractAmount(null);
            status.setReceivedAmount(null);
            status.setUnreceivedAmount(null);
        }
        pack.setStatus(status);
        return pack;
    }

    private static List<DebtProjectRespVO> filter(List<DebtProjectRespVO> projects, Long channelPartyId) {
        if (channelPartyId == null) {
            return projects;
        }
        return projects.stream().filter(project -> {
            Long key = project.getChannelPartyId() == null ? 0L : project.getChannelPartyId();
            return channelPartyId.equals(key);
        }).toList();
    }

    private String channelName(Long tenant, Long channelPartyId) {
        if (channelPartyId == null) {
            return "全部渠道";
        }
        List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                String.class, channelPartyId, tenant);
        return names.isEmpty() ? "渠道 " + channelPartyId : names.get(0);
    }

    private BigDecimal repaid(Long tenant, Long channelPartyId) {
        if (channelPartyId == null) {
            BigDecimal value = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0",
                    BigDecimal.class, tenant);
            return value == null ? BigDecimal.ZERO : value;
        }
        BigDecimal value = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=?", BigDecimal.class, tenant, channelPartyId);
        return value == null ? BigDecimal.ZERO : value;
    }

    private List<HandoverPromiseVO> promises(Long tenant, Long channelPartyId) {
        StringBuilder sql = new StringBuilder("SELECT contact_name, amount, fulfilled_amount, promised_date, status"
                + " FROM channel_debt_promise WHERE tenant_id=? AND deleted=0 AND status IN ('open','partial')");
        List<Object> args = new ArrayList<>(List.of(tenant));
        if (channelPartyId != null) {
            sql.append(" AND channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY promised_date, id");
        List<HandoverPromiseVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            HandoverPromiseVO vo = new HandoverPromiseVO();
            vo.setContactName((String) row.get("contact_name"));
            vo.setAmount(decimal(row.get("amount")));
            vo.setFulfilledAmount(decimal(row.get("fulfilled_amount")));
            vo.setOutstandingAmount(decimal(row.get("amount")).subtract(decimal(row.get("fulfilled_amount"))));
            vo.setPromisedDate(date(row.get("promised_date")));
            vo.setStatus((String) row.get("status"));
            result.add(vo);
        }
        return result;
    }

    /**
     * 校验主体在可见范围内（与「渠道与客户」列表同一口径）。
     */
    private void requirePartyVisible(Long channelPartyId) {
        if (channelPartyId == null) {
            return;
        }
        Integer visible = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_party p WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND "
                        + businessGuard.partyVisibility("p"),
                Integer.class, channelPartyId, ChannelTenantContext.tenantId());
        if (visible == null || visible == 0) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE.getCode(),
                    "渠道不存在或无权查看");
        }
    }

    /**
     * 联系人。电话 / 邮箱属于敏感信息：没有「查看客户对接人」权限时只给姓名和职务。
     */
    private List<HandoverContactVO> contacts(Long tenant, Long channelPartyId) {
        if (channelPartyId == null) {
            return List.of();
        }
        boolean canSeeContact = businessGuard.hasPermission("channel:customer-contact:view");
        List<HandoverContactVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT name, position, phone, email, is_primary, remark"
                + " FROM channel_party_contact WHERE tenant_id=? AND deleted=0 AND party_id=? ORDER BY is_primary DESC, id",
                tenant, channelPartyId)) {
            HandoverContactVO vo = new HandoverContactVO();
            vo.setName((String) row.get("name"));
            vo.setPosition((String) row.get("position"));
            // 没权限时整列置空，不返回打码前的值
            vo.setPhone(canSeeContact ? (String) row.get("phone") : null);
            vo.setEmail(canSeeContact ? (String) row.get("email") : null);
            vo.setPrimary(bool(row.get("is_primary")));
            vo.setRemark((String) row.get("remark"));
            result.add(vo);
        }
        return result;
    }

    private List<CollectionLogRespVO> logs(Long tenant, Long channelPartyId, int limit) {
        StringBuilder sql = new StringBuilder("SELECT l.id,l.channel_party_id,p.name AS channel_name,l.opportunity_id,op.name AS opportunity_name,"
                + " l.contact_id,c.name AS contact_name,l.log_date,l.way,l.result,l.next_action,l.next_date,l.content,l.file_ids,"
                + " l.creator,l.create_time FROM channel_collection_log l"
                + " LEFT JOIN channel_party p ON p.id=l.channel_party_id AND p.tenant_id=l.tenant_id"
                + " LEFT JOIN channel_opportunity op ON op.id=l.opportunity_id AND op.tenant_id=l.tenant_id"
                + " LEFT JOIN channel_party_contact c ON c.id=l.contact_id AND c.tenant_id=l.tenant_id"
                + " WHERE l.tenant_id=? AND l.deleted=0");
        List<Object> args = new ArrayList<>(List.of(tenant));
        if (channelPartyId != null) {
            sql.append(" AND l.channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY l.log_date DESC,l.id DESC LIMIT ").append(Math.min(Math.max(limit, 1), 200));
        return jdbcTemplate.query(sql.toString(), (rs, index) -> {
            CollectionLogRespVO vo = new CollectionLogRespVO();
            vo.setId(rs.getLong("id"));
            long party = rs.getLong("channel_party_id");
            vo.setChannelPartyId(rs.wasNull() ? null : party);
            vo.setChannelName(rs.getString("channel_name"));
            long opp = rs.getLong("opportunity_id");
            vo.setOpportunityId(rs.wasNull() ? null : opp);
            vo.setOpportunityName(rs.getString("opportunity_name"));
            long contact = rs.getLong("contact_id");
            vo.setContactId(rs.wasNull() ? null : contact);
            vo.setContactName(rs.getString("contact_name"));
            Date date = rs.getDate("log_date");
            vo.setLogDate(date == null ? null : date.toLocalDate());
            vo.setWay(rs.getString("way"));
            vo.setResult(rs.getString("result"));
            vo.setNextAction(rs.getString("next_action"));
            Date next = rs.getDate("next_date");
            vo.setNextDate(next == null ? null : next.toLocalDate());
            vo.setContent(rs.getString("content"));
            vo.setFileIds(rs.getString("file_ids"));
            vo.setCreator(rs.getString("creator"));
            Timestamp created = rs.getTimestamp("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }, args.toArray());
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private static LocalDate date(Object value) {
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        return value == null ? null : LocalDate.parse(value.toString().substring(0, 10));
    }

    private static Boolean bool(Object value) {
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
}
