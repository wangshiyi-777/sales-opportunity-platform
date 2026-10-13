package com.company.sales.module.channel.controller.admin.projectscope;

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

import com.company.sales.module.channel.controller.admin.projectscope.vo.*;
import com.company.sales.module.channel.dal.dataobject.projectscope.ProjectScopeDO;
import com.company.sales.module.channel.service.projectscope.ProjectScopeService;

@Tag(name = "管理后台 - 已确认交付范围快照")
@RestController
@RequestMapping("/channel/project-scope")
@Validated
public class ProjectScopeController {

    @Resource
    private ProjectScopeService projectScopeService;

    @GetMapping("/get")
    @Operation(summary = "获得已确认交付范围快照")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:project-scope:query')")
    public CommonResult<ProjectScopeRespVO> getProjectScope(@RequestParam("id") Long id) {
        ProjectScopeDO projectScope = projectScopeService.getProjectScope(id);
        return success(BeanUtils.toBean(projectScope, ProjectScopeRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得已确认交付范围快照分页")
    @PreAuthorize("@ss.hasPermission('channel:project-scope:query')")
    public CommonResult<PageResult<ProjectScopeRespVO>> getProjectScopePage(@Valid ProjectScopePageReqVO pageReqVO) {
        PageResult<ProjectScopeDO> pageResult = projectScopeService.getProjectScopePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectScopeRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出已确认交付范围快照 Excel")
    @PreAuthorize("@ss.hasPermission('channel:project-scope:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProjectScopeExcel(@Valid ProjectScopePageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ProjectScopeDO> list = projectScopeService.getProjectScopePage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "已确认交付范围快照.xls", "数据", ProjectScopeRespVO.class,
                        BeanUtils.toBean(list, ProjectScopeRespVO.class));
    }

}
