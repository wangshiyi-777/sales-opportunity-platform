package com.company.sales.module.channel.controller.admin.acceptance;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.acceptance.vo.*;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import com.company.sales.module.channel.service.acceptance.AcceptanceService;

@Tag(name = "管理后台 - 项目验收记录")
@RestController
@RequestMapping("/channel/acceptance")
@Validated
public class AcceptanceController {

    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Resource
    private AcceptanceService acceptanceService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelDeliveryService workflowService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Long> create(@Valid @RequestBody AcceptanceSaveReqVO request) {
        return success(workflowService.createAcceptance(request));
    }

    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:confirm')")
    public CommonResult<Boolean> confirm(@Valid @RequestBody AcceptanceResultReqVO request) {
        workflowService.recordAcceptanceResult(request);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得某项目的里程碑列表（按 sortNo 升序）")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<List<AcceptanceRespVO>> listByProject(@RequestParam("projectId") Long projectId) {
        List<AcceptanceDO> list = acceptanceService.getAcceptanceListByProject(projectId);
        var rows = BeanUtils.toBean(list, AcceptanceRespVO.class);
        if (!rows.isEmpty()) {
            String ids = rows.stream().map(row -> row.getId().toString()).collect(java.util.stream.Collectors.joining(","));
            var linked = jdbcTemplate.queryForList("SELECT DISTINCT acceptance_id FROM channel_receivable_plan"
                    + " WHERE tenant_id=? AND deleted=0 AND status='active' AND acceptance_id IN (" + ids + ")",
                    Long.class, com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
            rows.forEach(row -> row.setLinkedToReceivable(linked.contains(row.getId())));
        }
        return success(rows);
    }

    @GetMapping("/list-by-contract")
    @Operation(summary = "获得某本方合同（经项目关联）下的里程碑列表（按 sortNo 升序）")
    @Parameter(name = "contractId", description = "本方合同编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<List<AcceptanceRespVO>> listByContract(@RequestParam("contractId") Long contractId) {
        List<AcceptanceDO> list = acceptanceService.getAcceptanceListByContract(contractId);
        return success(BeanUtils.toBean(list, AcceptanceRespVO.class));
    }

    @PostMapping("/update")
    @Operation(summary = "里程碑改名 / 改计划日期 / 改排序")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> update(@Valid @RequestBody MilestoneUpdateReqVO request) {
        workflowService.updateMilestone(request);
        return success(true);
    }

    @PostMapping("/reorder")
    @Operation(summary = "里程碑拖动排序")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> reorder(@Valid @RequestBody MilestoneReorderReqVO request) {
        workflowService.reorderMilestones(request);
        return success(true);
    }

    @PostMapping("/start")
    @Operation(summary = "开始里程碑")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> start(@Valid @RequestBody MilestoneStartReqVO request) {
        workflowService.startMilestone(request.getId());
        return success(true);
    }

    @PostMapping("/complete")
    @Operation(summary = "完成里程碑")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:confirm')")
    public CommonResult<Boolean> complete(@Valid @RequestBody MilestoneCompleteReqVO request) {
        workflowService.completeMilestone(request);
        return success(true);
    }

    @PostMapping("/reopen")
    @Operation(summary = "退回里程碑（终验没通过时记原因）")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:confirm')")
    public CommonResult<Boolean> reopen(@Valid @RequestBody MilestoneReopenReqVO request) {
        workflowService.reopenMilestone(request);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除里程碑")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        workflowService.deleteMilestone(id);
        return success(true);
    }

    @PostMapping("/schedule")
    @Operation(summary = "按本方合同签约日排里程碑计划日期")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> schedule(@Valid @RequestBody MilestoneScheduleReqVO request) {
        workflowService.scheduleMilestones(request.getProjectId());
        return success(true);
    }

    @PostMapping("/backfill-milestones")
    @Operation(summary = "给还没有里程碑的项目一次性套默认模板并按当前状态补标（幂等，返回处理项目数）")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Integer> backfillMilestones() {
        return success(workflowService.backfillMilestonesForAllProjects());
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目验收记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<AcceptanceRespVO> getAcceptance(@RequestParam("id") Long id) {
        AcceptanceDO acceptance = acceptanceService.getAcceptance(id);
        return success(BeanUtils.toBean(acceptance, AcceptanceRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目验收记录分页")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<PageResult<AcceptanceRespVO>> getAcceptancePage(@Valid AcceptancePageReqVO pageReqVO) {
        PageResult<AcceptanceDO> pageResult = acceptanceService.getAcceptancePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AcceptanceRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目验收记录 Excel")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAcceptanceExcel(@Valid AcceptancePageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AcceptanceDO> list = acceptanceService.getAcceptancePage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "项目验收记录.xls", "数据", AcceptanceRespVO.class,
                        BeanUtils.toBean(list, AcceptanceRespVO.class));
    }

}
