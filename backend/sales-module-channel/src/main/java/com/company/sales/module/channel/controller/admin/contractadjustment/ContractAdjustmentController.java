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
        ContractAdjustmentDO contractAdjustment = contractAdjustmentService.getContractAdjustment(id);
        return success(BeanUtils.toBean(contractAdjustment, ContractAdjustmentRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得合同金额调整确认记录分页")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:query')")
    public CommonResult<PageResult<ContractAdjustmentRespVO>> getContractAdjustmentPage(@Valid ContractAdjustmentPageReqVO pageReqVO) {
        PageResult<ContractAdjustmentDO> pageResult = contractAdjustmentService.getContractAdjustmentPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ContractAdjustmentRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出合同金额调整确认记录 Excel")
    @PreAuthorize("@ss.hasPermission('channel:contract-adjustment:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportContractAdjustmentExcel(@Valid ContractAdjustmentPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ContractAdjustmentDO> list = contractAdjustmentService.getContractAdjustmentPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "合同金额调整确认记录.xls", "数据", ContractAdjustmentRespVO.class,
                        BeanUtils.toBean(list, ContractAdjustmentRespVO.class));
    }

}
