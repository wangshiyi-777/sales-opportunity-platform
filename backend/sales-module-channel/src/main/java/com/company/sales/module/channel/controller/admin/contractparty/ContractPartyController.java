package com.company.sales.module.channel.controller.admin.contractparty;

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

import com.company.sales.module.channel.controller.admin.contractparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractparty.ContractPartyDO;
import com.company.sales.module.channel.service.contractparty.ContractPartyService;

@Tag(name = "管理后台 - 合同参与主体")
@RestController
@RequestMapping("/channel/contract-party")
@Validated
public class ContractPartyController {

    @Resource
    private ContractPartyService contractPartyService;

    @GetMapping("/get")
    @Operation(summary = "获得合同参与主体")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:contract-party:query')")
    public CommonResult<ContractPartyRespVO> getContractParty(@RequestParam("id") Long id) {
        ContractPartyDO contractParty = contractPartyService.getContractParty(id);
        return success(BeanUtils.toBean(contractParty, ContractPartyRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得合同参与主体分页")
    @PreAuthorize("@ss.hasPermission('channel:contract-party:query')")
    public CommonResult<PageResult<ContractPartyRespVO>> getContractPartyPage(@Valid ContractPartyPageReqVO pageReqVO) {
        PageResult<ContractPartyDO> pageResult = contractPartyService.getContractPartyPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ContractPartyRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出合同参与主体 Excel")
    @PreAuthorize("@ss.hasPermission('channel:contract-party:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportContractPartyExcel(@Valid ContractPartyPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ContractPartyDO> list = contractPartyService.getContractPartyPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "合同参与主体.xls", "数据", ContractPartyRespVO.class,
                        BeanUtils.toBean(list, ContractPartyRespVO.class));
    }

}
