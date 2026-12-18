package com.company.sales.module.channel.controller.admin.partyhierarchy;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.partyhierarchy.vo.PartyHierarchyDebtRespVO;
import com.company.sales.module.channel.controller.admin.partyhierarchy.vo.PartyHierarchyNodeRespVO;
import com.company.sales.module.channel.service.partyhierarchy.ChannelPartyHierarchyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道上级汇总")
@RestController
@RequestMapping("/channel/party-hierarchy")
@Validated
public class ChannelPartyHierarchyController {

    @Resource
    private ChannelPartyHierarchyService hierarchyService;

    @GetMapping("/tree")
    @Operation(summary = "渠道层级树（按上级分组）")
    @PreAuthorize("@ss.hasPermission('channel:party-hierarchy:query')")
    public CommonResult<List<PartyHierarchyNodeRespVO>> tree() {
        return success(hierarchyService.tree());
    }

    @GetMapping("/debt")
    @Operation(summary = "欠款按上级汇总（下级计入上级）")
    @PreAuthorize("@ss.hasPermission('channel:party-hierarchy:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<List<PartyHierarchyDebtRespVO>> debt() {
        return success(hierarchyService.debt());
    }
}
