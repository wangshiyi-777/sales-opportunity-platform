package com.company.sales.module.channel.controller.admin.contractadjustment;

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

import com.company.sales.module.channel.controller.admin.contractadjustment.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractadjustment.ContractAdjustmentDO;
import com.company.sales.module.channel.service.contractadjustment.ContractAdjustmentService;

@Tag(name = "管理后台 - 合同金额调整确认记录")
@RestController
@RequestMapping("/channel/contract-adjustment")
@Validated
public class ContractAdjustmentController {

    @Resource
    private ContractAdjustmentService contractAdjustmentService;

    @Resource
    private com.company.sales.module.channel.service.contractadjustment.ChannelContractAdjustmentService workflowService;

    @Resource
    private com.company.sales.module.channel.service.finance.ChannelFinanceReadGuard financeReadGuard;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @PostMapping("/save-draft")
    @PreAuthorize("@ss.hasAnyPermissions('channel:contract-adjustment:create', 'channel:contract-adjustment:update')")
    public CommonResult<Long> saveDraft(@Valid @RequestBody ContractAdjustmentSaveReqVO request) {
        return success(workflowService.saveDraft(request));
    }

    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:confirm')")
    public CommonResult<Boolean> confirm(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        workflowService.changeStatus(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得合同金额调整确认记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:query')")
    public CommonResult<ContractAdjustmentRespVO> getContractAdjustment(@RequestParam("id") Long id) {
        // F-12：合同调整差额要求合同经办门槛，不能读纯交付协助的单子（调整挂合同 -> 商机）
        financeReadGuard.requireReadByContract(requireAdjustmentContractId(id));
        ContractAdjustmentDO contractAdjustment = contractAdjustmentService.getContractAdjustment(id);
        return success(BeanUtils.toBean(contractAdjustment, ContractAdjustmentRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得合同金额调整确认记录分页")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:query')")
    public CommonResult<PageResult<ContractAdjustmentRespVO>> getContractAdjustmentPage(@Valid ContractAdjustmentPageReqVO pageReqVO) {
        // F-12/P1#3：分页与导出同门槛；「商务或纯财务」视图下查询，total 由数据库算
        financeReadGuard.requireRead(null);
        PageResult<ContractAdjustmentDO> pageResult = financeReadGuard.withFinanceReadScope(
                () -> contractAdjustmentService.getContractAdjustmentPage(pageReqVO));
        return success(BeanUtils.toBean(pageResult, ContractAdjustmentRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出合同金额调整确认记录 Excel")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportContractAdjustmentExcel(@Valid ContractAdjustmentPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // F-12：导出合同调整同门槛
        financeReadGuard.requireRead(null);
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ContractAdjustmentDO> list = financeReadGuard.withFinanceReadScope(
                () -> contractAdjustmentService.getContractAdjustmentPage(pageReqVO).getList());
        ExcelUtils.write(response, "合同金额调整确认记录.xls", "数据", ContractAdjustmentRespVO.class,
                BeanUtils.toBean(list, ContractAdjustmentRespVO.class));
    }


    /** 取合同调整记录所属合同编号（找不到按未找到处理），用于关系校验 */
    private Long requireAdjustmentContractId(Long adjustmentId) {
        return jdbcTemplate.queryForList(
                "SELECT contract_id FROM channel_contract_adjustment WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, adjustmentId,
                com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE));
    }

}
