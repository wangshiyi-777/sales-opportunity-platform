package com.company.sales.module.channel.service.sharelink;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkCreateReqVO;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkRespVO;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkViewRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 分享链接安全（第 45 条）：创建带有效期与水印的商机分享链接，记录查看次数与时间。
 */
@Service
public class ChannelShareLinkService {

    private static final String URL_PREFIX = "/share/";

    /** 不填过期时间时默认给 7 天 */
    private static final int DEFAULT_VALID_DAYS = 7;
    /** 最长有效期：不允许永久有效的链接（对外免登录，越久越危险） */
    private static final int MAX_VALID_DAYS = 90;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 过期时间：不填按默认天数，必须晚于当前、且不超过上限 */
    private LocalDateTime resolveExpiresTime(LocalDateTime requested) {
        LocalDateTime now = LocalDateTime.now();
        if (requested == null) {
            return now.plusDays(DEFAULT_VALID_DAYS);
        }
        if (!requested.isAfter(now)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "过期时间必须晚于当前时间");
        }
        if (requested.isAfter(now.plusDays(MAX_VALID_DAYS))) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(),
                    "分享链接有效期最多 " + MAX_VALID_DAYS + " 天，不能永久有效");
        }
        return requested;
    }

    @Transactional(rollbackFor = Exception.class)
    public ShareLinkRespVO create(ShareLinkCreateReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        Long tenant = ChannelTenantContext.tenantId();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "share-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Map<String, Object>> existing = jdbcTemplate.queryForList("SELECT * FROM channel_share_link"
                + " WHERE tenant_id=? AND request_key=? AND deleted=0", tenant, key);
        if (!existing.isEmpty()) {
            return vo(existing.get(0));
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        String watermark = StrUtil.blankToDefault(StrUtil.trimToNull(request.getWatermark()),
                "仅供查看 · 生成于 " + LocalDate.now());
        LocalDateTime expiresTime = resolveExpiresTime(request.getExpiresTime());
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_share_link(opportunity_id, token, expires_time, watermark, view_count,"
                        + " status, request_key, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), token,
                Timestamp.valueOf(expiresTime),
                StrUtil.maxLength(watermark, 190), 0, "active", key, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_share_link WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        businessGuard.record(request.getOpportunityId(), "share_link", id, "create", null,
                Map.of("token", token, "expiresTime", expiresTime.toString()),
                "创建分享链接");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT l.*, op.name AS opportunity_name"
                + " FROM channel_share_link l LEFT JOIN channel_opportunity op ON op.id=l.opportunity_id AND op.tenant_id=l.tenant_id"
                + " WHERE l.id=? AND l.tenant_id=?", id, tenant);
        return vo(rows.get(0));
    }

    public List<ShareLinkRespVO> list(Long opportunityId) {
        businessGuard.requirePermission("channel:debt:query");
        StringBuilder sql = new StringBuilder("SELECT l.*, op.name AS opportunity_name FROM channel_share_link l"
                + " LEFT JOIN channel_opportunity op ON op.id=l.opportunity_id AND op.tenant_id=l.tenant_id"
                + " WHERE l.tenant_id=? AND l.deleted=0");
        List<Object> args = new java.util.ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (opportunityId != null) {
            sql.append(" AND l.opportunity_id=?");
            args.add(opportunityId);
        }
        sql.append(" ORDER BY l.id DESC");
        List<ShareLinkRespVO> result = new java.util.ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(vo(row));
        }
        return result;
    }

    public void revoke(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        int updated = jdbcTemplate.update("UPDATE channel_share_link SET status='revoked', updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /**
     * 查看分享的商机摘要（对外公开，凭 token 访问，不做登录与租户过滤）。
     * token 为不可猜的 UUID；返回商机名称、编号、阶段、约定价与水印，并记录查看次数。
     */
    @Transactional(rollbackFor = Exception.class)
    public ShareLinkViewRespVO view(String token) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT l.*, op.name AS opportunity_name, op.code AS opportunity_code,"
                        + " op.stage, op.agreed_price FROM channel_share_link l"
                        + " LEFT JOIN channel_opportunity op ON op.id=l.opportunity_id AND op.tenant_id=l.tenant_id"
                        + " WHERE l.token=? AND l.deleted=0", token);
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> row = rows.get(0);
        if (!"active".equals(row.get("status"))) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "分享链接已撤销");
        }
        Timestamp expires = row.get("expires_time") instanceof java.time.LocalDateTime ldt ? Timestamp.valueOf(ldt) : (Timestamp) row.get("expires_time");
        // 过期时间必填（创建时兜底成 7 天）；历史遗留的空值一律当已过期，杜绝永久有效的链接
        if (expires == null || expires.toLocalDateTime().isBefore(LocalDateTime.now())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "分享链接已过期");
        }
        Long id = ((Number) row.get("id")).longValue();
        jdbcTemplate.update("UPDATE channel_share_link SET view_count=view_count+1, last_view_time=? WHERE id=?",
                Timestamp.valueOf(LocalDateTime.now()), id);
        ShareLinkViewRespVO vo = new ShareLinkViewRespVO();
        vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        vo.setOpportunityCode((String) row.get("opportunity_code"));
        vo.setStage((String) row.get("stage"));
        vo.setAgreedPrice((BigDecimal) row.get("agreed_price"));
        vo.setWatermark((String) row.get("watermark"));
        vo.setViewCount(((Number) row.get("view_count")).intValue() + 1);
        vo.setExpiresTime(expires == null ? null : expires.toLocalDateTime());
        return vo;
    }

    private static ShareLinkRespVO vo(Map<String, Object> row) {
        ShareLinkRespVO vo = new ShareLinkRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        String token = (String) row.get("token");
        vo.setToken(token);
        vo.setUrl(URL_PREFIX + token);
        Object expires = row.get("expires_time");
        vo.setExpiresTime(expires instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : expires instanceof LocalDateTime time ? time : null);
        vo.setWatermark((String) row.get("watermark"));
        vo.setViewCount(row.get("view_count") == null ? 0 : ((Number) row.get("view_count")).intValue());
        Object lastView = row.get("last_view_time");
        vo.setLastViewTime(lastView instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : lastView instanceof LocalDateTime time ? time : null);
        vo.setStatus((String) row.get("status"));
        vo.setCreator((String) row.get("creator"));
        Object created = row.get("create_time");
        vo.setCreateTime(created instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : created instanceof LocalDateTime time ? time : null);
        return vo;
    }
}
