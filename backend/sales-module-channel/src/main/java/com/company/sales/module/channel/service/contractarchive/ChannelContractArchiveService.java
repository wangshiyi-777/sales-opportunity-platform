package com.company.sales.module.channel.service.contractarchive;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveCreateReqVO;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 合同文件归档与核对（第 44 条）：上传盖章合同文件，把填写/识别的金额与系统合同额比对，
 * 返回是否一致与差额。
 *
 * <p><b>限制说明</b>：本仓库未接入多模态/OCR 模型，金额由用户手工填写。
 */
@Service
public class ChannelContractArchiveService {

    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<ContractArchiveRespVO> list() {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT a.*, c.name AS contract_name, c.amount AS contract_amount FROM channel_contract_archive a"
                        + " LEFT JOIN channel_contract c ON c.id=a.contract_id AND c.tenant_id=a.tenant_id"
                        + " WHERE a.tenant_id=? AND a.deleted=0 ORDER BY a.id DESC",
                (rs, index) -> {
                    ContractArchiveRespVO vo = new ContractArchiveRespVO();
                    vo.setId(rs.getLong("id"));
                    vo.setContractId(rs.getObject("contract_id") == null ? null : rs.getLong("contract_id"));
                    vo.setContractName(rs.getString("contract_name"));
                    vo.setContractAmount(rs.getBigDecimal("contract_amount"));
                    vo.setFileId(rs.getLong("file_id"));
                    vo.setRecognizedAmount(rs.getBigDecimal("recognized_amount"));
                    vo.setMatched(rs.getObject("matched") == null ? null : rs.getBoolean("matched"));
                    vo.setDiff(rs.getBigDecimal("diff"));
                    vo.setRemark(rs.getString("remark"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public ContractArchiveRespVO create(ContractArchiveCreateReqVO request) {
        businessGuard.requirePermission("channel:contract:update");
        businessGuard.attachments("[" + request.getFileId() + "]");
        Long tenant = ChannelTenantContext.tenantId();
        BigDecimal contractAmount = null;
        Long opportunityId = null;
        if (request.getContractId() != null) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT amount, opportunity_id FROM channel_contract"
                    + " WHERE id=? AND tenant_id=? AND deleted=0", request.getContractId(), tenant);
            if (rows.isEmpty()) {
                throw exception(INVALID_REFERENCE);
            }
            Map<String, Object> contract = rows.get(0);
            contractAmount = contract.get("amount") == null ? null : new BigDecimal(contract.get("amount").toString());
            opportunityId = contract.get("opportunity_id") == null ? null : ((Number) contract.get("opportunity_id")).longValue();
        }
        BigDecimal amount = request.getAmount();
        if (amount != null && amount.signum() < 0) {
            throw exception(INVALID_CONFIGURATION);
        }
        Boolean matched = null;
        BigDecimal diff = null;
        if (amount != null && contractAmount != null) {
            diff = amount.subtract(contractAmount);
            matched = diff.abs().compareTo(TOLERANCE) < 0;
        }
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_contract_archive(contract_id,file_id,recognized_amount,matched,diff,remark,"
                        + "creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?)",
                request.getContractId(), request.getFileId(), amount, matched, diff, StrUtil.trimToNull(request.getRemark()),
                actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_contract_archive WHERE tenant_id=? AND creator=?"
                + " ORDER BY id DESC LIMIT 1", Long.class, tenant, actor);
        if (opportunityId != null) {
            businessGuard.record(opportunityId, "contract_archive", id, "create", null,
                    Map.of("matched", matched == null ? false : matched, "diff", diff == null ? BigDecimal.ZERO : diff),
                    "合同文件归档与核对");
        }
        ContractArchiveRespVO vo = new ContractArchiveRespVO();
        vo.setId(id);
        vo.setContractId(request.getContractId());
        vo.setContractAmount(contractAmount);
        vo.setFileId(request.getFileId());
        vo.setRecognizedAmount(amount);
        vo.setMatched(matched);
        vo.setDiff(diff);
        return vo;
    }
}
