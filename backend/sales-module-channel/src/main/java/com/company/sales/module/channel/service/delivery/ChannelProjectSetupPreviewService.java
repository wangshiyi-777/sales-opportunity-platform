package com.company.sales.module.channel.service.delivery;

import com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupPreviewRespVO;
import com.company.sales.module.channel.dal.dataobject.milestonetemplate.MilestoneTemplateDO;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import com.company.sales.module.channel.dal.mysql.solutionitem.SolutionItemMapper;
import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.milestonetemplate.MilestoneTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 立项向导预检：打开抽屉那一刻，把「会带入什么」先说清楚。
 *
 * <p>三件事：
 *  ① 方案：优先取已确认的最新版本；没有确认版就给最新一版并标注状态（草稿/已发送），
 *     让人知道自己是在拿草稿立项（范围基线会再变）；
 *  ② 里程碑：取默认模板，列出每一步与相对签约日的累计天数；
 *  ③ 已有项目：已经立过项就提醒「再提交只会更新交接信息，不会再建一个项目」。
 *
 * <p>权限：与立项派单同一条 {@code channel:project:assign}，不能借此看到没权立项的商机。
 */
@Service
public class ChannelProjectSetupPreviewService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private SolutionVersionMapper solutionVersionMapper;
    @Resource
    private SolutionItemMapper solutionItemMapper;
    @Resource
    private MilestoneTemplateService milestoneTemplateService;

    public ProjectSetupPreviewRespVO preview(Long opportunityId, Long ownContractId) {
        businessGuard.requirePermission("channel:project:assign");
        businessGuard.requireOpportunity(opportunityId, true);
        Long tenant = ChannelTenantContext.tenantId();
        ProjectSetupPreviewRespVO vo = new ProjectSetupPreviewRespVO();

        // 已有项目：按「指定合同优先、其次没挂合同的老项目」判，与 setupProject 的取数一致
        List<Map<String, Object>> projects = jdbcTemplate.queryForList(
                "SELECT id, own_contract_id FROM channel_project WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                        + " ORDER BY id", opportunityId, tenant);
        Map<String, Object> existing = projects.stream()
                .filter(row -> ownContractId != null && ownContractId.equals(longOrNull(row.get("own_contract_id"))))
                .findFirst()
                .orElseGet(() -> projects.stream()
                        .filter(row -> row.get("own_contract_id") == null)
                        .findFirst().orElse(null));
        vo.setHasProject(existing != null);
        vo.setProjectId(existing == null ? null : longOrNull(existing.get("id")));
        vo.setExistingScopeCount(existing == null ? 0 : countActiveScope(vo.getProjectId(), tenant));

        vo.setSolution(latestSolution(opportunityId));
        vo.setMilestone(defaultMilestone());
        return vo;
    }

    private Integer countActiveScope(Long projectId, Long tenant) {
        if (projectId == null) {
            return 0;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_project_scope"
                + " WHERE project_id=? AND tenant_id=? AND deleted=0 AND status='active'", Long.class, projectId, tenant);
        return count == null ? 0 : count.intValue();
    }

    /** 已确认的最新版本优先；没有就给最新一版（带状态，前端据此提示） */
    private ProjectSetupPreviewRespVO.Solution latestSolution(Long opportunityId) {
        List<SolutionVersionDO> versions = solutionVersionMapper.selectList(
                new LambdaQueryWrapper<SolutionVersionDO>()
                        .eq(SolutionVersionDO::getOpportunityId, opportunityId)
                        .orderByDesc(SolutionVersionDO::getVersionNo));
        if (versions.isEmpty()) {
            return null;
        }
        SolutionVersionDO picked = versions.stream()
                .filter(item -> "confirmed".equals(item.getStatus()))
                .findFirst()
                .orElse(versions.get(0));
        ProjectSetupPreviewRespVO.Solution solution = new ProjectSetupPreviewRespVO.Solution();
        solution.setVersionId(picked.getId());
        solution.setVersionNo(picked.getVersionNo());
        solution.setTitle(picked.getTitle());
        solution.setStatus(picked.getStatus());
        solution.setItemCount(Math.toIntExact(solutionItemMapper.selectCount(
                new LambdaQueryWrapper<SolutionItemDO>().eq(SolutionItemDO::getSolutionVersionId, picked.getId()))));
        return solution;
    }

    /** 默认里程碑模板的步骤（名称 + 相对签约日累计天数） */
    private ProjectSetupPreviewRespVO.MilestoneTemplate defaultMilestone() {
        List<MilestoneTemplateDO> templates = milestoneTemplateService.getList();
        if (templates.isEmpty()) {
            return null;
        }
        MilestoneTemplateDO template = templates.get(0);
        ProjectSetupPreviewRespVO.MilestoneTemplate vo = new ProjectSetupPreviewRespVO.MilestoneTemplate();
        vo.setTemplateId(template.getId());
        vo.setName(template.getName());
        List<ProjectSetupPreviewRespVO.Step> steps = new ArrayList<>();
        for (Object raw : cn.hutool.json.JSONUtil.parseArray(template.getSteps())) {
            Map<?, ?> step = raw instanceof Map<?, ?> map ? map : Map.of();
            ProjectSetupPreviewRespVO.Step item = new ProjectSetupPreviewRespVO.Step();
            item.setName(String.valueOf(step.get("name") == null ? "" : step.get("name")));
            // 服务端统一成整数天：模板里可能是 5 / "5" / null
            Object days = step.get("days");
            item.setDays(days instanceof Number number ? number.intValue() : null);
            steps.add(item);
        }
        vo.setSteps(steps);
        return vo;
    }

    private static Long longOrNull(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }
}
