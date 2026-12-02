package com.company.sales.module.channel.controller.admin.member;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.member.ChannelMemberShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 项目成员贡献度与差异化人工核算（二期 §2.4）。
 *
 * <p>三段可见性由服务端裁剪：日成本与人工金额只对总控返回。
 */
@Tag(name = "管理后台 - 项目成员贡献")
@RestController
@RequestMapping("/channel/member-share")
@Validated
public class ChannelMemberShareController {

    @Resource
    private ChannelMemberShareService shareService;

    @GetMapping("/summary")
    @Operation(summary = "项目成员贡献（人天、关单数、占比；金额仅总控可见）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:member-share:query')")
    public CommonResult<List<Map<String, Object>>> summary(@RequestParam("projectId") Long projectId) {
        return success(shareService.summarize(projectId));
    }

    @PutMapping("/settle")
    @Operation(summary = "核定某人投入人天（结项前可微调，自动重算占比）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @Parameter(name = "userId", description = "成员编号", required = true)
    @Parameter(name = "settledManDays", description = "核定人天；传空则恢复自动值")
    @PreAuthorize("@ss.hasPermission('channel:member-share:settle')")
    public CommonResult<Boolean> settle(@RequestParam("projectId") Long projectId,
            @RequestParam("userId") Long userId,
            @RequestParam(value = "settledManDays", required = false) BigDecimal settledManDays) {
        shareService.settle(projectId, userId, settledManDays);
        return success(true);
    }

    @PutMapping("/freeze")
    @Operation(summary = "结项冻结：写入日成本快照与个人人工成本（仅总控）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:finance:secret')")
    public CommonResult<Boolean> freeze(@RequestParam("projectId") Long projectId) {
        shareService.freeze(projectId);
        return success(true);
    }

    @GetMapping("/cost-profiles")
    @Operation(summary = "员工内部日成本档位（仅总控）")
    @PreAuthorize("@ss.hasPermission('channel:member-cost:manage')")
    public CommonResult<List<Map<String, Object>>> costProfiles() {
        return success(shareService.costProfiles());
    }

    @PutMapping("/cost-profile")
    @Operation(summary = "保存员工日成本档位（仅总控）")
    @PreAuthorize("@ss.hasPermission('channel:member-cost:manage')")
    public CommonResult<Boolean> saveCostProfile(@Valid @RequestBody CostProfileRequest request) {
        shareService.saveCostProfile(request.userId(), request.roleType(), request.dailyCost(), request.remark());
        return success(true);
    }

    /** 日成本档位入参 */
    public record CostProfileRequest(Long userId, String roleType, BigDecimal dailyCost, String remark) {
    }
}
