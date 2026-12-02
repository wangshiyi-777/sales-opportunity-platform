package com.company.sales.module.channel.controller.admin.projectcost;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostRespVO;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostSaveReqVO;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostSummaryRespVO;
import com.company.sales.module.channel.service.projectcost.ChannelProjectCostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 项目实际成本")
@RestController
@RequestMapping("/channel/project-cost")
@Validated
public class ChannelProjectCostController {

    @Resource
    private ChannelProjectCostService costService;

    @GetMapping("/list")
    @Operation(summary = "项目实际成本列表")
    @PreAuthorize("@ss.hasPermission('channel:finance:cost-accounting')")
    public CommonResult<List<ProjectCostRespVO>> list(@RequestParam(value = "opportunityId", required = false) Long opportunityId) {
        return success(costService.list(opportunityId));
    }

    @PostMapping("/create")
    @Operation(summary = "登记项目实际成本")
    @PreAuthorize("@ss.hasPermission('channel:finance:cost-accounting')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectCostSaveReqVO request) {
        return success(costService.create(request));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目实际成本")
    @PreAuthorize("@ss.hasPermission('channel:finance:cost-accounting')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        costService.delete(id);
        return success(true);
    }

    @GetMapping("/summary")
    @Operation(summary = "项目成本与真实毛利汇总")
    @PreAuthorize("@ss.hasPermission('channel:finance:cost-accounting')")
    public CommonResult<ProjectCostSummaryRespVO> summary(@RequestParam("opportunityId") Long opportunityId) {
        return success(costService.summary(opportunityId));
    }
}
