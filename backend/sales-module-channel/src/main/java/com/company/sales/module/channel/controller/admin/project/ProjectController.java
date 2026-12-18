package com.company.sales.module.channel.controller.admin.project;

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

import com.company.sales.module.channel.controller.admin.project.vo.*;
import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import com.company.sales.module.channel.service.project.ProjectService;

@Tag(name = "管理后台 - 交付项目")
@RestController
@RequestMapping("/channel/project")
@Validated
public class ProjectController {

    @Resource
    private ProjectService projectService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelDeliveryService workflowService;

    @Resource
    private com.company.sales.module.channel.service.project.ChannelProjectBoardService boardService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelProjectSetupPreviewService projectSetupPreviewService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelProjectSetupService projectSetupService;

    @Resource
    private com.company.sales.module.channel.service.pnl.ChannelProjectPnlService projectPnlService;

    @GetMapping("/pnl")
    @PreAuthorize("@ss.hasPermission('channel:project:query')")
    public CommonResult<java.util.Map<String, Object>> pnl(@RequestParam("id") Long id) {
        return success(projectPnlService.summary(id));
    }

    @PutMapping("/pnl/calibrate-man-days")
    @Operation(summary = "总控人工校准 Codeup 折算人天（传 0 以上数字；不传表示恢复按提交折算）")
    @Parameter(name = "id", description = "项目编号", required = true)
    @Parameter(name = "manualManDays", description = "人工校准人天；不传（空）表示清空校准值")
    @PreAuthorize("@ss.hasPermission('channel:finance:secret')")
    public CommonResult<Boolean> calibrateManDays(@RequestParam("id") Long id,
            @RequestParam(value = "manualManDays", required = false) java.math.BigDecimal manualManDays) {
        projectPnlService.calibrateManDays(id, manualManDays);
        return success(true);
    }

    @GetMapping("/setup/preview")
    @Operation(summary = "立项向导预检：会带入哪份方案多少条、默认里程碑几步、是否已立过项")
    @Parameter(name = "opportunityId", description = "商机编号", required = true)
    @Parameter(name = "ownContractId", description = "选中的本方合同（可选；不传按没挂合同的老项目判）")
    @PreAuthorize("@ss.hasPermission('channel:project:assign')")
    public CommonResult<com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupPreviewRespVO> setupPreview(
            @RequestParam("opportunityId") Long opportunityId,
            @RequestParam(value = "ownContractId", required = false) Long ownContractId) {
        return success(projectSetupPreviewService.preview(opportunityId, ownContractId));
    }

    @GetMapping("/setup/scope-preview")
    @Operation(summary = "立项前预览：该商机最新确认方案可带入的交付范围条数")
    @Parameter(name = "opportunityId", description = "商机编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project:assign')")
    public CommonResult<Integer> scopePreview(@RequestParam("opportunityId") Long opportunityId) {
        return success(workflowService.confirmedSolutionItemCount(opportunityId));
    }

    @PostMapping("/setup")
    @PreAuthorize("@ss.hasPermission('channel:project:assign')")
    public CommonResult<Long> setup(@Valid @RequestBody com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO request) {
        return success(projectSetupService.setup(request));
    }

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:project:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectSaveReqVO request) {
        return success(workflowService.createProject(request));
    }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:project:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody ProjectSaveReqVO request) {
        workflowService.updateProject(request);
        return success(true);
    }

    @PostMapping("/change-owner")
    @Operation(summary = "看板行内换项目负责人（只改负责人，带版本号防并发覆盖）")
    @PreAuthorize("@ss.hasPermission('channel:project:update')")
    public CommonResult<Integer> changeOwner(@RequestParam("id") Long id,
                                             @RequestParam("ownerUserId") Long ownerUserId,
                                             @RequestParam(value = "lockVersion", required = false) Integer lockVersion) {
        return success(workflowService.changeProjectOwner(id, ownerUserId, lockVersion));
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:project:change-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        workflowService.changeProjectStatus(request);
        return success(true);
    }

    @PostMapping("/convert")
    @Operation(summary = "商机转项目（幂等，已有项目直接返回）")
    @Parameter(name = "opportunityId", description = "商机编号", required = true)
    @Parameter(name = "templateId", description = "里程碑模板编号，不传用默认模板")
    @PreAuthorize("@ss.hasPermission('channel:project:create')")
    public CommonResult<Long> convert(@RequestParam("opportunityId") Long opportunityId,
                                      @RequestParam(value = "templateId", required = false) Long templateId) {
        return success(workflowService.convertOpportunity(opportunityId, templateId));
    }

    @PostMapping("/create-internal")
    @Operation(summary = "新建内部项目（没有商机、合同与回款，只用于绑仓库与 AI Review）")
    @Parameter(name = "name", description = "项目名称", required = true)
    @Parameter(name = "ownerUserId", description = "负责人", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project:create')")
    public CommonResult<Long> createInternal(@RequestParam("name") String name, @RequestParam("ownerUserId") Long ownerUserId) {
        return success(workflowService.createInternalProject(name, ownerUserId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得交付项目")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:project:query')")
    public CommonResult<ProjectRespVO> getProject(@RequestParam("id") Long id) {
        ProjectDO project = projectService.getProject(id);
        return success(BeanUtils.toBean(project, ProjectRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得交付项目分页")
    @PreAuthorize("@ss.hasPermission('channel:project:query')")
    public CommonResult<PageResult<ProjectRespVO>> getProjectPage(@Valid ProjectPageReqVO pageReqVO) {
        PageResult<ProjectDO> pageResult = projectService.getProjectPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectRespVO.class));
    }

    @GetMapping("/board")
    @Operation(summary = "项目列表：商机 / 合同 / 交付 / 应收合成一行，按阶段切视图")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO> board(
            @Valid com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO request) {
        return success(boardService.board(request));
    }

    @GetMapping("/peek")
    @Operation(summary = "看板右侧速览：阶段进度 / 关键金额 / 最近跟进 / 未完成待办")
    @Parameter(name = "opportunityId", description = "商机编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<com.company.sales.module.channel.controller.admin.project.vo.ProjectPeekRespVO> peek(
            @RequestParam("opportunityId") Long opportunityId) {
        return success(boardService.peek(opportunityId));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出交付项目 Excel")
    @PreAuthorize("@ss.hasPermission('channel:project:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProjectExcel(@Valid ProjectPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<ProjectDO> list = projectService.getProjectPage(pageReqVO).getList();
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "商机 / 项目状态 / 时间");
        // 导出 Excel
        ExcelUtils.write(response, "交付项目.xls", "数据", ProjectRespVO.class,
                        BeanUtils.toBean(list, ProjectRespVO.class));
    }

}
