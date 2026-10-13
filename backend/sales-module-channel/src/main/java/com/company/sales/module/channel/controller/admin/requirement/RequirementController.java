package com.company.sales.module.channel.controller.admin.requirement;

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

import com.company.sales.module.channel.controller.admin.requirement.vo.*;
import com.company.sales.module.channel.dal.dataobject.requirement.RequirementDO;
import com.company.sales.module.channel.service.requirement.RequirementService;

@Tag(name = "管理后台 - 需求与待确认问题")
@RestController
@RequestMapping("/channel/requirement")
@Validated
public class RequirementController {

    @Resource
    private RequirementService requirementService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:requirement:create')")
    public CommonResult<Long> createRequirement(@Valid @RequestBody RequirementSaveReqVO reqVO) {
        return success(requirementService.createRequirement(reqVO));
    }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:requirement:update')")
    public CommonResult<Boolean> updateRequirement(@Valid @RequestBody RequirementSaveReqVO reqVO) {
        requirementService.updateRequirement(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('channel:requirement:delete')")
    public CommonResult<Boolean> deleteRequirement(@RequestParam("id") Long id) {
        requirementService.deleteRequirement(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:requirement:confirm')")
    public CommonResult<Boolean> confirmRequirement(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        requirementService.confirmRequirement(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得需求与待确认问题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:requirement:query')")
    public CommonResult<RequirementRespVO> getRequirement(@RequestParam("id") Long id) {
        RequirementDO requirement = requirementService.getRequirement(id);
        return success(BeanUtils.toBean(requirement, RequirementRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得需求与待确认问题分页")
    @PreAuthorize("@ss.hasPermission('channel:requirement:query')")
    public CommonResult<PageResult<RequirementRespVO>> getRequirementPage(@Valid RequirementPageReqVO pageReqVO) {
        PageResult<RequirementDO> pageResult = requirementService.getRequirementPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, RequirementRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出需求与待确认问题 Excel")
    @PreAuthorize("@ss.hasPermission('channel:requirement:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportRequirementExcel(@Valid RequirementPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<RequirementDO> list = requirementService.getRequirementPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "需求与待确认问题.xls", "数据", RequirementRespVO.class,
                        BeanUtils.toBean(list, RequirementRespVO.class));
    }

}
