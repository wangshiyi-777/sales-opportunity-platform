package com.company.sales.module.channel.controller.admin.opportunitymember;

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

import com.company.sales.module.channel.controller.admin.opportunitymember.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunitymember.OpportunityMemberDO;
import com.company.sales.module.channel.service.opportunitymember.OpportunityMemberService;

@Tag(name = "管理后台 - 商机协作成员授权")
@RestController
@RequestMapping("/channel/opportunity-member")
@Validated
public class OpportunityMemberController {

    @Resource
    private OpportunityMemberService opportunityMemberService;

    @GetMapping("/get")
    @Operation(summary = "获得商机协作成员授权")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-member:query')")
    public CommonResult<OpportunityMemberRespVO> getOpportunityMember(@RequestParam("id") Long id) {
        OpportunityMemberDO opportunityMember = opportunityMemberService.getOpportunityMember(id);
        return success(BeanUtils.toBean(opportunityMember, OpportunityMemberRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得商机协作成员授权分页")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-member:query')")
    public CommonResult<PageResult<OpportunityMemberRespVO>> getOpportunityMemberPage(@Valid OpportunityMemberPageReqVO pageReqVO) {
        PageResult<OpportunityMemberDO> pageResult = opportunityMemberService.getOpportunityMemberPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, OpportunityMemberRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出商机协作成员授权 Excel")
    @PreAuthorize("@ss.hasPermission('channel:opportunity-member:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportOpportunityMemberExcel(@Valid OpportunityMemberPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<OpportunityMemberDO> list = opportunityMemberService.getOpportunityMemberPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "商机协作成员授权.xls", "数据", OpportunityMemberRespVO.class,
                        BeanUtils.toBean(list, OpportunityMemberRespVO.class));
    }

}
