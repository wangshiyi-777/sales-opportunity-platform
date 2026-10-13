package com.company.sales.module.channel.controller.admin.solutionversion;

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

import com.company.sales.module.channel.controller.admin.solutionversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import com.company.sales.module.channel.service.solutionversion.SolutionVersionService;

@Tag(name = "管理后台 - 方案及功能清单版本")
@RestController
@RequestMapping("/channel/solution-version")
@Validated
public class SolutionVersionController {

    @Resource
    private SolutionVersionService solutionVersionService;

    @Resource
    private com.company.sales.module.channel.service.proposal.ChannelProposalService proposalService;

    @PostMapping("/save-draft")
    @PreAuthorize("@ss.hasAnyPermissions('channel:solution-version:create', 'channel:solution-version:update')")
    public CommonResult<Long> saveDraft(@Valid @RequestBody SolutionDraftReqVO request) {
        return success(proposalService.saveSolutionDraft(request));
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:solution-version:change-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        proposalService.changeSolutionStatus(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得方案及功能清单版本")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:solution-version:query')")
    public CommonResult<SolutionVersionRespVO> getSolutionVersion(@RequestParam("id") Long id) {
        SolutionVersionDO solutionVersion = solutionVersionService.getSolutionVersion(id);
        return success(BeanUtils.toBean(solutionVersion, SolutionVersionRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得方案及功能清单版本分页")
    @PreAuthorize("@ss.hasPermission('channel:solution-version:query')")
    public CommonResult<PageResult<SolutionVersionRespVO>> getSolutionVersionPage(@Valid SolutionVersionPageReqVO pageReqVO) {
        PageResult<SolutionVersionDO> pageResult = solutionVersionService.getSolutionVersionPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, SolutionVersionRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出方案及功能清单版本 Excel")
    @PreAuthorize("@ss.hasPermission('channel:solution-version:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportSolutionVersionExcel(@Valid SolutionVersionPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<SolutionVersionDO> list = solutionVersionService.getSolutionVersionPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "方案及功能清单版本.xls", "数据", SolutionVersionRespVO.class,
                        BeanUtils.toBean(list, SolutionVersionRespVO.class));
    }

}
