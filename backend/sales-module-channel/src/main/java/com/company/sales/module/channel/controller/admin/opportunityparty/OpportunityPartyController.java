package com.company.sales.module.channel.controller.admin.opportunityparty;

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

import com.company.sales.module.channel.controller.admin.opportunityparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunityparty.OpportunityPartyDO;
import com.company.sales.module.channel.service.opportunityparty.OpportunityPartyService;

@Tag(name = "管理后台 - 商机参与方与角色")
@RestController
@RequestMapping("/channel/opportunity-party")
@Validated
public class OpportunityPartyController {

    @Resource
    private OpportunityPartyService opportunityPartyService;

    @GetMapping("/get")
    @Operation(summary = "获得商机参与方与角色")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-party:query')")
    public CommonResult<OpportunityPartyRespVO> getOpportunityParty(@RequestParam("id") Long id) {
        OpportunityPartyDO opportunityParty = opportunityPartyService.getOpportunityParty(id);
        return success(BeanUtils.toBean(opportunityParty, OpportunityPartyRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得商机参与方与角色分页")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-party:query')")
    public CommonResult<PageResult<OpportunityPartyRespVO>> getOpportunityPartyPage(@Valid OpportunityPartyPageReqVO pageReqVO) {
        PageResult<OpportunityPartyDO> pageResult = opportunityPartyService.getOpportunityPartyPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, OpportunityPartyRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出商机参与方与角色 Excel")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-party:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportOpportunityPartyExcel(@Valid OpportunityPartyPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<OpportunityPartyDO> list = opportunityPartyService.getOpportunityPartyPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "商机参与方与角色.xls", "数据", OpportunityPartyRespVO.class,
                        BeanUtils.toBean(list, OpportunityPartyRespVO.class));
    }

}
