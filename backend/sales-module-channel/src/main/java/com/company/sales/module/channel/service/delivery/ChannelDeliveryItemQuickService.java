package com.company.sales.module.channel.service.delivery;

import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 交付事项池的「行内极速指派 / 改截止日 / 一键流转」。
 *
 * <p>为什么单独成类而不塞进 {@link ChannelDeliveryItemService}：
 * 那个类是「登记 / 客户回复 / 交期风险」的主流程，已经很长（AGENTS.md 大文件拆分铁律）；
 * 这里只有三件单点操作，规则也自成一套（派单权 vs 本人流转权）。
 *
 * <p>权限口径（与需求一致，严禁混用）：
 *  - 改责任人 / 改截止日：只有派单权 {@code channel:delivery-item:create}；
 *  - 改状态：派给自己的人凭 {@code channel:delivery-item:update-status} 即可（研发/实施没有派单权也可）；
 *    派给别人的还需派单权或 {@code channel:delivery-item:update}。
 */
@Service
public class ChannelDeliveryItemQuickService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDeliveryItemService itemService;

    /** 行内改责任人 / 截止日；传 null 表示清空（不指派 / 不限期） */
    @Transactional(rollbackFor = Exception.class)
    public void assign(Long id, Long assigneeUserId, String dueDate) {
        businessGuard.requirePermission("channel:delivery-item:create");
        Map<String, Object> item = itemService.loadItemForQuick(id);
        Long projectId = ((Number) item.get("project_id")).longValue();
        businessGuard.lockProjectForDelivery(projectId);
        // 「能不能派给这个人」只认三个事实：用户存在、本租户、没删。
        // 不比对 dept/角色：PM 有权把活派给任何能登录的同事，越权拦截在「谁有权派单」那一层。
        if (assigneeUserId != null && jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM system_users WHERE id=?", Integer.class, assigneeUserId) == 0) {
            throw exception(INVALID_REFERENCE);
        }
        if ("closed".equals(item.get("status")) && assigneeUserId == null) {
            // 已关闭的事不需要再指派人；清空只会让人以为「还没派」
            throw exception(INVALID_STATE);
        }
        jdbcTemplate.update("UPDATE channel_delivery_item SET assignee_user_id=?, due_date=?, lock_version=lock_version+1,"
                        + " updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                assigneeUserId, dueDate == null ? null : Date.valueOf(dueDate),
                String.valueOf(businessGuard.actor()), id, ChannelTenantContext.tenantId());
        // 时间线留痕交给主服务的统一入口（before/after 快照、租户、操作人都由它处理）
        itemService.recordQuickAssign(item, assigneeUserId, dueDate);
    }

    /**
     * 行内一键流转：todo → doing → to_verify → closed。
     * 关单时带上实际人天（不填就按预估），并单独记一条事件，方便回头看谁改了。
     */
    @Transactional(rollbackFor = Exception.class)
    public void advance(Long id, String target, BigDecimal actualManDays) {
        Map<String, Object> item = itemService.loadItemForQuick(id);
        Long assignee = item.get("assignee_user_id") == null ? null : ((Number) item.get("assignee_user_id")).longValue();
        boolean self = assignee != null && assignee.equals(businessGuard.actor());
        boolean manages = businessGuard.hasPermission("channel:delivery-item:update")
                || businessGuard.hasPermission("channel:delivery-item:create");
        boolean flows = businessGuard.hasPermission("channel:delivery-item:update-status");
        // 不是自己的：要有派单/修改权，否则不能替别人流转
        // 是自己的：有本人流转权（或派单权）即可
        if (self ? !(flows || manages) : !manages) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
        // 状态机与开工前门禁全交给主服务，避免两套规则漂移
        itemService.changeStatus(new ChannelDeliveryItemService.StatusRequest(id, target, actualManDays));
    }

    /** 视图分组用：一次把「待办 / 处理中 / 待验证 / 超范围待拍板」的条数算好 */
    public Map<String, Integer> counts(Long projectId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT status, scope_gate_status, COUNT(*) AS n FROM channel_delivery_item"
                        + " WHERE project_id=? AND tenant_id=? AND deleted=0 GROUP BY status, scope_gate_status",
                projectId, ChannelTenantContext.tenantId());
        int todo = 0;
        int doing = 0;
        int verify = 0;
        int gate = 0;
        for (Map<String, Object> row : rows) {
            int n = ((Number) row.get("n")).intValue();
            String status = String.valueOf(row.get("status"));
            if ("pending_decision".equals(row.get("scope_gate_status"))) {
                gate += n;
            } else if ("closed".equals(status)) {
                continue;
            } else if ("doing".equals(status)) {
                doing += n;
            } else if ("to_verify".equals(status)) {
                verify += n;
            } else {
                todo += n;
            }
        }
        return Map.of("todo", todo, "doing", doing, "to_verify", verify, "gate", gate);
    }
}
