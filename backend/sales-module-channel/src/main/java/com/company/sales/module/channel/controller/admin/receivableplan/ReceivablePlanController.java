package com.company.sales.module.channel.controller.admin.receivableplan;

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
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;
import static com.company.sales.framework.common.pojo.CommonResult.success;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.receivableplan.vo.*;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;

@Tag(name = "管理后台 - 本方合同应收计划")
@RestController
@RequestMapping("/channel/receivable-plan")
@Validated
public class ReceivablePlanController {

    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Resource
    private ReceivablePlanService receivablePlanService;

    @Resource
    private com.company.sales.module.channel.service.finance.ChannelFinanceReadGuard financeReadGuard;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:create')")
    public CommonResult<Long> createReceivablePlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) { return success(receivablePlanService.createReceivablePlan(reqVO)); }

    @PostMapping("/apply-template")
    @Operation(summary = "录合同时按分期模板一次生成多期应收（同一事务，各期之和必须等于合同有效额）")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:create')")
    public CommonResult<Integer> applyTemplate(@Valid @RequestBody ReceivablePlanTemplateReqVO reqVO) {
        return success(receivablePlanService.applyTemplate(reqVO));
    }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:update')")
    public CommonResult<Boolean> updateReceivablePlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) { receivablePlanService.updateReceivablePlan(reqVO); return success(true); }

    @PostMapping("/cancel")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:cancel')")
    public CommonResult<Boolean> cancelReceivablePlan(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        receivablePlanService.cancelReceivablePlan(request.getId(), request.getLockVersion(), request.getReason());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得本方合同应收计划")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<ReceivablePlanRespVO> getReceivablePlan(@RequestParam("id") Long id) {
        // F-12：应收期次金额要求合同经办门槛，不能读纯交付协助的单子
        financeReadGuard.requireReadByPlan(id);
        ReceivablePlanDO receivablePlan = receivablePlanService.getReceivablePlan(id);
        ReceivablePlanRespVO response = BeanUtils.toBean(receivablePlan, ReceivablePlanRespVO.class);
        if (response != null) fillTotals(List.of(response));
        return success(response);
    }

    @GetMapping("/page")
    @Operation(summary = "获得本方合同应收计划分页")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<PageResult<ReceivablePlanRespVO>> getReceivablePlanPage(@Valid ReceivablePlanPageReqVO pageReqVO) {
        // F-12/P1#3：分页与导出同门槛；「商务或纯财务」视图下查询，total 由数据库算（消除分页错位与 N 次关系查询）
        financeReadGuard.requireRead(null);
        PageResult<ReceivablePlanDO> pageResult = financeReadGuard.withFinanceReadScope(
                () -> receivablePlanService.getReceivablePlanPage(pageReqVO));
        PageResult<ReceivablePlanRespVO> response = BeanUtils.toBean(pageResult, ReceivablePlanRespVO.class);
        fillTotals(response.getList());
        return success(response);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出本方合同应收计划 Excel")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceivablePlanExcel(@Valid ReceivablePlanPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // F-12：导出应收计划同门槛
        financeReadGuard.requireRead(null);
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<ReceivablePlanDO> list = financeReadGuard.withFinanceReadScope(
                () -> receivablePlanService.getReceivablePlanPage(pageReqVO).getList());
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "合同 / 到期日");
        List<ReceivablePlanRespVO> export = BeanUtils.toBean(list, ReceivablePlanRespVO.class);
        fillTotals(export);
        ExcelUtils.write(response, "本方合同应收计划.xls", "数据", ReceivablePlanRespVO.class, export);
    }

    private void fillTotals(List<ReceivablePlanRespVO> plans) {
        if (plans.isEmpty()) return;
        var byId = plans.stream().collect(java.util.stream.Collectors.toMap(ReceivablePlanRespVO::getId, plan -> plan));
        String ids = byId.keySet().stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        jdbcTemplate.query("SELECT p.id," + PLAN_INVOICED + " invoiced," + PLAN_ALLOCATED + " allocated,"
                        + PLAN_DEDUCTED + " deducted FROM channel_receivable_plan p WHERE p.tenant_id=? AND p.deleted=0 AND p.id IN (" + ids + ")",
                row -> {
                    ReceivablePlanRespVO plan = byId.get(row.getLong("id"));
                    plan.setInvoicedAmount(row.getBigDecimal("invoiced"));
                    plan.setAllocatedAmount(row.getBigDecimal("allocated"));
                    plan.setDeductedAmount(row.getBigDecimal("deducted"));
                }, com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
    }
}
