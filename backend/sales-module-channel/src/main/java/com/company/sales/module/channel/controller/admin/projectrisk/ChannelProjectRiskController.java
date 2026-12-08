package com.company.sales.module.channel.controller.admin.projectrisk;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.projectrisk.vo.ProjectRiskRespVO;
import com.company.sales.module.channel.service.projectrisk.ChannelProjectRiskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 项目风险评分")
@RestController
@RequestMapping("/channel/project-risk")
@Validated
public class ChannelProjectRiskController {

    @Resource
    private ChannelProjectRiskService projectRiskService;

    @GetMapping("/list")
    @Operation(summary = "按加权风险分返回高风险项目（默认前 10）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<ProjectRiskRespVO>> list(@RequestParam(value = "topN", required = false) Integer topN) {
        return success(projectRiskService.list(topN));
    }

    @PostMapping("/score")
    @Operation(summary = "风险登记：人工打分（概率 × 影响，1~5；传 0 表示清掉回到自动分）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:update')")
    public CommonResult<Boolean> score(@RequestParam("opportunityId") Long opportunityId,
                                       @RequestParam(value = "probability", required = false) Integer probability,
                                       @RequestParam(value = "impact", required = false) Integer impact) {
        projectRiskService.score(opportunityId, probability, impact);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "单个项目的风险分（商机详情显示）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<ProjectRiskRespVO> get(@RequestParam("opportunityId") Long opportunityId) {
        return success(projectRiskService.get(opportunityId));
    }
}
